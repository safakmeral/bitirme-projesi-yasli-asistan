package tr.yasliasistan.app.typing

import android.app.Activity
import android.os.Bundle
import android.util.Base64

/**
 * DEBUG BUILDS ONLY (src/debug): U-5 device check without speaking. Hands a command to the running
 * assistant exactly like the "Yazarak söyle" screen does ([TypedCommands.submit]). The text comes
 * base64 (UTF-8) so Turkish letters survive the adb shell:
 *
 *   adb shell am start -n tr.yasliasistan.app/.typing.TypedProbeActivity --es b64 <base64>
 */
class TypedProbeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent.getStringExtra("b64")?.let { String(Base64.decode(it, Base64.DEFAULT), Charsets.UTF_8) }
        finish()
        if (!text.isNullOrBlank()) TypedCommands.submit(text)
    }
}
