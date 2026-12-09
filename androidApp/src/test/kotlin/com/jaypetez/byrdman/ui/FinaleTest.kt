package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The finale (batch 40, #115): the ending panels, the credits flight, its one-time coins and the gold Byrdman. */
class FinaleTest {
    private val content = Content.default
    private val w = 1920f
    private val h = 1080f

    /** The last world's boss and its world, from the content (never a literal). */
    private val finalStage: String = requireNotNull(Progress.finalStageOf(content.stages))
    private val finalWorld = Progress.worldOf(finalStage)

    private fun clear(id: String, stars: Int = 1, coins: Int = 0, practice: Boolean = false) =
        StageResult(id, 1000, coins, if (stars >= 2) 3 else 0, 3, if (stars == 3) 0 else 1, 0, 0, practice = practice)

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).first { it.id == id && it.enabled }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun Menu.has(id: String) = buttons(w, h).any { it.id == id }

    /** A tap on an ending panel once its tap guard (#189) is over. */
    private fun Menu.tapPanel() {
        tick(EndingRules.TAP_GUARD_TICKS)
        tap(w / 2, h / 2, w, h)
    }

    /** A save with every stage of the last world but its boss cleared. */
    private fun beforeTheBoss() = Progress().also { p ->
        for (s in content.stages) if (s.id != finalStage) p.record(clear(s.id))
    }

    @Test
    fun `the ending plays only after the first eligible clear of the last boss, then the credits flight`() {
        val m = Menu(content, beforeTheBoss())
        // The demo and practice clear nothing, and lead to no ending.
        m.finished(clear(finalStage), demo = true)
        m.tapButton("continue")
        assertEquals("the demo", Screen.WorldMap(finalWorld), m.screen)
        m.finished(clear(finalStage, practice = true))
        assertFalse((m.screen as Screen.Results).finale)
        // The first real clear: its results have CONTINUE only (AGAIN would skip the ending), and it opens the panels.
        m.finished(clear(finalStage))
        val r = m.screen as Screen.Results
        assertTrue(r.finale)
        assertEquals(listOf("continue"), m.buttons(w, h).map { it.id })
        m.tapButton("continue")
        assertEquals(Screen.Ending(0, EndingRules.Then.CREDITS), m.screen)
        // A tap anywhere goes on, panel by panel, the gold Byrdman's last, then the credits flight.
        val seen = arrayListOf((m.screen as Screen.Ending).panel)
        while (m.screen is Screen.Ending && seen.size < 20) {
            m.tapPanel()
            (m.screen as? Screen.Ending)?.let { seen += it.panel }
        }
        assertEquals(EndingRules.PANELS, seen)
        assertEquals(EndingRules.GOLD, seen.last())
        assertEquals(Screen.Playing(Credits.STAGE_ID), m.screen)
        // A replay of the boss is no ending: its results lead back to the map.
        m.finished(clear(finalStage, stars = 3))
        assertFalse((m.screen as Screen.Results).finale)
        m.tapButton("continue")
        assertEquals(Screen.WorldMap(finalWorld), m.screen)
    }

    @Test
    fun `SKIP and back skip every panel`() {
        val m = Menu(content, beforeTheBoss())
        m.finished(clear(finalStage))
        // Back on the finale results opens the ending too (it can't be lost by a back press).
        m.back()
        assertEquals(Screen.Ending(0, EndingRules.Then.CREDITS), m.screen)
        m.tapPanel()
        assertEquals(1, (m.screen as Screen.Ending).step)
        m.tapButton(Menu.ENDING_SKIP)
        assertEquals("SKIP: straight to the credits flight", Screen.Playing(Credits.STAGE_ID), m.screen)
        // The replay from the map: SKIP (and back) go back to the map.
        val n = Menu(content, Progress().also { it.record(clear(finalStage)) })
        n.press("play")
        while ((n.screen as Screen.WorldMap).world != finalWorld) n.press("nextWorld")
        n.tapButton(Menu.MAP_ENDING)
        assertEquals(Screen.Ending(0, EndingRules.Then.MAP), n.screen)
        n.tapButton(Menu.ENDING_SKIP)
        assertEquals(Screen.WorldMap(finalWorld), n.screen)
        n.tapButton(Menu.MAP_ENDING)
        n.back()
        assertEquals(Screen.WorldMap(finalWorld), n.screen)
    }

    @Test
    fun `the ending's panels lead to the last world's map, not the credits, once Full Flight is refunded`() {
        // SKIP, and NEXT on the last panel, each from a fresh first clear.
        for (way in listOf(Menu.ENDING_SKIP, Menu.ENDING_NEXT)) {
            val m = Menu(content, beforeTheBoss())
            m.finished(clear(finalStage))
            m.tapButton("continue")
            assertEquals(Screen.Ending(0, EndingRules.Then.CREDITS), m.screen)
            m.setFullFlight(false)
            if (way == Menu.ENDING_NEXT) while ((m.screen as Screen.Ending).step + 1 < EndingRules.PANELS.size) m.tapPanel()
            m.tick(EndingRules.TAP_GUARD_TICKS)
            m.press(way)
            assertEquals("$way without Full Flight", Screen.WorldMap(finalWorld), m.screen)
        }
    }

    @Test
    fun `FLY AGAIN on the credits results after a refund opens the paywall over the last world's map`() {
        val m = Menu(content, Progress().also { it.record(clear(finalStage)) })
        m.finished(clear(Credits.STAGE_ID, coins = 10))
        assertNotNull((m.screen as Screen.Results).credits)
        m.setFullFlight(false)
        m.tapButton("again")
        assertEquals(Screen.Paywall(Screen.WorldMap(finalWorld)), m.screen)
        m.tapButton("notNow")
        assertEquals("NOT NOW goes back to the last world, not Training", Screen.WorldMap(finalWorld), m.screen)
    }

    @Test
    fun `the ENDING and CREDITS buttons are on the last world's map only once its boss is beaten`() {
        val p = beforeTheBoss()
        val m = Menu(content, p)
        m.press("play")
        assertEquals("opens on the last world", Screen.WorldMap(finalWorld), m.screen)
        assertFalse(m.has(Menu.MAP_ENDING) || m.has(Menu.MAP_CREDITS))
        m.press(Menu.MAP_CREDITS)
        assertEquals("no credits before the boss", Screen.WorldMap(finalWorld), m.screen)
        p.record(clear(finalStage))
        assertTrue(m.has(Menu.MAP_ENDING) && m.has(Menu.MAP_CREDITS))
        // Not on another world's map.
        m.press("prevWorld")
        assertFalse(m.has(Menu.MAP_ENDING) || m.has(Menu.MAP_CREDITS))
        m.press("nextWorld")
        // They sit clear of every other button on the map.
        val buttons = m.buttons(w, h)
        for (id in listOf(Menu.MAP_ENDING, Menu.MAP_CREDITS)) {
            val b = buttons.single { it.id == id }
            for (o in buttons) if (o !== b) {
                assertFalse("$id overlaps ${o.id}", b.left < o.right && o.left < b.right && b.top < o.bottom && o.top < b.bottom)
            }
        }
        m.tapButton(Menu.MAP_CREDITS)
        assertEquals(Screen.Playing(Credits.STAGE_ID), m.screen)
        // Quitting the flight goes back to the last world's map.
        m.press("pause")
        m.press("quit")
        assertEquals(Screen.WorldMap(finalWorld), m.screen)
        // Without Full Flight (refunded): no buttons, and the flight can't start.
        m.setFullFlight(false)
        assertFalse(m.has(Menu.MAP_ENDING) || m.has(Menu.MAP_CREDITS))
        assertFalse(FullFlightRules.playable(Credits.STAGE_ID, false))
        assertTrue(FullFlightRules.playable(Credits.STAGE_ID, true))
    }

    @Test
    fun `the credits pay their coins once, on the first completion, and say THE END`() {
        val p = Progress().also { it.record(clear(finalStage)) }
        val m = Menu(content, p)
        // The demo (the autopilot) pays nothing and doesn't use up the first completion.
        m.finished(clear(Credits.STAGE_ID, coins = 150), demo = true)
        assertEquals(0, p.goals.wallet)
        assertFalse(p.creditsPaid)
        m.finished(clear(Credits.STAGE_ID, coins = 150))
        val first = (m.screen as Screen.Results).credits
        assertEquals(CreditsOutcome(Goals.runCoins(150, 0), first = true), first)
        // Coins are earned, never "paid" (money language, in a game that also sells real-money items).
        assertEquals("Coins 150: earned once, for your first flight", first!!.coinsLine(150))
        assertEquals("Coins 150: just for fun this time", first.copy(first = false).coinsLine(150))
        for (line in listOf(first.coinsLine(150), first.copy(first = false).coinsLine(150))) {
            assertFalse("no money words: $line", Regex("""\b(paid|pay|buy|price)\b""", RegexOption.IGNORE_CASE).containsMatchIn(line))
        }
        assertEquals(Goals.runCoins(150, 0), p.goals.wallet)
        assertTrue(p.creditsPaid)
        assertTrue("no stars for the credits", p.stars.keys.none { it == Credits.STAGE_ID })
        // The flag survives a save round-trip: the replay after it pays nothing.
        val q = Progress.decode(p.encode())
        assertTrue(q.creditsPaid)
        val n = Menu(content, q)
        n.finished(clear(Credits.STAGE_ID, coins = 150))
        assertEquals(CreditsOutcome(0, first = false), (n.screen as Screen.Results).credits)
        assertEquals("a replay pays nothing", p.goals.wallet, q.goals.wallet)
        // Its results: FLY AGAIN, and CONTINUE back to the last world's map.
        n.tapButton("continue")
        assertEquals(Screen.WorldMap(finalWorld), n.screen)
    }

    @Test
    fun `the CC0 note covers the third-party packs only, never the game's own art (#182)`() {
        val credits = listOf(java.io.File("../docs/CREDITS.md"), java.io.File("docs/CREDITS.md")).first { it.isFile }.readText()
        val roll = CreditsRoll.LINES.joinToString("\n")
        assertFalse("no blanket CC0 line in the roll", "Every piece above is CC0" in roll)
        assertFalse("no blanket CC0 line in CREDITS.md", "Everything below is **CC0**" in credits)
        // Every line of the roll that says CC0 is one of three kinds, never a blanket claim:
        // a pack line ("Kenney: Pixel Platformer (CC0)"), a heading over packs ("MUSIC (all CC0)"),
        // or the note about the third-party packs.
        val packLine = Regex("^[^:]+: [^:]+ \\(CC0\\)$")
        val heading = Regex("^[A-Z ]+ \\(all CC0\\)$")
        for (line in CreditsRoll.LINES.filter { "CC0" in it }) {
            assertTrue(
                "a CC0 line names packs: $line",
                packLine.matches(line) && "our own" !in line || heading.matches(line) || line == CreditsRoll.PACKS_NOTE,
            )
        }
        // #270: names the packs, so it can't be read as covering our own art (listed with them).
        assertEquals("All the packs above are CC0.", CreditsRoll.PACKS_NOTE)
        assertTrue(CreditsRoll.PACKS_NOTE in CreditsRoll.LINES)
        val ownArt = CreditsRoll.LINES.single { "our own" in it }
        assertFalse("the own-art line says no CC0: $ownArt", "CC0" in ownArt)
        // The line under THE END: its art part gives Kenney's CC0 and says none for our own art.
        val art = CreditsRoll.FINALE_LINE.substringAfter("Art:").substringBefore("•")
        assertTrue(art, "our own" in art && "Kenney (CC0)" in art)
        assertFalse("no CC0 after our own: $art", "CC0" in art.substringAfter("our own"))
        assertFalse("no CC0 for all the art: $art", "all CC0" in art)
        // And CREDITS.md says its CC0 note is for the third-party packs, and that the own art isn't CC0.
        val intro = credits.substringAfter("# Credits").substringBefore("\n## ")
        assertTrue(intro, "third-party" in intro && "is not CC0" in intro)
    }

    @Test
    fun `the own-art credit claims only what is ours, the first worlds' critters being Kenney's (#164)`() {
        // Worlds 1 to 3's critters (flyer, hoverer, diver, squirrel, cannon) are still Kenney's
        // sprites, and some visit Worlds 6 and 7: neither the roll nor the licences page may say
        // every world's critters are ours.
        val ownArt = CreditsRoll.LINES.single { "our own" in it }
        assertEquals("Byrdman, his birds, every boss and the later worlds' own critters: our own pixel art", ownArt)
        val licences = listOf(java.io.File("src/main/assets/${Licences.ASSET}"), java.io.File("androidApp/src/main/assets/${Licences.ASSET}")).first { it.isFile }.readText()
        assertTrue(
            "licences.txt names what is the game's own art",
            "Byrdman himself, his birds, every boss and the critters made for Worlds 4 to 10 are the game's own art: they are not CC0." in licences,
        )
        assertTrue("licences.txt gives the first worlds' critters to Kenney", "The critters of Worlds 1 to 3, some of which visit later worlds, are Kenney's (Pixel Platformer)." in licences)
        for (text in listOf(ownArt, licences)) assertFalse("no claim on every world's critters", "every world's critters" in text)
    }

    /**
     * Flies the credits as GameView does (the menus see the finish first, then the goals record the
     * tick), holding to keep level with the coins' middle row so coins are taken.
     */
    private fun fly(p: Progress): Game {
        val game = Game.stage(Credits.STAGE_ID)
        val m = Menu(content, p)
        val coinRow = 7 * com.jaypetez.byrdman.core.Config.TILE.toFloat()
        var t = 0
        while (game.phase != Phase.FINISHED && t++ < 60 * 120) {
            game.step(if (game.player.y < coinRow) com.jaypetez.byrdman.core.Input.JUMP else com.jaypetez.byrdman.core.Input.NONE)
            if (game.phase == Phase.FINISHED) m.finishedRun(game)
            p.goals.record(game.events, game, p)
        }
        assertNotNull(game.result)
        assertTrue("coins taken: ${game.result!!.coins}", game.result!!.coins > 0)
        return game
    }

    @Test
    fun `a credits flight counts in no stat, mission or badge, and its goals bank nothing`() {
        val p = Progress().also { it.record(clear(finalStage)) }
        val stats = Stat.entries.map { p.goals[it] }
        val missions = p.goals.missions.toList()
        val badges = p.goals.achievements
        val first = fly(p)
        assertEquals("no lifetime stat moved", stats, Stat.entries.map { p.goals[it] })
        assertEquals("no mission moved", missions, p.goals.missions)
        assertEquals("no badge", badges, p.goals.achievements)
        assertEquals("only the menus' one-time pay", Goals.runCoins(first.result!!.coins, first.result!!.bigCoins), p.goals.wallet)
        assertNull("no ghost", GhostStore.keyFor(first, java.time.LocalDate.of(2026, 12, 1)))
        // The replay, coins taken all the same: the wallet doesn't move.
        val wallet = p.goals.wallet
        fly(p)
        assertEquals("a replay banks nothing", wallet, p.goals.wallet)
        assertEquals(stats, Stat.entries.map { p.goals[it] })
    }

    @Test
    fun `the save keeps the credits flag from version 13 on, and older saves load unchanged`() {
        assertTrue(Progress.VERSION >= 13)
        val p = Progress().also { it.record(clear("1-1", 3)); it.creditsPaid = true }
        val line = p.encode()
        assertTrue(line, line.startsWith("v=${Progress.VERSION};") && ";credits=1" in line)
        assertTrue(Progress.decode(line).creditsPaid)
        assertEquals(line, Progress.decode(line).encode())
        // Versions 12 and 11 had no flag: one in them is junk (an edited save), and goes; everything else reads as before.
        for (old in listOf(12, 11)) {
            val saved = line.replace("v=${Progress.VERSION};", "v=$old;")
            val q = Progress.decode(saved)
            assertFalse("v$old", q.creditsPaid)
            assertEquals(3, q.starsFor("1-1"))
            assertEquals(line.replace(";credits=1", ""), q.encode())
        }
        // A real version 12 line (no credits key at all) reads unpaid, and saves as version 13 with nothing else changed.
        val v12 = line.replace("v=${Progress.VERSION};", "v=12;").replace(";credits=1", "")
        val r = Progress.decode(v12)
        assertFalse(r.creditsPaid)
        assertEquals(line.replace(";credits=1", ""), r.encode())
        // Only 1 means paid.
        assertFalse(Progress.decode(line.replace(";credits=1", ";credits=7")).creditsPaid)
    }

    @Test
    fun `the gold Byrdman comes with the ending, exactly at the last boss's first clear, and is never sold`() {
        val p = beforeTheBoss()
        val m = Menu(content, p)
        val gold = ShopKind.SKIN.item(Cosmetics.GOLD_BYRDMAN.id)!!
        assertFalse("every other stage cleared is not enough", p.goldEarned())
        assertFalse(p.wardrobe.owns(gold))
        assertFalse("not even shown, locked, in the shop", p.wardrobe.shown(gold))
        assertTrue(m.shelf(ShopKind.SKIN).none { it.golden })
        m.finished(clear(finalStage), demo = true)
        m.finished(clear(finalStage, practice = true))
        assertFalse("the demo and practice clear nothing", p.goldEarned())
        m.finished(clear(finalStage))
        assertTrue(p.goldEarned())
        assertTrue(p.wardrobe.owns(gold) && p.wardrobe.shown(gold))
        assertTrue("the results say so", p.goals.lastRun.completed.any { "Gold Byrdman" in it })
        // Never for sale: not for coins, not in the Supporter Pack, no price.
        assertEquals(0, gold.price)
        assertTrue(gold.earned && !gold.free && !gold.supporter)
        p.goals.payDaily(1_000_000)
        assertFalse(Wardrobe().canBuy(gold, p.goals))
        assertTrue(Cosmetics.SKINS.none { it.id == gold.id } && Cosmetics.SUPPORTER_SKINS.none { it.id == gold.id })
        // Put on from the shop like any owned skin; never written as bought, worn only while earned.
        val shop = Screen.Shop("skins", gold.id)
        assertEquals(Words.WEAR to true, m.shopAction(shop))
        assertTrue(p.wardrobe.equip(gold))
        assertEquals(gold.id, p.wardrobe.outfit.skin)
        val line = p.encode()
        assertFalse(line, Regex("skins=[^;]*goldbyrd").containsMatchIn(line))
        assertEquals(gold.id, Progress.decode(line).wardrobe.outfit.skin)
        val noBoss = line.split(';').filter { !it.startsWith("$finalStage=") }.joinToString(";")
        assertEquals("not worn without the boss beaten (an edited save)", Outfit().skin, Progress.decode(noBoss).wardrobe.outfit.skin)
    }

    @Test
    fun `the credits rolled over the flight name every author, work and pack CREDITS_md lists`() {
        val credits = listOf(java.io.File("../docs/CREDITS.md"), java.io.File("docs/CREDITS.md")).first { it.isFile }.readText()
        val roll = CreditsRoll.LINES
        // Compared without case, spaces or punctuation ("8-bit - Slay The Evil" is "8-bit Slay The Evil").
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        fun section(heading: String) = credits.substringAfter("## $heading\n").substringBefore("\n## ")
        fun rollSection(heading: String) = roll.dropWhile { !it.startsWith(heading) }.drop(1).takeWhile { it.isNotEmpty() }
        // The music table: each row's work (its album, *X* in "from *X*", else its quoted title, less any
        // [tag]) is on its author's line of the roll.
        val music = credits.lines().filter { it.startsWith("| `music/") }.map { it.split('|') }
        assertTrue("found the music table: ${music.size} rows", music.size >= 10)
        val rolledMusic = rollSection("MUSIC")
        for (row in music) {
            val title = row[3]
            val author = row[4].trim()
            val work = Regex("""from \*([^*]+)\*""").find(title)?.groupValues?.get(1)
                ?: requireNotNull(Regex("\"([^\"]+)\"").find(title)) { "no title in $title" }.groupValues[1]
            val name = work.replace(Regex("""\s*\[[^]]*]"""), "")
            val line = rolledMusic.singleOrNull { it.startsWith("$author:") }
            assertNotNull("$author has a line in the roll's MUSIC", line)
            assertTrue("\"$name\" ($author) is in the credits roll: $line", norm(name) in norm(line!!))
        }
        // And the other way: every author the roll names is in the table.
        val authors = music.map { it[4].trim() }.toSet()
        for (line in rolledMusic) assertTrue("$line: its author is in CREDITS.md", line.substringBefore(':') in authors)
        // The art packs (**Author, Pack** in the art list) and the sound effect packs (*Pack*, or the
        // short name in bold, and whoever posted it) each appear in the roll.
        val rolled = norm(roll.joinToString(" "))
        val art = Regex("""^- \*\*([^*,]+), ([^*]+)\*\*""", RegexOption.MULTILINE).findAll(section("Art")).map { it.groupValues }.toList()
        assertTrue("found the art packs", art.isNotEmpty())
        for ((_, author, pack) in art) assertTrue("$author: $pack in the credits roll", "$author: $pack" in roll.joinToString("\n"))
        val sfx = Regex("""^- \*\*([^*]+)\*\* = (.+)$""", RegexOption.MULTILINE).findAll(section("Sound effects")).map { it.groupValues }.toList()
        assertTrue("found the sound effect packs", sfx.size >= 4)
        val rolledSfx = norm(rollSection("SOUND EFFECTS").joinToString(" "))
        for ((_, short, rest) in sfx) {
            val pack = requireNotNull(Regex("""\*([^*]+)\*""").find(rest)).groupValues[1]
            assertTrue("$pack ($short) in the credits roll", norm(pack) in rolledSfx || norm(short) in rolledSfx)
            Regex("""posted by (\w+)""").find(rest)?.let { assertTrue("${it.groupValues[1]} in the credits roll", norm(it.groupValues[1]) in rolled) }
        }
        // The testers (#151): every name under CREDITS.md's Testers is in the roll's TESTERS section.
        val testers = section("Testers").lines().map { it.trim() }.filter { it.isNotEmpty() }
            .flatMap { it.split(Regex(""",\s*|\s+and\s+""")) }.map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals("CREDITS.md's testers, first names only (owner decision on #151)", listOf("Jude", "Otto"), testers)
        val rolledTesters = rollSection("TESTERS").joinToString(" ")
        for (name in testers) assertTrue("$name in the credits roll's TESTERS: $rolledTesters", Regex("""\b$name\b""").containsMatchIn(rolledTesters))
        // The rolled lines rise once through their band over the flight: the first in at the start, the last out by its end.
        assertTrue(CreditsRoll.lineY(0, 0f) >= CreditsRoll.BOTTOM)
        assertTrue(CreditsRoll.lineY(CreditsRoll.LINES.size - 1, 1f) < CreditsRoll.TOP)
    }

    /**
     * The gold Byrdman's rule is the owner's: granted with the ending, the last boss beaten once
     * (`Progress.goldEarned`). #115 first said "every tier-1 feather"; a comment still saying so
     * would invite a later batch to bring the feather gate back, so no comment about it may.
     */
    @Test
    fun `no comment about the gold Byrdman still says it is earned with feathers`() {
        val src = listOf(java.io.File("src/main/kotlin"), java.io.File("androidApp/src/main/kotlin")).first { it.isDirectory }
        val files = src.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()
        assertTrue("found the app's sources", files.size > 20)
        val stale = files.flatMap { f -> StaleGoldComments.find(f.readLines()).map { "${f.name}:$it" } }
        assertTrue("stale gold Byrdman rule in: $stale", stale.isEmpty())
    }

    @Test
    fun `the stale gold rule scanner flags the old claim in any comment and lets harmless ones be`() {
        // Flagged: the old rule, in a block comment, a KDoc, a line comment and a trailing comment.
        for (src in listOf(
            "/* gold Byrdman: every tier-1 feather */",
            "/** The gold Byrdman: earned by finding every tier-1 feather in\n * Worlds 1 to 10. */",
            "// So is the gold Byrdman, through the feathers.",
            "val x = 1 // the true ending needs World 10's feathers too",
        )) assertEquals("flagged: $src", 1, StaleGoldComments.find(src.lines()).size)
        // Not flagged: the Sunbeam skin's save id is "golden" (not the gold Byrdman), a gold-Byrdman
        // comment that only mentions feather hats, and a "//" inside a string.
        for (src in listOf(
            "// Sunbeam (id golden) costs about what the tier-3 feather badges pay",
            "// The gold Byrdman sits apart from the feather hats on the shelf.",
            "val url = \"https://x//gold Byrdman every feather\"",
            "// The gold Byrdman: granted with the ending (`Progress.goldEarned`).",
        )) assertEquals("harmless: $src", emptyList<Int>(), StaleGoldComments.find(src.lines()))
    }

    @Test
    fun `the coin shop's golden skin is shown as Sunbeam, apart from the Gold Byrdman, and the badge says how it is earned, never feathers`() {
        // Owner decision (PR #125): the id stays `golden`, so saves keep it; only the name changed.
        val coin = Menu(content, Progress()).shelf(ShopKind.SKIN).single { it.id == "golden" }
        assertTrue("sold for coins", coin.price > 0 && !coin.golden && !coin.supporter)
        assertEquals("Sunbeam", coin.name)
        assertFalse("never \"Golden\" again: it clashed with the Gold Byrdman", coin.name.equals("Golden", ignoreCase = true))
        assertTrue("no coin skin's name says gold", Cosmetics.SKINS.none { it.name.contains("gold", ignoreCase = true) })
        // Issue #216: its own words (the King's badge says "Beat the Mecha Crow King"), and no feather rule (PR #125).
        val golden = Goals.ACHIEVEMENTS.single { it.id == "golden" }.text
        assertEquals("Reach the ending and earn the gold Byrdman", golden)
        assertFalse(golden.contains("feather", ignoreCase = true))
    }

    @Test
    fun `the Golden Byrd badge is appended at bit 37 and earned with the gold Byrdman`() {
        assertEquals(37, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "golden" })
        assertEquals("Golden Byrd", Goals.ACHIEVEMENTS[37].name)
        assertEquals(Goals.ACHIEVEMENTS.size - 1, 37)
        // Earned on a finished stage once the gold Byrdman is: a short hand-made stage plays it out.
        fun play(p: Progress) {
            val g = Game.fromRows("..........", "....F.....", "##########", "##########")
            var t = 0
            while (g.phase != Phase.FINISHED && t++ < 600) {
                g.step(if (t == 1) com.jaypetez.byrdman.core.Input.JUMP else com.jaypetez.byrdman.core.Input.NONE)
                p.goals.record(g.events, g, p)
            }
            assertNotNull("the hand-made stage finished", g.result)
        }
        val before = beforeTheBoss()
        play(before)
        assertFalse(before.goals.unlocked("golden"))
        val after = beforeTheBoss().also { it.record(clear(finalStage)) }
        play(after)
        assertTrue(after.goals.unlocked("golden"))
        assertTrue("tagged Full Flight without it", FullFlightRules.achievementTagged("golden", fullFlight = false))
    }
}

