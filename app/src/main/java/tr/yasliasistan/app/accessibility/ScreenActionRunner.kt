package tr.yasliasistan.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import tr.yasliasistan.app.BuildConfig
import tr.yasliasistan.app.overlay.TouchIndicator
import tr.yasliasistan.core.action.ActionExecutor
import tr.yasliasistan.core.action.Narrator
import tr.yasliasistan.core.action.PackageGate
import tr.yasliasistan.core.action.Pause
import tr.yasliasistan.core.action.ScreenSource
import tr.yasliasistan.core.action.StepTexts
import tr.yasliasistan.core.action.TaskOutcome
import tr.yasliasistan.core.action.TaskRunner
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.llm.PlanExecutor
import tr.yasliasistan.core.risk.AppPolicy
import tr.yasliasistan.core.risk.BlockingStepConfirmer
import tr.yasliasistan.core.risk.StepConfirmer
import tr.yasliasistan.core.log.SafeLog
import tr.yasliasistan.core.metrics.ScreenMetrics
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Runs "Sen yap" steps on one worker thread (PLAN G-20). The same thread is the only caller of
 * the [ScreenReader] (its node queries are blocking IPC) and of the gestures, which wait for their
 * callbacks on the main thread. Results come back on the main thread.
 *
 * [stop] ("Dur", FG-23) is safe from the main thread: the queue empties, a running swipe ends
 * after its current piece and no later step starts. Only codes and counts are logged.
 *
 * G-21/G-22/G-23: [runTask] runs verified, narrated steps ([TaskRunner]); touches show a dot or an
 * arrow through [indicator]; [narrator] must return at once (it is called on the worker thread).
 */
