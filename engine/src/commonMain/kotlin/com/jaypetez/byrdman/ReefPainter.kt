package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.Path
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.art.BossLooks
import com.jaypetez.byrdman.art.ReefSprites
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EnemyShot
import com.jaypetez.byrdman.core.Entity
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.SectionKind
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.core.TimeOfDay
import kotlin.math.round
import kotlin.math.sin

/**
 * Draws the coral reef (batch 37) for [GameRenderer]: the water of its swim sections (laid over
 * the scenery, behind the tiles and everything you meet, so nothing in the water loses contrast),
 * its surface, the cues at each water edge, light rays through it, currents, air bubbles,
 * jellyfish, pufferfish, coral, sea urchins and the giant crab with its snaps, bubbles and coral
 * chunks. Looks only: it reads the game and never changes it, and nothing here allocates per frame.
 *
 * Nothing flickers: the surface rolls, the rays sway and the bubbles rise slowly (a sway takes
 * seconds), and with reduced motion all of them hold still.
 *
 * Screen mapping as the renderer's: world x → `(x - left) * scale`, world y → `height - (y + lift) * scale`.
 */
class ReefPainter {
    /** Every [ReefSprites] picture as a bitmap, by its index in [names] (made once). */
    val names: List<String> = ReefSprites.ALL.keys.toList()
    private val index: Map<String, Int> = names.withIndex().associate { (i, n) -> n to i }
    val bitmaps: Array<Bitmap> = Array(names.size) { i ->
        val rows = ReefSprites.ALL.getValue(names[i])
        Bitmap.createBitmap(ReefSprites.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    private val flags = BooleanArray(names.size)

    fun indexOf(name: String): Int = index.getValue(name)

    /** Tests: the reef pictures drawn in the last frame, by name. */
    val drawn: Set<String> get() = names.filterIndexed { i, _ -> flags[i] }.toSet()

    /** Tests: the last frame drew water, its surface, a water edge's cue, light rays, a current. */
    @Volatile var waterDrawn = false
        private set
    @Volatile var edgeDrawn = false
        private set
    @Volatile var raysDrawn = false
        private set
    @Volatile var currentDrawn = false
        private set
    /** Tests: the water colour of the last frame (ARGB, before its alpha), and how far the surface rolled (world units). */
    @Volatile var waterColor = 0
        private set
    @Volatile var surfaceRoll = 0f
        private set

    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dst = RectF()
    private val path = Path()

    private val jelly1 = indexOf("jelly1")
    private val jelly2 = indexOf("jelly2")
    private val pufferCalm = indexOf("pufferCalm")
    private val pufferSwell = indexOf("pufferSwell")
    private val pufferBig = indexOf("pufferBig")
    private val crab1 = indexOf("crab1")
    private val crab2 = indexOf("crab2")
    private val crabLow = indexOf("crabLow")
    private val crabHigh = indexOf("crabHigh")
    private val coralHead = indexOf("coralHead")
    private val urchin = indexOf("urchin")
    private val coralChunk = indexOf("coralChunk")
    private val airBubble = indexOf("airBubble")
    private val crabBubble = indexOf("crabBubble")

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
        waterDrawn = false
        edgeDrawn = false
        raysDrawn = false
        currentDrawn = false
    }

    private fun sx(x: Float) = (x - left) * scale
    private fun sy(y: Float) = height - (y + lift) * scale

    /** Picture [i], its bottom-left at world ([x], [y]), [w] x [h] world units. */
    fun sprite(c: Canvas, i: Int, x: Float, y: Float, w: Float, h: Float, flipX: Boolean = false) {
        flags[i] = true
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        if (flipX) {
            c.save()
            c.scale(-1f, 1f, dst.centerX(), dst.centerY())
            c.drawBitmap(bitmaps[i], null, dst, pixel)
            c.restore()
        } else {
            c.drawBitmap(bitmaps[i], null, dst, pixel)
        }
    }

    /**
     * The water of every swim section on screen (screen [w] wide), at [time]'s colour: a deep blue
     * laid over the scenery from the bottom of the level up to [Config.WATER_SURFACE], light rays
     * slanting down from the surface, a rolling surface line, and at each edge of the water a
     * bright border with a column of small bubbles rising up it (the cue that the water starts or
     * ends there). Drawn behind the tiles.
     */
    fun water(c: Canvas, g: Game, w: Float, time: TimeOfDay, still: Boolean) {
        val viewL = left
        val viewR = left + w / scale
        val color = ReefSprites.water(time)
        waterColor = color
        val night = time == TimeOfDay.NIGHT || time == TimeOfDay.MIDNIGHT || time == TimeOfDay.STOPPED
        val tick = if (still) 0 else g.tick
        val sections = g.level.sections
        for (i in sections.indices) {
            val s = sections[i]
            if (s.kind != SectionKind.WATER || s.to < viewL || s.from > viewR) continue
            waterDrawn = true
            val x0 = maxOf(s.from, viewL - 4f)
            val x1 = minOf(s.to, viewR + 4f)
            val top = Config.WATER_SURFACE
            fill.color = (ReefSprites.WATER_ALPHA shl 24) or (color and 0xFFFFFF)
            c.drawRect(sx(x0), sy(top), sx(x1), height, fill)
            // Light rays: pale slanted beams from the surface, fixed to the water, swaying slowly.
            raysDrawn = true
            fill.color = Color.argb(if (night) 16 else 30, 255, 255, 236)
            val sway = if (still) 0f else sin(tick * (2 * kotlin.math.PI / 480.0)).toFloat() * 6f
            var rx = (kotlin.math.floor((x0 / RAY_GAP).toDouble()) * RAY_GAP).toFloat()
            while (rx < x1) {
                path.rewind()
                val b = rx + sway
                // Every corner kept inside the water, so no beam ever shows outside it (a beam
                // ending before the water starts closes to nothing).
                fun inside(x: Float) = x.coerceIn(x0, x1)
                path.moveTo(sx(inside(b)), sy(top))
                path.lineTo(sx(inside(b + RAY_W)), sy(top))
                path.lineTo(sx(inside(b + RAY_W + RAY_SLANT)), sy(2 * Config.TILE))
                path.lineTo(sx(inside(b + RAY_SLANT)), sy(2 * Config.TILE))
                path.close()
                c.drawPath(path, fill)
                rx += RAY_GAP
            }
            // The surface: a pale band and a rolling bright line on it.
            fill.color = Color.argb(70, 220, 246, 255)
            c.drawRect(sx(x0), sy(top), sx(x1), sy(top - 3f), fill)
            stroke.color = Color.argb(220, 236, 250, 255)
            stroke.strokeWidth = 1.2f * scale
            val roll = if (still) 0f else (tick % 240) / 240f * SURFACE_WAVE
            surfaceRoll = roll
            var x = kotlin.math.floor(((x0 - roll) / SURFACE_WAVE).toDouble()).toFloat() * SURFACE_WAVE + roll
            while (x < x1) {
                val a = maxOf(x, x0)
                val m = minOf(x + SURFACE_WAVE / 2, x1)
                val e = minOf(x + SURFACE_WAVE, x1)
                if (m > a) c.drawLine(sx(a), sy(top + 0.8f), sx(m), sy(top - 0.8f), stroke)
                if (e > m) c.drawLine(sx(m), sy(top - 0.8f), sx(e), sy(top + 0.8f), stroke)
                x += SURFACE_WAVE
            }
            // The edges, where the water starts and ends (two calls, not a loop over a fresh array a frame).
            edge(c, s.from, viewL, viewR, tick)
            edge(c, s.to, viewL, viewR, tick)
        }
    }

    /** One edge of the water at world [x], if it is near the view: a bright border with small bubbles rising up it. */
    private fun edge(c: Canvas, x: Float, viewL: Float, viewR: Float, tick: Int) {
        if (x < viewL - 8f || x > viewR + 8f) return
        edgeDrawn = true
        val top = Config.WATER_SURFACE
        stroke.color = Color.argb(200, 220, 248, 255)
        stroke.strokeWidth = 1.5f * scale
        c.drawLine(sx(x), sy(top), sx(x), sy(2 * Config.TILE), stroke)
        stroke.strokeWidth = 0.8f * scale
        for (k in 0 until EDGE_BUBBLES) {
            val span = top - 2 * Config.TILE
            val y = 2 * Config.TILE + ((k * span / EDGE_BUBBLES) + tick * 0.4f) % span
            val dx = if (k % 2 == 0) 2.5f else -2.5f
            c.drawCircle(sx(x + dx), sy(y), (1.2f + (k % 3) * 0.5f) * scale, stroke)
        }
    }

    /** A current tile: two faint chevrons pointing the way it flows, drifting that way slowly unless [still]. */
    fun current(c: Canvas, g: Game, tile: Tile, col: Int, row: Int, still: Boolean) {
        currentDrawn = true
        val t = Config.TILE
        val dir = if (tile == Tile.CURRENT_FORWARD) 1f else -1f
        val shift = if (still) 0f else ((g.tick * 0.5f + row * 5f) % t) * dir
        stroke.color = Color.argb(110, 236, 250, 255)
        stroke.strokeWidth = 0.9f * scale
        for (k in 0..1) {
            var x = col * t + 4f + k * 9f + shift
            if (x < col * t) x += t
            if (x > (col + 1) * t) x -= t
            val y = row * t + 9f + if ((col + row + k) % 2 == 0) 3f else -3f
            c.drawLine(sx(x - 2f * dir), sy(y + 2f), sx(x), sy(y), stroke)
            c.drawLine(sx(x), sy(y), sx(x - 2f * dir), sy(y - 2f), stroke)
        }
    }

    /** Coral on the sand (a spike tile in the reef). */
    fun coral(c: Canvas, col: Int, row: Int) = sprite(c, coralHead, col * Config.TILE, row * Config.TILE, Config.TILE, Config.TILE)

    /** A sea urchin under a ledge (a ceiling spike in the reef). */
    fun urchin(c: Canvas, col: Int, row: Int) = sprite(c, urchin, col * Config.TILE, row * Config.TILE, Config.TILE, Config.TILE)

    /** An air bubble in its cell, bobbing gently unless [still]. */
    fun airBubble(c: Canvas, g: Game, e: Entity, still: Boolean) {
        val bob = if (still) 0f else sin((g.tick + e.id * 17) * (2 * kotlin.math.PI / 150.0)).toFloat() * 1.5f
        val s = Config.PICKUP_SIZE
        sprite(c, airBubble, e.x + (Config.TILE - s) / 2, e.y + (Config.TILE - s) / 2 + bob, s, s)
    }

    /** A jellyfish over its box ([Motion.enemyBox]): its bell squeezed while it pulses up. */
    fun jelly(c: Canvas, g: Game, e: Entity) {
        // Its box worked out here: asking the game for it would build a Box every frame (#299).
        val x = e.x + (Config.TILE - Config.JELLY_W) / 2
        val y = e.y + (Config.TILE - Config.JELLY_H) / 2 + Motion.jellyLift(e, g.hazardTick)
        sprite(c, if (Motion.jellyPulsing(e, g.hazardTick)) jelly2 else jelly1, x, y, Config.JELLY_W, Config.JELLY_H)
    }

    /** A pufferfish: calm, a little bigger as it swells (the tell), and puffed up exactly its big box. */
    fun puffer(c: Canvas, g: Game, e: Entity) {
        val cx = e.x + Config.TILE / 2
        val cy = Motion.pufferCenterY(e, g.hazardTick)
        when (Motion.pufferState(e, g.hazardTick)) {
            Motion.Puffer.CALM -> sprite(c, pufferCalm, cx - 7f, cy - 5f, 14f, 10f)
            Motion.Puffer.SWELL -> {
                // A wobble while it swells: a pixel side to side every few ticks (no flashing).
                val wob = if (((g.tick / 6) % 2) == 0) -0.5f else 0.5f
                sprite(c, pufferSwell, cx - 8f + wob, cy - 6f, 16f, 12f)
            }
            Motion.Puffer.PUFFED -> {
                val s = Config.PUFFER_BIG
                sprite(c, pufferBig, cx - s / 2, cy - s / 2, s, s)
            }
        }
    }

    /**
     * The giant crab in its box: legs stepping, and its big claw raised low or high before each snap
     * (its tell). [fightTick] is its fight's tick, or -1 when it is not being fought (a plain Int: a
     * nullable one would box every frame past tick 127, #299).
     */
    fun crab(c: Canvas, g: Game, e: Entity, box: com.jaypetez.byrdman.core.MutableBox, fightTick: Int, alpha: Int = 255) {
        val p = Motion.CRAB
        val frame = when {
            Motion.clawRaised(p, fightTick, Motion.BossShot.CLAW_HIGH) -> crabHigh
            Motion.clawRaised(p, fightTick, Motion.BossShot.CLAW_LOW) -> crabLow
            (g.tick / 10) % 2 == 0 -> crab1
            else -> crab2
        }
        pixel.alpha = alpha
        // Drawn bigger than its box (batch 15, #224), round the same box: see [BossLooks].
        val look = BossLooks.of(EntityKind.CRAB)
        sprite(c, frame, look.left(box), look.bottom(box), look.width, look.height)
        pixel.alpha = 255
    }

    /** A crab's shot: a coral chunk (tossed or lying on the sand), a bubble, or a claw snap (a white crescent). */
    fun crabShot(c: Canvas, s: EnemyShot, still: Boolean, tick: Int) {
        when {
            s.size == Config.CORAL_SIZE -> sprite(c, coralChunk, s.x, s.y, s.size, s.size)
            s.size == Config.CRAB_BUBBLE_SIZE -> sprite(c, crabBubble, s.x, s.y, s.size, s.size)
            else -> {
                // A snap: a crescent of churned water, outlined dark so it reads in any light.
                val cx = s.x + s.size / 2
                val cy = s.y + s.size / 2
                val r = s.size / 2
                fill.color = Color.rgb(20, 32, 58)
                c.drawCircle(sx(cx), sy(cy), r * scale, fill)
                fill.color = Color.rgb(250, 252, 255)
                c.drawCircle(sx(cx), sy(cy), (r - 1.2f) * scale, fill)
                fill.color = Color.rgb(20, 32, 58)
                val bite = if (still) 0f else sin(tick * 0.3f) * 0.4f
                c.drawCircle(sx(cx + r * 0.55f), sy(cy), (r * 0.7f + bite) * scale, fill)
            }
        }
    }

    companion object {
        /** Light rays: one every this many world units, this wide, slanting this far along the run on the way down. */
        const val RAY_GAP = 110f
        const val RAY_W = 14f
        const val RAY_SLANT = 40f
        /** The surface's ripple: one wave this long, rolling one wave every 4 s. */
        const val SURFACE_WAVE = 24f
        /** Bubbles rising up each edge of the water. */
        const val EDGE_BUBBLES = 6
    }
}
