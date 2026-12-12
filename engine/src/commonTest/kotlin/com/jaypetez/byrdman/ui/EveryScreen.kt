package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Bonus
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.core.StageResult
import kotlinx.datetime.LocalDate

/**
 * Every menu screen a player can reach (#16), each opened on a fresh [Menu] the way a player gets
 * there: the title, every world's map, practice, the pause menu, each kind of results, the ending,
 * the glimpse, every settings, goals and shop tab, the birds, the licences, the grown-up check and
 * the Full Flight panel. The touch-target test ([AccessibilityTest]) and the contrast audit
 * (`MenuContrastTest`) both walk it, so a new screen added here is checked by both.
 *
 * Each entry checks it reached the screen it names, so the list can't quietly drift into testing
 * the title twice.
 */
object EveryScreen {
    class Entry(val name: String, val open: () -> Menu)

    private val content = Content.default
    private val lastBoss: String = requireNotNull(Progress.finalStageOf(content.stages))
    private val today = LocalDate(2026, 3, 3)

    private fun clear(id: String, coins: Int = 24, practice: Boolean = false) =
        StageResult(id, 1000, coins, 1, 3, 0, 0, 0, practice = practice)

    /** A save with every stage up to and including world [upTo] cleared ([except] left out). */
    private fun cleared(upTo: Int, except: String? = null) = Progress().also { p ->
        for (s in content.stages) if (Progress.worldOf(s.id) <= upTo && s.id != except) p.record(clear(s.id))
    }

    /** A menu on the title for [p], with Full Flight [owned] or not. */
    fun menu(p: Progress = cleared(3), owned: Boolean = true, touchPx: Float = 0f): Menu =
        Menu(content, p, Settings(tutorialDone = true), { 0L }, { today }).also {
            it.setFullFlight(owned, if (owned) Entitlement.OWNED else Entitlement.NONE, "$4.99")
            it.minTouchPx = touchPx
        }

    private inline fun <reified T : Screen> Menu.on(name: String): Menu {
        check(screen is T) { "$name: reached $screen" }
        return this
    }

    private fun Menu.toWorld(world: Int): Menu {
        press("play")
        while ((screen as Screen.WorldMap).world > world) press("prevWorld")
        while ((screen as Screen.WorldMap).world < world) press("nextWorld")
        return this
    }

    private fun Menu.passGate() {
        val gate = screen as Screen.ParentGate
        for (ch in gate.question.answer.toString()) press(ParentGate.id(ch.toString()))
        press(ParentGate.id(ParentGate.OK))
    }

    /** Every screen, opened with touch targets of [touchPx] pixels (0: none). */
    fun all(touchPx: Float = 0f): List<Entry> = buildList {
        fun add(name: String, open: () -> Menu) = add(Entry(name) { open().also { it.minTouchPx = touchPx } })
        val worlds = menu().worlds
        val everything = { cleared(worlds.max()) }

        add("title new") { menu(Progress(), owned = false).on<Screen.Title>("title new") }
        add("title") { menu().on<Screen.Title>("title") }
        add("title without full flight") { menu(owned = false).on<Screen.Title>("title without full flight") }
        for (world in worlds) add("map world $world") { menu(everything()).toWorld(world).on<Screen.WorldMap>("map $world") }
        add("map world 3 locked") { menu(cleared(2), owned = false).toWorld(3).on<Screen.WorldMap>("map locked") }
        add("practice start") { menu().apply { press("play"); press("practice:1-1") }.on<Screen.PracticeStart>("practice start") }
        add("playing") { menu().toWorld(1).apply { press("stage:1-1") }.on<Screen.Playing>("playing") }
        add("pause") { menu().toWorld(1).apply { press("stage:1-1"); press("pause") }.on<Screen.Playing>("pause") }
        add("results") { menu().toWorld(1).apply { press("stage:1-1"); finished(clear("1-1")) }.on<Screen.Results>("results") }
        add("results practice") {
            menu().toWorld(1).apply { press("practice:1-1"); press("pstart:0"); finished(clear("1-1", practice = true), practiceDeaths = 2) }
                .on<Screen.Results>("results practice")
        }
        add("results daily") { menu().apply { press("daily"); finished(clear(Daily.STAGE_ID)) }.on<Screen.Results>("results daily") }
        add("results remix") {
            menu().apply {
                press("remix")
                press("remixNew")
                val course = (screen as Screen.Playing).remix
                finished(clear(Remix.STAGE_ID), course = course)
            }.on<Screen.Results>("results remix")
        }
        add("results bonus") { menu().apply { finished(StageResult(Bonus.id(1), 1500, 40, 0, 0, 0, 0, 400)) }.on<Screen.Results>("results bonus") }
        add("results finale") { menu(cleared(worlds.max(), except = lastBoss)).apply { finished(clear(lastBoss)) }.on<Screen.Results>("results finale") }
        add("results credits") { menu(everything()).apply { finished(clear(Credits.STAGE_ID, coins = 10)) }.on<Screen.Results>("results credits") }
        add("ending") {
            menu(cleared(worlds.max(), except = lastBoss)).apply { finished(clear(lastBoss)); press("continue") }.on<Screen.Ending>("ending")
        }
        add("glimpse") {
            val boss = requireNotNull(FullFlightRules.lastFreeBoss(content.stages))
            menu(cleared(Progress.worldOf(boss), except = boss), owned = false).toWorld(Progress.worldOf(boss))
                .apply { press("stage:$boss"); finished(clear(boss)); press("continue") }
                .on<Screen.Glimpse>("glimpse")
        }
        add("remix menu") { menu().apply { press("remix") }.on<Screen.RemixMenu>("remix menu") }
        for (tab in Menu.TABS) add("settings $tab") { menu().apply { press("settings"); press("tab:$tab") }.on<Screen.Settings>("settings $tab") }
        add("settings from pause") { menu().toWorld(1).apply { press("stage:1-1"); press("pause"); press("settings") }.on<Screen.Settings>("settings from pause") }
        add("licences") { menu().apply { press("settings"); press("tab:about"); press("set:licences") }.on<Screen.Licences>("licences") }
        add("licences page 2") {
            menu().apply { press("settings"); press("tab:about"); press("set:licences"); press(Licences.NEXT) }.on<Screen.Licences>("licences 2")
        }
        for (tab in GoalsLayout.TABS) add("goals $tab") { menu().apply { press("goals"); press("goals:$tab") }.on<Screen.Goals>("goals $tab") }
        add("goals achievements page 2") {
            menu().apply { press("goals"); press("goals:achievements"); press(GoalsLayout.NEXT) }.on<Screen.Goals>("achievements 2")
        }
        for (tab in ShopLayout.TABS) add("shop $tab") { menu().apply { press("shop"); press("shop:$tab") }.on<Screen.Shop>("shop $tab") }
        add("birds") { menu().apply { press("shop"); press("birds") }.on<Screen.Birds>("birds") }
        add("grown-up check") { menu(owned = false).apply { press("remix") }.on<Screen.ParentGate>("grown-up check") }
        add("paywall") { menu(owned = false).apply { press("remix"); passGate() }.on<Screen.Paywall>("paywall") }
    }
}
