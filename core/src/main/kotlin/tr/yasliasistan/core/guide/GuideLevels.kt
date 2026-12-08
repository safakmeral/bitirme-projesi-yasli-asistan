package tr.yasliasistan.core.guide

import tr.yasliasistan.core.Defaults
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.text.TurkishText

/**
 * G-42 / FG-35: how much the "Ben yapayım" guide says. The same task is guided in less detail as
 * the user succeeds with it: FULL (ring + whole sentence), SHORT (ring + "Şimdi: Ekran."), BRIEF
 * (only the next item's name; the ring appears when the user asks for help, FG-37).
 */
enum class GuideLevel { FULL, SHORT, BRIEF }

/**
 * Level rule (FG-35, MAKALE-03 "fading"): a per-task success count. A guide finished without help
 * adds one; asking for help or getting stuck takes one away (the user needs more detail again).
 * Pure logic: the app keeps only the count per built-in task key (no personal data).
 */
object GuideLevelPolicy {
    /** Successful guides needed for SHORT and for BRIEF. */
    const val SHORT_AFTER = 1
    const val BRIEF_AFTER = 3
    private const val MAX_COUNT = BRIEF_AFTER + 2

    fun levelFor(successes: Int): GuideLevel = when {
        successes >= BRIEF_AFTER -> GuideLevel.BRIEF
        successes >= SHORT_AFTER -> GuideLevel.SHORT
        else -> GuideLevel.FULL
    }

    /** New count after a guide: [finished] = the goal was reached, [helped] = help was asked or offered and taken. */
    fun after(successes: Int, finished: Boolean, helped: Boolean): Int = when {
        helped || !finished -> (successes - 1).coerceAtLeast(0)
        else -> (successes + 1).coerceAtMost(MAX_COUNT)
    }
}

/** Shorter tap sentences of the lower levels (the app reads them from resources). */
interface ShortGuideTexts {
    /** SHORT: "Şimdi: [name]." */
    fun tapShort(name: String): String

    /** BRIEF: "Sıradaki: [name]." */
    fun tapBrief(name: String): String
}

/**
 * [GuideTexts] at the current [level]: only the plain tap sentences get shorter. Warnings (code
 * screen, scam, secret field), corrections and launcher moves always stay in full.
 */
class LeveledGuideTexts(
    private val base: GuideTexts,
    private val short: ShortGuideTexts,
    @Volatile var level: GuideLevel = GuideLevel.FULL,
) : GuideTexts by base {

    override fun tapNamed(name: String): String = when (level) {
        GuideLevel.FULL -> base.tapNamed(name)
        GuideLevel.SHORT -> short.tapShort(name)
        GuideLevel.BRIEF -> short.tapBrief(name)
    }

    override fun tapIcon(description: String): String = when (level) {
        GuideLevel.FULL -> base.tapIcon(description)
        GuideLevel.SHORT -> short.tapShort(description)
        GuideLevel.BRIEF -> short.tapBrief(description)
    }
}

/**
 * FG-36 / V-18: when the user does nothing for [idleMs] (no tap, no screen change) while a step is
 * shown, help is offered once for that step. Pure timer: the guide loop feeds it.
 */
class InactivityHelp(private val idleMs: Long = Defaults.GUIDE_IDLE_HELP_MS) {
    private var lastActivity = 0L
    private var started = false
    private var offeredFor: Any? = null
    private var step: Any? = null

    /** The user tapped or the screen changed. */
    fun activity(now: Long) {
        lastActivity = now
        started = true
    }

    /** [key] identifies the step shown now; a new step restarts the wait. */
    fun showing(key: Any?, now: Long) {
        if (key != step) {
            step = key
            activity(now)
        }
    }

    /** True once per step when the user has been idle for [idleMs]. */
    fun shouldOffer(now: Long): Boolean {
        if (!started || step == null || offeredFor == step) return false
        if (now - lastActivity < idleMs) return false
        offeredFor = step
        return true
    }
}

/**
 * FG-39: switching between "Ben yapayım" and "Sen yap" in the middle of a task. The other mode
 * continues from the first step not yet done, so no step is lost or done twice.
 */
object ModeSwitch {
    /** Steps left after [done] steps; [runnable] drops steps only the user can do (e.g. a slider) for "Sen yap". */
    fun remaining(steps: List<TaskStep>, done: Int, runnable: (TaskStep) -> Boolean = { true }): List<TaskStep> =
        steps.drop(done.coerceIn(0, steps.size)).filter(runnable)
}

/** Spoken words that steer a running guide or task (G-42). Whole utterance only, on the device. */
enum class GuideCommand {
    /** "Yardım": show the step again, in full, with the ring (FG-37). */
    HELP,

    /** "Sen yap": the assistant does the rest (FG-39). */
    DO_IT,

    /** "Ben yapayım": the user does the rest, the assistant shows (FG-39). */
    SELF,
}

object GuideCommands {
    private val fillers = setOf("lutfen", "tamam", "peki", "o", "zaman", "artik", "simdi", "hadi")

    private val table: Map<GuideCommand, List<String>> = mapOf(
        GuideCommand.HELP to listOf(
            "yardim", "yardim et", "yardim edin", "yardim eder misin", "yardim eder misiniz", "yardim lazim",
            "yardim istiyorum", "nereye basacagim", "nereye dokunacagim", "bulamadim", "goremedim",
        ),
        GuideCommand.DO_IT to listOf(
            "sen yap", "siz yapin", "sen yapar misin", "siz yapar misiniz", "sen hallet", "sen yapiver",
        ),
        GuideCommand.SELF to listOf(
            "ben yapayim", "ben yaparim", "kendim yapayim", "kendim yaparim", "ben yapacagim", "bana goster",
            "ben yapayim sen goster",
            // M-2b (k31, k32): "Bu nasıl yapılır, bana göster", "Ben yapayım, sen bana yol göster".
            "bu nasil yapilir bana goster", "nasil yapilir bana goster", "nasil yapilir goster",
            "ben yapayim sen bana yol goster", "ben yapayim bana yol goster", "ben yapayim yol goster",
            "sen bana yol goster", "bana yol goster", "yol goster",
        ),
    )

    fun match(text: String): GuideCommand? {
        val words = TurkishText.tokens(text).filterNot { it in fillers }.joinToString(" ")
        if (words.isEmpty()) return null
        return table.entries.firstOrNull { (_, phrases) -> words in phrases }?.key
    }
}
