package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * BH-2026-12-14-1 (#91): an Endless record set mid-run must survive the app being killed in the background,
 * as on Android (MainActivity.onPause calls EndlessBests.onPause before saving). The host calls are exactly
 * IosGame's: enteredBackground runs [GameHost.enteredBackground]; resignedActive runs [GameHost.resignedActive];
 * sceneDidDisconnect runs [GameHost.savedOnLeave]. Each then only flushes the store.
 */
class IosBackgroundEndlessBestTest {
    private class Mem : KeyValue {
        val map = HashMap<String, Any>()
        override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getString(key: String) = map[key] as? String
        override fun putString(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
        override fun flush() = true
    }

    private var now = 1_000_000_000L

    private fun host(main: Mem) = HostSetup.create(JvmImages, HostSaves(main, Mem(), Mem()) { 0L }, nanoTime = { now }).also {
        it.layout(2556, 1179, 3f)
    }

    private fun play(h: GameHost, what: String, done: () -> Boolean) {
        var n = 0
        while (!done()) {
            check(n++ < 60_000) { "$what not reached after $n frames" }
            now += 16_666_667L
            h.frame(now)
        }
    }

    private fun saved(main: Mem) = Progress.decode(main.getString(HostSetup.KEY_PROGRESS))

    /** An Endless run from the menus, past the power-up best ([OLD_BEST]) mid-run; returns its record. */
    private fun endlessPastTheBest(h: GameHost, alsoUntil: () -> Boolean = { true }): Int {
        val p = h.menu.progress
        // Endless is open (World 1's boss beaten) and the power-up Endless best is a small one.
        val boss = Content.default.stages.filter { it.id.startsWith("1-") }.last().id
        p.record(StageResult(boss, 100, 0, 3, 3, 0, 0, 0))
        p.recordEndless(OLD_BEST)
        h.onProgress()
        assertTrue(p.endlessUnlocked(Content.default.stages), "Endless open")

        h.pressId("endless")
        assertTrue(h.menu.screen is Screen.Playing, "${h.menu.screen}")
        assertTrue(h.game.powerUps.on, "a menu Endless run has power-ups")
        assertEquals(OLD_BEST, h.game.best)
        // The bird flies (the autopilot steers) until it is past the best, mid-run.
        h.autopilotEnabled = true
        play(h, "a new best") { h.game.recordScore > OLD_BEST && alsoUntil() }
        h.autopilotEnabled = false // the player, not a demo, leaves the app
        val record = h.game.recordScore
        assertTrue(record > OLD_BEST && h.menu.screen is Screen.Playing, "a new best mid-run: $record")
        return record
    }

    @Test
    fun anEndlessRecordSetMidRunSurvivesAKillInTheBackground() {
        val main = Mem()
        val h = host(main)
        val record = endlessPastTheBest(h)

        h.enteredBackground() // IosGame.enteredBackground

        // The process is killed; the next launch reads the save.
        assertEquals(record, saved(main).endlessPowerBest, "Endless best after a background kill")
        assertEquals(record, host(main).menu.progress.endlessPowerBest, "Endless best on relaunch")
    }

    @Test
    fun anEndlessRecordSurvivesAKillWhileOnSettingsFromThePausedRun() {
        // BH-2026-12-16-1: Settings opened from the pause menu is still the run on hold (Menu.inRun), and its
        // coins so far are banked, so its record must be banked too before a background kill.
        val main = Mem()
        val h = host(main)
        val record = endlessPastTheBest(h)
        h.pressId("pause")
        h.pressId("settings")
        assertTrue(h.menu.screen is Screen.Settings && h.menu.inRun(h.menu.screen), "Settings over the run: ${h.menu.screen}")

        h.enteredBackground() // IosGame.enteredBackground (Android's onPause gates the same way)

        assertEquals(record, saved(main).endlessPowerBest, "Endless best after a background kill from Settings")
        assertEquals(record, host(main).menu.progress.endlessPowerBest, "Endless best on relaunch")
    }

    @Test
    fun anEndlessRecordSurvivesAKillAfterOnlyFocusLoss() {
        // A swipe away from the app switcher may end the app while it is only inactive (BH-5).
        val main = Mem()
        val h = host(main)
        val record = endlessPastTheBest(h)

        h.resignedActive() // IosGame.resignedActive

        assertEquals(record, saved(main).endlessPowerBest, "Endless best after focus loss alone")
        assertEquals(record, host(main).menu.progress.endlessPowerBest, "Endless best on relaunch")
    }

    @Test
    fun focusLossAloneKeepsTheStageRunOnHoldAndItComesBackAfterAReload() {
        val main = Mem()
        val h = host(main)
        h.autopilotEnabled = true
        h.pressId("play")
        h.pressId("stage:1-1")
        assertTrue(h.menu.screen is Screen.Playing, "${h.menu.screen}")
        play(h, "a run past its start") { h.game.resumePoint() != null }
        h.autopilotEnabled = false

        h.resignedActive() // IosGame.resignedActive

        assertTrue((h.menu.screen as Screen.Playing).paused, "the run waits on its pause menu")
        assertNotNull(saved(main).resume, "the stage run is kept on hold in the save after focus loss alone")
        // The next launch (HostSetup.create resumes a held run) is back in the run, on its pause menu.
        val relaunched = host(main)
        val screen = relaunched.menu.screen
        assertTrue(screen is Screen.Playing && screen.paused, "the run on hold plays on after the app was killed: $screen")
        assertEquals("1-1", relaunched.game.stageId)
    }

    @Test
    fun savingTwiceBanksTheCoinsAndTheRecordOnce() {
        // Focus loss, then the background, then a disconnect: the same save up to three times.
        val main = Mem()
        val h = host(main)
        val record = endlessPastTheBest(h) { h.game.coinsCollected > 0 }
        val goals = h.menu.progress.goals
        val wallet = goals.wallet

        h.resignedActive() // IosGame.resignedActive
        val afterOne = saved(main)
        assertTrue(afterOne.goals.wallet > wallet, "the coins so far are banked: $wallet -> ${afterOne.goals.wallet}")
        assertEquals(record, afterOne.endlessPowerBest, "the record is banked")

        h.enteredBackground()
        h.savedOnLeave()
        val afterThree = saved(main)
        assertEquals(afterOne.goals.wallet, afterThree.goals.wallet, "no coin banked twice")
        assertEquals(afterOne.encode(), afterThree.encode(), "nothing else counted twice")
        assertEquals(record, afterThree.endlessPowerBest)
    }

    @Test
    fun savesBetweenWhichTheRunPlaysOnPayItsCoinsOnce() {
        // The common path: focus loss (a banner, Control Centre), the run plays on and collects more coins,
        // the app goes to the background, comes back, and the run ends. A partial bank followed by the full
        // payout at the end must pay each coin once.
        val main = Mem()
        val h = host(main)
        val wallet = h.menu.progress.goals.wallet
        endlessPastTheBest(h) { h.game.coinsCollected > 0 }
        val firstCoins = h.game.coinsCollected

        h.resignedActive() // first save: the coins so far are banked
        val afterFirst = saved(main).goals.wallet
        assertTrue(afterFirst > wallet, "the coins so far are banked on focus loss")

        h.pressId("resume")
        h.autopilotEnabled = true
        play(h, "more coins after the first save") { h.game.coinsCollected > firstCoins }
        h.autopilotEnabled = false

        h.enteredBackground() // second save, with more coins than the first
        assertTrue(saved(main).goals.wallet > afterFirst, "the second save banks the coins since the first")
        h.pressId("resume")
        // Hands off: the bird falls and the run ends.
        play(h, "game over") { h.game.phase == Phase.GAME_OVER }
        h.onProgress()

        val runCoins = Goals.runCoins(h.game.coinsCollected, h.game.bigCoinsCollected)
        assertTrue(runCoins > 0)
        val goals = h.menu.progress.goals
        assertEquals(runCoins, goals.lastRun.banked, "the run's coins, banked once in all")
        // A badge or mission the run finished pays its reward too ("Achievement: First Flight (+20)").
        val rewards = goals.lastRun.completed.sumOf { Regex("""\(\+(\d+)\)$""").find(it)?.groupValues?.get(1)?.toInt() ?: 0 }
        assertEquals(wallet + runCoins + rewards, goals.wallet, "the wallet rose by exactly the run's coins (and ${goals.lastRun.completed})")
        assertEquals(goals.wallet, saved(main).goals.wallet, "and that is what is saved")
        val best = h.game.recordScore
        assertTrue(best > OLD_BEST)
        assertEquals(best, h.menu.progress.endlessPowerBest, "the Endless best is the run's record")
        assertEquals(best, saved(main).endlessPowerBest, "the saved Endless best is the run's record")
    }

    private companion object {
        const val OLD_BEST = 3
    }
}
