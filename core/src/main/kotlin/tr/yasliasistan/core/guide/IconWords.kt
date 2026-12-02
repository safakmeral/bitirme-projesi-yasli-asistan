package tr.yasliasistan.core.guide

import tr.yasliasistan.core.action.SpokenName
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.LabelSource
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.text.TurkishText

/**
 * How "Ben yapayım" names the element to press (FG-38, MAKALE-04): a button shown only as a symbol
 * (⋮, ≡, a magnifier, a paperclip) is described in words with its place on the screen, e.g.
 * "sağ üstteki üç nokta"; a labelled element is named with its short visible name ([SpokenName]:
 * no digits, no typed or secret text). Pure; nothing is stored.
 */
object IconWords {

    /** What to call the element: its own short name, or a description of the icon and its place. */
    sealed interface Words {
        data class Named(val name: String) : Words {
            override fun toString() = "Named(<hidden>)"
        }

        data class Icon(val description: String) : Words

        /** Nothing speakable: only "the place in the yellow ring". */
        data object Unnamed : Words
    }

    fun of(e: ScreenElement, screenWidth: Int, screenHeight: Int): Words {
        val shape = shape(e)
        if (shape != null || e.unlabeledIcon) {
            return Words.Icon("${place(e, screenWidth, screenHeight)} ${shape ?: "simge"}")
        }
        // "Ekran, Parlaklık, Göz konforu" (a row with its summary) is called by its first part.
        val name = SpokenName.of(e.copy(label = e.label?.substringBefore(',')))?.trim()?.takeIf { it.isNotEmpty() }
        return if (name != null) Words.Named(name) else Words.Unnamed
    }

    /** Word for a symbol-only button, from its accessibility label or view id; null = not a known icon. */
    fun shape(e: ScreenElement): String? {
        // Text buttons ("Geri" written on the button) keep their name; symbols carry a description label.
        val iconLike = e.unlabeledIcon || e.role == ElementRole.ICON_BUTTON || e.role == ElementRole.IMAGE ||
            (e.labelSource == LabelSource.DESCRIPTION && (e.label?.length ?: 0) <= MAX_ICON_LABEL)
        if (!iconLike) return null
        val keys = buildList {
            e.label?.let { add(TurkishText.normalize(it)) }
            SendButtonLocator.viewEntry(e)?.let { add(it.lowercase().replace('_', ' ')) }
        }
        return SHAPES.firstOrNull { (words, _) -> keys.any { k -> words.any { w -> k == w || k.startsWith("$w ") } } }?.second
    }

    /** "sağ üstteki", "sol alttaki", "ortadaki": thirds of the screen. */
    fun place(e: ScreenElement, screenWidth: Int, screenHeight: Int): String {
        val w = screenWidth.coerceAtLeast(1)
        val h = screenHeight.coerceAtLeast(1)
        val col = (e.bounds.centerX * 3 / w).coerceIn(0, 2)
        val row = (e.bounds.centerY * 3 / h).coerceIn(0, 2)
        return when (row) {
            0 -> listOf("sol üstteki", "üst ortadaki", "sağ üstteki")[col]
            1 -> listOf("soldaki", "ortadaki", "sağdaki")[col]
            else -> listOf("sol alttaki", "alt ortadaki", "sağ alttaki")[col]
        }
    }

    private const val MAX_ICON_LABEL = 24

    /** Normalized labels / view-id words of common symbol buttons -> their spoken shape. */
    private val SHAPES: List<Pair<List<String>, String>> = listOf(
        listOf("diger secenekler", "daha fazla secenek", "more options", "secenekler", "overflow", "menu overflow", "action menu") to "üç nokta",
        listOf("menu", "menuyu ac", "gezinme cekmecesi", "navigation drawer", "open navigation drawer", "hamburger") to "üç çizgi",
        listOf("ara", "arama", "search", "menuitem search", "search button") to "büyüteç",
        listOf("geri", "yukari git", "navigate up", "back", "up") to "geri oku",
        listOf("ekle", "ek", "attach", "input attach button") to "ataş",
        listOf("gonder", "send") to "ok",
        listOf("ayarlar", "settings") to "dişli",
        listOf("kapat", "close") to "çarpı",
        listOf("paylas", "share") to "paylaş simgesi",
        listOf("kamera", "camera", "camera btn") to "fotoğraf makinesi",
        listOf("mikrofon", "sesli mesaj", "voice note", "voice note btn") to "mikrofon",
    )
}
