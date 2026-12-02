package tr.yasliasistan.core.guide

import tr.yasliasistan.core.action.ElementRef
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.action.StepPlanner
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.decision.InstalledApp
import tr.yasliasistan.core.decision.SystemScreen
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.text.TurkishText

/**
 * Taps the first clickable element whose visible name is one of [names] (normalized; the first
 * part of a merged label: "Ekran, Parlaklık, ..." is "Ekran"). A one-word name must match exactly
 * ("Ekran" is not "Ekran kilidi"); a longer one may start the label. Pure; used by both modes.
 */
class LabelTap(names: List<String>) : StepPlanner {
    /** The names as written (for a route that is saved or spoken). */
    val shownNames: List<String> = names
    val names: List<String> = names.map { TurkishText.normalize(it).trim() }

    override fun plan(screen: ScreenSnapshot): ScreenAction? =
        screen.elements.firstOrNull(::tappable)?.let { ScreenAction.Tap(ElementRef.of(it)) }

    /** A row or button with the name; a slider or switch of the same name is the setting itself, not a way to it. */
    fun tappable(e: ScreenElement): Boolean =
        e.clickable && e.enabled && !e.secret && e.role != ElementRole.SLIDER && e.role != ElementRole.SWITCH && matches(e)

    fun matches(e: ScreenElement): Boolean = e.label?.let(::matchesText) ?: false

    /** The visible name [text] (its first part) is one of [names] (tolerant, see [similar]). */
    fun matchesText(text: String): Boolean {
        val first = TurkishText.normalize(text.substringBefore(',')).trim()
        return names.any { n -> first == n || (' ' in n && first.startsWith(n)) || similar(n, first) }
    }

    private companion object {
        /** Joining words that do not tell two menu names apart ("Yazı tipi ve boyutu"). */
        val GLUE = setOf("ve", "ile", "and", "&")

        fun words(s: String) = s.split(' ', '-', '/').filter { it.isNotEmpty() && it !in GLUE }.toSet()

        /**
         * U-5 (device finding): the model said "Yazı boyutu ve stili" / "Yazı tipi boyutu ve stili",
         * the A15 shows "Yazı tipi ve boyutu". Two names of two or more words match when they start
         * with the same word and share all words of the shorter one but at most one (and at least
         * two). One-word names stay exact ("Ekran" is not "Ekran modu").
         */
        fun similar(want: String, label: String): Boolean {
            val a = words(want)
            val b = words(label)
            if (a.size < 2 || b.size < 2) return false
            if (want.substringBefore(' ') != label.substringBefore(' ')) return false
            val shared = a.count { it in b }
            return shared >= 2 && shared >= minOf(a.size, b.size) - 1
        }
    }
}

/** What a slider changes (U-4 last step of a Settings recipe). */
enum class SliderKind { TEXT_SIZE, BRIGHTNESS }

/**
 * U-4 last step: the setting's own slider (by view id, then by name). The guide rings it, says which
 * way to drag it and watches its value ([value]); a change in the [increase] direction ends the
 * recipe with congratulations. Pure; "Sen yap" (G-47) would see a tap target.
 */
class SliderAdjust(
    val kind: SliderKind,
    private val viewIds: List<String>,
    names: List<String> = emptyList(),
    val increase: Boolean = true,
) : StepPlanner {
    private val names = names.map { TurkishText.normalize(it).trim() }

    fun find(screen: ScreenSnapshot): ScreenElement? =
        screen.elements.firstOrNull { e -> e.role == ElementRole.SLIDER && e.enabled && viewIds.any { id -> e.viewId?.endsWith(":id/$id") == true } }
            ?: screen.elements.firstOrNull { e ->
                e.role == ElementRole.SLIDER && e.enabled && e.label?.let { TurkishText.normalize(it).trim() } in names
            }

    override fun plan(screen: ScreenSnapshot): ScreenAction? = find(screen)?.let { ScreenAction.Tap(ElementRef.of(it)) }

    /** The slider's value: its range value, else a number in its name (One UI's font bar says "2"). */
    fun value(e: ScreenElement): Float? =
        e.rangeValue ?: e.label?.trim()?.takeIf { l -> l.length <= 4 && l.isNotEmpty() && l.all(Char::isDigit) }?.toFloatOrNull()
}

/**
 * Ready step lists the guide (and later "Sen yap", G-47) can follow. U-4: labels and view ids read
 * with `uiautomator dump` on the student's Galaxy A15 (One UI, Android 16): Ayarlar main list
 * "Ekran"; Ekran page "Yazı tipi ve boyutu" and the brightness bar `brightness_seekbar`; the font
 * page titled "Yazı tipi ve boyutu" with the bar `font_size_seek_bar` (+/- buttons beside it).
 * AOSP/English alternatives are kept; each step names its app so a step never acts on another
 * app's screen.
 */
object GuideRecipes {
    const val SETTINGS_PACKAGE = "com.android.settings"
    const val SYSTEM_UI_PACKAGE = "com.android.systemui"

    /**
     * U-5 (device finding, A15): the Settings search runs in its own package
     * (`com.android.settings.intelligence`); it is still Settings for the guide and the user.
     */
    fun isSettings(pkg: String?): Boolean =
        pkg != null && (pkg == SETTINGS_PACKAGE || pkg.startsWith("$SETTINGS_PACKAGE.") || pkg.startsWith("com.samsung.android.settings"))

