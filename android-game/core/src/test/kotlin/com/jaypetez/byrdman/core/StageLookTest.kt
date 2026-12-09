package com.jaypetez.byrdman.core

import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Stage looks (time of day and weather): declared per stage, and drawing only. */
class StageLookTest {
    private val content = Content.default

    private fun worldOf(id: String) = id.substringBefore('-').toInt()

    @Test
    fun `every stage declares its own look`() {
        val text = Content::class.java.classLoader.getResourceAsStream("levels/stages.txt")!!.use { it.readBytes().decodeToString() }
        val headers = text.lines().count { it.startsWith("===") }
        val looks = text.lines().count { it.startsWith("look:") }
        assertEquals(53, content.stages.size)
        assertEquals(headers, looks, "a look: line for every stage")
        // Not every stage is the default: the lines were really read.
        assertTrue(content.stages.count { it.look != StageLook.DEFAULT } >= 32)
        // Every time of day is used, and the bosses are dramatic (night, storm, blizzard, sandstorm or embers).
        assertEquals(TimeOfDay.entries.toSet(), content.stages.map { it.look.time }.toSet())
        for (boss in listOf("1-5", "2-5", "3-5", "4-5", "5-5", "6-5")) {
            val look = content.stage(boss).look
            assertEquals(TimeOfDay.NIGHT, look.time, boss)
            assertTrue(look.weather in setOf(Weather.STORM, Weather.BLIZZARD, Weather.SANDSTORM, Weather.EMBERS), "$boss: $look")
        }
        // The bat's roof is a night in the rain: dramatic, but no storm's lightning over the last fight.
        assertEquals(StageLook(TimeOfDay.NIGHT, Weather.RAIN), content.stage("7-5").look)
        // The night city is from sunset to dawn (never noon), in the rain, the fog or a clear sky; its
        // lamplit alleys at midnight, the darkest sky of all.
        assertEquals(TimeOfDay.MIDNIGHT, content.stage("7-3").look.time)
        for (s in content.stages.filter { it.id.startsWith("7-") }) {
            assertTrue(s.look.time != TimeOfDay.NOON, "${s.id}: ${s.look}")
            assertTrue(s.look.weather in setOf(Weather.NONE, Weather.RAIN, Weather.FOG), "${s.id}: ${s.look}")
        }
    }

    @Test
    fun `the desert has its own weather, sandstorms and heat haze`() {
        val desert = content.stages.filter { it.id.startsWith("4-") }.map { it.look.weather }
        assertTrue(Weather.SANDSTORM in desert && Weather.HAZE in desert, "$desert")
        // Only the desert has them.
        assertTrue(content.stages.filter { !it.id.startsWith("4-") }.none { it.look.weather == Weather.SANDSTORM || it.look.weather == Weather.HAZE })
        assertEquals(StageLook(TimeOfDay.SUNSET, Weather.SANDSTORM), StageLook.parse("sunset sandstorm"))
        assertEquals(StageLook(TimeOfDay.NOON, Weather.HAZE), StageLook.parse("Noon Haze"))
    }

    @Test
    fun `the volcano has its own weather, rising embers and falling ash`() {
        val volcano = content.stages.filter { it.id.startsWith("5-") }.map { it.look.weather }
        assertEquals(5, volcano.size)
        assertTrue(Weather.EMBERS in volcano && Weather.ASH in volcano, "$volcano")
        assertTrue(volcano.all { it == Weather.EMBERS || it == Weather.ASH }, "$volcano")
        // Only the volcano has them.
        assertTrue(content.stages.filter { !it.id.startsWith("5-") }.none { it.look.weather == Weather.EMBERS || it.look.weather == Weather.ASH })
        assertEquals(StageLook(TimeOfDay.DUSK, Weather.EMBERS), StageLook.parse("dusk embers"))
        assertEquals(StageLook(TimeOfDay.NOON, Weather.ASH), StageLook.parse("Noon Ash"))
    }

    @Test
    fun `the sky castle has its own weather, wisps of cloud, and a storm for its eagle`() {
        val sky = content.stages.filter { it.id.startsWith("6-") }.map { it.look }
        assertEquals(5, sky.size)
        assertTrue(sky.count { it.weather == Weather.WISPS } >= 2, "$sky")
        // Its own times of day: every stage of the world at a different one.
        assertEquals(5, sky.map { it.time }.toSet().size, "$sky")
        assertEquals(StageLook(TimeOfDay.NIGHT, Weather.STORM), content.stage("6-5").look)
        // Only the sky has wisps.
        assertTrue(content.stages.filter { !it.id.startsWith("6-") }.none { it.look.weather == Weather.WISPS })
        assertEquals(StageLook(TimeOfDay.DAWN, Weather.WISPS), StageLook.parse("Dawn Wisps"))
    }

