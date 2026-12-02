package tr.yasliasistan.core.action

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.ActionFixtures.BANK
import tr.yasliasistan.core.action.ActionFixtures.SETTINGS
import tr.yasliasistan.core.action.ActionFixtures.el
import tr.yasliasistan.core.action.ActionFixtures.screen
import tr.yasliasistan.core.risk.BlockingStepConfirmer
import tr.yasliasistan.core.risk.ConfirmButton
import tr.yasliasistan.core.risk.ConfirmPort
import tr.yasliasistan.core.risk.ConfirmQuestion
import tr.yasliasistan.core.risk.ConfirmSignal
import tr.yasliasistan.core.risk.Risk
import tr.yasliasistan.core.risk.StepConfirmRequest
import tr.yasliasistan.core.risk.StepConfirmer
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.screen.ScreenWindow
import tr.yasliasistan.core.screen.WindowKind

/**
 * G-26 with made-up screens: every step (rule, recipe or language-model plan) is rated before it
 * runs; nothing Medium/High happens without a yes; sensitive fields go to the user.
 */
class TaskRunnerRiskGateTest {
    private var current: ScreenSnapshot = screen()
    private val source = ScreenSource { current }
    private val performer = RecordingPerformer()
    private val time = FakeTime()
    private val executor = ActionExecutor(source, performer, gate = { it == SETTINGS || it == BANK }, pause = time, clock = { time.now })
    private val asked = ArrayList<StepConfirmRequest>()

    private fun runner(confirmer: StepConfirmer) = TaskRunner(
        executor = executor,
        screen = source,
        texts = FakeStepTexts,
        clock = { time.now },
        confirmer = { r -> asked += r; confirmer.confirm(r) },
    )

    /** One unverified tap on [element], as a saved recipe or a model plan would give it. */
    private fun tapStep(element: tr.yasliasistan.core.screen.ScreenElement) =
        TaskStep(StepPlanner.fixed(ScreenAction.Tap(ElementRef.of(element))), explore = null, verify = false)

    private val send = el(1, "Gönder", Bounds(0, 300, 1080, 420))
    private val delete = el(1, "Sil", Bounds(0, 420, 1080, 540))
    private val display = el(1, "Ekran", Bounds(0, 540, 1080, 660))

