package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.art.Flashes
import com.jaypetez.byrdman.art.SkySprites
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EnemyShot
import com.jaypetez.byrdman.core.Entity
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Tile
import kotlin.math.round

/**
 * Draws the sky castle (batch 25) for [GameRenderer]: bouncy clouds, ramparts, lightning with its
 * warning glow and bolt, and the storm eagle's strikes and gust. Looks only: it reads the game and
 * never changes it. The eagle is drawn by the renderer from [bitmaps] (it gets its after-dark rim).
 *
 * No flashing: a warning fades in steadily (and with reduced motion holds one soft glow), a bolt is
 * drawn at one steady brightness for as long as it hurts, and nothing lights the whole screen.
 * Nothing here allocates per frame.
 *
 * Screen mapping as the renderer's: world x → `(x - left) * scale`, world y → `height - (y + lift) * scale`.
 */
class SkyPainter {
    /** Every [SkySprites] picture as a bitmap, by its index in [names] (made once). */
    val names: List<String> = SkySprites.ALL.keys.toList()
    private val index: Map<String, Int> = names.withIndex().associate { (i, n) -> n to i }
    val bitmaps: Array<Bitmap> = Array(names.size) { i ->
        val rows = SkySprites.ALL.getValue(names[i])
        Bitmap.createBitmap(SkySprites.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    /** Which pictures the last frame drew, by index (a flag each: nothing allocated per frame). */
    private val flags = BooleanArray(names.size)

    fun indexOf(name: String): Int = index.getValue(name)

    private val cloud = indexOf("cloud")
    private val rampartTop = indexOf("rampartTop")
    private val rampartWall = indexOf("rampartWall")
    private val rampartSlit = indexOf("rampartSlit")
    private val stormCloud = indexOf("stormCloud")
    private val crackle1 = indexOf("crackle1")
    private val crackle2 = indexOf("crackle2")
    private val gust = indexOf("gust")

    /** Marks picture [i] drawn this frame (the renderer calls it for the eagle). */
    fun mark(i: Int) {
        flags[i] = true
    }

    /** Tests: the sky pictures drawn in the last frame, by name. */
    val drawn: Set<String> get() = names.filterIndexed { i, _ -> flags[i] }.toSet()

    /** Tests: the last frame drew a lightning warning, a lightning bolt, a strike's mark, a strike's bolt. */
    @Volatile var warnDrawn = false
        private set
    @Volatile var boltDrawn = false
        private set
    @Volatile var markDrawn = false
        private set
    @Volatile var strikeBoltDrawn = false
        private set

    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val fill = Paint()
    private val stroke = Paint().apply { style = Paint.Style.STROKE }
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
        warnDrawn = false
        boltDrawn = false
        markDrawn = false
        strikeBoltDrawn = false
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
     * A bouncy cloud at [col], [row]: its top is the tile's top, where you land on it. Never tinted by
     * the time of day (like a hazard), so its candy pink reads against the sky at night too.
     */
    fun cloud(c: Canvas, col: Int, row: Int) {
        val t = Config.TILE
        val h = SkySprites.CLOUD.size.toFloat()
        sprite(c, cloud, col * t, (row + 1) * t - h, t, h)
    }

    /** A rampart at [col], [row]: crenellated where open air is above it, stone (now and then an arrow slit) below. */
    fun rampart(c: Canvas, g: Game, col: Int, row: Int, paint: Paint) {
        val t = Config.TILE
        val above = g.tileAt(col, row + 1)
        val i = when {
            !above.solid -> rampartTop
            floorMod(col * 7 + row * 3, 5) == 0 && g.tileAt(col, row - 1) == Tile.RAMPART -> rampartSlit
            else -> rampartWall
        }
        sprite(c, i, col * t, row * t, t, t, paint)
    }

    /** The steady zigzag of a bolt: x offsets (world units) at each step down, the same every frame. */
    private val zig = floatArrayOf(0f, 2.5f, -1.5f, 3f, -2f, 1.5f, -2.5f, 2f, -1f, 2.5f, -2f, 1f)

    /**
     * A bolt from world y [top] down to [bottom], centred on [cx] and [w] wide: a soft halo, then a
     * zigzag white-hot core edged yellow. Always the same brightness: no flicker.
     */
    private fun bolt(c: Canvas, cx: Float, bottom: Float, top: Float, w: Float) {
        fill.color = Color.argb(70, 255, 236, 120)
        c.drawRect(sx(cx - w / 2 - 2f), sy(top), sx(cx + w / 2 + 2f), sy(bottom), fill)
        val n = zig.size
        val step = (top - bottom) / n
        for (k in 0 until n) {
            val y0 = top - k * step
            val y1 = top - (k + 1) * step
            val x0 = cx + zig[k] * (w / 8f)
            val x1 = cx + zig[(k + 1) % n] * (w / 8f)
            stroke.color = Color.rgb(255, 224, 74)
            stroke.strokeWidth = w * 0.6f * scale
            c.drawLine(sx(x0), sy(y0), sx(x1), sy(y1), stroke)
            stroke.color = Color.rgb(255, 255, 200)
            stroke.strokeWidth = w * 0.25f * scale
            c.drawLine(sx(x0), sy(y0), sx(x1), sy(y1), stroke)
        }
    }

    /**
     * A lightning cloud: its storm cloud always, [Config.LIGHTNING_HEIGHT] over its cell; while it
     * warns, a soft yellow glow under the cloud and an outline of the bolt's column on the ground,
     * fading in steadily (one even glow if [still]); while it strikes, the bolt, exactly where it hurts.
     */
    fun lightning(c: Canvas, g: Game, e: Entity, still: Boolean) {
        val t = Config.TILE
        val cw = SkySprites.STORM_CLOUD[0].length.toFloat()
        val ch = SkySprites.STORM_CLOUD.size.toFloat()
        val base = e.y + Config.LIGHTNING_HEIGHT
        val cx = e.x + t / 2
        when (Motion.lightningState(e, g.hazardTick)) {
            Motion.Lightning.QUIET -> Unit
            Motion.Lightning.WARN -> {
                warnDrawn = true
                val quiet = Config.LIGHTNING_PERIOD - Config.LIGHTNING_WARN_TICKS - Config.LIGHTNING_STRIKE_TICKS
                val k = if (still) 0.7f else (Motion.lightningBeat(e, g.hazardTick) - quiet + 1).toFloat() / Config.LIGHTNING_WARN_TICKS
                val x0 = Motion.lightningBoltX(e)
                fill.color = Color.argb((30 + 60 * k).toInt(), 255, 236, 120)
                c.drawRect(sx(x0), sy(base), sx(x0 + Config.LIGHTNING_W), sy(e.y), fill)
                stroke.color = Color.argb((90 + 120 * k).toInt(), 255, 224, 74)
                stroke.strokeWidth = scale
                c.drawRect(sx(x0 - 2f), sy(base), sx(x0 + Config.LIGHTNING_W + 2f), sy(e.y), stroke)
                // The spot on the ground it will strike.
                dst.set(sx(x0 - 4f), sy(e.y + 3f), sx(x0 + Config.LIGHTNING_W + 4f), sy(e.y - 1f))
                c.drawOval(dst, stroke)
            }
            Motion.Lightning.STRIKE -> {
                boltDrawn = true
                bolt(c, cx, e.y, base + 2f, Config.LIGHTNING_W)
            }
        }
        sprite(c, stormCloud, cx - cw / 2, base, cw, ch)
    }

    /**
     * One of the storm eagle's strikes: while marked, a ring on the ground and a faint column over it
     * (fading in steadily, one even glow if [still]); its bolt from the top of the view; then the
     * crackle on the ground, its two frames swapping at 3 Hz at most (holding still if [still]).
     */
    fun strike(c: Canvas, g: Game, s: EnemyShot, still: Boolean) {
        val ground = maxOf(s.y, 0f)
        val cx = s.x + s.size / 2
        when (Motion.strikePhase(s)) {
            Motion.Strike.WARN -> {
                markDrawn = true
                val k = if (still) 0.7f else s.travelled / s.delay
                fill.color = Color.argb((20 + 40 * k).toInt(), 255, 236, 120)
                c.drawRect(sx(s.x), sy(Config.VIEW_ROWS * Config.TILE), sx(s.x + s.size), sy(ground), fill)
                stroke.color = Color.argb((110 + 120 * k).toInt(), 255, 224, 74)
                stroke.strokeWidth = 1.2f * scale
                dst.set(sx(s.x - 4f), sy(ground + 4f), sx(s.x + s.size + 4f), sy(ground - 2f))
                c.drawOval(dst, stroke)
            }
            Motion.Strike.BOLT -> {
                strikeBoltDrawn = true
                bolt(c, cx, ground, Config.VIEW_ROWS * Config.TILE, s.size * 0.75f)
            }
            Motion.Strike.CHARGED -> {
                val frame = if (Flashes.firstFrame(g.tick, still)) crackle1 else crackle2
                val rows = SkySprites.CRACKLE_1
                sprite(c, frame, s.x, s.y, s.size, s.size * rows.size / rows[0].length)
            }
            Motion.Strike.OVER -> Unit
        }
    }

    /** The eagle's gust at head height, its head on its box. */
    fun gust(c: Canvas, s: EnemyShot) {
        val rows = SkySprites.GUST
        val h = s.size * 0.9f
        sprite(c, gust, s.x - 1f, s.y + (s.size - h) / 2, h * rows[0].length / rows.size, h)
    }
}
