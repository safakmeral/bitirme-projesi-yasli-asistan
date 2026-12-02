package tr.yasliasistan.app.device

import android.content.Context
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import tr.yasliasistan.app.R
import tr.yasliasistan.app.accessibility.ScreenActions
import tr.yasliasistan.app.accessibility.ScreenReader
import tr.yasliasistan.app.voice.AssistantVoice
import tr.yasliasistan.core.action.Point
import tr.yasliasistan.core.action.Swipe
import tr.yasliasistan.core.guide.AppIconSearch
import tr.yasliasistan.core.guide.AppIconSearch.Move
import tr.yasliasistan.core.guide.LauncherMoves
import tr.yasliasistan.core.guide.LauncherSettle
import tr.yasliasistan.core.guide.LauncherView
import tr.yasliasistan.core.guide.PhotoGuideProgress
import tr.yasliasistan.core.guide.PhotoGuideProgress.Say
import tr.yasliasistan.core.guide.PhotoGuideScreens
import tr.yasliasistan.core.guide.PhotoGuideStep as Step
import tr.yasliasistan.core.log.SafeLog
import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.text.TurkishText

/**
 * "Ben yapayım" teacher mode (demo 18.11.2026, minimal G-41/G-42): "Şafak'a WhatsApp'tan fotoğraf
 * göndermeyi öğret". The assistant never presses anything. It reads the screen every moment, works
 * out where the user is, and shows the next thing to press with one yellow ring (or an arrow for a
 * swipe) and one spoken sentence. When the user presses it, the old ring goes and the next step is
 * shown: home screen / folder / app list -> WhatsApp icon -> the person's chat -> attach (Ekle) ->
 * Galeri -> photo -> Gönder. Labels were read from WhatsApp on the student's Galaxy A15.
 *
 * The screen is read only while this guide runs (memory only, only state codes are logged).
 * Ends when the photo is sent, after [MAX_MS], or when the bubble or "Dur" is pressed ([stop]).
 */
internal object PhotoGuideTask {

    /** What is shown now: the step and the ringed element's place. */
    private data class Shown(val step: Step, val target: Bounds?)

    @Volatile
    var active: Boolean = false
        private set

    private var thread: Thread? = null
    private val main = Handler(Looper.getMainLooper())

    private var res: Resources? = null

    /** Folder shown with the honest "let us look" wording already (first vs. next folder). */
    private var folderShown = false

    fun start(context: Context, contactName: String) {
        stop()
        val reader = ScreenActions.reader ?: return AssistantVoice.sayNow("Önce asistanın erişilebilirlik iznini açmanız gerekiyor.")
        res = context.applicationContext.resources
        folderShown = false
        active = true
        val first = contactName.split(' ').first()
        thread = Thread({ run(reader, first) }, "assistant-guide").also { it.start() }
    }

    fun stop() {
        active = false
        thread?.interrupt()
        thread = null
        ScreenActions.guide?.clearGuide()
    }

