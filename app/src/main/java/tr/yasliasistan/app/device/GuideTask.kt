package tr.yasliasistan.app.device

import android.content.Context
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import tr.yasliasistan.app.R
import tr.yasliasistan.app.accessibility.ScreenActions
import tr.yasliasistan.app.accessibility.ScreenReader
import tr.yasliasistan.app.voice.AssistantVoice
import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.guide.AppIconSearch.Move
import tr.yasliasistan.core.guide.FolderPlace
import tr.yasliasistan.core.guide.FolderStore
import tr.yasliasistan.core.decision.SystemScreen
import tr.yasliasistan.core.guide.GuideCommand
import tr.yasliasistan.core.guide.GuideCommands
import tr.yasliasistan.core.guide.GuideExecutor
import tr.yasliasistan.core.guide.GuideLevel
import tr.yasliasistan.core.guide.GuideLevelPolicy
import tr.yasliasistan.core.guide.GuideOutput
import tr.yasliasistan.core.guide.GuideTexts
import tr.yasliasistan.core.guide.InactivityHelp
import tr.yasliasistan.core.guide.LauncherMapPort
import tr.yasliasistan.core.guide.LeveledGuideTexts
import tr.yasliasistan.core.guide.ModeSwitch
import tr.yasliasistan.core.guide.ShortGuideTexts
import tr.yasliasistan.core.guide.SliderAdjust
import tr.yasliasistan.core.guide.SliderKind
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.guide.UserTap
import tr.yasliasistan.core.log.SafeLog
import tr.yasliasistan.core.screen.Bounds
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Generic "Ben yapayım" runner (G-41) on top of [GuideExecutor]: the same step list "Sen yap" would
 * run is shown, never done. While it runs the screen is read every [POLL_MS] (memory only) and the
 * user's taps arrive from the accessibility click events ([onUserTap], NFG-53: only while a guide
 * runs). Output: one yellow ring or arrow, one sentence, a soft vibration on a wrong tap (NFG-12).
 * Only step codes are logged, never labels or screen text. Ends at the last step, after [MAX_MS],
 * or with the bubble / "Dur" ([stop]). The WhatsApp photo guide stays in [PhotoGuideTask].
 */
internal object GuideTask {

    @Volatile
    var active: Boolean = false
        private set

    @Volatile
    private var thread: Thread? = null
    private val main = Handler(Looper.getMainLooper())
    private val taps = LinkedBlockingQueue<UserTap>()

    /**
     * What a guide follows. U-4: [searchWords] for the Settings search, [stepAsker] (masked screen
     * question, null without the cloud) and [onGoal] (route labels when the goal control appeared).
     */
    class Setup(
        val steps: List<TaskStep>,
        val searchWords: (TaskStep) -> String? = { null },
        val stepAsker: ((ScreenSnapshot) -> String?)? = null,
        val onGoal: (List<String>?) -> Unit = {},
        /** G-42: built-in task name for the detail level (FG-35); null = always full detail. */
        val key: String? = null,
        /** G-42: the Settings screen this guide leads to; "sen yap" hands the rest to the task runner (FG-39). */
        val screen: SystemScreen? = null,
    )

    fun start(context: Context, steps: List<TaskStep>, finalLine: String?, key: String? = null, screen: SystemScreen? = null) =
        start(context, finalLine) { Setup(steps, key = key, screen = screen) }

    // --- G-42 state, shared between the main thread and the guide thread ---

    /** Settings screen of the running guide (for "sen yap"), or null. */
    @Volatile
    var screen: SystemScreen? = null
        private set

    @Volatile
    private var running: Running? = null

    /** Steps left for "Sen yap" after a "sen yap" during the guide (taken once by the task runner). */
    @Volatile
    private var handover: List<TaskStep>? = null

    /** Settings screen of the guide a "sen yap" just ended (the rule turns it into "Sen yap"), or null. */
    @Volatile
    var handoverScreen: SystemScreen? = null
        private set

    /** The user tapped the bubble and is talking: the guide keeps quiet until then (FG-39, FG-37). */
    @Volatile
    private var pausedUntil = 0L

    @Volatile
    private var helpPending = false

    private class Running(val steps: List<TaskStep>, val executor: GuideExecutor, val texts: LeveledGuideTexts, val key: String?) {
        @Volatile
        var helped = false
    }

    /** Bubble tapped during a guide: it stays, but keeps quiet while the user talks. Main thread. */
    fun pause() {
        if (active) pausedUntil = SystemClock.elapsedRealtime() + PAUSE_MS
    }

