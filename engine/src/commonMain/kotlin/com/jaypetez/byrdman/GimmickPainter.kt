package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Matrix
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.PorterDuff
import com.jaypetez.byrdman.draw.PorterDuffXfermode
import com.jaypetez.byrdman.draw.RadialGradient
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.draw.Shader
import com.jaypetez.byrdman.art.FloodLook
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.SectionKind
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.ui.HudLayout
import kotlin.math.sin

/**
 * Draws the stage gimmicks (batch 22) for [GameRenderer]: ice and wind tiles, the rising flood,
 * the chasing wall and the darkness with the bird's lantern. Looks only: it reads the game and
 * never changes it. Kept apart from the renderer so the world looks (sky, weather) stay separate.
 *
 * Screen mapping: world x → `(x - left) * scale`, world y → `height - (y + lift) * scale`,
 * the same as the renderer's (camera and shake folded into [left] and [lift]).
 */
class GimmickPainter {
    /** The boss's box for its glow, filled in each frame (nothing allocated, #30). */
    private val bossScratch = com.jaypetez.byrdman.core.MutableBox()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dark = Paint()
    private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    private var scale = 1f
    private var left = 0f
    private var height = 0f
    private var lift = 0f
    private var width = 0f

    /** True when the last frame drew darkness, wind streaks, water or a chasing wall (tests). */
    @Volatile var darkDrawn = false
        private set
    @Volatile var windDrawn = false
        private set
    @Volatile var floodDrawn = false
        private set
    @Volatile var chaseDrawn = false
        private set

    /** Called by the renderer at the start of each game frame with its camera. */
    fun begin(scale: Float, left: Float, height: Float, lift: Float, width: Float) {
        this.scale = scale
        this.left = left
        this.height = height
        this.lift = lift
        this.width = width
        darkDrawn = false
        lampPools = 0
        windDrawn = false
        floodDrawn = false
        chaseDrawn = false
        hudPlateDrawn = false
    }

    private fun sx(x: Float) = (x - left) * scale
    private fun sy(y: Float) = height - (y + lift) * scale

    // ------------------------------------------------------------------ tiles

    /** Ice and wind tiles, at [col], [row]. Wind streaks drift with the wind, or stand still with [still]. */
    fun tile(c: Canvas, g: Game, tile: Tile, col: Int, row: Int, still: Boolean) {
        val t = Config.TILE
        val x = col * t
        val y = row * t
        when (tile) {
            Tile.ICE -> {
                // Pale blue ice with a bright rim on top and two glints.
                fill.color = Color.rgb(170, 220, 245)
                c.drawRect(sx(x), sy(y + t), sx(x + t), sy(y), fill)
                fill.color = Color.rgb(120, 180, 225)
                c.drawRect(sx(x), sy(y + 4f), sx(x + t), sy(y), fill)
                if (!g.tileAt(col, row + 1).solid) {
                    fill.color = Color.rgb(240, 252, 255)
                    c.drawRect(sx(x), sy(y + t), sx(x + t), sy(y + t - 2f), fill)
                }
                stroke.color = Color.argb(200, 255, 255, 255)
                stroke.strokeWidth = scale
                val k = floorMod(col * 7 + row * 3, 3) * 4f
                c.drawLine(sx(x + 3f + k), sy(y + 12f), sx(x + 7f + k), sy(y + 8f), stroke)
            }
            Tile.WIND_BACK, Tile.WIND_FORWARD -> {
                // A faint tint and a streak blowing with the wind (to the right, or back to the left).
                val dir = if (tile == Tile.WIND_FORWARD) 1f else -1f
                fill.color = Color.argb(28, 220, 240, 255)
                c.drawRect(sx(x), sy(y + t), sx(x + t), sy(y), fill)
                val phase = if (still) 0 else g.tick * 3
                val off = floorMod((phase * dir).toInt() + col * 11 + row * 5, 36).toFloat() - 9f
                val sy0 = y + 4f + floorMod(col * 5 + row * 7, 10)
                stroke.color = Color.argb(170, 255, 255, 255)
                stroke.strokeWidth = 1.2f * scale
                c.drawLine(sx(x + off), sy(sy0), sx(x + off + 9f * dir), sy(sy0), stroke)
                windDrawn = true
            }
            else -> Unit
        }
    }

    // ------------------------------------------------------------------ flood, chase, darkness

