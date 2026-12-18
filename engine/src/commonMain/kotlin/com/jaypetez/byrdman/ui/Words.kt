package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.art.FeatherArt
import com.jaypetez.byrdman.text.English
import com.jaypetez.byrdman.text.Text

/**
 * Player-facing words that more than one screen says (the copy pass, #153), in one place so they
 * stay the same everywhere and a translation later (#148) has one place to change. Pure Kotlin:
 * JVM tests read them.
 *
 * Rules (#153): plain words a young child can read, no stage codes or jargon, one word per state
 * (a worn item is WEARING on its card, its button and its preview), and stat lines capitalised the
 * same way all along.
 */
object Words {
    /** A worn item (shop card, action button) and the action that wears an owned one. */
    val WEARING get() = Text["word_wearing"]
    val WEAR get() = Text["word_wear"]

    /** The bird playing (birds page card, action button) and the action that picks an owned one. */
    val PLAYING get() = Text["word_playing"]
    val CHOOSE get() = Text["word_choose"]

    /** The preview panel's state lines for the same two states. */
    val WEARING_LINE get() = Text["word_wearing_line"]
    val PLAYING_LINE get() = Text["word_playing_line"]

    /** A feather tier's name, by its colour (#168): never "tier 1". */
    fun feather(tier: Int) = FeatherArt.name(tier)

    /** A feather hat's shop card tag and its greyed action button: "SKY FEATHERS" (#168). */
    fun featherTag(tier: Int) = Text.format("feather_tag", feather(tier).uppercase())

    /** A feather hat's preview line: how it is earned. */
    fun featherPreview(tier: Int) = Text.format("feather_preview", feather(tier))

    /**
     * The shop pager's label (#176): on any page but the last it turns to the next one, and says
     * which; on the last it goes back to the first, and says so.
     */
    fun pager(at: Int, pages: Int) = if (at >= pages - 1) Text.format("pager_first", pages) else Text.format("pager_next", at + 2, pages)

    /** A fall in a run, counted on the results ("Retries", never "deaths": #153). */
    private fun retries(n: Int) = Text.format("stats_retries", n)

    /** A stage's results line: coins, big coins, hearts lost and retries. */
    fun stageStats(coins: Int, bigCoins: Int, totalBigCoins: Int, heartsLost: Int, deaths: Int) =
        Text.format("stats_stage", coins, bigCoins, totalBigCoins, heartsLost, retries(deaths))

    /**
     * What earns each of a stage's three stars (#202), under them on the results: finishing, every big
     * coin, and a flawless run ([com.jaypetez.byrdman.core.StageResult.flawless]): no heart lost and no
     * fall, so a pit fall that cost no heart doesn't leave the third star dim under "No hearts lost".
     * (An assisted run's missing star is explained by [ASSISTED_STAGE].) Each fits 18 units at 2.8.
     */
    val STAR_CAPTIONS get() = listOf(Text["star_finished"], Text["star_big_coins"], Text["star_flawless"])

    /** STAGE CLEAR!'s line in the run, before the results screen. */
    fun clearStats(coins: Int, bigCoins: Int, totalBigCoins: Int, heartsLost: Int) =
        Text.format("stats_clear", coins, bigCoins, totalBigCoins, heartsLost)

    /** A bonus stage's results line. */
    fun bonusStats(coins: Int, heartsLost: Int, deaths: Int) = Text.format("stats_bonus", coins, heartsLost, retries(deaths))

    /** The daily's results line. */
    fun dailyStats(coins: Int, bigCoins: Int, deaths: Int) = Text.format("stats_daily", coins, bigCoins, retries(deaths))

    /** A remix's results line. */
    fun remixStats(score: Int, coins: Int, heartsLost: Int, deaths: Int) =
        Text.format("stats_remix", score, coins, heartsLost, retries(deaths))

    /** A run with assists on sets no best (the daily's, the remix's and Endless's words, #185). */
    val ASSISTED_NO_RECORD get() = Text["assisted_no_record"]

    /** A stage cleared with assists on: what it could not earn (#185). Never a double "no". */
    val ASSISTED_STAGE get() = Text["assisted_stage"]

    /**
     * Settings' ASSIST note with assists off (#185): only what assists change. Not "every star
     * counts": a time star still needs the standard bird, and Zen keeps no score.
     */
    val ASSISTS_OFF get() = Text["assists_off"]

