package tr.yasliasistan.core.guide

import tr.yasliasistan.core.action.Point
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.ScrollDirection
import tr.yasliasistan.core.action.Swipe
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.action.frontPackage
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ScreenAlert
import tr.yasliasistan.core.screen.ScreenAlerts
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.text.TurkishText

/**
 * "Ben yapayım" executor (PLAN G-41; FG-30, FG-34, FG-38, NFG-12, FG-79). It follows the same
 * [TaskStep] list that "Sen yap" runs with [tr.yasliasistan.core.action.TaskRunner] (rule plans,
 * recipes, language-model plans) but never touches the screen (FG-30): each step's planner is
 * asked for its action on the live screen and the action is SHOWN instead of done:
 * - a tap / long press / typing: a ring around the element and one sentence; a symbol-only button
 *   is described in words ("sağ üstteki üç nokta", FG-38, [IconWords]);
 * - "open the app": the launcher search of the photo guide ([AppIconSearch]: pages, folders, folder
 *   memory U-2), one move at a time;
 * - the element is further down: an arrow and "kaydırın"; back / home: the sentence only.
 *
 * Progress comes from the user's own taps ([onTap], from accessibility click events) and from the
 * screen ([onScreen], read while the guide runs): a tap on the ringed element moves to the next
 * step; a tap elsewhere gives a soft correction with vibration and shows the element again (FG-34,
 * NFG-12); a tap that opened a wrong page asks for "geri". The user may also go another way: the
 * furthest step whose element is on the screen is where the user is, and going back is followed.
 *
 * A verification-code screen is never read out (FG-79, ÇEL-01): only where the code is (a ring)
 * and "kendiniz bakın"; a scam-like screen gets the warning only (FG-81). [GuideLoopGuard] keeps a
 * step from being repeated endlessly. Pure state: no Android, no logging, no screen text kept
 * beyond the current screen (only label hashes of the page for "same page?").
 */