    /**
     * G-42: words heard while a guide runs. Returns the sentence that ends the turn when the words
     * steered the guide ("yardım"), or null when they are a command of their own (then the guide
     * ends, except for "sen yap" with a Settings goal: its steps are kept for the task runner).
     */
    fun onHeard(context: Context, text: String): String? {
        if (!active) return null
        val res = context.applicationContext.resources
        return when (GuideCommands.match(text)) {
            GuideCommand.HELP -> {
                helpPending = true
                pausedUntil = 0L
                res.getString(R.string.guide_help_ack)
            }
            GuideCommand.SELF -> {
                pausedUntil = 0L
                res.getString(R.string.guide_already_self)
            }
            GuideCommand.DO_IT -> {
                val r = running
                val s = screen
                if (r != null && s != null) {
                    // FG-39: the steps the user has not done yet; the slider stays the user's own move.
                    handover = ModeSwitch.remaining(r.steps, r.executor.index) { it.planner !is SliderAdjust }
                    handoverScreen = s
                }
                stop()
                null
            }
            null -> {
                stop() // a new command ends the guide, as before
                null
            }
        }
    }

    /** The steps a "sen yap" said during a guide left for the task runner (once), or null. */
    fun takeHandover(): List<TaskStep>? = handover.also {
        handover = null
        handoverScreen = null
    }

    /** [setup] runs on the guide's own thread first (it may ask the route over the network). */
    fun start(context: Context, finalLine: String?, setup: () -> Setup) {
        stop()
        PhotoGuideTask.stop() // one guide at a time
        val reader = ScreenActions.reader ?: return AssistantVoice.sayNow("Önce asistanın erişilebilirlik iznini açmanız gerekiyor.")
        val res = context.applicationContext.resources
        val metrics = res.displayMetrics
        taps.clear()
        active = true
        val finished = res.getString(R.string.guide_finished)
        thread = Thread({
            val s = try {
                setup()
            } catch (e: RuntimeException) {
                SafeLog.event(TAG, "guide setup failed: ${e.javaClass.simpleName}", SafeLog.Level.WARN)
                null
            }
            if (s == null) {
                active = false
                return@Thread
            }
            // G-42 (FG-35): less detail as the same built-in task keeps succeeding.
            val level = s.key?.let { GuideLevelPolicy.levelFor(GuideMemory.guideSuccesses(it)) } ?: GuideLevel.FULL
            val texts = LeveledGuideTexts(ResourceGuideTexts(res), ResourceShortGuideTexts(res), level)
            SafeLog.event(TAG, "guide level $level")
            val executor = GuideExecutor(
                s.steps,
                texts,
                finalLine,
                folders = object : FolderStore {
                    override fun load(app: String) = FolderMemory.load(app)
                    override fun save(app: String, place: FolderPlace?) = FolderMemory.save(app, place)
                },
                screenSize = { metrics.widthPixels to metrics.heightPixels },
                map = GuideMemory.launcherMap(),
                searchWords = s.searchWords,
                stepAsker = s.stepAsker,
                onGoal = s.onGoal,
                // U-5 (user report "too much talking"): a step is said once and reminded once at most.
                guard = tr.yasliasistan.core.guide.GuideLoopGuard(maxShows = 2, repeatMs = 40_000L),
            )
            if (!active) return@Thread
            val r = Running(s.steps, executor, texts, s.key)
            running = r
            screen = s.screen
            run(reader, r, finished, res)
        }, "assistant-guide2").also { it.start() }
    }

    fun stop() {
        active = false
        thread?.interrupt()
        thread = null
        taps.clear()
        running = null
        screen = null
        pausedUntil = 0L
        helpPending = false
        ScreenActions.guide?.clearGuide()
    }

    /** A click the user made (from the accessibility service, only while [active]). */
    fun onUserTap(tap: UserTap) {
        if (active) taps.offer(tap)
    }

