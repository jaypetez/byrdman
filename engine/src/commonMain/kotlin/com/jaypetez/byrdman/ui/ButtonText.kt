package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.draw.PixelFont
import kotlin.math.abs

/** How a plain menu button's label is laid out (pure, so tests can check it fits). */
object ButtonText {
    /**
     * Any menu button's label size: 5 units, or half the button's height when that is less. A
     * bigger TEXT SIZE ([scale] over 1, #146) grows it, up to 60% of the button's height.
     */
    fun labelSize(b: Button, u: Float, scale: Float = 1f) =
        minOf(5 * u * scale, (b.bottom - b.top) * if (scale > 1f) 0.6f else 0.5f)

    /** Issue #162: the room a label keeps clear of its button's sides, each side, in units. */
    const val PAD = 3f

    /** The words' keys (#17) a button without its own [Button.label] shows, by id; any other id is shown as it is. */
    private val LABELS = mapOf(
        "play" to "button_play", "endless" to "button_endless", "zen" to "button_zen", "back" to "button_back",
        "resume" to "button_resume", "restart" to "button_restart", "quit" to "button_quit", "again" to "button_again",
        "continue" to "button_continue", "settings" to "button_settings",
    )

    /** Symbols, the same in every language. */
    private val SYMBOLS = mapOf("prevWorld" to "<", "nextWorld" to ">", "pause" to "II")

    /** The text button [b] shows: its own label, else its id's word ([LABELS]), else its id. The renderer and tests both use it. */
    fun labelFor(b: Button): String = b.label ?: LABELS[b.id]?.let { Text[it] } ?: SYMBOLS[b.id] ?: b.id

    /** A value row's < and > (#225): each sits this many units in from its side, and the label keeps clear of both. */
    const val STEPPER_INSET = 6f

    /**
     * A button the renderer draws in the plain style (a rounded box with its label centred): not a
     * stage, bonus or shop card, an information line, a PRACTICE or IRON tab, the badge, or a greyed
     * lockable mode (those lay out their own text).
     */
    fun plain(b: Button): Boolean {
        val id = b.id
        if (b.info || id == "badge" || id == "event" || id == Menu.ENDING_NEXT) return false
        if (id.startsWith("item:") || id.startsWith("bird:") || id.startsWith("stage:") || id.startsWith("bonus:")) return false
        if (id.startsWith("practice:") || id.startsWith("iron:")) return false
        if (id == "remix" && b.fullFlight) return false
        if (!b.enabled && id in LOCKABLE) return false
        return true
    }

    /** [b]'s label [label] alone: [labelSize], shrunk to keep [PAD] clear each side (and a value row's arrows). */
    fun fitSize(b: Button, u: Float, label: String, measure: TextMeasure, scale: Float = 1f): Float {
        val arrows = if (b.stepper) 2 * STEPPER_INSET * u else 0f
        val room = (b.right - b.left) - 2 * PAD * u - arrows
        var size = labelSize(b, u, scale)
        // Whole pixel-font steps (#31); a measure not in proportion to them takes a step or two more.
        repeat(3) {
            val wide = measure(label, size)
            if (wide <= room || room <= 0f) return size
            size = PixelFont.fit(size, wide, room)
        }
        return size
    }

    /** True when [a] and [b] sit in one row: the same top and bottom. */
    fun sameRow(a: Button, b: Button) = abs(a.top - b.top) < 0.5f && abs(a.bottom - b.bottom) < 0.5f

    /** True when [a] and [b] are sized as one: one row, or both keys of the grown-up check's keypad (#31). */
    fun sameGroup(a: Button, b: Button) = sameRow(a, b) || (a.id.startsWith(GATE_KEY) && b.id.startsWith(GATE_KEY))

    /** The grown-up check's keys' id prefix ([ParentGate.id]): its two rows of identical keys share one size. */
    private const val GATE_KEY = "gate:"

    /**
     * Issue #162: the label size of plain button [b] among [all] the buttons on its screen: the
     * smallest [fitSize] of the plain buttons in its group ([sameGroup]), so a row of tabs or buttons shares
     * one text size (CONTROLS no smaller than AUDIO), the keypad's 1 to 5 no smaller than its 6 to 0, and
     * every label keeps [PAD] clear of its sides.
     * [labelOf] is the text a button shows. Nothing is allocated (it runs every frame).
     */
    fun rowSize(b: Button, all: List<Button>, u: Float, labelOf: (Button) -> String, measure: TextMeasure, scale: Float = 1f): Float {
        var size = fitSize(b, u, labelOf(b), measure, scale)
        for (i in all.indices) {
            val o = all[i]
            if (o === b || !plain(o) || !sameGroup(o, b)) continue
            size = minOf(size, fitSize(o, u, labelOf(o), measure, scale))
        }
        return size
    }

    /** Buttons that show a lock before their name when greyed, and say how to open them when tapped (issue #230). */
    val LOCKABLE = setOf("endless", "zen", "daily", "remix")

    /** On/off switches (#200): the dark toggle style, never the orange of a button that starts something. */
    val TOGGLES = setOf("remixGhost", "piron")

    /** A greyed lockable button's label: its plain [text] (never "(locked)"), the lock's size and place, and the text's. */
    data class Locked(val text: String, val size: Float, val lockLeft: Float, val lock: Float, val textLeft: Float, val textWidth: Float)

    /**
     * Where a greyed lockable button [b] draws its lock and [label] (issue #230): the lock, a gap and
     * the name, centred, at [labelSize], shrunk only when they don't fit the button less [PAD] each
     * side. [measure] gives a string's width at a text size.
     */
    fun locked(b: Button, u: Float, label: String, measure: TextMeasure): Locked {
        val lock = (b.bottom - b.top) * 0.42f
        val gap = 1f * u
        val room = (b.right - b.left) - 2 * PAD * u
        var size = labelSize(b, u)
        val wide = measure(label, size)
        if (wide + lock + gap > room && room > lock + gap) size = PixelFont.fit(size, wide, room - lock - gap)
        val textWidth = measure(label, size)
        val lockLeft = (b.left + b.right) / 2 - (lock + gap + textWidth) / 2
        return Locked(label, size, lockLeft, lock, lockLeft + lock + gap, textWidth)
    }

    /** The sound a menu tap makes: a click for any tap that did something, a hint included (#230); none for empty space. */
    fun tapSound(result: String?): String? = if (result == null) null else com.jaypetez.byrdman.audio.SoundMap.CLICK
}
