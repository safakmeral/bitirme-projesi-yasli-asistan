package tr.yasliasistan.core.llm

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.cloud.CloudClient
import tr.yasliasistan.core.cloud.CloudFixtures
import tr.yasliasistan.core.cloud.FakeTransport
import tr.yasliasistan.core.cloud.SwitchGate
import tr.yasliasistan.core.guide.DeviceInfo
import tr.yasliasistan.core.guide.RouteGoal
import tr.yasliasistan.core.masking.MaskingSession
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.TextKind

/** U-4 route questions: consent gate, no screen in the route call, masked screen in the step call. */
class CloudRouteAskerTest {
    private val gate = SwitchGate()
    private val device = DeviceInfo("samsung", "SM-A155F", "16", "One UI 8.0")

    private fun asker(transport: FakeTransport, configured: Boolean = true) = CloudRouteAsker(
        CloudClient(gate, { if (configured) CloudFixtures.config else null }, transport),
    ) { MaskingSession(CloudFixtures.contacts) }

    private fun user(t: FakeTransport, i: Int = 0) = (t.requests[i].body["user"] as JsonPrimitive).content

    private companion object {
        fun step(kind: String, text: String?, element: Int? = null) =
            """{"eylem":"$kind","oge":${element ?: "null"},"yon":null,"uzunluk":null,"metin":${text?.let { "\"$it\"" } ?: "null"},""" +
                """"uygulama":null,"bekleme_ms":null,"neden":null,"beklenen_durum":"x"}"""

        fun reply(vararg steps: String, cannot: String? = null) =
            """{"geri_okuma":"Yol","netlestirme_sorusu":null,"yapamam":${cannot?.let { "\"$it\"" } ?: "null"},"guven":"yuksek",""" +
                """"adimlar":[${steps.joinToString(",")}]}"""
    }

    @Test
    fun noConsentOrNoProxyMeansNoCallAtAll() {
        val transport = FakeTransport { FakeTransport.ok(reply(step("tap", "Ekran"))) }
        gate.allowed = false
        assertNull(asker(transport).route(RouteGoal.TEXT_SIZE, device))
        assertNull(asker(transport).next(RouteGoal.TEXT_SIZE, CloudFixtures.settingsHome))
        gate.allowed = true
        assertNull(asker(transport, configured = false).route(RouteGoal.TEXT_SIZE, device))
        assertEquals(0, transport.requests.size)
    }

    @Test
    fun routeCallCarriesDeviceAndGoalButNoScreen() {
        val transport = FakeTransport { FakeTransport.ok(reply(step("tap", "Ekran"), step("tap", "Yazı tipi ve boyutu"), step("done", null))) }
        assertEquals(listOf("Ekran", "Yazı tipi ve boyutu"), asker(transport).route(RouteGoal.TEXT_SIZE, device))
        assertEquals(1, transport.requests.size)
        val text = user(transport)
        assertTrue(text, "<cihaz>samsung SM-A155F, Android 16, One UI 8.0</cihaz>" in text)
        assertFalse(text, "<ekran" in text)
        assertFalse(text, "<uygulamalar>" in text)
    }

    @Test
    fun cannotDoOrEmptyRouteGivesNull() {
        assertNull(asker(FakeTransport { FakeTransport.ok(reply(cannot = "Bilmiyorum")) }).route(RouteGoal.TEXT_SIZE, device))
        assertNull(asker(FakeTransport { FakeTransport.ok(reply(step("done", null))) }).route(RouteGoal.TEXT_SIZE, device))
    }

    @Test
    fun stepQuestionSendsTheMaskedScreenAndReturnsTheLiveLabel() {
        val transport = FakeTransport { FakeTransport.ok(reply(step("tap", null, element = 2), step("done", null))) }
        val screen = CloudFixtures.screen(CloudFixtures.el(1, "Bağlantılar"), CloudFixtures.el(2, "Ekran"), CloudFixtures.el(3, "Ses"))
        assertEquals("Ekran", asker(transport).next(RouteGoal.TEXT_SIZE, screen))
        assertTrue(user(transport), "<ekran" in user(transport))
    }

    @Test
    fun personalTextOnTheScreenIsMaskedBeforeItLeaves() {
        val transport = FakeTransport { FakeTransport.ok(reply(step("tap", null, element = 1), step("done", null))) }
        val screen = CloudFixtures.screen(
            CloudFixtures.el(1, "Ekran"),
            CloudFixtures.el(2, "Ayşe Test", role = ElementRole.TEXT, kind = TextKind.LIST_CONTENT),
        )
        asker(transport).next(RouteGoal.TEXT_SIZE, screen)
        assertFalse(user(transport), "Ayşe" in user(transport))
    }

    @Test
    fun aSecretFieldNamedByTheModelIsNeverShown() {
        val transport = FakeTransport { FakeTransport.ok(reply(step("tap", null, element = 2), step("done", null))) }
        val screen = CloudFixtures.screen(CloudFixtures.el(1, "Ekran"), CloudFixtures.el(2, "Parola", role = ElementRole.TEXT_FIELD, editable = true, secret = true))
        assertNull(asker(transport).next(RouteGoal.TEXT_SIZE, screen))
    }

    @Test
    fun anAnswerOutsideTheSentScreenGivesNull() {
        val transport = FakeTransport { FakeTransport.ok(reply(step("tap", null, element = 9), step("done", null))) }
        assertNull(asker(transport).next(RouteGoal.TEXT_SIZE, CloudFixtures.settingsHome))
    }
}
