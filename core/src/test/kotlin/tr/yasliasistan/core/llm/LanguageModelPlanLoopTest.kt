package tr.yasliasistan.core.llm

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.RefusalReason
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.StepProblem
import tr.yasliasistan.core.action.TaskOutcome
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.cloud.CloudClient
import tr.yasliasistan.core.cloud.CloudFixtures
import tr.yasliasistan.core.cloud.FakeTransport
import tr.yasliasistan.core.cloud.SwitchGate
import tr.yasliasistan.core.decision.Action
import tr.yasliasistan.core.decision.Command
import tr.yasliasistan.core.decision.Decision
import tr.yasliasistan.core.decision.DecisionEngine
import tr.yasliasistan.core.decision.DecisionSource
import tr.yasliasistan.core.decision.Rule
import tr.yasliasistan.core.decision.RuleLayer
import tr.yasliasistan.core.masking.MaskingSession
import tr.yasliasistan.core.risk.Risk
import tr.yasliasistan.core.risk.RiskClassifier
import tr.yasliasistan.core.risk.StepConfirmRequest
import tr.yasliasistan.core.risk.StepConfirmer
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.screen.TextKind

/** G-38: planning loop with a fake language model (fake HTTP) and a fake "Sen yap" executor. */
class LanguageModelPlanLoopTest {

    private val gate = SwitchGate()
    private var snapshot: ScreenSnapshot? = CloudFixtures.settingsHome
    private val asked = mutableListOf<StepConfirmRequest>()

    private object Phrases : LlmPhrases {
        override fun noConsent() = "IZIN_YOK"
        override fun notConfigured() = "KURULU_DEGIL"
        override fun quotaExhausted() = "DOLU"
        override fun unavailable() = "ULASAMADIM"
        override fun unauthorized() = "KOD"
        override fun privateData() = "GIZLI"
        override fun notUnderstood() = "ANLAMADIM"
        override fun planNotRunnable() = "PLAN_YOK"
        override fun unsurePlan(readback: String) = "EMIN_DEGILIM:$readback"
        override fun planDeclined() = "YAPMADIM"
        override fun confirmPlan(readback: String) = "ONAY:$readback"
        override fun planDone() = "BITTI"
        override fun planStopped() = "DURDUM"
        override fun planBudgetExceeded() = "BUTCE"
    }

    /** Records every run; [outcome] answers run n (1-based) and may change the screen. */
    private class FakeExecutor(private val outcome: (Int) -> TaskOutcome) : PlanExecutor {
        val runs = mutableListOf<Pair<List<TaskStep>, Int>>()
        override fun run(steps: List<TaskStep>, budget: Int): TaskOutcome {
            runs += steps to budget
            return outcome(runs.size)
        }
    }

    private fun layer(
        transport: FakeTransport,
        executor: PlanExecutor,
        confirmer: StepConfirmer = StepConfirmer { asked += it; false },
        budget: Int = 10,
        replans: Int = 3,
    ) = LanguageModelLayer(
        client = CloudClient(gate, { CloudFixtures.config }, transport),
        phrases = Phrases,
        newMasking = { MaskingSession(CloudFixtures.contacts) },
        screen = { snapshot },
        scope = { CloudFixtures.scope },
        installedApps = { CloudFixtures.apps },
        executor = executor,
        confirmer = confirmer,
        stepBudget = budget,
        maxReplans = replans,
    )

    private fun userText(t: FakeTransport, i: Int) = (t.requests[i].body["user"] as JsonPrimitive).content

    private fun actionOf(step: TaskStep) = step.planner.plan(ScreenSnapshot.EMPTY)

    private val fresh = CloudFixtures.screen(CloudFixtures.el(1, "Parlaklık"), CloudFixtures.el(2, "Yazı boyutu"))

    private fun completed() = TaskOutcome.Completed(1, snapshot)
    private fun mismatch(problem: StepProblem, done: Int = 0) = TaskOutcome.NeedsUser(problem, false, done, "SORU", snapshot)

