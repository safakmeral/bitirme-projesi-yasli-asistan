package tr.yasliasistan.core.guide

import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.action.StepPlanner
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.decision.InstalledApp
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.text.TurkishText

/**
 * U-4: the phone the route is asked for. Only fixed build values (no personal data): brand, model,
 * Android version and the maker's skin version ("One UI 8.0"), null when unknown.
 */
data class DeviceInfo(val brand: String, val model: String, val android: String, val skin: String?) {
    /** The line sent with a route question. */
    fun describe(): String = listOfNotNull("$brand $model", "Android $android", skin).joinToString(", ")

    /** Recipes are kept per device and system version: another phone or an update may have other menus. */
    val key: String get() = TurkishText.normalize("$brand|$model|$android|${skin.orEmpty()}")
}

/** U-4: a Settings goal the guide can find a way to. [searchWord] is typed into the Settings search. */
enum class RouteGoal(val key: String, val goalText: String, val searchWord: String) {
    TEXT_SIZE("text_size", "Yazı boyutunu büyütmek. Hedef, yazı boyutu çubuğunun olduğu sayfa.", "yazı"),
}

/**
 * U-4: one route question to the language model with the device and the goal only (no screen
 * content). Null = no answer (no cloud consent, not set up, failure, "cannot do"); the caller then
 * uses the offline route. Implementations check the consent gate before anything else.
 */
fun interface RouteAsker {
    fun route(goal: RouteGoal, device: DeviceInfo): List<String>?
}

/**
 * U-4 last fallback: the route's next item is not on [screen] (not by scrolling, not by the Settings
 * search): the masked screen goes with one question; the answer is the label of one element of
 * [screen] to tap now, read from the screen itself (never the model's text). Null = no answer.
 */
fun interface ScreenStepAsker {
    fun next(goal: RouteGoal, screen: ScreenSnapshot): String?
}

/** U-4: saved routes (on-device recipes, G-45). The app keeps them only with the recipe consent (FG-42). */
interface RouteRecipeStore {
    fun load(goal: RouteGoal, deviceKey: String): List<String>?

    fun save(goal: RouteGoal, deviceKey: String, labels: List<String>)

    companion object {
        val NONE = object : RouteRecipeStore {
            override fun load(goal: RouteGoal, deviceKey: String): List<String>? = null
            override fun save(goal: RouteGoal, deviceKey: String, labels: List<String>) = Unit
        }
    }
}

/** Where a route came from (codes only, for the log). */
enum class RouteSource { RECIPE, MODEL, OFFLINE }

class SettingsRoute(val goal: RouteGoal, val steps: List<TaskStep>, val source: RouteSource) {
    /** Labels of the route steps (the Settings item names), in order. */
    val labels: List<String> get() = steps.filter { it.planner is LabelTap }.mapNotNull { it.name }

    override fun toString() = "SettingsRoute($goal, steps=${steps.size}, $source)"
}

/**
 * U-4 route choice for a Settings goal: (1) a saved recipe of this device, no model call (FG-43);
 * (2) one model question with the device and goal only, when the cloud is allowed; (3) the offline
 * route ([GuideRecipes], real A15 labels). Every label is checked on the live screen before it is
 * shown or tapped ([LabelTap] only matches what is there). [saveSuccess] keeps a route that reached
 * the goal, only when [recipeAllowed] (FG-42) and only when it came from the model.
 */
