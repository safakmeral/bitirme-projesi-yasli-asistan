package tr.yasliasistan.core.guide

import tr.yasliasistan.core.action.HandOverReason
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.action.Swipe
import tr.yasliasistan.core.screen.Bounds

/**
 * Sentences of the generic "Ben yapayım" guide (G-41); the app reads them from resources. No
 * sentence carries screen digits: a verification code is never read out (FG-79, ÇEL-01).
 */
interface GuideTexts {
    /** "Sarı halkadaki şuna dokunun: [name]." */
    fun tapNamed(name: String): String

    /** "Sarı halkadaki düğmeye dokunun: [description]." (FG-38: "sağ üstteki üç nokta") */
    fun tapIcon(description: String): String

    /** No speakable name: "Sarı halkadaki yere dokunun." */
    fun tapHere(): String

    /** Long press on the ringed element. */
    fun longPress(words: String?): String

    /** Type into the ringed box; [text] is the user's own text from the command (null = their choice). */
    fun type(text: String?): String

    /** A password or sensitive field: only the user types; nothing is read. */
    fun secretField(): String

    /** The element is not on this part of the page: scroll ([direction] = where the content comes from). */
    fun scroll(direction: ScrollDirection): String

    fun pressBack(): String

    fun pressHome(): String

    /** One launcher move while looking for [app] (the U-1b sentences). [firstFolder] = first folder looked into. */
    fun launcher(move: AppIconSearch.Move, app: String, firstFolder: Boolean): String

    /** Soft correction after a tap on the wrong place (FG-34, NFG-12); the step's sentence follows. */
    fun wrongTap(): String

    /** The wrong tap opened another page: "go back". */
    fun wrongPage(): String

    /** Verification-code screen: where the code is, never the code (FG-79, ÇEL-01). [ringed] = the place is shown. */
    fun codeScreen(ringed: Boolean): String

    /** Scam-like screen (FG-81): touch nothing, go back. */
    fun scamScreen(): String

    /** Nothing of the task is on this screen and no way to it is known. */
    fun notHere(): String

    /** The same step came back several times. */
    fun stuck(): String

    /** The task is done; [finalLine] is the recipe's last advice. */
    fun done(finalLine: String?): String

    /** The task gives the rest to the user's own choice. */
    fun handOver(reason: HandOverReason): String

    /** U-4 (B): pull the notification panel down from the top edge; [again] = it is half open. */
    fun pullShade(again: Boolean): String

    /** U-4 (B): tap the ringed gear of the panel to open Settings. */
    fun tapSettingsGear(): String

    /** U-4 (D): drag the ringed slider ("Kaydırıcıyı sağa sürükleyerek yazıyı büyütün"). */
    fun slide(kind: SliderKind): String

    /** U-4 (D): the value went the other way. */
    fun slideWrongWay(kind: SliderKind): String

    /** U-4 (D): the value changed as asked: congratulations, the guide ends. */
    fun slideDone(kind: SliderKind): String

    /** U-4 (C): the item was not found by scrolling: go back to the Settings main list for its search box. */
    fun searchBack(): String

    /** U-4 (C): tap the ringed search box of Settings. */
    fun searchTap(word: String): String

    /** U-4 (C): type [word] into the search field. */
    fun searchType(word: String): String
}

/** A tap the user made, from the accessibility click event (memory only; [label] may be personal). */
data class UserTap(val packageName: String?, val bounds: Bounds?, val label: String?, val viewId: String?) {
    override fun toString() = "UserTap(pkg=$packageName)"
}

/**
 * What the guide shows after a screen read or a tap: the ring ([ring]), an arrow for a swipe
 * ([swipe]), the sentence to say ([say], null = silent), [wrong] = soft vibration with the
 * correction (FG-34, NFG-12), [ended] = the guide is over.
 */
data class GuideOutput(
    val ring: Bounds? = null,
    val swipe: Swipe? = null,
    val say: String? = null,
    val wrong: Boolean = false,
    val ended: Boolean = false,
    /** U-3: the launcher is still moving (animation): nothing is shown yet, read again soon. */
    val settling: Boolean = false,
) {
    override fun toString() =
        "GuideOutput(ring=${ring != null}, swipe=${swipe != null}, say=${say != null}, wrong=$wrong, ended=$ended, settling=$settling)"
}

/** U-2 folder memory: where an app's launcher folder was last time (launcher layout only). */
interface FolderStore {
    fun load(app: String): FolderPlace?

    fun save(app: String, place: FolderPlace?)

    companion object {
        val NONE = object : FolderStore {
            override fun load(app: String): FolderPlace? = null
            override fun save(app: String, place: FolderPlace?) = Unit
        }
    }
}

/**
 * Signature of a launcher move: changes when the move changes (next page, next folder), so it is
 * spoken. U-3: places are not part of it: an icon that still moves a little (folder animation) is
 * the same target, so its sentence is not restarted; only the ring follows it.
 */
object LauncherMoves {
    fun signature(view: LauncherView, move: AppIconSearch.Move): Int {
        val kind = when (move) {
            is AppIconSearch.Move.Found -> "found${move.inFolder}"
            is AppIconSearch.Move.OpenFolder -> "folder${view.folders.indexOf(move.folder)}${move.known}"
            is AppIconSearch.Move.SwipePage -> "swipe${move.toRight}"
            is AppIconSearch.Move.Search -> "search"
            else -> move.toString()
        }
        return "$kind/${view.surface}/${view.page}".hashCode().let { if (it == 0) 1 else it }
    }
}