    /**
     * Where the HUD is drawn this frame (#296): its corner on screen (the safe area's top left, in
     * pixels) and its unit (pixels per HUD unit; 0: the world's scale). The renderer sets it before
     * [overlay], so the chase's plate lies under the HUD wherever and however large it is drawn.
     */
    fun hudArea(left: Float, top: Float, unit: Float) {
        hudLeft = left
        hudTop = top
        hudUnit = unit
    }
    private var hudLeft = 0f
    private var hudTop = 0f
    private var hudUnit = 0f
    /** The chase plate's rect, as [HudLayout.chasePlate] sets it each frame. */
    private val plate = FloatArray(4)

    /**
     * Everything drawn over the play field: the chasing wall, then the dark. The bird is drawn
     * [birdDx], [birdDy] world units from his tick's place (between ticks, #170), and the dark's
     * lantern goes with him. The flood is drawn earlier, behind the tiles ([flood]).
     */
    fun overlay(c: Canvas, g: Game, still: Boolean, snowy: Boolean, birdDx: Float = 0f, birdDy: Float = 0f) {
        drawChase(c, g, still, snowy)
        drawDarkness(c, g, still, birdDx, birdDy)
    }

    /** Where the last dark frame put the lantern's centre, in world units (tests, #170). */
    @Volatile var lanternX = 0f
        private set

    /** True when the last frame drew the flood as rising lava (tests). */
    @Volatile var lavaFloodDrawn = false
        private set

    /** True when the last frame drew a flood draining away after its section ended (#231; tests). */
    @Volatile var drainDrawn = false
        private set

    /** The running flood as last drawn: its top and span (#231: what drains when it ends). */
    private var floodWasOn = false
    private var lastTop = 0f
    private var lastFrom = 0f
    private var lastTo = 0f
    /** The tick a flood the bird got out of ended (it drains from then), or -1. */
    private var drainFrom = -1

    /** Forgets any flood: a new game or run starts with none draining. */
    fun reset() {
        floodWasOn = false
        drainFrom = -1
    }

    /**
     * The rising flood (rising lava, with [lava], in the volcano), drawn before the tiles so it sits
     * in the ground's basin (#231): the solid ground in front of it, not covered by it. Its ends fade
     * over [FloodLook.EDGE_TILES] tiles instead of standing as sheer walls. When the bird gets past
     * the section's end the water (or lava) drains away over [FloodLook.DRAIN_TICKS] ticks rather
     * than vanishing in a frame. A flood that ends because the bird went back to a checkpoint just
     * goes (the whole stretch starts afresh). Looks only.
     */
    fun flood(c: Canvas, g: Game, still: Boolean, lava: Boolean) {
        lavaFloodDrawn = false
        drainDrawn = false
        track(g)
        if (g.floodTick >= 0) {
            water(c, g, lastTop, still, lava)
            return
        }
        if (drainFrom < 0) return
        val since = g.tick - drainFrom
        val top = FloodLook.drainedTop(lastTop, since)
        if (since < 0 || top <= 0f) {
            drainFrom = -1
            return
        }
        water(c, g, top, still, lava)
        drainDrawn = true
    }

    /**
     * Follows the flood each tick (the renderer's onTick) and each frame: what is running, and when a
     * flood the bird got out of ended, so the drain starts on the tick it ended even if no frame was
     * drawn then. Calling it twice for one tick changes nothing.
     */
    fun track(g: Game) {
        if (g.floodTick >= 0) {
            floodWasOn = true
            drainFrom = -1
            lastTop = g.floodTop
            lastFrom = g.floodFrom
            lastTo = g.floodTo
        } else if (floodWasOn) {
            floodWasOn = false
            drainFrom = if (g.player.x >= lastTo - Config.TILE) g.tick else -1
        }
    }

    /** The flood's water (or lava) up to [top], over [lastFrom]..[lastTo], its ends fading. */
    private fun water(c: Canvas, g: Game, top: Float, still: Boolean, lava: Boolean) {
        if (top <= 0f) return
        val from = sx(lastFrom)
        val to = sx(lastTo)
        val edge = minOf(FloodLook.EDGE_TILES * Config.TILE * scale, (to - from) / 2)
        if (edge <= 0f) return
        val step = edge / FloodLook.EDGE_STEPS
        for (k in 0 until FloodLook.EDGE_STEPS) {
            val fade = (k + 1f) / (FloodLook.EDGE_STEPS + 1f)
            column(c, g, from + k * step, from + (k + 1) * step, top, fade, still, lava)
            column(c, g, to - (k + 1) * step, to - k * step, top, fade, still, lava)
        }
        column(c, g, from + edge, to - edge, top, 1f, still, lava)
    }

