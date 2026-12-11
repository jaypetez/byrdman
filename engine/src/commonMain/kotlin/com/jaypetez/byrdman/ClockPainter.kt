package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.art.BossLooks
import com.jaypetez.byrdman.art.ClockSprites
import com.jaypetez.byrdman.core.Box
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EnemyShot
import com.jaypetez.byrdman.core.Entity
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Tile
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

/**
 * Draws the Clockwork Tower (batch 39) for [GameRenderer]: conveyor belts, turning gears, swinging
 * pendulums (their rods behind the play), bells, cuckoo clocks and their cuckoos, wind-up beetles,
 * steam pistons, toy-soldier drummers and their corks, the Mecha Crow King with his gear-saws,
 * spinning gears, phase-3 bell, stagger and defeat, and the soft tint of a bell's slow. Looks only:
 * it reads the game and never changes it, and nothing here allocates per frame.
 *
 * Everything that moves is asked of [Game.hazardTick], so a rung bell slows the pictures with the
 * hazards. Nothing flashes: a cuckoo's door, a drummer's arm and a piston's steam change once per
 * beat and hold; the King's stagger is a steady glow; a bell's slow is a steady tint while it lasts.
 * With reduced motion belts, gears in the walls, steam and spinning shots hold still, and his defeat
 * is a still picture.
 *
 * Screen mapping as the renderer's: world x → `(x - left) * scale`, world y → `height - (y + lift) * scale`.
 */
