package tr.yasliasistan.core.guide

/**
 * No-loop guard of "Ben yapayım" (U-1a, G-41), shared by the WhatsApp photo guide
 * ([PhotoGuideProgress]) and the generic [GuideExecutor]:
 * - a step is spoken again only when it comes back after another step or after [repeatMs];
 * - one step is spoken at most [maxShows] times; the next time the user is asked once whether they
 *   are stuck, afterwards only the ring follows the step;
 * - a launcher move never shown before ([observe] `page` != 0: next page, next folder) is
 *   exploring, not looping: it is spoken and not counted.
 * Pure state over step keys; no screen content is kept.
 */
class GuideLoopGuard<K : Any>(
    private val maxShows: Int = 3,
    private val repeatMs: Long = 25_000L,
) {
    enum class Verdict {
        /** Speak the step and ring its target. */
        SAY,

        /** Keep the ring, say nothing. */
        SILENT,

        /** The step came back too often: ask once whether the user is stuck. */
        ASK_STUCK,
    }

    private var last: K? = null
    private var lastPage = 0
    private val seenPages = HashSet<Int>()
    private var lastSaidAt = 0L
    private val shows = HashMap<K, Int>()
    private val stuckAsked = HashSet<K>()

    fun observe(key: K, now: Long, page: Int = 0): Verdict {
        val newPage = page != 0 && (seenPages.add(page) || (last == key && lastPage != page))
        lastPage = page
        if (newPage) {
            touch(key, now)
            return Verdict.SAY
        }
        if (last == key && now - lastSaidAt <= repeatMs) {
            last = key
            return Verdict.SILENT
        }
        val count = (shows[key] ?: 0) + 1
        shows[key] = count
        touch(key, now)
        return when {
            count <= maxShows -> Verdict.SAY
            stuckAsked.add(key) -> Verdict.ASK_STUCK
            else -> Verdict.SILENT
        }
    }

    /** Something was said for [key] outside [observe] (a question, a correction). */
    fun touch(key: K, now: Long) {
        lastSaidAt = now
        last = key
    }
}