    /** One stretch of the flood, [x0]..[x1] on screen, clipped to it, its colours at [fade] of their strength. */
    private fun column(c: Canvas, g: Game, x0: Float, x1: Float, top: Float, fade: Float, still: Boolean, lava: Boolean) {
        val l = maxOf(x0, 0f)
        val r = minOf(x1, width)
        if (r <= l) return
        if (lava) {
            // Rising lava: molten orange, darker red below, a white-hot crust on top that
            // bubbles (still with reduced motion), and a hot glow just above it.
            fill.color = faded(225, 230, 80, 28, fade)
            c.drawRect(l, sy(top), r, height, fill)
            fill.color = faded(200, 150, 30, 20, fade)
            c.drawRect(l, sy(top - 10f), r, height, fill)
            fill.color = faded(70, 255, 140, 50, fade)
            c.drawRect(l, sy(top + 8f), r, sy(top), fill)
            fill.color = faded(255, 255, 200, 70, fade)
            var k = floorMod(((l + left * scale) / (8f * scale)).toInt(), 1 shl 16)
            var bx = l
            while (bx < r) {
                val bob = if (still) 0f else sin(g.tick * 0.12f + k * 1.3f) * 1.2f * scale
                c.drawRect(bx, sy(top) - 1.5f * scale + bob, minOf(bx + 5f * scale, r), sy(top) + 1f * scale + bob, fill)
                bx += 8f * scale
                k++
            }
            floodDrawn = true
            lavaFloodDrawn = true
            return
        }
        fill.color = faded(150, 40, 110, 205, fade)
        c.drawRect(l, sy(top), r, height, fill)
        // A lighter surface with small waves (still with reduced motion).
        fill.color = faded(200, 150, 210, 250, fade)
        val wave = 3f * scale
        var x = l
        var i = floorMod(((l + left * scale) / (9f * scale)).toInt(), 1 shl 16)
        while (x < r) {
            val bob = if (still) 0f else sin((g.tick * 0.15f) + i * 0.9f) * 1.2f * scale
            c.drawRect(x, sy(top) - wave / 2 + bob, minOf(x + 6f * scale, r), sy(top) + wave / 2 + bob, fill)
            x += 9f * scale
            i++
        }
        floodDrawn = true
    }

    private fun faded(a: Int, red: Int, green: Int, blue: Int, fade: Float) = Color.argb((a * fade).toInt(), red, green, blue)

    private fun drawChase(c: Canvas, g: Game, still: Boolean, snowy: Boolean) {
        if (!g.chasing) return
        val front = sx(g.chaseX)
        // A warning band at the left edge, stronger as the wall closes in (it starts off screen).
        val gap = g.player.x - g.chaseX
        val warn = (1f - (gap - Config.PLAYER_SCREEN_X) / (6 * Config.TILE)).coerceIn(0.25f, 1f)
        val body = if (snowy) Color.rgb(236, 242, 250) else Color.rgb(92, 70, 58)
        val edge = if (snowy) Color.rgb(170, 190, 215) else Color.rgb(60, 44, 36)
        fill.color = Color.argb((110 * warn).toInt(), Color.red(body), Color.green(body), Color.blue(body))
        c.drawRect(0f, 0f, 10f * scale, height, fill)
        if (front > 0f) {
            fill.color = body
            c.drawRect(0f, 0f, front, height, fill)
            // A tumbling front: big balls of snow (or rock) behind its edge. Their leading edge
            // never passes the front, which is exactly where the wall catches you.
            val r = 9f * scale
            val turn = if (still) 0f else g.tick * 0.2f
            for (k in 0 until 9) {
                val cy = sy(k * 2f * Config.TILE + 9f)
                val bulge = (sin(turn + k * 1.3f) * 0.5f + 0.5f) * 5f * scale
                fill.color = if (k % 2 == 0) body else edge
                c.drawCircle(front - r - bulge, cy, r, fill)
            }
            // A darker leading edge on the lethal line, so a snow wall reads against a pale sky.
            fill.color = edge
            c.drawRect(maxOf(0f, front - 3f * scale), 0f, front, height, fill)
            // The HUD sits top left, where the wall now is: a dark plate keeps it readable. It is
            // sized in the HUD's own unit from the HUD's own corner (the safe area's), as the HUD
            // is drawn larger on a phone (#195, #296); out to the screen's corner.
            val u = if (hudUnit > 0f) hudUnit else scale
            fill.color = HUD_PLATE
            HudLayout.chasePlate(hudLeft, hudTop, hudUnit, scale, g.maxHearts, plate)
            rect.set(plate[0], plate[1], plate[2], plate[3])
            c.drawRoundRect(rect, HUD_PLATE_R * u, HUD_PLATE_R * u, fill)
            hudPlateDrawn = true
        }
        chaseDrawn = true
    }

