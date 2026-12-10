package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * The launch renames (#152 worlds, #139 the World 6 boss): what players read changed, and nothing
 * a save or a ghost keys on did.
 */
class RenamesTest {
    @Test
    fun `every world's display name is pinned`() {
        // This table is the owner's decision on #152: change it only with a new decision.
        val expected = listOf(
            "Training", "Buttercup Meadows", "Whispering Woods", "Snowy Peaks", "Desert Canyon", "Mount Magma",
            "Sky Castle", "Night City", "Bubble Reef", "Moonbeam Craters", "Clockwork Tower",
        )
        val menu = Menu(Content.default, Progress())
        val worlds = Content.default.stages.map { Progress.worldOf(it.id) }.distinct().sorted()
        assertEquals("one name per world the game has", (0..10).toList(), worlds)
        assertEquals(expected, worlds.map(menu::worldName))
        assertEquals(expected, worlds.map(Words::worldName))
    }

    @Test
    fun `no player-facing text uses an old world name`() {
        val old = Regex("""\b(Meadow|Forest|Volcano|Coral Reef|Moon)\b""")
        // Stage titles such as "Meadow Path" and "Moon Base" are stage names, not world names, and
        // badge names ("Meadow Master") are names too: the descriptions are what name a world.
        for (a in Goals.ACHIEVEMENTS) {
            val text = a.text.replace(Words.NO_BREAK, ' ').replace(Regex("""Buttercup Meadows|Moonbeam Craters"""), "")
            assertFalse("badge ${a.id} names an old world: ${a.text}", old.containsMatchIn(text))
        }
        // The world missions (launch batch 13) name their world too.
        val worldMissions = Goals.POOL.filter { it.kind == MissionKind.WORLD_STAGES }
        assertEquals((1..10).toList(), worldMissions.map { it.world })
        for (m in worldMissions) {
            assertEquals("Finish ${m.goal} stages in ${Words.worldName(m.world)}", m.text(m.goal).replace(Words.NO_BREAK, ' '))
        }
        val menu = Menu(Content.default, Progress())
        for (id in listOf("endless", "zen", "remix")) {
            val hint = menu.lockedHint(id) ?: continue
            assertFalse("$id's hint names an old world: $hint", old.containsMatchIn(hint.replace("Buttercup Meadows", "")))
        }
    }

    @Test
    fun `a world's 3-star badge names the world whole so a card never wraps inside its name`() {
        val threeStar = mapOf(
            "training3" to 0, "meadow3" to 1, "forest3" to 2, "peak3" to 3, "dune4" to 4, "volcano5" to 5,
            "sky6" to 6, "night7" to 7, "reef8" to 8, "moon9" to 9, "clock10" to 10,
        )
        for ((id, world) in threeStar) {
            val text = Goals.ACHIEVEMENTS.single { it.id == id }.text
            assertEquals("3 stars on all of ${Words.worldName(world).replace(' ', Words.NO_BREAK)}", text)
            // The card wraps between words (GoalsLayout.wrap): the name is one word to it.
            val words = text.split(' ')
            assertEquals("$id: ${Words.worldName(world)} is one word", Words.worldName(world), words.last().replace(Words.NO_BREAK, ' '))
            val lines = GoalsLayout.wrap(text, 17f, 2) { it.length.toFloat() }
            assertEquals("$id wraps before the name", Words.worldName(world), lines.last().replace(Words.NO_BREAK, ' '))
        }
    }

    @Test
    fun `the World 6 boss is the Thunder Hawk everywhere a player reads it`() {
        val stage = Content.default.stages.single { it.id == "6-5" }
        assertEquals("The Thunder Hawk", stage.name)
        val eagle = Regex("""storm eagle""", RegexOption.IGNORE_CASE)
        for (s in Content.default.stages) assertFalse("stage ${s.id} says Storm Eagle", eagle.containsMatchIn(s.name))
        for (a in Goals.ACHIEVEMENTS) {
            assertFalse("badge ${a.id} says Storm Eagle", eagle.containsMatchIn(a.name + " " + a.text))
        }
        // The badge keeps its id: saves and Full Flight's world badges key on "eagle".
        val badge = Goals.ACHIEVEMENTS.single { it.id == "eagle" }
        assertEquals("Beat the Thunder Hawk", badge.text)
        // World 3's boss keeps its name: the owner chose to keep two hawks (#139).
        assertEquals("The Snow Hawk", Content.default.stages.single { it.id == "3-5" }.name)
    }

    @Test
    fun `badge ids and their save bits are unchanged by the renames`() {
        val ids = Goals.ACHIEVEMENTS.map { it.id }
        for (id in listOf("meadow3", "forest3", "volcano5", "eagle", "reef8", "moon9", "hawk")) {
            assertTrue("$id is still a badge", id in ids)
        }
        // A badge is a save bit by its place in the list: these places must never move.
        assertEquals(2, ids.indexOf("meadow3"))
        assertEquals(3, ids.indexOf("forest3"))
    }
}
