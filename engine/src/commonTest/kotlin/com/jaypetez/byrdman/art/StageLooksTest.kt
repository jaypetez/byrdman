package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.art.StageLooks.blue
import com.jaypetez.byrdman.art.StageLooks.green
import com.jaypetez.byrdman.art.StageLooks.red
import com.jaypetez.byrdman.art.StageLooks.rgb
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.core.Weather
import com.jaypetez.byrdman.testing.assertArrayEquals
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class StageLooksTest {
    private fun lum(c: Int) = red(c) * 299 + green(c) * 587 + blue(c) * 114

    @Test
    fun everyTimeOfDayHasItsOwnSky() {
        val tops = TimeOfDay.entries.map { StageLooks.sky(it).top }
        val bottoms = TimeOfDay.entries.map { StageLooks.sky(it).bottom }
        assertEquals(TimeOfDay.entries.size, tops.toSet().size)
        assertEquals(TimeOfDay.entries.size, bottoms.toSet().size)
        for (t in TimeOfDay.entries) {
            assertEquals(StageLooks.sky(t).top, StageLooks.skyAt(t, 0f))
            assertEquals(StageLooks.sky(t).bottom, StageLooks.skyAt(t, 1f))
        }
        // Midnight (the night city's) is the darkest, then night; noon the brightest at the top; the
        // evening gets steadily darker.
        val night = lum(StageLooks.sky(TimeOfDay.NIGHT).top)
        val midnight = lum(StageLooks.sky(TimeOfDay.MIDNIGHT).top)
        assertTrue(midnight < night)
        assertTrue(TimeOfDay.entries.filter { it != TimeOfDay.NIGHT && it != TimeOfDay.MIDNIGHT && it != TimeOfDay.STOPPED }.all { lum(StageLooks.sky(it).top) > night })
        // The Clockwork Tower's stopped hour (batch 39) is darker still, the darkest of all, with a warm glow low down.
        assertTrue(lum(StageLooks.sky(TimeOfDay.STOPPED).top) < midnight)
        val glow = StageLooks.sky(TimeOfDay.STOPPED).bottom
        assertTrue(red(glow) > blue(glow) + 15)
        assertTrue(StageLooks.sky(TimeOfDay.MIDNIGHT).rim && StageLooks.sky(TimeOfDay.MIDNIGHT).stars > StageLooks.sky(TimeOfDay.NIGHT).stars)
        assertTrue(lum(StageLooks.sky(TimeOfDay.SUNSET).top) > lum(StageLooks.sky(TimeOfDay.DUSK).top))
        // Sunset glows warm at the horizon.
        val sunset = StageLooks.sky(TimeOfDay.SUNSET).bottom
        assertTrue(red(sunset) > blue(sunset) + 80)
    }

    @Test
    fun tintsWorkLikeALightingFilterAndTilesStayGentle() {
        val t = StageLooks.Tint(rgb(128, 255, 0), rgb(10, 0, 300))
        assertEquals(rgb(64 + 10, 100, 255), t.apply(rgb(128, 100, 77)))
        assertEquals(0x80 shl 24, t.apply(0x80000000.toInt()) and (0xFF shl 24)) // keeps alpha
        assertTrue(StageLooks.sky(TimeOfDay.NOON).backdrop.none)
        assertTrue(StageLooks.sky(TimeOfDay.NOON).tiles.none)
        val white = rgb(255, 255, 255)
        for (time in TimeOfDay.entries) {
            val s = StageLooks.sky(time)
            // The ground changes less than the scenery, and never goes dark.
            assertTrue("$time", lum(s.tiles.apply(white)) >= lum(s.backdrop.apply(white)))
            assertTrue("$time tiles stay light", lum(s.tiles.apply(white)) > 160_000)
        }
        assertTrue(lum(StageLooks.sky(TimeOfDay.NIGHT).backdrop.apply(white)) < 120_000)
    }

    @Test
    fun sunByDayMoonAndRimAfterDark() {
        for (time in TimeOfDay.entries) {
            val s = StageLooks.sky(time)
            val dark = time.afterDark
            assertEquals(time.name, if (dark) StageLooks.BodyKind.MOON else StageLooks.BodyKind.SUN, s.body.kind)
            assertEquals(time.name, dark, s.rim)
            assertEquals(time.name, dark, s.stars > 0)
            // Whole in the sky above the far scenery (which starts 30% down), or setting behind it.
            assertTrue(time.name, s.body.fy - s.body.radius > 0f && s.body.fy < 0.3f)
        }
        // The rim is pale: it shows against the dark sky.
        assertTrue(lum(StageLooks.RIM) > lum(StageLooks.sky(TimeOfDay.NIGHT).bottom) + 150_000)
        val out = FloatArray(3)
        for (i in 0 until 60) {
            StageLooks.star(i, out)
            assertTrue(out[0] in 0f..1f && out[1] > 0f && out[1] < 0.3f && out[2] in 0f..1f)
        }
    }

    @Test
    fun weatherParticlesAreAFunctionOfTickAndIndex() {
        val a = FloatArray(3)
        val b = FloatArray(3)
        for (w in Weather.entries) {
            val n = StageLooks.count(w, reducedMotion = false)
            if (w == Weather.NONE || w == Weather.FOG) assertEquals(0, n)
            else assertTrue("$w has particles", n > 0)
            assertTrue("$w is light ($n)", n <= 100)
            var moved = 0
            for (i in 0 until n) {
                StageLooks.particle(w, i, 1234, 0.7f, false, a)
                StageLooks.particle(w, i, 1234, 0.7f, false, b)
                assertArrayEquals("$w #$i same every time", a, b, 0f)
                assertTrue("$w #$i on screen: ${a.toList()}", a[0] in 0f..1f && a[1] in 0f..1f && a[2] in 0f..1f)
                StageLooks.particle(w, i, 1264, 0.7f, false, b)
                if (a[0] != b[0] || a[1] != b[1]) moved++
            }
            if (n > 0) assertEquals("$w: every particle moves", n, moved)
        }
        // Particles are spread out, not stacked: rain covers most of the screen's width.
        val xs = (0 until StageLooks.count(Weather.RAIN, false)).map { StageLooks.particle(Weather.RAIN, it, 0, 0f, false, a); (a[0] * 10).toInt() }
        assertEquals(10, xs.toSet().size)
    }

    @Test
    fun sandstormBlowsAcrossAndHeatHazeSitsLowAndStill() {
        val a = FloatArray(3)
        val b = FloatArray(3)
        val storm = StageLooks.spec(Weather.SANDSTORM)
        assertEquals(StageLooks.Shape.DUST, storm.shape)
        // Blown sideways, against the run, far faster than it falls.
        assertTrue(storm.drift < 0f && -storm.drift > storm.fall * 4)
        val haze = StageLooks.spec(Weather.HAZE)
        assertEquals(StageLooks.Shape.SHIMMER, haze.shape)
        // Heat haze stays in the low band over the scenery and the ground, and only wobbles.
        for (i in 0 until StageLooks.count(Weather.HAZE, false)) {
            StageLooks.particle(Weather.HAZE, i, 100, 0f, false, a)
            StageLooks.particle(Weather.HAZE, i, 400, 0f, false, b)
            assertTrue("haze #$i low: ${a[1]}", a[1] > 0.3f && a[1] < 0.9f)
            assertTrue("haze #$i barely rises or falls", kotlin.math.abs(a[1] - b[1]) < 0.01f)
        }
        // The sandstorm's wash is see-through: the play field stays readable.
        val washAlpha = StageLooks.SANDSTORM_WASH ushr 24
        assertTrue(washAlpha in 30..100)
    }

    @Test
    fun wispsStreamPastAgainstTheRun_faintAndLevel_andHoldStillWithReducedMotion() {
        val a = FloatArray(3)
        val b = FloatArray(3)
        val wisps = StageLooks.spec(Weather.WISPS)
        assertEquals(StageLooks.Shape.WISP, wisps.shape)
        assertTrue("faint", wisps.alpha <= 0.5f)
        assertTrue("long", wisps.size >= 15f)
        assertTrue("they blow against the run, barely falling", wisps.drift < 0f && kotlin.math.abs(wisps.fall) < kotlin.math.abs(wisps.drift))
        assertTrue("white", red(wisps.color) > 240 && blue(wisps.color) > 240)
        var blown = 0
        val n = StageLooks.count(Weather.WISPS, false)
        for (i in 0 until n) {
            StageLooks.particle(Weather.WISPS, i, 100, 0f, false, a)
            StageLooks.particle(Weather.WISPS, i, 110, 0f, false, b)
            if (kotlin.math.abs(b[0] - a[0]) < 0.5f && b[0] < a[0]) blown++
            StageLooks.particle(Weather.WISPS, i, 100, 0.3f, true, a)
            StageLooks.particle(Weather.WISPS, i, 900, 2.7f, true, b)
            assertArrayEquals("wisp #$i holds still", a, b, 0f)
        }
        assertTrue("blown left: $blown of $n", blown > n * 3 / 4)
    }

    @Test
    fun embersRiseAndAshFalls_andBothHoldStillWithReducedMotion() {
        val a = FloatArray(3)
        val b = FloatArray(3)
        val embers = StageLooks.spec(Weather.EMBERS)
        assertEquals(StageLooks.Shape.SPARK, embers.shape)
        assertTrue("embers rise", embers.fall < 0f)
        assertTrue("embers are hot", red(embers.color) > 220 && blue(embers.color) < 120)
        val ash = StageLooks.spec(Weather.ASH)
        assertEquals(StageLooks.Shape.FLAKE, ash.shape)
        assertTrue("ash falls, slower than snow", ash.fall > 0f && ash.fall < StageLooks.spec(Weather.SNOW).fall)
        assertTrue("ash is grey", kotlin.math.abs(red(ash.color) - blue(ash.color)) < 20 && red(ash.color) < 200)
        var risen = 0
        var fallen = 0
        for ((w, n) in listOf(Weather.EMBERS to StageLooks.count(Weather.EMBERS, false), Weather.ASH to StageLooks.count(Weather.ASH, false))) {
            for (i in 0 until n) {
                StageLooks.particle(w, i, 100, 0f, false, a)
                StageLooks.particle(w, i, 110, 0f, false, b)
                // Over ten ticks (no wrap round the screen) an ember goes up the screen, ash down.
                if (kotlin.math.abs(b[1] - a[1]) < 0.5f) {
                    if (w == Weather.EMBERS && b[1] < a[1]) risen++
                    if (w == Weather.ASH && b[1] > a[1]) fallen++
                }
                // Reduced motion: the same spot at any tick and any camera.
                StageLooks.particle(w, i, 100, 0.3f, true, a)
                StageLooks.particle(w, i, 900, 2.7f, true, b)
                assertArrayEquals("$w #$i holds still", a, b, 0f)
            }
        }
        assertTrue("embers rose: $risen", risen > StageLooks.count(Weather.EMBERS, false) * 3 / 4)
        assertTrue("ash fell: $fallen", fallen > StageLooks.count(Weather.ASH, false) * 3 / 4)
        assertTrue(StageLooks.count(Weather.EMBERS, true) < StageLooks.count(Weather.EMBERS, false))
    }

    @Test
    fun specsAndColoursAreMadeOnceNotPerFrame() {
        // The draw loop asks for these per particle, 60 times a second: they must not be rebuilt.
        for (w in Weather.entries) assertTrue("$w", StageLooks.spec(w) === StageLooks.spec(w))
        for (t in TimeOfDay.entries) assertTrue("$t", StageLooks.sky(t) === StageLooks.sky(t))
        // The colours the renderer used to work out every frame now live on the spec and the sky.
        val leaves = StageLooks.spec(Weather.LEAVES)
        assertEquals(StageLooks.Tint(rgb(200, 185, 185), 0).apply(leaves.color), leaves.altColor)
        val dusk = StageLooks.sky(TimeOfDay.DUSK)
        assertEquals(StageLooks.Tint(rgb(150, 150, 150), rgb(110, 112, 118)).apply(dusk.bottom), dusk.fog)
    }

    @Test
    fun reducedMotionHoldsTheWeatherStill() {
        val a = FloatArray(3)
        val b = FloatArray(3)
        for (w in Weather.entries) {
            val n = StageLooks.count(w, reducedMotion = true)
            assertTrue("$w fewer", n <= StageLooks.count(w, false) / 2)
            for (i in 0 until n) {
                StageLooks.particle(w, i, 0, 0f, true, a)
                StageLooks.particle(w, i, 999, 3.3f, true, b)
                assertArrayEquals("$w #$i still", a, b, 0f)
            }
        }
        for (i in 0 until StageLooks.FOG_BANDS) {
            StageLooks.fogBand(i, 0, 0f, true, a)
            StageLooks.fogBand(i, 777, 2f, true, b)
            assertArrayEquals(a, b, 0f)
            StageLooks.fogBand(i, 777, 2f, false, b)
            assertNotEquals(a[0], b[0])
        }
    }

    @Test
    fun stagesOfAWorldEachGetTheirOwnSky() {
        val content = Content.default
        for ((world, stages) in content.stages.groupBy { it.id.substringBefore('-') }) {
            val skies = stages.map { StageLooks.sky(it.look.time).top }
            assertEquals("world $world", stages.size, skies.toSet().size)
        }
        // The bosses are at night, with the rim on.
        for (boss in listOf("1-5", "2-5", "3-5", "4-5")) assertTrue(StageLooks.sky(content.stage(boss).look.time).rim)
        assertFalse(StageLooks.sky(content.stage("1-1").look.time).rim)
    }
}