    /**
     * Darkness: everything goes dark except a lantern-lit circle around the bird. Hazards, moving
     * platforms, crumbling tiles and the edges of the ground glow faintly through it, so what to
     * dodge and where to land stay readable beyond the lantern. It fades in over a few tiles at a
     * dark section's edges. The lantern only flickers without [still]. Nothing here allocates.
     */
    private fun drawDarkness(c: Canvas, g: Game, still: Boolean, birdDx: Float, birdDy: Float) {
        val amount = darkness(g)
        if (amount <= 0f) return
        val p = g.player
        lanternX = p.centerX + birdDx
        val cx = sx(lanternX)
        val cy = sy(p.y + birdDy + Config.PLAYER_H / 2)
        val flicker = if (still || g.phase != Phase.RUNNING) 0f else sin(g.tick * 0.21f) * 0.03f + sin(g.tick * 0.53f) * 0.02f
        val outer = LANTERN_OUTER * scale * (1f + flicker)
        val layer = c.saveLayer(0f, 0f, width, height, null)
        dark.color = Color.argb((DARK_ALPHA * amount).toInt(), 6, 8, 20)
        c.drawRect(0f, 0f, width, height, dark)
        // The lantern: one unit-radius gradient, scaled and moved into place.
        lanternMatrix.setScale(outer, outer)
        lanternMatrix.postTranslate(cx, cy)
        lanternShader.setLocalMatrix(lanternMatrix)
        clear.shader = lanternShader
        c.drawCircle(cx, cy, outer, clear)
        // Street lamps (the night city) light pools of their own: round their heads and on the roof under them.
        lampPools(c, g)
        clear.shader = null
        clear.color = Color.argb(HAZARD_REVEAL, 0, 0, 0)
        glowHazards(c, g)
        clear.color = Color.argb(GROUND_REVEAL, 0, 0, 0)
        glowFooting(c, g)
        clear.color = Color.BLACK
        c.restoreToCount(layer)
        // A warm lantern glow around the bird.
        fill.color = Color.argb((36 * amount).toInt(), 255, 200, 110)
        c.drawCircle(cx, cy, LANTERN_INNER * scale * (1f + flicker), fill)
        darkDrawn = true
    }

    /** True when the last frame drew darkness: how many street lamps lit a pool in it (tests). */
    @Volatile var lampPools = 0
        private set

    /**
     * Every street lamp on screen clears a pool of light in the dark, the same soft-edged circle as
     * the lantern's, [LAMP_OUTER] round its head, which reaches down over the roof it stands on. Its
     * unit-radius gradient ([poolShader]) is never moved: the canvas is, so no shader is rebuilt and
     * nothing is allocated however many lamps there are.
     */
    private fun lampPools(c: Canvas, g: Game) {
        val level = g.level
        val entities = level.entities
        val to = viewTo() + LAMP_OUTER
        var i = level.indexAt(viewFrom() - LAMP_OUTER)
        val r = LAMP_OUTER * scale
        while (i < entities.size && entities[i].x < to) {
            val e = entities[i++]
            if (e.kind != EntityKind.LAMP) continue
            c.save()
            c.translate(sx(e.x + Config.TILE / 2), sy(e.y + LAMP_HEAD))
            c.scale(r, r)
            c.drawCircle(0f, 0f, 1f, poolClear)
            c.restore()
            lampPools++
        }
    }