    @Test
    fun `the coral reef has its own weather, rising bubbles and drifting plankton, and a time of day per stage`() {
        val reef = content.stages.filter { it.id.startsWith("8-") }.map { it.look }
        assertEquals(5, reef.size)
        assertTrue(reef.all { it.weather == Weather.BUBBLES || it.weather == Weather.PLANKTON }, "$reef")
        assertTrue(reef.any { it.weather == Weather.BUBBLES } && reef.any { it.weather == Weather.PLANKTON }, "$reef")
        // Every stage at its own time of day (the light rays through the water follow it), the crab at night.
        assertEquals(5, reef.map { it.time }.toSet().size, "$reef")
        assertEquals(TimeOfDay.NIGHT, content.stage("8-5").look.time)
        // Only the reef has them.
        assertTrue((content.stages + content.bonus).filter { !it.id.startsWith("8-") }.none { it.look.weather == Weather.BUBBLES || it.look.weather == Weather.PLANKTON })
        assertEquals(StageLook(TimeOfDay.DUSK, Weather.PLANKTON), StageLook.parse("dusk plankton"))
        assertEquals(StageLook(TimeOfDay.NOON, Weather.BUBBLES), StageLook.parse("Noon Bubbles"))
    }

    @Test
    fun `the Moon has its own weather, drifting stardust, a time of day per stage, and the UFO at midnight`() {
        val moon = content.stages.filter { it.id.startsWith("9-") }.map { it.look }
        assertEquals(5, moon.size)
        assertTrue(moon.count { it.weather == Weather.STARDUST } >= 3, "$moon")
        assertTrue(moon.all { it.weather == Weather.STARDUST || it.weather == Weather.NONE }, "$moon")
        assertEquals(5, moon.map { it.time }.toSet().size, "$moon")
        assertEquals(StageLook(TimeOfDay.MIDNIGHT, Weather.STARDUST), content.stage("9-5").look)
        // Only the Moon has it (its bonus stage too).
        assertTrue((content.stages + content.bonus).filter { !it.id.startsWith("9-") }.none { it.look.weather == Weather.STARDUST })
    }

    @Test
    fun `the Clockwork Tower climbs from sunset to the stopped hour, the darkest sky of all`() {
        // Batch 39 (#114): the tower's stages go from sunset to the darkest night, and its last is the stopped
        // hour (the clock that brings the morning is jammed): a time of day of its own, after dark.
        val tower = (1..5).map { content.stage("10-$it").look.time }
        assertEquals(listOf(TimeOfDay.SUNSET, TimeOfDay.DUSK, TimeOfDay.NIGHT, TimeOfDay.MIDNIGHT, TimeOfDay.STOPPED), tower)
        assertTrue(TimeOfDay.STOPPED.afterDark)
        assertEquals(TimeOfDay.entries.last(), TimeOfDay.STOPPED, "appended: every older time keeps its place")
        // Only the Crow King's stage is played at the stopped hour.
        assertEquals(listOf("10-5"), (content.stages + content.bonus).filter { it.look.time == TimeOfDay.STOPPED }.map { it.id })
        assertEquals(StageLook(TimeOfDay.STOPPED, Weather.NONE), StageLook.parse("stopped none"))
        assertEquals(StageLook(TimeOfDay.DUSK, Weather.STARDUST), StageLook.parse("Dusk Stardust"))
    }

    @Test
    fun `no two stages in a world share a look`() {
        for ((world, stages) in content.stages.groupBy { worldOf(it.id) }) {
            val looks = stages.map { it.look }
            assertEquals(looks.size, looks.toSet().size, "world $world: ${stages.map { "${it.id}=${it.look}" }}")
            // Stronger still: each stage of a world has its own time of day, so its own sky.
            assertEquals(looks.size, looks.map { it.time }.toSet().size, "world $world times: ${stages.map { "${it.id}=${it.look.time}" }}")
        }
    }

