package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Button
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import kotlinx.datetime.LocalDate
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #30: the renderer and its draw list allocate nothing a frame once warmed up. Busy stages are played
 * by the autopilot, and for each tick the renderer's whole share of a frame (its effects for the tick,
 * then the frame recorded into the draw list, HUD included) is counted on this thread. The sim's own
 * step is not counted. This JVM runs C1 only (engine/build.gradle.kts): no escape analysis, so an iterator,
 * a boxed key or a lambda counts here as it would on Android, whose runtime removes few.
 *
 * Warm-up is a first pass over every scene (classes load, sprites and backdrops are cut, a ride's
 * first frame builds its pose table), then the first [WARM_UP] frames of each scene in the second
 * pass, which plays the same runs again: every frame after that must cost 0 bytes.
 *
 * It fails on the renderer as it was before the draw list: HUD numbers built as strings each frame,
 * boxed entity keys in the sim's maps (#23), a Box a frame for the boss, an object per particle,
 * iterators over the game's events, spots and shots, the world's number cut from the stage id.
 */
class RendererAllocationTest {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    private fun allocated(): Long = threads.currentThreadAllocatedBytes

    private class Scene(val name: String, val world: Int, val game: Game) {
        /** The menu over a run: GameView draws it (its pause button) on every playing frame. */
        val menu = Menu(Content.default, Progress(), Settings(tutorialDone = true), { 0L }, { LocalDate(2026, 3, 3) }).also {
            it.press("play")
            it.press("stage:1-1")
            check(it.screen is Screen.Playing) { "playing: ${it.screen}" }
        }
    }

    private fun playTo(g: Game, limit: Int, cond: (Game) -> Boolean): Game {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            check(n++ < limit && g.phase != Phase.FINISHED) { "never got there in ${g.stageId}" }
            g.step(bot.decide(g))
        }
        return g
    }

    /** Busy stages: coins and critters, rocks, divers and tumbleweeds (#23), water, the Moon, the tower and its King. */
    private fun scenes(): List<Scene> = listOf(
        Scene("1-2", 1, playTo(Game.stage("1-2"), 600) { it.tick > 120 }),
        Scene("4-3", 4, playTo(Game.stage("4-3"), 600) { it.tick > 120 }),
        Scene("8-2", 8, playTo(Game.stage("8-2"), 600) { it.tick > 120 }),
        Scene("9-1", 9, playTo(Game.stage("9-1"), 600) { it.tick > 120 }),
        Scene("10-3", 10, playTo(Game.stage("10-3"), 600) { it.tick > 120 }),
        Scene("10-5 king", 10, playTo(Game.practice("10-5", 2), 60 * 200) { g -> g.boss != null && g.enemyShots.isNotEmpty() }),
    )

    /** Plays every scene for [TICKS] ticks, drawing each; returns what each cost after its warm-up, and where. */
    private fun pass(renderer: GameRenderer, canvas: Canvas): List<String> {
        val bot = Autopilot()
        val report = ArrayList<String>()
        for (s in scenes()) {
            val g = s.game
            renderer.reset()
            renderer.theme = com.jaypetez.byrdman.art.TileArt.forWorld(s.world)
            var bytes = 0L
            val at = ArrayList<String>()
            for (t in 0 until TICKS) {
                if (g.phase != Phase.FINISHED) g.step(bot.decide(g))
                val before = allocated()
                renderer.onTick(g)
                canvas.begin(1920, 1080)
                renderer.draw(canvas, g, demo = false, fraction = 0.5f)
                renderer.drawMenu(canvas, s.menu)
                val cost = allocated() - before
                if (t >= WARM_UP && cost > 0) {
                    bytes += cost
                    if (at.size < 5) at += "tick ${g.tick}: $cost B"
                }
            }
            report += "${s.name}: $bytes B over ${TICKS - WARM_UP} frames $at"
        }
        return report
    }

    @Test
    fun aBusyStageAllocatesNothingAFrameAfterWarmUp() {
        val renderer = GameRenderer(JvmImages)
        val canvas = Canvas()
        pass(renderer, canvas)
        val report = pass(renderer, canvas)
        println(report.joinToString("; "))
        val costly = report.filter { !it.contains(": 0 B over") }
        assertEquals(emptyList(), costly, "the renderer allocated after warm-up")
    }

    @Test
    fun theCounterSeesAnAllocation() {
        var sink: Any? = null
        val before = allocated()
        sink = IntArray(4)
        val cost = allocated() - before
        assertTrue(cost >= 16, "an IntArray(4) is counted ($cost B)")
        assertTrue(sink != null)
    }


    @Test
    fun aNarrowedToastAllocatesOnlyItsBox() {
        // #112 review: on an event day the title has no free full-width row, and the toast's gap
        // search ran filter, sortedBy, pairs and list joins per row, every frame the toast was up.
        val menu = Menu(Content.default, Progress(mapOf("0-1" to 1)), Settings(tutorialDone = true), { 0L }, { LocalDate(2027, 12, 15) })
        val w = 1920f
        val h = 1080f
        val toastW = w - 8 * h / 100
        val avoids = GoalsLayout.toastAvoids(menu, w, h)
        val box = GoalsLayout.toastBox(avoids, w, h, toastW, playing = false)
        assertTrue(box.right - box.left < toastW - 1f, "the event-day title narrows a full-width toast: $box")
        var sink: Any? = null
        repeat(2000) { sink = GoalsLayout.toastBox(avoids, w, h, toastW, playing = false) }
        val before = allocated()
        sink = Button("toast", 1f, 2f, 3f, 4f, enabled = false)
        val one = allocated() - before
        val from = allocated()
        sink = GoalsLayout.toastBox(avoids, w, h, toastW, playing = false)
        val cost = allocated() - from
        assertTrue(sink != null)
        assertTrue(cost <= one, "a narrowed toast's box cost $cost B; the box alone is $one B")
    }

    companion object {
        const val TICKS = 600
        const val WARM_UP = 120
    }
}