class ClockPainter {
    /** Every [ClockSprites] picture as a bitmap, by its index in [names] (made once). */
    val names: List<String> = ClockSprites.ALL.keys.toList()
    private val index: Map<String, Int> = names.withIndex().associate { (i, n) -> n to i }
    val bitmaps: Array<Bitmap> = Array(names.size) { i ->
        val rows = ClockSprites.ALL.getValue(names[i])
        Bitmap.createBitmap(ClockSprites.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    private val flags = BooleanArray(names.size)

    fun indexOf(name: String): Int = index.getValue(name)

    /** Tests: the tower pictures drawn in the last frame, by name. */
    val drawn: Set<String> get() = names.filterIndexed { i, _ -> flags[i] }.toSet()

    /** Tests: what the last frame drew. */
    @Volatile var beltDrawn = false
        private set
    @Volatile var teethDrawn = 0
        private set
    @Volatile var rodDrawn = false
        private set
    @Volatile var bobDrawn = false
        private set
    @Volatile var steamDrawn = false
        private set
    @Volatile var pistonDrawn = false
        private set
    @Volatile var tintDrawn = false
        private set
    @Volatile var staggerDrawn = false
        private set
    @Volatile var kingBellDrawn = false
        private set

    /** Where the last frame drew the King's bell, in world units (tests, #170). */
    @Volatile var kingBellX = 0f
        private set
    @Volatile var wreckDrawn = false
        private set

    /** Tests: the last piston rod drawn, in screen pixels (left, top, right, bottom). */
    val pistonRod = RectF()

    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dst = RectF()

    private val beetle1 = indexOf("beetle1")
    private val beetle2 = indexOf("beetle2")
    private val cuckoo = indexOf("cuckoo")
    private val houseShut = indexOf("houseShut")
    private val houseAjar = indexOf("houseAjar")
    private val houseOpen = indexOf("houseOpen")
    private val drummer1 = indexOf("drummer1")
    private val drummer2 = indexOf("drummer2")
    private val cork = indexOf("cork")
    private val gearSaw = indexOf("gearSaw")
    private val gearSpin = indexOf("gearSpin")
    private val bell = indexOf("bell")
    private val bellResting = indexOf("bellResting")
    /** The King's frames, by phase: wings up, wings down (arrays made once, so a frame never builds a pair). */
    private val kingA = intArrayOf(indexOf("king1a"), indexOf("king2a"), indexOf("king3a"))
    private val kingB = intArrayOf(indexOf("king1b"), indexOf("king2b"), indexOf("king3b"))
    private val crow1 = indexOf("crow1")
    private val crow2 = indexOf("crow2")
    private val piece = indexOf("piece")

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
        beltDrawn = false
        teethDrawn = 0
        rodDrawn = false
        bobDrawn = false
        steamDrawn = false
        pistonDrawn = false
        tintDrawn = false
        staggerDrawn = false
        kingBellDrawn = false
        wreckDrawn = false
    }

    private fun sx(x: Float) = (x - left) * scale
    private fun sy(y: Float) = height - (y + lift) * scale

    /** Picture [i], its bottom-left at world ([x], [y]), [w] x [h] world units. */
    fun sprite(c: Canvas, i: Int, x: Float, y: Float, w: Float, h: Float, flipX: Boolean = false, degrees: Float = 0f) {
        flags[i] = true
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        if (flipX || degrees != 0f) {
            c.save()
            if (flipX) c.scale(-1f, 1f, dst.centerX(), dst.centerY())
            if (degrees != 0f) c.rotate(degrees, dst.centerX(), dst.centerY())
            c.drawBitmap(bitmaps[i], null, dst, pixel)
            c.restore()
        } else {
            c.drawBitmap(bitmaps[i], null, dst, pixel)
        }
    }

    // ------------------------------------------------------------------ behind the play

    /**
     * What stands behind the play, for the entities from world x [from] to [to]: each pendulum's
     * rod from its pivot to its bob, each gear's body and spokes, each cuckoo's clock house. Drawn
     * before the tiles, so the floors, the hazards and the bird all pass in front.
     */
    fun behind(c: Canvas, g: Game, from: Float, to: Float, still: Boolean) {
        val level = g.level
        val t = g.hazardTick
        for (i in level.indexAt(from) until level.indexAt(to)) {
            val e = level.entities[i]
            when (e.kind) {
                EntityKind.PENDULUM -> {
                    rodDrawn = true
                    val px = e.x + Config.TILE / 2
                    val py = e.y + Config.TILE / 2
                    stroke.color = Color.rgb(54, 44, 34)
                    stroke.strokeWidth = 2.4f * scale
                    c.drawLine(sx(px), sy(py), sx(Motion.pendulumBobX(e, t)), sy(Motion.pendulumBobY(e, t)), stroke)
                    stroke.color = Color.rgb(120, 96, 60)
                    stroke.strokeWidth = 0.8f * scale
                    c.drawLine(sx(px), sy(py), sx(Motion.pendulumBobX(e, t)), sy(Motion.pendulumBobY(e, t)), stroke)
                    fill.color = Color.rgb(120, 96, 60)
                    c.drawCircle(sx(px), sy(py), 2.5f * scale, fill)
                }
                EntityKind.GEAR -> {
                    val hx = e.x + Config.TILE / 2
                    val hy = e.y + Config.TILE / 2
                    val r = Config.GEAR_RADIUS - 3f
                    fill.color = Color.argb(200, 46, 38, 30)
                    c.drawCircle(sx(hx), sy(hy), r * scale, fill)
                    stroke.color = Color.rgb(96, 78, 50)
                    stroke.strokeWidth = 1.6f * scale
                    c.drawCircle(sx(hx), sy(hy), r * scale, stroke)
                    // Spokes, turning with the teeth (still with reduced motion).
                    val a0 = if (still) 0.0 else Motion.gearAngle(e, t, 0)
                    stroke.strokeWidth = 1.2f * scale
                    for (k in 0 until 3) {
                        val a = a0 + k * kotlin.math.PI / 3
                        val dx = (cos(a) * r).toFloat()
                        val dy = (sin(a) * r).toFloat()
                        c.drawLine(sx(hx - dx), sy(hy - dy), sx(hx + dx), sy(hy + dy), stroke)
                    }
                    fill.color = Color.rgb(150, 120, 70)
                    c.drawCircle(sx(hx), sy(hy), 3.5f * scale, fill)
                }
                EntityKind.CUCKOO -> {
                    val frame = when {
                        g.isDefeated(e) -> houseShut
                        else -> when (Motion.cuckooState(e, t)) {
                            Motion.Cuckoo.IN -> houseShut
                            Motion.Cuckoo.TELL -> houseAjar
                            Motion.Cuckoo.OUT -> houseOpen
                        }
                    }
                    sprite(c, frame, e.x, e.y, Config.TILE, 30f)
                }
                else -> Unit
            }
        }
    }

    // ------------------------------------------------------------------ tiles and platforms

    /**
     * A conveyor belt along the top of its cell: a dark rubber band over the floor with gold
     * chevrons pointing (and, unless [still], drifting) the way it drives you.
     */
    fun belt(c: Canvas, g: Game, tile: Tile, col: Int, row: Int, still: Boolean) {
        beltDrawn = true
        val x = col * Config.TILE
        val top = (row + 1) * Config.TILE
        fill.color = Color.rgb(30, 26, 24)
        c.drawRect(sx(x), sy(top), sx(x + Config.TILE), sy(top - 6f), fill)
        val dir = if (tile == Tile.CONVEYOR_FORWARD) 1f else -1f
        val drift = if (still) 0f else floorMod((g.tick * dir).toInt(), 9).toFloat()
        stroke.color = Color.rgb(255, 200, 70)
        stroke.strokeWidth = 1.1f * scale
        var k = 0f
        while (k < Config.TILE) {
            val cx = x + floorMod((k + drift).toInt(), Config.TILE.toInt()).toFloat()
            c.drawLine(sx(cx - 2f * dir), sy(top - 1f), sx(cx + 1f * dir), sy(top - 3f), stroke)
            c.drawLine(sx(cx + 1f * dir), sy(top - 3f), sx(cx - 2f * dir), sy(top - 5f), stroke)
            k += 9f
        }
    }

    /** A gear's teeth: every one a brass plank (a one-way platform), exactly where it carries a bird. */
    fun teeth(c: Canvas, g: Game, e: Entity) {
        val t = g.hazardTick
        for (k in 0 until Config.GEAR_TEETH) {
            teethDrawn++
            val x = Motion.gearToothX(e, t, k)
            val top = Motion.gearToothTop(e, t, k)
            fill.color = Color.rgb(24, 18, 12)
            c.drawRect(sx(x - 1f), sy(top + 1f), sx(x + Config.GEAR_TOOTH_W + 1f), sy(top - Config.PLATFORM_THICKNESS - 1f), fill)
            fill.color = Color.rgb(214, 170, 84)
            c.drawRect(sx(x), sy(top), sx(x + Config.GEAR_TOOTH_W), sy(top - Config.PLATFORM_THICKNESS), fill)
            fill.color = Color.rgb(255, 226, 140)
            c.drawRect(sx(x), sy(top), sx(x + Config.GEAR_TOOTH_W), sy(top - 1.5f), fill)
        }
    }

    /** A pendulum's bob: a brass disc whose crown is its platform's top. */
    fun bob(c: Canvas, g: Game, e: Entity) {
        bobDrawn = true
        val b = Motion.platformX(e, g.hazardTick)
        val top = Motion.platformY(e, g.hazardTick) + Config.PLATFORM_THICKNESS
        val cx = b + Config.PENDULUM_BOB_W / 2
        val r = Config.PENDULUM_BOB_W / 2
        fill.color = Color.rgb(24, 18, 12)
        c.drawCircle(sx(cx), sy(top - r * 0.6f), (r * 0.6f + 1f) * scale, fill)
        fill.color = Color.rgb(214, 170, 84)
        c.drawCircle(sx(cx), sy(top - r * 0.6f), r * 0.6f * scale, fill)
        // Its flat crown, the plank he stands on.
        fill.color = Color.rgb(255, 226, 140)
        c.drawRect(sx(b + 3f), sy(top), sx(b + Config.PENDULUM_BOB_W - 3f), sy(top - 2f), fill)
    }

    // ------------------------------------------------------------------ bells

    /**
     * A bell hanging in its cell, its rope down to [Config.BELL_ROPE] under it; tarnished while it
     * rests after a ring. While a bell's slow lasts every bell has a steady soft glow (never a flash).
     */
    fun bell(c: Canvas, g: Game, e: Entity) {
        val resting = g.bellResting(e.id)
        drawBell(c, g, e.x + 1f, e.y + 1f, Config.TILE - 2f, resting)
        stroke.color = Color.rgb(150, 120, 80)
        stroke.strokeWidth = 0.8f * scale
        c.drawLine(sx(e.x + Config.TILE / 2), sy(e.y + 1f), sx(e.x + Config.TILE / 2), sy(e.y - Config.BELL_ROPE), stroke)
        // The beam it hangs from.
        fill.color = Color.rgb(70, 54, 36)
        c.drawRect(sx(e.x - 2f), sy(e.y + Config.TILE + 2f), sx(e.x + Config.TILE + 2f), sy(e.y + Config.TILE - 1f), fill)
    }

    private fun drawBell(c: Canvas, g: Game, x: Float, y: Float, size: Float, resting: Boolean) {
        if (g.slowTicks > 0) {
            fill.color = Color.argb(60, 255, 230, 140)
            c.drawCircle(sx(x + size / 2), sy(y + size / 2), size * 0.9f * scale, fill)
        }
        sprite(c, if (resting) bellResting else bell, x, y, size, size)
    }

    /**
     * The Crow King's phase-3 bell, hung on a chain over his arena ahead of the bird, whose centre
     * is drawn at [birdCenterX] (between ticks, #170: not always the tick's own).
     */
    fun kingBell(c: Canvas, g: Game, birdCenterX: Float = g.player.centerX) {
        if (!g.kingBellUp) return
        kingBellDrawn = true
        val x = Motion.kingBellX(birdCenterX)
        kingBellX = x
        val s = Config.KING_BELL_SIZE
        stroke.color = Color.rgb(120, 100, 70)
        stroke.strokeWidth = 1f * scale
        c.drawLine(sx(x + s / 2), sy(Config.KING_BELL_Y + s), sx(x + s / 2), sy(Config.VIEW_ROWS * Config.TILE), stroke)
        drawBell(c, g, x, Config.KING_BELL_Y, s, g.bellResting(g.bossId))
    }

    /** A bell's slow: a steady, soft cool tint over the whole view while it lasts (no flash: it comes and goes once). */
    fun slowTint(c: Canvas, g: Game, w: Float) {
        if (g.slowTicks <= 0) return
        tintDrawn = true
        fill.color = Color.argb(34, 120, 170, 255)
        c.drawRect(0f, 0f, w, height, fill)
    }

    // ------------------------------------------------------------------ critters

    /** A cuckoo, while it is out: on its spring, exactly its box, poking out of its door. */
    fun cuckoo(c: Canvas, g: Game, e: Entity) {
        if (g.isDefeated(e) || !g.enemyActive(e)) return
        // Its box ([Motion.enemyBox]) worked out here: asking the game for it would build a box every frame.
        sprite(c, cuckoo, e.x + Config.TILE - Config.CUCKOO_W, e.y + Config.CUCKOO_Y, Config.CUCKOO_W, Config.CUCKOO_H)
    }

    /** A wind-up beetle over its box, facing the way it walks, its key turning at its pace (still at a turn: the tell). */
    fun beetle(c: Canvas, g: Game, e: Entity, still: Boolean) {
        val t = g.hazardTick
        // The key's phase: it turns quickly mid-stride, slowly as the beetle turns round.
        val turning = !still && Motion.beetlePace(e, t) > 0.3f && (t / 8) % 2 == 1
        sprite(c, if (turning) beetle2 else beetle1, Motion.beetleX(e, t), e.y, Config.BEETLE_W, Config.BEETLE_H, flipX = Motion.beetleFacing(e, t) > 0)
    }

    /** A drummer on its ledge: its sticks up while its arm lifts before a cork (the tell), down otherwise. */
    fun drummer(c: Canvas, g: Game, e: Entity) {
        sprite(c, if (Motion.drummerTell(e, g.hazardTick)) drummer2 else drummer1, e.x + (Config.TILE - Config.DRUMMER_W) / 2, e.y, Config.DRUMMER_W, Config.DRUMMER_H)
    }

    /** A drummer's cork, exactly its box. */
    fun cork(c: Canvas, s: EnemyShot) = sprite(c, cork, s.x, s.y, s.size, s.size)

    /**
     * A steam piston: its brass cap in its floor or ceiling always; steam puffing out of it while it
     * warns; and while it is out, its rod drawn exactly as the box that hurts.
     */
    fun piston(c: Canvas, g: Game, e: Entity, still: Boolean) {
        val ceiling = g.pistonFromCeiling(e)
        val x = Motion.pistonX(e)
        val w = Config.PISTON_W
        val base = if (ceiling) e.y + Config.TILE else e.y
        // The cap it comes out of.
        fill.color = Color.rgb(24, 18, 12)
        val capY = if (ceiling) base - 4f else base
        c.drawRect(sx(x - 3f), sy(capY + 4f), sx(x + w + 3f), sy(capY), fill)
        fill.color = Color.rgb(170, 130, 64)
        c.drawRect(sx(x - 2f), sy(capY + 3f), sx(x + w + 2f), sy(capY + 1f), fill)
        when (Motion.pistonState(e, g.hazardTick)) {
            Motion.Spout.QUIET -> Unit
            Motion.Spout.SPUTTER -> {
                steamDrawn = true
                val k = Motion.pistonBeat(e, g.hazardTick)
                fill.color = Color.argb(170, 230, 236, 242)
                for (j in 0 until 3) {
                    val rise = if (still) 4f + j * 4f else ((k * 0.5f + j * 5f) % 14f) + 2f
                    val py = if (ceiling) base - rise else base + rise
                    c.drawCircle(sx(x + w / 2 + (j - 1) * 4f), sy(py), (2.2f + j * 0.4f) * scale, fill)
                }
            }
            Motion.Spout.FLAME -> {
                pistonDrawn = true
                val y = Motion.pistonY(e, ceiling)
                val reach = Config.PISTON_REACH
                // Exactly its box: a dark outline just inside it, a bright steel rod, a brass head at its end.
                pistonRod.set(sx(x), sy(y + reach), sx(x + w), sy(y))
                fill.color = Color.rgb(24, 18, 12)
                c.drawRect(pistonRod, fill)
                fill.color = Color.rgb(226, 232, 240)
                c.drawRect(sx(x + 1.5f), sy(y + reach - 1f), sx(x + w - 1.5f), sy(y + 1f), fill)
                fill.color = Color.rgb(255, 190, 70)
                val head = if (ceiling) y else y + reach - 5f
                c.drawRect(sx(x + 1f), sy(head + 5f), sx(x + w - 1f), sy(head), fill)
            }
        }
    }

    // ------------------------------------------------------------------ the Mecha Crow King

    /**
     * The King in his box: his phase's suit at twice its pixels, wings beating (still with reduced
     * motion), faded to [alpha] while he flashes from a hit; while he staggers between phases, a
     * steady amber glow round him and sparks that hold still (nothing flashes); his hearts above.
     */
    fun king(c: Canvas, g: Game, e: Entity, box: com.jaypetez.byrdman.core.MutableBox, alpha: Int, still: Boolean) {
        // Waiting at his spot after a death in phase 2 or 3, he wears the suit of the phase reached,
        // the one he wakes in (#298, DESIGN.md). In phase 3 the final track plays on through the
        // respawn too; after a phase-2 death the stage's track plays while he waits.
        val phase = (if (g.boss === e) g.bossPhase else g.phaseReached).coerceIn(0, 2)
        if (g.boss === e && g.bossStaggering) {
            staggerDrawn = true
            fill.color = Color.argb(90, 255, 170, 60)
            c.drawCircle(sx(box.x + box.w / 2), sy(box.y + box.h / 2), BossLooks.of(EntityKind.CROW_KING).width * 0.7f * scale, fill)
            stroke.color = Color.rgb(255, 230, 120)
            stroke.strokeWidth = 1.2f * scale
            for (k in 0 until 6) {
                val a = k * kotlin.math.PI / 3 + 0.3
                val r0 = BossLooks.of(EntityKind.CROW_KING).width * 0.55f
                val r1 = BossLooks.of(EntityKind.CROW_KING).width * 0.72f
                val cx = box.x + box.w / 2
                val cy = box.y + box.h / 2
                c.drawLine(sx(cx + (cos(a) * r0).toFloat()), sy(cy + (sin(a) * r0).toFloat()), sx(cx + (cos(a) * r1).toFloat()), sy(cy + (sin(a) * r1).toFloat()), stroke)
            }
        }
        pixel.alpha = alpha
        val frame = if (!still && (g.tick / 10) % 2 == 1) kingB[phase] else kingA[phase]
        // Drawn bigger than its box (batch 15, #224), round the same box: see [BossLooks].
        val look = BossLooks.of(EntityKind.CROW_KING)
        sprite(c, frame, look.left(box), look.bottom(box), look.width, look.height)
        pixel.alpha = 255
    }

    /** One of his own shots: a gear-saw rolling (it turns as it rolls) or a gear spinning at head height; still with reduced motion. */
    fun kingShot(c: Canvas, s: EnemyShot, still: Boolean) {
        val degrees = if (still) 0f else -s.travelled * 8f
        sprite(c, if (s.rolling) gearSaw else gearSpin, s.x, s.y, s.size, s.size, degrees = degrees)
    }

    /** Is [s] one of the King's own gears (not his plain shots, which look like any boss's)? */
    fun isKingGear(s: EnemyShot): Boolean = s.kind == EntityKind.CROW_KING && (s.rolling || s.size == Config.GEAR_SPIN_SIZE)

    private var wreckX = 0f
    private var wreckY = 0f
    private var wreckTick = Int.MIN_VALUE

    /** He is beaten at world ([x], [y]) on [tick]: his suit falls apart (drawn by [wreck]). */
    fun beaten(x: Float, y: Float, tick: Int) {
        wreckX = x
        wreckY = y
        wreckTick = tick
    }

    /** Forget the last defeat (a new run). */
    fun reset() {
        wreckTick = Int.MIN_VALUE
    }

    /**
     * His defeat, for [WRECK_TICKS] after it (batch 15, #224: big enough to see on a tablet): a ring
     * of brass light spreads from where he was and fades (it never flashes), his suit falls apart
     * into big gears that tumble to the floor, and the little crow sits dazed among them for
     * [HOLD_TICKS] before he flaps away up and off the screen, sulking. With reduced motion a still
     * picture instead: the gears lying on the floor and the crow standing among them.
     */
    fun wreck(c: Canvas, g: Game, still: Boolean) {
        if (wreckTick == Int.MIN_VALUE) return
        val age = g.tick - wreckTick
        if (age < 0 || age > WRECK_TICKS) return
        wreckDrawn = true
        val floor = 2 * Config.TILE
        if (!still && age < BURST_TICKS) {
            // The burst: a soft ring and eight short rays, growing and fading over half a second.
            val k = age / BURST_TICKS.toFloat()
            val r = 12f + 30f * k
            stroke.color = Color.argb((200 * (1f - k)).toInt(), 255, 214, 120)
            stroke.strokeWidth = 2.4f * scale
            c.drawCircle(sx(wreckX), sy(wreckY), r * scale, stroke)
            for (n in 0 until 8) {
                val a = n * kotlin.math.PI / 4
                val ca = cos(a).toFloat()
                val sa = sin(a).toFloat()
                c.drawLine(sx(wreckX + ca * (r + 4f)), sy(wreckY + sa * (r + 4f)), sx(wreckX + ca * (r + 10f)), sy(wreckY + sa * (r + 10f)), stroke)
            }
        }
        for (k in 0 until 6) {
            val px: Float
            val py: Float
            if (still) {
                px = wreckX + (k - 2.5f) * PIECE_SIZE * 1.2f
                py = floor
            } else {
                // Each flies out, falls and stops where it lands.
                val t = minOf(age, LAND_TICKS)
                px = wreckX + (k - 2.5f) * 0.9f * t
                py = maxOf(floor, wreckY + 3f * t - 0.12f * t * t)
            }
            sprite(c, piece, px - PIECE_SIZE / 2, py, PIECE_SIZE, PIECE_SIZE)
        }
        val flying = age - HOLD_TICKS
        if (still || flying < 0) {
            sprite(c, crow1, wreckX - CROW_W / 2, floor, CROW_W, CROW_H)
        } else {
            val frame = if ((flying / 10) % 2 == 0) crow1 else crow2
            sprite(c, frame, wreckX - CROW_W / 2 + 2.2f * flying, floor + 1.8f * flying, CROW_W, CROW_H, flipX = true)
        }
    }

    companion object {
        /** How long his defeat is shown. */
        const val WRECK_TICKS = 210

        /** The burst's half second. */
        const val BURST_TICKS = 30

        /** A gear lands by then and lies still. */
        const val LAND_TICKS = 50

        /** The little crow sits among the gears this long before he flaps away. */
        const val HOLD_TICKS = 70

        /** The pieces and the little crow, drawn at twice their pixels: 12 units across, and 20 x 16. */
        const val PIECE_SIZE = 12f
        const val CROW_W = 20f
        const val CROW_H = 16f
    }
}
