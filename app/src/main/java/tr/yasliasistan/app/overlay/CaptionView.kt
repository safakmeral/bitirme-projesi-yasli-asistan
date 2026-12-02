package tr.yasliasistan.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import tr.yasliasistan.app.R

/**
 * Large, high-contrast text of what the assistant is saying, shown next to the bubble when
 * "Yazı desteği" is on (NFG-04, U-1c). Compact: the step instruction in at most two lines on a
 * semi-transparent box; a tap shows the full text ([showFull]).
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class CaptionView(context: Context) : TextView(context) {

    init {
        // 22sp: still large for older eyes (FG-63 "büyük yazı"); the box is smaller through 2 lines.
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        setTextColor(context.getColor(R.color.overlay_paper))
        maxLines = COMPACT_LINES
        ellipsize = TextUtils.TruncateAt.END
        val pad = resources.getDimensionPixelSize(R.dimen.caption_padding)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            cornerRadius = resources.getDimension(R.dimen.caption_corner)
            // Semi-transparent so the screen below stays readable at the edges.
            setColor((context.getColor(R.color.overlay_ink) and 0x00FFFFFF) or BOX_ALPHA)
            setStroke(resources.getDimensionPixelSize(R.dimen.caption_border), context.getColor(R.color.overlay_highlight))
        }
        elevation = resources.getDimension(R.dimen.overlay_elevation)
        // The same sentence is already spoken by the app; avoid TalkBack reading it twice.
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Only the step instruction, at most two lines. */
    fun showCompact(full: String) {
        maxLines = COMPACT_LINES
        text = CaptionPolicy.compact(full)
    }

    /** The whole sentence(s), after a tap. */
    fun showFull(full: String) {
        maxLines = FULL_LINES
        text = full
    }

    private companion object {
        const val COMPACT_LINES = 2
        const val FULL_LINES = 6
        const val BOX_ALPHA = 0xD9 shl 24 // ~85 %
    }
}
