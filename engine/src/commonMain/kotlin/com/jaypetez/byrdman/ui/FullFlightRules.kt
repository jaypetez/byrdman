package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.StoreBrand
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.StageDef
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.text.Text

/**
 * What is free and what needs the Full Flight unlock, and where its paywall may show
 * (`research/MONETIZATION.md`, Decision): only past the grown-up check, never by itself (#32).
 *
 * The rule: everything in Worlds 1 and 2 is free, everything from [FIRST_PAID_WORLD] (World 3) up
 * needs Full Flight (owner decision 2026-12-01, #130; World 1 alone was free before), except a free
 * taste: World 3's first stage ([FREE_TASTE_STAGE], with its Iron run and practice) plays without it
 * (owner decision 2026-12-03, #277). It goes by the world's number, so a world added later is
 * covered with no change here. World 3 still counts as a Full Flight world (its other stages, boss,
 * badges, missions and bonus need it), so "N more worlds" and the tags are unchanged. Modes not tied to a
 * world are free, except remix (seasonal events are free too, #155). The after-boss glimpse ([lastFreeBoss]) and the
 * paywall's words ([freeWorlds], [moreWorlds]) are worked out from the same constant.
 */
object FullFlightRules {
    /** The first world that needs Full Flight: Worlds 1 and 2 (and Training, world 0) are free. */
    const val FIRST_PAID_WORLD = 3

    /** Content in [world] needs Full Flight: World [FIRST_PAID_WORLD] and up (Training is world 0). */
    fun needsFullFlight(world: Int) = world >= FIRST_PAID_WORLD

    /**
     * The free taste of the paid worlds (#277): World [FIRST_PAID_WORLD]'s first stage plays without
     * Full Flight, once it is open in the usual order (the World 2 boss beaten). Its stars, coins,
     * feathers, Iron badge and time star count as anywhere else; clearing it opens 3-2 in order, but
     * 3-2 stays a locked card (a tap asks a grown-up, #32) until Full Flight is bought.
     */
    const val FREE_TASTE_STAGE = "$FIRST_PAID_WORLD-1"

    /** What a world holds. Each needs Full Flight exactly when its world does. */
    enum class WorldContent { STAGES, BOSS, IRON, TIME_STARS, FEATHERS, BONUS, PRACTICE, ACHIEVEMENTS }

    /** Modes and features not tied to a world. */
    enum class Feature(val needsFullFlight: Boolean) {
        TRAINING(false),
        TUTORIAL(false),
        ENDLESS(false),
        ZEN(false),
        DAILY(false),
        GHOSTS(false),
        MISSIONS(false),
        COIN_SHOP(false),
        LEADERBOARDS(false),
        /** Everyone sees an event's decorations. */
        EVENT_DECORATIONS(false),
        REMIX(true),
        /** An event's missions and hat: free for everyone too (owner decision 2026-12-01, #155). */
        SEASONAL_EVENT(false),
    }

    @Suppress("UNUSED_PARAMETER")
    fun needsFullFlight(content: WorldContent, world: Int) = needsFullFlight(world)

    /** Remix (batch 33) and seasonal events (batch 34, open to all since #155) ask here before they open. */
    fun open(feature: Feature, fullFlight: Boolean) = fullFlight || !feature.needsFullFlight

    /** Stage [stageId] (or its Iron version, or practice of it) can be played now. The daily is never gated. */
    fun playable(stageId: String, fullFlight: Boolean) =
        fullFlight || stageId == Daily.STAGE_ID ||
            // The credits flight (batch 40) follows the last world's boss, so it is Full Flight's
            // too, though its id has no world number of its own.
            !com.jaypetez.byrdman.core.Credits.isCredits(stageId) &&
            (stageId == FREE_TASTE_STAGE || !needsFullFlight(Progress.worldOf(stageId)))

    /**
     * A launch extra asking to go straight into stage [asked] (tests and adb; the activity is
     * exported, so any app can send it): the stage to start, or null to open the menus instead,
     * where a locked stage shows as locked. Never a stage that needs Full Flight without it.
     */
    fun launchStage(asked: String?, fullFlight: Boolean): String? = asked?.takeIf { playable(it, fullFlight) }