    /** [front] counts as [need]: the same package, or both are parts of Settings. */
    fun samePlace(front: String?, need: String?): Boolean = front == need || (isSettings(need) && isSettings(front))
    private const val SETTINGS_LABEL = "Ayarlar"
    private const val FONT_STEP = "Yazı tipi boyutu"
    private const val DISPLAY_STEP = "Ekran"

    /**
     * U-4 (decision B): the gear of the pulled-down notification panel; on the A15
     * `com.android.systemui:id/settings_button`, described "Ayarlar".
     */
    fun settingsGear(screen: ScreenSnapshot): ScreenElement? =
        screen.elements.firstOrNull { e -> e.packageName == SYSTEM_UI_PACKAGE && e.clickable && e.viewId?.endsWith(":id/settings_button") == true }
            ?: screen.elements.firstOrNull { e ->
                e.packageName == SYSTEM_UI_PACKAGE && e.clickable && e.label?.let { TurkishText.normalize(it).trim() } in GEAR_NAMES
            }

    /** The notification panel is down (its own elements are on the screen). */
    fun shadeOpen(screen: ScreenSnapshot): Boolean =
        screen.elements.any { e -> e.packageName == SYSTEM_UI_PACKAGE && e.viewId?.let { id -> SHADE_IDS.any { id.endsWith(":id/$it") } } == true }

    /**
     * U-4 (decision C): the Settings search box: on the A15 at the bottom of the main list
     * (`search_plate`, "Ara"), elsewhere a search icon.
     */
    fun settingsSearch(screen: ScreenSnapshot): ScreenElement? =
        screen.elements.firstOrNull { e ->
            isSettings(e.packageName) && e.clickable && e.viewId?.let { id -> SEARCH_IDS.any { id.endsWith(":id/$it") } } == true
        } ?: screen.elements.firstOrNull { e ->
            isSettings(e.packageName) && e.clickable && !e.editable && e.label?.let { TurkishText.normalize(it).trim() } in SEARCH_NAMES
        }

    /** What to type into the Settings search for a step that is hard to find (decision C). */
    fun searchWord(step: TaskStep): String? = when (step.name) {
        FONT_STEP, SLIDER_STEP -> "yazı"
        DISPLAY_STEP -> "ekran"
        BRIGHTNESS_STEP -> "parlaklık"
        else -> null
    }

    const val TEXT_SIZE_SLIDER_STEP = "Yazı boyutu çubuğu"
    private const val SLIDER_STEP = TEXT_SIZE_SLIDER_STEP
    private const val BRIGHTNESS_STEP = "Parlaklık"
    private val GEAR_NAMES = setOf("ayarlar", "settings", "ayarlari ac", "open settings")
    private val SHADE_IDS = listOf("header_clock", "qs_button", "settings_button", "brightness_slider", "quick_qs_panel", "qs_panel")
    private val SEARCH_IDS = listOf("search_plate", "search_src_text", "search", "search_action_bar", "homepage_search")
    private val SEARCH_NAMES = setOf("ara", "arama", "ayarlarda ara", "search", "search settings")

    /** Settings -> Ekran (-> Yazı tipi boyutu ve stili); the user changes the value. */
    fun settings(screen: SystemScreen): List<TaskStep> {
        val open = TaskStep(
            StepPlanner.fixed(ScreenAction.OpenApp(InstalledApp(SETTINGS_LABEL, SETTINGS_PACKAGE, ""))),
            explore = null,
            name = SETTINGS_LABEL,
        )
        val display = TaskStep(LabelTap(listOf("Ekran", "Display")), inPackage = SETTINGS_PACKAGE, explore = ScrollDirection.DOWN, name = DISPLAY_STEP)
        val done = TaskStep(StepPlanner.fixed(ScreenAction.Done), explore = null)
        return when (screen) {
            SystemScreen.BRIGHTNESS -> listOf(
                open,
                display,
                TaskStep(
                    SliderAdjust(SliderKind.BRIGHTNESS, listOf("brightness_seekbar"), listOf("Parlaklık", "Brightness")),
                    inPackage = SETTINGS_PACKAGE,
                    explore = ScrollDirection.DOWN,
                    name = BRIGHTNESS_STEP,
                ),
                done,
            )
            SystemScreen.TEXT_SIZE -> listOf(
                open,
                display,
                TaskStep(
                    LabelTap(
                        listOf(
                            "Yazı tipi ve boyutu", "Yazı tipi boyutu ve stili", "Yazı tipi boyutu", "Ekran boyutu ve metin", "Yazı boyutu",
                            "Font size and style", "Font size", "Display size and text",
                        ),
                    ),
                    inPackage = SETTINGS_PACKAGE,
                    explore = ScrollDirection.DOWN,
                    name = FONT_STEP,
                ),
                TaskStep(
                    SliderAdjust(SliderKind.TEXT_SIZE, listOf("font_size_seek_bar", "font_size_seekbar")),
                    inPackage = SETTINGS_PACKAGE,
                    explore = ScrollDirection.DOWN,
                    name = SLIDER_STEP,
                ),
                done,
            )
        }
    }
}
