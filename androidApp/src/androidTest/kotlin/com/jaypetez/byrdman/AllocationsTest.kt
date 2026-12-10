package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Level
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Issue #65: the per-frame allocation tests count only the drawing thread, and drawing the
 * entities in view (looked up every frame) allocates nothing, however many there are.
 */
@RunWith(AndroidJUnit4::class)
class AllocationsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)

    @Test
    fun theCounterSeesThisThreadOnly() {
        var sink: Any? = null
        val mine = Allocations.onThisThread { sink = ByteArray(64_000) }
        assertTrue("this thread's 64 KB is counted ($mine B)", mine >= 64_000)
        val other = Thread { repeat(64) { sink = ByteArray(64_000) } }
        val theirs = Allocations.onThisThread {
            other.start()
            other.join()
        }
        assertTrue("another thread's 4 MB is not counted ($theirs B)", theirs < 64_000)
        assertTrue(sink != null)
    }

    @Test
    fun theCounterSeesSmallObjects() {
        // Per-frame garbage is small objects on ART's fast path, not big arrays: those must count too.
        var sink: Any? = null
        val small = Allocations.onThisThread { repeat(1000) { sink = IntArray(2) } }
        assertTrue("1000 small arrays are counted ($small B)", small >= 16_000)
        // And the list-building lookup that #65 removed: a fresh list of 40 entities every frame.
        val entity = com.jaypetez.byrdman.core.Level.fromRows("o").entities.single()
        val perFrame = Allocations.perFrame { sink = ArrayList<Any>().apply { repeat(40) { add(entity) } } }
        assertTrue("a fresh 40-entity list a frame is counted ($perFrame B)", perFrame >= 160)
        assertTrue(sink != null)
    }

    @Test
    fun entitiesInViewAllocateNothingPerFrame() {
        // Forty coins in view against none: the list of what to draw is refilled, never rebuilt.
        val width = 120
        fun level(coins: Boolean) = Game.custom(
            Level.fromRows(
                ".".repeat(width),
                ".".repeat(width),
                if (coins) ".".repeat(4) + "o".repeat(40) + ".".repeat(width - 44) else ".".repeat(width),
                ".".repeat(width),
                "#".repeat(width),
                "#".repeat(width),
            ),
        )
        val coins = level(true)
        val none = level(false)
        assertTrue(coins.level.entities.size == 40 && none.level.entities.isEmpty())
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val a = Allocations.perFrame { renderer.draw(canvas, coins, demo = false) }
        val b = Allocations.perFrame { renderer.draw(canvas, none, demo = false) }
        assertTrue("forty coins cost ${a - b} more bytes a frame ($a vs $b)", kotlin.math.abs(a - b) < 16)
    }

    @Test
    fun waterInViewAllocatesNothingPerFrame() {
        // A reef pool with both edges on screen against the same level dry: the water, its rays,
        // surface and edges (ReefPainter.water) cost no garbage a frame.
        val width = 120
        fun level(wet: Boolean) = Game.custom(
            Level.fromRows(
                ".".repeat(width),
                ".".repeat(width),
                ".".repeat(width),
                if (wet) ".".repeat(6) + "$" + ".".repeat(14) + "!" + ".".repeat(width - 22) else ".".repeat(width),
                "#".repeat(width),
                "#".repeat(width),
            ),
        )
        val wet = level(true)
        val dry = level(false)
        assertTrue(wet.level.wet && !dry.level.wet)
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val a = Allocations.perFrame { renderer.draw(canvas, wet, demo = false) }
        assertTrue("the water was drawn with its edges", renderer.reef.waterDrawn && renderer.reef.edgeDrawn)
        val b = Allocations.perFrame { renderer.draw(canvas, dry, demo = false) }
        assertTrue("the water costs ${a - b} more bytes a frame ($a vs $b)", kotlin.math.abs(a - b) < 16)
    }

    @Test
    fun theMoonAllocatesNothingPerFrame() {
        // The Moon (batch 38) as played, against an Earth stage: its space sky and Earth, the dust and
        // crystals, a falling meteor and its shadow, a rover, the jet burst, and the UFO with its beam,
        // probes and ray (MoonPainter) cost no garbage a frame. Without the HUD (its numbers are text).
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        fun playTo(id: String, limit: Int = 60 * 200, cond: (Game) -> Boolean): Game {
            val g = Game.stage(id)
            val bot = com.jaypetez.byrdman.core.Autopilot()
            var n = 0
            while (!cond(g)) {
                check(n++ < limit && g.phase != com.jaypetez.byrdman.core.Phase.FINISHED) { "never got there in $id" }
                g.step(bot.decide(g))
            }
            return g
        }
        val earth = playTo("1-1") { it.tick > 300 }
        val meteor = playTo("9-1") { g ->
            g.level.entitiesIn(g.player.x, g.player.x + 12 * com.jaypetez.byrdman.core.Config.TILE).any { it.kind == com.jaypetez.byrdman.core.EntityKind.METEOR && com.jaypetez.byrdman.core.Motion.meteorState(it, g.tick) == com.jaypetez.byrdman.core.Motion.Meteor.FALLING }
        }
        val jet = playTo("9-1") { it.jetTicks > 0 }
        val ufo = playTo("9-5") { g -> g.boss != null && g.enemyShots.any { it.beam && com.jaypetez.byrdman.core.Motion.beamPhase(it) == com.jaypetez.byrdman.core.Motion.Beam.ON } && g.enemyShots.any { !it.beam } }
        // Every boss fight already costs its box a frame (Game.bossBox, older than the Moon): the UFO's
        // is measured against another boss fight's, the giant bat's with a ring in flight.
        val bat = playTo("7-5", limit = 60 * 300) { g -> g.boss != null && g.enemyShots.isNotEmpty() }
        renderer.showHud = false
        try {
            val base = Allocations.perFrame { renderer.draw(canvas, earth, demo = false) }
            for ((what, g) in listOf("a falling meteor" to meteor, "the jet burst" to jet)) {
                val a = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
                assertTrue("$what: the space sky was drawn", renderer.spaceDrawn)
                assertTrue("$what costs ${a - base} more bytes a frame ($a vs $base)", a - base < 16)
            }
            val boss = Allocations.perFrame { renderer.draw(canvas, bat, demo = false) }
            val a = Allocations.perFrame { renderer.draw(canvas, ufo, demo = false) }
            assertTrue("the UFO with its beam, a probe or a ray costs ${a - boss} more bytes a frame than the bat's fight ($a vs $boss)", a - boss < 16)
            renderer.draw(canvas, ufo, demo = false)
            assertTrue("the beam was drawn", renderer.moon.beamDrawn)
            renderer.draw(canvas, meteor, demo = false)
            assertTrue("the meteor's shadow was drawn", renderer.moon.shadowDrawn)
            renderer.draw(canvas, jet, demo = false)
            assertTrue("the jet was drawn", renderer.moon.jetDrawn)
        } finally {
            renderer.showHud = true
        }
    }

    private val PISTON = 92.toChar()

    /** A run of World 10's things in view at once (batch 39), every one within the first screen, or the same ground bare. */
    private fun tower(things: Boolean, startTick: Int = 0): Game {
        val w = 80
        fun row(vararg at: Pair<Int, Char>): String {
            val c = CharArray(w) { '.' }
            if (things) for ((col, ch) in at) c[col] = ch
            return String(c)
        }
        val ground = CharArray(w) { '#' }.also { if (things) { for (k in 6..9) it[k] = ']'; for (k in 22..25) it[k] = '[' } }
        return Game.custom(
            Level.fromRows(
                row(), row(), row(), row(),
                row(13 to '\''), // a pendulum's pivot (row 9)
                row(), row(), row(), row(),
                row(11 to ':'), // a gear's hub (row 4)
                row(7 to '"'), // a bell (row 3)
                row(15 to '<', 17 to ',', 19 to PISTON, 14 to '`'), // a cuckoo, a beetle, a piston and a drummer (row 2)
                String(ground),
                "#".repeat(w),
            ),
            startTick = startTick,
        )
    }

    @Test
    fun theClockworkTowerAllocatesNothingPerFrame() {
        // World 10 (batch 39) against the same ground bare: belts both ways, a gear's body and teeth, a
        // pendulum's rod and bob, a bell (rung: the slow's tint and its glow), a cuckoo's clock and the
        // cuckoo out, a beetle, a piston out and steaming, a drummer and its cork (ClockPainter) cost no
        // garbage a frame. Without the HUD (its numbers are text).
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val probe = tower(true)
        val cuckoo = probe.level.entities.single { it.kind == com.jaypetez.byrdman.core.EntityKind.CUCKOO }
        val piston = probe.level.entities.single { it.kind == com.jaypetez.byrdman.core.EntityKind.PISTON }
        val m = com.jaypetez.byrdman.core.Motion
        fun ready(g: Game) { g.step(com.jaypetez.byrdman.core.Input.JUMP); g.step(com.jaypetez.byrdman.core.Input.NONE) }
        // A start where, three ticks in (as each scene is drawn), the cuckoo is out and the piston is out.
        val out = (0 until 3600).first { s -> m.cuckooState(cuckoo, s + 3) == com.jaypetez.byrdman.core.Motion.Cuckoo.OUT && m.pistonState(piston, s + 3) == com.jaypetez.byrdman.core.Motion.Spout.FLAME }
        val steam = (0 until 3600).first { s -> m.pistonState(piston, s + 3) == com.jaypetez.byrdman.core.Motion.Spout.SPUTTER }
        val scenes = listOf(
            "the cuckoo and the piston out" to out,
            "the piston steaming" to steam,
        ).map { (what, s) -> Triple(what, tower(true, s).also { ready(it); repeat(2) { _ -> it.step(com.jaypetez.byrdman.core.Input.NONE) } }, tower(false, s).also { ready(it); repeat(2) { _ -> it.step(com.jaypetez.byrdman.core.Input.NONE) } }) }
        // The bell rung (its slow's tint), and a cork in flight.
        val rung = tower(true).also { ready(it); it.step(com.jaypetez.byrdman.core.Input.THROW); var n = 0; while (it.slowTicks == 0 && n++ < 60) it.step(com.jaypetez.byrdman.core.Input.NONE) }
        // A cork: a start where the drummer fires 20 ticks in, while the bird is still well short of it.
        val drummer = probe.level.entities.single { it.kind == com.jaypetez.byrdman.core.EntityKind.DRUMMER }
        val fires = (0 until 3600).first { s -> m.drummerFires(drummer, s + 20) }
        val corked = tower(true, fires).also { ready(it); var n = 0; while (it.enemyShots.none { s -> s.kind == com.jaypetez.byrdman.core.EntityKind.DRUMMER } && n++ < 60) it.step(com.jaypetez.byrdman.core.Input.NONE) }
        renderer.showHud = false
        try {
            for ((what, g, bare) in scenes + Triple("a rung bell's slow", rung, tower(false).also(::ready)) + Triple("a cork", corked, tower(false).also(::ready))) {
                val base = Allocations.perFrame { renderer.draw(canvas, bare, demo = false) }
                val a = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
                assertTrue("$what costs ${a - base} more bytes a frame ($a vs $base)", a - base < 16)
            }
            renderer.draw(canvas, scenes[0].second, demo = false)
            val c = renderer.clock
            assertTrue("drawn: belts ${c.beltDrawn}, teeth ${c.teethDrawn}, rod ${c.rodDrawn}, bob ${c.bobDrawn}, piston ${c.pistonDrawn}: ${c.drawn}",
                c.beltDrawn && c.teethDrawn > 0 && c.rodDrawn && c.bobDrawn && c.pistonDrawn && setOf("cuckoo", "houseOpen", "beetle1", "bell").all { it in c.drawn })
            renderer.draw(canvas, scenes[1].second, demo = false)
            assertTrue("the steam", c.steamDrawn)
            renderer.draw(canvas, rung, demo = false)
            assertTrue("the slow's tint", c.tintDrawn)
            renderer.draw(canvas, corked, demo = false)
            assertTrue("a cork: ${c.drawn}", "cork" in c.drawn)
        } finally {
            renderer.showHud = true
        }
    }

    @Test
    fun theCrowKingAllocatesNothingPerFrameInEveryPhase() {
        // The Mecha Crow King (batch 39) in each of his phases, in his stagger, with his own gears in
        // flight and his phase-3 bell hung, against the giant bat's fight (every boss's box costs a frame).
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        fun playTo(g: Game, limit: Int = 60 * 200, cond: (Game) -> Boolean): Game {
            val bot = com.jaypetez.byrdman.core.Autopilot()
            var n = 0
            while (!cond(g)) {
                check(n++ < limit && g.phase != com.jaypetez.byrdman.core.Phase.FINISHED) { "never got there in ${g.stageId}" }
                g.step(bot.decide(g))
            }
            return g
        }
        val bat = playTo(Game.stage("7-5"), 60 * 300) { g -> g.boss != null && g.enemyShots.isNotEmpty() }
        val king = Game.practice("10-5", 2)
        val phase1 = playTo(king) { g -> g.boss != null && g.bossPhase == 0 && g.enemyShots.isNotEmpty() }.copy()
        // Past the last hit's fade (seeds bounce off a staggering King, so no new one comes): the stagger itself.
        val stagger = playTo(king) { g -> g.bossStaggering && !g.bossFlashing }.copy()
        val phase2 = playTo(king) { g -> g.bossPhase == 1 && !g.bossStaggering && g.enemyShots.any { it.strike } }.copy()
        val phase3 = playTo(king) { g -> g.bossPhase == 2 && !g.bossStaggering && g.enemyShots.any { it.rolling } && g.enemyShots.any { !it.rolling && it.kind == com.jaypetez.byrdman.core.EntityKind.CROW_KING } }.copy()
        renderer.showHud = false
        try {
            val base = Allocations.perFrame { renderer.draw(canvas, bat, demo = false) }
            for ((what, g) in listOf("phase 1" to phase1, "the stagger" to stagger, "phase 2" to phase2, "phase 3, its gears and bell" to phase3)) {
                val a = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
                assertTrue("the King in $what costs ${a - base} more bytes a frame than the bat's fight ($a vs $base)", a - base < 16)
            }
            renderer.draw(canvas, stagger, demo = false)
            assertTrue("the stagger's glow", renderer.clock.staggerDrawn)
            renderer.draw(canvas, phase3, demo = false)
            assertTrue("phase 3's bell and gears: ${renderer.clock.drawn}", renderer.clock.kingBellDrawn && "gearSaw" in renderer.clock.drawn && "gearSpin" in renderer.clock.drawn)
        } finally {
            renderer.showHud = true
        }
    }

    @Test
    fun theEndingPanelsAllocateNothingPerFrame() {
        // The ending's panels (batch 40), each moving (its pan, gears and wings, as the menu clock
        // ticks), each cross-fading in from the one before, and each held still with reduced motion:
        // no garbage a frame. The gold panel draws every bird owned too.
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val p = com.jaypetez.byrdman.ui.Progress.decode("v=13;birds=" + com.jaypetez.byrdman.core.Bird.entries.joinToString(",") { it.id })
        val menu = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, p)
        check(com.jaypetez.byrdman.core.Bird.entries.all { p.birds.owns(it) }) { "every bird owned" }
        val panels = com.jaypetez.byrdman.ui.EndingRules.PANELS
        try {
            for (reduced in listOf(false, true)) {
                renderer.reducedMotion = reduced
                for (step in panels.indices) {
                    // Fading in from the one before (the ticks stay under the fade: no menu tick).
                    if (step > 0) {
                        renderer.drawEnding(canvas, com.jaypetez.byrdman.ui.Screen.Ending(step - 1), menu)
                        val fading = com.jaypetez.byrdman.ui.Screen.Ending(step)
                        val a = Allocations.perFrame { renderer.drawEnding(canvas, fading, menu) }
                        assertTrue("panel $step fading in (reduced $reduced): the one before is drawn", renderer.ending.lastFrom == panels[step - 1])
                        assertTrue("panel $step fading in (reduced $reduced) costs $a bytes a frame", a < 16)
                    }
                    // Then on its own, moving.
                    val on = com.jaypetez.byrdman.ui.Screen.Ending(step)
                    renderer.drawEnding(canvas, on, menu)
                    val b = Allocations.perFrame { renderer.onMenuTick(); renderer.drawEnding(canvas, on, menu) }
                    assertTrue("panel $step (reduced $reduced) drawn", renderer.ending.lastPanel == panels[step])
                    assertTrue("panel $step (reduced $reduced) costs $b bytes a frame", b < 16)
                    if (reduced) assertTrue("panel $step holds still with reduced motion", renderer.ending.lastOffset == 0f)
                }
            }
        } finally {
            renderer.reducedMotion = false
        }
    }

    @Test
    fun theCreditsFlightAllocatesNothingPerFrame() {
        // The credits flight (batch 40) mid-section in each world's look, its credits rising through
        // the sky, against the same glider ride on a plain level (every other part of a frame there is
        // the same, its garbage too): no more garbage a frame. Without the HUD (its numbers are text).
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val w = 200
        fun row(c: Char = '.', at: Int = -1, ch: Char = '.') = String(CharArray(w) { if (it == at) ch else c })
        val plain = Game.custom(Level.fromRows(*Array(12) { row() }, row(at = 4, ch = '1'), row('#'), row('#')))
        // Started (a press), then gliding along, holding now and then; bounded, so a stuck run fails rather than hangs.
        var steps = 0
        while (plain.player.x < 40 * com.jaypetez.byrdman.core.Config.TILE && steps++ < 5_000) plain.step(if (steps < 3 || steps % 40 < 20) com.jaypetez.byrdman.core.Input.JUMP else com.jaypetez.byrdman.core.Input.NONE)
        check(plain.ride != null) { "the plain level's glider is on" }
        val flight = Game.stage(com.jaypetez.byrdman.core.Credits.STAGE_ID)
        val starts = com.jaypetez.byrdman.core.Credits.sectionStarts(flight.level)
        val bot = com.jaypetez.byrdman.core.Autopilot()
        renderer.showHud = false
        try {
            repeat(120) { renderer.onTick(plain); renderer.draw(canvas, plain, demo = false) }
            val base = Allocations.perFrame { renderer.draw(canvas, plain, demo = false) }
            for (k in listOf(0, 4, starts.size - 1)) {
                // Into section k, well past its start (the old sky's fade over).
                var n = 0
                while (flight.player.x < starts[k] + 20 * com.jaypetez.byrdman.core.Config.TILE && n++ < 20_000) flight.step(bot.decide(flight))
                repeat(120) { renderer.onTick(flight); renderer.draw(canvas, flight, demo = false) }
                val a = Allocations.perFrame { renderer.draw(canvas, flight, demo = false) }
                assertTrue("section $k drawn: ${renderer.creditsSectionDrawn}", renderer.creditsSectionDrawn == k)
                assertTrue("section $k: credits on screen", renderer.creditsLinesDrawn > 0 || k == starts.size - 1)
                assertTrue("the credits flight in section $k costs ${a - base} more bytes a frame ($a vs $base)", a - base < 16)
            }
        } finally {
            renderer.showHud = true
        }
    }

    @Test
    fun theCreditsResultsMakeTheirCreditsLineOncePerScreen() {
        // The credits flight's results (batch 40) for a Supporter Pack owner: the credits line with its
        // thank-you is made once for the screen, not every frame, and again only if the pack changes.
        val content = com.jaypetez.byrdman.core.Content.default
        val boss = requireNotNull(com.jaypetez.byrdman.ui.Progress.finalStageOf(content.stages))
        fun clear(id: String) = com.jaypetez.byrdman.core.StageResult(id, 1000, 40, 0, 3, 1, 0, 0)
        val menu = com.jaypetez.byrdman.ui.Menu(content, com.jaypetez.byrdman.ui.Progress().also { it.record(clear(boss)) })
        menu.setSupporter(com.jaypetez.byrdman.billing.Entitlement.OWNED)
        menu.finished(clear(com.jaypetez.byrdman.core.Credits.STAGE_ID))
        check((menu.screen as com.jaypetez.byrdman.ui.Screen.Results).credits != null) { "on the credits' results" }
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val before = renderer.creditsThanksBuilt
        repeat(30) { renderer.drawMenu(canvas, menu) }
        assertTrue("made once for 30 frames: ${renderer.creditsThanksBuilt - before}", renderer.creditsThanksBuilt - before == 1)
        assertTrue("the owner's thank-you: ${renderer.creditsThanksDrawn}", com.jaypetez.byrdman.ui.SupporterRules.CREDITS_THANKS in renderer.creditsThanksDrawn)
        // The pack goes (a refund) while the screen is on: the line is made again, without the thank-you.
        menu.setSupporter(com.jaypetez.byrdman.billing.Entitlement.NONE)
        repeat(30) { renderer.drawMenu(canvas, menu) }
        assertTrue("made again once: ${renderer.creditsThanksBuilt - before}", renderer.creditsThanksBuilt - before == 2)
        assertTrue("no thank-you now: ${renderer.creditsThanksDrawn}", com.jaypetez.byrdman.ui.SupporterRules.CREDITS_THANKS !in renderer.creditsThanksDrawn)
    }

    @Test
    fun thePracticeFlagAllocatesNothingPerFrame() {
        // A practice run with its flag dropped against the same run without one: the pole and pennant
        // (drawPracticeFlag) cost no garbage a frame. The flag is set each frame as GameView.onDraw
        // sets it (showPracticeFlag, or hidePracticeFlag), so the setting costs nothing either.
        // Without the HUD (its numbers are text).
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val g = Game.practice("1-1")
        repeat(120) { g.step(com.jaypetez.byrdman.core.Input.NONE) }
        check(g.practice)
        val x = g.player.x
        val y = g.player.y
        renderer.showHud = false
        try {
            val base = Allocations.perFrame { renderer.hidePracticeFlag(); renderer.draw(canvas, g, demo = false) }
            val a = Allocations.perFrame { renderer.showPracticeFlag(x, y); renderer.draw(canvas, g, demo = false) }
            assertTrue("the flag was drawn", renderer.practiceFlag != null)
            assertTrue("the practice flag costs ${a - base} more bytes a frame ($a vs $base)", a - base < 16)
        } finally {
            renderer.hidePracticeFlag()
            renderer.showHud = true
        }
    }

    @Test
    fun theTutorialPromptsAllocateNothingPerFrame() {
        // Every training prompt (#293): its panel, its hand (moving, and still with reduced motion),
        // its ripple rings, and the swipes' arrow, at several points of the loop. The control is no
        // garbage at all: a prompt frame is drawn over the held game, which the other tests cover.
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val steps = com.jaypetez.byrdman.ui.Tutorial.TRAINING
        check(steps.any { it.move == com.jaypetez.byrdman.ui.Move.SLIDE } && steps.any { it.move == com.jaypetez.byrdman.ui.Move.THROW }) { "the swipes, with their arrow" }
        try {
            for (still in listOf(false, true)) {
                renderer.reducedMotion = still
                for (step in steps) for (frame in listOf(5, 22, 40)) {
                    renderer.promptFrame = frame
                    val a = Allocations.perFrame { renderer.drawTutorial(canvas, step, leftHanded = false) }
                    assertTrue("the ${step.move} prompt at frame $frame (still $still) costs $a bytes a frame", a < 16)
                }
            }
        } finally {
            renderer.reducedMotion = false
            renderer.promptFrame = null
        }
    }

    @Test
    fun aWorldMapsIronCardsAllocateNothingPerFrame() {
        // World 1's stage cards with every stage at 3 stars (each card shows its Iron badge, its clock
        // badge and its target time, #153) against the same cards at 2 stars (none of them), drawn the
        // same way (one reflective call a card each, so the call's own cost cancels): the badges and
        // the target times cost no garbage a card a frame (#293). The cards alone: a 3-star map also
        // lays out an IRON button under each card, which is the menu's layout, not the card's drawing.
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val content = com.jaypetez.byrdman.core.Content.default
        val world1 = content.stages.map { it.id }.filter { com.jaypetez.byrdman.ui.Progress.worldOf(it) == 1 }
        fun map(stars: Int): com.jaypetez.byrdman.ui.Menu {
            val menu = com.jaypetez.byrdman.ui.Menu(content, com.jaypetez.byrdman.ui.Progress(world1.associateWith { stars }), com.jaypetez.byrdman.ui.Settings(tutorialDone = true))
            menu.press("play")
            while ((menu.screen as com.jaypetez.byrdman.ui.Screen.WorldMap).world > 1) menu.press("prevWorld")
            return menu
        }
        val iron = map(3)
        val plain = map(2)
        val cards = iron.buttons(1920f, 1080f).filter { it.id.startsWith("stage:") }
        check(cards.map { it.id } == plain.buttons(1920f, 1080f).filter { it.id.startsWith("stage:") }.map { it.id }) { "the same cards" }
        val draw = GameRenderer::class.java.getDeclaredMethod("drawButton", com.jaypetez.byrdman.draw.Canvas::class.java, com.jaypetez.byrdman.ui.Button::class.java, com.jaypetez.byrdman.ui.Menu::class.java, java.lang.Float.TYPE).apply { isAccessible = true }
        val u = 1080f / 100f
        renderer.drawMenu(canvas, plain)
        renderer.cardTargets.clear()
        val base = Allocations.perFrame { renderer.onAndroid(canvas) { c -> for (b in cards) draw.invoke(renderer, c, b, plain, u) } }
        assertTrue("no target times at 2 stars: ${renderer.cardTargets}", renderer.cardTargets.isEmpty())
        val a = Allocations.perFrame { renderer.onAndroid(canvas) { c -> for (b in cards) draw.invoke(renderer, c, b, iron, u) } }
        assertTrue("every card shows its target time: ${renderer.cardTargets}", world1.all { it in renderer.cardTargets })
        assertTrue("${cards.size} Iron cards with target times cost ${a - base} more bytes a frame ($a vs $base)", a - base < 16)
    }

    @Test
    fun theIronBadgeAllocatesNothingPerFrame() {
        // A stage card's Iron badge against its clock badge, drawn the same way (one reflective call
        // each, so the call's own cost cancels): the shield costs no garbage a card a frame.
        val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))
        val f = java.lang.Float.TYPE
        val b = java.lang.Boolean.TYPE
        val iron = GameRenderer::class.java.getDeclaredMethod("ironBadge", com.jaypetez.byrdman.draw.Canvas::class.java, f, f, f, b).apply { isAccessible = true }
        val clock = GameRenderer::class.java.getDeclaredMethod("clockBadge", com.jaypetez.byrdman.draw.Canvas::class.java, f, f, f, b).apply { isAccessible = true }
        val ec = renderer.androidFrame.canvas
        val args = arrayOf<Any>(ec, 100f, 100f, 20f, true)
        val base = Allocations.perFrame { renderer.onAndroid(canvas) { clock.invoke(renderer, *args) } }
        val a = Allocations.perFrame { renderer.onAndroid(canvas) { iron.invoke(renderer, *args) } }
        assertTrue("one Iron badge costs ${a - base} more bytes a frame than a clock badge ($a vs $base)", a - base < 16)
    }
}