    @Test
    fun `endless and daily get a look by seed`() {
        assertEquals(content.lookFor("endless", 42), content.lookFor("endless", 42))
        assertTrue(content.lookFor("endless", 42) in StageLook.ENDLESS)
        assertTrue(content.lookFor(Daily.STAGE_ID, Daily.seed(20261127)) in StageLook.DAILY)
        // Seeds spread over the whole list.
        assertEquals(StageLook.ENDLESS.toSet(), (0L until 200L).map { content.lookFor("endless", it) }.toSet())
        assertEquals(StageLook.DAILY.toSet(), (20261101..20261130).map { content.lookFor(Daily.STAGE_ID, Daily.seed(it)) }.toSet())
        assertEquals(content.stage("3-5").look, content.lookFor("3-5", 0))
        assertEquals(StageLook.DEFAULT, content.lookFor(Game.CUSTOM, 0))
    }

    @Test
    fun `the look line parses and bad ones are rejected`() {
        val chunks = "=== start\n..\n##\n"
        val c = Content.parse(chunks, "=== 1-1 A\nlook: Night Storm\nstart start\n=== 1-2 B\nstart\n")
        assertEquals(StageLook(TimeOfDay.NIGHT, Weather.STORM), c.stage("1-1").look)
        assertEquals(listOf("start", "start"), c.stage("1-1").chunks)
        assertEquals(StageLook.DEFAULT, c.stage("1-2").look)
        for (bad in listOf(
            "=== 1-1 A\nlook: noon\nstart\n",
            "=== 1-1 A\nlook: teatime rain\nstart\n",
            "=== 1-1 A\nlook: noon hail\nstart\n",
            "=== 1-1 A\nstart\nlook: noon rain\n",
            "=== 1-1 A\nlook: noon rain\nlook: dawn rain\nstart\n",
        )) assertFailsWith<IllegalArgumentException>(bad) { Content.parse(chunks, bad) }
    }

    /** Stages text with [id]'s look replaced by [look]. */
    private fun withLook(id: String, look: String): Content {
        val load = { path: String -> Content::class.java.classLoader.getResourceAsStream(path)!!.use { it.readBytes().decodeToString() } }
        val lines = load("levels/stages.txt").lines().toMutableList()
        // The look: line is among the stage's setting lines, before its chunks.
        val header = lines.indexOfFirst { it.startsWith("=== $id ") }
        val at = (header + 1 until lines.size).first { lines[it].startsWith("look:") || lines[it].startsWith("===") }
        assertTrue(lines[at].startsWith("look:"), "$id has a look: line")
        lines[at] = "look: $look"
        return Content.parse(load("levels/chunks.txt"), lines.joinToString("\n"))
    }

    @Test
    fun `a stage plays the same whatever its look`() {
        val a = withLook("1-5", "noon none")
        val b = withLook("1-5", "night blizzard")
        assertNotEquals(a.stage("1-5").look, b.stage("1-5").look)
        assertEquals(digest { Game.stage("1-5", a) }, digest { Game.stage("1-5", b) })
        assertEquals(GOLDEN.getValue("1-5"), digest { Game.stage("1-5", b) })
    }