    private companion object {
        const val DONE_STEP =
            """{"eylem":"done","oge":null,"yon":null,"uzunluk":null,"metin":null,"uygulama":null,"bekleme_ms":null,"neden":null,"beklenen_durum":"Bitti"}"""
        const val TAP_2 =
            """{"eylem":"tap","oge":2,"yon":null,"uzunluk":null,"metin":null,"uygulama":null,"bekleme_ms":null,"neden":null,"beklenen_durum":"Açıldı"}"""

        fun plan(vararg steps: String, sure: Boolean = true) =
            """{"geri_okuma":"Yazı boyutunu açayım.","netlestirme_sorusu":null,"yapamam":null,"guven":"${if (sure) "yuksek" else "dusuk"}",""" +
                """"adimlar":[${steps.joinToString(",")}]}"""
    }

    // --- acceptance: clarification, rules first, readback ---

    @Test
    fun clarificationComesInThePlanCallAndTheAnswerGivesAPlanToConfirm() {
        val question = """{"geri_okuma":"","netlestirme_sorusu":"Hangi ayarı?","yapamam":null,"guven":"dusuk","adimlar":[]}"""
        val transport = FakeTransport { if (it == 1) FakeTransport.ok(question) else FakeTransport.ok(FakeTransport.PLAN_RESULT) }
        val executor = FakeExecutor { completed() }
        val ask = layer(transport, executor).decide(Command("ayarı aç")) as Decision.Ask
        assertEquals(1, transport.requests.size) // the question came in the one plan call (FG-100, NFG-24)

        val act = ask.pending.answer(Command("ekran")) as Decision.Act
        assertEquals(2, transport.requests.size)
        assertTrue(act.action is Action.RunPlan)
        assertTrue(act.certain)
        assertEquals("ONAY:Ekran ayarını açayım mı?", act.readback) // FG-07: read back first
        assertTrue(executor.runs.isEmpty()) // nothing runs before the yes
    }

    @Test
    fun aRuleAnswerMakesNoModelCall() {
        val transport = FakeTransport()
        val executor = FakeExecutor { completed() }
        val engine = DecisionEngine(
            rules = RuleLayer(listOf(Rule { c -> if ("kural" in c.raw) Decision.Say("KURAL") else null })),
            languageModel = layer(transport, executor),
        )
        assertEquals(DecisionSource.RULE, engine.resolve(Command("kural ile çöz")).source)
        assertEquals(0, transport.requests.size)
        assertTrue(executor.runs.isEmpty())
    }

    @Test
    fun aModelPlanAlwaysNeedsConfirmationAndIsNeverRepeated() {
        val act = layer(FakeTransport(), FakeExecutor { completed() }).decide(Command("ekran ayarlarını aç")) as Decision.Act
        val action = act.action as Action.RunPlan
        assertEquals(Risk.MEDIUM, RiskClassifier.DEFAULT.assess(action)) // the coordinator asks first
        assertFalse("ekran" in action.toString())
    }

    @Test
    fun lowConfidencePlanIsAskedAsUnsure() {
        val act = layer(FakeTransport { FakeTransport.ok(FakeTransport.PLAN_RESULT_UNSURE) }, FakeExecutor { completed() })
            .decide(Command("ekran ayarlarını aç")) as Decision.Act
        assertFalse(act.certain)
        assertEquals("EMIN_DEGILIM:Ekran ayarını açayım mı?", act.readback)
        assertFalse(act.readback!!.any(Char::isDigit)) // no percentage
    }

    // --- acceptance: re-plan with the fresh screen inside the budget ---

    @Test
    fun mismatchReplansWithTheFreshScreen() {
        val transport = FakeTransport { if (it == 1) FakeTransport.ok(FakeTransport.PLAN_RESULT) else FakeTransport.ok(plan(TAP_2, DONE_STEP)) }
        val executor = FakeExecutor { n ->
            if (n == 1) {
                snapshot = fresh
                mismatch(StepProblem.NOT_FOUND)
            } else {
                completed()
            }
        }
        val l = layer(transport, executor)
        val action = (l.decide(Command("yazı boyutunu büyüt")) as Decision.Act).action as Action.RunPlan
        assertEquals("BITTI", l.run(action))

        assertEquals(2, transport.requests.size)
        val second = userText(transport, 1)
        assertTrue(second, "Yazı boyutu" in second && "Kalan işi".lowercase() in second.lowercase())
        assertFalse(second, "Bağlantılar" in second) // the old screen is not sent again
        assertEquals(listOf(10, 9), executor.runs.map { it.second }) // budget carries over
        val retried = executor.runs[1].first
        assertEquals(2, retried.size)
        assertEquals(2, (actionOf(retried[0]) as ScreenAction.Tap).target.id)
        assertEquals(ScreenAction.Done, actionOf(retried[1]))
    }