class ScreenActionRunner internal constructor(
    private val service: AccessibilityService,
    private val reader: ScreenReader,
    gate: PackageGate,
    metrics: ScreenMetrics,
    private val texts: StepTexts,
    narrator: Narrator,
    private val indicator: TouchIndicator = TouchIndicator.NONE,
    /** G-26: asks before Medium/High steps; null = such steps are never done. */
    private val confirmer: BlockingStepConfirmer? = null,
) {
    private val thread: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "assistant-act") }
    private val main = Handler(Looper.getMainLooper())

    val executor = ActionExecutor(
        screen = ScreenSource(reader::snapshot),
        performer = AndroidActionPerformer(service, indicator),
        gate = gate,
        pause = Pause(::sleep),
        clock = SystemClock::elapsedRealtime,
        metrics = metrics,
    )

    private val tasks = TaskRunner(
        executor = executor,
        screen = ScreenSource(reader::snapshot),
        texts = texts,
        clock = SystemClock::elapsedRealtime,
        narrator = narrator,
        metrics = metrics,
        confirmer = confirmer ?: StepConfirmer.DENY,
    )

    /**
     * Debug builds only: a fixed sequence started from the debug screen opens its own short task, so
     * the screen may be read without a spoken command (G-20 device check). Always false in release.
     */
    @Volatile
    var debugTaskOpen: Boolean = false
        private set

    // UD-3: the ungated `run(List<StepPlanner>)` sequence path was removed; every "Sen yap" step goes
    // through [TaskRunner] (risk gate + confirmation). ActionExecutor.runSequence itself only runs Low steps.

    /**
     * G-22/G-23: runs [steps] as a new task, each verified and narrated; [onDone] gets the outcome
     * on the main thread (its message is the one sentence to say then).
     */
    fun runTask(steps: List<TaskStep>, onDone: (TaskOutcome) -> Unit) = startTask(steps, debug = false, onDone)

    /**
     * Like [runTask]; with [switchable] a "ben yapayım" ([switchToGuide]) may stop it so the caller
     * can show the rest as a guide (G-42, FG-39); the caller checks [takeGuideSwitch] in [onDone].
     */
    fun runTask(steps: List<TaskStep>, switchable: Boolean, onDone: (TaskOutcome) -> Unit) {
        guideSwitch = false
        this.switchable = switchable
        startTask(steps, debug = false) { outcome ->
            this.switchable = false
            onDone(outcome)
        }
    }

    @Volatile
    private var switchable = false

    @Volatile
    private var guideSwitch = false

    /** G-42 (FG-39): "ben yapayım" while a switchable task runs: it stops after the current step. */
    fun switchToGuide(): Boolean {
        if (!switchable) return false
        guideSwitch = true
        stop()
        return true
    }

    /** True once after a task was stopped by [switchToGuide]. */
    fun takeGuideSwitch(): Boolean = guideSwitch.also { guideSwitch = false }

    /** G-22 device check from the debug screen; ignored in release builds. */
    fun runTaskDebug(steps: List<TaskStep>, onDone: (TaskOutcome) -> Unit) {
        if (BuildConfig.DEBUG) startTask(steps, debug = true, onDone)
    }

    /** G-38: the language-model plan's steps go through the same task runner (risk gate, step checks). */
    val planExecutor: PlanExecutor = PlanExecutor.of(tasks)

    /**
     * G-38: runs a confirmed model plan ([work] = `LanguageModelLayer.run`) on the "assistant-act"
     * thread as one task (newTask once, so one "Dur" ends all its re-plans); [onDone] gets the
     * sentence to say, on the main thread.
     */
    fun runPlan(work: () -> String, stopped: () -> String, onDone: (String) -> Unit) = launch(
        debug = false,
        work = work,
        crashed = stopped,
        describe = { "plan finished" }, // content-free
        onDone = onDone,
    )

    /**
     * DEBUG BUILDS ONLY (G-29 security measurement): runs [work] on the "assistant-act" thread as a
     * debug task with a [TaskRunner] that has its own app [gate] (the fake test apps added to the
     * normal policy) and a scripted [stepConfirmer]. Same screen reader, gestures, risk classifier
     * and step checks as a real task; metrics are not recorded. Ignored in release builds.
     */
    internal fun runSecurityProbe(
        gate: PackageGate,
        stepConfirmer: StepConfirmer,
        work: (TaskRunner, ScreenSource) -> String,
        onDone: (String) -> Unit,
    ) {
        if (!BuildConfig.DEBUG) return
        val source = ScreenSource(reader::snapshot)
        val probeExecutor = ActionExecutor(
            screen = source,
            performer = AndroidActionPerformer(service, indicator),
            gate = gate,
            pause = Pause(::sleep),
            clock = SystemClock::elapsedRealtime,
        )
        val probe = TaskRunner(
            executor = probeExecutor,
            screen = source,
            texts = texts,
            clock = SystemClock::elapsedRealtime,
            confirmer = stepConfirmer,
        )
        probeExecutor.newTask()
        launch(debug = true, work = { work(probe, source) }, crashed = { "crashed" }, describe = { "probe finished" }, onDone = onDone)
    }

    /** "Baştan anlat" (FG-12): the finished steps are said again from the first one. */
    fun retell() = tasks.retell()

    private fun startTask(steps: List<TaskStep>, debug: Boolean, onDone: (TaskOutcome) -> Unit) = launch(
        debug,
        work = { tasks.run(steps) },
        crashed = { TaskOutcome.Stopped(0) },
        describe = { "task $it" }, // content-free toString
        onDone = onDone,
    )

    private fun <T> launch(debug: Boolean, work: () -> T, crashed: () -> T, describe: (T) -> String, onDone: (T) -> Unit) {
        executor.newTask()
        confirmer?.newTask() // UD-3: a "Dur" stays in force for the rest of its own task only
        thread.execute {
            if (debug) debugTaskOpen = true
            val result = try {
                work()
            } catch (e: RuntimeException) {
                SafeLog.event(TAG, "run crashed: ${e.javaClass.simpleName}", SafeLog.Level.ERROR)
                crashed()
            } finally {
                debugTaskOpen = false
            }
            SafeLog.event(TAG, describe(result))
            main.post { onDone(result) }
        }
    }

    fun stop() {
        executor.stop()
        confirmer?.cancel() // an open or about-to-open step question ends with "no" (FG-23, UD-3)
    }

    fun shutdown() {
        stop()
        thread.shutdownNow()
    }

    private fun sleep(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (_: InterruptedException) {
            executor.stop() // service shutting down
            Thread.currentThread().interrupt()
        }
    }

    private companion object {
        const val TAG = "ScreenActions"
    }
}

/** The running service's action runner (null while the service is off); used by the debug screen. */
object ScreenActions {
    @Volatile
    var runner: ScreenActionRunner? = null
        internal set

    /** Screen reader of the running service, for the "Ben yapayım" guide (reads only while a task or guide runs). */
    @Volatile
    var reader: ScreenReader? = null
        internal set

    /** "Ben yapayım" ring overlay of the running service (null while the service is off). */
    @Volatile
    var guide: tr.yasliasistan.app.overlay.TouchTraceOverlay? = null
        internal set
}

/**
 * The app gate of "Sen yap" (G-24): V-14 allowed apps with the bank / payment block on top
 * (FG-60, FG-78, KD-02). Everything else is refused by default; G-48 family settings will pass their list.
 */
internal val AssistantAppPolicy = AppPolicy()
