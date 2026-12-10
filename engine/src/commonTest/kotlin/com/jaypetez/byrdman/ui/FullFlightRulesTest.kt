package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.FullFlightRules.Feature
import com.jaypetez.byrdman.ui.FullFlightRules.WorldContent
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** The free/locked table (`research/MONETIZATION.md`, Decision), the paywall's placement and its price line. */
class FullFlightRulesTest {
    @Test
    fun `Worlds 1 and 2 and Training are free in full World 3 and up need Full Flight in full`() {
        assertEquals(3, FullFlightRules.FIRST_PAID_WORLD)
        for (c in WorldContent.entries) {
            assertFalse("Training $c", FullFlightRules.needsFullFlight(c, 0))
            assertFalse("World 1 $c", FullFlightRules.needsFullFlight(c, 1))
            assertFalse("World 2 is free (#130) $c", FullFlightRules.needsFullFlight(c, 2))
            // By the world's number: a world added later is covered too.
            for (w in 3..11) assertTrue("World $w $c", FullFlightRules.needsFullFlight(c, w))
        }
    }

    @Test
    fun `modes not tied to a world are free except remix`() {
        val free = setOf(
            Feature.TRAINING, Feature.TUTORIAL, Feature.ENDLESS, Feature.ZEN, Feature.DAILY, Feature.GHOSTS,
            Feature.MISSIONS, Feature.COIN_SHOP, Feature.LEADERBOARDS, Feature.EVENT_DECORATIONS,
            // Owner decision 2026-12-01 (#155): events are free for everyone.
            Feature.SEASONAL_EVENT,
        )
        for (f in Feature.entries) {
            assertEquals(f.name, f !in free, f.needsFullFlight)
            assertEquals("$f opens without Full Flight", f in free, FullFlightRules.open(f, fullFlight = false))
            assertTrue("$f opens with it", FullFlightRules.open(f, fullFlight = true))
        }
        assertEquals(setOf(Feature.REMIX), Feature.entries.filter { it.needsFullFlight }.toSet())
    }

    @Test
    fun `stages - Worlds 1 and 2 Training the daily and 3-1 play without it every later stage doesn't`() {
        for (id in listOf("0-1", "0-3", "1-1", "1-5", "2-1", "2-5", "3-1", Daily.STAGE_ID)) assertTrue(id, FullFlightRules.playable(id, false))
        for (id in listOf("3-2", "3-5", "4-1", "4-2", "5-5", "6-1", "7-5", "10-1", "10-5")) {
            assertFalse(id, FullFlightRules.playable(id, false))
            assertTrue(id, FullFlightRules.playable(id, true))
        }
        // Every stage in the game today follows its world's rule, but for the free taste of World 3 (#277).
        for (st in Content.default.stages) {
            assertEquals(st.id, Progress.worldOf(st.id) <= 2 || st.id == "3-1", FullFlightRules.playable(st.id, false))
        }
        assertEquals("3-1", FullFlightRules.FREE_TASTE_STAGE)
        assertTrue("the taste is in the game", Content.default.stages.any { it.id == FullFlightRules.FREE_TASTE_STAGE })
        // World 3 still counts as a Full Flight world: its boss, badges and the "N more worlds" count are unchanged.
        assertTrue(FullFlightRules.needsFullFlight(3))
        assertEquals(8, FullFlightRules.moreWorlds(Content.default.stages.map { Progress.worldOf(it.id) }.distinct()))
        assertFalse("the Snow Hawk's stage is not free", FullFlightRules.playable(Content.default.stages.last { Progress.worldOf(it.id) == 3 }.id, false))
        assertEquals("2-5", FullFlightRules.lastFreeBoss(Content.default.stages))
    }

    @Test
    fun `seasonal events - missions the hat and the decorations are free for everyone - issue 155`() {
        assertEquals(FullFlightRules.open(Feature.SEASONAL_EVENT, false), Events.missionsOpen(false))
        assertTrue("event missions without Full Flight", Events.missionsOpen(false))
        assertTrue(Events.missionsOpen(true))
        assertFalse(Events.NEEDS_FULL_FLIGHT)
        assertEquals(Feature.SEASONAL_EVENT.needsFullFlight, Events.NEEDS_FULL_FLIGHT)
        assertTrue("everyone sees the decorations", FullFlightRules.open(Feature.EVENT_DECORATIONS, false))
    }

