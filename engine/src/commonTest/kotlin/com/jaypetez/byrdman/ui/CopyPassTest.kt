package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * The launch copy pass (batch 12): the player-facing words of #153, #168, #185 and #193, the
 * shapes of #200, the shop pager of #176, the birds card of #175 and the pause menu of #183.
 */
class CopyPassTest {
    private val w = 1920f
    private val h = 1080f

    private fun Menu.tapButton(id: String) {
        tick(Menu.CONFIRM_TICKS)
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    /**
     * A string's width in ems in the game's bold sans, on the wide side: capitals 0.66, digits
     * 0.56, small letters 0.5, a space 0.28, anything else 0.35. (The polish pass measured
     * "Finish the" at 4.33 em on a phone; this says 4.94.)
     */
    private fun ems(s: String) = s.sumOf {
        when {
            it.isUpperCase() -> 0.66
            it.isDigit() -> 0.56
            it.isLowerCase() -> 0.5
            it == ' ' -> 0.28
            else -> 0.35
        }
    }.toFloat()

    // ------------------------------------------------------------------ #168 feather tiers

    private val tierWords = Regex("""\btiers?\b""", RegexOption.IGNORE_CASE)

    @Test
    fun `feathers are named by colour everywhere a player reads them never by tier number - issue 168`() {
        val m = Menu(Content.default, Progress())
        val feathers = ShopKind.FEATHER.items
        assertEquals(3, feathers.map { it.featherTier }.toSet().size)
        val seen = ArrayList<String>()
        for (item in feathers) {
            val (label, enabled) = m.shopAction(Screen.Shop("feathers", item.id))
            assertFalse(enabled)
            assertEquals(Words.featherTag(item.featherTier), label)
            seen += label
            seen += Words.featherPreview(item.featherTier)
        }
        assertEquals(listOf("SKY FEATHERS", "ROSE FEATHERS", "VIOLET FEATHERS"), (1..3).map(Words::featherTag))
        seen += Goals.POOL.map { it.text(it.goal) }
        seen += Goals.ACHIEVEMENTS.map { it.text }
        seen += BonusRules.hint(1, Words.worldName(1), Progress())
        for (s in seen) assertFalse("\"$s\" names a tier", tierWords.containsMatchIn(s))
        assertTrue(Goals.ACHIEVEMENTS.any { it.text == "Find every Sky feather in a stage" })
    }

    @Test
    fun `a feather hat's button text is not shrunk below the size the other shop buttons use - issue 168`() {
        for ((sw, sh) in listOf(1920f to 1080f, 1440f to 1080f, 1024f to 768f, 2560f to 1600f)) {
            val u = sh / 100f
            val p = ShopLayout.preview(sw, sh)
            val button = Button("shopAction", p.left, 83 * u, p.right, 95 * u)
            val full = ButtonText.labelSize(button, u)
            val room = button.right - button.left - 2 * u
            for (tier in 1..3) {
                val label = Words.featherTag(tier)
                val size = minOf(full, room / ems(label))
                // WEARING (the neighbouring state) fits whole. By this wide estimate VIOLET FEATHERS loses
                // about a tenth (the phone screenshot shows it at full size); it was half (2.4u) before.
                assertTrue("$label at ${sw}x$sh: ${size / u}u", size >= 0.85f * full)
            }
        }
    }

    // ------------------------------------------------------------------ #153 words

    @Test
    fun `one word per state - a worn item is WEARING and the bird playing is PLAYING on card button and preview - issue 153`() {
        val p = Progress.decode("v=8;wallet=5000")
        val m = Menu(Content.default, p) { LocalDate(2026, 11, 28) }
        val worn = ShopKind.SKIN.items.first { p.wardrobe.isEquipped(it) }
        assertEquals(Words.WEARING to false, m.shopAction(Screen.Shop("skins", worn.id)))
        assertEquals(Words.PLAYING to false, m.birdAction(p.birds.chosen))
        // The words themselves, pinned once here (the other tests say Words.X).
        assertEquals("WEARING", Words.WEARING)
        assertEquals("WEAR", Words.WEAR)
        assertEquals("Wearing", Words.WEARING_LINE)
        assertEquals("PLAYING", Words.PLAYING)
        assertEquals("CHOOSE", Words.CHOOSE)
        assertEquals("Playing", Words.PLAYING_LINE)
    }

    @Test
    fun `results lines are capitalised alike and say Retries never deaths - issue 153`() {
        val lines = listOf(
            Words.stageStats(24, 1, 3, 0, 2),
            Words.clearStats(24, 1, 3, 0),
            Words.bonusStats(10, 1, 0),
            Words.dailyStats(5, 1, 0),
            Words.remixStats(900, 12, 0, 1),
        )
        assertEquals("Coins 24  •  Big coins 1/3  •  Hearts lost 0  •  Retries 2", lines[0])
        for (line in lines) {
            assertFalse(line, "death" in line.lowercase())
            for (item in line.split("  •  ")) assertTrue("\"$item\" in \"$line\" starts with a capital", item.first().isUpperCase())
        }
        assertEquals("Classic best 1200", EndlessBests.titleLines(Progress.decode("v=8;endless=1200;endless.pu=300")).second)
        assertEquals("Assisted: no 3rd star, Iron badge or time star", Words.ASSISTED_STAGE)
        assertFalse("no double no", "no no" in Words.ASSISTED_STAGE)
    }

    @Test
    fun `no stage codes or jargon in Settings the map and the remix - issue 153`() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        m.tapButton("settings")
        val labels = ArrayList<String>()
        for (tab in m.settingTabs) {
            m.tapButton("tab:$tab")
            labels += m.buttons(w, h).mapNotNull { it.label }
        }
        m.tapButton("tab:data")
        m.tapButton("set:replayTutorial")
        labels += m.buttons(w, h).mapNotNull { it.label }
        for (l in labels) {
            assertFalse("\"$l\" has a stage code", Regex("""\b\d+-\d+\b""").containsMatchIn(l))
            assertFalse("\"$l\" says GHOST", "GHOST" in l)
            assertFalse("\"$l\" says QUIET ON SILENT", "QUIET ON SILENT" in l)
        }
        assertTrue(labels.contains("GAME"))
        assertFalse(labels.contains("DATA"))
        assertNull("Training has no world number", Words.worldLine(0))
        assertEquals("World 3", Words.worldLine(3))
        assertEquals("IRON: one heart, no checkpoints", Words.IRON_START)
        assertFalse("seed" in Words.REMIX_BLURB.lowercase())
        assertFalse("SEED" in Words.remixHud(10))
        assertEquals("Pulls coins from 4 tiles (next: 5)", Words.magnetReach(4, 5))
        assertEquals("Pulls coins from 6 tiles", Words.magnetReach(6, null))
        assertFalse("unhurtable" in Upgrade.MEGA.blurb)
        assertEquals("Best before any: like the remix's", "No best yet", Words.NO_BEST_YET)
    }

