package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.RideKind
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Launch 1.0 batch 04: a ride says what its press does (#204); the credits flight's start card,
 * HUD and one-time coins (#222, #181); the HUD's stage label is a name, never a raw id (#184).
 */
class RidesAndCreditsTest {
    private val content = Content.default
    private val measure: (String) -> Float = { it.length * 0.62f }

    // ------------------------------------------------------------------ #204: ride prompts

    @Test
    fun `every ride kind has a prompt and the glider's says to hold`() {
        for (kind in RideKind.entries) {
            val p = RidePrompt.of(kind)
            assertTrue("$kind: ${p.title}", p.title.isNotBlank() && p.hint.isNotBlank())
        }
        assertEquals(Gesture.HOLD, RidePrompt.of(RideKind.GLIDER).gesture)
        assertTrue(RidePrompt.of(RideKind.GLIDER).title.contains("HOLD"))
        assertTrue(RidePrompt.of(RideKind.BUBBLE).title.contains("DODGE"))
        assertTrue(RidePrompt.of(RideKind.BOARD).hint.contains("flip"))
    }

    /** A goal toast while a ride's prompt is up goes somewhere else, not over the prompt's panel. */
    @Test
    fun `a toast keeps clear of the ride prompt's panel`() {
        val menu = Menu(content, Progress()).apply { press("stage:0-1") }
        assertTrue(menu.screen is Screen.Playing)
        for ((w, h) in listOf(1920f to 1080f, 1440f to 1080f, 854f to 480f, 2400f to 1080f)) {
            val u = h / 100f
            for (half in listOf(20 * u, 35 * u, 50 * u)) {
                val panel = RidePrompt.panel(w, h, half)
                for (toastW in listOf(30 * u, 60 * u, w)) {
                    val t = GoalsLayout.toastBox(GoalsLayout.toastAvoids(menu, w, h, ridePrompt = panel), w, h, toastW, playing = true)
                    val what = "${w.toInt()}x${h.toInt()} panel ${half.toInt()} half, toast ${toastW.toInt()} wide: $t vs $panel"
                    assertFalse(what, t.left < panel.right && panel.left < t.right && t.top < panel.bottom && panel.top < t.bottom)
                    assertTrue("$what: on screen", t.top >= 0f && t.bottom <= h)
                }
            }
        }
    }

    @Test
    fun `getting on a ride shows its prompt for a few seconds and getting off or dying ends it`() {
        val t = RidePrompt.Timer()
        t.update(emptyList(), null, Phase.RUNNING)
        assertNull(t.showing)
        t.update(listOf(GameEvent.MOUNT), RideKind.GLIDER, Phase.RUNNING)
        assertEquals(RidePrompt.of(RideKind.GLIDER), t.showing)
        repeat(RidePrompt.SHOW_TICKS - 1) { t.update(emptyList(), RideKind.GLIDER, Phase.RUNNING) }
        assertNotNull("still up just before its time", t.showing)
        t.update(emptyList(), RideKind.GLIDER, Phase.RUNNING)
        assertNull("gone after its time", t.showing)
        // Off the ride: gone at once.
        t.update(listOf(GameEvent.MOUNT), RideKind.CART, Phase.RUNNING)
        t.update(listOf(GameEvent.DISMOUNT), null, Phase.RUNNING)
        assertNull(t.showing)
        // A death (the run stops): gone, and it comes back on the next mount.
        t.update(listOf(GameEvent.MOUNT), RideKind.BOARD, Phase.RUNNING)
        t.update(listOf(GameEvent.DIED), RideKind.BOARD, Phase.RESPAWNING)
        assertNull(t.showing)
        t.update(listOf(GameEvent.MOUNT), RideKind.BOARD, Phase.RUNNING)
        assertEquals(RidePrompt.of(RideKind.BOARD), t.showing)
    }

    @Test
    fun `a real ride's first mount puts its prompt up`() {
        // 1-3's glider, played by the sim: fed as GameRenderer.onTick feeds it.
        val g = Game.stage("1-3")
        val bot = com.jaypetez.byrdman.core.Autopilot()
        val t = RidePrompt.Timer()
        var shown: RidePrompt.Prompt? = null
        var ticks = 0
        while (g.phase != Phase.FINISHED && ticks++ < 60 * 200 && shown == null) {
            g.step(if (g.phase == Phase.READY) Input.JUMP else bot.decide(g))
            t.update(g.events, g.ride, g.phase)
            if (g.ride != null) shown = t.showing
        }
        assertEquals(RidePrompt.of(RideKind.GLIDER), shown)
    }

    // ------------------------------------------------------------------ #184, #222: the HUD label

    @Test
    fun `the HUD names the credits and bonus stages and keeps STAGE for the rest`() {
        assertEquals("THE CREDITS", HudLayout.stageLabel(Credits.STAGE_ID, iron = false, content))
        assertEquals("BONUS: PETAL SKYWAY", HudLayout.stageLabel("1-B", iron = false, content))
        for (b in content.bonus) {
            val label = HudLayout.stageLabel(b.id, iron = false, content)
            assertEquals("BONUS: ${b.name.uppercase()}", label)
            assertTrue("$label fits the HUD's right column", label.length <= 30)
        }
        assertEquals("STAGE 1-3", HudLayout.stageLabel("1-3", iron = false, content))
        assertEquals("IRON 1-3", HudLayout.stageLabel("1-3", iron = true, content))
        for (s in content.stages + content.bonus + listOfNotNull(content.credits)) {
            val label = HudLayout.stageLabel(s.id, iron = false, content)
            assertFalse("no raw id for ${s.id}: $label", label == "STAGE credits" || Regex("""STAGE \d+-B""").matches(label))
        }
    }

    // ------------------------------------------------------------------ #222: the credits start card

    @Test
    fun `the credits start card has no stage controls only hold to fly up`() {
        val r = ReadyLayout.layout(1920f, 1080f, false, measure, credits = true)
        assertEquals(listOf(Gesture.HOLD), r.rows.map { it.gesture })
        assertEquals(ReadyLayout.CREDITS_LABEL, r.rows.single().label)
        for (row in r.rows) assertFalse(row.label, Regex("jump|slide|throw", RegexOption.IGNORE_CASE).containsMatchIn(row.label))
        // A stage's card is unchanged: every gesture.
        assertEquals(Gesture.entries, ReadyLayout.layout(1920f, 1080f, false, measure).rows.map { it.gesture })
        // The cache tells the two apart.
        val cache = ReadyLayout.Cache(measure)
        assertEquals(5, cache.get(1920f, 1080f, false).rows.size)
        assertEquals(1, cache.get(1920f, 1080f, false, credits = true).rows.size)
        assertEquals(5, cache.get(1920f, 1080f, false).rows.size)
    }

    // ------------------------------------------------------------------ #181: the one-time coins wait for a flight that caught some

    private fun flight(coins: Int) = StageResult(Credits.STAGE_ID, 4000, coins, 0, 0, 0, 0, 0)

    @Test
    fun `a first credits flight with no coins keeps the one-time coins for the next`() {
        val p = Progress().also { it.record(StageResult(requireNotNull(Progress.finalStageOf(content.stages)), 1000, 0, 0, 3, 1, 0, 0)) }
        val m = Menu(content, p)
        m.finished(flight(0))
        val out = (m.screen as Screen.Results).credits!!
        assertFalse("not used up by a hands-off flight", p.creditsPaid)
        assertEquals(CreditsOutcome(0, first = false, waiting = true), out)
        assertEquals("Coins 0: hold to fly up and catch them next time", out.coinsLine(0))
        assertEquals(0, p.goals.wallet)
        // The next flight that catches coins earns them, once.
        m.finished(flight(40))
        assertTrue(p.creditsPaid)
        assertEquals(CreditsOutcome(Goals.runCoins(40, 0), first = true), (m.screen as Screen.Results).credits)
        assertEquals(Goals.runCoins(40, 0), p.goals.wallet)
        m.finished(flight(40))
        assertEquals(CreditsOutcome(0, first = false), (m.screen as Screen.Results).credits)
        assertEquals(Goals.runCoins(40, 0), p.goals.wallet)
    }

    @Test
    fun `hands-off the credits flight catches no coins so it is the case above`() {
        // The sim side of #181: watched with no input, the glider stays under every coin.
        val g = Game.stage(Credits.STAGE_ID)
        var ticks = 0
        g.step(Input.JUMP)
        while (g.phase != Phase.FINISHED && ticks++ < 60 * 120) g.step(Input.NONE)
        assertEquals(Phase.FINISHED, g.phase)
        assertEquals(0, g.result!!.coins)
    }
}
