package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.FixedTextMeasurer
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.draw.gpu.GpuAtlas
import com.jaypetez.byrdman.draw.gpu.GpuBuilder
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The iOS app's frame outside the sim (#33): the host's draw (renderer, menus, bars), the GPU build
 * and reading the sound and haptics cues (#36)
 * allocate nothing once warm, on the busiest stages, played as the frame-time runs play them (the
 * autopilot's inputs worked out first, [GameHost.startStageReplayed]). The sim's own step is not counted
 * here: :core's allocation is its own matter.
 */
class GameHostAllocationTest {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    @Test
    fun theHostsDrawAndTheGpuBuildAllocateNothingAFrame() {
        val report = ArrayList<String>()
        for ((id, boss) in listOf("10-5" to true, "3-5" to true, "7-2" to false, "8-2" to false)) {
            val h = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true)))
            h.layout(2556, 1179, 3f)
            h.autopilotEnabled = true
            val b = GpuBuilder(GpuAtlas())
            // Two passes over the same run (it is replayed, so they are the same frames): the first warms up
            // (classes, sprites, buffers grown to the run's busiest frame), the second must cost nothing after its first frame.
            var bytes = 0L
            for (pass in 0 until 2) {
                h.startStageReplayed(id, boss, 2000)
                repeat(600) {
                    h.step(1)
                    val before = threads.currentThreadAllocatedBytes
                    h.draw(1f)
                    b.build(h.canvas.list, h.bandOriginX, h.bandOriginY, 2556, 1179, h.bandScale)
                    // What the app reads for sound and haptics after each frame (#36), then clears.
                    var heard = h.musicVolume + h.sfxVolume + (h.music()?.ordinal ?: -1) + (h.cues.buzz?.ordinal ?: 0)
                    for (i in 0 until h.cues.soundCount) heard += h.cues.sound(i).length
                    h.cues.clear()
                    if (heard < -10f) error("unreachable")
                    if (pass == 1 && it > 0) bytes += threads.currentThreadAllocatedBytes - before
                }
            }
            assertTrue(h.menu.screen is Screen.Playing, "$id: still playing")
            if (bytes > 0) report += "$id: $bytes bytes over 600 frames"
        }
        assertEquals(emptyList(), report)
    }

    @Test
    fun aReplayedStagePlaysTheAutopilotsRun() {
        // Worked out first, then played back: the same run as the autopilot playing live.
        val live = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true)))
        live.autopilotEnabled = true
        live.startStage("7-2")
        val replayed = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true)))
        replayed.autopilotEnabled = true
        replayed.startStageReplayed("7-2", false, 900)
        live.step(900)
        replayed.step(900)
        assertEquals(live.game.player.x, replayed.game.player.x)
        assertEquals(live.game.player.y, replayed.game.player.y)
        assertEquals(live.game.tick, replayed.game.tick)
    }
}
