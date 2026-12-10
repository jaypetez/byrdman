package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import org.junit.Assert.assertTrue
import org.junit.Test

/** BossLooksTest's check against :core's test source (a file read, so JVM only). */
class BossLooksFilesTest {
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
}
