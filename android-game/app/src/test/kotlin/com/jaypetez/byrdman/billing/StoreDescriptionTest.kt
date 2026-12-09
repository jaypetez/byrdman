package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.ui.FullFlightRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Full Flight description the owner types into Play Console (PUBLISHING.md and the
 * play-console walkthrough) must say only what the purchase unlocks: a parent must not pay for
 * something their child already has free (seasonal events, #155).
 */
class StoreDescriptionTest {
    /** The repo root, from the app module (Gradle), android-game, or the repo itself. */
    private val root = listOf(File("../.."), File(".."), File("."))
        .first { File(it, "android-game/PUBLISHING.md").isFile }

    private fun description(path: String, line: (String) -> String?): String {
        val text = File(root, path).readLines()
        return text.firstNotNullOfOrNull(line) ?: error("no Full Flight description in $path")
    }

    private val publishing = description("android-game/PUBLISHING.md") {
        Regex("""Description: "(Unlocks [^"]*)"""").find(it)?.groupValues?.get(1)
    }
    private val walkthrough = description(".claude/skills/play-console/walkthroughs/03-in-app-products.md") {
        it.trim().takeIf { t -> t.startsWith("Unlocks ") }
    }

    @Test
    fun `the Play Console description is the same in both places`() {
        assertEquals(publishing, walkthrough)
    }

    @Test
    fun `the Play Console description sells nothing that is free`() {
        assertFalse(FullFlightRules.Feature.SEASONAL_EVENT.needsFullFlight)
        assertFalse(publishing, publishing.contains("event", ignoreCase = true))
        assertTrue(publishing, publishing.contains("remix"))
        // World 3's first stage is free (#277): the description doesn't sell all of World 3.
        assertFalse(publishing, publishing.contains("Worlds 3 to 10"))
        assertTrue(publishing, publishing.contains("its first stage is free"))
    }
}
