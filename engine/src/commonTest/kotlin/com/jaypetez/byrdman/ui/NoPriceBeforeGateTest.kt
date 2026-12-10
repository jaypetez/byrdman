package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * #32 (Apple Kids Category 1.3, decided for both platforms): the grown-up check comes before any
 * price, and nothing sells by itself. This walks the menu graph from several players a child could
 * be (new, the free worlds done, the World 2 boss just beaten, the dormant Supporter Pack on sale,
 * Full Flight refunded mid-run and mid-remix) by pressing every button on every screen, back, a
 * tap on every greyed button and a long wait, and on the grown-up check only BACK or a wrong
 * answer: never the right one. So every screen it reaches is one a child reaches without a
 * grown-up, and none may show a price, a BUY button or Full Flight's offer (the coin shop's own
 * BUY excepted: coins are earned, never bought). Reaching the Full Flight or Support panel at all
 * fails it.
 *
 * The words checked are the ones each screen draws from the engine ([wordsOnScreen]): button
 * labels, a locked card's tag, the panels' copy, the check's own words, Settings' notes and the
 * toasts.
 */
class NoPriceBeforeGateTest {
    private val content = Content.default
    private val w = 1920f
    private val h = 1080f
    private val price = "$4.99"
    private val supporterPrice = "$2.99"

    private fun clear(id: String) = StageResult(id, 100, 0, 3, 3, 0, 0, 0)

    /** A menu as the activity starts it: the stored unlock ([owned]: bought before, so a later refund is news). */
    private fun base(p: Progress, tutorialDone: Boolean = true, owned: Boolean = false, note: String? = null): Menu =
        Menu(content, p, Settings(tutorialDone = tutorialDone)) { LocalDate(2026, 12, 3) }.also {
            it.setFullFlight(owned, if (owned) Entitlement.OWNED else Entitlement.NONE, price, note)
            it.setSupporter(Entitlement.NONE, supporterPrice)
            it.remixSeeds = { 7L }
        }

    /** Every stage of Training and Worlds 1 and 2 cleared, the World 2 boss last ([boss] false: all but it), and 3-1 ([taste]). */
    private fun freeDone(boss: Boolean = true, taste: Boolean = true) = Progress().apply {
        val owl = FullFlightRules.lastFreeBoss(content.stages)
        for (st in content.stages) {
            val world = Progress.worldOf(st.id)
            if (world >= FullFlightRules.FIRST_PAID_WORLD) continue
            if (!boss && st.id == owl) continue
            record(clear(st.id))
        }
        if (taste) record(clear(FullFlightRules.FREE_TASTE_STAGE))
    }

    private class Setup(val name: String, val make: () -> Menu)

    private val setups = listOf(
        Setup("a new player") { base(Progress(), tutorialDone = false) },
        Setup("the free worlds done, glimpse seen") { base(freeDone()).also { it.bossPaywallShown = true } },
        Setup("the World 2 boss just beaten") {
            base(freeDone(boss = false, taste = false)).also { m ->
                val owl = FullFlightRules.lastFreeBoss(content.stages)!!
                m.press("play")
                m.press("stage:$owl")
                m.finished(clear(owl))
            }
        },
        Setup("the Supporter Pack on sale") { base(freeDone()).also { it.bossPaywallShown = true; it.supporterOnSale = true } },
        // A lapsed unlock (#218): the store's note is on from launch, in every later session.
        Setup("Full Flight lapsed at launch") { base(freeDone(), note = FullFlight.INFO.notFound).also { it.bossPaywallShown = true } },
        Setup("Full Flight refunded mid-run") {
            base(freeDone(), owned = true).also { m ->
                m.bossPaywallShown = true
                m.press("play")
                m.press("stage:3-2")
                m.setFullFlight(false, Entitlement.NONE, price, FullFlight.INFO.notFound)
            }
        },
        Setup("Full Flight refunded mid-remix") {
            base(freeDone(), owned = true).also { m ->
                m.bossPaywallShown = true
                m.press("remix")
                m.press("remixNew")
                val course = (m.screen as Screen.Playing).remix!!
                m.setFullFlight(false, Entitlement.NONE, price, FullFlight.INFO.notFound)
                m.finished(StageResult(Remix.STAGE_ID, 100, 0, 3, 3, 0, 0, 0), course = course)
            }
        },
    )