    @Test
    fun planWithoutDoneContinuesOnTheNewScreenAndDoneEndsIt() {
        val transport = FakeTransport { if (it == 1) FakeTransport.ok(FakeTransport.PLAN_RESULT) else FakeTransport.ok(plan(DONE_STEP)) }
        val executor = FakeExecutor { snapshot = fresh; completed() }
        val l = layer(transport, executor)
        val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
        assertEquals("BITTI", l.run(action))
        assertEquals(2, transport.requests.size)
        assertEquals(2, executor.runs.size)
    }

    /**
     * U-4 device bug: "Wi-Fi'ı kapat" opened Settings, tapped "Bağlantılar", then stopped with
     * "Ekran değişti": the plan's next step named an element of the old page. A screen change made
     * by the plan's own step is progress, so the model is asked again on the new page.
     */
    @Test
    fun screenChangedByThePlansOwnStepReplansAndContinuesToTheGoal() {
        val transport = FakeTransport { n ->
            when (n) {
                1 -> FakeTransport.ok(FakeTransport.PLAN_RESULT)
                2 -> FakeTransport.ok(plan(TAP_2))
                else -> FakeTransport.ok(plan(DONE_STEP))
            }
        }
        val executor = FakeExecutor { n ->
            snapshot = fresh
            if (n == 1) mismatch(StepProblem.SCREEN_CHANGED, done = 1) else completed()
        }
        val l = layer(transport, executor)
        val action = (l.decide(Command("wi-fi'ı kapat")) as Decision.Act).action as Action.RunPlan
        assertEquals("BITTI", l.run(action))
        assertEquals(3, transport.requests.size) // first plan, the new page, then "done"
        assertEquals(3, executor.runs.size)
        assertTrue(userText(transport, 1), "Yazı boyutu" in userText(transport, 1)) // the fresh page went with it
        assertTrue(asked.isEmpty()) // confident plans are not asked about again
    }

