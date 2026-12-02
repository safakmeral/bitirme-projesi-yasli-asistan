package tr.yasliasistan.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tr.yasliasistan.app.listen.ListenSetupActivity
import tr.yasliasistan.app.listen.VoiceInputCoordinator
import tr.yasliasistan.app.listen.hasMicPermission
import tr.yasliasistan.app.metrics.AppMetrics
import tr.yasliasistan.app.overlay.OverlayCallbacks
import tr.yasliasistan.app.overlay.OverlayController
import tr.yasliasistan.app.overlay.OverlayState
import tr.yasliasistan.app.overlay.TouchTraceOverlay
import tr.yasliasistan.app.session.AssistantSession
import tr.yasliasistan.app.session.CachedAppsSource
import tr.yasliasistan.app.session.HandlerScheduler
import tr.yasliasistan.app.session.PackageManagerAppsSource
import tr.yasliasistan.app.session.ResourceTexts
import tr.yasliasistan.app.session.SessionPorts
import tr.yasliasistan.app.session.WorkerThread
import tr.yasliasistan.app.session.launchApp
import tr.yasliasistan.app.typing.TypeCommandActivity
import tr.yasliasistan.app.typing.TypedCommands
import tr.yasliasistan.app.voice.AssistantVoice
import tr.yasliasistan.core.decision.DecisionCoordinator
import tr.yasliasistan.core.decision.DecisionEngine
import tr.yasliasistan.core.decision.InstalledApp
import tr.yasliasistan.core.decision.RuleLayer
import tr.yasliasistan.core.decision.Rule
import tr.yasliasistan.core.decision.Command
import tr.yasliasistan.core.decision.Decision
import tr.yasliasistan.core.guide.GuideCommand
import tr.yasliasistan.core.guide.GuideCommands
import tr.yasliasistan.app.contacts.AndroidContactAccess
import tr.yasliasistan.app.contacts.ClarifyResourceTexts
import tr.yasliasistan.app.device.AndroidDeviceActions
import tr.yasliasistan.core.clarify.ClarificationEngine
import tr.yasliasistan.core.clarify.ClarificationRule
import tr.yasliasistan.core.contacts.ContactFinder
import tr.yasliasistan.core.decision.rules.OpenAppRule
import tr.yasliasistan.core.log.SafeLog
import tr.yasliasistan.core.context.ConversationContext
import tr.yasliasistan.core.metrics.ScreenMetrics
import tr.yasliasistan.core.Defaults
import tr.yasliasistan.app.cloud.AppCloud
import tr.yasliasistan.app.cloud.CloudResourceTexts
import tr.yasliasistan.core.action.TaskOutcome
import tr.yasliasistan.core.decision.Action
import tr.yasliasistan.core.llm.CloudReadyLayer
import tr.yasliasistan.core.llm.LanguageModelLayer
import tr.yasliasistan.core.llm.PlanExecutor
import tr.yasliasistan.core.masking.MaskingSession
import tr.yasliasistan.core.masking.ScreenScope
import tr.yasliasistan.core.risk.BlockingStepConfirmer
import tr.yasliasistan.core.risk.StepConfirmer
import tr.yasliasistan.core.risk.ConfirmButton
import tr.yasliasistan.core.risk.ConfirmPort
import tr.yasliasistan.core.risk.ConfirmQuestion
import tr.yasliasistan.core.risk.ConfirmSignal
import tr.yasliasistan.core.risk.StepConfirmRequest
import tr.yasliasistan.speech.recognition.SelectedSpeechEngine
import tr.yasliasistan.speech.tts.SpeechRate

/** In-process view of whether the system has bound our accessibility service. */
object AccessibilityServiceStatus {
    private val mutableConnected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = mutableConnected.asStateFlow()

    internal fun set(value: Boolean) {
        mutableConnected.value = value
    }
}

/**
 * Hosts the floating bubble and "Dur" overlays (G-06) and the end-to-end assistant session (G-11).
 * G-19: the screen is read only through [screenReader], on request and only while a task is open
 * (NFG-53). The window-change events the XML config subscribes to are never read here; they only
 * keep the system's node cache fresh on Android 10-11.
 */
class AssistantAccessibilityService : AccessibilityService(), OverlayCallbacks, TypedCommands.Listener {

    private var overlay: OverlayController? = null
    private var captionJob: Job? = null
    private var voiceInput: VoiceInputCoordinator? = null
    private var session: AssistantSession? = null
    private var worker: WorkerThread? = null
    private var contacts: AndroidContactAccess? = null

    /** G-19 snapshot source for the executor (G-20); returns null when no task is open. */
    internal var screenReader: ScreenReader? = null
        private set

    /** G-20 executor; stopped by "Dur" (FG-23). */
    private var screenActions: ScreenActionRunner? = null

