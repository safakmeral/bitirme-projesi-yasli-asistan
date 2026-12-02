package tr.yasliasistan.core.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.cloud.CloudClient
import tr.yasliasistan.core.cloud.CloudConfig
import tr.yasliasistan.core.cloud.CloudFixtures
import tr.yasliasistan.core.cloud.FakeTransport
import tr.yasliasistan.core.cloud.SwitchGate
import tr.yasliasistan.core.decision.Command
import tr.yasliasistan.core.decision.Decision
import tr.yasliasistan.core.decision.DecisionEngine
import tr.yasliasistan.core.decision.DecisionSource
import tr.yasliasistan.core.decision.RuleLayer
import tr.yasliasistan.core.masking.MaskingSession

/** G-38b: without proxy or consent the app behaves as with the model switched off; nothing is sent. */
class CloudReadyLayerTest {

    private val gate = SwitchGate()
    private var config: CloudConfig? = CloudFixtures.config
    private var screenReads = 0
    private var maskings = 0

    private fun engine(transport: FakeTransport): DecisionEngine {
        val client = CloudClient(gate, { config }, transport)
        val layer = LanguageModelLayer(
            client = client,
            phrases = Phrases,
            newMasking = { maskings++; MaskingSession(CloudFixtures.contacts) },
            screen = { screenReads++; CloudFixtures.settingsHome },
            scope = { CloudFixtures.scope },
            installedApps = { CloudFixtures.apps },
            executor = PlanExecutor { _, _ -> error("must not run") },
        )
        return DecisionEngine(RuleLayer(emptyList()), languageModel = CloudReadyLayer(client, layer))
    }

    private fun assertSameAsModelOff(transport: FakeTransport) {
        val traced = engine(transport).resolve(Command("ekran ayarlarını aç"))
        val off = DecisionEngine(RuleLayer(emptyList())).resolve(Command("ekran ayarlarını aç"))
        assertEquals(off, traced)
        assertEquals(Decision.CannotDo, traced.decision)
        assertEquals(DecisionSource.NONE, traced.source)
        assertEquals(0, transport.requests.size)
        assertEquals(0, screenReads)
        assertEquals(0, maskings)
    }

    @Test
    fun noConsentSendsNothingAndAnswersAsBefore() {
        gate.allowed = false
        assertSameAsModelOff(FakeTransport())
    }

    @Test
    fun noProxySendsNothingAndAnswersAsBefore() {
        config = null
        assertSameAsModelOff(FakeTransport())
    }

    @Test
    fun readyCloudIsAsked() {
        val transport = FakeTransport()
        val traced = engine(transport).resolve(Command("ekran ayarlarını aç"))
        assertEquals(DecisionSource.LLM, traced.source)
        assertEquals(1, transport.requests.size)
        assertTrue(traced.decision is Decision.Act)
    }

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
}
