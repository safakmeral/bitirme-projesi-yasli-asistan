package tr.yasliasistan.core.risk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.risk.ConfirmQuestion.FIRST
import tr.yasliasistan.core.risk.ConfirmQuestion.SECOND
import tr.yasliasistan.core.screen.Bounds

/** G-26: the blocking confirmer around [StepConfirmFlow]: timeouts, answers, "Dur", closing the question. */
class BlockingStepConfirmerTest {

    /** Answers each question with the signals listed for it, as the user would on the main thread. */
    private inner class FakePort(private val answers: Map<ConfirmQuestion, List<ConfirmSignal>>) : ConfirmPort {
        val asked = ArrayList<ConfirmQuestion>()
        var closed: Boolean? = null
        override fun ask(request: StepConfirmRequest, question: ConfirmQuestion) {
            asked += question
            answers[question].orEmpty().forEach { assertTrue(confirmer.submit(it)) }
        }

        override fun close(confirmed: Boolean) {
            closed = confirmed
        }
    }

    private lateinit var confirmer: BlockingStepConfirmer

    private fun confirmer(port: FakePort, gap: Long = 0) =
        BlockingStepConfirmer(port, timeoutMs = 80, minGapMs = gap, secondListenMs = gap).also { confirmer = it }

    private fun request(risk: Risk) = StepConfirmRequest(risk, setOf(RiskReason.BASELINE), "will", Bounds(0, 0, 10, 10))

    private val yes = ConfirmSignal.Tapped(ConfirmButton.YES)

    @Test
    fun mediumYesConfirmsAndClosesTheQuestion() {
        val port = FakePort(mapOf(FIRST to listOf(yes)))
        assertTrue(confirmer(port).confirm(request(Risk.MEDIUM)))
        assertEquals(listOf(FIRST), port.asked)
        assertEquals(true, port.closed)
        assertFalse(confirmer.pending)
    }

    @Test
    fun silenceTimesOutAsNo() {
        val port = FakePort(emptyMap())
        assertFalse(confirmer(port).confirm(request(Risk.MEDIUM)))
        assertEquals(false, port.closed)
    }

    @Test
    fun highNeedsTheSecondQuestionAnswered() {
        val port = FakePort(mapOf(FIRST to listOf(yes), SECOND to listOf(yes)))
        assertTrue(confirmer(port).confirm(request(Risk.HIGH)))
        assertEquals(listOf(FIRST, SECOND), port.asked)
    }

    @Test
    fun highSingleTapThenSilenceIsNo() {
        val port = FakePort(mapOf(FIRST to listOf(yes)))
        assertFalse(confirmer(port).confirm(request(Risk.HIGH)))
        assertEquals(listOf(FIRST, SECOND), port.asked)
    }

    @Test
    fun highDoubleTapOnTheFirstQuestionIsNo() {
        val port = FakePort(mapOf(FIRST to listOf(yes, yes)))
        assertFalse(confirmer(port, gap = 1_000).confirm(request(Risk.HIGH)))
    }

    /** UD-3: yeses sent before the second question is put are not its answer. */
    @Test
    fun highYesesQueuedBeforeTheSecondQuestionAreNo() {
        val port = FakePort(mapOf(FIRST to listOf(yes, yes)))
        val c = BlockingStepConfirmer(port, timeoutMs = 80, minGapMs = 0, secondListenMs = 1_000).also { confirmer = it }
        assertFalse(c.confirm(request(Risk.HIGH)))
        assertEquals(listOf(FIRST, SECOND), port.asked)
    }

    @Test
    fun wrongTouchesAloneAreNo() {
        val port = FakePort(mapOf(FIRST to List(3) { ConfirmSignal.Tapped(ConfirmButton.ELSEWHERE) }))
        assertFalse(confirmer(port).confirm(request(Risk.HIGH)))
        assertEquals(listOf(FIRST), port.asked)
    }

    @Test
    fun durEndsTheQuestionWithNo() {
        val port = object : ConfirmPort {
            override fun ask(request: StepConfirmRequest, question: ConfirmQuestion) = confirmer.cancel()
            override fun close(confirmed: Boolean) = Unit
        }
        confirmer = BlockingStepConfirmer(port, timeoutMs = 10_000)
        val start = System.nanoTime()
        assertFalse(confirmer.confirm(request(Risk.MEDIUM)))
        assertTrue((System.nanoTime() - start) / 1_000_000 < 5_000) // did not wait for the timeout
    }

    /** UD-3 (FG-23): "Dur" just before the question opens is not lost; the next task asks again. */
    @Test
    fun durJustBeforeTheQuestionOpensIsNoWithoutAsking() {
        val port = FakePort(mapOf(FIRST to listOf(yes)))
        confirmer(port)
        confirmer.cancel() // no question open yet
        assertFalse(confirmer.confirm(request(Risk.MEDIUM)))
        assertFalse(confirmer.confirm(request(Risk.MEDIUM))) // still the same stopped task
        assertTrue(port.asked.isEmpty())
        confirmer.newTask()
        assertTrue(confirmer.confirm(request(Risk.MEDIUM)))
        assertEquals(listOf(FIRST), port.asked)
    }

    /** UD-3 (FG-73, NFG-08): the answer time starts when the question has been said, not when it starts. */
    @Test
    fun answerTimeStartsAfterTheQuestionIsSpoken() {
        val port = object : ConfirmPort {
            override fun ask(request: StepConfirmRequest, question: ConfirmQuestion) {
                Thread {
                    Thread.sleep(400) // the sentence takes longer than the whole answer time
                    confirmer.spoken(question)
                    Thread.sleep(100)
                    confirmer.submit(yes)
                }.start()
            }

            override fun close(confirmed: Boolean) = Unit
        }
        confirmer = BlockingStepConfirmer(port, timeoutMs = 300, minGapMs = 0, secondListenMs = 0, speechMaxMs = 5_000)
        assertTrue(confirmer.confirm(request(Risk.MEDIUM)))
    }

    @Test
    fun noEndOfSpeechStillTimesOutAsNo() {
        val port = object : ConfirmPort {
            override fun ask(request: StepConfirmRequest, question: ConfirmQuestion) = Unit
            override fun close(confirmed: Boolean) = Unit
        }
        confirmer = BlockingStepConfirmer(port, timeoutMs = 100, minGapMs = 0, secondListenMs = 0, speechMaxMs = 200)
        val start = System.nanoTime()
        assertFalse(confirmer.confirm(request(Risk.MEDIUM)))
        val took = (System.nanoTime() - start) / 1_000_000
        assertTrue("took $took ms", took in 250..5_000)
    }

    @Test
    fun answersWithoutAnOpenQuestionAreNotTaken() {
        confirmer(FakePort(emptyMap()))
        assertFalse(confirmer.submit(yes))
    }

    @Test
    fun aLateYesFromAnEarlierQuestionDoesNotCarryOver() {
        val port = FakePort(emptyMap())
        confirmer(port)
        assertFalse(confirmer.confirm(request(Risk.MEDIUM)))
        assertFalse(confirmer.submit(yes)) // after the question closed
        assertFalse(confirmer.confirm(request(Risk.MEDIUM)))
    }

    @Test
    fun requestTextIsNeverPrinted() {
        val r = StepConfirmRequest(Risk.MEDIUM, emptySet(), "Ayşe Test'e gönder", null)
        assertFalse("Ayşe" in r.toString())
    }
}