    @Test
    fun `a launch extra never starts a locked stage - the menus open instead`() {
        for (id in listOf("3-2", "5-5", "7-1")) {
            assertEquals("$id without Full Flight", null, FullFlightRules.launchStage(id, false))
            assertEquals(id, FullFlightRules.launchStage(id, true))
        }
        for (id in listOf("0-1", "1-3", "2-4", "3-1", Daily.STAGE_ID)) assertEquals(id, FullFlightRules.launchStage(id, false))
        assertEquals(null, FullFlightRules.launchStage(null, true))
    }

    @Test
    fun `achievements for World 3 and up carry the tag without Full Flight the rest never`() {
        val tagged = Goals.ACHIEVEMENTS.filter { FullFlightRules.achievementTagged(it.id, false) }.map { it.id }.toSet()
        // World 2's forest3 and owl are free now (#130): 17 tagged, not 19.
        assertEquals(setOf("peak3", "hawk", "dune4", "vulture", "volcano5", "phoenix", "sky6", "eagle", "night7", "bat", "reef8", "crab", "moon9", "ufo", "clock10", "crowking", "golden"), tagged)
        assertEquals(17, tagged.size)
        for (a in Goals.ACHIEVEMENTS) assertFalse("${a.id} untagged once owned", FullFlightRules.achievementTagged(a.id, true))
        // Issue #133: the mark is "FULL FLIGHT" in its own slot on the card (GoalsLayout.badgeSlots),
        // no longer on the reward line (#167 put it there), which is the same for everyone.
        for (a in Goals.ACHIEVEMENTS) for (got in listOf(false, true)) {
            val line = FullFlightRules.achievementReward(a.reward, got)
            assertEquals(if (got) "DONE  +${a.reward}" else "+${a.reward}", line)
            assertFalse(line.contains(FullFlightRules.TAG))
        }
        // The card's own strip (what drawBadge draws): FULL FLIGHT on exactly the tagged badges, never for an owner.
        for (a in Goals.ACHIEVEMENTS) {
            assertEquals(a.id, if (a.id in tagged) "FULL FLIGHT" else null, GoalsLayout.badgeTag(a.id, fullFlight = false))
            assertEquals("${a.id} for an owner", null, GoalsLayout.badgeTag(a.id, fullFlight = true))
        }
        // Every id the map names is a real achievement (a typo would tag nothing).
        val ids = Goals.ACHIEVEMENTS.map { it.id }.toSet()
        for (id in FullFlightRules.WORLD_ACHIEVEMENTS.keys) assertTrue(id, id in ids)
    }

    private fun boss(stars: Int = 1, practice: Boolean = false, id: String = "2-5") =
        StageResult(id, 100, 0, if (stars >= 2) 3 else 0, 3, if (stars == 3) 0 else 1, 0, 0, practice = practice)

    @Test
    fun `the paywall follows the World 2 boss once - not the World 1 boss practice a demo another stage or for an owner`() {
        val stages = Content.default.stages
        assertEquals("2-5", FullFlightRules.lastFreeBoss(stages))
        fun after(r: StageResult, demo: Boolean = false, owned: Boolean = false, shown: Boolean = false) =
            FullFlightRules.paywallAfterResults(r, demo, owned, shown, stages)
        assertTrue(after(boss()))
        assertFalse("not after the World 1 boss: World 2 is free and next (#130)", after(boss(id = "1-5")))
        assertFalse("once only", after(boss(), shown = true))
        assertFalse("not for an owner", after(boss(), owned = true))
        assertFalse("not after a demo run", after(boss(), demo = true))
        assertFalse("not after practice", after(boss(practice = true)))
        for (id in listOf("2-4", "0-3", "3-5", Daily.STAGE_ID)) assertFalse(id, after(boss(id = id)))
    }

