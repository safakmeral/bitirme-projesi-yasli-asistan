package tr.yasliasistan.core.guide

/**
 * Decides what the photo guide says on each screen read (U-1a), so it never loops back to the
 * paperclip after the photo was sent:
 * - Once the photo is chosen (PREVIEW was seen) and the user lands in the chat with more photo
 *   messages than before, the task is DONE (also when the user pressed Send without the ring).
 * - Leaving the preview to the chat (or out of WhatsApp) without that evidence is never treated as
 *   "start again": the guide asks ONCE whether the photo was sent, then only rings silently and
 *   ends after [askGraceMs] unless the user starts attaching again.
 * - Loop guard: one step is spoken at most [maxShows] times; the next time the guide asks the
 *   user once whether they are stuck, and afterwards only the ring follows the step.
 * Pure state, no Android, no screen content: only step codes and a media count are kept.
 */
class PhotoGuideProgress(
    private val maxShows: Int = 3,
    private val repeatMs: Long = 25_000L,
    private val askGraceMs: Long = 20_000L,
) {
    enum class Say {
        /** Speak this step's sentence and ring its target. */
        STEP,
        /** Keep the ring on the target, say nothing. */
        NONE,
        /** The photo was sent: congratulate and stop. */
        DONE,
        /** Left the preview without visible proof: "Did you send it?" (once). */
        ASK_SENT,
        /** The same step came back too often: "Are you stuck?" (once per step). */
        ASK_STUCK,
        /** Asked already and nothing more happened: end the guide quietly. */
        FINISH,
    }

    data class Decision(val step: PhotoGuideStep, val say: Say) {
        val ends: Boolean get() = say == Say.DONE || say == Say.FINISH
    }

    /** Loop guard shared with the generic guide (G-41). */
    private val guard = GuideLoopGuard<PhotoGuideStep>(maxShows, repeatMs)

    /** The photo was chosen (PREVIEW seen) and not backed out to the gallery since. */
    var photoChosen = false
        private set
    private var mediaBefore: Int? = null
    private var askedAt: Long? = null

    /**
     * [step] = the classified screen, [page] = a signature that changes when a launcher page changes,
     * [mediaCount] = photo messages visible when [step] is CHAT (else ignored), [now] = clock in ms.
     */
    fun observe(step: PhotoGuideStep, now: Long, page: Int = 0, mediaCount: Int = 0): Decision {
        when {
            step == PhotoGuideStep.PREVIEW -> {
                photoChosen = true
                askedAt = null
            }
            // Backed out of the preview into the gallery / attach sheet: a normal retry.
            step == PhotoGuideStep.GALLERY || step == PhotoGuideStep.ATTACH_SHEET -> {
                photoChosen = false
                askedAt = null
            }
            photoChosen -> return afterPreview(step, now, mediaCount)
            step == PhotoGuideStep.CHAT -> mediaBefore = mediaCount
        }
        return normal(step, now, page)
    }

    private fun afterPreview(step: PhotoGuideStep, now: Long, mediaCount: Int): Decision {
        val before = mediaBefore
        if (step == PhotoGuideStep.CHAT && before != null && mediaCount > before) return remember(step, now, Say.DONE)
        val asked = askedAt
        return when {
            asked == null -> {
                askedAt = now
                remember(step, now, Say.ASK_SENT)
            }
            now - asked > askGraceMs -> remember(step, now, Say.FINISH)
            else -> remember(step, now, Say.NONE)
        }
    }

    // A launcher move never shown before (U-1b: next page, next folder) is exploring, not looping.
    private fun normal(step: PhotoGuideStep, now: Long, page: Int): Decision = Decision(
        step,
        when (guard.observe(step, now, page)) {
            GuideLoopGuard.Verdict.SAY -> Say.STEP
            GuideLoopGuard.Verdict.SILENT -> Say.NONE
            GuideLoopGuard.Verdict.ASK_STUCK -> Say.ASK_STUCK
        },
    )

    private fun remember(step: PhotoGuideStep, now: Long, say: Say): Decision {
        guard.touch(step, now)
        return Decision(step, say)
    }
}
