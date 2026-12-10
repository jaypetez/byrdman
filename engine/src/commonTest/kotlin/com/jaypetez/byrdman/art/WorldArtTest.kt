package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Words
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.test.Test

/** Launch batch 16: the stars, rocks, floods, level ends, basalt and pits (#202, #229, #231, #219, #197, #221). */
class WorldArtTest {
    private fun red(c: Int) = c shr 16 and 255
    private fun green(c: Int) = c shr 8 and 255
    private fun blue(c: Int) = c and 255

    @Test
    fun `a star is a gold five-pointed star never the blue big-coin gem and each is lit for what earns it - issue 202`() {
        val out = FloatArray(20)
        StarArt.corners(0f, 0f, 100f, out)
        // Ten corners inside the box, the first a point straight up.
        for (k in 0 until 10) assertTrue("corner $k inside", out[2 * k] in 0f..100f && out[2 * k + 1] in 0f..100f)
        assertEquals(50f, out[0], 0.01f)
        assertTrue("points up", out[1] < out[3] && out[1] < 20f)
        // Gold: warm and bright, not the gem's blue.
        assertTrue(red(StarArt.FILL) > 200 && green(StarArt.FILL) > 150 && blue(StarArt.FILL) < 100)
        assertTrue("an empty slot is dark", red(StarArt.EMPTY_FILL) < 80 && blue(StarArt.EMPTY_FILL) < 90)
        // Each star is lit for its own rule, and the lit ones add up to the result's stars.
        assertEquals(listOf("Finished", "All big coins", "No hits or falls"), Words.STAR_CAPTIONS)
        for (big in 0..3) for (lost in 0..1) for (deaths in 0..1) {
            val r = StageResult("1-1", 1000, 10, big, 3, lost, deaths, 0)
            val lit = (0 until 3).map { StarArt.earned(it, r) }
            assertEquals(r.stars, lit.count { it })
            assertEquals(r.allBigCoins, lit[1])
            assertEquals(r.flawless, lit[2])
        }
    }

    @Test
    fun `the third star's caption names a fall too so a pit fall with every heart kept isn't told it broke a rule it kept - issue 202`() {
        // A fall into a pit is a retry, not a lost heart: the run ends with every heart, and star 3 stays dim.
        val r = StageResult("1-1", 1000, 10, 3, 3, heartsLost = 0, deaths = 1, score = 0)
        assertTrue(!StarArt.earned(2, r))
        val caption = Words.STAR_CAPTIONS[2]
        assertTrue("\"$caption\" says a fall counts", caption.contains("fall", ignoreCase = true))
        assertTrue("\"$caption\" doesn't claim only hearts count", !caption.contains("heart", ignoreCase = true))
        // Short enough for the results' 18-unit caption at 2.8 units (about half a unit a letter at that size).
        assertTrue("\"$caption\" is short", caption.length <= 16)
    }

    @Test
    fun `falling rocks are an outlined boulder or icicle of their own and a landed one looks different never the ground's dirt - issue 229`() {
        val fills = listOf(TileArt.MEADOW, TileArt.FOREST, TileArt.SNOW, TileArt.DESERT, TileArt.VOLCANO, TileArt.SKY, TileArt.NIGHT, TileArt.REEF, TileArt.MOON, TileArt.CLOCK)
            .flatMap { it.fill.toList() + listOf(it.topSingle, it.topLeft, it.topMiddle, it.topRight) }
        assertTrue("the rock is not a ground tile (it was 5, the dirt fill)", TileArt.item(EntityKind.ROCK) !in fills)
        for ((name, rows) in RockArt.ALL) {
            val px = RockArt.pixels(rows)
            assertEquals("$name is 18 x 18", 18 * 18, px.size)
            assertTrue("$name: every row 18 wide", rows.all { it.length == 18 } && rows.size == 18)
            assertTrue("$name has a dark outline", rows.any { 'K' in it || 'k' in it })
        }
        assertEquals("icicle", RockArt.name(TileArt.SNOW, landed = false))
        assertEquals("icicleLanded", RockArt.name(TileArt.SNOW, landed = true))
        assertEquals("rock", RockArt.name(TileArt.DESERT, landed = false))
        assertEquals("rockLanded", RockArt.name(TileArt.MEADOW, landed = true))
        assertNotEquals(RockArt.ROCK, RockArt.ROCK_LANDED)
        // The boulder is grey stone, not the dirt's orange.
        val stone = RockArt.PALETTE.getValue('R')
        assertTrue("grey, not orange", abs(red(stone) - blue(stone)) < 20)
    }

