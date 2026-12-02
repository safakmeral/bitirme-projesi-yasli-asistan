package tr.yasliasistan.app.device

import android.content.Context
import tr.yasliasistan.core.guide.FolderPlace
import tr.yasliasistan.core.text.TurkishText

/**
 * U-2 folder memory: where an app's launcher folder is (surface, page, grid cell, folder name), so
 * the next guide points straight at it. The folder name is text the user typed, so this is personal
 * data (UD-4 O-3): it is kept in [GuideMemory] under the recipe consent, with the 180-day limit, and
 * erased on withdrawal and by "Tüm verilerimi sil". Never sent anywhere.
 */
object FolderMemory {

    /** Removes the separate file of older versions (no consent record, no time stamp). */
    fun init(context: Context) {
        context.applicationContext.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun load(appLabel: String): FolderPlace? = FolderPlace.decode(GuideMemory.get(key(appLabel)))

    fun save(appLabel: String, place: FolderPlace?) {
        if (place == null) GuideMemory.remove(key(appLabel)) else GuideMemory.put(key(appLabel), place.encode())
    }

    /** "Tüm verilerimi sil": the entries themselves go with [GuideMemory.clearAll]. */
    fun clearAll() = Unit

    private fun key(appLabel: String) = "folder_" + TurkishText.normalize(appLabel)

    private const val LEGACY_FILE = "folder_memory"
}
