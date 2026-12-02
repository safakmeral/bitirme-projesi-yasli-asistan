package tr.yasliasistan.core.guide

import tr.yasliasistan.core.action.frontPackage
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.text.TurkishText

/** Where the user is on the way to sending a WhatsApp photo, in task order ("Ben yapayım", G-41). */
enum class PhotoGuideStep {
    OTHER_APP, HOME, APP_LIST, WA_OTHER, CHAT_LIST,

    /** U-3: a chat is open, but with someone else (WhatsApp resumed in another chat): back to the list. */
    WRONG_CHAT,
    CHAT, ATTACH_SHEET, GALLERY, PREVIEW,
}

/**
 * Reads one screen for the WhatsApp photo guide: which step it is and which element to ring.
 * Labels and resource names were read from WhatsApp 2.26 on the student's Galaxy A15. Only element
 * labels of WhatsApp controls are compared; nothing is stored.
 */
object PhotoGuideScreens {
    const val WHATSAPP = "com.whatsapp"

    /**
     * [key] = the person's normalized first name; with it, an open chat whose header names someone
     * else is [PhotoGuideStep.WRONG_CHAT] (U-3), checked before any in-chat step.
     */
    fun classify(s: ScreenSnapshot, key: String? = null): PhotoGuideStep {
        val pkg = s.frontPackage()
        if (pkg == WHATSAPP) {
            val gallery = has(s, "klasor secin") // the gallery sheet above the chat
            val attach = attachButton(s)
            // The camera button hides while a message is typed; the attach button's id stays.
            val chatBar = attach != null && (SendButtonLocator.viewEntry(attach) == "input_attach_button" || has(s, "kamera"))
            val step = when {
                // A photo is chosen: the Send button is there with a caption box or the gallery sheet
                // (a typed chat message also shows a Send button, but then the chat bar is there alone).
                sendButton(s) != null && (gallery || hasCaption(s) || attach == null) -> PhotoGuideStep.PREVIEW
                gallery -> PhotoGuideStep.GALLERY
                has(s, "galeri") && has(s, "belge") -> PhotoGuideStep.ATTACH_SHEET
                chatBar -> PhotoGuideStep.CHAT
                // U-3: the chat list's search mode (search box open, results below) is part of the way.
                has(s, "yeni sohbet") || searchBox(s) != null -> PhotoGuideStep.CHAT_LIST
                else -> PhotoGuideStep.WA_OTHER
            }
            if (key != null && step in IN_CHAT && isOtherChat(s, key)) return PhotoGuideStep.WRONG_CHAT
            return step
        }
        if (pkg != null && pkg.contains("launcher")) {
            // Samsung home pages have the "Google Keşfet" page dot; the app list has not.
            return if (s.elements.any { it.label == "Google Keşfet" }) PhotoGuideStep.HOME else PhotoGuideStep.APP_LIST
        }
        return PhotoGuideStep.OTHER_APP
    }

    /** The element to ring on [step]; [key] is the person's normalized first name. */
    fun target(step: PhotoGuideStep, s: ScreenSnapshot, key: String): ScreenElement? = when (step) {
        PhotoGuideStep.HOME, PhotoGuideStep.APP_LIST -> find(s, "whatsapp")
        PhotoGuideStep.CHAT_LIST -> contactRow(s, key) ?: searchBox(s) ?: s.elements.firstOrNull { e ->
            e.clickable && (SendButtonLocator.viewEntry(e) == "search_bar_inner_layout" || e.label?.contains("Ara") == true)
        }
        PhotoGuideStep.WRONG_CHAT -> backButton(s)
        PhotoGuideStep.CHAT -> attachButton(s)
        PhotoGuideStep.ATTACH_SHEET -> find(s, "galeri")
        // Several photos chosen on older versions: a green "İleri"/"Tamam" button; Send itself is PREVIEW.
        PhotoGuideStep.GALLERY -> s.elements.filter { e ->
            e.clickable && e.enabled && e.label?.let { l ->
                val n = TurkishText.normalize(l)
                n.startsWith("ileri") || n == "tamam" || n.startsWith("devam")
            } == true
        }.maxByOrNull { it.bounds.top }
        PhotoGuideStep.PREVIEW -> sendButton(s)
        else -> null
    }

    /** What the chat list asks for now (U-3): tap the person's row, open the search, or type the name. */
    enum class ChatListCue { CONTACT, OPEN_SEARCH, TYPE_NAME }

    fun chatListCue(s: ScreenSnapshot, key: String): ChatListCue = when {
        contactRow(s, key) != null -> ChatListCue.CONTACT
        searchBox(s) != null -> ChatListCue.TYPE_NAME
        else -> ChatListCue.OPEN_SEARCH
    }