    @Test
    fun `every rock picture fills the square it hurts over so a hit never comes from empty air - issue 229`() {
        // The core's rock box: ROCK_SIZE square, inset (TILE - ROCK_SIZE) / 2 in the 18 px tile the picture fills.
        val inset = ((Config.TILE - Config.ROCK_SIZE) / 2f).toInt()
        assertEquals(inset..inset + Config.ROCK_SIZE.toInt() - 1, RockArt.HURT_BOX)
        val box = RockArt.HURT_BOX
        for ((name, rows) in RockArt.ALL) {
            val px = RockArt.pixels(rows)
            fun solid(r: Int, c: Int) = px[r * 18 + c] ushr 24 != 0
            // Every row and column of the box has art in it: its top rows too (a landed rock or heap of
            // shards started at row 4 or 5), and a falling icicle's tip is no 2 px needle.
            for (r in box) assertTrue("$name: row $r of the hurt box has at least 3 px of art", box.count { solid(r, it) } >= 3)
            for (c in box) assertTrue("$name: column $c of the hurt box has at least 3 px of art", box.count { solid(it, c) } >= 3)
            val filled = box.sumOf { r -> box.count { c -> solid(r, c) } }
            val share = filled / (box.count() * box.count()).toFloat()
            assertTrue("$name fills ${(share * 100).toInt()}% of its hurt box", share >= 0.75f)
        }
    }

    @Test
    fun `a flood drains over just under a second when it ends instead of vanishing - issue 231`() {
        val top = 120f
        assertEquals(top, FloodLook.drainedTop(top, 0), 0f)
        // A few ticks after the section ends (floodTick -1) it is still there, a little lower.
        for (t in 1..8) assertTrue("tick $t: ${FloodLook.drainedTop(top, t)}", FloodLook.drainedTop(top, t) in 1f..top)
        var last = top
        for (t in 1..FloodLook.DRAIN_TICKS) {
            val now = FloodLook.drainedTop(top, t)
            assertTrue("sinks", now <= last)
            last = now
        }
        assertEquals(0f, FloodLook.drainedTop(top, FloodLook.DRAIN_TICKS), 0f)
        assertTrue("under a second", FloodLook.DRAIN_TICKS in 30..60)
    }

    @Test
    fun `the ground carries on past every stage's finish door to the edge of a wide phone - issue 219`() {
        // A 2400 x 1080 phone shows 2400 / (1080 / 270) / 18 tiles; the bird stands PLAYER_SCREEN_X in.
        val ahead = ceil((2400f / (1080f / (Config.VIEW_ROWS * Config.TILE)) - Config.PLAYER_SCREEN_X) / Config.TILE.toDouble()).toInt() + 1
        for (s in Content.default.stages) {
            val g = Game.stage(s.id)
            val flag = g.level.entities.filter { it.kind == EntityKind.FINISH }.maxOfOrNull { it.x } ?: continue
            val col = (flag / Config.TILE).toInt()
            for (c in col..col + ahead) for (row in 0..1) {
                val drawn = TileArt.drawn(g.tileAt(c, row), c, row, g.level.widthTiles, g.level.endless)
                assertEquals("${s.id}: ground at column $c (flag at $col), row $row", Tile.SOLID, drawn)
            }
            // Nothing else appears out there.
            assertEquals(Tile.EMPTY, TileArt.drawn(g.tileAt(col + ahead, 2), col + ahead, 2, g.level.widthTiles, g.level.endless))
        }
    }

