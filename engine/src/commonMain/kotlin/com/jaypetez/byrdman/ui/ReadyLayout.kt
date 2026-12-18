package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Config

/** A gesture the start screen's controls panel explains. */
enum class Gesture { TAP, HOLD, DOUBLE_TAP, SWIPE_DOWN, SWIPE_FORWARD }

/**
 * Where the start screen (a stage waiting for its first tap) puts the BYRDMAN title and the
 * controls panel: a dark panel with one row per [Gesture] (an icon and a label) and a "tap to
 * start" line. Pure Kotlin, so tests can check it fits every screen shape: below the HUD and the
 * pause button, clear of the bird, and fully on screen. Sizes scale with the screen's height.
 *
 * Text widths come from [layout]'s `measure`: the width of a string at text size 1.
 */
object ReadyLayout {
    const val TITLE = "BYRDMAN"
    val FOOTER get() = Text["ready_footer"]

    /** One row: the gesture's [icon] box, and its [label] starting at [textX] on [baseline]. */
    data class Row(val gesture: Gesture, val label: String, val icon: Button, val textX: Float, val baseline: Float)

    /**
     * The whole start screen. [title] is the title's box (its text is centred in it, on
     * [titleBaseline]); [panel] the panel's box; [textSize] the rows' text size; the footer line is
     * centred in the panel on [footerBaseline].
     */
    data class Ready(
        val title: Button, val titleSize: Float, val titleBaseline: Float,
        val panel: Button, val corner: Float, val outline: Float,
        val textSize: Float, val rows: List<Row>,
        val footerSize: Float, val footerBaseline: Float,
        /** A line about this run at the top of the panel ([note]; Iron's rules, a resumed run), centred on [noteBaseline]; null for none. */
        val note: String? = null,
        val noteBaseline: Float = 0f,
    )

    /**
     * The last layout, kept while the screen size and handedness stay the same: the start screen
     * is drawn every frame but changes only when one of them does.
     */
    class Cache(private val measure: (String) -> Float) {
        private var w = -1f
        private var h = -1f
        private var leftHanded = false
        private var credits = false
        private var note: String? = null
        private var last: Ready? = null

        fun get(w: Float, h: Float, leftHanded: Boolean, credits: Boolean = false, note: String? = null): Ready {
            val kept = last
            if (kept != null && w == this.w && h == this.h && leftHanded == this.leftHanded && credits == this.credits && note == this.note) return kept
            return layout(w, h, leftHanded, measure, credits, note).also {
                this.w = w
                this.h = h
                this.leftHanded = leftHanded
                this.credits = credits
                this.note = note
                last = it
            }
        }
    }

    /**
     * The credits flight's one row (#222): it is a glider, so none of a stage's controls apply, and
     * holding flies it up to the coins (they are all above the glide, #181).
     */
    val CREDITS_LABEL get() = Text["ready_credits"]

    /** The gestures the start screen explains: all of them, or only holding on the credits flight. */
    fun gestures(credits: Boolean): List<Gesture> = if (credits) listOf(Gesture.HOLD) else Gesture.entries

    /** What each gesture does; a left-handed player throws with a swipe to the left. */
    fun label(gesture: Gesture, leftHanded: Boolean): String = when (gesture) {
        Gesture.TAP -> Text["ready_tap"]
        Gesture.HOLD -> Text["ready_hold"]
        Gesture.DOUBLE_TAP -> Text["ready_double_tap"]
        Gesture.SWIPE_DOWN -> Text["ready_swipe_down"]
        Gesture.SWIPE_FORWARD -> Text[if (leftHanded) "ready_throw_left" else "ready_throw_right"]
    }

    /**
     * The lowest point of the in-game HUD on a screen [h] tall: the coin counter under the hearts
     * and seeds (48 art pixels down, see `GameRenderer.drawHud`). The pause and skip buttons end
     * higher, at 13% of the height.
     */
    fun hudBottom(h: Float) = 48f * h / (Config.VIEW_ROWS * Config.TILE)

    /** The right edge of the bird (with a hat) standing at his usual spot, on a screen [h] tall. */
    fun birdRight(h: Float) = (Config.PLAYER_SCREEN_X + Config.PLAYER_W / 2 + 12f) * h / (Config.VIEW_ROWS * Config.TILE)

