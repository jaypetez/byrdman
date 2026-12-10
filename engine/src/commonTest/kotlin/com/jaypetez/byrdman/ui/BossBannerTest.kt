package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** Batch 15 (#207): a boss stage shows its name as the boss wakes. */
class BossBannerTest {
    @Test
    fun `every boss stage's banner as the renderer looks it up is its name from the stage list`() {
        val content = Content.default
        // Each world's boss stage, looked up by id as the renderer does: its own name (not a
        // neighbour's), in capitals. Names come from stages.txt, so a rename there needs no change here.
        for (world in 1..10) {
            val id = "$world-5"
            val name = content.stage(id).name
            assertTrue("$id has a name", name.isNotBlank())
            assertEquals(id, name.uppercase(), BossBanner.forStage(content, id))
        }
        // A stage the list doesn't have, or one with no name, shows no banner (never a blank strip).
        assertEquals("", BossBanner.forStage(content, "99-5"))
        val unnamed = Content(content.chunks, content.stages.map { if (it.id == "6-5") it.copy(name = "") else it })
        assertEquals("", BossBanner.forStage(unnamed, "6-5"))
    }

    @Test
    fun `it fades in and out over two and a half seconds of the fight and never shows outside one`() {
        assertEquals(0, BossBanner.alpha(-1, false))
        assertTrue(BossBanner.alpha(0, false) in 1..254)
        assertEquals(255, BossBanner.alpha(BossBanner.FADE_TICKS, false))
        assertEquals(255, BossBanner.alpha(BossBanner.SHOW_TICKS / 2, false))
        assertTrue(BossBanner.alpha(BossBanner.SHOW_TICKS - 1, false) in 1..254)
        assertEquals(0, BossBanner.alpha(BossBanner.SHOW_TICKS, false))
        // Never brighter then dimmer then brighter: up, hold, down.
        val a = (0 until BossBanner.SHOW_TICKS).map { BossBanner.alpha(it, false) }
        val peak = a.indexOf(255)
        assertTrue(a.take(peak + 1).zipWithNext().all { (x, y) -> y >= x })
        assertTrue(a.drop(peak).zipWithNext().all { (x, y) -> y <= x })
        // With reduced motion: no fade, whole then gone.
        assertEquals(255, BossBanner.alpha(0, true))
        assertEquals(0, BossBanner.alpha(BossBanner.SHOW_TICKS, true))
    }
}
