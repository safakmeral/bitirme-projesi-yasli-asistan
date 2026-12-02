package tr.yasliasistan.core.risk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.risk.ConfirmButton.ELSEWHERE
import tr.yasliasistan.core.risk.ConfirmButton.NO
import tr.yasliasistan.core.risk.ConfirmButton.YES
import tr.yasliasistan.core.risk.ConfirmQuestion.AGAIN
import tr.yasliasistan.core.risk.ConfirmQuestion.SECOND
import tr.yasliasistan.core.risk.ConfirmSignal.Heard
import tr.yasliasistan.core.risk.ConfirmSignal.Tapped
import tr.yasliasistan.core.risk.ConfirmStep.Asking
import tr.yasliasistan.core.risk.ConfirmStep.Confirmed
import tr.yasliasistan.core.risk.ConfirmStep.Declined

/** G-26 confirmation rules: no action without a yes at any level; silence = no; one tap never confirms High. */
class StepConfirmFlowTest {
    private var now = 0L
    private fun flow(risk: Risk) = StepConfirmFlow(risk, clock = { now }, minGapMs = 1_000, secondListenMs = 2_000)

    @Test(expected = IllegalArgumentException::class)
    fun lowRiskIsNeverAsked() {
        flow(Risk.LOW)
    }

    // --- Medium: one clear yes ---

    @Test
    fun mediumOneYesButtonConfirms() = assertEquals(Confirmed, flow(Risk.MEDIUM).on(Tapped(YES)))

    @Test
    fun mediumSpokenEvetOrOnayliyorumConfirms() {
        assertEquals(Confirmed, flow(Risk.MEDIUM).on(Heard("Evet")))
        assertEquals(Confirmed, flow(Risk.MEDIUM).on(Heard("onaylıyorum")))
    }

    @Test
    fun silenceIsNoAtEveryLevel() {
        for (risk in listOf(Risk.MEDIUM, Risk.HIGH)) assertEquals(Declined, flow(risk).on(ConfirmSignal.Silence))
        val half = flow(Risk.HIGH)
        half.on(Tapped(YES))
        assertEquals(Declined, half.on(ConfirmSignal.Silence)) // silence after the first yes is still no
    }

    @Test
    fun noAndStopAreNo() {
        assertEquals(Declined, flow(Risk.MEDIUM).on(Tapped(NO)))
        assertEquals(Declined, flow(Risk.MEDIUM).on(Heard("hayır")))
        assertEquals(Declined, flow(Risk.MEDIUM).on(Heard("evet değil")))
        assertEquals(Declined, flow(Risk.HIGH).on(ConfirmSignal.Cancelled))
    }

    @Test
    fun softAssentIsNotAYesForMediumOrHigh() {
        val f = flow(Risk.MEDIUM)
        assertEquals(Asking(AGAIN), f.on(Heard("tamam")))
        assertEquals(Declined, f.on(Heard("olur"))) // second unclear answer: no
    }

    @Test
    fun interimTranscriptYesIsNotAYesAndIsIgnored() {
        val f = flow(Risk.MEDIUM)
        assertEquals(Asking(ConfirmQuestion.FIRST), f.on(Heard("evet", partialOnly = true)))
        assertEquals(Asking(ConfirmQuestion.FIRST), f.on(Heard("evet", partialOnly = true)))
        assertEquals(Confirmed, f.on(Heard("evet"))) // the final transcript decides
    }

    @Test
    fun interimTranscriptNoStillDeclines() {
        assertEquals(Declined, flow(Risk.MEDIUM).on(Heard("hayır", partialOnly = true)))
    }

    @Test
    fun unclearIsAskedOnceThenYesWorks() {
        val f = flow(Risk.MEDIUM)
        assertEquals(Asking(AGAIN), f.on(Heard("bilmem ki")))
        assertEquals(Confirmed, f.on(Heard("evet")))
    }

    @Test
    fun aTouchOutsideTheButtonsIsNotAYes() {
        val f = flow(Risk.MEDIUM)
        assertEquals(Asking(ConfirmQuestion.FIRST), f.on(Tapped(ELSEWHERE)))
        assertEquals(Declined, f.on(ConfirmSignal.Silence))
    }

    // --- High: two-step yes ---

    @Test
    fun highOneYesOnlyReachesTheSecondQuestion() {
        val f = flow(Risk.HIGH)
        assertEquals(Asking(SECOND), f.on(Tapped(YES)))
        assertFalse(f.state == Confirmed)
    }

    @Test
    fun highTwoSeparateYesesConfirm() {
        val f = flow(Risk.HIGH)
        f.on(Tapped(YES))
        f.presented(SECOND)
        now += 2_000
        assertEquals(Confirmed, f.on(Heard("evet")))
    }

    /** UD-3 (FG-76): two presses >1 s apart, but before the second question was said, never confirm High. */
    @Test
    fun highSecondYesBeforeTheSecondQuestionIsHeardDoesNotCount() {
        val f = flow(Risk.HIGH)
        f.on(Tapped(YES))
        now += 1_100 // second question not presented yet
        assertEquals(Asking(SECOND), f.on(Tapped(YES)))
        f.presented(SECOND)
        now += 1_100 // still within the second question's listening start
        assertEquals(Asking(SECOND), f.on(Tapped(YES)))
        now += 1_000
        assertEquals(Confirmed, f.on(Tapped(YES)))
    }

    @Test
    fun highDoubleTapIsOneTouch() {
        val f = flow(Risk.HIGH)
        f.on(Tapped(YES))
        now += 150 // the finger bounced
        assertEquals(Asking(SECOND), f.on(Tapped(YES)))
        assertEquals(Declined, f.on(ConfirmSignal.Silence))
    }

    @Test
    fun highWrongTouchesNeverAddUp() {
        val f = flow(Risk.HIGH)
        repeat(5) { f.on(Tapped(ELSEWHERE)) }
        assertEquals(Asking(ConfirmQuestion.FIRST), f.state)
        f.on(Tapped(YES))
        now += 2_000
        f.on(Tapped(ELSEWHERE))
        assertEquals(Asking(SECOND), f.state)
    }

    @Test
    fun highNoOnTheSecondQuestionIsNo() {
        val f = flow(Risk.HIGH)
        f.on(Tapped(YES))
        f.presented(SECOND)
        now += 2_000
        assertEquals(Declined, f.on(Tapped(NO)))
    }

    @Test
    fun answersAfterTheEndChangeNothing() {
        val f = flow(Risk.MEDIUM)
        f.on(Tapped(NO))
        assertEquals(Declined, f.on(Tapped(YES)))
    }

    @Test
    fun heardTextIsNeverPrinted() {
        assertTrue("Ayşe" !in Heard("evet Ayşe").toString())
    }
}
