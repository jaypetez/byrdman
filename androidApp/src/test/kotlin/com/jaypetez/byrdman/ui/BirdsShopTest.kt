package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.art.ByrdmanSprites
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.core.Bird
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Replay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Batch 32: the birds page of the shop, its save keys (version 10), ghosts per bird, and the birds' marks. */
class BirdsShopTest {
    /** 16:9 and 4:3 phones and tablets. */
    private val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 2960f to 1440f) + PlatformLayoutTest.TABLETS

    private fun withCoins(n: Int): Progress = Progress.decode("v=8;wallet=$n")

    private fun menu(p: Progress) = Menu(Content.default, p) { LocalDate.of(2026, 11, 28) }

    private fun Menu.tapButton(id: String, w: Float = 1920f, h: Float = 1080f) {
        // A person's taps, not a double tap: the shop's confirm counts only after its guard (#159).
        tick(Menu.CONFIRM_TICKS)
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun assertFits(what: String, all: List<Button>, w: Float, h: Float) {
        for (b in all) assertTrue("$what: ${b.id} on screen at ${w}x$h", b.top >= 0 && b.bottom <= h && b.left >= 0 && b.right <= w)
        for (i in all.indices) for (j in i + 1 until all.size) {
            val b = all[i]
            val o = all[j]
            assertFalse("$what: ${b.id} overlaps ${o.id} at ${w}x$h", b.left < o.right && o.left < b.right && b.top < o.bottom && o.top < b.bottom)
        }
    }

    // ------------------------------------------------------------------ rules

    @Test
    fun `only the standard bird is owned at first, and birds are bought once with earned coins, then chosen`() {
        val p = withCoins(1000)
        val birds = p.birds
        assertEquals(Bird.STANDARD, birds.chosen)
        assertEquals(listOf(Bird.STANDARD), Bird.entries.filter { birds.owns(it) })
        assertFalse("not owned: can't be chosen", birds.choose(Bird.HOPPER))
        assertTrue(birds.buy(Bird.HOPPER, p.goals))
        assertEquals(400, p.goals.wallet)
        assertFalse("bought once", birds.buy(Bird.HOPPER, p.goals))
        assertFalse("too dear now", birds.buy(Bird.TOUGH, p.goals))
        assertEquals(400, p.goals.wallet)
        assertEquals("buying doesn't choose", Bird.STANDARD, birds.chosen)
        assertTrue(birds.choose(Bird.HOPPER))
        assertEquals(Bird.HOPPER, birds.chosen)
        // Every bird but the standard one has a coin price; none is sold any other way.
        for (c in Birds.CARDS) assertEquals(c.bird.name, c.bird == Bird.STANDARD, c.price == 0)
        assertEquals(Bird.entries, Birds.CARDS.map { it.bird })
        p.clear()
        assertEquals(Bird.STANDARD, p.birds.chosen)
        assertFalse(p.birds.owns(Bird.HOPPER))
    }

    @Test
    fun `the birds page buys with two taps, chooses, and its pick is what stages play`() {
        val m = menu(withCoins(2000))
        m.tapButton("shop")
        m.tapButton("birds")
        assertEquals(Bird.STANDARD, (m.screen as Screen.Birds).selected)
        assertEquals(Words.PLAYING to false, m.birdAction(Bird.STANDARD))
        m.tapButton("bird:glider")
        assertEquals("BUY: 800 COINS" to true, m.birdAction(Bird.GLIDER))
        m.tapButton("birdAction")
        assertEquals("TAP AGAIN TO BUY" to true, m.birdAction(Bird.GLIDER))
        assertEquals("the first tap only asks", 2000, m.progress.goals.wallet)
        m.tapButton("birdAction")
        assertEquals(1200, m.progress.goals.wallet)
        assertEquals(Words.CHOOSE to true, m.birdAction(Bird.GLIDER))
        m.tapButton("birdAction")
        assertEquals(Bird.GLIDER, m.chosenBird)
        assertEquals(Words.PLAYING to false, m.birdAction(Bird.GLIDER))
        // A bird the wallet can't pay for: greyed.
        m.progress.goals.spend(1000)
        assertEquals("NEED 1000 COINS" to false, m.birdAction(Bird.TOUGH))
        // Back to the shop, and from there to the title.
        m.tapButton("back")
        assertTrue(m.screen is Screen.Shop)
        m.back()
        assertEquals(Screen.Title, m.screen)
    }

    @Test
    fun `the shop's BIRDS button fits beside every tab, and the birds page fits, on 16 by 9 and 4 by 3`() {
        for ((w, h) in sizes) {
            val m = menu(withCoins(5000))
            m.tapButton("shop", w, h)
            for (t in m.shopTabs) {
                m.tapButton("shop:$t", w, h)
                val bs = m.buttons(w, h)
                assertTrue(bs.any { it.id == "birds" })
                assertFits("shop $t", bs + ShopLayout.preview(w, h), w, h)
                // Clear of the SHOP title (about 24 units wide at its 9-unit size) in the middle.
                val u = h / 100f
                assertTrue("BIRDS clear of the title at ${w}x$h", ShopLayout.birdsButton(w, h).right < w / 2 - 13 * u)
            }
            m.tapButton("birds", w, h)
            val page = m.buttons(w, h)
            assertEquals(listOf("back") + Bird.entries.map { "bird:${it.id}" } + "birdAction", page.map { it.id })
            assertFits("birds page", page + ShopLayout.preview(w, h), w, h)
            val u = h / 100f
            for (b in page.filter { it.id.startsWith("bird:") }) assertTrue("${b.id} at ${w}x$h", b.right - b.left > 18 * u && b.bottom - b.top > 25 * u)
            // The line under the title (27 units) sits between the header and the cards.
            assertTrue(page.filter { it.id.startsWith("bird:") }.all { it.top > 30 * u })
        }
    }

    @Test
    fun `the birds page's and the upgrades' actions each keep their own KDoc, none stacked on another`() {
        val src = java.io.File("src/main/kotlin/com/jaypetez/byrdman/ui/Menu.kt").readText().replace("\r\n", "\n")
        // A many-line KDoc's closing line straight above another KDoc: the first one documents nothing.
        assertFalse("a KDoc block straight after another (one of them documents nothing)", Regex("""\n\s*\*/\n\s*/\*\*""").containsMatchIn(src))
        fun docOf(decl: String): String {
            val at = src.indexOf(decl)
            assertTrue(decl, at > 0)
            val end = src.lastIndexOf("*/", at)
            assertTrue("$decl has its KDoc right above it", src.substring(end + 2, at).isBlank())
            return src.substring(src.lastIndexOf("/**", end), end)
        }
        assertTrue(docOf("fun upgradeAction(").contains("power-up [u]"))
        assertTrue(docOf("fun birdAction(").contains("birds page"))
    }

    // ------------------------------------------------------------------ save (version 10)

    @Test
    fun `birds survive a save and load, in version 10`() {
        val p = withCoins(3000)
        p.birds.buy(Bird.TOUGH, p.goals)
        p.birds.buy(Bird.DASHER, p.goals)
        p.birds.choose(Bird.TOUGH)
        val text = p.encode()
        assertTrue(Progress.VERSION >= 10)
        assertTrue(text, text.startsWith("v=${Progress.VERSION};"))
        assertTrue(text, "birds=standard,dasher,tough" in text && "bird=tough" in text)
        val back = Progress.decode(text)
        assertEquals(Bird.TOUGH, back.birds.chosen)
        for (b in Bird.entries) assertEquals(b.name, p.birds.owns(b), back.birds.owns(b))
        assertEquals(text, back.encode())
    }

    /** The bird keys a save from before version 10 gains when written again. */
    private val standardOnly = ";birds=standard;bird=standard"

    @Test
    fun `a real version 9 save (main's encoder, with pool=) reads unchanged into version 10 with only the standard bird`() {
        // Written by main's encoder at 8bb15de (feathers, #76): a feather run's tier-1 finds, the
        // 22-mission pool marker, a skin, power-up levels and both Endless bests.
        val v9 = "v=9;endless=40;endless.pu=900;1-1=3;1-2=2;iron=;time=;wallet=1850;ach=0;mseq=3;pool=22;m0=0;mp0=0;m1=1;mp1=0;" +
            "m2=2;mp2=0;s.earned=0;s.runs=0;s.stages=0;s.jumps=0;s.doubles=0;s.slides=0;s.throws=0;s.coins=0;s.big=0;s.defeats=0;" +
            "s.bosses=0;s.deaths=0;s.checkpoints=0;s.powerups=0;s.dist=0;s.ticks=0;s.missions=0;s.dailies=0;s.feathers=0;" +
            "skins=classic,robin;hats=none;skin=robin;hat=none;d.last=-1;d.streak=0;d.top=0;d.bday=-1;d.best=0;d.paid=;ev.hats=;" +
            "up.magnet=1;up.mega=0;up.rocket=2;fe.1-1=21,0,0@d9212503"
        val p = Progress.decode(v9)
        assertEquals(Bird.STANDARD, p.birds.chosen)
        assertEquals(listOf(Bird.STANDARD), Bird.entries.filter { p.birds.owns(it) })
        // Every key of it comes back exactly (the missions are not renumbered again), then the bird keys.
        assertEquals("v=${Progress.VERSION}" + v9.removePrefix("v=9").replace("pool=22;", "pool=${Goals.POOL.size};") + standardOnly, p.encode())
        assertEquals(p.encode(), Progress.decode(p.encode()).encode())
        assertEquals(1850, p.goals.wallet)
        assertEquals(2, p.upgrades.level(Upgrade.ROCKET))
    }

    @Test
    fun `a version 8 save chains through the feathers' migration (v9) and the birds' (v10)`() {
        // Missions numbered against the old 20-mission pool, upgrades and both Endless bests.
        val v8 = "v=8;endless=40;endless.pu=900;1-1=3;wallet=777;ach=3;mseq=26;m0=21;mp0=5;m1=24;mp1=2;m2=25;mp2=0;up.magnet=1;up.mega=0;up.rocket=2"
        // What main's v9 build (8bb15de) writes for it: the missions moved to the 22-mission pool, `pool=22`.
        val asV9 = "v=9;endless=40;endless.pu=900;1-1=3;iron=;time=;wallet=777;ach=3;mseq=28;pool=22;m0=23;mp0=5;m1=26;mp1=2;" +
            "m2=27;mp2=0;s.earned=0;s.runs=0;s.stages=0;s.jumps=0;s.doubles=0;s.slides=0;s.throws=0;s.coins=0;s.big=0;" +
            "s.defeats=0;s.bosses=0;s.deaths=0;s.checkpoints=0;s.powerups=0;s.dist=0;s.ticks=0;s.missions=0;s.dailies=0;" +
            "s.feathers=0;skins=classic;hats=none;skin=classic;hat=none;d.last=-1;d.streak=0;d.top=0;d.bday=-1;d.best=0;d.paid=;" +
            "ev.hats=;up.magnet=1;up.mega=0;up.rocket=2"
        val p = Progress.decode(v8)
        // Then version 14 (#156): the same missions on the same lap (lap 2) of the 59-mission pool,
        // and the deal starts that lap again, shuffled.
        val n = Goals.POOL.size
        val asV14 = asV9.removePrefix("v=9").replace("mseq=28;pool=22;m0=23;mp0=5;m1=26;mp1=2;m2=27;", "mseq=$n;pool=$n;m0=${n + 1};mp0=5;m1=${n + 4};mp1=2;m2=${n + 5};")
        assertEquals("the same as v8 -> v9, plus the standard bird", "v=${Progress.VERSION}" + asV14 + standardOnly, p.encode())
        // ...and the same as reading main's v9 output: the two paths meet.
        assertEquals(p.encode(), Progress.decode(asV9).encode())
        assertEquals(Bird.STANDARD, p.birds.chosen)
        // Bird keys in a save older than birds (an edit) are dropped: version 10 brought them.
        val edited = Progress.decode("v=9;pool=22;birds=standard,glider;bird=glider")
        assertEquals(Bird.STANDARD, edited.birds.chosen)
        assertFalse(edited.birds.owns(Bird.GLIDER))
    }

    @Test
    fun `a damaged birds key can't break the save`() {
        val p = Progress.decode("v=10;birds=standard,nope,,hopper;bird=glider")
        assertTrue(p.birds.owns(Bird.HOPPER))
        assertEquals("a chosen bird not owned: the standard one plays", Bird.STANDARD, p.birds.chosen)
        val q = Progress.decode("v=10;birds=;bird=zzz")
        assertTrue(q.birds.owns(Bird.STANDARD))
        assertEquals(Bird.STANDARD, q.birds.chosen)
    }

    // ------------------------------------------------------------------ ghosts

    @Test
    fun `stage ghosts are keyed by bird, ranked runs keep their keys, and a ghost fits only its own bird`() {
        val day = LocalDate.of(2026, 11, 28)
        assertEquals("1-1", GhostStore.keyFor(Game.stage("1-1"), day))
        assertEquals("1-1.hopper", GhostStore.keyFor(Game.stage("1-1", bird = Bird.HOPPER), day))
        assertEquals("1-1.tough", GhostStore.keyFor(Game.stage("1-1", bird = Bird.TOUGH), day))
        assertNull("Iron has no ghost, and plays the standard bird", GhostStore.keyFor(Game.stage("1-1", iron = true, bird = Bird.HOPPER), day))
        assertEquals("the daily's key is the day's, its run the standard bird's", GhostStore.dailyKey(day), GhostStore.keyFor(Game.daily(DailyRecord.seedFor(day)), day))
        val hop = Replay(Mode.STAGE, 0, "1-1", listOf(0), bird = Bird.HOPPER)
        val std = Replay(Mode.STAGE, 0, "1-1", listOf(0))
        assertTrue(GhostStore.fits("1-1.hopper", hop))
        assertFalse(GhostStore.fits("1-1", hop))
        assertFalse(GhostStore.fits("1-1.hopper", std))
        assertFalse(GhostStore.fits("1-1.glider", hop))
        assertTrue(GhostStore.fits("1-1", std))
    }

    @Test
    fun `a ghost saved for one bird never shows for another`() {
        val dir = java.nio.file.Files.createTempDirectory("ghosts").toFile()
        try {
            val store = GhostStore(dir)
            val game = Game.stage("0-1", bird = Bird.GLIDER)
            val rec = playOut(game)
            val key = GhostStore.keyFor(game, LocalDate.of(2026, 11, 28))!!
            assertTrue(store.offer(key, game.result!!, rec))
            assertEquals(listOf("0-1.glider"), store.keys())
            assertEquals(Bird.GLIDER, store.load("0-1.glider")!!.replay.bird)
            assertNull("the standard bird's key has no ghost", store.load("0-1"))
            assertFalse("a glider run isn't offered as the standard bird's", store.offer("0-1", game.result!!, rec))
        } finally {
            dir.deleteRecursively()
        }
    }

    // ------------------------------------------------------------------ looks

    @Test
    fun `each bird's chest mark is inside the body, keeps the standard outline on every frame, and differs from the others`() {
        for ((frame, all) in ByrdmanSprites.ALL) {
            val plain = ByrdmanSprites.trim(all)
            for (bird in Bird.entries) {
                val marked = ByrdmanSprites.mark(plain, bird)
                assertEquals("$bird $frame: same size", plain.map { it.length }, marked.map { it.length })
                for (r in plain.indices) for (c in plain[r].indices) {
                    val was = plain[r][c]
                    val now = marked[r][c]
                    if (was == '.' || was == 'K') assertEquals("$bird $frame ($c,$r): the outline and the space round him are the standard bird's", was, now)
                    if (now == 'M') {
                        // A body pixel on each side: the mark never touches the outline.
                        for ((dc, dr) in listOf(-1 to 0, 1 to 0)) assertTrue("$bird $frame ($c,$r) inside", plain[r + dr][c + dc] !in ".K")
                    }
                }
                val marks = marked.sumOf { row -> row.count { it == 'M' } }
                if (bird == Bird.STANDARD) assertEquals(0, marks) else assertTrue("$bird $frame: $marks", marks >= 3)
            }
        }
        assertEquals("four different marks", 4, ByrdmanSprites.MARKS.values.toSet().size)
    }

    @Test
    fun `every bird looks different on its card - issue 100`() {
        // Each pair of birds differs on at least 8% of a frame's drawn pixels, on every frame, in
        // the classic look and in every skin: their scarves, not only the 3x3 chest marks. A pixel
        // only counts when the two colours are clearly apart (CIE76 ΔE 20 or more).
        for (skin in Cosmetics.ALL_SKINS) for ((frame, all) in ByrdmanSprites.ALL) {
            val plain = ByrdmanSprites.trim(all)
            val drawn = Bird.entries.associateWith { bird ->
                ByrdmanSprites.pixels(ByrdmanSprites.mark(plain, bird), ByrdmanSprites.palette(skin, Cosmetics.NO_HAT, bird))
            }
            val opaque = drawn.getValue(Bird.STANDARD).count { it != 0 }
            for (a in Bird.entries) for (b in Bird.entries) {
                if (a.ordinal >= b.ordinal) continue
                val pa = drawn.getValue(a)
                val pb = drawn.getValue(b)
                val differ = pa.indices.count { pa[it] != pb[it] && (pa[it] == 0 || pb[it] == 0 || ByrdmanSprites.deltaE(pa[it], pb[it]) >= 20.0) }
                assertTrue("${skin.id} $frame: $a and $b differ on $differ of $opaque pixels", differ >= opaque * 0.08)
            }
        }
        // On every skin (coin, Supporter), each bird's scarf reads on that bird: ΔE 30 or more from
        // its body, belly, outline and the skin's own scarf, and from every other bird's scarf.
        for (skin in Cosmetics.ALL_SKINS) {
            val own = { k: Char -> skin.colors[k] ?: ByrdmanSprites.PALETTE.getValue(k) }
            val scarves = Bird.entries.mapNotNull { b -> ByrdmanSprites.scarf(skin, b)?.let { b to it.first } }
            assertEquals("${skin.id}: every bird but the standard one has its own scarf", Bird.entries.size - 1, scarves.size)
            for ((bird, c) in scarves) {
                for (k in "YyKR") {
                    val d = ByrdmanSprites.deltaE(c, own(k))
                    assertTrue("${skin.id} $bird: scarf ${Integer.toHexString(c)} vs '$k' ${Integer.toHexString(own(k))}: ΔE ${"%.1f".format(d)}", d >= 30.0)
                }
                for ((other, o) in scarves) if (other != bird) {
                    assertTrue("${skin.id}: $bird and $other scarves too alike", ByrdmanSprites.deltaE(c, o) >= 30.0)
                }
            }
        }
        // The standard bird keeps the skin's own scarf.
        for (skin in Cosmetics.ALL_SKINS) assertEquals(ByrdmanSprites.palette(skin, Cosmetics.NO_HAT), ByrdmanSprites.palette(skin, Cosmetics.NO_HAT, Bird.STANDARD))
    }

    @Test
    fun `a chest mark stands out on every skin`() {
        for (skin in Cosmetics.ALL_SKINS) {
            val body = skin.colors['Y'] ?: ByrdmanSprites.PALETTE.getValue('Y')
            val shade = skin.colors['y'] ?: ByrdmanSprites.PALETTE.getValue('y')
            val ink = ByrdmanSprites.markInk(skin)
            assertTrue("${skin.id}: ink on body ${ByrdmanSprites.contrast(ink, body)}", ByrdmanSprites.contrast(ink, body) >= 3.0)
            assertTrue("${skin.id}: ink on shade ${ByrdmanSprites.contrast(ink, shade)}", ByrdmanSprites.contrast(ink, shade) >= 2.0)
            assertEquals(ink, ByrdmanSprites.palette(skin, Cosmetics.NO_HAT).getValue('M'))
        }
    }
}

/** Plays [game] with the autopilot to its finish, recording it. */
private fun playOut(game: Game): Replay {
    val rec = com.jaypetez.byrdman.core.Recorder(game)
    val bot = com.jaypetez.byrdman.core.Autopilot()
    var t = 0
    while (t++ < 60 * 60 * 5 && game.phase != com.jaypetez.byrdman.core.Phase.FINISHED) rec.step(bot.decide(game))
    return rec.replay()
}
