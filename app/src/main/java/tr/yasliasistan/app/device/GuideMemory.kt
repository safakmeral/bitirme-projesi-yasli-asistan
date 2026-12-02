package tr.yasliasistan.app.device

import android.content.Context
import android.content.SharedPreferences
import tr.yasliasistan.app.privacy.AppConsents
import tr.yasliasistan.core.Defaults
import tr.yasliasistan.core.log.SafeLog
import tr.yasliasistan.core.consent.ConsentPurpose
import tr.yasliasistan.core.consent.ConsentStatus
import tr.yasliasistan.core.guide.ConsentedMemory
import tr.yasliasistan.core.guide.KeyValueStore
import tr.yasliasistan.core.guide.FolderPlace
import tr.yasliasistan.core.guide.LauncherMap
import tr.yasliasistan.core.guide.LauncherMapPort
import tr.yasliasistan.core.guide.LauncherView
import tr.yasliasistan.core.guide.MapEntry
import tr.yasliasistan.core.guide.RouteGoal
import tr.yasliasistan.core.guide.RouteRecipeStore

/**
 * U-4 on-device guide memory, in the app's private preferences (NFG-43), never sent anywhere:
 * the launcher map (app and folder names, icon places), folder places (via [FolderMemory]), saved
 * Settings routes (menu names only, per device and system version) and per-task success counts.
 * UD-4 O-2..O-4: all of it goes through [ConsentedMemory]: stored only with the recipe consent
 * (otherwise kept in memory until the app stops), erased when that consent is withdrawn, removed
 * after 180 days without use by a sweep on app start and at every guide start. "Tüm verilerimi sil"
 * erases the whole file.
 */
object GuideMemory {
    private var prefs: SharedPreferences? = null
    private var memory: ConsentedMemory? = null

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        // Before AppConsents is ready the status is unknown: treat it like an outdated text (keep, do not use).
        val m = ConsentedMemory(PrefsStore(p), {
            AppConsents.statusOrNull(ConsentPurpose.RECIPE_MEMORY) ?: ConsentStatus.OUTDATED
        })
        memory = m
        AppConsents.addObserver { m.sweep() }
        sweep()
    }

    /** Removes expired entries, or all stored entries without the recipe consent (start and guide start). */
    fun sweep() {
        val removed = memory?.sweep() ?: 0
        if (removed > 0) SafeLog.event(TAG, "memory sweep removed=$removed") // a count only
    }

    fun clearAll() {
        memory?.forgetSession()
        prefs?.edit()?.clear()?.apply()
    }

    internal fun get(key: String, touch: Boolean = false): String? = memory?.get(key, touch)

    internal fun put(key: String, value: String) {
        memory?.put(key, value)
    }

    internal fun remove(key: String) {
        memory?.remove(key)
    }

    /** The launcher map as the guide's port; every change is written back at once. */
    fun launcherMap(): LauncherMapPort {
        if (memory == null) return LauncherMapPort.NONE
        sweep()
        val map = LauncherMap.decode(get(MAP_KEY))
        return object : LauncherMapPort {
            override fun lookup(app: String): MapEntry? = map.lookup(app)

            override fun observe(view: LauncherView, openFolder: FolderPlace?) {
                map.observe(view, openFolder)
                put(MAP_KEY, map.encode())
            }

            override fun missed(app: String) {
                map.drop(app)
                put(MAP_KEY, map.encode())
            }
        }
    }

    val routes: RouteRecipeStore = object : RouteRecipeStore {
        override fun load(goal: RouteGoal, deviceKey: String): List<String>? {
            if (!AppConsents.isGranted(ConsentPurpose.RECIPE_MEMORY)) return null
            val raw = get(routeKey(goal, deviceKey), touch = true) ?: return null // used: the 180 days start again
            return raw.split(SEP).filter { it.isNotEmpty() }.ifEmpty { null }
        }

        override fun save(goal: RouteGoal, deviceKey: String, labels: List<String>) {
            if (!AppConsents.isGranted(ConsentPurpose.RECIPE_MEMORY)) return
            put(routeKey(goal, deviceKey), labels.joinToString(SEP) { it.replace(SEP, " ") })
        }
    }

    /**
     * G-42 (FG-35): how often the built-in guide [taskKey] ended well (a count per task, no content).
     * Kept like the rest of this memory (recipe consent, 180 days, erased by "Tüm verilerimi sil").
     */
    fun guideSuccesses(taskKey: String): Int = get(LEVEL_PREFIX + taskKey)?.toIntOrNull() ?: 0

    fun saveGuideSuccesses(taskKey: String, count: Int) = put(LEVEL_PREFIX + taskKey, count.toString())

    /** V-18 / FG-36: idle time before help is offered in a guide (adjustable, default 20 s). */
    fun idleHelpMs(): Long = prefs?.getLong(IDLE_KEY, Defaults.GUIDE_IDLE_HELP_MS) ?: Defaults.GUIDE_IDLE_HELP_MS

    fun setIdleHelpMs(ms: Long) {
        prefs?.edit()?.putLong(IDLE_KEY, ms.coerceIn(MIN_IDLE_MS, MAX_IDLE_MS))?.apply()
    }

    private fun routeKey(goal: RouteGoal, deviceKey: String) = "route_${goal.key}_${deviceKey.hashCode()}"

    private const val FILE = "guide_memory"
    private const val MAP_KEY = "launcher_map"
    private const val LEVEL_PREFIX = "guide_level_"
    private const val IDLE_KEY = "guide_idle_ms"
    private const val MIN_IDLE_MS = 5_000L
    private const val MAX_IDLE_MS = 120_000L
    private const val SEP = ConsentedMemory.SEP
    private const val TAG = "GuideMemory"

    private class PrefsStore(private val p: SharedPreferences) : KeyValueStore {
        override fun keys(): Set<String> = p.all.keys.toSet()
        override fun getString(key: String): String? = p.all[key] as? String
        override fun putString(key: String, value: String) = p.edit().putString(key, value).apply()
        override fun remove(keys: Collection<String>) {
            val e = p.edit()
            keys.forEach { e.remove(it) }
            e.apply()
        }
    }
}
