package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.art.NightSprites
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EnemyShot
import com.jaypetez.byrdman.core.Entity
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Motion
import kotlin.math.round
import kotlin.math.sin

/**
 * Draws the night city (batch 26) for [GameRenderer]: slate-and-brick rooftops, chimneys and their
 * smoke, street lamps, the drifting neon signs and the bat's sonic rings. Looks only: it reads the
 * game and never changes it. The pigeons and the bat are drawn by the renderer from [bitmaps] (they
 * get its after-dark rim). Nothing here allocates per frame. Nothing flickers: a sign's glow
 * breathes slowly (a two-second swell, never a strobe), and with reduced motion it, the smoke and
 * the rings hold still.
 *
 * Screen mapping as the renderer's: world x → `(x - left) * scale`, world y → `height - (y + lift) * scale`.
 */
class NightPainter {
    /** Every [NightSprites] picture as a bitmap, by its index in [names] (made once). */
    val names: List<String> = NightSprites.ALL.keys.toList()
    private val index: Map<String, Int> = names.withIndex().associate { (i, n) -> n to i }
    val bitmaps: Array<Bitmap> = Array(names.size) { i ->
        val rows = NightSprites.ALL.getValue(names[i])
        Bitmap.createBitmap(NightSprites.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    /** Which pictures the last frame drew, by index (a flag each: nothing allocated per frame). */
    private val flags = BooleanArray(names.size)

    fun indexOf(name: String): Int = index.getValue(name)

    /** Marks picture [i] drawn this frame (the renderer calls it for the pigeons and the bat). */
    fun mark(i: Int) {
        flags[i] = true
    }

    /** Tests: the night pictures drawn in the last frame, by name. */
    val drawn: Set<String> get() = names.filterIndexed { i, _ -> flags[i] }.toSet()

    /** Tests: the last frame drew chimney wisps (the tell), a puff of soot, a neon sign, a sonic ring. */
    @Volatile var wispsDrawn = false
        private set
    @Volatile var puffDrawn = false
        private set
    @Volatile var neonDrawn = false
        private set
    @Volatile var ringDrawn = false
        private set
    /** Tests: the glow strength of the last neon sign drawn (0..255): constant with reduced motion. */
    @Volatile var neonGlow = 0
        private set

    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dst = RectF()
    private val oval = RectF()

    private val brick1 = indexOf("brick1")
    private val brick2 = indexOf("brick2")
    private val roofSingle = indexOf("roofSingle")
    private val roofLeft = indexOf("roofLeft")
    private val roofMiddle = indexOf("roofMiddle")
    private val roofRight = indexOf("roofRight")
    private val chimneyTop = indexOf("chimneyTop")
    private val chimneyBody = indexOf("chimney")
    private val lamp = indexOf("lamp")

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
        wispsDrawn = false
        puffDrawn = false
        neonDrawn = false
        ringDrawn = false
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
     * A solid tile of the night city: a slate-topped roof where nothing solid is above it (with an
     * outlined end at a drop), brick below. Through [paint] (the time of day's gentle tint).
     */
    fun roof(c: Canvas, col: Int, row: Int, above: Boolean, leftSolid: Boolean, rightSolid: Boolean, paint: Paint) {
        val t = Config.TILE
        val i = when {
            above -> if (floorMod(col * 7 + row * 3, 5) == 0) brick2 else brick1
            leftSolid && rightSolid -> roofMiddle
            rightSolid -> roofLeft
            leftSolid -> roofRight
            else -> roofSingle
        }
        sprite(c, i, col * t, row * t, t, t, paint)
    }

    /** A chimney tile: its capped top where no chimney is above it, plain brick stack below. */
    fun chimney(c: Canvas, col: Int, row: Int, top: Boolean, paint: Paint) {
        val t = Config.TILE
        sprite(c, if (top) chimneyTop else chimneyBody, col * t, row * t, t, t, paint)
    }

    /** A street lamp on its cell (two tiles tall), with a soft warm halo round its head. */
    fun lamp(c: Canvas, e: Entity) {
        val t = Config.TILE
        val rows = NightSprites.LAMP
        val w = rows[0].length.toFloat()
        val h = rows.size.toFloat()
        fill.color = Color.argb(46, 255, 214, 130)
        c.drawCircle(sx(e.x + t / 2), sy(e.y + h - 3f), 9f * scale, fill)
        sprite(c, lamp, e.x + (t - w) / 2, e.y, w, h)
    }

    /**
     * A neon sign: a dark panel hanging under its top edge (where you stand), outlined in a glowing
     * tube, pink or cyan by which sign it is, with a few lit strokes for its lettering. Its glow
     * swells slowly unless [still]; it never flickers.
     */
    fun neon(c: Canvas, g: Game, e: Entity, still: Boolean) {
        // Its box, without allocating one: left, right and top.
        val bx = Motion.platformX(e, g.hazardTick)
        val bRight = bx + e.width
        val pink = e.id % 2 == 0
        val r = if (pink) 255 else 96
        val gr = if (pink) 96 else 232
        val bl = if (pink) 204 else 255
        val glow = if (still) 230 else (230 + 25 * sin(g.tick * (2 * kotlin.math.PI / 120.0)).toFloat()).toInt()
        neonGlow = glow
        val top = Motion.platformY(e, g.hazardTick) + Config.PLATFORM_THICKNESS
        val bottom = top - NEON_PANEL
        // A soft halo, then the panel, then the tube and the letters.
        fill.color = Color.argb(glow / 5, r, gr, bl)
        c.drawRect(sx(bx - 3f), sy(top + 3f), sx(bRight + 3f), sy(bottom - 3f), fill)
        fill.color = Color.rgb(30, 24, 48)
        c.drawRect(sx(bx), sy(top), sx(bRight), sy(bottom), fill)
        stroke.color = Color.argb(glow, r, gr, bl)
        stroke.strokeWidth = 1.4f * scale
        c.drawRect(sx(bx + 0.7f), sy(top - 0.7f), sx(bRight - 0.7f), sy(bottom + 0.7f), stroke)
        // The top edge, the one you land on, brightest of all.
        stroke.color = Color.argb(255, 255, 250, 255)
        stroke.strokeWidth = 1f * scale
        c.drawLine(sx(bx + 1f), sy(top - 0.5f), sx(bRight - 1f), sy(top - 0.5f), stroke)
        stroke.color = Color.argb(glow, r, gr, bl)
        stroke.strokeWidth = 1.2f * scale
        var x = bx + 5f
        var k = 0
        while (x < bRight - 6f) {
            val tall = if ((k + e.id) % 3 == 0) 6f else 4f
            c.drawLine(sx(x), sy(bottom + 3f), sx(x), sy(bottom + 3f + tall), stroke)
            if (k % 2 == 0) c.drawLine(sx(x), sy(bottom + 3f + tall), sx(x + 2.5f), sy(bottom + 3f + tall), stroke)
            x += 5f
            k++
        }
        neonDrawn = true
    }

    /**
     * Chimney smoke: nothing while quiet; while it wisps (the tell) a few thin pale curls rising a
     * little from the chimney's top, growing as the puff nears but never a third of its height;
     * while it puffs, a dark cloud of soot exactly where it hurts ([Config.SMOKE_HEIGHT] tall,
     * [Config.SMOKE_W] wide) with a few embers in it. It billows unless [still].
     */
    fun smoke(c: Canvas, g: Game, e: Entity, still: Boolean) {
        val t = Config.TILE
        val cx = e.x + t / 2
        val beat = Motion.smokeBeat(e, g.hazardTick)
        when (Motion.smokeState(e, g.hazardTick)) {
            Motion.Spout.QUIET -> Unit
            Motion.Spout.SPUTTER -> {
                wispsDrawn = true
                val quiet = Config.SMOKE_PERIOD - Config.SMOKE_WARN_TICKS - Config.SMOKE_PUFF_TICKS
                val k = (beat - quiet + 1).toFloat() / Config.SMOKE_WARN_TICKS
                stroke.color = Color.argb(170, 214, 214, 226)
                stroke.strokeWidth = 1.1f * scale
                for (i in 0 until 3) {
                    val rise = if (still) (3f + i * 3f) * k else ((beat * 0.5f + i * 4f) % 10f) * k
                    val sway = if (still) 0f else sin(beat * 0.25f + i) * 1.5f
                    val y = e.y + 2f + rise
                    c.drawLine(sx(cx - 2f + i * 2f + sway), sy(y), sx(cx - 1f + i * 2f + sway), sy(y + 2.5f), stroke)
                }
            }
            Motion.Spout.FLAME -> {
                puffDrawn = true
                val x0 = Motion.smokeX(e)
                val w = Config.SMOKE_W
                val h = Config.SMOKE_HEIGHT
                val wob = if (still) 0f else sin(g.tick * 0.2f + e.x) * 0.8f
                // Soot billows: dark round puffs stacked up the column, a paler rim on each.
                val rr = w / 2
                var y = e.y + rr
                var i = 0
                while (y < e.y + h - rr + 0.1f) {
                    val dx = if (i % 2 == 0) wob else -wob
                    fill.color = Color.rgb(84, 80, 92)
                    c.drawCircle(sx(x0 + rr + dx), sy(y), rr * scale, fill)
                    fill.color = Color.rgb(56, 52, 62)
                    c.drawCircle(sx(x0 + rr + dx + 1f), sy(y - 1f), (rr - 2f) * scale, fill)
                    y += 5f
                    i++
                }
                // Embers in it: it is hot.
                fill.color = Color.rgb(255, 150, 70)
                for (k in 0 until 3) {
                    val ey = e.y + 6f + k * 11f + if (still) 0f else (g.tick + k * 7) % 6 * 0.6f
                    c.drawRect(sx(x0 + 3f + k * 3f), sy(ey + 1.5f), sx(x0 + 4.5f + k * 3f), sy(ey), fill)
                }
            }
        }
    }

    /**
     * A sonic ring flying at you: two pale violet rings, one inside the other, its outer one on the
     * edge of its box (where it hurts), throbbing a little unless [still]. A round thing of its own
     * colour: nothing else in the night city is drawn like it.
     */
    fun ring(c: Canvas, g: Game, s: EnemyShot, still: Boolean) {
        ringDrawn = true
        val cx = s.x + s.size / 2
        val cy = s.y + s.size / 2
        val throb = if (still) 0f else sin(g.tick * 0.5f) * 0.6f
        fill.color = Color.argb(60, 220, 180, 255)
        c.drawCircle(sx(cx), sy(cy), s.size / 2 * scale, fill)
        stroke.color = Color.rgb(226, 196, 255)
        stroke.strokeWidth = 1.6f * scale
        c.drawCircle(sx(cx), sy(cy), (s.size / 2 - 0.8f) * scale, stroke)
        stroke.color = Color.rgb(170, 120, 230)
        stroke.strokeWidth = 1.2f * scale
        c.drawCircle(sx(cx), sy(cy), (s.size / 2 - 3.5f + throb) * scale, stroke)
        // A trail of arcs behind it (to the right: it flies left).
        stroke.color = Color.argb(140, 226, 196, 255)
        oval.set(sx(cx - s.size / 2 + 3f), sy(cy + s.size / 2), sx(cx + s.size / 2 + 3f), sy(cy - s.size / 2))
        c.drawArc(oval, -50f, 100f, false, stroke)
    }

    companion object {
        /** How far a neon sign's panel hangs under its top edge (world units). */
        const val NEON_PANEL = 12f
    }
}