    /** G-26: the open step question of "Sen yap" (Evet/Hayır answer it while it is pending). */
    private var stepConfirmer: BlockingStepConfirmer? = null

    /** G-38: language-model layer; [runPlan] runs its confirmed plans. */
    private var planLayer: LanguageModelLayer? = null

    /** G-21: touch dot and scroll arrow of "Sen yap" steps. */
    private var touchTrace: TouchTraceOverlay? = null

    /**
     * U-2: before a screen read the caption must stop taking taps, or the nodes fully under it
     * (WhatsApp's Send button) are reported as not visible. Runs on the main thread; true = changed.
     */
    private fun captionStopsTakingTaps(): Boolean {
        val controller = overlay ?: return false
        if (Looper.myLooper() == Looper.getMainLooper()) return controller.refreshCaptionTouch()
        val changed = java.util.concurrent.atomic.AtomicBoolean(false)
        val done = java.util.concurrent.CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            try {
                changed.set(controller.refreshCaptionTouch())
            } finally {
                done.countDown()
            }
        }
        done.await(CAPTION_SWITCH_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        return changed.get()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityServiceStatus.set(true)
        overlay = OverlayController(this, this).also { it.show() }
        // G-08 / U-1c: spoken sentences are shown as text next to the bubble only with "Yazı desteği" on.
        captionJob = MainScope().launch {
            kotlinx.coroutines.flow.combine(
                AssistantVoice.caption,
                AssistantVoice.captionsOn,
                AssistantVoice.status,
            ) { said, on, status ->
                val voiceWorks = status is tr.yasliasistan.speech.tts.VoiceStatus.Ready ||
                    status == tr.yasliasistan.speech.tts.VoiceStatus.Checking
                tr.yasliasistan.app.overlay.CaptionPolicy.overlayText(on, voiceWorks, said)
            }.collect { overlay?.showCaption(it) }
        }
        session = createSession()
        val readingScreen = {
            session?.taskActive == true || screenActions?.debugTaskOpen == true || tr.yasliasistan.app.device.PhotoGuideTask.active ||
                tr.yasliasistan.app.device.GuideTask.active
        }
        overlay?.readingScreen = readingScreen
        val reader = ScreenReader(this, isTaskActive = readingScreen, beforeRead = ::captionStopsTakingTaps)
        screenReader = reader
        ScreenActions.reader = reader
        // G-20: "Sen yap" executor; G-24 replaces the interim gate with the allowlist + bank block.
        // G-21/G-22: dot/arrow overlay and one-line narration of each verified step (worker -> main thread).
        val trace = TouchTraceOverlay(this).also { touchTrace = it; ScreenActions.guide = it }
        // Hafta-3 feedback: the caption keeps clear of the "Ben yapayım" ring.
        trace.onGuideRing = { box -> overlay?.avoidGuideRing(box) }
        val main = Handler(Looper.getMainLooper())
        val stepTexts = StepResourceTexts(this)
        // G-26: a Medium/High step is said, its target ringed, and the Evet/Hayır buttons wait for the answer.
        val confirmer = BlockingStepConfirmer(object : ConfirmPort {
            override fun ask(request: StepConfirmRequest, question: ConfirmQuestion) {
                val text = stepTexts.question(request, question)
                main.post {
                    overlay?.showStepConfirm(true)
                    session?.onStepQuestionShown()
                    request.target?.let { trace.showGuide(it, Defaults.CONFIRM_TIMEOUT_MS + Defaults.CONFIRM_SPEECH_MAX_MS) } // closed with the question
                    // UD-3: the 10 s answer wait starts when the question has been said; then the
                    // microphone listens for a spoken "evet"/"hayır" (judged only by StepConfirmFlow).
                    AssistantVoice.sayNow(text) {
                        stepConfirmer?.spoken(question)
                        main.post {
                            val confirmer = stepConfirmer
                            if (confirmer?.pending == true) session?.listenForStepAnswer(confirmer::submit)
                        }
                    }
                }
            }

            override fun close(confirmed: Boolean) {
                main.post {
                    overlay?.showStepConfirm(false)
                    session?.onStepQuestionClosed()
                    trace.clearGuide()
                }
            }
        }, speechMaxMs = Defaults.CONFIRM_SPEECH_MAX_MS).also { stepConfirmer = it }
        screenActions = ScreenActionRunner(
            this, reader, AssistantAppPolicy, session?.screenMetrics ?: ScreenMetrics.NONE,
            texts = stepTexts,
            narrator = { text -> main.post { AssistantVoice.sayNext(text) } },
            indicator = trace,
            confirmer = confirmer,
        )
            .also { ScreenActions.runner = it }
        TypedCommands.register(this)
        SafeLog.event(TAG, "service connected")
    }

