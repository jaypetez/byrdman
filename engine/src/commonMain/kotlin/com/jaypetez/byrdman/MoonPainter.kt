package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.Path
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.art.BossLooks
import com.jaypetez.byrdman.art.MoonSprites
import com.jaypetez.byrdman.core.Box
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EnemyShot
import com.jaypetez.byrdman.core.Entity
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Motion
import kotlin.math.round
import kotlin.math.sin

/**
 * Draws the Moon (batch 38) for [GameRenderer]: rovers, fuel cans, meteors with the shadow that
 * grows under each as it falls, moon crystals (its spikes), the jet burst under the bird, and the
 * giant UFO with its tells, tractor beam, probes and ray. Looks only: it reads the game and never
 * changes it, and nothing here allocates per frame.
 *
 * Nothing flickers: a meteor's shadow grows smoothly over its whole fall, the beam's ring and the
 * UFO's glows come on once and stay on for their whole tell, and the saucer's rim lights step round
 * once every 20 ticks (3 Hz is a flash a third of a second long; these are two-thirds). With reduced
 * motion the lights hold still and the fuel cans and probes don't bob.
 *
 * Screen mapping as the renderer's: world x → `(x - left) * scale`, world y → `height - (y + lift) * scale`.
 */
class MoonPainter {
    /** Every [MoonSprites] picture as a bitmap, by its index in [names] (made once). */
    val names: List<String> = MoonSprites.ALL.keys.toList()
    private val index: Map<String, Int> = names.withIndex().associate { (i, n) -> n to i }
    val bitmaps: Array<Bitmap> = Array(names.size) { i ->
        val rows = MoonSprites.ALL.getValue(names[i])
        Bitmap.createBitmap(MoonSprites.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    private val flags = BooleanArray(names.size)

    fun indexOf(name: String): Int = index.getValue(name)

    /** Tests: the Moon pictures drawn in the last frame, by name. */
    val drawn: Set<String> get() = names.filterIndexed { i, _ -> flags[i] }.toSet()

    /** Tests: the last frame drew a meteor's shadow, an impact, a beam's ring, a beam, the jet. */
    @Volatile var shadowDrawn = false
        private set
    @Volatile var impactDrawn = false
        private set
    @Volatile var ringDrawn = false
        private set
    @Volatile var beamDrawn = false
        private set
    @Volatile var jetDrawn = false
        private set

    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dst = RectF()
    private val oval = RectF()
    private val path = Path()

    private val rover1 = indexOf("rover1")
    private val rover2 = indexOf("rover2")
    private val fuel = indexOf("fuel")
    private val meteor = indexOf("meteor")
    private val crystal = indexOf("crystal")
    private val crystalDown = indexOf("crystalDown")
    private val ufo1 = indexOf("ufo1")
    private val ufo2 = indexOf("ufo2")
    private val ufoHatch = indexOf("ufoHatch")
    private val ufoEye = indexOf("ufoEye")
    private val probe = indexOf("probe")
    private val ray = indexOf("ray")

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
        shadowDrawn = false
        impactDrawn = false
        ringDrawn = false
        beamDrawn = false
        jetDrawn = false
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

    /** Moon crystals on the dust (a spike tile on the Moon). */
    fun crystal(c: Canvas, col: Int, row: Int) = sprite(c, crystal, col * Config.TILE, row * Config.TILE, Config.TILE, Config.TILE)

    /** Crystals hanging from a rock roof (a ceiling spike on the Moon). */
    fun crystalDown(c: Canvas, col: Int, row: Int) = sprite(c, crystalDown, col * Config.TILE, row * Config.TILE, Config.TILE, Config.TILE)

    /** A rover over its box, facing the way it drives, its wheels turning while it moves. */
    fun rover(c: Canvas, g: Game, e: Entity) {
        // Its box ([Motion.enemyBox]) worked out here: asking the game for it would build a Box every frame (#299).
        val x = Motion.roverX(e, g.hazardTick)
        val moving = Motion.roverX(e, g.hazardTick + 1) != x
        val frame = if (moving && (g.tick / 8) % 2 == 1) rover2 else rover1
        // Its art faces left; it is mirrored while it drives right.
        sprite(c, frame, x, e.y, Config.ROVER_W, Config.ROVER_H, flipX = Motion.roverFacing(e, g.hazardTick) > 0)
    }

    /** A fuel can in its cell, bobbing gently unless [still]. */
    fun fuel(c: Canvas, g: Game, e: Entity, still: Boolean) {
        val bob = if (still) 0f else sin((g.tick + e.id * 13) * (2 * kotlin.math.PI / 120.0)).toFloat() * 1.2f
        val s = Config.PICKUP_SIZE
        sprite(c, fuel, e.x + (Config.TILE - s) / 2, e.y + (Config.TILE - s) / 2 + bob, s, s)
    }

    /**
     * A meteor spot: quiet, nothing but a faint scorch on the dust; falling, its shadow growing on
     * the ground under it (wider and darker the nearer it is) while the rock comes down from the top
     * of the sky; hitting, a burst of dust and rock the size of what hurts.
     */
    fun meteor(c: Canvas, g: Game, e: Entity) {
        val cx = e.x + Config.TILE / 2
        val ground = e.y
        when (Motion.meteorState(e, g.hazardTick)) {
            Motion.Meteor.QUIET -> {
                fill.color = Color.argb(70, 40, 36, 48)
                oval.set(sx(cx - 6f), sy(ground + 1.5f), sx(cx + 6f), sy(ground - 1f))
                c.drawOval(oval, fill)
            }
            Motion.Meteor.FALLING -> {
                val f = Motion.meteorFall(e, g.hazardTick)
                shadowDrawn = true
                // The warning: a dark shadow, growing steadily (never blinking), with a pale ring round it.
                val r = 3f + 7f * f
                fill.color = Color.argb((90 + 120 * f).toInt(), 20, 14, 30)
                oval.set(sx(cx - r), sy(ground + r * 0.35f), sx(cx + r), sy(ground - r * 0.2f))
                c.drawOval(oval, fill)
                stroke.color = Color.argb(200, 255, 214, 140)
                stroke.strokeWidth = 0.9f * scale
                c.drawOval(oval, stroke)
                // The rock, from above the top of the view down to the ground, with a short glowing tail.
                val top = Config.VIEW_ROWS * Config.TILE + 10f
                val y = top + (ground - top) * f * f
                stroke.color = Color.argb(150, 255, 170, 80)
                stroke.strokeWidth = 3f * scale
                c.drawLine(sx(cx + 6f), sy(y + 22f), sx(cx), sy(y + 8f), stroke)
                sprite(c, meteor, cx - 7f, y, 14f, 14f)
            }
            Motion.Meteor.IMPACT -> {
                impactDrawn = true
                // Exactly the impact's box: a column of dust and fire from the ground, outlined dark.
                val x = Motion.meteorX(e)
                fill.color = Color.rgb(24, 20, 40)
                c.drawRect(sx(x - 1f), sy(ground + Config.METEOR_HEIGHT + 1f), sx(x + Config.METEOR_W + 1f), sy(ground), fill)
                fill.color = Color.rgb(255, 140, 50)
                c.drawRect(sx(x), sy(ground + Config.METEOR_HEIGHT), sx(x + Config.METEOR_W), sy(ground), fill)
                fill.color = Color.rgb(255, 236, 170)
                c.drawRect(sx(x + 3f), sy(ground + Config.METEOR_HEIGHT * 0.7f), sx(x + Config.METEOR_W - 3f), sy(ground), fill)
            }
        }
    }

    /** The jet burst of a fuel can: a short white-hot flame under his feet at world ([cx], [feet]), still. */
    fun jet(c: Canvas, cx: Float, feet: Float) {
        jetDrawn = true
        path.rewind()
        path.moveTo(sx(cx - 4f), sy(feet))
        path.lineTo(sx(cx), sy(feet - 10f))
        path.lineTo(sx(cx + 4f), sy(feet))
        path.close()
        fill.color = Color.rgb(140, 240, 160)
        c.drawPath(path, fill)
        path.rewind()
        path.moveTo(sx(cx - 2f), sy(feet))
        path.lineTo(sx(cx), sy(feet - 6f))
        path.lineTo(sx(cx + 2f), sy(feet))
        path.close()
        fill.color = Color.rgb(240, 255, 240)
        c.drawPath(path, fill)
    }

    /**
     * The giant UFO in its box: its hatch glowing before it drops a probe, its eye glowing red before
     * a ray (its tells), and otherwise its rim lights stepping round slowly (still with reduced motion).
     * [fightTick] is its fight's tick, or -1 when it is not being fought (a plain Int: a nullable one
     * would box every frame past tick 127, #299).
     */
    fun ufo(c: Canvas, g: Game, box: com.jaypetez.byrdman.core.MutableBox, fightTick: Int, still: Boolean, alpha: Int = 255) {
        val p = Motion.UFO
        val frame = when {
            Motion.ufoTell(p, fightTick, Motion.BossShot.RAY) -> ufoEye
            Motion.ufoTell(p, fightTick, Motion.BossShot.PROBE) -> ufoHatch
            !still && (g.tick / 20) % 2 == 1 -> ufo2
            else -> ufo1
        }
        pixel.alpha = alpha
        // Drawn bigger than its box (batch 15, #224), round the same box: see [BossLooks].
        val look = BossLooks.of(EntityKind.UFO)
        sprite(c, frame, look.left(box), look.bottom(box), look.width, look.height)
        pixel.alpha = 255
    }

    /** A UFO shot: its tractor beam (a ring of light on the ground, then the beam), a probe, or the ray. */
    fun ufoShot(c: Canvas, s: EnemyShot) {
        when {
            s.beam -> beam(c, s)
            s.size == Config.PROBE_SIZE -> sprite(c, probe, s.x, s.y, s.size, s.size)
            else -> sprite(c, ray, s.x, s.y, s.size, s.size)
        }
    }

    /**
     * The tractor beam: while it is marked (its tell), a ring of pale light on the ground the beam's
     * width; while it beams, a column of light from the top of the sky down to that ring, see-through
     * so everything in it reads, with chevrons drawn pointing back the way it drags you.
     */
    private fun beam(c: Canvas, s: EnemyShot) {
        val x0 = s.x
        val x1 = s.x + s.size
        val ground = maxOf(s.y, 0f)
        ringDrawn = true
        stroke.color = Color.argb(230, 190, 255, 210)
        stroke.strokeWidth = 1.4f * scale
        oval.set(sx(x0), sy(ground + 4f), sx(x1), sy(ground - 2f))
        c.drawOval(oval, stroke)
        if (Motion.beamPhase(s) != Motion.Beam.ON) return
        beamDrawn = true
        fill.color = Color.argb(70, 170, 255, 200)
        c.drawRect(sx(x0), sy(Config.VIEW_ROWS * Config.TILE), sx(x1), sy(ground), fill)
        stroke.color = Color.argb(150, 220, 255, 230)
        stroke.strokeWidth = 1f * scale
        // Chevrons pointing back (left), the way it drags you.
        var y = ground + 12f
        while (y < ground + 5 * Config.TILE) {
            val mx = (x0 + x1) / 2
            c.drawLine(sx(mx + 4f), sy(y + 4f), sx(mx - 2f), sy(y), stroke)
            c.drawLine(sx(mx - 2f), sy(y), sx(mx + 4f), sy(y - 4f), stroke)
            y += 22f
        }
    }
}
