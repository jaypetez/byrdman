package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Box
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Entity
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batch 15: every boss has its own art, drawn big round its unchanged box and clear of the HUD (#164, #224, #215). */
class BossLooksTest {
    private val t = Config.TILE
    private val bosses = listOf(
        EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK, EntityKind.VULTURE, EntityKind.PHOENIX,
        EntityKind.STORM_EAGLE, EntityKind.BAT, EntityKind.CRAB, EntityKind.UFO, EntityKind.CROW_KING,
    )

    @Test
    fun `every boss has a look, in world order, its frames one size and every pixel in its palette`() {
        assertEquals(bosses, BossLooks.ALL.map { it.kind })
        for (look in BossLooks.ALL) {
            for (f in look.frames) {
                assertEquals("${look.kind} frame width", look.pixelsWide, f[0].length)
                assertEquals("${look.kind} frame height", look.pixelsHigh, f.size)
                assertTrue("${look.kind} rows all one width", f.all { it.length == look.pixelsWide })
                assertEquals("${look.kind} pixels", look.pixelsWide * look.pixelsHigh, look.pixels(f).size)
            }
        }
    }

    @Test
    fun `the crow, the owl and the snow hawk each have their own art, not the pack's flyer`() {
        // #164: all three were the flyer's frames (24, 25, 26) at three sizes.
        for (k in listOf(EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK)) {
            assertTrue("$k is drawn from BossSprites", TileArt.bossSprite(k))
            assertTrue("$k borrows no character frames", TileArt.character(k).isEmpty())
        }
        val firsts = listOf(EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK).map { BossLooks.of(it).frames[0] }
        assertEquals("three different pictures", 3, firsts.toSet().size)
        // Two frames each (a wing beat), and they differ.
        for (k in listOf(EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK)) {
            val f = BossLooks.of(k).frames
            assertEquals(2, f.size)
            assertNotEquals("$k beats its wings", f[0], f[1])
        }
    }

    @Test
    fun `every boss is drawn at least as big as World 1's crow, and bigger than its box`() {
        // #224: the crab, the UFO and the King were drawn exactly their 30 x 24 box.
        val crow = BossLooks.of(EntityKind.CROW).width
        assertTrue("the crow is 40 across or more: $crow", crow >= 40f)
        for (look in BossLooks.ALL) {
            assertTrue("${look.kind} is ${look.width} wide, under the crow's $crow", look.width >= crow)
            assertTrue("${look.kind} wider than its box", look.width > Config.BOSS_W)
            assertTrue("${look.kind} as tall as its box (the bat is wide, not tall)", look.height >= Config.BOSS_H)
        }
    }

    @Test
    fun `a boss's picture surrounds its box, reaching left no further than its heart dots`() {
        val box = Box(100f, 50f, Config.BOSS_W, Config.BOSS_H)
        for (look in BossLooks.ALL) {
            val left = look.left(box)
            val bottom = look.bottom(box)
            assertTrue("${look.kind} covers its box", left <= box.x && left + look.width >= box.x + box.w && bottom <= box.y && bottom + look.height >= box.top)
            assertTrue("${look.kind} reaches ${box.x - left} left of its box", box.x - left <= Config.BOSS_HEARTS_LEFT)
            // Every flyer reaches no higher past its box than its dots do; the crab stands on the sand, its
            // feet on the box's bottom (the sweep below checks it never comes near the corner).
            if (!look.onGround) assertTrue("${look.kind} reaches ${bottom + look.height - box.top} above its box", bottom + look.height - box.top <= Config.BOSS_HEARTS_UP)
        }
        assertTrue(BossLooks.of(EntityKind.CRAB).onGround)
        assertEquals("the crab stands on its box's bottom", box.y, BossLooks.of(EntityKind.CRAB).bottom(box))
    }

    @Test
    fun `the crab's heart dots stay under the HUD margin, and core's fairness sweep checks the same row`() {
        // The renderer draws them from these; BossFairnessTest's HUD-corner sweep counts on BOSS_HEARTS_UP.
        assertTrue(
            "crab dots reach ${BossLooks.CRAB_DOTS_UP + BossLooks.CRAB_DOT_R} over the box, past ${Config.BOSS_HEARTS_UP}",
            BossLooks.CRAB_DOTS_UP + BossLooks.CRAB_DOT_R <= Config.BOSS_HEARTS_UP,
        )
        // Its hand copy in :core (which can't see :androidApp) is the same row.
        val fairness = listOf("../core", "core").map { java.io.File(it, "src/commonTest/kotlin/com/jaypetez/byrdman/core/BossFairnessTest.kt") }.first { it.isFile }.readText()
        val row = "EntityKind.CRAB -> DotRow(null, 3.2f, ${BossLooks.CRAB_DOT_R}f, ${BossLooks.CRAB_DOTS_UP}f)"
        assertTrue("BossFairnessTest's crab row is `$row`", row in fairness)
    }

    @Test
    fun `no boss's picture ever flies into the HUD's top-left corner`() {
        // As BossFairnessTest's sweep for the box and its dots (#215), here for the bigger pictures.
        val viewTop = Config.VIEW_ROWS * t
        val px = 500f
        val camX = px - Config.PLAYER_W / 2 - Config.PLAYER_SCREEN_X
        fun clear(kind: EntityKind, b: Box, at: String) {
            val look = BossLooks.of(kind)
            val left = look.left(b) - camX
            val top = look.bottom(b) + look.height
            assertFalse("$kind's picture in the HUD corner at $at: x $left, top $top", left < Config.HUD_CORNER_W && top > viewTop - Config.HUD_CORNER_H)
        }
        for (kind in bosses - EntityKind.CROW_KING) {
            val p = Motion.pattern(kind)
            for (tick in 0 until 2 * p.period) clear(kind, Motion.bossBox(Entity(0, kind, 0f, 4 * t), tick, px), "tick $tick")
        }
        for (phase in Motion.CROW_KING.phases.indices) {
            val q = Motion.CROW_KING.phases[phase]
            for (tick in 0 until 2 * q.period) clear(EntityKind.CROW_KING, Motion.bossBox(Entity(0, EntityKind.CROW_KING, 0f, 4 * t), tick, px, phase), "phase $phase tick $tick")
        }
    }
}
