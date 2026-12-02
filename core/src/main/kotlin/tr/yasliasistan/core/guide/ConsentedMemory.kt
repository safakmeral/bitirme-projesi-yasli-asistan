package tr.yasliasistan.core.guide

import tr.yasliasistan.core.consent.ConsentStatus

/** Minimal key-value storage: app-private preferences on the device, a map in tests. */
interface KeyValueStore {
    fun keys(): Set<String>

    /** The stored text, or null when absent or not text (an older format). */
    fun getString(key: String): String?

    fun putString(key: String, value: String)

    fun remove(keys: Collection<String>)
}

/**
 * UD-4 O-2..O-4: the guide's personal memory on the device (saved routes, the launcher map with app
 * and folder names, folder places, per-task success counts). It is written to [store] only while the
 * recipe consent [consent] is GRANTED; otherwise it lives in memory until the app stops.
 *
 * - Every stored entry carries the time it was last used; [sweep] removes entries unused for
 *   [maxUnusedMs] (180 days, the retention said in the privacy text) and entries in an older format.
 *   The app sweeps on start and at every guide start, so the limit holds even for entries never read.
 * - When the consent is REFUSED (refused or withdrawn) or NOT_ASKED, [sweep] erases every stored
 *   entry: withdrawing the consent deletes the data, not only stops its use (KVKK m.7, NFG-78).
 *   OUTDATED (the text changed) keeps the entries unused until the user decides again.
 * Keys not matching [PERSONAL_PREFIXES] (plain settings such as the idle time) are never touched.
 */
class ConsentedMemory(
    private val store: KeyValueStore,
    private val consent: () -> ConsentStatus,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxUnusedMs: Long = UNUSED_LIMIT_MS,
) {
    private val lock = Any()
    private val session = HashMap<String, String>()

    /** The value of [key]; [touch] restarts its 180 days (a real use, e.g. a route that is followed). */
    fun get(key: String, touch: Boolean = false): String? = synchronized(lock) {
        if (consent() != ConsentStatus.GRANTED) return session[key]
        val raw = store.getString(key) ?: return null
        val (at, value) = split(raw) ?: run {
            store.remove(listOf(key))
            return null
        }
        val now = clock()
        if (now - at > maxUnusedMs) {
            store.remove(listOf(key))
            return null
        }
        if (touch) store.putString(key, stamp(now, value))
        value
    }

    fun put(key: String, value: String) = synchronized(lock) {
        if (consent() == ConsentStatus.GRANTED) {
            store.putString(key, stamp(clock(), value))
            session.remove(key)
        } else {
            session[key] = value
        }
    }

    fun remove(key: String) = synchronized(lock) {
        session.remove(key)
        store.remove(listOf(key))
    }

    /** Removes expired and old-format entries, or every stored entry without the consent. Returns the count. */
    fun sweep(): Int = synchronized(lock) {
        val status = consent()
        val personal = store.keys().filter(::isPersonal)
        val drop = if (status == ConsentStatus.REFUSED || status == ConsentStatus.NOT_ASKED) {
            personal
        } else {
            val now = clock()
            personal.filter { key ->
                val at = store.getString(key)?.let(::split)?.first
                at == null || now - at > maxUnusedMs
            }
        }
        if (drop.isNotEmpty()) store.remove(drop)
        drop.size
    }

    /** "Tüm verilerimi sil": forgets the in-memory copy too (the caller clears the store). */
    fun forgetSession() = synchronized(lock) { session.clear() }

    private fun stamp(at: Long, value: String) = "$at$SEP$value"

    private fun split(raw: String): Pair<Long, String>? {
        val i = raw.indexOf(SEP)
        if (i <= 0) return null
        val at = raw.substring(0, i).toLongOrNull() ?: return null
        return at to raw.substring(i + 1)
    }

    companion object {
        const val SEP = "\u001F"
        const val UNUSED_LIMIT_MS = 180L * 24 * 60 * 60 * 1000
        val PERSONAL_PREFIXES = listOf("route_", "launcher_map", "folder_", "guide_level_")

        fun isPersonal(key: String) = PERSONAL_PREFIXES.any { key.startsWith(it) }
    }
}
