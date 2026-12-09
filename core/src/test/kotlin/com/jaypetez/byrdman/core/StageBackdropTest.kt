package com.jaypetez.byrdman.core

import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Stage backdrops: one named set per stage, declared in `stages.txt`, drawing only. */
class StageBackdropTest {
    private val content = Content.default

    private fun worldOf(id: String) = id.substringBefore('-').toInt()

    private fun load(path: String) = Content::class.java.classLoader.getResourceAsStream(path)!!.use { it.readBytes().decodeToString() }

    @Test
    fun `every stage names a backdrop that exists`() {
        val text = load("levels/stages.txt")
        val headers = text.lines().count { it.startsWith("===") }
        val lines = text.lines().count { it.startsWith("backdrop:") }
        assertEquals(53, content.stages.size)
        assertEquals(headers, lines, "a backdrop: line for every stage")
        for (s in content.stages) assertTrue(s.backdrop in StageBackdrop.NAMES, "${s.id}: ${s.backdrop}")
        // The lines were really read: the stages don't all fall back to the default.
        assertTrue(content.stages.count { it.backdrop != StageBackdrop.DEFAULT } >= 32)
        // The desert has its own five sets, one per stage.
        assertEquals(
            listOf("dunes", "oasis", "canyon_walls", "mesa", "vulture_roost"),
            content.stages.filter { it.id.startsWith("4-") }.map { it.backdrop },
        )
        // So has the volcano.
        assertEquals(
            listOf("lava_fields", "obsidian_cliffs", "smoking_cone", "magma_cave", "phoenix_nest"),
            content.stages.filter { it.id.startsWith("5-") }.map { it.backdrop },
        )
        // And the sky castle.
        assertEquals(
            listOf("cloud_sea", "floating_isles", "castle_towers", "storm_front", "eagle_spire"),
            content.stages.filter { it.id.startsWith("6-") }.map { it.backdrop },
        )
        // And the night city: a skyline, rooftops, alleys, the neon district and the bat's bell tower.
        assertEquals(
            listOf("city_skyline", "rooftops", "alleys", "neon_district", "bell_tower"),
            content.stages.filter { it.id.startsWith("7-") }.map { it.backdrop },
        )
        // And the coral reef: sunlit shallows, a kelp forest, a coral garden, the deep reef and the crab's cove.
        assertEquals(
            listOf("sunlit_reef", "kelp_forest", "coral_garden", "deep_reef", "crab_cove"),
            content.stages.filter { it.id.startsWith("8-") }.map { it.backdrop },
        )
        // And the Moon (batch 38): an Earth-rise, crater plains, star fields, a lunar base and the UFO's sky.
        assertEquals(
            listOf("earthrise", "crater_plains", "star_fields", "lunar_base", "ufo_sky"),
            content.stages.filter { it.id.startsWith("9-") }.map { it.backdrop },
        )
        // Names are unique and tidy.
        assertEquals(StageBackdrop.NAMES.size, StageBackdrop.NAMES.toSet().size)
        for (n in StageBackdrop.NAMES) assertTrue(Regex("[a-z_]+").matches(n), n)
        assertTrue(StageBackdrop.DEFAULT in StageBackdrop.NAMES)
        assertTrue(StageBackdrop.NAMES.containsAll(StageBackdrop.ENDLESS))
        assertTrue(StageBackdrop.NAMES.containsAll(StageBackdrop.DAILY))
    }

    @Test
    fun `no two stages in a world share their backdrop and time of day`() {
        for ((world, stages) in content.stages.groupBy { worldOf(it.id) }) {
            val pairs = stages.map { it.backdrop to it.look.time }
            assertEquals(pairs.size, pairs.toSet().size, "world $world: ${stages.map { "${it.id}=${it.backdrop}/${it.look.time}" }}")
            // Stronger: every stage of a world has its own backdrop.
            assertEquals(stages.size, stages.map { it.backdrop }.toSet().size, "world $world: ${stages.map { "${it.id}=${it.backdrop}" }}")
        }
        // And all 18 stages have their own.
        assertEquals(content.stages.size, content.stages.map { it.backdrop }.toSet().size)
    }