    @Test
    fun `no screen a child reaches without the grown-up check shows a price BUY or the Full Flight offer - issue 32`() {
        val bad = LinkedHashSet<String>()
        var screens = 0
        for (setup in setups) {
            val seen = HashSet<String>()
            val queue = ArrayDeque<List<String>>()
            queue += emptyList<String>()
            seen += key(setup.make().screen)
            while (queue.isNotEmpty() && seen.size < MAX_SCREENS) {
                val path = queue.removeFirst()
                val here = replay(setup, path)
                check(setup, path, here, bad)
                screens++
                if (path.size >= MAX_DEPTH) continue
                for (a in actions(here)) {
                    val next = replay(setup, path + a)
                    if (seen.add(key(next.screen))) queue += path + a
                }
            }
        }
        assertTrue("screens walked: $screens", screens > 300)
        assertTrue("${bad.size} offers before the check:\n" + bad.take(40).joinToString("\n"), bad.isEmpty())
    }

    private fun check(setup: Setup, path: List<String>, m: Menu, bad: MutableSet<String>) {
        val s = m.screen
        val where = "${setup.name}: ${path.joinToString(" > ").ifEmpty { "(start)" }} -> ${key(s)}"
        if (s is Screen.Paywall || s is Screen.Support) bad += "$where: a panel with a price, reached with no grown-up"
        val shop = s is Screen.Shop || s is Screen.Birds
        for (text in m.wordsOnScreen(w, h)) offer(text, shop)?.let { bad += "$where: '$text' ($it)" }
    }

    /** What in [text] sells something, or null. The coin shop's BUY ([shop]) is coins, not money. */
    private fun offer(text: String, shop: Boolean): String? {
        val t = text.lowercase()
        return when {
            price in text || supporterPrice in text -> "a price"
            "price" in t -> "the word price"
            "real money" in t -> "real money"
            "full flight" in t -> "Full Flight"
            "supporter pack" in t -> "the Supporter Pack"
            "one-time purchase" in t || "one time" in t -> "a one-time purchase"
            !shop && Regex("\\bbuy").containsMatchIn(t) -> "BUY"
            else -> null
        }
    }

    private fun replay(setup: Setup, path: List<String>): Menu {
        val m = setup.make()
        for (a in path) act(m, a)
        return m
    }

    private fun act(m: Menu, a: String) {
        when {
            a == BACK -> m.back()
            a == WAIT -> m.tick(WAIT_TICKS)
            a == WRONG -> m.answerGate(right = false)
            a.startsWith(GREY) -> m.buttons(w, h).firstOrNull { it.id == a.removePrefix(GREY) && !it.enabled }?.let { b ->
                m.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h)
            }
            else -> m.press(a)
        }
    }

    /**
     * What can be done on [m]'s screen: every lit button, the back button, a tap on every greyed
     * one, and a wait. On the grown-up check only BACK or a wrong answer, never the right one.
     */
    private fun actions(m: Menu): List<String> {
        if (m.screen is Screen.ParentGate) return listOf("back", BACK, WRONG, WAIT)
        val buttons = m.layout(w, h)
        return buttons.filter { it.enabled && !it.info }.map { it.id }.distinct() +
            buttons.filter { !it.enabled && !it.info }.map { GREY + it.id }.distinct() + listOf(BACK, WAIT)
    }

    /**
     * A screen, as far as what it can show goes: runs by kind (a free stage, a locked one, Endless,
     * the daily, a remix...) rather than by stage, so the walk stays small.
     */
    private fun key(s: Screen): String = when (s) {
        is Screen.Playing -> "Playing(${run(s.stageId)}, paused=${s.paused}, iron=${s.iron}, zen=${s.zen}, practice=${s.practice}, remix=${s.remix != null})"
        is Screen.PracticeStart -> "PracticeStart(${run(s.stageId)}, iron=${s.iron})"
        is Screen.Settings -> "Settings(${s.tab}, ${key(s.from)})"
        is Screen.ParentGate -> "ParentGate(${s.gateFor}, ${key(s.back)})"
        is Screen.Paywall -> "Paywall(${key(s.back)})"
        is Screen.Support -> "Support(${key(s.back)})"
        is Screen.Glimpse -> "Glimpse(${key(s.then)})"
        is Screen.Licences -> "Licences(${key(s.back)}, ${s.page})"
        is Screen.Results -> "Results(${run(s.result.stageId)}, daily=${s.daily != null}, remix=${s.remix != null}, bonus=${s.bonus != null}, credits=${s.credits != null})"
        else -> s.toString()
    }

    private fun run(id: String?): String = when {
        id == null -> "endless"
        id == Daily.STAGE_ID -> "daily"
        id == Remix.STAGE_ID -> "remix"
        FullFlightRules.playable(id, fullFlight = false) -> "free"
        else -> "locked"
    }

    private companion object {
        const val BACK = "<system back>"
        const val WAIT = "<wait>"
        const val WRONG = "<wrong answer>"
        const val GREY = "<greyed>"
        /** Longer than anything that goes on by itself (the glimpse's 2 s, an ending panel, a toast). */
        const val WAIT_TICKS = 60 * 10
        const val MAX_DEPTH = 9
        const val MAX_SCREENS = 2500
    }
}
