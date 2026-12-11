package com.jaypetez.byrdman.draw.gpu

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.FixedTextMeasurer
import com.jaypetez.byrdman.draw.JvmImages
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * #33: turning a frame into triangles ([GpuBuilder]) allocates nothing once warmed up, so the iOS app's
 * frame stays as allocation-free as the renderer's (RendererAllocationTest; Kotlin/Native's GC is a
 * mark and sweep with no young generation). Busy stages, the darkness's layer (8-2), the Reef (9-1) and
 * the last boss are played by the autopilot; only the builder's share of each frame is counted. This
 * JVM runs C1 only (engine/build.gradle.kts), so escape analysis can't hide an allocation.
 */
class GpuAllocationTest {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    init {
        DrawPlatform.text = FixedTextMeasurer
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

    private fun scenes(): List<Pair<Int, Game>> = listOf(
        1 to playTo(Game.stage("1-2"), 600) { it.tick > 120 },
        8 to playTo(Game.stage("8-2"), 600) { it.tick > 120 },
        9 to playTo(Game.stage("9-1"), 600) { it.tick > 120 },
        10 to playTo(Game.practice("10-5", 2), 60 * 200) { g -> g.boss != null && g.enemyShots.isNotEmpty() },
    )

    private fun pass(renderer: GameRenderer, canvas: Canvas, builder: GpuBuilder): List<String> {
        val bot = Autopilot()
        val report = ArrayList<String>()
        for ((world, g) in scenes()) {
            renderer.reset()
            renderer.theme = TileArt.forWorld(world)
            var bytes = 0L
            for (t in 0 until TICKS) {
                if (g.phase != Phase.FINISHED) g.step(bot.decide(g))
                renderer.onTick(g)
                canvas.begin(1920, 1080)
                renderer.draw(canvas, g, demo = false, fraction = 0.5f)
                val before = threads.currentThreadAllocatedBytes
                builder.build(canvas.list)
                val cost = threads.currentThreadAllocatedBytes - before
                if (t >= WARM_UP) bytes += cost
            }
            report += "${g.stageId}: $bytes B over ${TICKS - WARM_UP} frames"
        }
        return report
    }

    @Test
    fun buildingAFrameAllocatesNothingAfterWarmUp() {
        val renderer = GameRenderer(JvmImages)
        val canvas = Canvas()
        val atlas = GpuAtlas()
        val builder = GpuBuilder(atlas)
        val prev = DrawPlatform.release
        DrawPlatform.release = { atlas.release(it) }
        try {
            pass(renderer, canvas, builder)
            val report = pass(renderer, canvas, builder)
            println(report.joinToString("; "))
            assertEquals(emptyList(), report.filter { !it.contains(": 0 B over") }, "the GPU builder allocated after warm-up")
            assertEquals(0, builder.skipped)
        } finally {
            DrawPlatform.release = prev
        }
    }

    companion object {
        const val TICKS = 400
        const val WARM_UP = 100
    }
}