    private fun run(reader: ScreenReader, r: Running, finished: String, res: Resources) {
        val executor = r.executor
        val started = SystemClock.elapsedRealtime()
        // G-42 (FG-36, V-18): help is offered once per step after the idle time.
        val idle = InactivityHelp(GuideMemory.idleHelpMs())
        val idleOffer = res.getString(R.string.guide_idle_offer)
        // FG-37: at the lowest level the ring is not shown until the user asks for help.
        var ringAllowed = r.texts.level != GuideLevel.BRIEF
        var lastRing: Bounds? = null
        var settling = false
        // U-5 polish: a ring is drawn only when its element kept the same place for RING_STABLE_MS
        // (the user may still be scrolling); until then no ring, and the screen is read again soon.
        var pendingRing: Bounds? = null
        var pendingSince = 0L
        lastSwipe = null
        try {
            while (active && SystemClock.elapsedRealtime() - started < MAX_MS) {
                // U-3: while the launcher still moves, read again sooner.
                val tap = taps.poll(if (settling || pendingRing != null) SETTLE_POLL_MS else POLL_MS, TimeUnit.MILLISECONDS)
                var seen: ScreenSnapshot? = null
                val asked = helpPending
                var out: GuideOutput = if (tap != null) {
                    Thread.sleep(SETTLE_MS) // let the tapped page open before it is read
                    taps.clear() // a double tap counts once
                    seen = reader.snapshot()
                    executor.onTap(tap, seen, SystemClock.elapsedRealtime())
                } else if (asked) {
                    // FG-37: "yardım": the step in full, with the ring, right after the short "Gösteriyorum".
                    helpPending = false
                    r.helped = true
                    r.texts.level = GuideLevel.FULL
                    ringAllowed = true
                    Thread.sleep(HELP_DELAY_MS)
                    seen = reader.snapshot() ?: continue
                    executor.help(seen, SystemClock.elapsedRealtime())
                } else {
                    seen = reader.snapshot() ?: continue
                    executor.onScreen(seen, SystemClock.elapsedRealtime())
                }
                val at = SystemClock.elapsedRealtime()
                if (tap != null || out.ring != lastRing) idle.activity(at)
                idle.showing(executor.shownKey, at)
                if (at < pausedUntil) {
                    out = out.copy(say = null, wrong = false) // the user is talking to the assistant
                } else if (out.say == null && !out.ended && idle.shouldOffer(at)) {
                    out = out.copy(say = idleOffer)
                    SafeLog.event(TAG, "guide idle help offered at step ${executor.index}")
                }
                if (!ringAllowed) out = out.copy(ring = null)
                if (out.say != null) SafeLog.content(TAG) { debugElements(seen) }
                if (out.say != null || out.wrong) SafeLog.event(TAG, "guide step ${executor.index} say=${out.say != null} wrong=${out.wrong}")
                if (out.say != null || out.ring != lastRing) SafeLog.content(TAG) { "say='${out.say}' ring=${out.ring} swipe=${out.swipe}" }
                settling = out.settling
                val now = SystemClock.elapsedRealtime()
                val wanted = out.ring
                val ring = when {
                    wanted == null || wanted == lastRing -> wanted.also { pendingRing = null }
                    wanted == pendingRing && now - pendingSince >= RING_STABLE_MS -> wanted.also { pendingRing = null }
                    else -> {
                        if (wanted != pendingRing) {
                            pendingRing = wanted
                            pendingSince = now
                        }
                        null // moving: an old ring would point at the wrong place
                    }
                }
                lastRing = show(out.copy(ring = ring), lastRing)
                if (out.ended) break
            }
            if (active && !executor.ended) say(finished)
        } catch (_: InterruptedException) {
            // stopped
        } finally {
            // FG-35: a guide that reached its end without help counts as a success; help counts against.
            val key = r.key
            if (key != null && (executor.ended || r.helped)) {
                val count = GuideLevelPolicy.after(GuideMemory.guideSuccesses(key), finished = executor.ended, helped = r.helped)
                GuideMemory.saveGuideSuccesses(key, count)
            }
            if (thread === Thread.currentThread()) { // not a newer guide's state
                active = false
                running = null
                screen = null
                ScreenActions.guide?.clearGuide()
            }
        }
    }

    /** Ring / arrow / sentence / vibration; the ring is redrawn only when it moved or a sentence comes. */
    private fun show(out: GuideOutput, lastRing: Bounds?): Bounds? {
        val guide = ScreenActions.guide
        val ring = out.ring
        if (ring != lastRing || out.say != null) {
            if (ring != null) guide?.showGuide(ring) else guide?.clearGuideRing()
        }
        // U-5: the arrow stays (redrawn) while its step is shown; it goes when the step has none.
        val swipe = out.swipe
        if (out.settling) Unit else if (swipe != lastSwipe || out.say != null) {
            if (swipe != null) guide?.showGuideSwipe(swipe) else if (lastSwipe != null) guide?.clearGuideSwipe()
            lastSwipe = swipe
        }
        if (out.wrong) guide?.buzz() // NFG-12: soft vibration with the spoken correction
        out.say?.let(::say)
        return out.ring
    }

    private fun say(text: String) = main.post { AssistantVoice.sayNow(text) }

    /** The guide arrow on the screen now (guide thread only). */
    private var lastSwipe: tr.yasliasistan.core.action.Swipe? = null

    /** Debug builds only (through [SafeLog.content]): the elements the guide judged. */
    private fun debugElements(s: ScreenSnapshot?): String =
        "elements: " + s?.elements.orEmpty().filter { it.label != null || it.clickable }.joinToString(" ; ") {
            "${it.label}|${it.role}|c=${it.clickable}|${it.bounds}|${it.viewId?.substringAfter('/')}|${it.packageName?.substringAfterLast('.')}"
        }