    @Test
    fun `REPLAY TUTORIAL once on takes the player to Training where the tutorial waits - issue 153`() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        m.tapButton("settings")
        m.tapButton("tab:data")
        m.tapButton("set:replayTutorial")
        assertFalse(m.settings.tutorialDone)
        assertEquals(Menu.TUTORIAL_ON, m.buttons(w, h).single { it.id == "set:replayTutorial" }.label)
        m.tapButton("set:replayTutorial")
        assertEquals(Screen.WorldMap(0), m.screen)
        assertFalse("still on", m.settings.tutorialDone)
    }

    @Test
    fun `REPLAY TUTORIAL from a paused run only says where the tutorial waits - issue 153`() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = false))
        m.press("play")
        m.press("stage:0-1")
        assertTrue(m.screen is Screen.Playing)
        m.press("pause")
        m.tapButton("settings")
        m.tapButton("tab:data")
        val row = m.buttons(w, h).single { it.id == "set:replayTutorial" }
        assertEquals(Menu.TUTORIAL_ON_LATER, row.label)
        m.tapButton("set:replayTutorial")
        assertTrue("stays in Settings over the paused run", m.screen is Screen.Settings)
    }

    // ------------------------------------------------------------------ #185 assists

    @Test
    fun `the ASSIST note lists everything assists turn off and assisted Endless says no record - issue 185`() {
        val on = Words.assistNote(true).joinToString(" ")
        for (loss in listOf("3RD STAR", "IRON", "TIME STAR", "BEST SCORES", "GHOSTS")) assertTrue("$loss in \"$on\"", loss in on)
        // Off, it says only what assists change: a time star still needs the standard bird, and Zen keeps no score.
        assertEquals(listOf("ASSISTS OFF: NOTHING IS HELD BACK"), Words.assistNote(false))
        assertEquals(listOf("Score 35   Best 29", "Assisted: no record"), Words.endlessOver(35, 29, assisted = true))
        assertEquals(listOf("Score 35   Best 35"), Words.endlessOver(35, 35, assisted = false))
        // Each note line fits a settings row at the info size (3.6u) without shrinking.
        for (line in Words.assistNote(true) + Words.assistNote(false)) assertTrue(line, ems(line) * 3.6f <= 100f)
    }

    // ------------------------------------------------------------------ #200 shapes

    @Test
    fun `labels that can't be tapped are info not buttons and IRON on the practice picker is a toggle - issue 200`() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        m.tapButton("settings")
        m.tapButton("tab:assist")
        val note = m.buttons(w, h).single { it.id == "set:assistNote" }
        assertTrue("the assist note is plain text", note.info)
        assertFalse(note.enabled)
        assertTrue("every other row is a control", m.buttons(w, h).filter { it.id.startsWith("set:") && it.id != "set:assistNote" }.none { it.info })
        m.tapButton("tab:about")
        assertTrue(m.buttons(w, h).single { it.id == "set:privacyNote" }.info)
        assertTrue("IRON: ON/OFF is drawn as a switch", "piron" in ButtonText.TOGGLES)
        assertTrue("so is the remix's ghost", "remixGhost" in ButtonText.TOGGLES)
        // That the info rows are drawn as text, and the EVENT calendar as one panel, is checked
        // where they are drawn: CopyPassRenderTest (device).
    }

    @Test
    fun `the ghost is SHOW MY BEST RUN in Settings and on the remix screen and fits its switch there - issue 153`() {
        val m = Menu(Content.default, Progress(), Settings())
        val row = m.settingRows("feel").single { it.id == "ghost" }
        for (on in listOf(true, false)) {
            val settings = Settings(ghost = on)
            val switch = RemixLayout.buttons(hasBest = false, ghost = on, w = w, h = h).single { it.id == "remixGhost" }
            assertEquals(row.label(settings), switch.label)
            assertEquals("SHOW MY BEST RUN: ${if (on) "ON" else "OFF"}", switch.label)
            for ((sw, sh) in listOf(1920f to 1080f, 1440f to 1080f) + PlatformLayoutTest.TABLETS) {
                val u = sh / 100f
                val b = RemixLayout.buttons(hasBest = false, ghost = on, w = sw, h = sh).single { it.id == "remixGhost" }
                val label = b.label!!
                assertTrue("\"$label\" at full size in the switch at ${sw}x$sh", ems(label) * ButtonText.labelSize(b, u) <= b.right - b.left - 2 * u)
            }
        }
    }

    @Test
    fun `the EVENT tab's calendar reads right for every event - issues 193 and 200`() {
        for (e in SeasonEvent.entries) {
            val lines = Words.eventCalendar(e)
            assertEquals("the heading, then the eight events one a line (#154, #117)", 1 + SeasonEvent.entries.size, lines.size)
            assertFalse(lines[0], " is here" in lines[0])
            assertTrue(lines[0], lines[0].startsWith("${e.title}: on now!"))
        }
        assertEquals("No event on today. Events come back every year:", Words.eventCalendar(null)[0])
        assertTrue(SeasonEvent.entries.all { e -> Words.eventCalendar(null).drop(1).joinToString().contains(e.dates) })
    }

    // ------------------------------------------------------------------ #193 card text

    @Test
    fun `every title event card line and the daily card's lines fit at full size for every event - issue 193`() {
        val sizes = floatArrayOf(3.4f, 3.2f, 3f, 3f, 2.6f)
        // The card is 26u wide; its text has 3u less.
        val room = 23f
        for (e in SeasonEvent.entries) {
            val day = LocalDate(2026, e.start.month, e.start.day)
            for (open in listOf(false, true)) {
                val m = Menu(Content.default, Progress()) { day }
                m.setFullFlight(open)
                val key = m.eventNow()
                assertEquals("$e on $day", e, key?.event)
                val lines = m.eventCardLines(key!!)
                assertFalse(lines.toString(), lines.any { " is here" in it })
                for ((i, line) in lines.withIndex()) {
                    assertTrue("$e (missions shown $open): \"$line\" is ${ems(line) * sizes[i]}u wide in $room", ems(line) * sizes[i] <= room)
                }
            }
        }
        for (line in listOf(DailyRecord.STREAK_ONLY, "Reward claimed", Words.NO_BEST_YET, "Streak 10 days")) {
            assertTrue("daily card: \"$line\"", ems(line) * 3f <= room)
        }
    }

    // ------------------------------------------------------------------ #176 pager

    @Test
    fun `turning the shop page looks at the new page's first item and the pager says where it goes - issue 176`() {
        val m = Menu(Content.default, Progress.decode("v=8;wallet=5000")) { LocalDate(2026, 11, 28) }
        m.tapButton("shop")
        m.tapButton("shop:skins")
        val firstPage = m.buttons(w, h).filter { it.id.startsWith("item:") }
        val pages = ShopLayout.pages(m.shelf(ShopKind.SKIN).size)
        assertTrue("skins have more than one page", pages > 1)
        m.tapButton(firstPage[1].id)
        assertEquals("NEXT PAGE  2 / $pages", m.buttons(w, h).single { it.id == "shopPage" }.label)
        m.tapButton("shopPage")
        val shown = m.buttons(w, h).filter { it.id.startsWith("item:") }.map { it.id }
        val s = m.screen as Screen.Shop
        assertTrue("selected ${s.selected} is on the page shown: $shown", "item:${s.selected}" in shown)
        assertEquals(shown.first(), "item:${s.selected}")
        // Round to the first page again.
        repeat(pages - 2) { m.tapButton("shopPage") }
        assertEquals("FIRST PAGE  1 / $pages", m.buttons(w, h).single { it.id == "shopPage" }.label)
        m.tapButton("shopPage")
        assertEquals(firstPage.first().id, "item:${(m.screen as Screen.Shop).selected}")
    }

    // ------------------------------------------------------------------ #175 birds card

    /**
     * A guard on the constants the renderer places the birds preview's lines with (drawBirdsPage reads
     * ShopLayout.BIRD_*): the preview is 46u tall on every screen, so one check covers them all. The
     * descender is an estimate (a quarter of the size, generous for a bold sans); the drawn card was
     * checked on a phone screenshot.
     */
    @Test
    fun `the birds preview's last line sits inside its card with a margin - issue 175`() {
        val u = h / 100f
        val p = ShopLayout.preview(w, h)
        val height = (p.bottom - p.top) / u
        val lowest = ShopLayout.BIRD_STATE_Y + ShopLayout.BIRD_STATE_SIZE * 0.25f
        assertTrue("${height - lowest}u margin", lowest <= height - 1.5f)
        assertTrue(ShopLayout.BIRD_NAME_Y < ShopLayout.BIRD_BLURB_Y && ShopLayout.BIRD_BLURB_Y < ShopLayout.BIRD_STATE_Y)
    }

    @Test
    fun `every bird's blurb fits the preview at its full size - issue 175`() {
        val u = h / 100f
        val p = ShopLayout.preview(w, h)
        // The renderer's room for the preview's lines: the card less 2u each side.
        val room = (p.right - p.left) / u - 4f
        for (card in Birds.CARDS) {
            val wide = ems(card.blurb) * ShopLayout.BIRD_BLURB_SIZE
            assertTrue("${card.name}: \"${card.blurb}\" is ${wide}u in $room", wide <= room)
        }
    }

    // ------------------------------------------------------------------ #183 pause over a finished run

    @Test
    fun `a finished run's pause menu has no RESUME - issue 183`() {
        val stars = Content.default.stages.filter { Progress.worldOf(it.id) <= 1 }.associate { it.id to 1 }
        val m = Menu(Content.default, Progress(stars), Settings(tutorialDone = true))
        m.press("endless")
        m.press("pause")
        assertTrue(m.buttons(w, h).any { it.id == "resume" })
        m.runOver = true
        val ids = m.buttons(w, h).map { it.id }
        assertFalse("no RESUME on GAME OVER: $ids", "resume" in ids)
        assertTrue("RESTART and QUIT stay: $ids", "restart" in ids && "quit" in ids)
    }
}