    /** Settings' ghost row and the remix screen's ghost switch: one setting, one name (#153). */
    fun ghostSwitch(on: Boolean) = Text.format("ghost_switch", Text[if (on) "on" else "off"])

    /**
     * Settings' ASSIST note (#185): everything an assisted run gives up, or [ASSISTS_OFF].
     * Two lines: it is drawn as plain text, not a button (#200).
     */
    fun assistNote(assisted: Boolean): List<String> =
        if (assisted) {
            listOf(Text["assists_on_1"], Text["assists_on_2"])
        } else {
            listOf(ASSISTS_OFF)
        }

    /** Endless's GAME OVER lines under the title: the score and best, and why an assisted run set no best (#185). */
    fun endlessOver(score: Int, best: Int, assisted: Boolean): List<String> =
        listOfNotNull(Text.format("endless_over_score", score, best), if (assisted) ASSISTED_NO_RECORD else null)

    /** The daily card's best before any: "No best yet", like the remix's (#153). */
    val NO_BEST_YET get() = Text["no_best_yet"]

    /**
     * The worlds' names as players see them, Training (0) to the Clockwork Tower (10) (#152). Display
     * only: the theme ids ("meadow"), stage ids, save keys and badge ids stay as they were, so old
     * saves and ghosts keep working.
     */
    val WORLD_NAMES: List<String> get() = WORLD_KEYS.map { Text[it] }

    /** [WORLD_NAMES]' keys, `world_0` to `world_10`, made once (a name is looked up on every frame of a run's HUD). */
    private val WORLD_KEYS = List(11) { "world_$it" }

    /** A world's name ([WORLD_NAMES]), or "World 11" for one without a name. */
    fun worldName(world: Int): String = WORLD_KEYS.getOrNull(world)?.let { Text[it] } ?: Text.format("world_n", world)

    /**
     * A world's name for a badge card, its words joined by no-break spaces: a card wraps between
     * words, and "Bubble / Reef" split over two lines reads as two things (#152).
     */
    fun badgeWorld(world: Int): String = worldName(world).replace(' ', NO_BREAK)

    /** The no-break space: drawn as a space, never wrapped at. */
    const val NO_BREAK = ' '

    /** The world map's line under a world's name: none for Training, which has no number (#153). */
    fun worldLine(world: Int): String? = if (world == 0) null else Text.format("world_n", world)

    /**
     * The Iron start card's line (#153): Iron's rules, said before the first Iron run starts. Iron's
     * results already say what it earned; this says what it is.
     */
    val IRON_START get() = Text["iron_start"]

    /** The start card of a stage played on after Android closed the app (#246). */
    val RESUMED_START get() = Text["resumed_start"]

    /** A resumed stage's results (#246): its clock was broken, so its time is not shown and earns nothing. */
    val RESUMED_RESULT get() = Text["resumed_result"]

    /** Under START HERE on a new player's map. */
    val TUTORIAL_HINT get() = Text["tutorial_hint"]

    /** The remix screen's line: what a remix is, without "seed" (#153). */
    val REMIX_BLURB get() = Text["remix_blurb"]

    /** The same, where that has no room on one row: a screen narrower than 854x480 (#142). */
    val REMIX_BLURB_SHORT get() = Text["remix_blurb_short"]

    /** The remix HUD's first line: its length only (the seed is no word for a child, #153). */
    fun remixHud(pieces: Int) = Text.format("remix_hud", pieces)

    /** The coin magnet's reach in the shop: "Pulls coins from 4 tiles (next: 5)" (#153). */
    fun magnetReach(now: Int, next: Int?) = Text.format("magnet_reach", Counts.tiles(now)) + (next?.let { Text.format("magnet_next", it) } ?: "")

    /** The Settings tab names as shown (the ids stay): DATA says nothing to a child, so it is GAME (#153). */
    fun settingsTab(id: String) = "settings_tab_$id".let { key -> if (key in English.keys) Text[key] else id.uppercase() }

    /**
     * The Goals EVENT tab between events, or for a free player (#193, #200): one text panel, not
     * three mission-shaped cards. The first line says whether one is on, in correct grammar for
     * every event's name; then the calendar, one event a line.
     */
    fun eventCalendar(on: SeasonEvent?): List<String> = listOf(
        if (on == null) Text["event_calendar_none"] else Text.format("event_calendar_on", on.title),
    ) + Events.CALENDAR_LINES // in date order, one a line (#117)
}
