package tr.yasliasistan.app.session

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.app.listen.MicIndicator
import tr.yasliasistan.app.listen.Microphone
import tr.yasliasistan.app.listen.VoiceInputUi
import tr.yasliasistan.app.listen.VoiceNotice
import tr.yasliasistan.app.overlay.OverlayState
import tr.yasliasistan.core.decision.DecisionCoordinator
import tr.yasliasistan.core.decision.DecisionEngine
import tr.yasliasistan.core.decision.DecisionPhrases
import tr.yasliasistan.core.decision.InstalledApp
import tr.yasliasistan.core.decision.RuleLayer
import tr.yasliasistan.core.dialog.Phrase
import tr.yasliasistan.core.dialog.Scheduler
import tr.yasliasistan.core.risk.BlockingStepConfirmer
import tr.yasliasistan.core.risk.ConfirmPort
import tr.yasliasistan.core.risk.ConfirmQuestion
import tr.yasliasistan.core.risk.Risk
import tr.yasliasistan.core.risk.RiskReason
import tr.yasliasistan.core.risk.StepConfirmRequest
import tr.yasliasistan.speech.tts.Speaker
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * G-26 voice answer (FG-72, FG-73, NFG-07): a "Sen yap" step question is answered by a spoken
 * "evet"/"hayır" as well as by the buttons. Only an explicit, complete "evet" confirms; "hayır",
 * unclear answers, partial transcripts and silence never do.
 */
class StepAnswerSessionTest {

    private val mic = FakeMic()
    private val session = AssistantSession(
        scheduler = NoScheduler,
        decisions = DecisionCoordinator(DecisionEngine(RuleLayer(emptyList())), Phrases),
        background = object : Background {
            override fun <T> run(work: () -> T, deliver: (T) -> Unit) = deliver(work())
        },
        speaker = SilentSpeaker,
        texts = Texts,
        ports = NoPorts,
        microphoneFactory = { ui -> mic.also { it.ui = ui } },
        clock = { 0L },
    )
    private val port = FakePort()
    private val pool = Executors.newSingleThreadExecutor()

    @After
    fun tearDown() {
        pool.shutdownNow()
    }

    private fun confirmer(timeoutMs: Long = 5_000) = BlockingStepConfirmer(
        port,
        timeoutMs = timeoutMs,
        minGapMs = 0,
        secondListenMs = 0,
        speechMaxMs = 1_000,
    )

    private fun ask(confirmer: BlockingStepConfirmer, risk: Risk = Risk.MEDIUM): Future<Boolean> =
        pool.submit<Boolean> { confirmer.confirm(StepConfirmRequest(risk, setOf(RiskReason.BASELINE), "Gönder", null)) }

    /** The question [expected] has been said: as the service does, the answer microphone opens. */
    private fun questionSaid(confirmer: BlockingStepConfirmer, expected: ConfirmQuestion) {
        assertEquals(expected, port.asked.poll(2, TimeUnit.SECONDS))
        session.onStepQuestionShown()
        confirmer.spoken(expected)
        assertTrue(session.listenForStepAnswer(confirmer::submit))
    }

    private fun Future<Boolean>.answer(): Boolean = get(3, TimeUnit.SECONDS)

    @Test
    fun spokenYesConfirms() {
        val c = confirmer()
        val result = ask(c)
        questionSaid(c, ConfirmQuestion.FIRST)
        mic.hear("evet")
        assertTrue(result.answer())
        assertEquals(listOf(true), port.closed)
    }

    @Test
    fun spokenNoCancels() {
        val c = confirmer()
        val result = ask(c)
        questionSaid(c, ConfirmQuestion.FIRST)
        mic.hear("hayır")
        assertFalse(result.answer())
    }

    @Test
    fun spokenDurCancels() {
        val c = confirmer()
        val result = ask(c)
        questionSaid(c, ConfirmQuestion.FIRST)
        mic.hear("dur")
        assertFalse(result.answer())
    }

    @Test
    fun unclearAnswerIsAskedOnceThenCancels() {
        val c = confirmer()
        val result = ask(c)
        questionSaid(c, ConfirmQuestion.FIRST)
        mic.hear("tamam") // a soft assent is not a yes for a Medium/High step
        questionSaid(c, ConfirmQuestion.AGAIN)
        mic.hear("bilmiyorum")
        assertFalse(result.answer())
    }

    @Test
    fun partialTranscriptNeverConfirms() {
        val c = confirmer(timeoutMs = 200)
        val result = ask(c)
        questionSaid(c, ConfirmQuestion.FIRST)
        mic.hear("evet", partialOnly = true) // UD-4 D-5: ignored, the microphone listens again
        mic.hear("evet", partialOnly = true)
        assertEquals(1 + MAX_STEP_ANSWER_REOPENS, mic.answerStarts)
        repeat(MAX_STEP_ANSWER_REOPENS + 1) { mic.nothing() }
        assertFalse(result.answer())
        assertTrue("no AGAIN question was used up", port.asked.isEmpty())
    }