    /** The lamps' pools: the lantern's gradient, a shader of its own that stays at unit size. */
    private val poolShader: RadialGradient = RadialGradient(
        0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
        floatArrayOf(0f, LANTERN_INNER / LANTERN_OUTER, 1f), Shader.TileMode.CLAMP,
    )
    private val poolClear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        shader = poolShader
    }

    /** How dark it is around the bird: 0 lit, 1 fully dark, easing in over a few tiles at a section's edges. */
    private fun darkness(g: Game): Float {
        val x = g.player.centerX
        var best = 0f
        val sections = g.level.sections
        for (i in sections.indices) {
            val s = sections[i]
            if (s.kind != SectionKind.DARK) continue
            val inFrom = ((x - s.from) / FADE + 0.5f).coerceIn(0f, 1f)
            val inTo = if (s.to == Float.POSITIVE_INFINITY) 1f else ((s.to - x) / FADE + 0.5f).coerceIn(0f, 1f)
            best = maxOf(best, minOf(inFrom, inTo))
        }
        return best
    }

    /** Lets a little light through the dark at world ([x], [y]), [r] world units around. */
    private fun glow(c: Canvas, x: Float, y: Float, r: Float) = c.drawCircle(sx(x), sy(y), r * scale, clear)

    private fun viewFrom() = left - 2 * Config.TILE
    private fun viewTo() = left + width / scale + 2 * Config.TILE

    /** Every hazard on screen glows: spikes, enemies, the boss, saws, maces, crushers, rocks, shots. */
    private fun glowHazards(c: Canvas, g: Game) {
        val t = Config.TILE
        for (col in Level.col(viewFrom())..Level.col(viewTo())) {
            for (row in 0 until Config.VIEW_ROWS) {
                when (g.tileAt(col, row)) {
                    Tile.SPIKE_UP -> glow(c, col * t + t / 2, row * t + 5f, 10f)
                    Tile.SPIKE_DOWN -> glow(c, col * t + t / 2, row * t + t - 5f, 10f)
                    Tile.CACTUS -> glow(c, col * t + t / 2, row * t + t / 2, 10f)
                    Tile.LAVA -> glow(c, col * t + t / 2, row * t + t / 2, 12f)
                    else -> Unit
                }
            }
        }
        val level = g.level
        val entities = level.entities
        val to = viewTo()
        var i = level.indexAt(viewFrom() - level.widestEntity)
        while (i < entities.size && entities[i].x < to) {
            val e = entities[i++]
            when (e.kind) {
                EntityKind.FLYER, EntityKind.HOVERER, EntityKind.DIVER -> if (!g.isDefeated(e)) glow(c, g.enemyCenterX(e), g.enemyCenterY(e), 12f)
                EntityKind.SQUIRREL, EntityKind.CANNON -> if (!g.isDefeated(e)) glow(c, e.x + t / 2, e.y + (t - 4f) / 2, 12f)
                EntityKind.SCORPION -> if (!g.isDefeated(e)) glow(c, Motion.scorpionX(e, g.hazardTick) + Config.SCORPION_W / 2, e.y + Config.SCORPION_H / 2, 11f)
                EntityKind.TUMBLEWEED -> if (!g.tumbleGone(e)) {
                    val start = g.rollStartTick(e)
                    glow(c, Motion.tumbleX(e, g.hazardTick, start) + Config.TUMBLE_SIZE / 2, Motion.tumbleY(e, g.hazardTick, start) + Config.TUMBLE_SIZE / 2, 11f)
                }
                EntityKind.FIRE_BAT -> if (!g.isDefeated(e)) glow(c, g.enemyCenterX(e), g.enemyCenterY(e), 12f)
                EntityKind.FIRE_SPOUT -> glow(c, e.x + t / 2, e.y + Config.SPOUT_HEIGHT / 2, if (Motion.spoutState(e, g.hazardTick) == Motion.Spout.FLAME) Config.SPOUT_HEIGHT / 2 + 4f else 9f)
                EntityKind.PIGEON -> if (!g.isDefeated(e)) {
                    glow(c, Motion.pigeonX(e, g.hazardTick) + Config.PIGEON_W / 2, e.y + Motion.pigeonLift(e, g.hazardTick) + Config.PIGEON_H / 2, 11f)
                }
                // Smoke glows over its chimney while it wisps (the tell) and all up its puff.
                EntityKind.SMOKE -> when (Motion.smokeState(e, g.hazardTick)) {
                    Motion.Spout.FLAME -> glow(c, e.x + t / 2, e.y + Config.SMOKE_HEIGHT / 2, Config.SMOKE_HEIGHT / 2 + 4f)
                    Motion.Spout.SPUTTER -> glow(c, e.x + t / 2, e.y + 4f, 9f)
                    Motion.Spout.QUIET -> Unit
                }
                EntityKind.SAW, EntityKind.SAW_MOVING -> glow(c, e.x + t / 2, Motion.sawCenterY(e, g.hazardTick), 13f)
                EntityKind.MACE -> glow(c, Motion.maceBallX(e, g.hazardTick), Motion.maceBallY(e, g.hazardTick), 11f)
                EntityKind.CRUSHER -> glow(c, e.x + e.width / 2, Motion.crusherY(e, g.hazardTick) + t / 2, e.width / 2 + 4f)
                EntityKind.ROCK -> {
                    val r = g.rock(e)
                    if (r?.gone != true) glow(c, e.x + t / 2, (r?.y ?: e.y) + t / 2, 11f)
                }
                else -> Unit
            }
        }
        // The boss being fought keeps ahead of you, away from its spot.
        val boss = g.boss
        if (boss != null && !g.isDefeated(boss)) {
            val b = g.bossBox(boss, bossScratch) // filled in, not made: nothing a frame (#30)
            glow(c, b.x + b.w / 2, b.y + b.h / 2, 24f)
        }
        val shots = g.enemyShots
        for (k in shots.indices) {
            val s = shots[k]
            glow(c, s.x + s.size / 2, s.y + s.size / 2, s.size)
        }
    }

    /**
     * Where to land glows too: moving platforms along their length, crumbling tiles, and the edges
     * of ground and ledges next to a drop (the lip of every gap).
     */
    private fun glowFooting(c: Canvas, g: Game) {
        val t = Config.TILE
        for (col in Level.col(viewFrom())..Level.col(viewTo())) {
            for (row in 0 until Config.VIEW_ROWS) {
                val tile = g.tileAt(col, row)
                if (tile == Tile.CRUMBLE) {
                    glow(c, col * t + t / 2, row * t + t - 3f, 10f)
                    continue
                }
                if (!tile.standable || g.tileAt(col, row + 1).solid) continue
                // A surface whose neighbour isn't one at the same height: a lip to land short of.
                val top = (row + 1) * t
                if (!g.tileAt(col - 1, row).standable) glow(c, col * t + 2f, top, 8f)
                if (!g.tileAt(col + 1, row).standable) glow(c, col * t + t - 2f, top, 8f)
            }
        }
        val level = g.level
        val entities = level.entities
        val to = viewTo()
        var i = level.indexAt(viewFrom() - level.widestEntity)
        while (i < entities.size && entities[i].x < to) {
            val e = entities[i++]
            if (!e.kind.platform) continue
            val x0 = Motion.platformX(e, g.hazardTick)
            val y = Motion.platformY(e, g.hazardTick) + Config.PLATFORM_THICKNESS / 2
            var x = x0 + 4f
            while (x < x0 + e.width) {
                glow(c, x, y, 7f)
                x += 7f
            }
        }
    }

    /** The lantern's unit-radius gradient (made once; [drawDarkness] scales and moves it each frame). Tests check it is reused. */
    val lanternShader: RadialGradient = RadialGradient(
        0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
        floatArrayOf(0f, LANTERN_INNER / LANTERN_OUTER, 1f), Shader.TileMode.CLAMP,
    )
    private val lanternMatrix = Matrix()
    private val rect = RectF()

    /** True when the last frame drew the dark plate behind the HUD (tests). */
    @Volatile var hudPlateDrawn = false
        private set

    companion object {
        /** The lantern lights fully this far from the bird (world units)... */
        const val LANTERN_INNER = 4f * Config.TILE
        /** ...fading to dark here. */
        const val LANTERN_OUTER = 6.5f * Config.TILE
        /** How dark the dark is (of 255). */
        const val DARK_ALPHA = 236
        /** How much of a hazard's spot shows through the dark (of 255)... */
        const val HAZARD_REVEAL = 120
        /** ...and of a platform, crumbling tile or ground edge. */
        const val GROUND_REVEAL = 100
        /** A street lamp lights fully round its head... */
        const val LAMP_OUTER = Config.LAMP_LIGHT
        /** ...which is this high over the cell it stands on. */
        const val LAMP_HEAD = 33f
        /** Darkness eases in and out over this distance at a section's edge. */
        const val FADE = 4f * Config.TILE
        /**
         * The plate behind the HUD (hearts, seeds, coins) while a wall chases you: HUD units, from the
         * HUD's corner (see [HudLayout.chasePlateRight]). At the world's scale and with no safe inset
         * (a tablet) that is world units from the screen's corner, as it always was.
         */
        const val HUD_PLATE_W = HudLayout.CHASE_PLATE_W
        const val HUD_PLATE_H = HudLayout.CHASE_PLATE_H
        const val HUD_PLATE_R = HudLayout.CHASE_PLATE_R
        val HUD_PLATE = Color.argb(215, 24, 20, 34)
    }
}
