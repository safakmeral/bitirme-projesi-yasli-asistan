package tr.yasliasistan.core.risk

import tr.yasliasistan.core.Defaults
import tr.yasliasistan.core.screen.Bounds
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * One Medium or High step waiting for the user's yes (G-26). [intent] is the spoken
 * "what I will do" sentence (names only, V-23); [target] is the element to highlight (FG-72).
 */
data class StepConfirmRequest(
    val risk: Risk,
    val reasons: Set<RiskReason>,
    val intent: String,
    val target: Bounds?,
) {
    override fun toString() = "StepConfirmRequest(risk=$risk, reasons=$reasons)" // no names
}

/**
 * Asks the user before a Medium or High step of a "Sen yap" task. Blocking: called on the task's
 * worker thread; true only on an explicit confirmation ([StepConfirmFlow]).
 */
fun interface StepConfirmer {
    fun confirm(request: StepConfirmRequest): Boolean

    companion object {
        /** No way to ask (no overlay): a Medium or High step is never done (NFG-07). */
        val DENY = StepConfirmer { false }
    }
}

/** Shows and closes the step question; called on the worker thread, must return at once. */
interface ConfirmPort {
    /** Say [question] for [request], show the Evet/Hayır buttons and highlight the target. */
    fun ask(request: StepConfirmRequest, question: ConfirmQuestion)

    /** The question is over (buttons and highlight go away). */
    fun close(confirmed: Boolean)
}

/**
 * [StepConfirmer] on top of a [ConfirmPort]: the user's answers arrive through [submit] (main
 * thread), each question waits [timeoutMs] and silence is "no" (FG-73, V-07). [cancel] ("Dur")
 * ends an open question with "no" and keeps every later question of the task from being put
 * until [newTask] (UD-3: a "Dur" just before a question opens is not lost).
 *
 * UD-3 (FG-73, NFG-08): with [speechMaxMs] > 0 the [timeoutMs] wait starts when the port reports
 * through [spoken] that the question's sentence has been said, so a slow High sentence does not eat
 * the answer time; without that report it starts at the latest [speechMaxMs] after the question.
 */
class BlockingStepConfirmer(
    private val port: ConfirmPort,
    private val timeoutMs: Long = Defaults.CONFIRM_TIMEOUT_MS,
    private val minGapMs: Long = Defaults.HIGH_CONFIRM_GAP_MS,
    private val secondListenMs: Long = Defaults.HIGH_SECOND_LISTEN_MS,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val speechMaxMs: Long = 0,
) : StepConfirmer {
    /** [ConfirmSignal]s from the user, plus [Spoken] marks from the port. */
    private val signals = LinkedBlockingQueue<Any>()

    private class Spoken(val question: ConfirmQuestion)

    /** True while a question is open: the Evet/Hayır buttons answer it, not the dialog. */
    @Volatile
    var pending: Boolean = false
        private set

    /** "Dur" was said in this task: no question is put any more (FG-23). */
    @Volatile
    private var cancelled: Boolean = false

    /** Delivers the user's answer; false when no question is open (the caller handles it). */
    fun submit(signal: ConfirmSignal): Boolean {
        if (!pending) return false
        signals.offer(signal)
        return true
    }

    /** The sentence of [question] has been said (or cut short): its answer wait starts now. Any thread. */
    fun spoken(question: ConfirmQuestion) {
        if (pending) signals.offer(Spoken(question))
    }

    /** "Dur": the open question ends with "no", and so does any question this task would still put. */
    fun cancel() {
        cancelled = true // set before reading [pending]; [confirm] sets pending before reading this
        if (pending) signals.offer(ConfirmSignal.Cancelled)
    }

    /** A new task starts: an earlier "Dur" no longer applies. */
    fun newTask() {
        cancelled = false
    }

    override fun confirm(request: StepConfirmRequest): Boolean {
        if (!request.risk.needsConfirmation) return true
        if (cancelled) return false
        signals.clear()
        val flow = StepConfirmFlow(request.risk, clock, minGapMs, secondListenMs)
        var confirmed = false
        pending = true
        if (cancelled) { // "Dur" arrived between the check above and opening the question
            pending = false
            signals.clear()
            return false
        }
        try {
            var asking = ConfirmQuestion.FIRST
            port.ask(request, asking)
            var deadline = clock() + speechMaxMs + timeoutMs
            while (true) {
                val wait = deadline - clock()
                val item = if (wait <= 0) ConfirmSignal.Silence else signals.poll(wait, TimeUnit.MILLISECONDS) ?: ConfirmSignal.Silence
                if (item is Spoken) {
                    if (item.question == asking) deadline = clock() + timeoutMs // answer time starts after the sentence
                    continue
                }
                val signal = item as ConfirmSignal
                val before = flow.state
                when (val next = flow.on(signal)) {
                    ConfirmStep.Confirmed -> {
                        confirmed = true
                        return true
                    }
                    ConfirmStep.Declined -> return false
                    is ConfirmStep.Asking -> if (next != before) {
                        asking = next.question
                        port.ask(request, next.question)
                        flow.presented(next.question) // UD-3: earlier presses are not its answer
                        deadline = clock() + speechMaxMs + timeoutMs // each new question gets its own wait
                    }
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return false
        } finally {
            pending = false
            signals.clear()
            port.close(confirmed)
        }
    }
}