    /** [c] through a 4 x 5 colour matrix (Android's `ColorMatrix`, each channel clamped to 0..255). */
    private fun through(m: FloatArray?, c: Int): Int {
        if (m == null) return c
        val rgb = floatArrayOf(red(c).toFloat(), green(c).toFloat(), blue(c).toFloat())
        fun ch(k: Int) = (m[5 * k] * rgb[0] + m[5 * k + 1] * rgb[1] + m[5 * k + 2] * rgb[2] + m[5 * k + 4]).toInt().coerceIn(0, 255)
        return StageLooks.rgb(ch(0), ch(1), ch(2))
    }

    /** A colour of [theme]'s ground as drawn at [time]: its own matrix first, then the time's tile tint (GameRenderer.updateGround). */
    private fun drawnGround(theme: TileArt.Theme, c: Int, time: TimeOfDay) = StageLooks.sky(time).tiles.apply(through(theme.ground, c))

    /** The earth a pit cuts through in [theme]: the sheet's plain earth, or the night city's brick. */
    private fun earthOf(theme: TileArt.Theme) = if (theme === TileArt.NIGHT) NightSprites.PALETTE.getValue('B') else StageLooks.rgb(203, 129, 94)

    /**
     * The pale crust along the ground's top (what a pit's edge shows), before the theme's matrix: the
     * sheet's grass (the volcano's turns to ash), snow, sand, or the night city's moonlit slate.
     */
    private fun crustOf(theme: TileArt.Theme) = when (theme) {
        TileArt.MEADOW, TileArt.FOREST, TileArt.VOLCANO -> StageLooks.rgb(54, 227, 119)
        TileArt.DESERT, TileArt.REEF -> StageLooks.rgb(247, 195, 130)
        TileArt.NIGHT -> NightSprites.PALETTE.getValue('S')
        else -> StageLooks.rgb(255, 255, 255) // snow-capped (Snowy Peaks, the Moon, the tower) and the castle's white top
    }

    /** Every ground, backdrop and time of day a pit is drawn in: each stage's own, Endless's, the daily's and a remix's picks, and the credits flight's sections. */
    private fun pitScenes(): List<Triple<String, TileArt.Theme, Pair<BackdropArt.BackdropSet, TimeOfDay>>> {
        val content = Content.default
        val out = ArrayList<Triple<String, TileArt.Theme, Pair<BackdropArt.BackdropSet, TimeOfDay>>>()
        for (s in content.stages) {
            out += Triple(s.id, TileArt.forWorld(Progress.worldOf(s.id)), BackdropArt.of(s.backdrop) to content.lookFor(s.id, 0L).time)
        }
        for (b in com.jaypetez.byrdman.core.StageBackdrop.ENDLESS) for (l in com.jaypetez.byrdman.core.StageLook.ENDLESS) {
            out += Triple("endless $b", TileArt.MEADOW, BackdropArt.of(b) to l.time)
        }
        // The daily and a remix: the Meadow's ground (their ids are no world's) over the daily's picks.
        for (b in com.jaypetez.byrdman.core.StageBackdrop.DAILY) for (l in com.jaypetez.byrdman.core.StageLook.DAILY) {
            out += Triple("daily/remix $b", TileArt.MEADOW, BackdropArt.of(b) to l.time)
        }
        // The credits flight: each world's section in its own ground, backdrop and time.
        for (sec in com.jaypetez.byrdman.core.Credits.sections(content)) {
            out += Triple("credits world ${sec.world}", TileArt.forWorld(sec.world), BackdropArt.of(sec.backdrop) to sec.look.time)
        }
        return out
    }