    /**
     * Achievements tied to a world past World 1, by id. Those in a world that needs Full Flight
     * (World 3 and up; forest3 and owl are World 2's, free) say so without it ([TAG] in its own slot:
     * still listed, never hidden; one already earned stays earned). A new world's badges go here.
     */
    val WORLD_ACHIEVEMENTS: Map<String, Int> = mapOf(
        "forest3" to 2, "owl" to 2,
        "peak3" to 3, "hawk" to 3,
        "dune4" to 4, "vulture" to 4,
        "volcano5" to 5, "phoenix" to 5,
        "sky6" to 6, "eagle" to 6,
        "night7" to 7, "bat" to 7,
        "reef8" to 8, "crab" to 8,
        "moon9" to 9, "ufo" to 9,
        "clock10" to 10, "crowking" to 10,
        // The gold Byrdman (batch 40) is granted with the ending: the last boss (World 10's) beaten once (`Progress.goldEarned`).
        "golden" to 10,
    )

    /** Achievement [id] shows the locked tag ([BADGE_TAG]). */
    fun achievementTagged(id: String, fullFlight: Boolean) =
        !fullFlight && WORLD_ACHIEVEMENTS[id]?.let(::needsFullFlight) == true

    /**
     * An achievement card's reward line: the same for everyone. A tagged badge ([achievementTagged])
     * says [BADGE_TAG] in a slot of its own above it (issue #133, [GoalsLayout.badgeSlots]), not on
     * this line as #167 first had it.
     */
    fun achievementReward(reward: Int, got: Boolean): String =
        Text.format(if (got) "achievement_reward_done" else "achievement_reward", reward)

    /**
     * The words on a locked stage card's tag ([LockedTag], over two lines), where a child sees them
     * (#32: never the product's name, a price or "buy"); a tap on the card asks a grown-up. The
     * title's REMIX door shows only its lock: the words don't fit there. Was "FULL FLIGHT" until #32.
     */
    val TAG get() = Text["full_flight_tag"]

    /**
     * A badge's tag in a world Full Flight locks (#133), beside its lock: not a door (a tap does
     * nothing), so it says only that it is locked (#32: no product name). Was "FULL FLIGHT".
     */
    val BADGE_TAG get() = Text["full_flight_badge_tag"]

    /**
     * The last free world's boss: the last stage of the world before [FIRST_PAID_WORLD] (World 2's,
     * the Owl). After it the glimpse of the next world shows once (#277), with no paywall (#32).
     */
    fun lastFreeBoss(stages: List<StageDef>): String? =
        stages.lastOrNull { Progress.worldOf(it.id) == FIRST_PAID_WORLD - 1 }?.id

    /**
     * The glimpse (#277) shows when the results of [result] are left: only after a real clear of the
     * last free world's boss ([lastFreeBoss]; not a demo, not practice), only once ever
     * ([shownBefore]), and never to an owner. Never mid-run: only between screens, after the
     * results. (Named when the paywall itself showed here; since #32 it never opens by itself.)
     */
    fun paywallAfterResults(result: StageResult, demo: Boolean, fullFlight: Boolean, shownBefore: Boolean, stages: List<StageDef>): Boolean =
        !fullFlight && !shownBefore && !demo && !result.practice && result.stars > 0 && result.stageId == lastFreeBoss(stages)

    /** How many worlds Full Flight opens ("N more worlds"), counted from the content. */
    fun moreWorlds(worlds: List<Int>) = worlds.count(::needsFullFlight)

    /** The free worlds, as the paywall names them: "World 1", "Worlds 1 and 2", "Worlds 1 to 3". */
    fun freeWorlds(firstPaid: Int = FIRST_PAID_WORLD): String = when (val last = firstPaid - 1) {
        1 -> Text["full_flight_free_world_1"]
        2 -> Text["full_flight_free_worlds_2"]
        else -> Text.format("full_flight_free_worlds_n", last)
    }

    // The paywall's words (issue #209): whole sentences, and "real money" said once (on the price line).

    /** What Full Flight holds, under the world list. */
    val WHAT_LINE get() = Text["full_flight_what"]

    /** What stays free. */
    fun freeLine() = Text.format("full_flight_free_line", freeWorlds(), freeTaste())