    /** G-11: bubble -> on-device speech -> dialog -> decision -> voice -> action. */
    private fun createSession(): AssistantSession {
        val texts = ResourceTexts(this)
        val apps = CachedAppsSource(PackageManagerAppsSource(this), SystemClock::elapsedRealtime)
        val contacts = AndroidContactAccess(this).also { contacts = it }
        // G-37: clarification rules (contacts, messaging apps, settings) first, then "open app".
        val clarify = ClarificationEngine(ContactFinder(contacts), apps, ClarifyResourceTexts(this))
        // G-42 (FG-39): "sen yap" right after it ended a Settings guide does the rest first.
        val rules = RuleLayer(listOf(Rule(::guideHandover), ClarificationRule(clarify), OpenAppRule(apps)))
        // G-39 context, shared with the fixed "neden" command of G-17.
        val conversation = ConversationContext(texts)
        // G-38: language model last (NFG-24); silent like before when no proxy or no consent (no call).
        val model = languageModel(apps, contacts).also { planLayer = it }
        val engine = DecisionEngine(rules, languageModel = CloudReadyLayer(AppCloud.client, model))
        val decisions = DecisionCoordinator(engine, texts, context = conversation, apps = AssistantAppPolicy)
        val worker = WorkerThread().also { worker = it }
        return AssistantSession(
            scheduler = HandlerScheduler(),
            decisions = decisions,
            background = worker,
            speaker = AssistantVoice.speaker,
            texts = texts,
            ports = Ports(apps, contacts, worker),
            microphoneFactory = { ui ->
                // G-07/G-15: offline speech input (system recognizer or Whisper, EnginePolicy decides);
                // prepare() only checks availability, the mic stays closed.
                VoiceInputCoordinator(SelectedSpeechEngine(this), ::hasMicPermission, ui)
                    .also { it.prepare(); voiceInput = it }
            },
            clock = SystemClock::elapsedRealtime,
            metricsSink = AppMetrics.store, // G-18: numbers and codes only, kept on the device
            devices = AndroidDeviceActions(this, plans = ::runPlan, masking = { MaskingSession(contacts.book().maskingIndex) }),
            explain = conversation::explain,
        )
    }

    /**
     * G-38: the model layer. The executor and the step confirmer are created after the session in
     * [onServiceConnected], so they are looked up when a plan runs; without them no step is done.
     */
    private fun languageModel(apps: CachedAppsSource, contacts: AndroidContactAccess) = LanguageModelLayer(
        client = AppCloud.client,
        phrases = CloudResourceTexts(this),
        newMasking = { MaskingSession(contacts.book().maskingIndex) },
        // U-5: the model plans on a screen that stopped moving (a sliding page gives stale bounds).
        screen = {
            tr.yasliasistan.core.screen.StableScreen.read(
                { screenReader?.snapshot() }, SystemClock::sleep,
                screenWidth = resources.displayMetrics.widthPixels, // G-38K: a page still sliding in is off the screen
            )
        },
        scope = {
            val (allowed, hidden) = apps.launchableApps().partition { AssistantAppPolicy.allows(it.packageName) }
            ScreenScope(allowedPackages = allowed.mapTo(HashSet()) { it.packageName }, hiddenAppNames = hidden.map { it.label })
        },
        installedApps = apps::launchableApps,
        executor = PlanExecutor { steps, budget ->
            screenActions?.planExecutor?.run(steps, budget) ?: TaskOutcome.Stopped(0)
        },
        confirmer = StepConfirmer { request -> stepConfirmer?.confirm(request) ?: false },
    )

    /**
     * G-42 (FG-39): "sen yap" said during a Settings guide: the same goal in "Sen yap" mode (an existing
     * Low-risk action); the task runner takes only the steps the user had not done yet.
     */
    private fun guideHandover(command: Command): Decision? {
        val screen = tr.yasliasistan.app.device.GuideTask.handoverScreen ?: return null
        if (GuideCommands.match(command.raw) != GuideCommand.DO_IT) return null
        return Decision.Act(
            Action.OpenSystemScreen(screen, raise = null, guide = false),
            certain = true,
            readback = getString(tr.yasliasistan.app.R.string.guide_handover_readback),
            announcement = getString(tr.yasliasistan.app.R.string.guide_handover_announcement),
        )
    }

    /** G-38: a confirmed plan runs on the "assistant-act" thread; [done] gets the sentence to say. */
    private fun runPlan(plan: Action.RunPlan, done: (String) -> Unit): Boolean {
        val layer = planLayer ?: return false
        val runner = screenActions ?: return false
        runner.runPlan(work = { layer.run(plan) }, stopped = CloudResourceTexts(this)::planStopped, onDone = done)
        return true
    }