    @Test
    fun `a pit stands out from the ground as each stage draws it its world's earth and crust included - issue 221`() {
        // The darkest a pit can get: pit() pushes towards PIT_DARK and stops there.
        val darkest = StageLooks.rgb(22, 18, 30)
        var reachable = 0
        var dark = 0
        val bad = ArrayList<String>()
        for ((name, theme, scene) in pitScenes()) {
            val (set, time) = scene
            if (set.openAir) continue // the sky castle: a pit is a drop into the sky, not a hole in earth
            val pit = BackdropArt.pit(set, time)
            val earth = drawnGround(theme, earthOf(theme), time)
            val hex = "pit ${pit.toUInt().toString(16)}, earth ${earth.toUInt().toString(16)}"
            if (BackdropArt.contrast(darkest, earth) >= 3f) {
                // Earth a pit can reach 3:1 against: it must.
                val c = BackdropArt.contrast(pit, earth)
                if (c < 3f) bad += "$name (${theme.name}, $time): $hex: $c"
                reachable++
            } else {
                // Earth darker than any pit could be 3:1 from (the volcano's basalt, the tower's oak): the
                // pit stays the darker of the two, and the ground's pale crust, along the pit's edge, reads 3:1.
                if (BackdropArt.contrast(pit, darkest) >= BackdropArt.contrast(earth, darkest)) bad += "$name (${theme.name}, $time): $hex: the pit is not darker"
                val top = drawnGround(theme, crustOf(theme), time)
                val c = BackdropArt.contrast(top, pit)
                if (c < 3f) bad += "$name (${theme.name}, $time): crust ${top.toUInt().toString(16)} vs pit ${pit.toUInt().toString(16)}: $c"
                dark++
            }
        }
        assertEquals("${bad.size} scenes:\n" + bad.joinToString("\n"), emptyList<String>(), bad)
        assertTrue("stages on reachable earth: $reachable", reachable > 50)
        assertTrue("stages on dark earth (the volcano at least): $dark", dark >= 5)
        // The sandstorm's wash (4-3) stops at the ground's top, so it never lightens a pit.
        val h = 1080f
        val groundTop = h - 2 * Config.TILE * (h / (Config.VIEW_ROWS * Config.TILE))
        assertTrue(StageLooks.washBottom(h) <= groundTop + 0.5f)
        assertTrue(StageLooks.washBottom(h) >= groundTop - 0.5f)
    }

    @Test
    fun `a crumbling basalt slab's crust stands out from the volcano's backdrop and pits at every time it is used - issue 197`() {
        val crust = VolcanoSprites.PALETTE.getValue(VolcanoSprites.BASALT[1][1])
        val content = Content.default
        var checked = 0
        for (s in content.stages.filter { Progress.worldOf(it.id) == 5 }) {
            val time = content.lookFor(s.id, 0L).time
            val set = BackdropArt.of(s.backdrop)
            val top = StageLooks.sky(time).tiles.apply(crust)
            // Every colour of the baked backdrop's layers, and the pit's.
            // (Not the scenery's own glowing lava flows: they are meant to burn bright.)
            val behind = set.layers.filter { it.kind != BackdropArt.Kind.LAVA_FLOW }.flatMap { listOf(it.color, it.shade) }.map { StageLooks.sky(time).backdrop.apply(it) } + BackdropArt.pit(set, time)
            // The slab reads against everything behind it: its pale crust against dark scenery (the
            // dusk cave, the night), its dark rock against pale scenery (noon). Before the crust, the
            // night bridge was 1.35:1 against its sky and the dusk slabs 1.1 to 1.5:1.
            val rock = StageLooks.sky(time).tiles.apply(VolcanoSprites.PALETTE.getValue('S'))
            for (b in behind) {
                val c = maxOf(BackdropArt.contrast(top, b), BackdropArt.contrast(rock, b))
                assertTrue("${s.id} $time: the slab vs ${b.toUInt().toString(16)}: $c", c >= 2.5f)
            }
            checked++
        }
        assertTrue(checked >= 5)
    }
}