class GuideExecutor(
    private val steps: List<TaskStep>,
    private val texts: GuideTexts,
    /** The recipe's last advice, said when the last step is reached. */
    private val finalLine: String? = null,
    private val folders: FolderStore = FolderStore.NONE,
    private val guard: GuideLoopGuard<Any> = GuideLoopGuard(),
    /** Display size in pixels (for "sağ üstteki"); null = estimated from the elements. */
    private val screenSize: () -> Pair<Int, Int>? = { null },
    /** U-4 (A): the launcher map; the guide also refreshes it from launcher screens it reads. */
    private val map: LauncherMapPort = LauncherMapPort.NONE,
    /** U-4 (C): word to type into the Settings search when a step's item is not found by scrolling. */
    private val searchWords: (TaskStep) -> String? = { null },
    /** U-4 (B): Settings is opened from the notification panel's gear, not from the launcher. */
    private val settingsViaShade: Boolean = true,
    /**
     * U-4 last fallback: the step's item was found neither by scrolling nor by the Settings search;
     * one masked question about this screen gives the label to tap now (null = no answer, no cloud).
     * Called on the guide's worker thread; at most [MAX_MODEL_ASKS] times, once per page.
     */
    private val stepAsker: ((ScreenSnapshot) -> String?)? = null,
    /** U-4: the goal's control is on the screen; [taken] = route labels really tapped (null = search used). */
    private val onGoal: (taken: List<String>?) -> Unit = {},
) {
    /** Index of the step shown now. */
    var index = 0
        private set

    var ended = false
        private set

    /** U-4: a launcher map entry was wrong during this guide (the app may offer the tour again). */
    var mapMissed = false
        private set

    private data class Key(val kind: String, val step: Int)

    private class Cue(
        val key: Key,
        val sentence: String,
        val ring: Bounds? = null,
        val swipe: Swipe? = null,
        /** The element the user should tap (judged in [onTap]). */
        val target: ScreenElement? = null,
        val page: Int = 0,
        val ends: Boolean = false,
        /** Launcher step whose first unknown folder is now spoken ("let us look"). */
        val folderStep: Int? = null,
        /** U-3: the launcher is still moving; nothing is shown and the step is not judged. */
        val hold: Boolean = false,
        /** Route label of the ringed item (recorded when tapped, U-4 recipes). */
        val label: String? = null,
    )

    private val settle = LauncherSettle()

    private var shown: Cue? = null
    private var shownPage = 0
    private var shownPackage: String? = null

    private val searches = HashMap<Int, AppIconSearch>()
    private val folderSpoken = HashSet<Int>()

    /** Page (label hash) a correct tap of the step led to; the step is not re-shown on that page. */
    private val confirmedOn = HashMap<Int, Int>()

    /** Page where Back / scroll steps were shown first; a new page means they were done. */
    private val startPage = HashMap<Int, Int>()

    /** Page a wrong tap opened: "geri" until the user leaves it. */
    private var detour: Int? = null

    /** U-4 (B): when the notification panel route of a step began (it gives way to the launcher later). */
    private val shadeSince = HashMap<Int, Long>()

    /** U-4 (D): the slider's value when its step was first shown; whether it went the wrong way. */
    private val sliderBase = HashMap<Int, Float>()
    private val sliderWrong = HashSet<Int>()

    /** U-4 (C): scrolling for a step's item: since when and which list parts were seen. */
    private val exploreSince = HashMap<Int, Long>()
    private val explorePages = HashMap<Int, MutableSet<Int>>()

    /** U-4 (C): the Settings search is being used for steps from [SearchMode.from] on. */
    private class SearchMode(val word: String, val from: Int, val since: Long)

    private var searchMode: SearchMode? = null

    /** U-5: step and place of the element seen in the last read (the ring waits for a still list). */
    private var lastPlace: Pair<Int, Bounds>? = null

    /** U-5: when the panel's gear was tapped (Settings is opening). */
    private var gearTappedAt = Long.MIN_VALUE / 2

    /** U-5: Settings was in front during this guide (the launcher is never offered again). */
    var wasInSettings = false
        private set

    /** U-4: steps whose Settings search was already tried (the model is asked next). */
    private val searchTried = HashSet<Int>()
    private var searchUsed = false

    /** U-4: an item the model named for this screen, shown before step [Improvised.step]. */
    private class Improvised(val step: Int, val tap: LabelTap, val label: String)

    private var improvised: Improvised? = null
    private var modelAsks = 0
    private val askedPages = HashSet<Int>()

    /** U-4: route labels the user really tapped (or whose page was reached), in order. */
    private val taken = ArrayList<String>()
    private var goalReported = false

    /** A new screen read (the guide polls while it runs). */
    fun onScreen(screen: ScreenSnapshot, now: Long): GuideOutput {
        if (ended) return GuideOutput(ended = true)
        return present(cue(screen, now), screen, now)
    }

    /**
     * The user tapped [tap]; [after] is the screen once it settled (null = could not be read).
     * Taps outside the app of the shown step (the assistant's bubble, the system bar) are not judged.
     */
    fun onTap(tap: UserTap, after: ScreenSnapshot?, now: Long): GuideOutput {
        if (ended) return GuideOutput(ended = true)
        val cue = shown
        val target = cue?.target
        val judged = target != null && tap.packageName != null && tap.packageName == shownPackage
        if (judged && hits(tap, target!!)) {
            took(cue.label)
            if (cue.key.kind == IMPROVISED) improvised = null
            if (cue.key.kind == SHADE && cue.target != null) gearTappedAt = now
            // A launcher move (folder, page), the panel's gear, the search box or the slider is not a
            // step of its own: the screen tells what comes next.
            if (cue.key.kind in NOT_STEPS) return after?.let { onScreen(it, now) } ?: GuideOutput()
            val step = cue.key.step
            index = maxOf(index, step + 1)
            if (after != null) confirmedOn[step] = page(after)
            return after?.let { onScreen(it, now) } ?: GuideOutput()
        }
        if (after == null) return GuideOutput(ring = cue?.ring)
        val before = index
        val pageBefore = shownPage
        val out = onScreen(after, now)
        if (!judged || out.ended || out.settling || index != before || ScreenAlerts.detect(after) != null) return out
        val pageAfter = page(after)
        if (pageAfter != pageBefore && after.frontPackage() == shownPackage) {
            // The wrong tap opened another page of the same app: back first (FG-34).
            detour = pageAfter
            val back = Cue(Key("detour", index), texts.wrongPage())
            shown = back
            shownPage = pageAfter
            guard.touch(back.key, now)
            return GuideOutput(say = back.sentence, wrong = true)
        }
        val now2 = shown ?: return out
        guard.touch(now2.key, now)
        return GuideOutput(ring = now2.ring, swipe = now2.swipe, say = texts.wrongTap() + " " + now2.sentence, wrong = true)
    }

    /**
     * G-42 / FG-37: the user asked for help: the step on [screen] is shown and said again, whatever
     * the repeat guard would do (the texts may meanwhile be back at full detail).
     */
    fun help(screen: ScreenSnapshot, now: Long): GuideOutput {
        if (ended) return GuideOutput(ended = true)
        val out = present(cue(screen, now), screen, now)
        val c = shown ?: return out
        return out.copy(ring = c.ring, swipe = c.swipe, say = c.sentence)
    }

    /** Identity of the step shown now (changes when the guide moves on); for the idle timer. */
    val shownKey: Any? get() = shown?.key

    // --- Where the user is ---------------------------------------------------------------------

    private fun cue(screen: ScreenSnapshot, now: Long): Cue {
        when (ScreenAlerts.detect(screen)) {
            ScreenAlert.VERIFICATION_CODE -> {
                val code = codePlace(screen)
                return Cue(Key("code", index), texts.codeScreen(code != null), ring = code)
            }
            ScreenAlert.SCAM -> return Cue(Key("scam", index), texts.scamScreen())
            null -> Unit
        }
        val page = page(screen)
        detour?.let { d ->
            if (d == page) return Cue(Key("detour", index), texts.wrongPage())
            detour = null
        }
        val front = screen.frontPackage()
        // U-5 (device finding, A15): a Settings sub-page opens in a new window; in between no app
        // window is on the screen. Nothing is judged there (it is not "Settings was left").
        if (front == null && GuideRecipes.settingsGear(screen) == null) return Cue(Key("between", index), "", hold = true)
        if (GuideRecipes.isSettings(front)) wasInSettings = true
        searchMode?.let { m -> searchCue(m, screen, front, now)?.let { return it } }
        locate(screen, page)
        improvised?.let { imp ->
            val a = if (imp.step == index && GuideRecipes.isSettings(front)) imp.tap.plan(screen) as? ScreenAction.Tap else null
            if (a != null) return target(a, screen, IMPROVISED, imp.label)
            improvised = null
        }
        repeat(steps.size + 1) {
            val step = steps.getOrNull(index) ?: return finish()
            val raw = step.planner.plan(screen)
            when (raw) {
                ScreenAction.Done -> return finish()
                is ScreenAction.HandOver -> return Cue(Key("handover", index), texts.handOver(raw.reason), ends = true)
                is ScreenAction.Wait -> {
                    index++
                    return@repeat
                }
                is ScreenAction.OpenApp -> {
                    if (!GuideRecipes.samePlace(front, raw.app.packageName)) {
                        val settings = GuideRecipes.isSettings(raw.app.packageName)
                        // U-5 (device finding): after the gear tap the panel closes before Settings
                        // shows; that moment is not a reason for any other advice.
                        if (settings && now - gearTappedAt < GEAR_OPEN_MS) return Cue(Key(SHADE, index), "", hold = true)
                        // U-5: once the user was inside Settings, the way back is never the launcher or
                        // its folders (the panel's gear, without giving up); never "go home" from there.
                        if (settings && wasInSettings) {
                            // A Settings row led into another app's page (A15 "Ana ekran" opens the
                            // launcher's settings): one step back returns to Settings.
                            val homeOrDrawer = LauncherView.isLauncher(front) &&
                                LauncherView.read(screen).let { v -> v.surface == LauncherSurface.FOLDER || v.pageCount > 0 || v.folders.isNotEmpty() }
                            if (front != null && !homeOrDrawer && GuideRecipes.settingsGear(screen) == null) {
                                return Cue(Key("detour", index), texts.wrongPage())
                            }
                            return shade(index, screen, now, giveUp = false)!!
                        }
                        if (settingsViaShade && settings) shade(index, screen, now)?.let { return it }
                        return launcher(index, raw.app.label, screen, now)
                    }
                    index++
                    return@repeat
                }
                ScreenAction.Home -> {
                    if (!LauncherView.isLauncher(front)) return Cue(Key("home", index), texts.pressHome())
                    index++
                    return@repeat
                }
                ScreenAction.Back, is ScreenAction.Scroll -> {
                    if (startPage.getOrPut(index) { page } != page) {
                        index++
                        return@repeat
                    }
                    return if (raw is ScreenAction.Scroll) scroll(raw.direction, screen) else Cue(Key("back", index), texts.pressBack())
                }
                else -> Unit
            }
            val inApp = step.inPackage == null || GuideRecipes.samePlace(front, step.inPackage)
            val slider = step.planner as? SliderAdjust
            if (inApp && slider != null) slider.find(screen)?.let {
                reachedGoal()
                return slider(slider, it, screen)
            }
            if (inApp && raw is ScreenAction.Targeted) {
                // U-5: an item half under a floating bar (the A15 Settings search box, a pinned title)
                // is not ringed there: first the list is moved so the user sees it whole.
                GuideGeometry.hiddenUnder(raw.target.bounds, raw.target.windowId, screen, size(screen).second)?.let { return scroll(it, screen) }
                return target(raw, screen, label = (step.planner as? LabelTap)?.let { step.name })
            }
            if (inApp && step.explore != null && !LauncherView.isLauncher(front)) {
                startSearch(step, page, now, screen)?.let { return it }
                return scroll(step.explore, screen)
            }
            // The step's app is not in front: back to the step that opens it.
            val need = step.inPackage
            if (need != null && !GuideRecipes.samePlace(front, need)) {
                val opener = (index - 1 downTo 0).firstOrNull { j ->
                    (steps[j].planner.plan(screen) as? ScreenAction.OpenApp)?.app?.packageName == need
                }
                if (opener != null) {
                    index = opener
                    return@repeat
                }
            }
            return Cue(Key("nothere", index), texts.notHere())
        }
        return Cue(Key("nothere", index), texts.notHere())
    }

    /**
     * Moves [index] to where the user is: a later step reached (its element is here, or its page
     * title shows it was opened), or an earlier step whose element is here again (the user went back).
     */
    private fun locate(screen: ScreenSnapshot, page: Int) {
        for (j in steps.indices.reversed()) {
            if (j < index) break
            if (arrived(j, screen)) {
                passed(index, j + 1)
                index = j + 1
                return
            }
            if (j > index && targetOf(j, screen) != null) {
                passed(index, j)
                index = j
                return
            }
        }
        if (index >= steps.size || targetOf(index, screen) != null) return
        for (j in index - 1 downTo 0) {
            if (confirmedOn[j] != page && targetOf(j, screen) != null) {
                index = j
                return
            }
        }
    }

    private fun targetOf(j: Int, screen: ScreenSnapshot): ScreenAction.Targeted? {
        val step = steps[j]
        if (step.inPackage != null && !GuideRecipes.samePlace(screen.frontPackage(), step.inPackage)) return null
        return step.planner.plan(screen) as? ScreenAction.Targeted
    }

    /**
     * The page the step opens is in front: its expected element is shown, or (recipe steps) its name
     * stands as the page title (not clickable, at the top) and nowhere as a button.
     */
    private fun arrived(j: Int, screen: ScreenSnapshot): Boolean {
        val step = steps[j]
        if (step.inPackage != null && !GuideRecipes.samePlace(screen.frontPackage(), step.inPackage)) return false
        step.expect?.element?.let { want ->
            val n = TurkishText.normalize(want.label)
            return screen.elements.any { e -> e.label?.let { TurkishText.normalize(it) } == n && (want.role == null || e.role == want.role) }
        }
        val tap = step.planner as? LabelTap ?: return false
        if (screen.elements.any(tap::tappable)) return false
        val top = size(screen).second / 4
        return screen.elements.any { e -> !e.clickable && tap.matches(e) && (e.heading || e.bounds.top < top) }
    }

    // --- Cues ------------------------------------------------------------------------------------

    private fun target(action: ScreenAction.Targeted, screen: ScreenSnapshot, kind: String = "target", label: String? = null): Cue {
        val e = screen.element(action.target.id) ?: screen.elements.firstOrNull { it.bounds == action.target.bounds }
        // U-5 (device finding): a list still gliding after the user's swipe gives a place that is
        // gone a moment later; the ring waits until the item stood still for one read.
        val place = index to (e?.bounds ?: action.target.bounds)
        val moving = lastPlace?.first == index && lastPlace != place
        lastPlace = place
        if (moving) return Cue(Key("moving", index), "", hold = true)
        val (w, h) = size(screen)
        // U-5: a route item ("Yazı tipi ve boyutu") is a menu name the route looked for, not personal
        // text: it is said even when the list-text rule (at most three words) would keep it quiet.
        val words = e?.let { IconWords.of(it, w, h) }
            ?.let { if (it == IconWords.Words.Unnamed && label != null) routeName(e) ?: it else it }
            ?: IconWords.Words.Unnamed
        val sentence = when (action) {
            is ScreenAction.TypeText -> if (e?.secret != false) texts.secretField() else texts.type(action.text)
            is ScreenAction.LongPress -> texts.longPress(
                when (words) {
                    is IconWords.Words.Named -> words.name
                    is IconWords.Words.Icon -> words.description
                    IconWords.Words.Unnamed -> null
                },
            )
            else -> when (words) {
                is IconWords.Words.Named -> texts.tapNamed(words.name)
                is IconWords.Words.Icon -> texts.tapIcon(words.description)
                IconWords.Words.Unnamed -> texts.tapHere()
            }
        }
        // U-5: the route keeps the name the phone really shows (saved for next time).
        val shownLabel = label?.let { e?.label?.substringBefore(',')?.trim()?.takeIf(String::isNotEmpty) ?: it }
        return Cue(Key(kind, index), sentence, ring = e?.bounds ?: action.target.bounds, target = e, label = shownLabel)
    }

    /**
     * U-4 (B): Settings from the notification panel: an arrow from the top edge down, then a ring on
     * the panel's gear. Null after [SHADE_GIVE_UP_MS] without the gear: the launcher search takes over.
     */
    private fun shade(step: Int, screen: ScreenSnapshot, now: Long, giveUp: Boolean = true): Cue? {
        // The user is working with the panel: the give-up time starts again.
        if (GuideRecipes.shadeOpen(screen)) shadeSince[step] = now
        val since = shadeSince.getOrPut(step) { now }
        GuideRecipes.settingsGear(screen)?.let { gear ->
            return Cue(Key(SHADE, step), texts.tapSettingsGear(), ring = gear.bounds, target = gear, page = 1)
        }
        if (giveUp && now - since > SHADE_GIVE_UP_MS) return null
        val (w, h) = size(screen)
        val open = GuideRecipes.shadeOpen(screen)
        val swipe = Swipe(Point(w / 2, h * 2 / 100), Point(w / 2, h * 40 / 100))
        return Cue(Key(SHADE, step), texts.pullShade(open), swipe = swipe, page = if (open) 2 else 3)
    }

    /**
     * U-4 (D): the setting's slider: ring + which way to drag; its value is watched on every read.
     * A change the asked way ends the guide with congratulations; the other way gets a hint.
     */
    private fun slider(adj: SliderAdjust, e: ScreenElement, screen: ScreenSnapshot): Cue {
        val v = adj.value(e)
        val base = sliderBase[index]
        if (base == null && v != null) sliderBase[index] = v
        if (base != null && v != null && v != base) {
            if ((v > base) == adj.increase) return Cue(Key("sliderdone", index), texts.slideDone(adj.kind), ends = true)
            sliderBase[index] = v
            sliderWrong += index
        }
        val b = e.bounds
        val y = b.centerY
        val left = Point(b.left + b.width / 10, y)
        val right = Point(b.right - b.width / 10, y)
        val swipe = if (adj.increase) Swipe(left, right) else Swipe(right, left)
        val wrong = index in sliderWrong
        return Cue(
            Key(SLIDER, index),
            if (wrong) texts.slideWrongWay(adj.kind) else texts.slide(adj.kind),
            ring = b,
            swipe = swipe,
            target = e,
            page = if (wrong) 2 else 1,
        )
    }

    /**
     * U-4 (C): the step's item was not found after scrolling through [SEARCH_AFTER_PAGES] list parts
     * (or [SEARCH_AFTER_MS]): the Settings search is used instead, when the step has a search word;
     * once the search was tried (or there is none), the model is asked about this screen.
     */
    private fun startSearch(step: TaskStep, page: Int, now: Long, screen: ScreenSnapshot): Cue? {
        if (!GuideRecipes.isSettings(step.inPackage)) return null
        val since = exploreSince.getOrPut(index) { now }
        val pages = explorePages.getOrPut(index) { HashSet() }.also { it += page }
        if (pages.size < SEARCH_AFTER_PAGES && now - since < SEARCH_AFTER_MS) return null
        val word = searchWords(step)
        if (word == null || index in searchTried) return askModel(screen, page)
        searchTried += index
        searchUsed = true
        val mode = SearchMode(word, index, now)
        searchMode = mode
        return searchCue(mode, screen, screen.frontPackage(), now)
    }

    /** U-4 last fallback: one masked question about this screen; the answer is checked on the screen. */
    private fun askModel(screen: ScreenSnapshot, page: Int): Cue? {
        val asker = stepAsker ?: return null
        if (modelAsks >= MAX_MODEL_ASKS || !askedPages.add(page)) return null
        modelAsks++
        val label = asker(screen) ?: return null
        val tap = LabelTap(listOf(label))
        val action = tap.plan(screen) as? ScreenAction.Tap ?: return null
        improvised = Improvised(index, tap, label)
        return target(action, screen, IMPROVISED, label)
    }

    /** U-5: route items of steps [from] until [until] were passed (the user went that way). */
    private fun passed(from: Int, until: Int) {
        for (k in from until minOf(until, steps.size)) if (steps[k].planner is LabelTap) took(steps[k].name)
    }

    private fun routeName(e: ScreenElement): IconWords.Words? =
        e.label?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() && it.length <= ROUTE_NAME_MAX && !it.any(Char::isDigit) }
            ?.let { IconWords.Words.Named(it) }

    private fun took(label: String?) {
        if (label != null && taken.none { LabelTap(listOf(it)).matchesText(label) }) taken += label
    }

    private fun reachedGoal() {
        if (goalReported) return
        goalReported = true
        onGoal(if (searchUsed) null else taken.toList())
    }

    /**
     * U-4 (C): while the search is used: back to the main list, ring the search box, "type ...";
     * ends as soon as an item of a step from [SearchMode.from] on is on the screen (a search result).
     */
    private fun searchCue(m: SearchMode, screen: ScreenSnapshot, front: String?, now: Long): Cue? {
        if (!GuideRecipes.isSettings(front)) {
            searchMode = null
            return null
        }
        for (j in steps.indices.reversed()) {
            if (j < m.from) break
            val reached = arrived(j, screen)
            if (reached || targetOf(j, screen) != null || (steps[j].planner as? SliderAdjust)?.find(screen) != null) {
                index = if (reached) j + 1 else j
                searchMode = null
                return null
            }
        }
        if (now - m.since > SEARCH_GIVE_UP_MS) {
            // The search did not lead there either: the model is asked about this screen next.
            searchMode = null
            return askModel(screen, page(screen))
        }
        screen.elements.firstOrNull { it.editable && !it.secret && GuideRecipes.isSettings(it.packageName) }?.let { field ->
            return Cue(Key(SEARCH, m.from), texts.searchType(m.word), ring = field.bounds, page = 1)
        }
        GuideRecipes.settingsSearch(screen)?.let { box ->
            return Cue(Key(SEARCH, m.from), texts.searchTap(m.word), ring = box.bounds, target = box, page = 2)
        }
        return Cue(Key(SEARCH, m.from), texts.searchBack(), page = 3)
    }

    private fun launcher(step: Int, app: String, screen: ScreenSnapshot, now: Long): Cue {
        val search = searches.getOrPut(step) {
            AppIconSearch(app, doIt = false, remembered = folders.load(app), mapped = map.lookup(app))
        }
        val view = LauncherView.read(screen)
        // U-3: a moving launcher (page swipe, folder opening) is not used: no ring, no sentence yet.
        if (!settle.settled(view, now)) return Cue(Key(LAUNCHER, step), "", hold = true)
        val before = search.place
        val move = search.next(view)
        if (search.place != before) folders.save(app, search.place)
        // U-4: the map follows what the screen shows; a wrong entry is dropped once.
        map.observe(view, if (view.surface == LauncherSurface.FOLDER) search.openFolder() else null)
        if (search.mapMiss && !mapMissed) {
            mapMissed = true
            map.missed(app)
        }
        val (w, h) = size(screen)
        val y = h * 45 / 100
        val swipe = when (move) {
            is AppIconSearch.Move.SwipePage ->
                if (move.toRight) Swipe(Point(w * 85 / 100, y), Point(w * 15 / 100, y)) else Swipe(Point(w * 15 / 100, y), Point(w * 85 / 100, y))
            AppIconSearch.Move.OpenDrawer -> Swipe(Point(w / 2, h * 72 / 100), Point(w / 2, h * 30 / 100))
            else -> null
        }
        val element = when (move) {
            is AppIconSearch.Move.Found -> move.icon
            is AppIconSearch.Move.OpenFolder -> move.folder
            is AppIconSearch.Move.Search -> move.field
            else -> null
        }
        val newFolder = move is AppIconSearch.Move.OpenFolder && !move.known
        return Cue(
            Key(LAUNCHER, step),
            texts.launcher(move, app, firstFolder = newFolder && step !in folderSpoken),
            ring = element?.bounds,
            swipe = swipe,
            target = element,
            page = if (view.surface == LauncherSurface.OTHER) 0 else LauncherMoves.signature(view, move),
            folderStep = if (newFolder) step else null,
        )
    }

    /** [direction]: where the content comes from; DOWN = the finger moves up. */
    private fun scroll(direction: ScrollDirection, screen: ScreenSnapshot): Cue {
        val (w, h) = size(screen)
        val swipe = when (direction) {
            ScrollDirection.DOWN -> Swipe(Point(w / 2, h * 70 / 100), Point(w / 2, h * 35 / 100))
            ScrollDirection.UP -> Swipe(Point(w / 2, h * 35 / 100), Point(w / 2, h * 70 / 100))
            ScrollDirection.RIGHT -> Swipe(Point(w * 80 / 100, h / 2), Point(w * 20 / 100, h / 2))
            ScrollDirection.LEFT -> Swipe(Point(w * 20 / 100, h / 2), Point(w * 80 / 100, h / 2))
        }
        return Cue(Key("scroll", index), texts.scroll(direction), swipe = swipe)
    }

    private fun finish() = Cue(Key("done", index), texts.done(finalLine), ends = true)

    private fun present(cue: Cue, screen: ScreenSnapshot, now: Long): GuideOutput {
        if (cue.ends) {
            ended = true
            shown = null
            return GuideOutput(say = cue.sentence, ended = true)
        }
        if (cue.hold) {
            shown = null // a tap meanwhile is not judged against an old ring
            return GuideOutput(settling = true)
        }
        shown = cue
        shownPage = page(screen)
        shownPackage = cue.target?.packageName ?: screen.frontPackage()
        return when (guard.observe(cue.key, now, cue.page)) {
            GuideLoopGuard.Verdict.SAY -> {
                cue.folderStep?.let(folderSpoken::add)
                GuideOutput(ring = cue.ring, swipe = cue.swipe, say = cue.sentence)
            }
            GuideLoopGuard.Verdict.SILENT -> GuideOutput(ring = cue.ring, swipe = cue.swipe)
            GuideLoopGuard.Verdict.ASK_STUCK -> GuideOutput(ring = cue.ring, swipe = cue.swipe, say = texts.stuck())
        }
    }

    // --- Helpers ---------------------------------------------------------------------------------

    /** A tap on the ringed element: on it, inside it, or the row around it; else same id or name. */
    private fun hits(tap: UserTap, target: ScreenElement): Boolean {
        val t = target.bounds
        tap.bounds?.takeIf { !it.isEmpty }?.let { b ->
            if (inside(t, b.centerX, b.centerY)) return true
            if (inside(b, t.centerX, t.centerY) && b.height <= t.height * 3) return true
        }
        if (tap.viewId != null && tap.viewId == target.viewId) return true
        val a = tap.label?.let { TurkishText.normalize(it).trim() }
        return a != null && a.isNotEmpty() && a == target.label?.let { TurkishText.normalize(it).trim() }
    }

    private fun inside(b: Bounds, x: Int, y: Int) = x >= b.left && x < b.right && y >= b.top && y < b.bottom

    /** The place of the (already masked) code: never its digits (FG-79). */
    private fun codePlace(screen: ScreenSnapshot): Bounds? =
        screen.elements.firstOrNull { e -> !e.editable && e.label?.contains(ScreenAlerts.CODE_MASK) == true }?.bounds
            ?: screen.elements.firstOrNull { e -> !e.editable && (e.label?.count(Char::isDigit) ?: 0) >= CODE_DIGITS }?.bounds

    /** Same page = same app and the same set of button names (hash only; labels are not kept). */
    private fun page(screen: ScreenSnapshot): Int =
        (screen.frontPackage().orEmpty() + "|" + screen.elements.filter { it.clickable }
            .mapNotNull { it.label?.substringBefore(',')?.let { l -> TurkishText.normalize(l) } }
            .sorted().joinToString("|")).hashCode()

    private fun size(screen: ScreenSnapshot): Pair<Int, Int> {
        screenSize()?.takeIf { it.first > 0 && it.second > 0 }?.let { return it }
        val w = maxOf(screen.elements.maxOfOrNull { it.bounds.right } ?: 0, DEFAULT_W)
        val h = maxOf(screen.elements.maxOfOrNull { it.bounds.bottom } ?: 0, DEFAULT_H)
        return w to h
    }

    private companion object {
        const val LAUNCHER = "launcher"
        const val SHADE = "shade"
        const val SLIDER = "slider"
        const val SEARCH = "search"
        const val IMPROVISED = "improvised"
        val NOT_STEPS = setOf(LAUNCHER, SHADE, SLIDER, SEARCH, IMPROVISED)
        const val SEARCH_GIVE_UP_MS = 40_000L
        const val MAX_MODEL_ASKS = 3
        const val SHADE_GIVE_UP_MS = 45_000L
        const val GEAR_OPEN_MS = 4_000L
        const val ROUTE_NAME_MAX = 40
        const val SEARCH_AFTER_PAGES = 4
        const val SEARCH_AFTER_MS = 25_000L
        const val CODE_DIGITS = 3
        const val DEFAULT_W = 1080
        const val DEFAULT_H = 2340
    }
}
