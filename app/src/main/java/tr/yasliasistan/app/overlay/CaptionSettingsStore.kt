package tr.yasliasistan.app.overlay

import android.content.Context

/** Remembers the "Yazı desteği" choice in app-private preferences (U-1c); off unless chosen. */
class CaptionSettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(): Boolean = prefs.getBoolean(KEY, CaptionPolicy.DEFAULT_ON)

    fun save(on: Boolean) {
        prefs.edit().putBoolean(KEY, on).apply()
    }

    private companion object {
        const val FILE = "caption"
        const val KEY = "caption_on"
    }
}
