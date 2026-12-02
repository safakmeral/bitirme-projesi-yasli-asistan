package tr.yasliasistan.core.risk

import tr.yasliasistan.core.Defaults
import tr.yasliasistan.core.dialog.ConfirmationParser
import tr.yasliasistan.core.dialog.ConfirmationParser.Answer

/** What the user did while a step's confirmation question is open (G-26). */
sealed interface ConfirmSignal {
    /** A spoken or typed answer; [partialOnly]: only an interim transcript arrived (never a yes, NFG-18). */
    data class Heard(val text: String, val partialOnly: Boolean = false) : ConfirmSignal {
        override fun toString() = "Heard(partialOnly=$partialOnly)" // the answer is never printed
    }

    data class Tapped(val button: ConfirmButton) : ConfirmSignal

    /** The question waited [Defaults.CONFIRM_TIMEOUT_MS] with no answer: "no" (FG-73). */
    data object Silence : ConfirmSignal

    /** "Dur" or the session ended. */
    data object Cancelled : ConfirmSignal
}

/** The large labelled buttons (FG-76); [ELSEWHERE] is any other touch, which never confirms. */
enum class ConfirmButton { YES, NO, ELSEWHERE }

/** Which question is said now. */
enum class ConfirmQuestion {
    /** "<what I will do>. Onaylıyor musunuz?" (Medium) / "Dikkat ... Emin misiniz?" (High). */
    FIRST,

    /** The answer was not understood: "Evet mi, hayır mı?" once (docs/SAPMALAR.md 17.11.2026). */
    AGAIN,

    /** High risk only: the second step of the two-step confirmation. */
    SECOND,
}

sealed interface ConfirmStep {
    data class Asking(val question: ConfirmQuestion) : ConfirmStep
    data object Confirmed : ConfirmStep
    data object Declined : ConfirmStep
}

/**
 * Per-step confirmation rules (PLAN G-26; FG-72, FG-73, FG-76, NFG-07). Pure: no timers, no I/O.
 *
 * - Medium: one explicit yes ("evet", "onaylıyorum" or the Evet button).
 * - High: two separate yeses; the second is asked as its own question, and a yes within
 *   [minGapMs] of the first (double tap) is the same touch. The second yes counts only after the
 *   second question was put ([presented]) and [secondListenMs] has passed (UD-3).
 * - Soft assents ("tamam", "olur") and interim transcripts are not a yes here (only Low risk accepts
 *   them, and Low risk is never asked). An unclear answer is asked once more, a second one is "no".
 * - "No", silence and "Dur" are "no". A touch outside the buttons changes nothing.
 */
class StepConfirmFlow(
    val risk: Risk,
    private val clock: () -> Long,
    private val minGapMs: Long = Defaults.HIGH_CONFIRM_GAP_MS,
    private val secondListenMs: Long = Defaults.HIGH_SECOND_LISTEN_MS,
) {
    /** When the SECOND question was put to the user (shown + started speaking); null = not yet. */
    private var secondAt: Long? = null

    /**
     * UD-3 (FG-76): the question [question] is now shown and said. A second High yes counts only
     * [secondListenMs] after this, so presses made before the second question never confirm.
     */
    fun presented(question: ConfirmQuestion) {
        if (question == ConfirmQuestion.SECOND && secondAt == null) secondAt = clock()
    }
    init {
        require(risk.needsConfirmation) { "Low risk is told and done, never asked (FG-71)" }
    }

    private val yesNeeded = if (risk == Risk.HIGH) 2 else 1
    private var yeses = 0
    private var lastYesAt = 0L
    private var unclear = 0

    var state: ConfirmStep = ConfirmStep.Asking(ConfirmQuestion.FIRST)
        private set

    fun on(signal: ConfirmSignal): ConfirmStep {
        val now = state
        if (now !is ConfirmStep.Asking) return now
        state = when (signal) {
            ConfirmSignal.Silence, ConfirmSignal.Cancelled -> ConfirmStep.Declined
            is ConfirmSignal.Tapped -> when (signal.button) {
                ConfirmButton.YES -> yes(now)
                ConfirmButton.NO -> ConfirmStep.Declined
                ConfirmButton.ELSEWHERE -> now
            }
            // UD-4 D-5: an interim transcript never confirms and never uses up the one "again"
            // question; it is ignored (a heard "hayır" still declines, the safe side).
            is ConfirmSignal.Heard -> when (spoken(signal)) {
                Answer.YES -> yes(now)
                Answer.NO -> ConfirmStep.Declined
                Answer.SOFT_YES, Answer.UNCLEAR -> if (signal.partialOnly) now else notUnderstood()
            }
        }
        return state
    }

    private fun spoken(heard: ConfirmSignal.Heard): Answer = when (val a = ConfirmationParser.parse(heard.text)) {
        Answer.YES -> if (heard.partialOnly) Answer.UNCLEAR else Answer.YES
        Answer.SOFT_YES -> Answer.UNCLEAR
        Answer.NO, Answer.UNCLEAR -> a
    }

    private fun yes(now: ConfirmStep.Asking): ConfirmStep {
        val at = clock()
        if (yeses > 0) {
            if (at - lastYesAt < minGapMs) return now // double tap: the same touch
            val asked = secondAt ?: return now // the second question was not put yet
            if (at - asked < secondListenMs) return now // pressed before the question could be heard
        }
        yeses++
        lastYesAt = at
        return if (yeses >= yesNeeded) ConfirmStep.Confirmed else ConfirmStep.Asking(ConfirmQuestion.SECOND)
    }

    private fun notUnderstood(): ConfirmStep =
        if (unclear++ == 0) ConfirmStep.Asking(ConfirmQuestion.AGAIN) else ConfirmStep.Declined
}
