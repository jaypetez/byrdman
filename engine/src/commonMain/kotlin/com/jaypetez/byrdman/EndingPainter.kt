package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.art.BossLooks
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.ui.EndingRules

/**
 * Draws the ending's wordless panels (batch 40, #115) for [GameRenderer], in the game's chunky pixel
 * style (plain blocks, no smooth gradients): the suit falling apart into gears as the little crow
 * flaps off (panel 0), Byrdman landing on the great clock's hand as the gears
 * turn again (1), the first sunrise over the tower with the ten worlds below (2), the beaten bosses
 * waving from their worlds, the little crow last and grudging (3), the gold Byrdman on the tower at
 * sunrise with every bird he has ([EndingRules.GOLD]). No words at all. The King, the bosses and the
 * little crow are drawn with their own sprites from the fights (batch 15, #169), and a tap cue shows
 * once a panel has been up a while (#189).
 *
 * Motion is slow: a panel pans a few units over ten seconds, gears turn once a minute or so, wings
 * beat once a second; one panel cross-fades into the next over [FADE_TICKS]. Nothing flashes. With
 * reduced motion every panel holds still and only the cross-fade remains. Nothing here allocates
 * per frame (AllocationsTest).
 */
class EndingPainter(
    /** Draws Byrdman (or another bird) from the renderer's sprites. */
    private val bird: BirdDrawer,
    /** Draws a boss, the little crow or a piece of the King's suit from the renderer's sprites (#169). */
    private val boss: BossDrawer,
) {
    /** Draws a bird standing with its feet at ([cx], [bottom]), [wide] across: [kind] is a [com.jaypetez.byrdman.core.Bird] ordinal, [gold] the gold Byrdman skin, else what he wears. */
    fun interface BirdDrawer {
        fun draw(c: Canvas, kind: Int, gold: Boolean, cx: Float, bottom: Float, wide: Float)
    }

    /**
     * Draws picture [which] (an index into [BossLooks.ALL], or [LITTLE_CROW] or [SUIT_PIECE]) in its
     * [frame], its bottom centre at ([cx], [bottom]), [wide] across (as tall as its pixels make it),
     * turned [degrees] about its centre and mirrored when [flip]: the same art as in the fights.
     */
    fun interface BossDrawer {
        fun draw(c: Canvas, which: Int, frame: Int, cx: Float, bottom: Float, wide: Float, degrees: Float, flip: Boolean)
    }

    private val fill = Paint().apply { isAntiAlias = false }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /** Tests: the panel the last frame showed, and the one it was fading from (-1: none). */
    @Volatile var lastPanel = -1
        private set
    @Volatile var lastFrom = -1
        private set

    /** Tests: the last frame was still (reduced motion): no pan, no turning gear, no wing beat. */
    @Volatile var lastOffset = 0f
        private set

    /**
     * One frame: [panel] at [ticks] since it came up, cross-fading in over the panel [from] (-1: none)
     * for the first [FADE_TICKS]. [owned] says which birds (by ordinal) the gold panel shows.
     */
    fun draw(c: Canvas, panel: Int, from: Int, ticks: Int, w: Float, h: Float, reduced: Boolean, owned: BooleanArray, cue: Boolean = false) {
        drew.fill(false)
        lastPanel = panel
        lastFrom = if (ticks < FADE_TICKS) from else -1
        if (from >= 0 && ticks < FADE_TICKS) {
            // The one before, under the new one fading in, carrying on from where it was when it left
            // (#297): a panel goes on at 8 s or at a tap, before its pan and sunrise settle, and its
            // hand and gears never do, so a "long settled" pose would jump. Set on the fade's first frame.
            if (shownPanel != panel) fadeFromTicks = if (shownPanel == from) shownTicks + 1 else EndingRules.AUTO_TICKS
            scene(c, from, fadeFromTicks + ticks, w, h, reduced, owned)
            c.saveLayerAlpha(0f, 0f, w, h, 255 * ticks / FADE_TICKS)
            scene(c, panel, ticks, w, h, reduced, owned)
            c.restore()
        } else {
            scene(c, panel, ticks, w, h, reduced, owned)
        }
        shownPanel = panel
        shownTicks = ticks
        lastCue = cue
        if (cue) tapCue(c, w, h, if (reduced) 0 else ticks)
    }

    /** The panel the last frame showed on top, and its ticks then: where a panel was when it leaves. */
    private var shownPanel = -1
    private var shownTicks = 0

    /** The outgoing panel's ticks as the cross-fade under way began (set on its first frame). */
    private var fadeFromTicks = 0

    /** Which [BossDrawer] pictures the frame being drawn has drawn, by picture (filled, not made, each frame). */
    private val drew = BooleanArray(SUIT_PIECE + 1)

    /** Tests: the [BossDrawer] pictures the last frame drew (#169): [BossLooks.ALL] indexes, [LITTLE_CROW], [SUIT_PIECE]. */
    fun lastPictures(): Set<Int> = drew.indices.filter { drew[it] }.toSet()

    /** [boss] draws picture [which], noted for [lastPictures]. */
    private fun picture(c: Canvas, which: Int, frame: Int, cx: Float, bottom: Float, wide: Float, degrees: Float, flip: Boolean) {
        drew[which] = true
        boss.draw(c, which, frame, cx, bottom, wide, degrees, flip)
    }

    /** Tests: the last frame drew the tap cue (#189). */
    @Volatile var lastCue = false
        private set

    /**
     * The tap cue (#189): a small pointing hand at the bottom right, tapping gently once a second
     * over a soft ring (still with reduced motion). Plain blocks, like the panels; nothing flashes.
     */
    private fun tapCue(c: Canvas, w: Float, h: Float, t: Int) {
        val u = h / 100f
        val x = EndingRules.cueX(w, u)
        val y = EndingRules.cueY(h, u)
        val down = t % 60 < 15
        // The ring where the finger lands.
        ring.color = Color.argb(170, 255, 255, 255)
        ring.strokeWidth = 0.8f * u
        c.drawCircle(x, y, if (down) 3.4f * u else 2.6f * u, ring)
        val top = y + if (down) 0f else -2f * u
        // An outline, then the hand: a finger up, the fist under it.
        fill.color = INK
        c.drawRect(x - 1.5f * u, top - 0.5f * u, x + 1.5f * u, top + 5.5f * u, fill)
        c.drawRect(x - 2.7f * u, top + 3.5f * u, x + 4.7f * u, top + 10.5f * u, fill)
        fill.color = Color.rgb(255, 214, 170)
        c.drawRect(x - 0.9f * u, top, x + 0.9f * u, top + 5f * u, fill)
        c.drawRect(x - 2.1f * u, top + 4.1f * u, x + 4.1f * u, top + 9.9f * u, fill)
        fill.color = Color.rgb(255, 236, 214)
        c.drawRect(x - 0.6f * u, top + 0.3f * u, x + 0.6f * u, top + 1.4f * u, fill)
    }

    private fun scene(c: Canvas, panel: Int, ticks: Int, w: Float, h: Float, reduced: Boolean, owned: BooleanArray) {
        val u = h / 100f
        // A slow pan: at most 6 units over ten seconds, then it rests.
        val pan = if (reduced) 0f else -6f * u * minOf(ticks, PAN_TICKS) / PAN_TICKS
        lastOffset = pan
        val t = if (reduced) 0 else ticks
        when (panel) {
            0 -> suitFalls(c, w, h, u, pan, t)
            1 -> clockHand(c, w, h, u, pan, t)
            2 -> sunrise(c, w, h, u, pan, t)
            3 -> bossesWave(c, w, h, u, pan, t)
            else -> goldOnTop(c, w, h, u, pan, t, owned)
        }
    }

    // ------------------------------------------------------------------ the panels

    /** 0: in the stopped hour, the King's suit falls apart into gears; the little crow flaps off, sulking. */
    private fun suitFalls(c: Canvas, w: Float, h: Float, u: Float, pan: Float, t: Int) {
        bands(c, w, h, NIGHT_SKY)
        // The great clock face's amber glow, low down, still stopped.
        disc(c, w * 0.5f + pan * 0.5f, h * 0.95f, 40 * u, CLOCK_GLOW)
        disc(c, w * 0.5f + pan * 0.5f, h * 0.95f, 34 * u, CLOCK_FACE_DIM)
        // The King's empty suit, the one he fought in (#169: his own sprite, dented), toppling over
        // on the floor as it comes apart.
        val tip = 12f + 20f * minOf(t, 600) / 600f
        picture(c, KING, KING_DENTED, w * 0.47f + pan, h * 0.9f, 34 * u, tip, false)
        // The suit's pieces: brass gears tumbling slowly down and apart.
        val fall = minOf(t, 600) * 0.03f * u
        for (i in 0 until 7) {
            val gx = w * (0.3f + 0.06f * i) + pan + (i - 3) * fall * 0.4f
            val gy = h * 0.44f + (i % 3) * 7 * u + fall
            picture(c, SUIT_PIECE, 0, gx, gy, (5f + (i % 3)) * u, (t * 0.4f + i * 40f) % 360f, false)
        }
        // The little crow, out of his suit (his own sprite), flapping off up and away to the right.
        val fly = minOf(t, 600) * 0.04f * u
        picture(c, LITTLE_CROW, if (wingsUp(t)) 0 else 1, w * 0.68f + pan + fly, h * 0.4f - fly * 0.5f, 12 * u, 0f, true)
    }

    /** 1: Byrdman lands on the great clock's hand, and the gears turn again. */
    private fun clockHand(c: Canvas, w: Float, h: Float, u: Float, pan: Float, t: Int) {
        bands(c, w, h, DAWN_SKY)
        val cx = w * 0.5f + pan
        val cy = h * 0.62f
        // Gears behind the face, turning again (once a minute or so).
        gear(c, cx - 38 * u, cy - 26 * u, 12 * u, t * 0.1f, BRASS_DARK, IRON)
        gear(c, cx + 40 * u, cy - 18 * u, 9 * u, -t * 0.13f, BRASS_DARK, IRON)
        gear(c, cx + 30 * u, cy + 26 * u, 14 * u, t * 0.08f, BRASS_DARK, IRON)
        disc(c, cx, cy, 34 * u, BRASS)
        disc(c, cx, cy, 31 * u, CLOCK_FACE)
        // Twelve hour marks.
        fill.color = INK
        for (k in 0 until 12) {
            c.save()
            c.rotate(k * 30f, cx, cy)
            c.drawRect(cx - 0.8f * u, cy - 29 * u, cx + 0.8f * u, cy - 25 * u, fill)
            c.restore()
        }
        // The hour hand, and the minute hand he stands on (level, pointing at three).
        c.save()
        c.rotate(-60f + t * 0.02f, cx, cy)
        c.drawRect(cx - 1.4f * u, cy - 18 * u, cx + 1.4f * u, cy, fill)
        c.restore()
        c.drawRect(cx, cy - 1.6f * u, cx + 27 * u, cy + 1.6f * u, fill)
        disc(c, cx, cy, 2.5f * u, BRASS_DARK)
        // Byrdman, landed on the hand.
        bird.draw(c, 0, false, cx + 18 * u, cy - 1.6f * u, 12 * u)
    }

    /** 2: the first sunrise over the tower, all ten worlds below. */
    private fun sunrise(c: Canvas, w: Float, h: Float, u: Float, pan: Float, t: Int) {
        bands(c, w, h, SUNRISE_SKY)
        // The sun, coming up slowly behind the tower.
        val rise = minOf(t, 900) * 0.01f * u
        disc(c, w * 0.5f + pan * 0.3f, h * 0.58f - rise, 16 * u, SUN)
        disc(c, w * 0.5f + pan * 0.3f, h * 0.58f - rise, 12 * u, SUN_CORE)
        // The ten worlds below, a strip of land each, in their own colours.
        val strip = (w + 12 * u) / WORLDS.size
        for (i in WORLDS.indices) {
            fill.color = WORLDS[i]
            val x = i * strip + pan
            val top = h * (0.74f + 0.03f * (i % 3))
            c.drawRect(x, top, x + strip + 1f, h, fill)
        }
        // The tower, dark against the sky, its clock lit.
        tower(c, w * 0.5f + pan * 0.6f, h * 0.78f, u)
    }

    /** 3: the beaten bosses wave from their worlds; the little crow waves last, a bit grudgingly. */
    private fun bossesWave(c: Canvas, w: Float, h: Float, u: Float, pan: Float, t: Int) {
        bands(c, w, h, DAY_SKY)
        // The nine bosses before the King, in world order, then the little crow (#169: each its own
        // sprite from the fights, all at one scale, so the owl is the owl the player beat).
        val n = WAVING + 1
        val step = (w - 16 * u) / n
        val k = step * 0.92f / WIDEST
        for (i in 0 until n) {
            val x = 8 * u + step * (i + 0.5f) + pan
            fill.color = WORLDS[minOf(i, WORLDS.size - 1)]
            c.drawRect(x - step / 2, h * 0.72f, x + step / 2 + 1f, h, fill)
            // Each waves in turn, slowly: a wing (or the crab's claw) up for half a second of each 1.5 s.
            val up = wingsUp(t + i * 15)
            if (i < WAVING) {
                val look = BossLooks.ALL[i]
                val frame = when (look.kind) {
                    EntityKind.CRAB -> if (up) CRAB_WAVE else 0
                    EntityKind.UFO -> 0
                    else -> if (up) 0 else 1
                }
                // The flyers hover just over their world; the UFO higher, the crab on the sand.
                val bottom = when (look.kind) {
                    EntityKind.CRAB -> h * 0.72f
                    EntityKind.UFO -> h * 0.58f
                    else -> h * 0.7f
                }
                picture(c, i, frame, x, bottom, look.width * k, 0f, false)
            } else {
                // The little crow, last, smaller, turned half away; he waves only now and then.
                picture(c, LITTLE_CROW, if (t % 180 < 30) 0 else 1, x, h * 0.72f, 9 * u, 0f, true)
            }
        }
        // Byrdman in front, waving back.
        bird.draw(c, 0, false, w * 0.5f + pan, h * 0.95f, 13 * u)
    }

    /** The fifth panel: the gold Byrdman on top of the clock tower at sunrise, every bird he has around him. */
    private fun goldOnTop(c: Canvas, w: Float, h: Float, u: Float, pan: Float, t: Int, owned: BooleanArray) {
        bands(c, w, h, SUNRISE_SKY)
        disc(c, w * 0.5f + pan * 0.3f, h * 0.5f, 22 * u, SUN)
        disc(c, w * 0.5f + pan * 0.3f, h * 0.5f, 17 * u, SUN_CORE)
        tower(c, w * 0.5f + pan * 0.6f, h * 1.02f, u)
        val top = h * 0.52f
        // His birds, either side of him on the tower's ledge (the standard bird is him).
        var side = 0
        for (k in owned.indices) {
            if (k == 0 || !owned[k]) continue
            val dx = (12 + 9 * (side / 2)) * u * (if (side % 2 == 0) -1 else 1)
            bird.draw(c, k, false, w * 0.5f + pan * 0.6f + dx, top + 1.5f * u, 8 * u)
            side++
        }
        // A slow glint round him: four short rays that grow and shrink over three seconds.
        val g = if (t == 0) 1f else 0.6f + 0.4f * (t % 180) / 180f
        fill.color = SUN_CORE
        val cx = w * 0.5f + pan * 0.6f
        c.drawRect(cx - 0.6f * u, top - 22 * u * g, cx + 0.6f * u, top - 16 * u, fill)
        c.drawRect(cx - 13 * u * g, top - 9 * u, cx - 9 * u, top - 8 * u, fill)
        c.drawRect(cx + 9 * u, top - 9 * u, cx + 13 * u * g, top - 8 * u, fill)
        bird.draw(c, 0, true, cx, top, 14 * u)
    }

    // ------------------------------------------------------------------ pieces

    /** Flat bands of sky, top first, as pixel art paints a gradient. */
    private fun bands(c: Canvas, w: Float, h: Float, colors: IntArray) {
        val bh = h / colors.size
        for (i in colors.indices) {
            fill.color = colors[i]
            c.drawRect(0f, i * bh, w, (i + 1) * bh + 1f, fill)
        }
    }

    private fun disc(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill.color = color
        c.drawCircle(x, y, r, fill)
    }

    /** A gear: a disc with eight square teeth, turned [deg]. */
    private fun gear(c: Canvas, x: Float, y: Float, r: Float, deg: Float, color: Int, hub: Int) {
        fill.color = color
        c.save()
        c.rotate(deg, x, y)
        for (k in 0 until 8) {
            c.drawRect(x - r * 0.22f, y - r * 1.25f, x + r * 0.22f, y - r * 0.8f, fill)
            c.rotate(45f, x, y)
        }
        c.restore()
        c.drawCircle(x, y, r, fill)
        disc(c, x, y, r * 0.35f, hub)
    }

    /** The clock tower: a stepped dark silhouette with its clock face, feet at ([x], [bottom]). */
    private fun tower(c: Canvas, x: Float, bottom: Float, u: Float, shadow: Boolean = false) {
        fill.color = if (shadow) Color.rgb(20, 18, 34) else TOWER
        c.drawRect(x - 12 * u, bottom - 48 * u, x + 12 * u, bottom, fill)
        c.drawRect(x - 9 * u, bottom - 56 * u, x + 9 * u, bottom - 47 * u, fill)
        c.drawRect(x - 14 * u, bottom - 50 * u, x + 14 * u, bottom - 47 * u, fill)
        if (!shadow) {
            disc(c, x, bottom - 36 * u, 7 * u, BRASS)
            disc(c, x, bottom - 36 * u, 5.8f * u, CLOCK_FACE)
            fill.color = INK
            c.drawRect(x - 0.6f * u, bottom - 41 * u, x + 0.6f * u, bottom - 36 * u, fill)
            c.drawRect(x, bottom - 36.6f * u, x + 4 * u, bottom - 35.4f * u, fill)
        }
    }

    /** True for the half-second of each 1.5 s that a wing is up (well under 3 changes a second). */
    private fun wingsUp(t: Int) = t % WAVE_TICKS < WAVE_TICKS / 3

    companion object {
        /** One panel cross-fades into the next over this many ticks (three-quarters of a second). */
        const val FADE_TICKS = 45

        /** A panel pans for ten seconds, then rests (most go on sooner, at 8 s or a tap: #189). */
        const val PAN_TICKS = 600

        /** A wing beats once every 1.5 s (up for a third of it). */
        const val WAVE_TICKS = 90


        private val NIGHT_SKY = intArrayOf(Color.rgb(12, 10, 28), Color.rgb(18, 16, 40), Color.rgb(26, 22, 54), Color.rgb(38, 30, 66))
        private val DAWN_SKY = intArrayOf(Color.rgb(40, 52, 110), Color.rgb(78, 82, 150), Color.rgb(150, 110, 170), Color.rgb(240, 160, 140))
        private val SUNRISE_SKY = intArrayOf(Color.rgb(60, 90, 170), Color.rgb(120, 140, 210), Color.rgb(250, 180, 130), Color.rgb(255, 214, 140))
        private val DAY_SKY = intArrayOf(Color.rgb(78, 160, 232), Color.rgb(104, 182, 240), Color.rgb(140, 204, 246), Color.rgb(180, 226, 250))

        private val BRASS = Color.rgb(224, 180, 90)
        private val BRASS_DARK = Color.rgb(150, 110, 46)
        private val IRON = Color.rgb(90, 96, 112)
        private val CLOCK_GLOW = Color.rgb(120, 76, 30)
        private val CLOCK_FACE_DIM = Color.rgb(84, 62, 40)
        private val CLOCK_FACE = Color.rgb(250, 240, 214)
        private val INK = Color.rgb(36, 26, 40)
        private val TOWER = Color.rgb(58, 44, 62)
        private val SUN = Color.rgb(255, 170, 70)
        private val SUN_CORE = Color.rgb(255, 232, 140)

        /** A colour for each world's land, World 1 first. */
        private val WORLDS = intArrayOf(
            Color.rgb(99, 199, 77), Color.rgb(38, 92, 66), Color.rgb(232, 240, 250), Color.rgb(228, 196, 130), Color.rgb(184, 60, 40),
            Color.rgb(170, 210, 240), Color.rgb(70, 50, 110), Color.rgb(44, 181, 160), Color.rgb(170, 176, 190), Color.rgb(200, 150, 70),
        )

        /** The bosses who wave in the fourth panel: the first nine of [BossLooks.ALL] (the King is the little crow). */
        private const val WAVING = 9

        /** The widest of them as drawn in a fight (world units): the fourth panel draws them all at one scale. */
        private val WIDEST = BossLooks.ALL.take(WAVING).maxOf { it.width }

        /** The King (his index in [BossLooks.ALL]) and his dented second suit (its frame: a gear showing, no red glow). */
        private val KING = BossLooks.ALL.indexOfFirst { it.kind == EntityKind.CROW_KING }
        private const val KING_DENTED = 2

        /** The crab's claw-up frame (it waves with it). */
        private const val CRAB_WAVE = 3

        /** [BossDrawer] pictures past the bosses: the little crow out of his suit (two frames), and a gear from it. */
        val LITTLE_CROW = BossLooks.ALL.size
        val SUIT_PIECE = BossLooks.ALL.size + 1
    }
}
