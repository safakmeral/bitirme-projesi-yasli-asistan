package tr.yasliasistan.speech.asr

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * A2-5b (test APK only): full-screen prompt for the live-microphone measurement.
 * Keeps the test in the foreground so the microphone is not silenced, and shows the
 * sentence to read aloud. Shows only made-up test commands.
 */
class LivePromptActivity : Activity() {

    private lateinit var text: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        text = TextView(this).apply {
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.DKGRAY)
            text = "Hazırlanıyor..."
        }
        setContentView(text)
    }

    /** Called on the main thread by the test. */
    fun show(message: String, color: Int) {
        text.text = message
        text.setBackgroundColor(color)
    }
}
