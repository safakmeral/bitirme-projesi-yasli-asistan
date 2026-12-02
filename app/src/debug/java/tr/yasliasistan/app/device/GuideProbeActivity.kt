package tr.yasliasistan.app.device

import android.app.Activity
import android.os.Bundle

/**
 * DEBUG BUILDS ONLY (src/debug): U-3 device check of the photo guide's launcher part without a
 * spoken command. Starts the "Ben yapayım" photo guide with a placeholder name (it never presses
 * anything); the launcher reads are logged as page numbers and counts only (tag PhotoGuide).
 * "Dur" or the bubble stops it as usual.
 *
 *   adb shell am start -n tr.yasliasistan.app/.device.GuideProbeActivity
 */
class GuideProbeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PhotoGuideTask.start(applicationContext, "Deneme")
        finish()
    }
}