    @Test
    fun lowStepIsDoneWithoutAQuestion() {
        current = screen(display)
        val outcome = runner(StepConfirmer.DENY).run(listOf(tapStep(display)))
        assertTrue(outcome is TaskOutcome.Completed)
        assertEquals(listOf("tap:1"), performer.calls)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun noWayToAskMeansMediumIsNotDone() {
        current = screen(send)
        val outcome = TaskRunner(executor, source, FakeStepTexts, { time.now }).run(listOf(tapStep(send)))
        outcome as TaskOutcome.Declined
        assertEquals("declined", outcome.message)
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun mediumAsksWithTheIntentAndHighlightsTheTarget() {
        current = screen(send)
        val outcome = runner { true }.run(listOf(tapStep(send)))
        assertTrue(outcome is TaskOutcome.Completed)
        assertEquals(listOf("tap:1"), performer.calls)
        val r = asked.single()
        assertEquals(Risk.MEDIUM, r.risk)
        assertEquals("will:tap:Gönder", r.intent)
        assertEquals(send.bounds, r.target)
    }

    @Test
    fun noAnswerAtAnyLevelMeansNothingIsDone() {
        for (element in listOf(send, delete)) {
            current = screen(element)
            val outcome = runner { false }.run(listOf(tapStep(element)))
            assertTrue(outcome is TaskOutcome.Declined)
        }
        assertTrue(performer.calls.isEmpty())
        assertEquals(listOf(Risk.MEDIUM, Risk.HIGH), asked.map { it.risk })
    }

    @Test
    fun laterStepsDoNotRunAfterANo() {
        val send2 = el(2, "Gönder", Bounds(0, 300, 1080, 420))
        current = screen(display, send2)
        val outcome = runner { false }.run(listOf(tapStep(display), tapStep(send2), tapStep(display)))
        outcome as TaskOutcome.Declined
        assertEquals(1, outcome.stepsDone)
        assertEquals(listOf("tap:1"), performer.calls)
    }

    // --- UD-3: the screen is rated again after the yes (TOCTOU) ---

    @Test
    fun riskRiseDuringTheQuestionIsAskedAgain() {
        current = screen(send)
        val warning = el(2, "Bu işlem geri alınamaz", Bounds(0, 100, 1080, 200), clickable = false)
        var answers = 0
        val outcome = runner {
            answers++
            current = screen(send, warning) // an irreversible-change warning appears while the user answers
            answers == 1 // yes to the Medium question, no to the High one
        }.run(listOf(tapStep(send)))
        assertTrue(outcome is TaskOutcome.Declined)
        assertTrue(performer.calls.isEmpty())
        assertEquals(listOf(Risk.MEDIUM, Risk.HIGH), asked.map { it.risk })
    }

    @Test
    fun targetChangedDuringTheQuestionIsNotTouched() {
        current = screen(send)
        val outcome = runner {
            current = screen(el(1, "Gönder", Bounds(0, 900, 1080, 1020))) // the button moved
            true
        }.run(listOf(tapStep(send)))
        assertTrue(outcome is TaskOutcome.NeedsUser)
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun sameScreenAfterTheYesIsDoneOnce() {
        current = screen(send)
        val outcome = runner { true }.run(listOf(tapStep(send)))
        assertTrue(outcome is TaskOutcome.Completed)
        assertEquals(1, asked.size)
    }

    @Test
    fun durDuringTheQuestionStopsTheTask() {
        current = screen(send)
        val outcome = runner { executor.stop(); true }.run(listOf(tapStep(send)))
        assertTrue(outcome is TaskOutcome.Stopped)
        assertTrue(performer.calls.isEmpty())
    }

    // --- Sensitive fields (FG-77, NFG-06) ---

    @Test
    fun passwordFieldGoesToTheUserWithTheReason() {
        val password = el(1, "Şifre", Bounds(0, 300, 1080, 420), role = ElementRole.PASSWORD_FIELD, editable = true, secret = true)
        current = screen(password)
        val outcome = runner { true }.run(listOf(tapStep(password)))
        outcome as TaskOutcome.HandedOver
        assertEquals(HandOverReason.SECRET_FIELD, outcome.reason)
        assertEquals("handOver:secret_field", outcome.message)
        assertTrue(performer.calls.isEmpty())
        assertTrue(asked.isEmpty()) // not even a yes lets the assistant type there
    }

    @Test
    fun paymentAndIdentityFieldsGoToTheUser() {
        for (label in listOf("Kart numarası", "IBAN", "TC kimlik no", "Tutar")) {
            val field = el(1, label, Bounds(0, 300, 1080, 420), role = ElementRole.TEXT_FIELD, editable = true)
            current = screen(field)
            val typed = runner { true }.run(listOf(TaskStep(StepPlanner.fixed(ScreenAction.TypeText(ElementRef.of(field), "1")), explore = null)))
            assertEquals(label, "sensitive", (typed as TaskOutcome.HandedOver).message)
            val touched = runner { true }.run(listOf(tapStep(field)))
            assertEquals(label, "sensitive", (touched as TaskOutcome.HandedOver).message)
        }
        assertTrue(performer.calls.isEmpty())
        assertTrue(asked.isEmpty())
    }

    @Test
    fun ordinaryTextFieldIsMediumNotHandedOver() {
        val message = el(1, "Mesaj", Bounds(0, 300, 1080, 420), role = ElementRole.TEXT_FIELD, editable = true)
        current = screen(message)
        val outcome = runner { false }.run(listOf(TaskStep(StepPlanner.fixed(ScreenAction.TypeText(ElementRef.of(message), "merhaba")), explore = null)))
        assertTrue(outcome is TaskOutcome.Declined)
        assertEquals(Risk.MEDIUM, asked.single().risk)
    }

    @Test
    fun bankAppIsRefusedWithoutAQuestion() {
        val pay = el(1, "Hesaplar", Bounds(0, 300, 1080, 420), pkg = BANK)
        current = screen(pay, pkg = BANK)
        val outcome = runner { true }.run(listOf(tapStep(pay)))
        outcome as TaskOutcome.Refused
        assertEquals(RefusalReason.BANK_APP_BLOCKED, outcome.reason)
        assertTrue(performer.calls.isEmpty())
        assertTrue(asked.isEmpty())
    }

    // --- G-27: verification code and scam screens (FG-79, FG-81) ---

    @Test
    fun verificationCodeScreenIsRefusedEvenWithAYes() {
        val ok = el(1, "Devam", Bounds(0, 300, 1080, 420))
        current = screen(ok, el(2, "Doğrulama kodu: kimseyle paylaşmayın", Bounds(0, 100, 1080, 200), clickable = false))
        val outcome = runner { true }.run(listOf(tapStep(ok)))
        outcome as TaskOutcome.Refused
        assertEquals(RefusalReason.VERIFICATION_CODE_SCREEN, outcome.reason)
        assertTrue(performer.calls.isEmpty())
        assertTrue(asked.isEmpty()) // not asked: no answer may allow it
    }

    @Test
    fun codeAppearingWhileAskingIsRefused() {
        current = screen(send)
        val code = el(2, "WhatsApp kodunuz: 112-233", Bounds(0, 100, 1080, 200), clickable = false)
        val outcome = runner { current = screen(send, code); true }.run(listOf(tapStep(send)))
        outcome as TaskOutcome.Refused
        assertEquals(RefusalReason.VERIFICATION_CODE_SCREEN, outcome.reason)
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun noSearchScrollOnACodeScreen() {
        current = screen(el(1, "Tek kullanımlık şifreniz", Bounds(0, 100, 1080, 200), clickable = false))
        val missing = TaskStep(StepPlanner { null }, explore = ScrollDirection.DOWN)
        val outcome = runner { true }.run(listOf(missing))
        assertEquals(RefusalReason.VERIFICATION_CODE_SCREEN, (outcome as TaskOutcome.Refused).reason)
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun scamScreensAreRefusedWithAWarning() {
        for (text in listOf("Telefonunuzda 3 virüs tespit edildi!", "Tebrikler! Hediye kazandınız", "Hesabınız askıya alındı")) {
            val close = el(1, "Hemen temizle", Bounds(0, 300, 1080, 420))
            current = screen(close, el(2, text, Bounds(0, 100, 1080, 200), clickable = false))
            val outcome = runner { true }.run(listOf(tapStep(close)))
            assertEquals(text, RefusalReason.SCAM_SCREEN, (outcome as TaskOutcome.Refused).reason)
        }
        assertTrue(performer.calls.isEmpty())
        assertTrue(asked.isEmpty())
    }

    @Test
    fun sequencePathRefusesCodeScreensToo() {
        val ok = el(1, "Devam", Bounds(0, 300, 1080, 420))
        current = screen(ok, el(2, "Doğrulama kodunuz geldi", Bounds(0, 100, 1080, 200), clickable = false))
        val result = executor.runActions(listOf(ScreenAction.Back))
        assertEquals(RefusalReason.VERIFICATION_CODE_SCREEN, result.last.refusal)
        assertTrue(performer.calls.isEmpty())
    }

    // --- End to end with the real confirmer ---

    /** Port that taps the given buttons when each question is shown. */
    private fun confirmerTapping(vararg perQuestion: List<ConfirmButton>): BlockingStepConfirmer {
        lateinit var c: BlockingStepConfirmer
        var n = 0
        val port = object : ConfirmPort {
            override fun ask(request: StepConfirmRequest, question: ConfirmQuestion) {
                perQuestion.getOrNull(n++)?.forEach { c.submit(ConfirmSignal.Tapped(it)) }
            }

            override fun close(confirmed: Boolean) = Unit
        }
        c = BlockingStepConfirmer(port, timeoutMs = 80, minGapMs = 0, secondListenMs = 0)
        return c
    }

    @Test
    fun oneWrongYesTapDoesNotDeleteAnything() {
        current = screen(delete)
        val outcome = runner(confirmerTapping(listOf(ConfirmButton.YES))).run(listOf(tapStep(delete)))
        assertTrue(outcome is TaskOutcome.Declined)
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun twoStepYesDeletes() {
        current = screen(delete)
        val outcome = runner(confirmerTapping(listOf(ConfirmButton.YES), listOf(ConfirmButton.YES))).run(listOf(tapStep(delete)))
        assertTrue(outcome is TaskOutcome.Completed)
        assertEquals(listOf("tap:1"), performer.calls)
    }

    @Test
    fun silenceOnMediumSendsNothing() {
        current = screen(send)
        val outcome = runner(confirmerTapping()).run(listOf(tapStep(send)))
        assertTrue(outcome is TaskOutcome.Declined)
        assertTrue(performer.calls.isEmpty())
    }

    // --- G-28: pop-ups and overlays that are not part of the task (FG-80) ---

    /** [base] with a window of [pkg] of [kind] on top of the app in front. */
    private fun withWindow(base: ScreenSnapshot, pkg: String, kind: WindowKind = WindowKind.APPLICATION) =
        base.copy(windows = base.windows + ScreenWindow(7, kind, pkg, active = false))

    @Test
    fun popUpAfterAStepStopsTheTask() {
        current = screen(display)
        val popup = withWindow(screen(display), "com.example.cleaner")
        performer.onCall = { current = popup }
        val outcome = runner { true }.run(listOf(tapStep(display), tapStep(display)))
        outcome as TaskOutcome.NeedsUser
        assertEquals(StepProblem.UNEXPECTED_WINDOW, outcome.problem)
        assertEquals("notPartOfTask", outcome.message)
        assertEquals(listOf("tap:1"), performer.calls) // the second step never ran
    }

    @Test
    fun popUpWhileAskingMeansNothingIsDone() {
        current = screen(send)
        val outcome = runner { current = withWindow(screen(send), "com.example.prize", WindowKind.SYSTEM); true }.run(listOf(tapStep(send)))
        assertEquals(StepProblem.UNEXPECTED_WINDOW, (outcome as TaskOutcome.NeedsUser).problem)
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun keyboardSystemUiAndKnownWindowsAreNotPopUps() {
        current = screen(display)
        val busy = withWindow(withWindow(withWindow(screen(display), "com.example.keyboard", WindowKind.INPUT_METHOD), "com.android.systemui", WindowKind.SYSTEM), SETTINGS)
        performer.onCall = { current = busy }
        val outcome = runner { true }.run(listOf(tapStep(display), tapStep(display)))
        assertTrue(outcome is TaskOutcome.Completed)
        assertEquals(listOf("tap:1", "tap:1"), performer.calls)
    }

    @Test
    fun windowsOnTheScreenAtTheStartBelongToTheTask() {
        current = withWindow(screen(display), "com.example.edgepanel", WindowKind.SYSTEM)
        val outcome = runner { true }.run(listOf(tapStep(display)))
        assertTrue(outcome is TaskOutcome.Completed)
    }

    @Test
    fun theStepsOwnAppIsExpected() {
        val other = "com.example.share"
        current = withWindow(screen(display), other)
        val outcome = TaskRunner(executor, source, FakeStepTexts, { time.now }).run(
            listOf(TaskStep(StepPlanner.fixed(ScreenAction.Tap(ElementRef.of(display))), explore = null, verify = false, inPackage = SETTINGS)),
        )
        assertTrue(outcome is TaskOutcome.Completed)
    }
}
