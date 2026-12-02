package tr.yasliasistan.app.device

import android.os.Build
import tr.yasliasistan.core.guide.DeviceInfo

/**
 * U-4: the build values sent with a route question (no personal data, no identifiers): maker,
 * model, Android version and, on Samsung, the One UI version ("ro.build.version.oneui", e.g.
 * 80000 = One UI 8.0). Unknown skin = null.
 */
internal object PhoneInfo {
    fun current(): DeviceInfo = DeviceInfo(
        brand = Build.MANUFACTURER.orEmpty().ifBlank { "Android" },
        model = Build.MODEL.orEmpty(),
        android = Build.VERSION.RELEASE.orEmpty(),
        skin = oneUi(),
    )

    private fun oneUi(): String? {
        if (!Build.MANUFACTURER.equals("samsung", ignoreCase = true)) return null
        val raw = try {
            @Suppress("PrivateApi")
            val c = Class.forName("android.os.SystemProperties")
            c.getMethod("get", String::class.java).invoke(null, "ro.build.version.oneui") as? String
        } catch (e: ReflectiveOperationException) {
            null
        } catch (e: RuntimeException) {
            null
        }
        val n = raw?.toIntOrNull() ?: return "One UI"
        return "One UI ${n / 10000}.${(n / 100) % 100}"
    }
}