    private inner class Ports(
        private val apps: CachedAppsSource,
        private val contacts: AndroidContactAccess,
        private val worker: WorkerThread,
    ) : SessionPorts {
        override fun render(state: OverlayState) {
            overlay?.render(state)
        }

        override fun launch(app: InstalledApp): Boolean = launchApp(app)

        override fun openTyping() = startOwnActivity(TypeCommandActivity::class.java)

        override fun openVoiceSetup() = startOwnActivity(ListenSetupActivity::class.java)

        // G-37: the address book (names only, in memory) is warmed too while the user talks.
        override fun slowDown() = AssistantVoice.setRate(SpeechRate.SLOW)

        override fun stopScreenActions() {
            screenActions?.stop()
        }

        override fun retellSteps() {
            screenActions?.retell()
        }

        override fun steer(text: String, working: Boolean): String? {
            if (working) {
                // FG-39: "ben yapayım" during "Sen yap": the task stops and the rest is shown as a guide.
                if (GuideCommands.match(text) == GuideCommand.SELF && screenActions?.switchToGuide() == true) {
                    SafeLog.event(TAG, "switch to guide")
                }
                return null
            }
            return tr.yasliasistan.app.device.GuideTask.onHeard(this@AssistantAccessibilityService, text)
        }

        override fun prefetchApps() = worker.execute {
            apps.launchableApps()
            contacts.prefetch()
        }
    }

    private fun startOwnActivity(type: Class<*>) {
        startActivity(
            Intent(this, type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    override fun onBubbleTapped() {
        SafeLog.event(TAG, "bubble tapped")
        tr.yasliasistan.app.device.PhotoGuideTask.stop() // a new command ends a running guide
        // G-42: the generic guide only pauses; "yardım" / "sen yap" steer it, any other command ends it.
        tr.yasliasistan.app.device.GuideTask.pause()
        session?.onBubbleTapped()
    }

    override fun onStopPressed() {
        SafeLog.event(TAG, "stop pressed")
        screenActions?.stop() // first: no further step may start (FG-23)
        tr.yasliasistan.app.device.PhotoGuideTask.stop()
        tr.yasliasistan.app.device.GuideTask.stop()
        session?.onStopPressed()
    }

    override fun onTypePressed() {
        SafeLog.event(TAG, "type pressed")
        tr.yasliasistan.app.device.GuideTask.stop() // a typed command ends a paused guide
        session?.onTypePressed()
    }

    override fun onConfirmTapped(yes: Boolean) {
        SafeLog.event(TAG, "confirm button pressed")
        // G-26: an open step question takes the answer first; otherwise it belongs to the dialog.
        val button = if (yes) ConfirmButton.YES else ConfirmButton.NO
        if (stepConfirmer?.submit(ConfirmSignal.Tapped(button)) == true) return
        session?.onConfirmTapped(yes)
    }

    override fun onTyped(text: String) {
        session?.onTyped(text)
    }

    override fun onTypingCancelled() {
        session?.onTypingCancelled()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.onScreenChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // NFG-53: events are never read, except the user's own click while a "Ben yapayım" guide
        // runs (G-41): its place, label and id go to the guide in memory only, never logged.
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return
        if (!tr.yasliasistan.app.device.GuideTask.active) return
        val pkg = event.packageName?.toString()
        if (pkg == packageName) return // the assistant's own bubble and buttons
        val source = event.source
        val bounds = source?.let { node ->
            val r = android.graphics.Rect()
            node.getBoundsInScreen(r)
            tr.yasliasistan.core.screen.Bounds(r.left, r.top, r.right, r.bottom)
        }
        val label = event.contentDescription?.toString() ?: event.text?.joinToString(" ")?.takeIf { it.isNotBlank() }
        tr.yasliasistan.app.device.GuideTask.onUserTap(
            tr.yasliasistan.core.guide.UserTap(pkg, bounds, label, source?.viewIdResourceName),
        )
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        tearDown()
        SafeLog.event(TAG, "service disconnected")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        tearDown()
        super.onDestroy()
    }

    private fun tearDown() {
        TypedCommands.register(null)
        ScreenActions.runner = null
        ScreenActions.guide = null
        ScreenActions.reader = null
        tr.yasliasistan.app.device.PhotoGuideTask.stop()
        tr.yasliasistan.app.device.GuideTask.stop()
        screenActions?.shutdown()
        screenActions = null
        touchTrace?.release()
        touchTrace = null
        session?.close()
        session = null
        planLayer = null
        screenReader = null
        worker?.shutdown()
        worker = null
        contacts?.release()
        contacts = null
        voiceInput?.release()
        voiceInput = null
        captionJob?.cancel()
        captionJob = null
        overlay?.hide()
        overlay = null
        AccessibilityServiceStatus.set(false)
    }

    private companion object {
        const val TAG = "A11yService"
        const val CAPTION_SWITCH_WAIT_MS = 300L
    }
}