/**
 * Finds comments that still give the gold Byrdman's old rule (#115's "every tier-1 feather"): a
 * comment block naming the gold Byrdman that says feathers are needed. Comments are line, block and KDoc
 * lines (string literals are dropped first, so a "//" inside one is no comment).
 */
internal object StaleGoldComments {
    private val gold = Regex("""gold ?byrd|true ending|goldEarned|gold skin""", RegexOption.IGNORE_CASE)
    private val needsFeathers = Regex(
        """\b(every|all|each|needs?|through|found)\b.{0,40}feather|feathers?\b.{0,40}\b(every|all|each|found)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val string = Regex(""""(?:[^"\\]|\\.)*"""")
    private val comment = Regex("""^\s*(?://|/\*|\*)(.*)$|(?://|/\*)(.*)$""")

    /** Is this comment text the old rule? */
    fun stale(text: String) = gold.containsMatchIn(text) && needsFeathers.containsMatchIn(text)

    /** The first line (1-based) of each stale comment block in [lines]. */
    fun find(lines: List<String>): List<Int> {
        val found = arrayListOf<Int>()
        val block = StringBuilder()
        var start = 0
        fun flush() {
            if (stale(block.toString())) found += start
            block.clear()
        }
        lines.forEachIndexed { i, raw ->
            val c = comment.find(raw.replace(string, "\"\""))
            if (c != null) {
                if (block.isEmpty()) start = i + 1
                block.append(c.groupValues[1]).append(c.groupValues[2]).append(' ')
            } else flush()
        }
        flush()
        return found
    }
}
