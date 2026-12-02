package tr.yasliasistan.core.guide

import tr.yasliasistan.core.screen.Bounds
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.LabelSource
import tr.yasliasistan.core.screen.ScreenElement
import tr.yasliasistan.core.screen.ScreenSnapshot
import tr.yasliasistan.core.screen.ScreenWindow
import tr.yasliasistan.core.screen.TextKind
import tr.yasliasistan.core.screen.WindowKind

/** Made-up WhatsApp screens (no real chats); ids and labels as read from WhatsApp 2.26 (U-1a). */
object GuideFixtures {
    const val WA = "com.whatsapp"

    fun el(
        label: String?,
        bounds: Bounds,
        viewId: String? = null,
        role: ElementRole = ElementRole.BUTTON,
        clickable: Boolean = true,
        enabled: Boolean = true,
        editable: Boolean = false,
        secret: Boolean = false,
        pkg: String = WA,
    ) = ScreenElement(
        id = 0, role = role, label = label,
        labelSource = if (label == null) LabelSource.NONE else LabelSource.DESCRIPTION,
        textKind = TextKind.UI_LABEL,
        clickable = clickable, longClickable = false, scrollable = false, editable = editable,
        checkable = false, checked = false, enabled = enabled, selected = false, focused = false,
        heading = false, inListItem = false, secret = secret, unlabeledIcon = label == null && clickable,
        bounds = bounds, windowId = 1, packageName = pkg, viewId = viewId?.let { "$WA:id/$it" },
    )

    fun screen(vararg elements: ScreenElement, pkg: String = WA) = ScreenSnapshot(
        windows = listOf(ScreenWindow(1, WindowKind.APPLICATION, pkg, active = true)),
        elements = elements.mapIndexed { i, e -> e.copy(id = i + 1) },
        truncated = false,
    )

    private val full = Bounds(0, 0, 1080, 2205)

    // Chat bar.
    val attach = el("Ekle", Bounds(626, 2058, 762, 2193), "input_attach_button", role = ElementRole.ICON_BUTTON)
    val camera = el("Kamera", Bounds(762, 2058, 897, 2193), "camera_btn", role = ElementRole.ICON_BUTTON)
    val entry = el("Mesaj", Bounds(158, 2080, 626, 2170), "entry", role = ElementRole.TEXT_FIELD, editable = true)
    fun thumb(n: Int) = el("Fotoğrafı görüntüle, $n/2", Bounds(265, 300 + n * 10, 637, 900), "thumb", role = ElementRole.IMAGE)

    fun chat(photos: Int = 0) = screen(
        *(1..photos).map { thumb(it) }.toTypedArray(), entry, attach, camera,
    )

    /** In-chat gallery sheet with one photo chosen: round green arrow "‎1 medya gönder". */
    val sendMedia = el("‎1 medya gönder", Bounds(922, 2047, 1057, 2182), "send_media_btn", role = ElementRole.ICON_BUTTON)
    val spinner = el("Klasör seçin", Bounds(202, 951, 877, 1070), "gallery_spinner")
    val caption = el("Açıklama ekle", Bounds(214, 2050, 860, 2179), "caption", role = ElementRole.TEXT_FIELD, editable = true)

    val gallery = screen(entry, attach, camera, spinner)
    val gallerySelected = screen(entry, attach, camera, spinner, caption, sendMedia)

    /** Media composer (share flow): labeled "Gönder" with id "send", no chat bar. */
    val composer = screen(
        el("Fotoğraf", full, "photo", role = ElementRole.IMAGE, clickable = false),
        caption,
        el("Gönder", Bounds(922, 2047, 1057, 2182), "send", role = ElementRole.ICON_BUTTON),
    )
}
