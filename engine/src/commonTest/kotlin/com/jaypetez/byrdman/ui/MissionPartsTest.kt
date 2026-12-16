package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** A mission too long for its card's row, in two parts ([GoalsLayout.missionParts], #142, #147): nothing it asks for is lost. */
class MissionPartsTest {
    private fun parts(d: MissionDef) = GoalsLayout.missionParts(d.text(d.goal), d.kind.singleRun)

    /** The two whose own words are too long on the smallest card: [theLongMissionsReadAsTheyShould] holds theirs. */
    private val reworded = setOf("Finish a stage without damage (one run, no assists)", "Find every feather of one colour in a stage")

    private fun partsOf(text: String) = parts(Goals.POOL.single { it.text(it.goal) == text })

    @Test
    fun everyMissionKeepsItsWordsInTwoParts() {
        for (d in Goals.POOL) {
            val text = d.text(d.goal)
            val (short, rest) = parts(d)
            assertTrue("$text: $short", short.length <= text.length && short.isNotEmpty())
            if (d.kind.singleRun) assertTrue("$text says it takes one run: $rest", "one run" in rest)
            if ("no assists" in text) assertTrue("$text: $rest", "no assists" in rest)
            if (text in reworded) continue
            // Every word of the mission, in order, but for its brackets.
            assertTrue("$text: $short | $rest", "$short $rest".startsWith(text.replace("(", "").replace(")", "")))
        }
    }

    @Test
    fun theLongMissionsReadAsTheyShould() {
        assertEquals("Finish a stage, no damage" to "one run, no assists", partsOf("Finish a stage without damage (one run, no assists)"))
        assertEquals("Find every feather in a stage" to "of one colour, in one run", partsOf("Find every feather of one colour in a stage"))
        assertEquals("Get every big coin in a stage" to "one run", partsOf("Get every big coin in a stage (one run)"))
        assertEquals("Finish 3 stages" to "in ${Words.badgeWorld(1)}", partsOf("Finish 3 stages in ${Words.badgeWorld(1)}"))
        assertEquals("Jump 100 times" to "adds up over runs", partsOf("Jump 100 times"))
    }
}
