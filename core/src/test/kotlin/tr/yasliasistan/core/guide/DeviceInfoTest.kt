package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * UD-4 O-1: the device line sent with a route question carries exactly four build values (brand,
 * model, Android version, One UI version), as the privacy text says. Adding a field (an identifier,
 * a serial) must fail here and force a privacy text update.
 */
class DeviceInfoTest {

    @Test
    fun deviceInfoHasExactlyTheFourFieldsNamedInThePrivacyText() {
        val fields = DeviceInfo::class.java.declaredFields.map { it.name }.filterNot { it.startsWith("$") }.toSet()
        assertEquals(setOf("brand", "model", "android", "skin"), fields)
    }

    @Test
    fun theSentLineContainsOnlyThoseValues() {
        assertEquals(
            "samsung SM-A155F, Android 16, One UI 8.0",
            DeviceInfo("samsung", "SM-A155F", "16", "One UI 8.0").describe(),
        )
        assertEquals("Google Pixel 8, Android 15", DeviceInfo("Google", "Pixel 8", "15", null).describe())
    }
}