    private fun run(reader: ScreenReader, name: String) {
        val key = TurkishText.normalize(name)
        val started = SystemClock.elapsedRealtime()
        val progress = PhotoGuideProgress()
        // U-1b: home pages, folders, then the app drawer; the user does each move.
        // U-2: the folder remembered from last time is tried first (checked on the screen).
        val search = AppIconSearch(APP_LABEL, doIt = false, remembered = FolderMemory.load(APP_LABEL))
        var savedPlace = search.place
        val settle = LauncherSettle()
        var last: Shown? = null
        var ended = false
        try {
            while (active && SystemClock.elapsedRealtime() - started < MAX_MS) {
                val screen = reader.snapshot()
                if (screen != null) {
                    val step = PhotoGuideScreens.classify(screen, key)
                    val media = if (step == Step.CHAT) PhotoGuideScreens.mediaCount(screen) else 0
                    val view = if (step == Step.HOME || step == Step.APP_LIST) LauncherView.read(screen) else null
                    // U-3: while the launcher moves (page swipe, folder opening) nothing is said or
                    // ringed: the read waits until icons stand still, then the target is shown once.
                    if (view == null) {
                        settle.reset()
                    } else if (!settle.settled(view, SystemClock.elapsedRealtime())) {
                        SafeLog.event(TAG, "launcher moving ${view.surface} p${view.page}/${view.pageCount}")
                        if (last?.target != null) ring(null)
                        last = Shown(step, null)
                        Thread.sleep(SETTLE_POLL_MS)
                        continue
                    }
                    val move = view?.let(search::next)
                    if (view != null) SafeLog.event(TAG, "launcher ${view.surface} p${view.page}/${view.pageCount} f=${view.folders.size} i=${view.icons.size} ${move?.let(::moveCode)}")
                    val page = when {
                        view != null && move != null -> signature(view, move)
                        // U-3: search opened / name typed / person found are separate sentences.
                        step == Step.CHAT_LIST -> PhotoGuideScreens.chatListCue(screen, key).ordinal + 1
                        else -> 0
                    }
                    if (search.place != savedPlace) {
                        savedPlace = search.place
                        FolderMemory.save(APP_LABEL, savedPlace)
                        SafeLog.event(TAG, "folder memory ${if (savedPlace == null) "cleared" else "saved"}")
                    }
                    val decision = progress.observe(step, SystemClock.elapsedRealtime(), page, media)
                    val target = if (move != null) targetOf(move) else PhotoGuideScreens.target(step, screen, key)
                    val shown = Shown(step, target?.bounds)
                    if (decision.say != Say.NONE) SafeLog.event(TAG, "guide step $step ${decision.say} ${move?.javaClass?.simpleName ?: ""}")
                    when (decision.say) {
                        Say.STEP -> if (move != null) showMove(move, screen) else show(step, target, name, screen, key)
                        Say.NONE -> if (last != shown) ring(target) // the element moved (keyboard, sheet)
                        Say.ASK_STUCK -> {
                            ring(target)
                            say("Bu adımı birkaç kez gösterdim. Takıldıysanız baloncuğa dokunup bana sorabilirsiniz. Sarı halka yerinde duruyor.")
                        }
                        Say.ASK_SENT -> {
                            ring(null)
                            say(
                                "Fotoğrafı gönderdiyseniz tebrikler, işimiz bitti. " +
                                    "Göndermediyseniz ataş düğmesine yeniden dokunun, size yine göstereyim.",
                            )
                        }
                        Say.DONE -> say("Tebrikler, fotoğrafı kendiniz gönderdiniz.")
                        Say.FINISH -> say("Rehberliği bitirdim. İsterseniz baloncuğa dokunup yeniden isteyin.")
                    }
                    last = shown
                    if (decision.ends) {
                        ended = true
                        break
                    }
                }
                Thread.sleep(POLL_MS)
            }
            if (active && !ended) say("Rehberliği bitirdim. İsterseniz baloncuğa dokunup yeniden isteyin.")
        } catch (_: InterruptedException) {
            // stopped
        } finally {
            active = false
            ScreenActions.guide?.clearGuide()
        }
    }

    /** Changes when the launcher move changes (next page, next folder): the new move is spoken. */
    private fun signature(view: LauncherView, move: Move): Int = LauncherMoves.signature(view, move)

    /** Content-free code of a launcher move for the log (kind, direction, ringed place). */
    private fun moveCode(move: Move): String = when (move) {
        is Move.SwipePage -> "swipe${if (move.toRight) "R" else "L"}"
        is Move.Found -> "found${move.icon.bounds}"
        is Move.OpenFolder -> "folder${move.folder.bounds}${if (move.remembered) "M" else ""}"
        else -> move.javaClass.simpleName
    }

    private fun targetOf(move: Move): ScreenElement? = when (move) {
        is Move.Found -> move.icon
        is Move.OpenFolder -> move.folder
        is Move.Search -> move.field
        else -> null
    }