    // Base sizes, in hundredths of the screen height, before shrinking to fit.
    private const val TITLE_SIZE = 12f
    private const val CAP = 0.74f // a capital's height, as a share of the text size
    private const val TITLE_GAP = 3f
    private const val PAD_X = 3f
    private const val PAD_Y = 2.5f
    private const val ROW_H = 8f
    private const val ICON = 6.4f
    private const val ICON_GAP = 2.5f
    private const val TEXT = 4.6f
    private const val FOOTER_H = 6.5f
    private const val FOOTER_TEXT = 4.2f
    private const val MARGIN = 2f
    /** The note line's band at the top of the panel, and its text size (the footer's). */
    private const val NOTE_H = 6.5f

    /**
     * The start screen for a [w]×[h] screen. [note]: a line about this run shown first in the panel
     * (#153: Iron's rules; #246: a run played on from its checkpoint), in the footer's size.
     */
    fun layout(w: Float, h: Float, leftHanded: Boolean, measure: (String) -> Float, credits: Boolean = false, note: String? = null): Ready {
        val u = h / 100f
        val gestures = gestures(credits)
        val labels = if (credits) listOf(CREDITS_LABEL) else gestures.map { label(it, leftHanded) }

        // How much room there is: right of the bird, and between the HUD and the bottom.
        val minLeft = maxOf(MARGIN * u, birdRight(h) + MARGIN * u)
        val maxRight = w - MARGIN * u
        val top = hudBottom(h) + 1.5f * u
        val bottom = h - MARGIN * u
        val noteH = if (note != null) NOTE_H else 0f
        val content = maxOf(
            ICON + ICON_GAP + labels.maxOf(measure) * TEXT,
            measure(FOOTER) * FOOTER_TEXT,
            note?.let { measure(it) * FOOTER_TEXT } ?: 0f,
        )
        val wantW = (2 * PAD_X + content) * u
        val wantH = (TITLE_SIZE * CAP + TITLE_GAP + 2 * PAD_Y + noteH + gestures.size * ROW_H + FOOTER_H) * u
        val titleW = measure(TITLE) * TITLE_SIZE * u
        val f = minOf(1f, (maxRight - minLeft) / wantW, (bottom - top) / wantH, (w - 2 * MARGIN * u) / titleW)
        val k = f * u

        val panelW = wantW * f
        val left = (w / 2 - panelW / 2).coerceIn(minLeft, maxOf(minLeft, maxRight - panelW))
        val cx = left + panelW / 2
        val titleSize = TITLE_SIZE * k
        val titleBaseline = top + titleSize * CAP
        val halfTitle = titleW * f / 2
        val titleCx = cx.coerceIn(MARGIN * u + halfTitle, w - MARGIN * u - halfTitle)
        val title = Button("title", titleCx - halfTitle, top, titleCx + halfTitle, titleBaseline, enabled = false)

        val panelTop = titleBaseline + TITLE_GAP * k
        val panelBottom = panelTop + (2 * PAD_Y + noteH + gestures.size * ROW_H + FOOTER_H) * k
        val panel = Button("panel", left, panelTop, left + panelW, panelBottom, enabled = false)
        val textSize = TEXT * k
        val rows = gestures.mapIndexed { i, g ->
            val rowTop = panelTop + (PAD_Y + noteH + i * ROW_H) * k
            val iconTop = rowTop + (ROW_H - ICON) / 2 * k
            val iconLeft = left + PAD_X * k
            Row(
                g, labels[i],
                Button("icon:${g.name.lowercase()}", iconLeft, iconTop, iconLeft + ICON * k, iconTop + ICON * k, enabled = false),
                iconLeft + (ICON + ICON_GAP) * k,
                rowTop + ROW_H / 2 * k + textSize * CAP / 2,
            )
        }
        val footerSize = FOOTER_TEXT * k
        val footerTop = panelTop + (PAD_Y + noteH + gestures.size * ROW_H) * k
        return Ready(
            title, titleSize, titleBaseline,
            panel, 3 * k, 0.8f * k,
            textSize, rows,
            footerSize, footerTop + FOOTER_H / 2 * k + footerSize * CAP / 2,
            note, panelTop + (PAD_Y + NOTE_H / 2) * k + footerSize * CAP / 2,
        )
    }
}