    @Test
    fun `endless zen and daily get a backdrop by seed`() {
        assertEquals(content.backdropFor("endless", 42), content.backdropFor("endless", 42))
        assertEquals(StageBackdrop.ENDLESS.toSet(), (0L until 200L).map { content.backdropFor("endless", it) }.toSet())
        assertEquals(StageBackdrop.DAILY.toSet(), (20261101..20261130).map { content.backdropFor(Daily.STAGE_ID, Daily.seed(it)) }.toSet())
        // Zen runs an Endless level: same stage id, same pick.
        assertEquals("endless", Game.zen(7).stageId)
        assertEquals(content.stage("2-4").backdrop, content.backdropFor("2-4", 0))
        assertEquals(StageBackdrop.DEFAULT, content.backdropFor(Game.CUSTOM, 0))
        // Backdrop and sky aren't locked together: over many seeds, more pairs than either list alone.
        val pairs = (0L until 300L).map { content.backdropFor("endless", it) to content.lookFor("endless", it) }.toSet()
        assertTrue(pairs.size > StageBackdrop.ENDLESS.size, "${pairs.size} pairs")
    }

    @Test
    fun `the backdrop line parses and bad ones are rejected`() {
        val chunks = "=== start\n..\n##\n"
        val c = Content.parse(
            chunks,
            "=== 1-1 A\nbackdrop: lakeside\nlook: night storm\nstart start\n" +
                "=== 1-2 B\nlook: dawn fog\nbackdrop:  ruins \nstart\n" +
                "=== 1-3 C\nstart\n",
        )
        assertEquals("lakeside", c.stage("1-1").backdrop)
        assertEquals(StageLook(TimeOfDay.NIGHT, Weather.STORM), c.stage("1-1").look)
        assertEquals(listOf("start", "start"), c.stage("1-1").chunks)
        assertEquals("ruins", c.stage("1-2").backdrop)
        assertEquals(StageLook(TimeOfDay.DAWN, Weather.FOG), c.stage("1-2").look)
        assertEquals(StageBackdrop.DEFAULT, c.stage("1-3").backdrop)
        for (bad in listOf(
            // Unknown, empty, two names, wrong case.
            "=== 1-1 A\nbackdrop: moon_base\nstart\n",
            "=== 1-1 A\nbackdrop:\nstart\n",
            "=== 1-1 A\nbackdrop: lakeside ruins\nstart\n",
            "=== 1-1 A\nbackdrop: Lakeside\nstart\n",
            // Duplicate.
            "=== 1-1 A\nbackdrop: lakeside\nbackdrop: ruins\nstart\n",
            "=== 1-1 A\nbackdrop: lakeside\nlook: noon none\nbackdrop: lakeside\nstart\n",
            // Misplaced: after the chunks.
            "=== 1-1 A\nstart\nbackdrop: lakeside\n",
            "=== 1-1 A\nlook: noon none\nstart\nbackdrop: lakeside\nstart\n",
        )) assertFailsWith<IllegalArgumentException>(bad) { Content.parse(chunks, bad) }
    }

    /** Stages text with [id]'s backdrop replaced by [name]. */
    private fun withBackdrop(id: String, name: String): Content {
        val lines = load("levels/stages.txt").lines().toMutableList()
        val header = lines.indexOfFirst { it.startsWith("=== $id ") }
        val at = (header + 1 until lines.size).first { lines[it].startsWith("backdrop:") || lines[it].startsWith("===") }
        assertTrue(lines[at].startsWith("backdrop:"))
        lines[at] = "backdrop: $name"
        return Content.parse(load("levels/chunks.txt"), lines.joinToString("\n"))
    }

    @Test
    fun `a stage plays the same whatever its backdrop`() {
        val a = withBackdrop("2-5", "rolling_hills")
        val b = withBackdrop("2-5", "ice_cavern")
        assertNotEquals(a.stage("2-5").backdrop, b.stage("2-5").backdrop)
        assertEquals(digest { Game.stage("2-5", a) }, digest { Game.stage("2-5", b) })
        assertEquals(digest { Game.stage("2-5") }, digest { Game.stage("2-5", b) })
        assertEquals(a.stage("2-5").chunks, content.stage("2-5").chunks)
    }

    /** A digest of an autopilot run's fingerprints plus a random-input run's (as in [StageLookTest]). */
    private fun digest(make: () -> Game): String {
        val md = MessageDigest.getInstance("SHA-256")
        val a = make()
        val bot = Autopilot()
        repeat(1500) { i ->
            a.step(bot.decide(a))
            if (i % 25 == 0) md.update(a.fingerprint().toByteArray())
        }
        val b = make()
        val r = Random(5)
        var held = false
        repeat(2000) { i ->
            if (r.nextInt(12) == 0) held = !held
            b.step(Input(held, slide = r.nextInt(40) == 0, throwSeed = r.nextInt(50) == 0))
            if (i % 25 == 0) md.update(b.fingerprint().toByteArray())
        }
        return md.digest().take(8).joinToString("") { "%02x".format(it) }
    }
}