    /** The free taste, as the paywall names it (#277): "the first stage of Snowy Peaks". */
    fun freeTaste(): String = Text.format("full_flight_free_taste", Words.worldName(FIRST_PAID_WORLD))

    /** Buying opens the worlds, not the stages in them: they still open in order (issue #196). */
    val ORDER_LINE get() = Text["full_flight_order"]

    /** Who should buy, and what it is not. */
    val ASK_LINE get() = Text["full_flight_ask"]

    /** The paywall's restore button (issue #218): runs the same check as Settings' RESTORE PURCHASE. */
    val RESTORE_LABEL get() = Text["full_flight_restore"]

    /** Drawn under the restore button. */
    val RESTORE_CAPTION get() = Text["full_flight_restore_caption"]

    /**
     * The worlds Full Flight opens, by name, over two lines (issue #209): one line of eight names
     * had to shrink below the fine print. The first line takes the odd one.
     */
    fun worldListLines(names: List<String>): List<String> {
        // (The renderer draws each at [WORLD_LIST_SIZE], [WORLD_LIST_PITCH] apart, in units of h/100.)
        if (names.size <= 2) return listOf(names.joinToString("  •  "))
        val half = (names.size + 1) / 2
        return listOf(names.take(half).joinToString("  •  "), names.drop(half).joinToString("  •  "))
    }

    /**
     * The worlds by name in as few lines as fit [room] (pixels, as [measure] measures a line), two at
     * the least ([worldListLines]), the names shared out evenly and every break between two names
     * (#31: in the pixel font, at the floor size, a 4:3 phone holds only three names a line; wrapped at
     * a space instead, a line ended in a dangling dot). When even one name a line won't fit, one a line.
     */
    fun worldListLines(names: List<String>, room: Float, measure: (String) -> Float): List<String> {
        val two = worldListLines(names)
        if (two.all { measure(it) <= room }) return two
        for (n in 3..names.size) {
            val lines = names.chunked((names.size + n - 1) / n).map { it.joinToString("  •  ") }
            if (lines.all { measure(it) <= room }) return lines
        }
        return names
    }

    /** The world list's text size and line pitch (units of h/100): above the fine print's 3.4. */
    const val WORLD_LIST_SIZE = 4f
    const val WORLD_LIST_PITCH = 4.5f

    /** The paywall's fine print (what it holds, what stays free), units of h/100. */
    const val FINE_PRINT_SIZE = 3.4f

    /**
     * Shown in place of the price when the store hasn't given one (offline, or the store unavailable).
     * The store is the one the app sells through ([StoreBrand]): Google Play, or the App Store (#35).
     */
    val PRICE_FALLBACK get() = Text.format("full_flight_price_fallback", StoreBrand.current.storeStart)

    /** The paywall's price line: the local price from the store (never one of ours), or [PRICE_FALLBACK]. */
    fun priceLine(price: String?) = if (price.isNullOrBlank()) PRICE_FALLBACK else Text.format("full_flight_price", price, StoreBrand.current.store)

    /** The paywall's buy button: its label, and whether it can be tapped. */
    fun buyButton(price: String?, state: Entitlement): Pair<String, Boolean> = when {
        state == Entitlement.OWNED -> Text["full_flight_unlocked"] to false
        state == Entitlement.PENDING -> Text["full_flight_pending"] to false
        price.isNullOrBlank() -> Text.format("full_flight_store_unavailable", StoreBrand.current.storeCaps) to false
        else -> Text.format("full_flight_buy", price) to true
    }

    /** Settings' line about the unlock. */
    fun settingsLine(state: Entitlement, unlocked: Boolean) = when {
        state == Entitlement.OWNED -> Text["full_flight_settings_owned"]
        state == Entitlement.PENDING -> Text["full_flight_settings_pending"]
        unlocked -> Text["full_flight_settings_debug"]
        // Not bought (#32): the row is a door to the grown-up check, and names no product or price.
        else -> SETTINGS_DOOR
    }

    /** Settings' Full Flight row while it isn't bought (#32): a tap asks a grown-up first. */
    val SETTINGS_DOOR get() = Text["full_flight_settings_door"]
}