    /**
     * A digest of a whole autopilot run's fingerprints (every 25 ticks, through to the finish, or
     * [limit] ticks for Endless, which never finishes) plus a 2000-tick random-input run's.
     */
    private fun digest(limit: Int = 60 * 60 * 5, make: () -> Game): String {
        val md = MessageDigest.getInstance("SHA-256")
        val a = make()
        val bot = Autopilot()
        var i = 0
        while (i < limit && a.phase != Phase.FINISHED && a.phase != Phase.GAME_OVER) {
            a.step(bot.decide(a))
            if (i % 25 == 0) md.update(a.fingerprint().toByteArray())
            i++
        }
        md.update(a.fingerprint().toByteArray())
        val b = make()
        val r = Random(5)
        var held = false
        repeat(2000) { k ->
            if (r.nextInt(12) == 0) held = !held
            b.step(Input(held, slide = r.nextInt(40) == 0, throwSeed = r.nextInt(50) == 0))
            if (k % 25 == 0) md.update(b.fingerprint().toByteArray())
        }
        md.update(b.fingerprint().toByteArray())
        return md.digest().take(8).joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `fingerprints of whole runs are unchanged from before stages had looks`() {
        val bad = content.stages.parallelStream().map { it.id to digest { Game.stage(it.id) } }.toList().filter { (id, d) -> GOLDEN[id] != d }
        assertEquals(emptyList(), bad)
        assertEquals(GOLDEN.getValue("endless"), digest(limit = 6000) { Game.endless(99) })
        assertEquals(GOLDEN.getValue("daily"), digest { Game.daily(Daily.seed(20261127)) })
    }

    @Test
    fun `whole runs of the bonus stages match their golden digests`() {
        // Batch 28: new stages, so new digests. Every digest above (stages, Endless, the daily) is unchanged by them.
        val bad = content.bonus.parallelStream().map { it.id to digest { Game.stage(it.id) } }.toList().filter { (id, d) -> BONUS_GOLDEN[id] != d }
        assertEquals(emptyList(), bad)
        assertEquals(content.bonus.map { it.id }.toSet(), BONUS_GOLDEN.keys)
    }

    /**
     * The gimmick stages with their gimmicks stripped (wind and markers made empty, ice made
     * ground): the same levels any build can play. Stripped, today's game plays them exactly as
     * the game did before gimmicks existed (cce0d69), so the gimmick code changes nothing else.
     */
    private val stripped: Content by lazy {
        fun resource(path: String) = Content::class.java.classLoader.getResourceAsStream(path)!!.use { it.readBytes().decodeToString() }
        val strip = mapOf('{' to '.', '}' to '.', '%' to '.', '&' to '.', 'D' to '.', '!' to '.', 'I' to '#')
        val chunks = resource("levels/chunks.txt").lines().joinToString("\n") { line ->
            if (line.startsWith("===") || line.startsWith(";")) line else line.map { strip[it] ?: it }.joinToString("")
        }
        Content.parse(chunks, resource("levels/stages.txt"))
    }

    @Test
    fun `the gimmick stages, gimmicks stripped, play exactly as before gimmicks existed`() {
        val bad = STRIPPED.entries.toList().parallelStream().map { (id, golden) ->
            val level = stripped.levelFor(stripped.stage(id))
            assertTrue(level.sections.isEmpty(), id)
            Triple(id, golden, digest { Game.custom(stripped.levelFor(stripped.stage(id))) })
        }.toList().filter { it.second != it.third }
        assertEquals(emptyList(), bad)
    }

    private companion object {
        /**
         * Whole-run digests. Every stage batch 22 did not touch, Endless and the daily were computed
         * on main before the gimmicks (cce0d69) and are unchanged. The gimmick stages (marked) were
         * computed with them; [STRIPPED] shows their only change is the gimmicks themselves.
         */
        val GOLDEN = mapOf(
            "0-1" to "14f5976bec566511",
            "0-2" to "56f9c86a94e29f22",
            "0-3" to "58b6338a99e714df",
            "1-1" to "03524cb0b2bfbdeb",
            "1-2" to "6f422378f90a241d", // polish P3: difficulty curve
            "1-3" to "83e2875cdbbd3be7", // batch 22: wind; batch 31: glider ride (glider_cliffs); polish P3: difficulty curve; launch 04: checkpoint before the glider (#204)
            "1-4" to "02da47879af433c5", // batch 31: bubble ride (bubble_lookout); polish P3: difficulty curve; launch 04: checkpoint before the bubble (#204)
            "1-5" to "0426ac143fc95aba", // polish P3: difficulty curve
            "2-1" to "c446d27a4bbff5d7", // polish P3: difficulty curve
            "2-2" to "7a65e8eb93d2f283", // polish P3: difficulty curve
            "2-3" to "ca728e2d312ed837", // batch 22: flood; polish P3: difficulty curve
            "2-4" to "0da5f36b3fd4bc03", // batch 22: darkness (its seed pouch moved to `dawn`); polish P3: difficulty curve
            "2-5" to "dd1e04420e82675f", // polish P3: difficulty curve
            "3-1" to "295fe6d82e8ce151", // batch 31: snowboard ride (board_slope); polish P3: difficulty curve
            "3-2" to "46019fec11328f93", // batch 22: ice; polish P3: difficulty curve
            "3-3" to "db552e3c5b736a8d", // batch 22: avalanches; polish P3: difficulty curve
            "3-4" to "88c4d4cd98418f84", // polish P3: difficulty curve
            "3-5" to "87240b14c17798d2", // polish P3: difficulty curve
            // Batch 23: the desert (new stages; every digest above is unchanged by it).
            "4-1" to "e2a57e1a774242a5", // polish P3: difficulty curve
            "4-2" to "36e0ca29add74791", // polish P3: difficulty curve
            "4-3" to "4704ed146428ac94", // batch 31: mine cart ride (cart_canyon); polish P3: difficulty curve
            "4-4" to "e17be616efe2985a",
            "4-5" to "b7261ab95b359a33", // launch 02: boss return path clear of the HUD (#215)
            // Batch 24: the volcano (new stages; every digest above is unchanged by it).
            "5-1" to "57d8dd0250281873", // polish P3: difficulty curve
            "5-2" to "876d8e4ca4982992", // polish P3: difficulty curve
            "5-3" to "177d814f391c2140",
            "5-4" to "5baffbe7e5d39aeb", // batch 31: mine cart ride (cart_magma)
            "5-5" to "e13319597b503bd9", // polish P3: difficulty curve; launch 02: boss return path (#215)
            // Batch 25: the sky castle (new stages; every digest above is unchanged by it).
            "6-1" to "52f6a878932e8a13", // polish P3: difficulty curve
            "6-2" to "e11a678005a0bee9", // rides in sky and night: glider ride (glider_isles); polish P3: difficulty curve
            "6-3" to "a8ea1edb349f7c53", // polish P3: difficulty curve
            "6-4" to "ba8399d4fefb352d", // rides in sky and night: bubble ride (bubble_storm); polish P3: difficulty curve; launch 04: checkpoint before the bubble (#204)
            "6-5" to "0e398c9d2dbfc89f", // polish P3: difficulty curve
            // Batch 26: the night city (new stages; every digest above is unchanged by it).
            "7-1" to "26e8c2eae2f9b0d7", // polish P3: difficulty curve
            "7-2" to "01d6c3510e1d1f28", // rides in sky and night: mine cart ride (cart_rooftops); polish P3: difficulty curve; launch 04: checkpoint before the cart (#204)
            "7-3" to "1ae05eece69f8f91", // polish P3: difficulty curve
            "7-4" to "1f3b6b5dc42e7984", // rides in sky and night: glider ride (glider_neon); polish P3: difficulty curve; launch 04: checkpoint before the glider (#204)
            "7-5" to "78a528c670948c5e", // polish P3: difficulty curve
            // Batch 37: the coral reef (new stages; every digest above is unchanged by it).
            "8-1" to "f7ac708f4afb8b68",
            "8-2" to "4a4b25557e1ed84e",
            "8-3" to "9071ffc6166ebbd1",
            "8-4" to "0034a8d7c085c649",
            "8-5" to "14d879328b6b14e3", // launch 02: the crab's shell guard (#177)
            // Batch 38: the Moon (new stages; every digest above is unchanged by it).
            "9-1" to "72b6dc9b548bd113",
            "9-2" to "77ed1cea4f825c95",
            "9-3" to "0874745974031da9",
            "9-4" to "b8987866eaf5e0d8",
            "9-5" to "05745757479fca02", // launch 02: boss return path clear of the HUD (#215)
            // Batch 39: the Clockwork Tower (new stages; every digest above is unchanged by it).
            "10-1" to "9a7ede2c7831dc3d",
            "10-2" to "7b03859daa81289f",
            "10-3" to "8fa6b1b190b46e14",
            "10-4" to "a9996f7edb688272",
            "10-5" to "5205fd461bd26fe7", // launch 02: boss return path clear of the HUD (#215)
            "endless" to "b4fbc43e6e722d9a", // polish P3: Endless leans on its hardest chunks past chunk 16 (#87), never one twice in a row
            "daily" to "6fb4c7e9816333c3",
        )

        /** Whole-run digests of the secret bonus stages (batch 28), computed when they were made (2-B again when its floor coins moved, #79). */
        val BONUS_GOLDEN = mapOf(
            "1-B" to "796e476f4938870e",
            "2-B" to "54bb0aa5a31c1da8",
            "3-B" to "b9883f0979bd7216",
            "4-B" to "d9a08254c3b4a9e7",
            "5-B" to "5337fe12382fd71d",
            "6-B" to "3c2110d5ae28f3b0",
            "7-B" to "7561be73466b7057",
            "8-B" to "c17ec7207d46ae62", // batch 37
            "9-B" to "9bca04ce5c995be2", // batch 38
            "10-B" to "dd374649178f44a8", // batch 39
        )

        /** Whole-run digests of the gimmick stages with gimmicks stripped, as a custom game, computed on cce0d69 (before gimmicks). */
        val STRIPPED = mapOf(
            "1-3" to "573db42972200285", // batch 31: recomputed, its layout changed (glider_cliffs replaced four chunks); polish P3: recomputed, its layout changed; launch 04: recomputed, checkpoint moved before the glider (#204)
            "2-3" to "28cf19b716be2d63", // polish P3: recomputed, its layout changed
            "2-4" to "74c87a58d20bb93d", // polish P3: recomputed, its layout changed
            "3-2" to "82ccbf2f745407bf", // polish P3: recomputed, its layout changed
            "3-3" to "a772a121dbd7f20b", // polish P3: recomputed, its layout changed
        )
    }
}