    @Test
    fun partialTranscriptThenFinalYesConfirms() {
        val c = confirmer()
        val result = ask(c)
        questionSaid(c, ConfirmQuestion.FIRST)
        mic.hear("evet", partialOnly = true)
        mic.hear("evet")
        assertTrue(result.answer())
    }

    @Test
    fun silenceTimesOutAsNo() {
        val c = confirmer(timeoutMs = 200)
        val result = ask(c)
        questionSaid(c, ConfirmQuestion.FIRST)
        repeat(MAX_STEP_ANSWER_REOPENS + 2) { mic.nothing() } // the microphone gives up, the timeout says "no"
        assertEquals(1 + MAX_STEP_ANSWER_REOPENS, mic.answerStarts)
        assertFalse(result.answer())
    }

    @Test
    fun highRiskNeedsTwoSpokenYeses() {
        val c = confirmer()
        val result = ask(c, Risk.HIGH)
        questionSaid(c, ConfirmQuestion.FIRST)
        mic.hear("evet")
        questionSaid(c, ConfirmQuestion.SECOND)
        assertFalse(result.isDone)
        mic.hear("evet")
        assertTrue(result.answer())
    }

    @Test
    fun answerAfterTheQuestionClosedIsNotUsed() {
        val c = confirmer()
        val result = ask(c)
        questionSaid(c, ConfirmQuestion.FIRST)
        c.submit(tr.yasliasistan.core.risk.ConfirmSignal.Tapped(tr.yasliasistan.core.risk.ConfirmButton.NO))
        assertFalse(result.answer())
        session.onStepQuestionClosed()
        assertEquals(1, mic.answerStops)
        assertFalse(c.submit(tr.yasliasistan.core.risk.ConfirmSignal.Heard("evet")))
    }

    @Test
    fun noAnswerMicrophoneMeansButtonsOnly() {
        mic.canAnswer = false
        val c = confirmer()
        val result = ask(c)
        assertEquals(ConfirmQuestion.FIRST, port.asked.poll(2, TimeUnit.SECONDS))
        c.spoken(ConfirmQuestion.FIRST)
        assertFalse(session.listenForStepAnswer(c::submit))
        mic.hear("evet") // a later turn of the dialog is not the step's answer
        c.submit(tr.yasliasistan.core.risk.ConfirmSignal.Tapped(tr.yasliasistan.core.risk.ConfirmButton.NO))
        assertFalse(result.answer())
    }

    // --- Fakes ---

    private class FakePort : ConfirmPort {
        val asked = LinkedBlockingQueue<ConfirmQuestion>()
        val closed = mutableListOf<Boolean>()
        override fun ask(request: StepConfirmRequest, question: ConfirmQuestion) {
            asked.offer(question)
        }
        override fun close(confirmed: Boolean) {
            closed += confirmed
        }
    }

    private class FakeMic : Microphone {
        var ui: VoiceInputUi? = null
        var canAnswer = true
        var answerStarts = 0
        var answerStops = 0
        override fun startTurn() = Unit
        override fun finishTurn() = false
        override fun stop() = Unit
        override fun startAnswerTurn(): Boolean {
            if (!canAnswer) return false
            answerStarts++
            return true
        }
        override fun stopAnswerTurn() {
            answerStops++
        }
        fun hear(text: String, partialOnly: Boolean = false) {
            ui!!.showMic(MicIndicator.CLOSED)
            ui!!.onHeard(text, partialOnly)
        }
        fun nothing() {
            ui!!.showMic(MicIndicator.CLOSED)
            ui!!.onNothingHeard()
        }
    }

    private object NoScheduler : Scheduler {
        override fun schedule(delayMs: Long, action: () -> Unit) = Scheduler.Cancellable { }
    }

    private object SilentSpeaker : Speaker {
        override fun speak(utteranceId: Int, text: String) = Unit
        override fun stop() = Unit
        override fun setListener(listener: Speaker.Listener?) = Unit
    }

    private object NoPorts : SessionPorts {
        override fun render(state: OverlayState) = Unit
        override fun launch(app: InstalledApp) = false
        override fun openTyping() = Unit
        override fun openVoiceSetup() = Unit
        override fun prefetchApps() = Unit
    }

    private object Texts : SessionTexts {
        override fun phrase(phrase: Phrase) = phrase.name
        override fun appOpened(label: String) = label
        override fun notice(notice: VoiceNotice) = notice.name
    }

    private object Phrases : DecisionPhrases {
        override fun openingApp(label: String) = label
        override fun confirmOpenApp(label: String) = label
        override fun chooseApp(labels: List<String>) = ""
        override fun tooManyMatches() = ""
        override fun cannotDoYet() = ""
        override fun cancelled() = ""
    }
}