    @Test
    fun screenChangedBeforeAnyStepOfThePartStillEndsTheTask() {
        val transport = FakeTransport()
        val l = layer(transport, FakeExecutor { mismatch(StepProblem.SCREEN_CHANGED, done = 0) })
        val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
        assertEquals("SORU", l.run(action)) // NFG-07: the user moved the screen
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun stepBudgetEndsTheLoopWithoutAnotherCall() {
        val transport = FakeTransport()
        val executor = FakeExecutor { mismatch(StepProblem.NO_REACTION, done = 1) } // 2 actions used
        val l = layer(transport, executor, budget = 2)
        val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
        assertEquals("BUTCE", l.run(action))
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun replanLimitEndsTheLoop() {
        val transport = FakeTransport()
        val executor = FakeExecutor { mismatch(StepProblem.UNEXPECTED_PAGE) }
        val l = layer(transport, executor, replans = 1)
        val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
        assertEquals("BUTCE", l.run(action))
        assertEquals(2, transport.requests.size) // first plan + one re-plan
        assertEquals(2, executor.runs.size)
    }

    @Test
    fun endsThatANewPlanMustNotFixMakeNoCall() {
        val endings = listOf(
            mismatch(StepProblem.SCREEN_CHANGED) to "SORU", // the user moved on: last word is theirs (NFG-07)
            mismatch(StepProblem.UNEXPECTED_WINDOW) to "SORU", // G-28
            TaskOutcome.Declined(0, "HAYIR", null) to "HAYIR", // risk gate: no yes
            TaskOutcome.Refused(RefusalReason.VERIFICATION_CODE_SCREEN, 0, "KOD_EKRANI") to "KOD_EKRANI", // G-27
            TaskOutcome.HandedOver(HandOverReason.SECRET_FIELD, 0, "SIZ_YAZIN", null) to "SIZ_YAZIN",
            TaskOutcome.Stopped(0) to "DURDUM", // "Dur"
            TaskOutcome.BudgetExceeded(3, "BUTCE_DOLDU", null) to "BUTCE_DOLDU",
        )
        for ((outcome, said) in endings) {
            val transport = FakeTransport()
            val l = layer(transport, FakeExecutor { outcome })
            val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
            assertEquals(outcome.toString(), said, l.run(action))
            assertEquals(outcome.toString(), 1, transport.requests.size)
        }
    }

    // --- low confidence in the middle of a task (FG-82) ---

    @Test
    fun unsureNewPlanIsAskedAndNotRunWithoutYes() {
        val transport = FakeTransport { if (it == 1) FakeTransport.ok(FakeTransport.PLAN_RESULT) else FakeTransport.ok(plan(DONE_STEP, sure = false)) }
        val executor = FakeExecutor { mismatch(StepProblem.NOT_FOUND) }
        val l = layer(transport, executor) // confirmer says no
        val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
        assertEquals("DURDUM", l.run(action))
        assertEquals(1, executor.runs.size)
        assertEquals(1, asked.size)
        assertEquals("EMIN_DEGILIM:Yazı boyutunu açayım.", asked.single().intent)
        assertTrue(asked.single().risk.needsConfirmation)
    }

    @Test
    fun unsureNewPlanRunsAfterYes() {
        val transport = FakeTransport { if (it == 1) FakeTransport.ok(FakeTransport.PLAN_RESULT) else FakeTransport.ok(plan(DONE_STEP, sure = false)) }
        val executor = FakeExecutor { n -> if (n == 1) mismatch(StepProblem.NOT_FOUND) else completed() }
        val l = layer(transport, executor, confirmer = { asked += it; true })
        val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
        assertEquals("BITTI", l.run(action))
        assertEquals(2, executor.runs.size)
    }

    @Test
    fun questionOrCannotDoOnReplanEndsTheTask() {
        val question = """{"geri_okuma":"","netlestirme_sorusu":"Hangisi?","yapamam":null,"guven":"dusuk","adimlar":[]}"""
        val cannot = """{"geri_okuma":"","netlestirme_sorusu":null,"yapamam":"Bunu yapamam.","guven":"yuksek","adimlar":[]}"""
        for ((answer, said) in listOf(question to "ANLAMADIM", cannot to "Bunu yapamam.")) {
            val transport = FakeTransport { if (it == 1) FakeTransport.ok(FakeTransport.PLAN_RESULT) else FakeTransport.ok(answer) }
            val executor = FakeExecutor { mismatch(StepProblem.NOT_FOUND) }
            val l = layer(transport, executor)
            val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
            assertEquals(said, l.run(action))
            assertEquals(1, executor.runs.size)
        }
    }

    // --- masking and consent on re-plans ---

    @Test
    fun replanSendsOnlyMaskedCommandAndScreen() {
        snapshot = CloudFixtures.screen(
            CloudFixtures.el(1, "Mesaj yazın", pkg = CloudFixtures.WHATSAPP, role = ElementRole.TEXT_FIELD, editable = true),
            pkg = CloudFixtures.WHATSAPP,
        )
        val typePlan = """{"geri_okuma":"[KISI_1]'e merhaba yazayım.","netlestirme_sorusu":null,"yapamam":null,"guven":"yuksek",""" +
            """"adimlar":[{"eylem":"type","oge":1,"yon":null,"uzunluk":null,"metin":"merhaba","uygulama":null,""" +
            """"bekleme_ms":null,"neden":null,"beklenen_durum":"Metin yazıldı"}]}"""
        val transport = FakeTransport { if (it == 1) FakeTransport.ok(typePlan) else FakeTransport.ok(plan(DONE_STEP)) }
        val executor = FakeExecutor { n -> if (n == 1) mismatch(StepProblem.NO_REACTION) else completed() }
        val l = layer(transport, executor)
        val act = l.decide(Command("Ayşe Test'e WhatsApp'tan merhaba yaz")) as Decision.Act
        assertEquals("ONAY:Ayşe Test'e merhaba yazayım.", act.readback) // unmasked on the device only
        assertEquals("BITTI", l.run(act.action as Action.RunPlan))

        assertEquals(2, transport.requests.size)
        for (i in 0..1) {
            val sent = userText(transport, i)
            assertTrue(sent, "[KISI_1]" in sent)
            assertFalse(sent, "Ayşe" in sent)
        }
        assertEquals("merhaba", (actionOf(executor.runs[0].first.single()) as ScreenAction.TypeText).text)
    }

    @Test
    fun secretOnTheFreshScreenStopsTheReplanBeforeSending() {
        val transport = FakeTransport()
        val executor = FakeExecutor {
            snapshot = CloudFixtures.screen(CloudFixtures.el(1, "Doğrulama kodunuz: 482915", kind = TextKind.OTHER_TEXT))
            mismatch(StepProblem.NOT_FOUND)
        }
        val l = layer(transport, executor)
        val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
        assertEquals("GIZLI", l.run(action))
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun consentWithdrawnMidTaskSendsNothingMore() {
        val transport = FakeTransport()
        val executor = FakeExecutor { gate.allowed = false; mismatch(StepProblem.NOT_FOUND) }
        val l = layer(transport, executor)
        val action = (l.decide(Command("ekran ayarlarını aç")) as Decision.Act).action as Action.RunPlan
        assertEquals("IZIN_YOK", l.run(action))
        assertEquals(1, transport.requests.size)
    }

    // --- G-38 device finding: stop when the goal is visibly reached ---

    private fun option(id: Int, label: String, role: ElementRole = ElementRole.BUTTON, checked: Boolean = false) =
        CloudFixtures.el(id, label, role = role).copy(checkable = true, checked = checked)

    /** "Karanlık modu kapat": "Aydınlık" was tapped; a new plan that taps it again is not run. */
    @Test
    fun repeatedTapOnTheJustTappedOptionEndsAsDone() {
        snapshot = CloudFixtures.screen(option(1, "Karanlık", checked = true), option(2, "Aydınlık"))
        val transport = FakeTransport { FakeTransport.ok(plan(TAP_2)) } // the model keeps answering "tap Aydınlık"
        val executor = FakeExecutor {
            snapshot = CloudFixtures.screen(option(1, "Karanlık"), option(2, "Aydınlık", checked = true))
            completed()
        }
        val l = layer(transport, executor, replans = 3)
        val action = (l.decide(Command("karanlık modu kapat")) as Decision.Act).action as Action.RunPlan
        assertEquals("BITTI", l.run(action))
        assertEquals(1, executor.runs.size) // tapped once, not until the re-plan limit
        assertEquals(2, transport.requests.size)
    }

    @Test
    fun tapOnAnAlreadySelectedRadioEndsAsDone() {
        val transport = FakeTransport { n -> if (n == 1) FakeTransport.ok(FakeTransport.PLAN_RESULT) else FakeTransport.ok(plan(TAP_2)) }
        val executor = FakeExecutor {
            snapshot = CloudFixtures.screen(
                option(1, "Karanlık", role = ElementRole.RADIO),
                option(2, "Aydınlık", role = ElementRole.RADIO, checked = true),
            )
            completed()
        }
        val l = layer(transport, executor)
        val action = (l.decide(Command("karanlık modu kapat")) as Decision.Act).action as Action.RunPlan
        assertEquals("BITTI", l.run(action))
        assertEquals(1, executor.runs.size)
    }

    /** A switch that is on and was not tapped yet is tapped ("kapat" needs that tap). */
    @Test
    fun firstTapOnASwitchThatIsOnStillRuns() {
        val transport = FakeTransport { n ->
            when (n) {
                1 -> FakeTransport.ok(FakeTransport.PLAN_RESULT)
                2 -> FakeTransport.ok(plan(TAP_2))
                else -> FakeTransport.ok(plan(DONE_STEP))
            }
        }
        val executor = FakeExecutor {
            snapshot = CloudFixtures.screen(CloudFixtures.el(1, "Ekran"), option(2, "Karanlık mod", role = ElementRole.SWITCH, checked = true))
            completed()
        }
        val l = layer(transport, executor)
        val action = (l.decide(Command("karanlık modu kapat")) as Decision.Act).action as Action.RunPlan
        assertEquals("BITTI", l.run(action))
        assertEquals(3, executor.runs.size)
    }

    /** "İleri" on every page of a wizard is an ordinary button: tapping it again is progress. */
    @Test
    fun repeatedTapOnAnOrdinaryButtonKeepsGoing() {
        snapshot = CloudFixtures.screen(CloudFixtures.el(1, "Geri"), CloudFixtures.el(2, "İleri"))
        val transport = FakeTransport { n -> if (n <= 2) FakeTransport.ok(plan(TAP_2)) else FakeTransport.ok(plan(DONE_STEP)) }
        val executor = FakeExecutor { completed() }
        val l = layer(transport, executor)
        val action = (l.decide(Command("kurulumu bitir")) as Decision.Act).action as Action.RunPlan
        assertEquals("BITTI", l.run(action))
        assertEquals(3, executor.runs.size)
    }
}