    private const val TAG = "Guide"
    private const val POLL_MS = 600L
    private const val SETTLE_POLL_MS = 300L
    private const val SETTLE_MS = 450L
    private const val RING_STABLE_MS = 250L
    private const val MAX_MS = 5 * 60_000L
    private const val PAUSE_MS = 12_000L
    private const val HELP_DELAY_MS = 900L
}

/** G-42 shorter tap sentences (strings_steps.xml). */
internal class ResourceShortGuideTexts(private val res: Resources) : ShortGuideTexts {
    override fun tapShort(name: String): String = res.getString(R.string.guide_tap_short, name)
    override fun tapBrief(name: String): String = res.getString(R.string.guide_tap_brief, name)
}

/** [GuideTexts] from the app's resources (strings_steps.xml). */
internal class ResourceGuideTexts(private val res: Resources) : GuideTexts {
    private fun s(id: Int, vararg args: Any) = res.getString(id, *args)

    override fun tapNamed(name: String) = s(R.string.guide_tap_named, name)
    override fun tapIcon(description: String) = s(R.string.guide_tap_icon, description)
    override fun tapHere() = s(R.string.guide_tap_here)
    override fun longPress(words: String?) = if (words != null) s(R.string.guide_long_press, words) else s(R.string.guide_long_press_here)
    override fun type(text: String?) = if (text != null) s(R.string.guide_type, text) else s(R.string.guide_type_own)
    override fun secretField() = s(R.string.guide_secret_field)
    override fun scroll(direction: ScrollDirection) = when (direction) {
        ScrollDirection.DOWN -> s(R.string.guide_scroll_down)
        ScrollDirection.UP -> s(R.string.guide_scroll_up)
        ScrollDirection.LEFT, ScrollDirection.RIGHT -> s(R.string.guide_scroll_side)
    }
    override fun pressBack() = s(R.string.guide_press_back)
    override fun pressHome() = s(R.string.guide_press_home)
    override fun launcher(move: Move, app: String, firstFolder: Boolean) = when (move) {
        is Move.Found -> s(if (move.inFolder) R.string.guide_found_in_folder else R.string.guide_found, app)
        is Move.OpenFolder -> s(
            when {
                move.remembered -> R.string.guide_folder_remembered
                move.known -> R.string.guide_folder_known
                firstFolder -> R.string.guide_folder_search_first
                else -> R.string.guide_folder_search_next
            },
            app,
        )
        Move.CloseFolder -> s(R.string.guide_folder_close, app)
        is Move.SwipePage -> if (move.toRight) s(R.string.guide_swipe_next, app) else s(R.string.guide_swipe_back)
        Move.OpenDrawer -> s(R.string.guide_open_drawer)
        Move.GoHome -> s(R.string.guide_go_home)
        is Move.Search -> s(R.string.guide_search_field, app)
        Move.LaunchIntent, Move.GiveUp -> s(R.string.guide_give_up, app)
    }
    override fun wrongTap() = s(R.string.guide_wrong_tap)
    override fun wrongPage() = s(R.string.guide_wrong_page)
    override fun codeScreen(ringed: Boolean) = s(if (ringed) R.string.guide_code_ringed else R.string.guide_code)
    override fun scamScreen() = s(R.string.guide_scam)
    override fun notHere() = s(R.string.guide_not_here)
    override fun stuck() = s(R.string.guide_stuck)
    override fun done(finalLine: String?) = listOfNotNull(s(R.string.guide_done), finalLine).joinToString(" ")
    override fun handOver(reason: HandOverReason) = s(R.string.guide_handover)
    override fun pullShade(again: Boolean) = s(if (again) R.string.guide_pull_shade_again else R.string.guide_pull_shade)
    override fun tapSettingsGear() = s(R.string.guide_tap_gear)
    override fun slide(kind: SliderKind) = s(if (kind == SliderKind.TEXT_SIZE) R.string.guide_slide_text else R.string.guide_slide_brightness)
    override fun slideWrongWay(kind: SliderKind) =
        s(if (kind == SliderKind.TEXT_SIZE) R.string.guide_slide_wrong_text else R.string.guide_slide_wrong_brightness)
    override fun slideDone(kind: SliderKind) = s(if (kind == SliderKind.TEXT_SIZE) R.string.guide_slide_done_text else R.string.guide_slide_done_brightness)
    override fun searchBack() = s(R.string.guide_search_back)
    override fun searchTap(word: String) = s(R.string.guide_search_tap)
    override fun searchType(word: String) = s(R.string.guide_search_type, word)
}
