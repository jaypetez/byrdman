package com.jaypetez.byrdman.ui

import kotlin.math.pow

/**
 * Colour-blind-safe cues (#145) and text contrast (#147), pure so tests can check them. Anything
 * that matters in play or in the menus is told apart by shape, outline or an icon as well as by
 * colour (DESIGN.md, "Colour"): a selected tab or card has a thick light outline and a tick, a
 * greyed button a dashed outline, a price the wallet can't pay a lock instead of a coin.
 */
object Cues {
    /** How a menu button's or card's edge is drawn: its stroke width (units), dashed or solid, and light or dark. */
    data class Outline(val width: Float, val dashed: Boolean, val light: Boolean)

    /** The usual dark edge (units). */
    const val EDGE = 0.6f

    /** A selected tab's or card's edge (units): twice the usual, and light. */
    const val SELECTED_EDGE = 1.2f

    /** The edge of a button or card: greyed ([enabled] false) dashed, [selected] thick and light, else the usual. */
    fun outline(enabled: Boolean, selected: Boolean): Outline = when {
        !enabled -> GREYED
        selected -> SELECTED
        else -> USUAL
    }

    // Made once: every button asks for its edge every frame (#30).
    private val GREYED = Outline(EDGE, dashed = true, light = false)
    private val SELECTED = Outline(SELECTED_EDGE, dashed = false, light = true)
    private val USUAL = Outline(EDGE, dashed = false, light = false)

    /** A selected tab or card also wears a tick in its corner: its size as a share of the card's height (at most 4 units). */
    const val TICK_SHARE = 0.3f
    const val TICK_MAX = 4f

    /**
     * A greyed button's fill (#147): opaque and dark enough that its white label reads at 4.5:1 or
     * better whatever sky is behind it (it used to be see-through grey: 2.7:1 over the menu sky).
     */
    const val DISABLED_FILL = 0xFF5A5262.toInt()

    /** The icon before a shop price: a coin when the wallet can pay it, a lock when it can't (not a dimmer number, #145). */
    fun priceIcon(affordable: Boolean): Int = if (affordable) PRICE_COIN else PRICE_LOCK
    const val PRICE_COIN = 0
    const val PRICE_LOCK = 1

    /** WCAG's relative luminance of an opaque 0xRRGGBB colour. */
    fun luminance(rgb: Int): Double {
        fun ch(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch((rgb shr 16) and 0xFF) + 0.7152 * ch((rgb shr 8) and 0xFF) + 0.0722 * ch(rgb and 0xFF)
    }

    /** WCAG's contrast ratio between two opaque colours (1 to 21). Small text needs 4.5. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** [argb] laid over the opaque colour [under], as the screen shows it. */
    fun over(argb: Int, under: Int): Int {
        val a = ((argb ushr 24) and 0xFF) / 255.0
        fun mix(shift: Int) = (((argb shr shift) and 0xFF) * a + ((under shr shift) and 0xFF) * (1 - a)).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
}