    /**
     * The open chat's name from its header (U-3; WhatsApp 2.26: `conversation_contact`, whose label
     * is "<name>, <status>", or `conversation_contact_name`); null when no chat header is shown.
     * Compared in memory only, never stored or logged.
     */
    fun chatTitle(s: ScreenSnapshot): String? =
        s.elements.firstOrNull { e -> e.packageName == WHATSAPP && SendButtonLocator.viewEntry(e) in TITLE_IDS && e.label != null }
            ?.label?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * True when a chat header is shown and does not name the person: the same rule as the chat-list
     * row (the first name as one of the words, Turkish letters folded). No header = not decided here.
     */
    fun isOtherChat(s: ScreenSnapshot, key: String): Boolean {
        val title = chatTitle(s) ?: return false
        val k = TurkishText.normalize(key).trim()
        if (k.isEmpty()) return false
        return k !in TurkishText.normalize(title).split(' ', '-', '.').filter { it.isNotEmpty() }
    }

    fun sendButton(s: ScreenSnapshot): ScreenElement? = SendButtonLocator.find(s, WHATSAPP)?.element

    /** The person's row in the chat list or the search results (never the search box itself). */
    private fun contactRow(s: ScreenSnapshot, key: String): ScreenElement? = s.elements.firstOrNull { e ->
        e.clickable && !e.editable && e.label?.let { TurkishText.normalize(it).split(' ', ',').contains(key) } == true
    }

    /** The open search box of the chat list (`search_input`, focused / editable). */
    private fun searchBox(s: ScreenSnapshot): ScreenElement? =
        s.elements.firstOrNull { e -> e.packageName == WHATSAPP && e.editable && SendButtonLocator.viewEntry(e) == "search_input" }

    /** The chat's top-left back arrow ("Geri"). */
    private fun backButton(s: ScreenSnapshot): ScreenElement? = s.elements.firstOrNull { e ->
        e.clickable && (SendButtonLocator.viewEntry(e) in BACK_IDS || e.label?.let { TurkishText.normalize(it) } in BACK_LABELS)
    }

    /**
     * Number of photo/video messages visible in the chat (labels such as "Fotoğrafı görüntüle, 1/2").
     * Only a count; message content is not read. More than before the attach step = a photo was sent.
     */
    fun mediaCount(s: ScreenSnapshot): Int = s.elements.count { e ->
        e.packageName == WHATSAPP && (
            SendButtonLocator.viewEntry(e) in MEDIA_IDS ||
                e.label?.let { l -> TurkishText.normalize(l).let { n -> MEDIA_LABELS.any { n.startsWith(it) } } } == true
            )
    }

    private fun hasCaption(s: ScreenSnapshot) = s.elements.any { e ->
        SendButtonLocator.viewEntry(e) == "caption" ||
            e.label?.let { l -> TurkishText.normalize(l).let { n -> CAPTION_LABELS.any { n.startsWith(it) } } } == true
    }

    /** The chat's attach (paperclip) button: the lowest "Ekle" in the input bar. */
    private fun attachButton(s: ScreenSnapshot): ScreenElement? =
        s.elements.filter { e ->
            e.enabled && e.clickable && (
                SendButtonLocator.viewEntry(e) == "input_attach_button" ||
                    e.label?.let { TurkishText.normalize(it) } == "ekle"
                )
        }.maxByOrNull { it.bounds.top }

    private fun has(s: ScreenSnapshot, label: String) = find(s, label) != null

    private fun find(s: ScreenSnapshot, label: String): ScreenElement? =
        s.elements.lastOrNull { e -> e.enabled && !e.secret && e.label?.let { TurkishText.normalize(it) } == label }

    private val CAPTION_LABELS = listOf("aciklama ekle", "baslik ekle", "add a caption", "add caption")
    private val MEDIA_LABELS = listOf("fotografi goruntule", "videoyu oynat", "view photo", "play video")
    private val MEDIA_IDS = setOf("thumb", "image")
    private val TITLE_IDS = setOf("conversation_contact_name", "conversation_contact")
    private val BACK_IDS = setOf("whatsapp_toolbar_home", "back", "wds_toolbar_nav_button")
    private val BACK_LABELS = setOf("geri", "yukari git", "navigate up", "back")
    private val IN_CHAT = setOf(PhotoGuideStep.CHAT, PhotoGuideStep.ATTACH_SHEET, PhotoGuideStep.GALLERY, PhotoGuideStep.PREVIEW)
}
