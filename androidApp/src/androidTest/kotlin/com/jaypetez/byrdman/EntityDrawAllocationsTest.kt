package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * BH-1204c-4: [AllocationsTest] promises that drawing the entities in view allocates nothing, but
 * only ever puts coins, water, a meteor, the jet and the Clockwork Tower things in view. These are
 * the same measurement (the things in view against the same ground bare, under 16 bytes a frame)
 * for the saws, maces, crushers, moving platforms and enemies of Worlds 1-9, the jellyfish of the
 * reef, the rover of the Moon, and the crab and the UFO late in their fights.
 */
@RunWith(AndroidJUnit4::class)
class EntityDrawAllocationsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))

    /** Flat ground with [above] over it (top first), all within the first screen; or, without [things], the same ground bare. Started. */
    private fun scene(things: Boolean, vararg above: String): Game {
        val w = 120
        val rows = above.map { r -> (if (things) r else ".").padEnd(w, '.') }
        return Game.custom(Level.fromRows(*(rows + "#".repeat(w) + "#".repeat(w)).toTypedArray())).also {
            it.step(Input.JUMP)
            it.step(Input.NONE)
        }
    }

    /** The bytes a frame that the things in [above] add to drawing the same ground bare. They are checked to be in the frame. */
    private fun cost(count: Int, vararg above: String): Long {
        val with = scene(true, *above)
        val bare = scene(false, *above)
        check(with.level.entities.size == count && bare.level.entities.isEmpty()) { "${with.level.entities.size} things, not $count" }
        check(with.phase == Phase.RUNNING && bare.phase == Phase.RUNNING && with.enemyShots.isEmpty()) { "both running, nothing fired yet" }
        renderer.showHud = false
        try {
            val a = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
            val b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
            renderer.draw(Canvas(a), with, demo = false)
            renderer.draw(Canvas(b), bare, demo = false)
            assertTrue("the things are drawn: the frame differs from the frame of the bare ground", !a.sameAs(b))
            a.recycle()
            b.recycle()
            val base = Allocations.perFrame { renderer.draw(canvas, bare, demo = false) }
            val bytes = Allocations.perFrame { renderer.draw(canvas, with, demo = false) }
            return bytes - base
        } finally {
            renderer.showHud = true
        }
    }

    /** What one call of [block] allocates (a core helper on its own, to set beside what a frame costs). */
    private fun call(block: () -> Any?): Long {
        var sink: Any? = null
        return Allocations.perFrame(frames = 200, warmUp = 20) { sink = block() }.also { check(sink != null) }
    }

    private fun first(g: Game, kind: EntityKind) = g.level.entities.first { it.kind == kind }

    @Test
    fun coinsInViewAllocateNothingPerFrame() {
        // The control (it passes): the forty coins of AllocationsTest, measured the way every case below is.
        val bytes = cost(40, ".", ".", ".", ".", "....oooooooooooooooooooooooooooooooooooooooo", ".", ".")
        assertTrue("40 coins cost $bytes more bytes a frame than the bare ground", bytes < 16)
    }

    @Test
    fun sawsInViewAllocateNothingPerFrame() {
        val rows = arrayOf(".", ".", "......X..X..X..X..X..X..X..X", ".", "......Z....Z....Z....Z", ".", ".")
        val before = renderer.sawCellDraws
        val bytes = cost(12, *rows)
        assertTrue("the saws were drawn", renderer.sawCellDraws > before)
        val saw = first(scene(true, *rows), EntityKind.SAW_MOVING)
        val each = call { Motion.sawCenter(saw, 2) }
        assertTrue("12 saws (8 still, 4 moving) cost $bytes more bytes a frame than the bare ground; Motion.sawCenter costs $each a call", bytes < 16)
    }

    @Test
    fun macesInViewAllocateNothingPerFrame() {
        val rows = arrayOf(".", "......Q....Q....Q....Q....Q....Q", ".", ".", ".", ".", ".")
        val bytes = cost(6, *rows)
        val mace = first(scene(true, *rows), EntityKind.MACE)
        val each = call { Motion.maceBall(mace, 2) }
        assertTrue("6 maces cost $bytes more bytes a frame than the bare ground; Motion.maceBall costs $each a call", bytes < 16)
    }

    @Test
    fun crushersInViewAllocateNothingPerFrame() {
        val rows = arrayOf(".", ".", ".", ".", ".", ".", "......T...T...T...T...T...T")
        val bytes = cost(6, *rows)
        val crusher = first(scene(true, *rows), EntityKind.CRUSHER)
        val each = call { Motion.crusherBox(crusher, 2) }
        assertTrue("6 crushers cost $bytes more bytes a frame than the bare ground; Motion.crusherBox costs $each a call", bytes < 16)
    }

    @Test
    fun movingPlatformsInViewAllocateNothingPerFrame() {
        val rows = arrayOf(".", ".", ".", "......MM....MM....MM", ".", "......UU....UU....UU", ".")
        val bytes = cost(6, *rows)
        val mover = first(scene(true, *rows), EntityKind.MOVER_H)
        val each = call { Motion.platformBox(mover, 2) }
        assertTrue("6 moving platforms (3 sliding, 3 rising) cost $bytes more bytes a frame than the bare ground; Motion.platformBox costs $each a call", bytes < 16)
    }

    @Test
    fun flyersHoverersDiversSquirrelsAndCannonsInViewAllocateNothingPerFrame() {
        val rows = arrayOf(".", ".", "......b...b...h...h...d...d", ".", ".", ".", "......q...q...c...c")
        val bytes = cost(10, *rows)
        val g = scene(true, *rows)
        val flyer = first(g, EntityKind.FLYER)
        val each = call { g.enemyBox(flyer) }
        assertTrue("10 enemies (2 each: flyer, hoverer, diver, squirrel, cannon) cost $bytes more bytes a frame than the bare ground; Game.enemyBox costs $each a call", bytes < 16)
    }

    @Test
    fun jellyfishInViewAllocateNothingPerFrame() {
        val rows = arrayOf(".", ".", ".", "......x..x..x..x..x..x", ".", ".", ".")
        val bytes = cost(6, *rows)
        renderer.draw(canvas, scene(true, *rows), demo = false)
        assertTrue("the jellyfish were drawn: ${renderer.reef.drawn}", "jelly1" in renderer.reef.drawn || "jelly2" in renderer.reef.drawn)
        val g = scene(true, *rows)
        val jelly = first(g, EntityKind.JELLYFISH)
        val each = call { g.enemyBox(jelly) }
        assertTrue("6 jellyfish (ReefPainter.jelly) cost $bytes more bytes a frame than the bare ground; Game.enemyBox costs $each a call", bytes < 16)
    }

    @Test
    fun roversInViewAllocateNothingPerFrame() {
        val rows = arrayOf(".", ".", ".", ".", ".", ".", "......-....-....-....-....-....-")
        val bytes = cost(6, *rows)
        renderer.draw(canvas, scene(true, *rows), demo = false)
        assertTrue("the rovers were drawn: ${renderer.moon.drawn}", "rover1" in renderer.moon.drawn || "rover2" in renderer.moon.drawn)
        val g = scene(true, *rows)
        val rover = first(g, EntityKind.ROVER)
        val each = call { g.enemyBox(rover) }
        assertTrue("6 rovers (MoonPainter.rover) cost $bytes more bytes a frame than the bare ground; Game.enemyBox costs $each a call", bytes < 16)
    }

    /** Stage [id] played by the autopilot into its boss fight, at a fight tick in [early] (a copy) and then, the same fight, in [late]. */
    private fun fight(id: String, early: IntRange, late: IntRange): Pair<Game, Game> {
        val g = Game.stage(id)
        val bot = Autopilot()
        var n = 0
        fun playTo(ticks: IntRange) {
            while (!(g.boss != null && g.fightTick in ticks)) {
                check(n++ < 60 * 300 && g.phase != Phase.FINISHED) { "never got to fight ticks $ticks in $id" }
                g.step(bot.decide(g))
            }
        }
        playTo(early)
        val first = g.copy()
        playTo(late)
        check(first.boss != null && first.fightTick in early && first.bossStart == g.bossStart) { "one fight: ${first.fightTick}, ${g.fightTick}" }
        return first to g
    }

    /** The bytes a frame that drawing the sprite of the boss adds to the very same frame without it (its box and hearts stay). */
    private fun spriteCost(g: Game): Long {
        renderer.showHud = false
        try {
            renderer.drawBoss = false
            val without = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
            renderer.drawBoss = true
            val with = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
            return with - without
        } finally {
            renderer.drawBoss = true
            renderer.showHud = true
        }
    }

    @Test
    fun theCrabAllocatesNothingPerFrameLateInItsFight() {
        // 8-5: the sprite of the crab (ReefPainter.crab, its claw tell looked up twice a frame), early
        // in the fight and past fight tick 127 (the last Int the runtime keeps boxed).
        val (early, late) = fight("8-5", 60..120, 140..340)
        val a = spriteCost(early)
        val b = spriteCost(late)
        renderer.draw(canvas, late, demo = false)
        assertTrue("the crab was drawn: ${renderer.reef.drawn}", setOf("crab1", "crab2", "crabLow", "crabHigh").any { it in renderer.reef.drawn })
        assertTrue("the sprite of the crab costs $a bytes a frame at fight tick ${early.fightTick} and $b at fight tick ${late.fightTick}", a < 16 && b < 16)
    }

    @Test
    fun theUfoAllocatesNothingPerFrameLateInItsFight() {
        // 9-5: the sprite of the UFO (MoonPainter.ufo), early in the fight and past fight tick 127.
        val (early, late) = fight("9-5", 60..120, 140..340)
        val a = spriteCost(early)
        val b = spriteCost(late)
        renderer.draw(canvas, late, demo = false)
        assertTrue("the UFO was drawn: ${renderer.moon.drawn}", setOf("ufo1", "ufo2", "ufoHatch", "ufoEye").any { it in renderer.moon.drawn })
        assertTrue("the sprite of the UFO costs $a bytes a frame at fight tick ${early.fightTick} and $b at fight tick ${late.fightTick}", a < 16 && b < 16)
    }
}
