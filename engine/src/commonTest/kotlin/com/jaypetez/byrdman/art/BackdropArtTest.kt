package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.art.StageLooks.blue
import com.jaypetez.byrdman.art.StageLooks.green
import com.jaypetez.byrdman.art.StageLooks.red
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageBackdrop
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.testing.assertArrayEquals
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertSame
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class BackdropArtTest {
    @Test
    fun `the critter band is dark in a cavern at sunset and bright on sand and snow - issue 99`() {
        val cavern = BackdropArt.critterBand("cavern", com.jaypetez.byrdman.core.TimeOfDay.SUNSET)
        assertTrue("0-3's cavern at sunset is dark where critters stand ($cavern)", cavern < 0.2)
        for ((set, time) in listOf("canyon_walls" to com.jaypetez.byrdman.core.TimeOfDay.NOON, "pine_ridge" to com.jaypetez.byrdman.core.TimeOfDay.NOON)) {
            val band = BackdropArt.critterBand(set, time)
            assertTrue("$set at $time is bright where critters stand ($band)", band >= 0.2)
        }
    }

    private fun lum(c: Int) = red(c) * 299 + green(c) * 587 + blue(c) * 114

    @Test
    fun everyNamedSetHasItsLayers() {
        assertEquals(StageBackdrop.NAMES.toSet(), BackdropArt.SETS.keys)
        for ((name, set) in BackdropArt.SETS) assertEquals(name, set.name)
        // Every stage's backdrop is drawable, and Endless/daily picks too.
        for (s in Content.default.stages) assertSame(BackdropArt.SETS[s.backdrop], BackdropArt.of(s.backdrop))
    }

    @Test
    fun layersAreWellFormed() {
        for ((name, set) in BackdropArt.SETS) {
            val ground = set.ground
            assertTrue("$name: 4-5 ground layers (${ground.size})", ground.size in 4..5)
            for (l in set.layers) {
                assertTrue("$name: parallax in (0, 1)", l.parallax > 0f && l.parallax < 1f)
                assertTrue("$name: haze 0..1", l.haze in 0f..1f)
                assertTrue("$name: inside the screen", l.top >= 0 && l.top < BackdropArt.ART_H)
            }
            // Far to near: each ground layer scrolls faster than the one behind it.
            for (i in 1 until ground.size) assertTrue("$name layer $i is nearer", ground[i].parallax > ground[i - 1].parallax)
            // Nearer layers are no hazier.
            for (i in 1 until ground.size) assertTrue("$name layer $i haze", ground[i].haze <= ground[i - 1].haze)
            // Sky is left at the top unless the set is a cave (a roof or pillars up there).
            val cave = set.layers.any { it.kind == BackdropArt.Kind.CEILING }
            if (!cave) for (l in ground) assertTrue("$name: ${l.kind} leaves the sky clear", l.top >= 40)
            assertTrue("$name: haze band", set.haze.top < set.haze.bottom && set.haze.alpha in 1..255 && set.haze.after in ground.indices)
        }
    }

    @Test
    fun bakedLayersTileAndLeaveNoGaps() {
        for ((name, set) in BackdropArt.SETS) {
            val baked = BackdropArt.bake(set, TimeOfDay.NOON)
            assertEquals(set.layers.size, baked.size)
            assertEquals("$name: one haze", 1, baked.count { it.hazeAfter })
            var bytes = 0L
            for (b in baked) {
                assertEquals(BackdropArt.STRIP_W, b.width)
                assertEquals(b.width * b.height, b.pixels.size)
                assertTrue("$name: a layer draws something", b.pixels.any { it != 0 })
                bytes += b.pixels.size * 4L
            }
            // Ground layers: the nearest reaches the ground (pits below it), and each covers down to
            // where the next is solid, so no sky shows through between them.
            val ground = baked.zip(set.layers).filter { !it.second.kind.overlay }.map { it.first }
            assertEquals("$name reaches the ground", BackdropArt.PIT_TOP, ground.last().bottom)
            for (i in 0 until ground.size - 1) {
                val a = ground[i]
                val b = ground[i + 1]
                for (x in 0 until BackdropArt.STRIP_W) {
                    // Where b is solid all the way down (its fill band is solid).
                    var y = b.height
                    while (y > 0 && b.pixels[(y - 1) * b.width + x] != 0) y--
                    val solidFrom = b.top + y
                    assertTrue("$name: layer $i reaches layer ${i + 1} at x=$x", a.bottom >= solidFrom)
                }
            }
            // All together: in every column, from where the farthest layer turns solid (or, where a
            // nearer layer hides its foot, from its foot) down to the bottom of the screen, some
            // layer covers every pixel: no hole through to the sky.
            fun covered(b: BackdropArt.Baked, x: Int, y: Int) = when {
                y < b.top || y >= b.bottom -> false
                y >= b.top + b.height -> true
                else -> b.pixels[(y - b.top) * b.width + x] != 0
            }
            for (x in 0 until BackdropArt.STRIP_W) {
                var first = ground[0].bottom
                while (first > 0 && covered(ground[0], x, first - 1)) first--
                for (y in first until BackdropArt.PIT_TOP) assertTrue("$name: hole at $x,$y", ground.any { covered(it, x, y) })
            }
            for (b in baked) if (b.fillRows > 0) assertEquals("$name: the fill is opaque", 0xFF, b.fill ushr 24)
            // Light enough for a low-end phone: under 800 kB of art pixels per set (kept at art size, scaled as drawn).
            assertTrue("$name: $bytes bytes", bytes < 800_000)
        }
    }

    @Test
    fun setsLookDifferent() {
        val prints = BackdropArt.SETS.mapValues { (_, set) -> BackdropArt.bake(set, TimeOfDay.NOON).map { it.pixels.contentHashCode() } }
        assertEquals(prints.size, prints.values.toSet().size)
        // And within a world, no two stages' sets share their nearest layer's colour.
        for ((_, stages) in Content.default.stages.groupBy { it.id.substringBefore('-') }) {
            val near = stages.map { BackdropArt.of(it.backdrop).layers.map { l -> l.color }.toSet() }
            for (i in near.indices) for (j in i + 1 until near.size) assertNotEquals(near[i], near[j])
        }
    }

    @Test
    fun timeOfDayTintsTheLayers() {
        val set = BackdropArt.of("rolling_hills")
        val noon = BackdropArt.bake(set, TimeOfDay.NOON)
        val night = BackdropArt.bake(set, TimeOfDay.NIGHT)
        val sunset = BackdropArt.bake(set, TimeOfDay.SUNSET)
        fun mean(b: List<BackdropArt.Baked>) = b.sumOf { l -> l.pixels.filter { it != 0 }.sumOf { lum(it).toLong() } } /
            b.sumOf { l -> l.pixels.count { it != 0 }.toLong() }
        assertTrue("night is darker", mean(night) < mean(noon) * 6 / 10)
        // Same shapes, other colours.
        for (i in noon.indices) {
            assertArrayEquals(noon[i].pixels.map { it != 0 }.toBooleanArray(), night[i].pixels.map { it != 0 }.toBooleanArray())
        }
        assertNotEquals(noon[2].pixels.contentHashCode(), sunset[2].pixels.contentHashCode())
        // Noon is untinted: a nearest-layer pixel keeps the set's own colour.
        val near = set.ground.last()
        assertTrue(noon.last().pixels.any { it == near.color })
        // Baking is a plain function: the same every time.
        assertArrayEquals(noon[3].pixels, BackdropArt.bake(set, TimeOfDay.NOON)[3].pixels)
    }

    @Test
    fun pitsAreDarkerThanTheNearestScenery() {
        assertEquals(BackdropArt.ART_H - 36, BackdropArt.PIT_TOP)
        for ((name, set) in BackdropArt.SETS.filter { !it.value.openAir }) for (time in TimeOfDay.values()) {
            val pit = BackdropArt.pit(set, time)
            val near = StageLooks.sky(time).backdrop.apply(set.ground.last().color)
            assertTrue("$name $time: pit ${pit.toUInt().toString(16)} is dark", lum(pit) < 100_000)
            assertTrue("$name $time: pit darker than the nearest layer", lum(pit) < lum(near) * 7 / 10)
        }
    }

    @Test
    fun windowsLightUpAfterDark() {
        val set = BackdropArt.of("village")
        val lights = set.layers.first { it.lights != 0 }.lights
        assertTrue(BackdropArt.bake(set, TimeOfDay.NIGHT).any { b -> b.pixels.any { it == lights } })
        assertTrue(BackdropArt.bake(set, TimeOfDay.NOON).none { b -> b.pixels.any { it == lights } })
    }

    @Test
    fun theVolcanoSetsHaveLavaThatGlowsAfterDark() {
        val volcano = Content.default.stages.filter { it.id.startsWith("5-") }.map { BackdropArt.of(it.backdrop) }
        assertEquals(5, volcano.size)
        for (set in volcano) {
            val lava = set.layers.filter { it.kind == BackdropArt.Kind.LAVA_FLOW }
            assertTrue("${set.name} has a lava field", lava.isNotEmpty())
            // After dark the molten cracks and pools shine in their own light, untinted; by day they're just orange.
            for (l in lava) {
                assertTrue("${set.name}: lava glows at night", BackdropArt.bake(set, TimeOfDay.NIGHT).any { b -> b.pixels.any { it == l.lights } })
                assertTrue("${set.name}: no glow at noon", BackdropArt.bake(set, TimeOfDay.NOON).none { b -> b.pixels.any { it == l.lights } })
                assertTrue("${set.name}: lava is hot", red(l.shade) > 200 && blue(l.shade) < 60)
            }
        }
        // Cones smoke, and their craters glow after dark.
        val cones = volcano.flatMap { s -> s.layers.filter { it.kind == BackdropArt.Kind.CONE }.map { s to it } }
        assertTrue(cones.size >= 3)
        for ((set, cone) in cones) {
            val sky = StageLooks.sky(TimeOfDay.NOON)
            val smoke = BackdropArt.mix(sky.backdrop.apply(cone.snow), sky.bottom, cone.haze)
            assertTrue("${set.name}: smoke", BackdropArt.bake(set, TimeOfDay.NOON).any { b -> b.pixels.any { it == smoke } })
            assertTrue("${set.name}: the crater glows at night", BackdropArt.bake(set, TimeOfDay.NIGHT).any { b -> b.pixels.any { it == cone.lights } })
        }
        // A kind's place seeds its art, so the new painters come after every older one: the older
        // sets keep their pixels.
        assertEquals(
            listOf(
                "HILLS", "PEAKS", "TREES", "TRUNKS", "PINES", "HOUSES", "RUINS", "CLIFFS", "WATER", "ICE", "BRAMBLES", "CRAGS",
                "FIELDS", "CLOUD_SEA", "PILLARS", "WALL", "DUNES", "PALMS", "CEILING", "CLOUDS", "CONE", "LAVA_FLOW", "TOWERS", "ISLES",
                "SKYLINE", "ROOFTOPS", "TOWER", "CORAL", "KELP", "CRATERS", "DOMES", "GEARWORK", "CLOCKFACE",
            ),
            BackdropArt.Kind.entries.map { it.name },
        )
    }

    @Test
    fun noLavaBlobInTheVolcanoBackdropsCanPassForAFireballWhereThePlayerCanBe() {
        // Fireballs, burning flames and coins are hot round blobs about 10 art pixels across. In the
        // rows the bird, the coins and the phoenix can be in (from the ground up to 9 tiles above
        // it), the volcano's scenery has no hot blob: no 3 x 3 block of fire colour, by day or night.
        fun hot(c: Int) = red(c) >= 150 && red(c) >= green(c) + 20 && red(c) >= blue(c) + 80
        val band = BackdropArt.ART_H - 11 * 18 until BackdropArt.PIT_TOP
        val volcano = Content.default.stages.filter { it.id.startsWith("5-") }.map { BackdropArt.of(it.backdrop) }
        var looked = 0
        for (set in volcano) for (time in listOf(TimeOfDay.NOON, TimeOfDay.NIGHT)) for (b in BackdropArt.bake(set, time)) {
            fun hotAt(x: Int, y: Int) = hot(b.pixels[y * b.width + x.mod(b.width)])
            for (y in 0 until b.height - 2) {
                if (b.top + y !in band) continue
                for (x in 0 until b.width) {
                    looked++
                    val blob = (0..2).all { dy -> (0..2).all { dx -> hotAt(x + dx, y + dy) } }
                    assertTrue("${set.name} $time: a hot blob at $x,${b.top + y}", !blob)
                }
            }
        }
        assertTrue(looked > 100_000)
        // The check sees a blob: a fireball-sized disc of the lava's colour.
        val disc = IntArray(25) { BackdropArt.of("lava_fields").layers.first { it.kind == BackdropArt.Kind.LAVA_FLOW }.shade }
        assertTrue((0..2).all { dy -> (0..2).all { dx -> hot(disc[dy * 5 + dx]) } })
    }

    private val skySets get() = Content.default.stages.filter { it.id.startsWith("6-") }.map { BackdropArt.of(it.backdrop) }

    @Test
    fun theSkySetsAreOpenAirAndTheirPitsAreALongFall() {
        assertEquals(5, skySets.size)
        assertEquals(5, skySets.map { it.name }.toSet().size)
        // Castle towers in every sky set but one, floating isles in some, and cloud seas in all.
        assertTrue(skySets.count { s -> s.layers.any { it.kind == BackdropArt.Kind.TOWERS } } >= 4)
        assertTrue(skySets.count { s -> s.layers.any { it.kind == BackdropArt.Kind.ISLES } } >= 2)
        assertTrue(skySets.all { s -> s.layers.any { it.kind == BackdropArt.Kind.CLOUD_SEA } })
        // Only the sky is open air.
        assertTrue(skySets.all { it.openAir })
        assertTrue(BackdropArt.SETS.values.filter { it !in skySets }.none { it.openAir })
        // A pit there is open sky: blue, under the castle stone's white crest, and deeper blue far below.
        val crest = TileArt.applyMatrix(TileArt.STONE, 0xFFFFFFFF.toInt())
        for (set in skySets) for (time in TimeOfDay.values()) {
            val top = BackdropArt.pit(set, time)
            val deep = BackdropArt.pitDeep(set, time)
            assertTrue("${set.name} $time: a pit is sky blue (${top.toUInt().toString(16)})", blue(top) > red(top) + 20)
            assertTrue("${set.name} $time: a pit is darker than the ground's crest", lum(top) < lum(crest) * 8 / 10)
            assertTrue("${set.name} $time: it falls away deeper", lum(deep) < lum(top))
        }
        // A plain set's pit is one flat colour.
        val plain = BackdropArt.of("lava_fields")
        assertEquals(BackdropArt.pit(plain, TimeOfDay.NOON), BackdropArt.pitDeep(plain, TimeOfDay.NOON))
    }

    /**
     * What in baked layers [baked] (of set [name] at [time]) could be mistaken for something in
     * play, in the rows the bird, the coins and the eagle can be in (from the ground up to 9 tiles
     * above it): a coin-sized blob of coin gold or of lightning's electric yellow (a 3 x 3 block of
     * it standing alone, not part of a wide sunlit field), or, by day, a pixel as dark as the outline
     * round a bouncy cloud or a storm cloud (the scenery is never outlined).
     */
    private fun skyProblems(name: String, time: TimeOfDay, baked: List<BackdropArt.Baked>): List<String> {
        fun gold(c: Int) = c != 0 && red(c) >= 200 && green(c) >= 150 && blue(c) <= 120
        fun electric(c: Int) = c != 0 && red(c) >= 220 && green(c) >= 200 && (blue(c) <= 120 || green(c) >= 240 && blue(c) <= 210 && red(c) - blue(c) >= 40)
        fun outlineDark(c: Int) = c != 0 && lum(c) < 70_000
        val band = BackdropArt.ART_H - 11 * 18 until BackdropArt.PIT_TOP
        val day = time == TimeOfDay.NOON || time == TimeOfDay.DAWN || time == TimeOfDay.SUNSET
        val out = ArrayList<String>()
        for (b in baked) {
            fun at(x: Int, y: Int) = if (y in 0 until b.height) b.pixels[y * b.width + x.mod(b.width)] else 0
            fun bright(x: Int, y: Int) = at(x, y).let { gold(it) || electric(it) }
            for (y in 0 until b.height - 2) {
                if (b.top + y !in band) continue
                for (x in 0 until b.width) {
                    if (day && outlineDark(at(x, y))) out += "$name $time: an outline-dark pixel at $x,${b.top + y}"
                    if (!(0..2).all { dy -> (0..2).all { dx -> bright(x + dx, y + dy) } }) continue
                    // Alone: most of the ring of pixels three out from it is not gold or electric.
                    var ring = 0
                    var lit = 0
                    for (dy in -3..5) for (dx in -3..5) if (dy !in -2..4 || dx !in -2..4) { ring++; if (bright(x + dx, y + dy)) lit++ }
                    if (lit * 2 < ring) out += "$name $time: a gold or electric blob at $x,${b.top + y}"
                }
            }
        }
        return out
    }

    /**
     * [sets] at the times they are seen: a sky set only ever backs its own stage (none is in Endless
     * or the daily), so at that stage's time of day, and at noon and at night as well.
     */
    private fun skyProblems(sets: List<BackdropArt.BackdropSet>): List<String> = sets.flatMap { set ->
        val own = Content.default.stages.filter { it.backdrop == set.name }.map { it.look.time }
        (own + TimeOfDay.NOON + TimeOfDay.NIGHT).distinct().flatMap { time -> skyProblems(set.name, time, BackdropArt.bake(set, time)) }
    }

    @Test
    fun nothingInTheSkySceneryCanPassForACoinABoltOrACloudToBounceOn() {
        assertEquals(StageBackdrop.ENDLESS + StageBackdrop.DAILY, (StageBackdrop.ENDLESS + StageBackdrop.DAILY).filter { n -> skySets.none { it.name == n } })
        assertEquals(emptyList<String>(), skyProblems(skySets).take(20))
        // The check has teeth: a coin-sized gold disc hanging in the play band is caught, and so are
        // castle towers in outline-dark stone.
        val w = BackdropArt.STRIP_W
        val coin = IntArray(w * 20) { i -> val x = i % w - 100; val y = i / w - 10; if (x * x + y * y <= 25) 0xFFFFD040.toInt() else 0 }
        val disc = BackdropArt.Baked(150, w, 20, coin, 0.4f)
        assertTrue(skyProblems("test", TimeOfDay.NOON, listOf(disc)).any { "blob" in it })
        val base = BackdropArt.of("cloud_sea")
        val darkTowers = base.copy(layers = base.layers + BackdropArt.Layer(BackdropArt.Kind.TOWERS, 120, 60, 0xFF2E2A36.toInt(), 0xFF201C28.toInt(), 0xFF3A3644.toInt(), 0.4f, count = 3, seed = 9))
        assertTrue(skyProblems(listOf(darkTowers)).any { "outline-dark" in it })
    }

    @Test
    fun skyTowerWindowsGlowAfterDarkButNeverAsABlob() {
        for (set in skySets) for (l in set.layers.filter { it.kind == BackdropArt.Kind.TOWERS }) {
            assertTrue("${set.name}: windows glow at night", BackdropArt.bake(set, TimeOfDay.NIGHT).any { b -> b.pixels.any { it == l.lights } })
            assertTrue("${set.name}: no glow at noon", BackdropArt.bake(set, TimeOfDay.NOON).none { b -> b.pixels.any { it == l.lights } })
        }
    }

    @Test
    fun parallaxMovesLayersAtTheirOwnSpeedsAndReducedMotionHoldsThemStill() {
        val strip = 1280
        // Zero at the start, then each layer by its own share of the camera, wrapping round the strip.
        assertEquals(0, BackdropArt.offset(0f, 0.5f, strip, false))
        assertEquals(50, BackdropArt.offset(100f, 0.5f, strip, false))
        assertEquals(10, BackdropArt.offset(100f, 0.1f, strip, false))
        assertEquals(7500 % strip, BackdropArt.offset(10000f, 0.75f, strip, false))
        val set = BackdropArt.of("lakeside")
        for (cam in listOf(0f, 333f, 4096f, 123456f)) for (l in set.layers) {
            assertEquals("reduced motion: still", 0, BackdropArt.offset(cam, l.parallax, strip, true))
            assertTrue(BackdropArt.offset(cam, l.parallax, strip, false) in 0 until strip)
        }
        // Layers far to near move different amounts for the same camera move.
        val moved = set.ground.map { BackdropArt.offset(400f, it.parallax, strip, false) }
        assertEquals(moved.size, moved.toSet().size)
        assertEquals(moved.sorted(), moved)
    }

    private val night get() = Content.default.stages.filter { it.id.startsWith("7-") }.map { BackdropArt.of(it.backdrop) }

    @Test
    fun theNightCityHasItsOwnSetsWhoseWindowsLightUpAfterDark() {
        assertEquals(listOf("city_skyline", "rooftops", "alleys", "neon_district", "bell_tower"), night.map { it.name })
        for (set in night) {
            val lit = set.layers.filter { it.lights != 0 }
            assertTrue("${set.name} has windows", lit.isNotEmpty())
            for (time in listOf(TimeOfDay.NIGHT, TimeOfDay.MIDNIGHT, TimeOfDay.DUSK)) {
                assertTrue("${set.name}: windows lit at $time", BackdropArt.bake(set, time).any { b -> b.pixels.any { p -> lit.any { it.lights == p } } })
            }
            assertTrue("${set.name}: no window lit at noon", BackdropArt.bake(set, TimeOfDay.NOON).none { b -> b.pixels.any { p -> lit.any { it.lights == p } } })
        }
        // The neon district glows pink and cyan; the bat's roost has its bell tower.
        val neon = BackdropArt.of("neon_district").layers.map { it.lights }.filter { it != 0 }
        assertTrue(neon.any { red(it) > 220 && blue(it) > 180 && green(it) < 160 } && neon.any { blue(it) > 220 && green(it) > 200 && red(it) < 140 })
        assertTrue(BackdropArt.of("bell_tower").layers.any { it.kind == BackdropArt.Kind.TOWER })
    }

    @Test
    fun noLitPatchInTheNightBackdropsCanPassForACoinASignOrARingWhereThePlayerCanBe() {
        // Coins are round gold blobs, neon signs bright bars two tiles and more wide, sonic rings pale
        // rounds: in the rows the bird, the coins, the signs and the bat can be in (from the ground up
        // to 11 tiles above it), no lit window pixel touches another across or diagonally (so none
        // makes a blob), none is in a run along a row, and nothing bright and pale makes a 3 x 3 block.
        val band = BackdropArt.ART_H - 13 * 18 until BackdropArt.PIT_TOP
        var looked = 0
        var windows = 0
        for (set in night) for (time in listOf(TimeOfDay.NIGHT, TimeOfDay.MIDNIGHT)) {
            val lights = set.layers.map { it.lights }.filter { it != 0 }.toSet()
            for (b in BackdropArt.bake(set, time)) {
                fun at(x: Int, y: Int) = if (y in 0 until b.height) b.pixels[y * b.width + x.mod(b.width)] else 0
                fun lit(x: Int, y: Int) = at(x, y) in lights
                fun pale(x: Int, y: Int) = at(x, y).let { it != 0 && lum(it) > 170_000 }
                for (y in 0 until b.height) {
                    if (b.top + y !in band) continue
                    for (x in 0 until b.width) {
                        looked++
                        if (lit(x, y)) {
                            windows++
                            assertTrue("${set.name} $time: lit pixels side by side at $x,${b.top + y}", !lit(x + 1, y) && !lit(x + 1, y + 1) && !lit(x + 1, y - 1))
                        }
                        if (y < b.height - 2) assertTrue("${set.name} $time: a pale blob at $x,${b.top + y}", !(0..2).all { dy -> (0..2).all { dx -> pale(x + dx, y + dy) } })
                    }
                }
            }
        }
        assertTrue(looked > 100_000)
        assertTrue("windows were seen: $windows", windows > 500)
    }
}