    /** U-1b: one launcher move: ring or arrow, and one sentence. */
    private fun showMove(move: Move, s: ScreenSnapshot) {
        val guide = ScreenActions.guide
        ring(targetOf(move))
        val w = s.elements.maxOfOrNull { it.bounds.right }?.takeIf { it > 0 } ?: 1080
        val h = s.elements.maxOfOrNull { it.bounds.bottom }?.takeIf { it > 0 } ?: 2340
        when (move) {
            is Move.Found -> say(text(if (move.inFolder) R.string.guide_found_in_folder else R.string.guide_found))
            is Move.OpenFolder -> say(
                text(
                    when {
                        move.remembered -> R.string.guide_folder_remembered
                        move.known -> R.string.guide_folder_known
                        folderShown -> R.string.guide_folder_search_next
                        else -> R.string.guide_folder_search_first
                    },
                ),
            ).also { if (!move.known) folderShown = true }
            Move.CloseFolder -> say(text(R.string.guide_folder_close))
            is Move.SwipePage -> {
                val y = h * 45 / 100
                if (move.toRight) {
                    guide?.showSwipe(Swipe(Point(w * 85 / 100, y), Point(w * 15 / 100, y)))
                    say(text(R.string.guide_swipe_next))
                } else {
                    guide?.showSwipe(Swipe(Point(w * 15 / 100, y), Point(w * 85 / 100, y)))
                    say(text(R.string.guide_swipe_back))
                }
            }
            Move.OpenDrawer -> {
                guide?.showSwipe(Swipe(Point(w / 2, h * 72 / 100), Point(w / 2, h * 30 / 100)))
                say(text(R.string.guide_open_drawer))
            }
            Move.GoHome -> say(text(R.string.guide_go_home))
            is Move.Search -> say(text(R.string.guide_search_field))
            Move.LaunchIntent, Move.GiveUp -> say(text(R.string.guide_give_up))
        }
    }

    private fun text(id: Int): String = res?.getString(id, APP_LABEL) ?: APP_LABEL

    private fun ring(target: ScreenElement?) {
        val guide = ScreenActions.guide ?: return
        if (target != null) guide.showGuide(target.bounds) else guide.clearGuide()
    }

    /** Steps outside the launcher (launcher steps go through [showMove]). */
    private fun show(step: Step, target: ScreenElement?, name: String, screen: ScreenSnapshot, key: String) {
        ring(target)
        when (step) {
            Step.OTHER_APP -> say("Önce ana ekrana dönün. Ekranın en altındaki ana ekran tuşuna basın.")
            Step.HOME, Step.APP_LIST -> Unit
            Step.WA_OTHER -> say("WhatsApp'ta sohbetler sayfasına dönmek için geri tuşuna basın.")
            Step.CHAT_LIST -> when (PhotoGuideScreens.chatListCue(screen, key)) {
                PhotoGuideScreens.ChatListCue.CONTACT ->
                    say("$name ile sohbetiniz burada. Sarı halkadaki ismin üzerine dokunun. Profil fotoğrafına değil, ismine dokunun.")
                PhotoGuideScreens.ChatListCue.TYPE_NAME ->
                    say("Arama kutusu açık. Klavyeden $name yazın. $name çıkınca ismine dokunun.")
                PhotoGuideScreens.ChatListCue.OPEN_SEARCH ->
                    say("Yukarıdaki arama çubuğuna dokunun ve $name yazın. Sonra çıkan sohbete dokunun.")
            }
            // U-3: WhatsApp opened in someone else's chat; the person's name only, nothing of that chat.
            Step.WRONG_CHAT -> say("Bu sohbet $name ile değil. Sol üstteki geri okuna basın, sohbet listesine dönelim.")
            Step.CHAT -> say("Sohbeti açtınız. Şimdi mesaj kutusunun yanındaki ataş düğmesine dokunun. Sarı halkayla gösterdim.")
            Step.ATTACH_SHEET -> say("Fotoğraflarınızı görmek için Galeri'ye dokunun. Ya da aşağıdaki son fotoğraflardan birine dokunabilirsiniz.")
            Step.GALLERY -> say(
                "Göndermek istediğiniz fotoğrafların üzerine dokunarak seçin. Seçmeyi bitirince sağ alttaki yeşil düğmeye basın; " +
                    "o düğme görünce sarı halkayla göstereceğim. Tek fotoğrafa dokunursanız doğrudan gönderme ekranı açılır.",
            )
            Step.PREVIEW -> say("Fotoğraflar hazır. Göndermek için sarı halkadaki yeşil Gönder düğmesine basın.")
        }
    }

    private fun say(text: String) = main.post { AssistantVoice.sayNow(text) }

    private const val TAG = "PhotoGuide"
    private const val APP_LABEL = "WhatsApp"
    private const val POLL_MS = 600L
    /** U-3: re-read sooner while the launcher still moves. */
    private const val SETTLE_POLL_MS = 300L
    private const val MAX_MS = 4 * 60_000L
}