class SettingsRoutes(
    private val device: DeviceInfo,
    private val asker: RouteAsker?,
    private val store: RouteRecipeStore,
    private val recipeAllowed: () -> Boolean,
) {
    fun route(goal: RouteGoal): SettingsRoute {
        store.load(goal, device.key)?.let(::clean)?.takeIf { it.isNotEmpty() }?.let {
            return SettingsRoute(goal, stepsOf(goal, it), RouteSource.RECIPE)
        }
        asker?.route(goal, device)?.let(::clean)?.takeIf { it.isNotEmpty() }?.let {
            return SettingsRoute(goal, stepsOf(goal, it), RouteSource.MODEL)
        }
        return SettingsRoute(goal, offline(goal), RouteSource.OFFLINE)
    }

    /** The goal screen was reached along [taken] (labels the user or the assistant really tapped). */
    fun saveSuccess(route: SettingsRoute, taken: List<String>) {
        if (route.source != RouteSource.MODEL || !recipeAllowed()) return
        val labels = clean(taken)
        if (labels.isNotEmpty()) store.save(route.goal, device.key, labels)
    }

    companion object {
        const val MAX_LABELS = 6
        const val MAX_LABEL_CHARS = 40
        private val APP_NAMES = setOf("ayarlar", "settings")

        /** Plain, short menu names only; the Settings app itself and duplicates are dropped. */
        fun clean(labels: List<String>): List<String> = labels.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= MAX_LABEL_CHARS && it.none { c -> c == '[' || c == ']' || c == '<' || c == '>' || c == '\n' } }
            .filter { TurkishText.normalize(it).trim() !in APP_NAMES }
            .distinctBy { TurkishText.normalize(it).trim() }
            .take(MAX_LABELS)
            .toList()

        /** Open Settings, tap each label (found by scrolling if needed), then the goal's own control. */
        fun stepsOf(goal: RouteGoal, labels: List<String>): List<TaskStep> = buildList {
            add(openSettings())
            completed(goal, labels).forEach { label ->
                // A known item keeps the offline names too (the A15 says "Yazı tipi ve boyutu").
                val known = offlineItems(goal).firstOrNull { it.matchesText(label) }
                val names = listOf(label) + (known?.shownNames.orEmpty())
                add(TaskStep(LabelTap(names), inPackage = GuideRecipes.SETTINGS_PACKAGE, explore = ScrollDirection.DOWN, name = label))
            }
            add(goalStep(goal))
            add(TaskStep(StepPlanner.fixed(ScreenAction.Done), explore = null))
        }

        /**
         * U-5 (device finding): a saved route "[Ekran]" stopped one page short of the goal. Items of
         * the offline route that no label of [labels] stands for are added after the last one that
         * is there, in their order, so a short route still reaches the goal's page.
         */
        fun completed(goal: RouteGoal, labels: List<String>): List<String> {
            val items = offlineItems(goal)
            // Another way to the goal (no offline item in it) is left as it is.
            val first = items.indexOfFirst { item -> labels.any(item::matchesText) }
            if (first < 0) return labels
            val out = labels.toMutableList()
            var at = 0
            items.drop(first).forEach { item ->
                val i = out.indexOfFirst(item::matchesText)
                if (i >= 0) {
                    at = i + 1
                } else {
                    out.add(at, item.shownNames.first())
                    at++
                }
            }
            return out
        }

        /** The offline route's menu items (their LabelTaps), in order. */
        private fun offlineItems(goal: RouteGoal): List<LabelTap> = offline(goal).mapNotNull { it.planner as? LabelTap }

        fun offline(goal: RouteGoal): List<TaskStep> = when (goal) {
            RouteGoal.TEXT_SIZE -> GuideRecipes.settings(tr.yasliasistan.core.decision.SystemScreen.TEXT_SIZE)
        }

        /** The control the goal ends on (the user changes the value; the guide watches it). */
        fun goalStep(goal: RouteGoal): TaskStep = when (goal) {
            RouteGoal.TEXT_SIZE -> TaskStep(
                SliderAdjust(SliderKind.TEXT_SIZE, listOf("font_size_seek_bar", "font_size_seekbar")),
                inPackage = GuideRecipes.SETTINGS_PACKAGE,
                explore = ScrollDirection.DOWN,
                name = GuideRecipes.TEXT_SIZE_SLIDER_STEP,
            )
        }

        private fun openSettings() = TaskStep(
            StepPlanner.fixed(ScreenAction.OpenApp(InstalledApp("Ayarlar", GuideRecipes.SETTINGS_PACKAGE, ""))),
            explore = null,
            name = "Ayarlar",
        )
    }
}