    @Test
    fun `the panel counts the worlds it opens from the content`() {
        assertEquals(3, FullFlightRules.moreWorlds(listOf(0, 1, 2, 3, 4, 5)))
        assertEquals(5, FullFlightRules.moreWorlds(listOf(0, 1, 2, 3, 4, 5, 6, 7)))
        // The game as built: "8 MORE WORLDS" (worlds 3 to 10).
        assertEquals(8, FullFlightRules.moreWorlds(Content.default.stages.map { Progress.worldOf(it.id) }.distinct()))
    }

    @Test
    fun `the paywall's words - the free worlds from the constant whole sentences real money said once`() {
        assertEquals("Worlds 1 and 2", FullFlightRules.freeWorlds())
        assertEquals("World 1", FullFlightRules.freeWorlds(2))
        assertEquals("Worlds 1 to 3", FullFlightRules.freeWorlds(4))
        val free = FullFlightRules.freeLine()
        // The free taste (#277) is named by World 3's current name.
        assertTrue(free, free.startsWith("Worlds 1 and 2, the first stage of Snowy Peaks, Training, Endless, Zen, the daily and events stay free"))
        assertEquals("the first stage of ${Words.worldName(FullFlightRules.FIRST_PAID_WORLD)}", FullFlightRules.freeTaste())
        assertFalse("no 'every stage' now that one is free", FullFlightRules.WHAT_LINE.contains("Every stage"))
        // Events are free (#155): the paywall's "what's in it" line no longer lists them.
        assertFalse(FullFlightRules.WHAT_LINE, FullFlightRules.WHAT_LINE.contains("event", ignoreCase = true))
        assertTrue("'keep' has a subject (#209)", free.contains("and you keep everything you've earned"))
        for (price in listOf("$4.99", null)) {
            val lines = listOf(FullFlightRules.WHAT_LINE, free, FullFlightRules.ORDER_LINE, FullFlightRules.ASK_LINE, FullFlightRules.priceLine(price))
            assertEquals("'real money' once, price $price", 1, lines.sumOf { Regex("real money", RegexOption.IGNORE_CASE).findAll(it).count() })
        }
        assertTrue(FullFlightRules.WORLD_LIST_SIZE > FullFlightRules.FINE_PRINT_SIZE)
    }

    @Test
    fun `the world list wraps over two lines`() {
        val names = Content.default.stages.map { Progress.worldOf(it.id) }.distinct().filter(FullFlightRules::needsFullFlight)
            .map { Menu(Content.default, Progress()).worldName(it) }
        val lines = FullFlightRules.worldListLines(names)
        assertEquals(2, lines.size)
        assertEquals("Snowy Peaks  •  Desert Canyon  •  Mount Magma  •  Sky Castle", lines[0])
        assertEquals("Night City  •  Bubble Reef  •  Moonbeam Craters  •  Clockwork Tower", lines[1])
        assertEquals(listOf("A  •  B", "C"), FullFlightRules.worldListLines(listOf("A", "B", "C")))
        assertEquals(listOf("A"), FullFlightRules.worldListLines(listOf("A")))
    }

    @Test
    fun `price - the store's local price or a fallback line when there is none`() {
        assertTrue(FullFlightRules.priceLine("4,99 €").startsWith("4,99 €"))
        assertTrue("labelled as real money", FullFlightRules.priceLine("$4.99").contains("Real money"))
        assertEquals(FullFlightRules.PRICE_FALLBACK, FullFlightRules.priceLine(null))
        assertEquals(FullFlightRules.PRICE_FALLBACK, FullFlightRules.priceLine(" "))
        assertTrue("offline still says real money", FullFlightRules.PRICE_FALLBACK.contains("Real money"))
        assertEquals("BUY FOR $4.99" to true, FullFlightRules.buyButton("$4.99", Entitlement.NONE))
        assertEquals("no price, no purchase", false, FullFlightRules.buyButton(null, Entitlement.NONE).second)
        assertEquals(false, FullFlightRules.buyButton("$4.99", Entitlement.PENDING).second)
        assertEquals(false, FullFlightRules.buyButton("$4.99", Entitlement.OWNED).second)
    }
}
