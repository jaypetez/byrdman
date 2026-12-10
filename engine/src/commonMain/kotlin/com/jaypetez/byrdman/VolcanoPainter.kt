package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.art.Flashes
import com.jaypetez.byrdman.art.VolcanoSprites
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EnemyShot
import com.jaypetez.byrdman.core.Entity
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Tile
import kotlin.math.round
import kotlin.math.sin

/**
 * Draws the volcano (batch 24) for [GameRenderer]: lava, crumbling basalt, fire spouts with their
 * sputter and flame, and the phoenix's fireballs. Looks only: it reads the game and never changes
 * it. The fire bat and the phoenix are drawn by the renderer from [bitmaps] (they get its
 * after-dark rim). Nothing here allocates per frame; with reduced motion nothing flickers or bubbles.
 *
 * Screen mapping as the renderer's: world x → `(x - left) * scale`, world y → `height - (y + lift) * scale`.
 */
class VolcanoPainter {
    /** Every [VolcanoSprites] picture as a bitmap, by its index in [names] (made once). */
    val names: List<String> = VolcanoSprites.ALL.keys.toList()
    private val index: Map<String, Int> = names.withIndex().associate { (i, n) -> n to i }
    val bitmaps: Array<Bitmap> = Array(names.size) { i ->
        val rows = VolcanoSprites.ALL.getValue(names[i])
        Bitmap.createBitmap(VolcanoSprites.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    /** Which pictures the last frame drew, by index (a flag each: nothing allocated per frame). */
    private val flags = BooleanArray(names.size)

    fun indexOf(name: String): Int = index.getValue(name)

    /** Marks picture [i] drawn this frame (the renderer calls it for the bats and the phoenix). */
    fun mark(i: Int) {
        flags[i] = true
    }

    /** Tests: the volcano pictures drawn in the last frame, by name. */
    val drawn: Set<String> get() = names.filterIndexed { i, _ -> flags[i] }.toSet()

    /** Tests: the last frame drew a spout sputtering (its warning), a spout's flame, or lava's glow. */
    @Volatile var sputterDrawn = false
        private set
    @Volatile var flameDrawn = false
        private set
    @Volatile var lavaGlowDrawn = false
        private set

    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val fill = Paint()
    private val dst = RectF()

    private var scale = 1f
    private var left = 0f
    private var height = 0f
    private var lift = 0f

    /** Called by the renderer at the start of each game frame with its camera. */
    fun begin(scale: Float, left: Float, height: Float, lift: Float) {
        this.scale = scale
        this.left = left
        this.height = height
        this.lift = lift
        flags.fill(false)
        sputterDrawn = false
        flameDrawn = false
        lavaGlowDrawn = false
    }

    private fun sx(x: Float) = (x - left) * scale
    private fun sy(y: Float) = height - (y + lift) * scale

    /** Picture [i], its bottom-left at world ([x], [y]), [w] x [h] world units, through [paint]. */
    fun sprite(c: Canvas, i: Int, x: Float, y: Float, w: Float, h: Float, paint: Paint = pixel) {
        flags[i] = true
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        c.drawBitmap(bitmaps[i], null, dst, paint)
    }

    /**
     * Lava at [col], [row]: the bubbling surface where open air is above it (with a hot glow rising
     * off it, pulsing unless [still]), deep molten rock below that. Never tinted by the time of day:
     * it shines even at night.
     */
    fun lava(c: Canvas, g: Game, col: Int, row: Int, still: Boolean) {
        val t = Config.TILE
        val x = col * t
        val y = row * t
        if (g.tileAt(col, row + 1) == Tile.LAVA) {
            sprite(c, indexOf("lavaDeep"), x, y, t, t)
            return
        }
        val frame = if (still || (g.tick / 20 + col) % 2 == 0) "lavaTop1" else "lavaTop2"
        sprite(c, indexOf(frame), x, y, t, t)
        // A faint heat glow just over the surface, brightest at it.
        val pulse = if (still) 0f else sin(g.tick * 0.08f + col * 0.9f) * 10f
        fill.color = Color.argb((60 + pulse).toInt(), 255, 120, 40)
        c.drawRect(sx(x), sy(y + t - 2f + 3f), sx(x + t), sy(y + t - 2f), fill)
        fill.color = Color.argb((28 + pulse / 2).toInt(), 255, 150, 50)
        c.drawRect(sx(x), sy(y + t - 2f + 7f), sx(x + t), sy(y + t - 2f + 3f), fill)
        lavaGlowDrawn = true
    }

    /** Crumbling basalt at [col], [row], shaken [dx] world units while it crumbles. */
    fun basalt(c: Canvas, col: Int, row: Int, dx: Float, paint: Paint) {
        val t = Config.TILE
        val rows = VolcanoSprites.BASALT.size.toFloat()
        sprite(c, indexOf("basalt"), col * t + dx, (row + 1) * t - rows, t, rows, paint)
    }

    /**
     * A fire spout: its vent always; while it sputters (the warning) a red glow in its mouth and a
     * few sparks hopping out of it, never higher than a third of the flame; while it flames, the
     * column of fire exactly where it hurts, [Config.SPOUT_HEIGHT] tall and [Config.SPOUT_W] wide,
     * its edges flickering unless [still].
     */
    fun spout(c: Canvas, g: Game, e: Entity, still: Boolean) {
        val t = Config.TILE
        val state = Motion.spoutState(e, g.hazardTick)
        val vent = VolcanoSprites.VENT
        val vw = vent[0].length.toFloat()
        val ventX = e.x + (t - vw) / 2
        val beat = Motion.spoutBeat(e, g.hazardTick)
        // The vent first: its mouth's glow, the sparks and the flame come out of it, over it.
        sprite(c, indexOf("vent"), ventX, e.y, vw, vent.size.toFloat())
        when (state) {
            Motion.Spout.QUIET -> Unit
            Motion.Spout.SPUTTER -> {
                sputterDrawn = true
                // Building up: the mouth glows brighter as the flame nears, and sparks spit out.
                val quiet = Config.SPOUT_PERIOD - Config.SPOUT_WARN_TICKS - Config.SPOUT_FLAME_TICKS
                val k = (beat - quiet + 1).toFloat() / Config.SPOUT_WARN_TICKS
                fill.color = Color.argb((90 + 140 * k).toInt(), 255, 90, 30)
                c.drawRect(sx(ventX + 4f), sy(e.y + 6f), sx(ventX + vw - 4f), sy(e.y + 2f), fill)
                val cx = e.x + t / 2
                // A small tongue of flame licking up, growing as the flame nears, never a third of its height.
                val lick = (4f + 8f * k) * if (still) 1f else 0.75f + 0.25f * sin(beat * 1.3f)
                fill.color = Color.rgb(255, 120, 40)
                c.drawRect(sx(cx - 2f), sy(e.y + 4f + lick), sx(cx + 2f), sy(e.y + 4f), fill)
                fill.color = Color.rgb(255, 220, 90)
                c.drawRect(sx(cx - 1f), sy(e.y + 4f + lick * 0.6f), sx(cx + 1f), sy(e.y + 4f), fill)
                for (i in 0 until 4) {
                    val hop = if (still) (i * 2 + 2).toFloat() else ((beat * 3 + i * 7) % 9).toFloat()
                    val sxo = (i - 1.5f) * 2.5f + if (still) 0f else sin(beat * 0.7f + i) * 1.5f
                    fill.color = if (i % 2 == 0) Color.rgb(255, 210, 80) else Color.rgb(255, 120, 40)
                    c.drawRect(sx(cx + sxo - 1f), sy(e.y + 5f + hop + 2f), sx(cx + sxo + 1f), sy(e.y + 5f + hop), fill)
                }
            }
            Motion.Spout.FLAME -> {
                flameDrawn = true
                val x0 = Motion.spoutFlameX(e)
                val w = Config.SPOUT_W
                val top = e.y + Config.SPOUT_HEIGHT
                val wob = if (still) 0f else sin(g.tick * 0.9f + e.x) * 0.8f
                // Outer red, orange, then a white-hot core; a rounded tip at the top.
                fill.color = Color.rgb(224, 64, 28)
                c.drawRect(sx(x0 - wob), sy(top), sx(x0 + w + wob), sy(e.y), fill)
                fill.color = Color.rgb(255, 140, 30)
                c.drawRect(sx(x0 + 2f + wob), sy(top - 3f), sx(x0 + w - 2f - wob), sy(e.y), fill)
                fill.color = Color.rgb(255, 230, 110)
                c.drawRect(sx(x0 + 3.5f), sy(top - 12f + wob * 2), sx(x0 + w - 3.5f), sy(e.y), fill)
                fill.color = Color.argb(70, 255, 150, 50)
                c.drawRect(sx(x0 - 3f), sy(top + 3f), sx(x0 + w + 3f), sy(e.y), fill)
            }
        }
    }

    /** A phoenix fireball: flying, a ball of fire; landed, burning flames that flicker (3 Hz at most) unless [still]. */
    fun fireball(c: Canvas, g: Game, s: EnemyShot, still: Boolean) {
        if (s.burning) {
            val frame = if (Flashes.firstFrame(g.tick, still)) "burn1" else "burn2"
            val rows = VolcanoSprites.BURN_1
            sprite(c, indexOf(frame), s.x, s.y, s.size, s.size * rows.size / rows[0].length)
        } else if (!s.falling) {
            // The flat shot at head height: a streak of flame, its head on its box, its tail behind.
            val rows = VolcanoSprites.STREAK
            val h = s.size * 0.8f
            sprite(c, indexOf("streak"), s.x - 1f, s.y + (s.size - h) / 2, h * rows[0].length / rows.size, h)
        } else {
            sprite(c, indexOf("fireball"), s.x, s.y, s.size, s.size)
        }
    }
}
