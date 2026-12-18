package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.billing.Entitlement

/**
 * The Supporter Pack (batch 36, `research/MONETIZATION.md`): what it holds, where it is sold, and
 * the words around it.
 *
 * - **Looks only:** two skins, two hats and a thank-you line in the credits. Nothing reaches
 *   `:core`, so it never changes a run, a score, a star or the wallet.
 * - **Sold in one place:** the "Support Byrdman" screen ([Screen.Support]), opened from Settings.
 *   Never in the coin shop, never as a popup, never mid-run: the Families policy asks for no
 *   purchase prompts aimed at children and a clear line between coins and real money. Its items
 *   are hidden from the coin shop until owned.
 * - **Real money, labelled:** the price is the one Google Play gives, with "real money" next to
 *   it, and BUY asks a grown-up first ([ParentGate]).
 */
object SupporterRules {
    /**
     * Sold now. Off for 1.0 (owner decision 2026-12-01, #132): no Settings row, no Support screen,
     * no price query, no purchase sheet. A past owner keeps the looks and the credits line.
     */
    const val ON_SALE = com.jaypetez.byrdman.billing.SupporterPack.ON_SALE

    /** Its skins and hats, in the order the Support screen shows them. */
    val SKINS get() = Cosmetics.SUPPORTER_SKINS
    val HATS get() = Cosmetics.SUPPORTER_HATS

    /**
     * What it costs, over the price line: what it is paid with (real money, not coins), that it is bought once, and
     * that a grown-up is asked. Short enough to stay clear of the looks' names on a short screen when the price line
     * is the longer one saying the store will show the price (#149); the kids' policy review chose these words. Close
     * to Full Flight's `full_flight_ask`, with the coins said here too.
     */
    const val COST_LINE = "Real money, not coins. One time. Ask a grown-up first."

    /** The line the credits gain for an owner. */
    val CREDITS_THANKS get() = Text["support_credits_thanks"]

    /** The credits under THE END: [base], plus [CREDITS_THANKS] when the pack is [owned]. */
    fun credits(base: String, owned: Boolean) = if (owned) Text.format("support_credits_line", base, CREDITS_THANKS) else base

    /** The price line: the local price from the store and that it is real money, or a line saying Play will show it. */
    fun priceLine(price: String?) = FullFlightRules.priceLine(price)

    /** The Support screen's buy button: its label, and whether it can be tapped. */
    fun buyButton(price: String?, state: Entitlement): Pair<String, Boolean> = when (state) {
        Entitlement.OWNED -> Text["support_owned"] to false
        else -> FullFlightRules.buyButton(price, state)
    }

    /** Settings' row that opens the Support screen. It never shows a price. */
    fun settingsLine(state: Entitlement) = when (state) {
        Entitlement.OWNED -> Text["support_settings_owned"]
        Entitlement.PENDING -> Text["support_settings_pending"]
        Entitlement.NONE -> Text["support_title"]
    }
}
