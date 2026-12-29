package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.OneTimeProduct
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.core.StageDef
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.text.Text
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource
import kotlinx.datetime.LocalDate

/** Which screen is showing. */
sealed class Screen {
    object Title : Screen()
    data class WorldMap(val world: Int) : Screen()
    /**
     * A run: a stage ([iron] for its Iron version), the daily, or Endless ([stageId] null; [zen]
     * for Zen mode). With [practice] it is a practice run of the stage from start point [start]
     * (0 the stage's start, then each checkpoint): it records nothing. A remix ([Remix.STAGE_ID])
     * carries its [remix] course.
     */
    data class Playing(
        val stageId: String?,
        val paused: Boolean = false,
        val iron: Boolean = false,
        val zen: Boolean = false,
        val practice: Boolean = false,
        val start: Int = 0,
        val remix: Remix.Course? = null,
    ) : Screen() {
        val endless get() = stageId == null
        val daily get() = stageId == Daily.STAGE_ID
    }
    /** The remix screen: pick 5 or 10 [pieces], see that length's best, play a new course or race the best one. */
    data class RemixMenu(val pieces: Int = Remix.LENGTHS.first()) : Screen()
    /** Picking where a practice run of [stageId] starts ([iron]: its Iron version); back goes to its world. */
    data class PracticeStart(val stageId: String, val iron: Boolean = false) : Screen()
    /**
     * A finished stage, or a finished daily ([daily] says what it did to the daily record).
     * [newIron] and [newTimeStar]: this run earned the stage's Iron badge or time star just now.
     */
    data class Results(
        val result: StageResult,
        val improved: Boolean,
        val daily: DailyOutcome? = null,
        val newIron: Boolean = false,
        val newTimeStar: Boolean = false,
        /** A practice run's finish (nothing recorded): the run that "again" goes back to. */
        val practice: Playing? = null,
        /** A practice run's finish: the deaths the whole session took (each went back to the flag). */
        val practiceDeaths: Int = 0,
        /** A finished remix: what it did to that length's best. */
        val remix: RemixOutcome? = null,
        /**
         * The first clear of the last world's boss (not Iron, practice or the demo): CONTINUE (or back)
         * plays the ending panels, then the credits flight, whose results say THE END (batch 40).
         */
        val finale: Boolean = false,
        /** This run found a feather not found before (batch 27). */
        val newFeather: Boolean = false,
        /** A finished bonus stage (batch 28): its coins against the stage's best. */
        val bonus: BonusOutcome? = null,
        /** A finished credits flight (batch 40): THE END, the credits, and what its coins paid. */
        val credits: CreditsOutcome? = null,
    ) : Screen()

    /**
     * The ending's wordless panels (batch 40, see [EndingRules]), showing panel [step]. A tap goes on;
     * SKIP (or back) goes straight to what comes after ([then]).
     */
    data class Ending(val step: Int = 0, val then: EndingRules.Then = EndingRules.Then.MAP) : Screen() {
        val panel get() = EndingRules.PANELS[step]
    }
    /** Settings, on [tab]; back goes to [from] (the title, or a paused stage). */
    data class Settings(val tab: String, val from: Screen) : Screen()
    /**
     * Missions, achievements and stats, on [tab] (one of [GoalsLayout.TABS]); back goes to the title.
     * [page]: the achievements tab's page ([GoalsLayout.ACHIEVEMENT_PAGES]); switching tabs starts at 0.
     */
    data class Goals(val tab: String, val page: Int = 0) : Screen()
    /**
     * The Full Flight panel: what the unlock opens, its local price, BUY / NOT NOW and RESTORE.
     * Only ever opened by passing the grown-up check (#32), which a locked card, Settings, REMIX
     * and the glimpse's ASK A GROWN-UP lead to; never by itself, never mid-run. Back (or NOT NOW)
     * goes to [back]; buying returns there too, now unlocked, or to the furthest playable world
     * when [back] is a map with nothing open yet. [page]: 1 on the second page, on a screen that needs more
     * than one ([PaywallLayout], #177); BUY is only on the last.
     */
    data class Paywall(val back: Screen, val page: Int = 0) : Screen()
    /**
     * A look at the first Full Flight world (#277, [Upsell]): shown once, after the first clear of
     * the World 2 boss. It waits for a tap: ASK A GROWN-UP opens the grown-up check (and past it the
     * Full Flight panel), anything else (a tap, SKIP or back) goes on to [then], the map. It never
     * opens the panel by itself (#32).
     */
    data class Glimpse(val then: Screen) : Screen()
    /**
     * The grown-up check ([com.jaypetez.byrdman.ui.ParentGate]): [question], with the number typed
     * so far ([entry]) on its keypad. It comes before any price (#32): every way into the [Paywall]
     * (a locked card, Settings' Full Flight row, REMIX, the glimpse) and the [Support] screen opens
     * it first, as do Settings' RESTORE PURCHASE, RESET PROGRESS and PRIVACY POLICY ([gateFor] says
     * which). The right answer does it (opens the panel, asks the store to restore, erases the
     * save, or asks the activity to open the policy in a browser); a wrong one, or back, returns
     * to [back], the screen it was opened from.
     */
    data class ParentGate(
        val back: Screen,
        val gateFor: com.jaypetez.byrdman.ui.ParentGate.For,
        val question: com.jaypetez.byrdman.ui.ParentGate.Question,
        val entry: String = "",
        /** Its page, where it takes two ([GrownUpPages], #177): why it is asked first, then the question and keypad. */
        val page: Int = 0,
    ) : Screen() {
        /** The check opens the Support screen, not the Full Flight one. */
        val supporter get() = gateFor == com.jaypetez.byrdman.ui.ParentGate.For.SUPPORTER
    }
    /**
     * The open-source licences ([Licences], #137), showing [page]: plain text, no links, so no
     * grown-up check. Opened from Settings' ABOUT tab or the credits flight's results; back
     * returns to [back].
     */
    data class Licences(val back: Screen, val page: Int = 0) : Screen()
    /**
     * "Support Byrdman": the only place the Supporter Pack is sold (real money, kept apart from the
     * coin shop). What it holds, its local price, and BUY / NOT NOW. Opened from Settings through the
     * grown-up check (#32), never mid-run; back goes to [back]. [page]: which page, on a screen that needs more
     * than one ([GrownUpPages], #177); BUY is only on the last.
     */
    data class Support(val back: Screen, val page: Int = 0) : Screen()
    /**
     * The shop, on [tab] (one of [ShopLayout.TABS]), looking at item [selected] of that tab; back goes to the title.
     * [page]: which page of a shelf with more items than fit (the Supporter Pack's added) shows.
     */
    data class Shop(val tab: String, val selected: String, val page: Int = 0) : Screen() {
        val kind get() = ShopKind.ofTab(tab) ?: ShopKind.SKIN
        val item get() = kind.item(selected) ?: kind.items.first()
    }

    /**
     * The shop's birds page (batch 32), looking at bird [selected]; back goes to the shop screen it
     * was opened [from] (its tab, item and page; null: the first shelf). Birds are bought with
     * earned coins only, and chosen here.
     */
    data class Birds(val selected: com.jaypetez.byrdman.core.Bird, val from: Shop? = null) : Screen()
}

/** One line on the settings screen: its [tab], what it shows, and what a tap changes. */
class SettingRow(
    val id: String,
    val tab: String,
    val label: (Settings) -> String,
    /** A line of information, not a control: drawn as a plain label that can't be tapped. */
    val info: Boolean = false,
    /** A value row (#225): what a tap on its left half does (a step down); null: the whole row is one toggle. */
    val down: ((Settings) -> Settings)? = null,
    val change: (Settings) -> Settings,
)

/** A rectangle on screen, in pixels. */
data class Button(
    val id: String, val left: Float, val top: Float, val right: Float, val bottom: Float,
    val enabled: Boolean = true,
    /** Text to show, when it isn't fixed by the id (settings show their value). */
    val label: String? = null,
    /** A stage card locked behind Full Flight: drawn with a lock and "ASK A GROWN-UP", and a tap opens the grown-up check (#32). */
    val fullFlight: Boolean = false,
    /** A settings value row (#225): its left half steps down ([STEP_DOWN] on the id), its right half up; drawn with < and >. */
    val stepper: Boolean = false,
    /** A line of information, not a control (#200): drawn as plain text, never in a button's shape. */
    val info: Boolean = false,
) {
    operator fun contains(p: Pair<Float, Float>) = p.first in left..right && p.second in top..bottom
}

/**
 * The menus as pure Kotlin: which buttons a screen has and where (for a given screen size), and
 * what tapping them does. The renderer draws [buttons]; touches go to [tap]. Tests drive it
 * without a phone.
 */
class Menu(
    private val content: Content,
    val progress: Progress,
    settings: Settings = Settings(),
    /**
     * A clock ticking in nanoseconds from any start, that new remix courses take their seeds from
     * ([remixSeeds]). The app passes the platform's (`System.nanoTime` on Android, #29).
     */
    private val nanoTime: () -> Long = MONOTONIC_NANOS,
    /** Today's date on the phone's calendar (tests pass their own). The daily and the bonus stages' daily pay read it. */
    private val clock: () -> LocalDate = Dates::today,
) {
    var screen: Screen = Screen.Title
        private set(value) {
            val was = field
            field = value
            // A new ending panel came up (#189): its tap guard, tap cue and auto-advance count from now.
            if (value is Screen.Ending && (was !is Screen.Ending || was.step != value.step)) endingPanelAt = ticks
            // The glimpse (#277) counts from when it came up.
            if (value is Screen.Glimpse && was !is Screen.Glimpse) glimpseAt = ticks
            // A new visit to the Full Flight screen plays its trailer from the start (#277).
            if (value is Screen.Paywall && was !is Screen.Paywall) {
                trailerAt = ticks
                trailerSkipped = false
            }
            // Leaving the paywall, the Support screen or the grown-up check: notes about that try
            // at buying (a wrong answer, a cancel) stay behind (issue #213).
            if (purchaseScreen(was) && !purchaseScreen(value)) leftPurchaseScreen()
            // The erase check's outcome ("Progress erased.") is said in Settings until it is left.
            if (value !is Screen.Settings && value !is Screen.ParentGate) {
                eraseNote = null
                // And the privacy link's (#138): a wrong answer, or no browser to open it in.
                linkNote = null
                // And a wrong answer to the check before Full Flight, Support or a restore (#32).
                rowNote = null
            }
            // A run starts with a Full Flight toast still waiting to be seen: it waits for the run's end.
            if (inRun(value) && !inRun(was)) {
                val waiting = progress.goals.toasts.filter { it in PURCHASE_TOASTS }
                if (waiting.isNotEmpty()) {
                    progress.goals.toasts.removeAll { it in PURCHASE_TOASTS }
                    heldNotices += waiting
                }
            }
            // A run is over (not a trip to Settings from its pause menu): the toasts held can show now.
            if (!inRun(value) && heldNotices.isNotEmpty()) {
                for (n in heldNotices) progress.goals.notice(n)
                heldNotices.clear()
            }
            // The resume countdown (#165) belongs to a run that is on and unpaused.
            if (value !is Screen.Playing || value.paused) resumeTicks = 0
        }

    /**
     * Ticks left of the countdown after a paused run is resumed (#165): the run stays still until it
     * reaches 0, so the player's thumb is ready. RESUME and back both start it; pausing ends it.
     */
    var resumeTicks = 0
        private set

    /** The countdown's number on screen (3, 2, 1), or 0 when none is running. */
    val resumeCountdown: Int get() = (resumeTicks + RESUME_STEP_TICKS - 1) / RESUME_STEP_TICKS

    /** A run is on, unpaused and past its resume countdown: the game takes ticks and touches. */
    val running: Boolean get() = (screen as? Screen.Playing)?.paused == false && resumeTicks == 0

    /**
     * A run is on: playing or paused, or Settings opened from its pause menu (back returns to it).
     * GameView asks the same question to keep the tutorial over a trip from the pause menu.
     */
    fun inRun(s: Screen): Boolean =
        s is Screen.Playing || s is Screen.Settings && s.from is Screen.Playing ||
            // A grown-up check opened from that Settings (erase, the privacy link): the same run, on hold.
            s is Screen.ParentGate && !s.gateFor.purchase && inRun(s.back) ||
            // The licences opened from that Settings (#137): the run is still on hold behind them.
            s is Screen.Licences && inRun(s.back)

    /** Full Flight toasts kept out of a run: never shown mid-run (purchase words stay out of play). */
    private val heldNotices = ArrayList<String>()

    /** A Full Flight toast: now, or after the run when one is on. */
    private fun purchaseNotice(text: String) {
        if (inRun(screen)) heldNotices += text else progress.goals.notice(text)
    }

    private fun purchaseScreen(s: Screen) = s is Screen.Paywall || s is Screen.Support || s is Screen.ParentGate && s.gateFor.purchase

    private fun leftPurchaseScreen() {
        hiddenNote = purchaseNote?.takeIf(OneTimeProduct::isTransient)
        hiddenSupporterNote = supporterNote?.takeIf(OneTimeProduct::isTransient)
    }

    /**
     * A wrong answer to the check before Full Flight, Support or a restore, opened from Settings
     * (#32): the row it was opened from and what that row says now, until Settings is left.
     * (Opened from anywhere else, a wrong answer is said in a toast: [GATE_WRONG].)
     */
    private var rowNote: Pair<String, String>? = null

    /** What Settings' row [id] says after a wrong answer to the check it opened, or null. */
    fun rowNote(id: String): String? = rowNote?.takeIf { it.first == id }?.second

    /** A transient Full Flight note from a purchase screen already left: hidden until the store says something new. */
    private var hiddenNote: String? = null
    private var hiddenSupporterNote: String? = null

    /**
     * The date of the daily being played: taken from [today] each time a daily run starts, so a
     * run that goes on past midnight still counts for the day it started on.
     */
    var dailyDate: LocalDate = clock()
        private set

    /** Today, as the phone says now. */
    fun today(): LocalDate = clock()

    /** The epoch day [eventNow] last worked its event out for (the renderer keys the Goals calendar on it, #169). */
    var eventDay = Long.MIN_VALUE
        private set
    private var eventToday: EventKey? = null

    /** The seasonal event on today, if any (its decorations and banner are for everyone). Worked out once a day. */
    fun eventNow(): EventKey? {
        val day = today().epochDay
        if (day != eventDay) {
            eventDay = day
            eventToday = Events.at(Dates.ofEpochDay(day))
        }
        return eventToday
    }

    init {
        // A run counts for the event on when it starts (the date is seen then, for the clock
        // rules), while event missions are open to this player (to everyone since #155).
        progress.goals.eventSource = { if (eventMissionsShown) eventNow()?.also { progress.events.observe(it) } else null }
        // Feather missions count only feathers in worlds that can be played now (Full Flight).
        progress.goals.worldOpen = { world -> !FullFlightRules.needsFullFlight(world) || fullFlight }
        // A locked world retires a mission only after a lapse the store confirmed (#267).
        progress.goals.closedKnown = { fullFlight || lapseConfirmed }
        // A save without a mission deal seed gets one from the phone's date, once (#156).
        progress.goals.seedDeal(today().epochDay)
    }

    /**
     * Event missions and hats are shown only to players they are open to: everyone, since events
     * became free (#155). Were [FullFlightRules.Feature.SEASONAL_EVENT] ever paid again, a player
     * without it would see the event's name and its decorations, and nothing locked or for sale
     * (the Families policy: no purchase prompts outside the Full Flight screen).
     */
    val eventMissionsShown: Boolean get() = Events.missionsOpen(fullFlight)

    /** The shop's shelves: the event shelf only where its hats can be earned, or some already are. */
    val shopTabs: List<String> get() =
        if (eventMissionsShown || progress.events.hats.isNotEmpty()) ShopLayout.TABS else ShopLayout.TABS - ShopKind.EVENT.tab

    // What the cached card lines were made for: compared field by field, so a frame allocates nothing.
    private var cardKey: EventKey? = null
    private var cardOpen = false
    private var cardDone = -1
    private var cardHat = false
    private var cardLines: List<String> = emptyList()

    /**
     * The title's event banner, line by line (worked out again only when what it shows changes).
     * For a free player only the event's name: no missions, rewards, locks or purchase words.
     */
    fun eventCardLines(key: EventKey): List<String> {
        val events = progress.events
        val open = eventMissionsShown
        val done = events.doneCount(key)
        val hasHat = events.hasHat(key.event.hat)
        if (key != cardKey || open != cardOpen || done != cardDone || hasHat != cardHat) {
            cardKey = key
            cardOpen = open
            cardDone = done
            cardHat = hasHat
            val title = key.event.title
            val hat = com.jaypetez.byrdman.art.Cosmetics.hat(key.event.hat)?.name ?: key.event.hat
            cardLines = if (open) {
                listOf(
                    key.event.card, Text["event_card_kind"], Text.format("event_card_missions", events.doneCount(key)),
                    // The hat (green once earned, the renderer's colour): its name alone fits the card at full size (#193).
                    hat, Text["event_card_tap"],
                )
            } else {
                listOf(key.event.card, Text["event_card_kind"], Text["event_card_on_now"], Text["event_card_all_worlds"])
            }
        }
        return cardLines
    }

    /**
     * The daily opens once the tutorial is done (it uses every move), and once open it stays open:
     * replaying the tutorial doesn't lock it again for a player with stars or a daily played.
     */
    val dailyUnlocked get() = settings.tutorialDone || progress.totalStars() > 0 || progress.daily.lastDay != DailyRecord.NONE

    /** A new daily game for [dailyDate], showing that day's best. */
    fun dailyGame(assist: com.jaypetez.byrdman.core.Assist = com.jaypetez.byrdman.core.Assist.NONE): com.jaypetez.byrdman.core.Game =
        com.jaypetez.byrdman.core.Game.daily(DailyRecord.seedFor(dailyDate), assist = assist)
            .also { it.best = progress.daily.bestOn(dailyDate.epochDay) }

    /**
     * Everything Full Flight opens is open (World 3 and up but 3-1, see [FullFlightRules]). The activity
     * sets it from the purchase ([setFullFlight]); a menu on its own (tests) starts with it open.
     */
    var fullFlight = true
        private set

    /** Where the purchase stands (for the paywall and Settings). */
    var purchase = Entitlement.NONE
        private set

    /** The unlock's local price from the store, or null (not known yet, or offline). */
    var price: String? = null
        private set

    /**
     * The store's last word ("Purchase cancelled. Nothing was charged."). The paywall shows it as
     * [paywallNote], Settings as part of [settingsNotes].
     */
    var purchaseNote: String? = null
        private set

    /**
     * The paywall's note line: the store's last word. A note about one try at buying (cancelled,
     * unavailable) is gone once the paywall is left (#213).
     */
    val paywallNote: String? get() = purchaseNote?.takeUnless { it == hiddenNote }

    /** The Support screen's note line, the same way as [paywallNote]. */
    val supportNote: String? get() = supporterNote?.takeUnless { it == hiddenSupporterNote }

    /** The first [setFullFlight] (the stored unlock, at launch) has come: later changes are news. */
    private var purchaseKnown = false

    /**
     * The store confirmed a lapse this session (#267): Full Flight was owned, and its own answer
     * ([setFullFlight]'s `checked`) now says it isn't. Only then does a locked world retire missions.
     * A restored or reinstalled owner's stored unlock reads "not owned" (`full_flight.xml` isn't
     * backed up), and a verified "not owned" on such a phone is not a lapse either: an empty answer
     * can be a store that hasn't caught up, so the missions stay dormant rather than lost.
     * A lapse confirmed in an earlier session counts too (#19): the product remembers it
     * ([setFullFlight]'s `lapsed`), so a verified "not owned" now retires what a save made before
     * that lapse still holds. A restored phone never has it (`full_flight.xml` isn't backed up).
     */
    private var lapseConfirmed = false

    /**
     * The glimpse has been shown after the last free world's boss (World 2's; it shows there only
     * once). Kept by the activity under the key `bossPaywallShown`, named when a paywall followed
     * World 1's boss (since #32 no paywall opens by itself: only the glimpse is left).
     */
    var bossPaywallShown = false

    /** Called when the after-boss glimpse shows, so the activity can remember it. */
    var onBossPaywallShown: () -> Unit = {}

    /** Leaving the results on screen shows the glimpse (set when a run's results arrive). */
    private var paywallAfterResults = false

    /**
     * The purchase changed: [unlocked] (owned, or a debug build's switch), its [state], [price] and
     * [note]. Once unlocked, an open paywall closes onto the screen it came from (or the furthest
     * playable world, see [afterPurchase]). A purchase arriving says thank you, and an unlock the
     * checks cleared says so, each as a toast where the player is, held until a run is over
     * (issues #196, #218); the first call (the stored unlock, at launch) is not news.
     *
     * [checked]: the store confirmed this state (the product's `verified`). Only a checked change
     * from owned to not owned (a lapse) lets a locked world retire missions (#267); the first call,
     * the stored unlock, never counts as checked.
     *
     * [lapsed]: the product remembers a lapse the store confirmed in an earlier session (the
     * product's `lapsed`, never backed up). With a checked "not owned" it is a confirmed lapse too
     * (#19): the progress save may be from before it, and no owned-to-not-owned change is seen again.
     */
    fun setFullFlight(
        unlocked: Boolean,
        state: Entitlement = purchase,
        price: String? = this.price,
        note: String? = purchaseNote,
        checked: Boolean = purchaseKnown,
        lapsed: Boolean = false,
    ) {
        val was = purchase
        val news = purchaseKnown
        purchaseKnown = true
        if (news && checked && was == Entitlement.OWNED && state == Entitlement.NONE) lapseConfirmed = true
        if (news && checked && lapsed && state == Entitlement.NONE) lapseConfirmed = true
        fullFlight = unlocked
        // Feathers behind a lapsed unlock can't be found: a feather mission needing them gives way.
        // Any other lock (the stored unlock at launch, offline, or a restored phone's verified
        // empty answer) retires nothing (#267).
        progress.goals.retireStuck()
        purchase = state
        this.price = price
        purchaseNote = note
        // A note hidden on leaving the paywall comes back only once the store says something else.
        if (note != hiddenNote) hiddenNote = null
        if (news && state == Entitlement.OWNED && was != Entitlement.OWNED) purchaseNotice(com.jaypetez.byrdman.billing.FullFlight.INFO.thanks)
        if (news && state == Entitlement.NONE && was == Entitlement.OWNED) purchaseNotice(LAPSED)
        val s = screen
        if (unlocked && s is Screen.Paywall) screen = afterPurchase(s.back)
        // The glimpse sells nothing to a player who has the worlds: it goes where it was going.
        if (unlocked && s is Screen.Glimpse) screen = afterPurchase(s.then)
        // Only the check before the Full Flight panel closes (nothing left to show past it): one for
        // the Support screen, a restore or anything else stays where it is.
        if (unlocked && s is Screen.ParentGate && s.gateFor == ParentGate.For.FULL_FLIGHT) screen = afterPurchase(s.back)
    }

    /**
     * Where an unlocked paywall goes (issue #196): back where it came from, unless that is a map
     * whose stages are all still locked by the worlds-in-order rule (a world bought from its locked
     * card before the world before it is beaten): then the furthest world that can be played.
     */
    private fun afterPurchase(back: Screen): Screen =
        if (back is Screen.WorldMap && stagesIn(back.world).none { progress.unlocked(it, content.stages) }) Screen.WorldMap(lastWorld()) else back

    /** The Supporter Pack is owned: its skins, hats and credits line are the player's (looks only). */
    val supporter get() = supporterState == Entitlement.OWNED

    /** Where the Supporter Pack's purchase stands (for the Support screen and Settings). */
    var supporterState = Entitlement.NONE
        private set

    /** The Supporter Pack's local price from the store, or null (not known yet, or offline). */
    var supporterPrice: String? = null
        private set

    /** The store's last word about the Supporter Pack, shown on the Support screen and in Settings. */
    var supporterNote: String? = null
        private set

    /**
     * The store's last words for Settings' data tab, one line each (never shrunk into one):
     * Full Flight's, then the Supporter Pack's only for a player who owns it or is paying for it, so
     * Settings never names the pack to anyone else. A line said by both ("Checking Google Play...")
     * shows once. A note about one try at buying (cancelled, unavailable) belongs to the purchase
     * screen it happened on, never here (issue #213); nor does a wrong answer to the grown-up check.
     */
    val settingsNotes: List<String> get() =
        listOfNotNull(
            purchaseNote?.takeUnless(OneTimeProduct::isTransient),
            supporterNote?.takeIf { supporterState != Entitlement.NONE }?.takeUnless(OneTimeProduct::isTransient),
        ).distinct()

    /**
     * The Supporter Pack is sold (its Settings row and Support screen are reachable). Off for 1.0
     * ([SupporterRules.ON_SALE], #132); tests of the dormant screen turn it on.
     */
    var supporterOnSale = SupporterRules.ON_SALE

    /**
     * The Supporter Pack changed: its [state], [price] and [note]. Owning it shows its items in the
     * shop and its line in the credits; nothing else changes (Full Flight, coins and play don't).
     */
    fun setSupporter(state: Entitlement, price: String? = supporterPrice, note: String? = supporterNote) {
        supporterState = state
        supporterPrice = price
        supporterNote = note
        if (note != hiddenSupporterNote) hiddenSupporterNote = null
        progress.wardrobe.supporter = state == Entitlement.OWNED
        val s = screen
        // A shop looking at an item the player no longer has (refunded): back to what is worn.
        if (s is Screen.Shop && !progress.wardrobe.shown(s.item)) screen = shopOn(s.tab)
    }

    /** Draws the grown-up check's questions, from the first one on (tests pass their own). */
    var gateRandom: kotlin.random.Random = kotlin.random.Random.Default

    /**
     * Which questions the check asks: [ParentGate.Questions.STANDARD], unless the iOS shell sets
     * [ParentGate.IOS_QUESTIONS] (the Kids Category review fallback, #32; standard until Apple asks).
     */
    var gateQuestions: ParentGate.Questions = ParentGate.Questions.STANDARD

    /** The last question asked, so the next try never gets the same one. */
    private var lastQuestion: ParentGate.Question? = null

    /**
     * The question asked and not answered yet (#263): leaving the check (BACK, the app going to the
     * background, or the app being killed: the activity keeps it, [onGateQuestion]) and opening it
     * again asks it again, so a child can't reroll until an easy one comes up. Any answer, right or
     * wrong, uses it up.
     */
    private var openQuestion: ParentGate.Question? = null
        set(value) {
            if (value != field) {
                field = value
                onGateQuestion(value)
            }
        }

    /** Called when [openQuestion] changes (null: answered), so the activity can keep it with the misses (#263). */
    var onGateQuestion: (ParentGate.Question?) -> Unit = {}

    /** Puts back the open question the activity kept (#263), so a killed and reopened app asks it again. */
    fun restoreGateQuestion(q: ParentGate.Question?) {
        openQuestion = q
        if (q != null) lastQuestion = q
    }

    /** Wrong answers to the grown-up check in a row (any check: buying or erasing). */
    var gateMisses = 0
        private set

    /** The menu tick the keypad wakes up on after [ParentGate.MISSES_BEFORE_WAIT] misses (0: not waiting). */
    private var gateWaitUntil = 0L

    /** The keypad is waiting after too many misses: its keys are greyed until then. */
    val gateWaiting get() = ticks < gateWaitUntil

    /**
     * Menu ticks so far: the view calls [tick] on every game-loop tick, menus or not. The confirms'
     * guard and the grown-up check's wait count these (no wall clock).
     */
    var ticks = 0L
        private set

    /** The menu tick the ending panel on show came up on (#189). */
    private var endingPanelAt = 0L

    /** The menu tick the glimpse on show came up on, and the one this visit to the paywall began on (#277). */
    private var glimpseAt = 0L
    private var trailerAt = 0L

    /** The trailer on this visit to the paywall was skipped with a tap (#277). */
    var trailerSkipped = false
        private set

    /** How long the glimpse has been up, in menu ticks (0 off it). */
    val glimpseTicks: Long get() = if (screen is Screen.Glimpse) ticks - glimpseAt else 0L

    /** How long this visit to the paywall has lasted, in menu ticks (0 off it): the trailer's clock. */
    val trailerTicks: Long get() = if (screen is Screen.Paywall) ticks - trailerAt else 0L

    /** The worlds the paywall's trailer passes (#277): every world that needs Full Flight, in order. */
    val trailerWorlds: List<Int> by lazy { worlds.filter(FullFlightRules::needsFullFlight) }

    /** The paywall's trailer is still running on this visit: its box takes a tap (to skip it). Motion is the renderer's call. */
    val trailerRunning: Boolean get() = screen is Screen.Paywall && Upsell.trailerPlaying(trailerTicks, trailerWorlds.size, trailerSkipped, reducedMotion = false)

    private val paywallPlans = PaywallLayout.Cache()

    /** How many pages the paywall had when its buttons were last laid out (#177). */
    @Volatile private var paywallPageCount = 1

    /** Back on the paywall: the page before, or off it from the first. Pages it no longer has (the price came, the window grew) don't count. */
    private fun paywallBack(s: Screen.Paywall): Screen {
        val page = minOf(s.page, paywallPageCount - 1)
        return if (page > 0) s.copy(page = page - 1) else s.back
    }

    private val checks = GrownUpPages.CheckCache()
    private val supports = GrownUpPages.SupportCache()

    /** How many pages the grown-up check and the Support screen had when their buttons were last laid out (#177). */
    @Volatile private var checkPageCount = 1
    @Volatile private var supportPageCount = 1

    /** Where the open grown-up check's words go on a [w] x [h] area (#177), menu text at [scale]. */
    internal fun checkPlan(s: Screen.ParentGate, w: Float, h: Float, scale: Float = settings.textSize.scale): GrownUpPages.Check =
        checks.get(w, h, scale, ParentGate.why(s.gateFor), s.question.text, gateWaiting)

    /** The Support screen's pages on a [w] x [h] area (#177), null for one; menu text at [scale]. */
    fun supportPages(w: Float, h: Float, scale: Float = settings.textSize.scale): List<List<PageLine>>? =
        supports.get(w, h, scale, SupporterRules.priceLine(supporterPrice), supporter)

    /** Back on the check: from the keypad's page to the one before, what was typed forgotten; else off it. */
    private fun checkBack(s: Screen.ParentGate): Screen =
        if (minOf(s.page, checkPageCount - 1) > 0) s.copy(entry = "", page = 0) else s.back

    /** Back on the Support screen, as [paywallBack]. */
    private fun supportBack(s: Screen.Support): Screen {
        val page = minOf(s.page, supportPageCount - 1)
        return if (page > 0) s.copy(page = page - 1) else s.back
    }

    private val paidWorldNames by lazy { trailerWorlds.map(::worldName) }

    /** Where the paywall's words go on a [w] x [h] area, on one page or more (#177), menu text at [scale]. */
    fun paywallPlan(w: Float, h: Float, scale: Float = settings.textSize.scale): PaywallPlan =
        paywallPlans.get(w, h, scale, paidWorldNames, FullFlightRules.priceLine(price))

    /** How long the ending panel on show has been up, in menu ticks (0 off the ending). */
    val endingPanelTicks: Long get() = if (screen is Screen.Ending) ticks - endingPanelAt else 0L

    /** One game-loop tick (or [n]) went by. */
    fun tick(n: Int = 1) {
        ticks += n
        // A story panel left alone goes on by itself (#189); the gold panel waits for a tap.
        val s = screen
        if (s is Screen.Ending && EndingRules.autoAdvances(s.step) && endingPanelTicks >= EndingRules.AUTO_TICKS) {
            screen = s.copy(step = s.step + 1)
        }
        if (resumeTicks > 0) resumeTicks = (resumeTicks - n).coerceAtLeast(0)
        if (gateWaitUntil != 0L && ticks >= gateWaitUntil) {
            gateWaitUntil = 0L
            gateMisses = 0
            onGateChanged(0, 0L)
        }
    }

    /** The keypad's wait left, in menu ticks (0: not waiting). */
    val gateWaitTicksLeft: Long get() = if (gateWaitUntil == 0L) 0L else (gateWaitUntil - ticks).coerceAtLeast(0L)

    /**
     * Called when the grown-up check's misses or wait change (#235), with the misses in a row and
     * the wait left in ticks: the activity keeps them, so closing and reopening the app doesn't
     * clear a lockout.
     */
    var onGateChanged: (misses: Int, waitTicks: Long) -> Unit = { _, _ -> }

    /**
     * Puts back the grown-up check's [misses] and the [waitTicks] left of its wait, as kept by the
     * activity (#235). The wait is never longer than [ParentGate.WAIT_TICKS]; a wait already over
     * starts the misses again from 0.
     */
    fun restoreGate(misses: Int, waitTicks: Long) {
        val wait = waitTicks.coerceIn(0L, ParentGate.WAIT_TICKS.toLong())
        if (wait > 0L) {
            gateWaitUntil = ticks + wait
            gateMisses = ParentGate.MISSES_BEFORE_WAIT
        } else {
            gateWaitUntil = 0L
            // Misses short of a wait still count; a wait that ran out while the app was closed clears them.
            gateMisses = if (misses in 0 until ParentGate.MISSES_BEFORE_WAIT) misses else 0
        }
    }

    /**
     * The grown-up check for [gateFor], opened from [back]: the question left unanswered last time
     * (any check's, #263), or else a new one.
     */
    private fun openGate(back: Screen, gateFor: ParentGate.For): Screen.ParentGate {
        rowNote = null
        val q = openQuestion ?: ParentGate.next(gateRandom, lastQuestion, gateQuestions).also {
            lastQuestion = it
            openQuestion = it
        }
        checkPageCount = 1 // until it is laid out
        return Screen.ParentGate(back, gateFor, q)
    }

    /**
     * Settings' line for the last grown-up check about erasing, shown on the RESET PROGRESS row until
     * Settings is left: [ERASED] after a real erase (#180), or [NOT_ERASED] after a wrong answer.
     */
    var eraseNote: String? = null
        private set

    /**
     * Settings' line for the privacy link (#138), shown on the PRIVACY POLICY row until Settings is
     * left: [NOT_OPENED] after a wrong answer, or [NO_BROWSER] when the phone had nothing to open it.
     */
    var linkNote: String? = null
        private set

    /** The grown-up check was passed for the privacy policy: the activity should open [PrivacyLink.URL]. */
    private var linkRequested: String? = null

    /** The link the grown-up check was just passed for, once (then null until it is passed again). */
    fun takeLinkRequest(): String? = linkRequested.also { linkRequested = null }

    /** The activity found nothing to open the link in: the PRIVACY POLICY row says so, with the address to type. */
    fun linkFailed() {
        if (screen is Screen.Settings) linkNote = NO_BROWSER
    }

    /**
     * Where the licences' text comes from (the activity reads the asset). It is read and paged only
     * when the licences are first wanted, not at every start: the text is hundreds of pages long.
     */
    var licenceSource: (() -> String)? = null
        set(value) {
            field = value
            pagesCache = null
        }

    private var pagesCache: List<List<String>>? = null

    /** The open-source licences' pages ([Licences.pages] of [licenceSource]'s text), made on first use (tests may set their own). */
    var licencePages: List<List<String>>
        get() = pagesCache ?: (licenceSource?.invoke()?.let(Licences::pages) ?: emptyList()).also { pagesCache = it }
        set(value) {
            pagesCache = value
        }

    /** The save was erased since the view last asked (true once): it saves and forgets ghosts. */
    private var erased = false

    /** True once after the grown-up check erased the progress (then false until it happens again). */
    fun takeErased(): Boolean = erased.also { erased = false }

    /**
     * Erases all progress, and starts the player over like a first launch: the tutorial runs again
     * and the map opens on Training (#201). Other settings (sound, controls, assists) are kept.
     */
    private fun eraseProgress() {
        progress.clear()
        settings = settings.copy(tutorialDone = false)
        erased = true
    }

    /** BUY was tapped on a panel reached through the grown-up check: the activity should open this product's purchase sheet. */
    private var buyRequested: String? = null

    /** The grown-up check was passed for RESTORE PURCHASE (#32): the activity should ask the store. */
    private var restoreRequested = false

    /** True once after the grown-up check is passed for Settings' RESTORE PURCHASE (then false until it is passed again). */
    fun takeRestoreRequest(): Boolean = restoreRequested.also { restoreRequested = false }

    /**
     * True once after BUY is tapped for [product] on its panel, which only the grown-up check opens
     * (#32); then false until it is tapped again. Full Flight unless another product id is given.
     */
    fun takeBuyRequest(product: String = com.jaypetez.byrdman.billing.FullFlight.PRODUCT_ID): Boolean =
        (buyRequested == product).also { if (it) buyRequested = null }

    /** Settings rows only a debug build shows (its "debug" tab): set by the activity. */
    var debugRows: List<SettingRow> = emptyList()

    /** Labels for settings rows that show something other than a setting (the debug rows), or null. */
    var rowLabel: (String) -> String? = { null }

    /** Whether the phone's ringer mode counts as silent right now (set by the activity from the audio player). */
    var phoneSilent: () -> Boolean = { false }

    /** QUIET ON SILENT is on and the phone is on silent or vibrate: the game makes no sound (#212). */
    val mutedByPhone get() = settings.quietOnSilent && phoneSilent()

    /**
     * The smallest touch target, in pixels (#147): [TouchTargets.MIN_DP] at the screen's density. Set
     * by the view; 0 (tests that don't set it): a tap counts only on a button itself.
     */
    @Volatile var minTouchPx = 0f

    /** Whether the phone removes animations (Accessibility > Remove animations; set by the activity, #208). */
    var phoneNoAnimations: () -> Boolean = { false }

    /** Motion is reduced: the player's REDUCED MOTION, or the phone's Remove animations (#208). */
    val motionReduced get() = settings.motionReduced(phoneNoAnimations())

    /** Remix: can be played now (see [RemixRules]: World 1 finished, and Full Flight). */
    val remixOpen get() = RemixRules.available(progress, content.stages, fullFlight)

    /** Remix is reachable (World 1 done) but needs Full Flight, which the player hasn't got. */
    val remixLocked get() = progress.endlessUnlocked(content.stages) && !FullFlightRules.open(FullFlightRules.Feature.REMIX, fullFlight)

    /** The worlds a new remix course draws from: every unlocked one with pieces. */
    fun remixWorlds(): List<Int> = RemixRules.worlds(progress, content.stages, content.remixPool.keys)

    /** Where each new remix course's seed comes from: the clock, mixed, so every play is new (tests set their own). */
    var remixSeeds: () -> Long = { Remix.seedFrom(nanoTime()) }

    /** A new remix course of [pieces], from every unlocked world. */
    private fun newRemix(pieces: Int) = Screen.Playing(Remix.STAGE_ID, remix = Remix.Course.of(remixSeeds(), pieces, remixWorlds()))

    /**
     * Practice: a flag can be dropped where the run is now (the bird stands on something). The
     * view keeps it up to date; when false, the pause menu's flag button is greyed.
     */
    var flagAllowed = true

    /** Practice: the flag is refused because the run would die at once from here (#268), not for mid-air. */
    var flagNotSafe = false

    /** The run on screen is over (GAME OVER, IRON RUN OVER): its pause menu has no RESUME (#183). Set by the view. */
    var runOver = false

    /**
     * The feather tier a run of stage [id] starting now looks for (batch 27), and the feathers of
     * it already found: none for Iron, practice, a stage without feathers, or a world locked
     * behind Full Flight.
     */
    fun featherRun(id: String, iron: Boolean = false, practice: Boolean = false): Pair<Int, Int> {
        if (iron || practice || com.jaypetez.byrdman.core.Bonus.isBonus(id) || !FullFlightRules.playable(id, fullFlight)) return 0 to 0
        val tier = progress.feathers.tierFor(id)
        return if (tier == 0) 0 to 0 else tier to progress.feathers.mask(id, tier)
    }

    /** World [world]'s bonus card is on its map (see [BonusRules.shown]). */
    fun bonusShown(world: Int): Boolean = BonusRules.shown(world, content, fullFlight)

    /** World [world]'s bonus stage can be played now (see [BonusRules.open]). */
    fun bonusOpen(world: Int): Boolean = BonusRules.open(world, content, progress, fullFlight)

    /** Whether [stage] shows a PRACTICE button on the map (see [PracticeRules]). */
    fun canPractice(stage: StageDef): Boolean =
        PracticeRules.available(stage, progress, content.stages, settings.tutorialDone, fullFlight)

    private fun canPractice(stageId: String): Boolean = content.stages.firstOrNull { it.id == stageId }?.let(::canPractice) == true

    private val startPointCache = HashMap<String, Int>()

    /** How many start points a practice run of [stageId] offers: its start, then each checkpoint. */
    fun startPoints(stageId: String): Int = startPointCache.getOrPut(stageId) {
        com.jaypetez.byrdman.core.Game.startPoints(content.levelFor(content.stage(stageId)))
    }

    /**
     * [game] reached its finish: [finished] with its result. A run the Goals count as void (progress
     * was reset during it) records and pays nothing, like a [demo] run.
     */
    fun finishedRun(game: com.jaypetez.byrdman.core.Game, demo: Boolean = false, practiceDeaths: Int = 0) {
        val r = game.result ?: return
        finished(r, demo || progress.goals.isVoid(game), practiceDeaths, game.course)
    }

    /**
     * A cold start after Android killed the app on a stage run on hold (#246): [game], played on
     * from it, is back on its pause menu, and the goals follow it as the run on screen (so a reset
     * from that menu voids it, #282, and its start isn't a new run, #283). False (the title stays)
     * when the stage can't be played now: Full Flight lapsed, or it is locked.
     */
    fun resumeHeldRun(game: com.jaypetez.byrdman.core.Game): Boolean {
        if (!resumeHeldRun(game.stageId)) return false
        progress.goals.follow(game)
        return true
    }

    /** Tests and the iOS app's frame-time runs (#33, TEST_HOOKS builds only): straight onto [stageId]'s run, past the menus and locks. */
    fun playForTest(stageId: String) {
        screen = Screen.Playing(stageId)
    }

    /** [resumeHeldRun]'s check and screen, by stage id: back on [stageId]'s pause menu, or false. */
    internal fun resumeHeldRun(stageId: String): Boolean {
        val stage = content.stages.firstOrNull { it.id == stageId } ?: return false
        if (!FullFlightRules.playable(stageId, fullFlight) || !progress.unlocked(stage, content.stages)) return false
        screen = Screen.Playing(stageId, paused = true)
        return true
    }

    /** The practice start screen's start-point buttons, left to right. */
    private fun practiceButtons(s: Screen.PracticeStart, w: Float, u: Float): List<Button> {
        val n = startPoints(s.stageId)
        val gap = 3 * u
        val bw = minOf(32 * u, (w - 8 * u - (n - 1) * gap) / n)
        val left = w / 2 - (n * bw + (n - 1) * gap) / 2
        val starts = List(n) { k ->
            val x = left + k * (bw + gap)
            Button("pstart:$k", x, 38 * u, x + bw, 52 * u, label = if (k == 0) Text["practice_start"] else Text.format("practice_checkpoint", k))
        }
        val iron = if (progress.ironUnlocked(s.stageId)) {
            listOf(Button("piron", w / 2 - 24 * u, 60 * u, w / 2 + 24 * u, 72 * u, label = Text.format("practice_iron", onOff(s.iron))))
        } else {
            emptyList()
        }
        return listOf(Button("back", 4 * u, 4 * u, 22 * u, 16 * u)) + starts + iron
    }

    var settings: Settings = settings
        private set

    /**
     * A tutorial prompt is waiting in the stage on screen: a "skip" button shows beside pause.
     * The view sets this (only while a prompt waits, never in demo mode); tapping skip is handled there.
     */
    var tutorialOn = false

    /** The remix length picked last (the remix screen opens on it). */
    var lastRemixPieces = Remix.LENGTHS.first()
        private set

    /**
     * BUY (or UPGRADE) was tapped once in the shop or on the birds page: a later tap on it spends the
     * coins, once [CONFIRM_TICKS] have gone by (#159), so a double tap only asks.
     */
    var confirmingBuy = false
        private set(value) {
            if (value && !field) buyAskedAt = ticks
            field = value
        }

    /** The menu tick the confirm was asked on. */
    private var buyAskedAt = 0L

    /** The confirming tap would spend now: asked, and [CONFIRM_TICKS] have gone by since. */
    val buyConfirmReady get() = confirmingBuy && ticks - buyAskedAt >= CONFIRM_TICKS

    /**
     * The shop's action button for the item looked at in [s]: its label and whether it can be
     * tapped. EQUIP for an owned item (EQUIPPED, greyed, when it is on), BUY with the price when
     * the wallet holds enough (then TAP AGAIN TO BUY), otherwise how many coins it needs, greyed.
     */
    fun shopAction(s: Screen.Shop): Pair<String, Boolean> {
        val item = s.item
        if (s.kind == ShopKind.POWER) return upgradeAction(Upgrade.of(item.id) ?: Upgrade.MAGNET)
        val wardrobe = progress.wardrobe
        return when {
            wardrobe.isEquipped(item) -> Words.WEARING to false
            wardrobe.owns(item) -> Words.WEAR to true
            // Event hats are earned by play, never bought.
            item.kind == ShopKind.EVENT -> Text["shop_event_reward"] to false
            // Supporter Pack items are never for coins (and only shown once owned).
            item.supporter -> Text["shop_supporter_pack"] to false
            // Feather hats: earned by finding a colour's feathers across a world (#168: named by colour).
            item.featherTier > 0 -> Words.featherTag(item.featherTier) to false
            // The gold Byrdman (batch 40): earned with the ending, never sold (and shown only once earned anyway).
            item.golden -> Text["shop_golden"] to false
            wardrobe.canBuy(item, progress.goals) -> (if (confirmingBuy) Text["shop_tap_again_buy"] else Text.format("shop_buy", item.price)) to true
            else -> Text.format("shop_need", item.price) to false
        }
    }

    /**
     * The birds page's action button for [b]: CHOSEN (greyed) for the one playing, CHOOSE for an
     * owned one, BUY with the price when the wallet holds it (then TAP AGAIN TO BUY), otherwise how
     * many coins it needs, greyed. Coins only: nothing here costs money.
     */
    fun birdAction(b: com.jaypetez.byrdman.core.Bird): Pair<String, Boolean> {
        val birds = progress.birds
        val price = Birds.card(b).price
        return when {
            birds.chosen == b -> Words.PLAYING to false
            birds.owns(b) -> Words.CHOOSE to true
            birds.canBuy(b, progress.goals) -> (if (confirmingBuy) Text["shop_tap_again_buy"] else Text.format("shop_buy", price)) to true
            else -> Text.format("shop_need", price) to false
        }
    }

    /** The bird stages, practice and Zen play (the core plays the standard one in ranked runs). */
    val chosenBird: com.jaypetez.byrdman.core.Bird get() = progress.birds.chosen

    /**
     * The shop's action button for power-up [u]: UPGRADE with the next level's price when the
     * wallet holds it (then TAP AGAIN TO UPGRADE), how many coins it needs (greyed) when not, and
     * MAX LEVEL (greyed) at the top. Coins only: nothing here costs money.
     */
    fun upgradeAction(u: Upgrade): Pair<String, Boolean> {
        val upgrades = progress.upgrades
        val price = upgrades.nextPrice(u) ?: return Text["shop_max_level"] to false
        return when {
            upgrades.canBuy(u, progress.goals) -> (if (confirmingBuy) Text["shop_tap_again_upgrade"] else Text.format("shop_upgrade", price)) to true
            else -> Text.format("shop_need", price) to false
        }
    }

    /** The settings tabs that have something on them, in order. */
    val settingTabs: List<String> get() = (TABS + DEBUG_TAB).filter { t -> (ROWS + debugRows).any { it.tab == t } }

    /** [tab]'s rows. The Support Byrdman row only while the Supporter Pack is on sale ([supporterOnSale]). */
    fun settingRows(tab: String): List<SettingRow> = (ROWS + debugRows).filter { it.tab == tab && (it.id != "support" || supporterOnSale) }

    /** Settings' Full Flight line opens the grown-up check (then the paywall): not bought yet, and not from a paused run. */
    private fun fullFlightRowOpens(s: Screen.Settings) = purchase == Entitlement.NONE && s.from !is Screen.Playing

    /** Settings' Support Byrdman row opens the grown-up check (then its screen): only while on sale, never from a paused run. */
    private fun supportRowOpens(s: Screen.Settings) = supporterOnSale && s.from !is Screen.Playing

    /** The shop's shelf for [kind]: Supporter Pack items only once owned. */
    fun shelf(kind: ShopKind): List<ShopItem> = progress.wardrobe.shelf(kind)

    val worlds: List<Int> get() = content.stages.map { Progress.worldOf(it.id) }.distinct().sorted()

    fun stagesIn(world: Int): List<StageDef> = content.stages.filter { Progress.worldOf(it.id) == world }

    /**
     * The last world's last stage (its boss): its first clear is the end of the game. Worked out
     * once (the content never changes under a menu).
     */
    val finalStage: String? by lazy { Progress.finalStageOf(content.stages) }

    /** The last world (its boss's), where the ENDING and CREDITS buttons are and the finale goes back to. */
    val finalWorld: Int get() = finalStage?.let(Progress::worldOf) ?: worlds.last()

    /**
     * The ending can be replayed and the credits flown (batch 40): the last boss is beaten, and he
     * can be played now (Full Flight). Shows the World 10 map's ENDING and CREDITS buttons.
     */
    val endingOpen: Boolean get() {
        val id = finalStage ?: return false
        return progress.finished(id) && FullFlightRules.playable(id, fullFlight) && content.credits != null
    }

    /** What follows the ending's panels: the credits flight, or the last world's map. */
    private fun after(then: EndingRules.Then): Screen =
        if (then == EndingRules.Then.CREDITS && endingOpen) Screen.Playing(com.jaypetez.byrdman.core.Credits.STAGE_ID) else Screen.WorldMap(finalWorld)

    /**
     * The map stage [stageId] belongs to. The credits flight has no world number in its id, so
     * [Progress.worldOf] would give 0 (Training): it belongs to the last world's map.
     */
    private fun mapFor(stageId: String): Screen.WorldMap =
        Screen.WorldMap(if (com.jaypetez.byrdman.core.Credits.isCredits(stageId)) finalWorld else Progress.worldOf(stageId))

    /** Where a results screen's CONTINUE (and back) goes when it leads into the finale, else null. */
    private fun finaleNext(s: Screen.Results): Screen? = when {
        s.finale -> Screen.Ending(then = EndingRules.Then.CREDITS)
        s.credits != null -> Screen.WorldMap(finalWorld)
        else -> null
    }

    /** A world's name as players see it: one table, [Words.WORLD_NAMES] (#152). */
    fun worldName(world: Int) = Words.worldName(world)

    /**
     * The screen's safe area (#135): insets in pixels for the display cutout and the system bars.
     * Set by the view whenever the window's insets change; none in tests unless they set one.
     */
    @Volatile var safe: SafeArea = SafeArea.NONE

    /**
     * The HUD's smallest size, in pixels per HUD unit (#195), from the screen's density: the view
     * sets it so the hearts are never physically tiny on a phone. 0: plain world scale.
     */
    @Volatile var hudMinUnit: Float = 0f

    /** The HUD's pixels per unit when the safe rectangle is [safeH] pixels high (the world's scale is the whole screen's). */
    fun hudUnit(safeH: Float): Float = HudLayout.unit(safeH + safe.top + safe.bottom, hudMinUnit)

    /**
     * The buttons on the current screen for a [w] x [h] pixel screen, in screen pixels: laid out in
     * the [safe] rectangle (see [layout]) and moved to where it sits.
     */
    fun buttons(w: Float, h: Float): List<Button> {
        val s = safe
        if (s.none) return layout(w, h)
        return layout(s.width(w), s.height(h)).map(s::toScreen)
    }

    /**
     * The buttons on the current screen for a [w] x [h] pixel area, from its top left corner. The
     * renderer draws menus in the safe rectangle with this; everything else uses [buttons].
     */
    fun layout(w: Float, h: Float): List<Button> {
        // A run's buttons are drawn every frame (#30: a frame allocates nothing): the same list while
        // nothing they depend on (the screen, the size, the tutorial) has changed.
        val now = screen
        if (now !is Screen.Playing || now.paused) return layoutNow(w, h)
        if (now != runLayoutScreen || w != runLayoutW || h != runLayoutH || tutorialOn != runLayoutTutorial) {
            runLayout = layoutNow(w, h)
            runLayoutScreen = now
            runLayoutW = w
            runLayoutH = h
            runLayoutTutorial = tutorialOn
        }
        return runLayout
    }

    private var runLayout: List<Button> = emptyList()
    private var runLayoutScreen: Screen? = null
    private var runLayoutW = Float.NaN
    private var runLayoutH = Float.NaN
    private var runLayoutTutorial = false

    private fun layoutNow(w: Float, h: Float): List<Button> {
        val u = h / 100f
        return when (val s = screen) {
            // PLAY, ENDLESS and ZEN narrow on near-square screens, clear of the side columns (#136).
            Screen.Title -> TitleLayout.buttons(w, h, progress.endlessUnlocked(content.stages)) + listOf(
                settingsButton(w, u),
                GoalsLayout.titleButton(u),
                ShopLayout.titleButton(w, u),
                DailyLayout.titleButton(u, dailyUnlocked),
                // Without Full Flight, a locked door (issue #220): "REMIX" with a lock, never "(locked)".
                // Once World 1 is done a tap opens the grown-up check (#32), never the paywall itself.
                RemixLayout.titleButton(w, u, progress.endlessUnlocked(content.stages)).let { b ->
                    if (!FullFlightRules.open(FullFlightRules.Feature.REMIX, fullFlight)) b.copy(fullFlight = true) else b
                },
            ) + listOfNotNull(if (eventNow() != null) eventCard(w, h) else null)
            // Without Full Flight (refunded while here): NEW COURSE and RACE BEST are greyed, never dead but lit.
            is Screen.RemixMenu -> RemixLayout.buttons(progress.remix.best(s.pieces) != null, settings.ghost, w, h, open = remixOpen)
            is Screen.Goals -> GoalsLayout.buttons(w, h, s.tab, s.page, reroll = progress.goals.canReroll(today().epochDay))
            is Screen.Shop -> {
                val (label, enabled) = shopAction(s)
                ShopLayout.buttons(s.tab, label, enabled, w, h, shopTabs, shelf(s.kind), s.page)
            }
            is Screen.Birds -> {
                val (label, enabled) = birdAction(s.selected)
                ShopLayout.birdButtons(Birds.CARDS.map { it.id }, label, enabled, w, h)
            }
            is Screen.PracticeStart -> practiceButtons(s, w, u)
            is Screen.WorldMap -> {
                val stages = stagesIn(s.world)
                // 20 units a card, narrower when a 4:3 screen has no room for five between the arrows: then
                // the cards stand [NARROW_CARD_GAP] apart, so the target time still fits between a card's
                // badges in the pixel font (#31; at 3 units apart it was cut to "1:…").
                val room = w - 2 * 16 * u
                val size = minOf(20 * u, (room - (stages.size - 1) * NARROW_CARD_GAP * u) / stages.size)
                // #76: where the floor is big for the screen (854 x 480), a card is wider than tall, so its target
                // time fits between its badges ([StageCard.leastWidth]); the rows under it stay where they were.
                val wide = maxOf(size, minOf(StageCard.leastWidth(u), (room - (stages.size - 1) * NARROW_CARD_GAP * u) / stages.size))
                val gap = if (size < 20 * u) NARROW_CARD_GAP * u else minOf(6 * u, (room - stages.size * wide) / maxOf(1, stages.size - 1))
                val total = stages.size * wide + (stages.size - 1) * gap
                // Issue #98: when any card in the world shows IRON, every PRACTICE sits on the
                // Iron layout's row, so the row never zig-zags between cards with and without Iron.
                val anyIron = stages.any { progress.ironUnlocked(it.id) && FullFlightRules.playable(it.id, fullFlight) }
                val practiceTop = 40 * u + size + if (anyIron) IRON_TO_PRACTICE * u else 3 * u
                val stageButtons = stages.flatMapIndexed { i, st ->
                    val x = w / 2 - total / 2 + i * (wide + gap)
                    // A world that needs Full Flight, without it: the card is locked (a tap opens the grown-up check, #32), no Iron.
                    val locked = !FullFlightRules.playable(st.id, fullFlight)
                    val iron = progress.ironUnlocked(st.id) && !locked
                    // Under a cleared stage: PRACTICE, on the world's one practice row ([practiceTop]).
                    listOfNotNull(
                        Button("stage:${st.id}", x, 40 * u, x + wide, 40 * u + size, locked || progress.unlocked(st, content.stages), fullFlight = locked),
                        // Under a 3-star stage: its Iron version (one heart, one life).
                        if (iron) Button("iron:${st.id}", x, 40 * u + size + 3 * u, x + wide, 40 * u + size + 11 * u, label = Text["button_iron"]) else null,
                        if (canPractice(st)) Button("practice:${st.id}", x, practiceTop, x + wide, practiceTop + 8 * u, label = Text["button_practice"]) else null,
                    )
                }
                val i = worlds.indexOf(s.world)
                // The world's secret bonus stage, under the cards: locked (a hint, nothing to tap) until its feathers are found.
                val bonus = if (bonusShown(s.world)) {
                    val box = BonusRules.box(w, h)
                    Button("bonus:${s.world}", box[0], box[1], box[2], box[3], enabled = bonusOpen(s.world))
                } else {
                    null
                }
                // The last world, once its boss is beaten (batch 40): replay the ending, fly the credits.
                val finale = if (s.world == finalWorld && endingOpen) EndingRules.mapButtons(w, u) else emptyList()
                stageButtons + finale + listOfNotNull(
                    bonus,
                    Button("back", 4 * u, 4 * u, 22 * u, 16 * u),
                    if (i > 0) Button("prevWorld", 4 * u, 44 * u, 14 * u, 56 * u) else null,
                    if (i < worlds.size - 1) Button("nextWorld", w - 14 * u, 44 * u, w - 4 * u, 56 * u) else null,
                )
            }
            is Screen.Playing ->
                if (s.paused && s.practice) {
                    // Practice: back to the flag, drop one here (the run as it is now, on the
                    // ground only), or forget it and go back to the chosen start.
                    val row = { i: Int -> 30 * u + i * 12 * u }
                    listOf(
                        Button("resume", w / 2 - 30 * u, row(0), w / 2 + 30 * u, row(0) + 10 * u),
                        Button("retry", w / 2 - 30 * u, row(1), w / 2 + 30 * u, row(1) + 10 * u, label = Text["button_back_to_flag"]),
                        Button(
                            "flag", w / 2 - 30 * u, row(2), w / 2 + 30 * u, row(2) + 10 * u, enabled = flagAllowed,
                            label = when {
                                flagAllowed -> Text["button_set_flag"]
                                flagNotSafe -> Text["button_flag_not_safe"]
                                else -> Text["button_flag_mid_air"]
                            },
                        ),
                        Button("toStart", w / 2 - 30 * u, row(3), w / 2 + 30 * u, row(3) + 10 * u, label = Text["button_back_to_start"]),
                        Button("quit", w / 2 - 30 * u, row(4), w / 2 + 30 * u, row(4) + 10 * u),
                        pauseSettingsButton(w, u),
                    )
                } else if (s.paused) {
                    // Full Flight gone during the run (a refund seen on resume): the run plays on,
                    // but RESTART can't start it again; QUIT goes back to the map (#32: no paywall).
                    val restartable = if (s.remix != null) {
                        !remixLocked
                    } else {
                        s.stageId == null || FullFlightRules.playable(s.stageId, fullFlight) && BonusRules.startable(s.stageId, content, progress, fullFlight)
                    }
                    listOfNotNull(
                        if (runOver) null else Button("resume", w / 2 - 30 * u, 36 * u, w / 2 + 30 * u, 50 * u),
                        Button("restart", w / 2 - 30 * u, 54 * u, w / 2 + 30 * u, 68 * u, enabled = restartable),
                        Button("quit", w / 2 - 30 * u, 72 * u, w / 2 + 30 * u, 86 * u),
                        pauseSettingsButton(w, u),
                    )
                } else {
                    listOfNotNull(
                        Button("pause", w / 2 - 6 * u, 2 * u, w / 2 + 6 * u, 13 * u),
                        // At the top beside pause, away from where a thumb taps to jump.
                        if (tutorialOn) Button("skip", w / 2 + 8 * u, 2 * u, w / 2 + 44 * u, 13 * u, label = Text["button_skip_tutorial"]) else null,
                        // Practice: straight back to the flag, one tap.
                        if (s.practice) Button("retry", w / 2 + 8 * u, 2 * u, w / 2 + 30 * u, 13 * u, label = Text["button_retry"]) else null,
                        // The PRACTICE label left of pause: not a control, but a tap on it is no jump either.
                        if (s.practice) Button("badge", w / 2 - 34 * u, 2 * u, w / 2 - 8 * u, 13 * u, enabled = false, label = Text["button_practice"]) else null,
                    )
                }
            is Screen.Paywall -> {
                val (label, enabled) = FullFlightRules.buyButton(price, purchase)
                val pages = paywallPlan(w, h).pages
                paywallPageCount = pages?.size ?: 1
                if (pages != null && s.page < pages.size - 1) {
                    // Not the last page (#177): no BUY yet. CONTINUE is where NOT NOW will be, so a second tap never buys.
                    listOf(
                        Button("back", 4 * u, 4 * u, 22 * u, 16 * u),
                        Button("notNow", w / 2 - 50 * u, 80 * u, w / 2 - 2 * u, 92 * u, label = Text["button_not_now"]),
                        Button(PAYWALL_NEXT, w / 2 + 2 * u, 80 * u, w / 2 + 50 * u, 92 * u, label = Text["button_continue"]),
                        Button("restore", w - 34 * u, 4 * u, w - 4 * u, 16 * u, label = FullFlightRules.RESTORE_LABEL),
                    )
                } else listOf(
                    Button("back", 4 * u, 4 * u, 22 * u, 16 * u),
                    // Buying and saying no are the same size, side by side: no pressure.
                    Button("buy", w / 2 - 50 * u, 80 * u, w / 2 - 2 * u, 92 * u, enabled, label = label),
                    Button("notNow", w / 2 + 2 * u, 80 * u, w / 2 + 50 * u, 92 * u, label = Text["button_not_now"]),
                    // Already bought (another phone, a reinstall, a lapsed unlock): the same check as Settings' RESTORE PURCHASE (#218).
                    Button("restore", w - 34 * u, 4 * u, w - 4 * u, 16 * u, label = FullFlightRules.RESTORE_LABEL),
                ) + listOfNotNull(
                    // The trailer's box (#277), while it runs: a tap skips it. Last, so it never takes a button's tap.
                    if (trailerRunning && pages == null) Upsell.trailerBox(w, u) else null,
                )
            }
            is Screen.Support -> {
                val (label, enabled) = SupporterRules.buyButton(supporterPrice, supporterState)
                val pages = supportPages(w, h)?.size ?: 1
                supportPageCount = pages
                if (s.page < pages - 1) {
                    // Not the last page (#177): no BUY yet. CONTINUE is where NOT NOW will be, so a second tap never buys.
                    listOf(
                        Button("back", 4 * u, 4 * u, 22 * u, 16 * u),
                        Button("notNow", w / 2 - 50 * u, 82 * u, w / 2 - 2 * u, 94 * u, label = Text["button_not_now"]),
                        Button(SUPPORT_NEXT, w / 2 + 2 * u, 82 * u, w / 2 + 50 * u, 94 * u, label = Text["button_continue"]),
                    )
                } else listOf(
                    Button("back", 4 * u, 4 * u, 22 * u, 16 * u),
                    // Buying and saying no are the same size, side by side: no pressure.
                    Button("supportBuy", w / 2 - 50 * u, 82 * u, w / 2 - 2 * u, 94 * u, enabled, label = label),
                    Button("notNow", w / 2 + 2 * u, 82 * u, w / 2 + 50 * u, 94 * u, label = Text["button_not_now"]),
                )
            }
            is Screen.ParentGate -> {
                // A keypad: 1 to 5 and DEL, then 6 to 0 and OK, the same size; back is the way out.
                // Greyed while it waits after too many misses. No timer while answering.
                val open = !gateWaiting
                val keys = listOf("1", "2", "3", "4", "5", ParentGate.DEL, "6", "7", "8", "9", "0", ParentGate.OK)
                val back = Button("back", 4 * u, 4 * u, 22 * u, 16 * u)
                val pages = checkPlan(s, w, h).pages?.size ?: 1
                checkPageCount = pages
                // Page one of two (#177): why it is asked. CONTINUE is under where the keypad will be, so a second tap types nothing.
                if (s.page < pages - 1) {
                    listOf(back, Button(CHECK_NEXT, w / 2 - 24 * u, 82 * u, w / 2 + 24 * u, 94 * u, label = Text["button_continue"]))
                } else listOf(back) + keys.mapIndexed { i, k ->
                    val x = w / 2 - 50 * u + (i % 6) * (GATE_KEY + GATE_GAP) * u
                    val y = GATE_KEYS_TOP * u + (i / 6) * (GATE_KEY_H + GATE_GAP) * u
                    val enabled = open && (k != ParentGate.OK || s.entry.isNotEmpty())
                    val label = when (k) {
                        ParentGate.DEL -> Text["gate_del"]
                        ParentGate.OK -> Text["gate_ok"]
                        else -> k
                    }
                    Button(ParentGate.id(k), x, y, x + GATE_KEY * u, y + GATE_KEY_H * u, enabled, label = label)
                }
            }
            // The results that lead into the ending (batch 40) have CONTINUE only, centred: AGAIN would skip it.
            is Screen.Results -> if (s.finale) {
                listOf(Button("continue", w / 2 - 20 * u, 72 * u, w / 2 + 20 * u, 86 * u))
            } else {
                // The credits flight's results (#76): over its credits line, which takes three lines on the smallest screens.
                val foot = if (s.credits != null) EndingRules.creditsButtonsBottom(u) else 86 * u
                listOf(
                    Button(
                        "again", w / 2 - 44 * u, foot - 14 * u, w / 2 - 4 * u, foot,
                        label = if (s.practice != null || s.remix != null) Text["button_retry"] else if (s.credits != null) Text["button_fly_again"] else null,
                    ),
                    Button("continue", w / 2 + 4 * u, foot - 14 * u, w / 2 + 44 * u, foot),
                ) + listOfNotNull(
                    // The credits flight's results (#137): the open-source licences, top right (as the paywall's RESTORE).
                    if (s.credits != null) Button(LICENCES, w - 34 * u, 4 * u, w - 4 * u, 16 * u, label = Text["button_licences"]) else null,
                )
            }
            is Screen.Licences -> {
                // Back ten, back one, the page number between, on one, on ten; greyed at the ends.
                val last = maxOf(0, licencePages.size - 1)
                val top = LICENCE_BUTTONS_TOP * u
                val bottom = top + 10 * u
                listOf(
                    Button("back", 4 * u, 4 * u, 22 * u, 16 * u),
                    Button(Licences.FAR_PREV, w / 2 - 52 * u, top, w / 2 - 36 * u, bottom, s.page > 0, label = "<<"),
                    Button(Licences.PREV, w / 2 - 34 * u, top, w / 2 - 16 * u, bottom, s.page > 0, label = "<"),
                    Button(Licences.NEXT, w / 2 + 16 * u, top, w / 2 + 34 * u, bottom, s.page < last, label = ">"),
                    Button(Licences.FAR_NEXT, w / 2 + 36 * u, top, w / 2 + 52 * u, bottom, s.page < last, label = ">>"),
                )
            }
            // SKIP first, so a tap on it isn't taken as the next panel.
            is Screen.Ending -> listOf(EndingRules.skipButton(w, u), EndingRules.nextButton(w, h))
            // The glimpse (#277): SKIP and ASK A GROWN-UP (#32) first, then the whole screen (a tap anywhere goes on too).
            is Screen.Glimpse -> listOf(Upsell.skipButton(w, u), Upsell.askButton(w, u), Upsell.nextButton(w, h))
            is Screen.Settings -> {
                val tabs = settingTabs
                val tabGap = 3 * u
                val tabW = minOf(34 * u, (w - 8 * u - (tabs.size - 1) * tabGap) / tabs.size)
                val tabsLeft = w / 2 - (tabs.size * tabW + (tabs.size - 1) * tabGap) / 2
                val tabButtons = tabs.mapIndexed { i, t ->
                    val x = tabsLeft + i * (tabW + tabGap)
                    Button("tab:$t", x, 20 * u, x + tabW, 30 * u, label = Words.settingsTab(t))
                }
                val rows = settingRows(s.tab).mapIndexed { i, r ->
                    // Rows 12 units apart from 33: five fit above the notes the data tab draws at the bottom.
                    val top = ROWS_TOP * u + i * ROW_PITCH * u
                    val label = when {
                        r.id == "reset" && eraseNote != null -> eraseNote
                        r.id == "privacy" && linkNote != null -> linkNote
                        // A wrong answer to the check this row opened (#32).
                        rowNote(r.id) != null -> rowNote(r.id)
                        r.id == "fullFlight" -> FullFlightRules.settingsLine(purchase, fullFlight)
                        r.id == "support" -> SupporterRules.settingsLine(supporterState)
                        // Opened from a paused run (#192): the run on hold keeps its hearts; say when they come.
                        r.id == "extraHearts" && s.from is Screen.Playing -> r.label(settings) + NEXT_RUN
                        // The phone's silent mode is quieting the game (#212): say so where the player looks.
                        (r.id == "music" && settings.music || r.id == "sfx" && settings.sfx) && mutedByPhone -> r.label(settings) + MUTED_BY_PHONE
                        // The phone removes animations (#208): motion is reduced whatever the switch says; say why.
                        r.id == "reducedMotion" && !settings.reducedMotion && phoneNoAnimations() -> MOTION_BY_PHONE
                        // The tutorial is on for the next Training run (#153): a tap goes there, except from a paused run.
                        r.id == "replayTutorial" && !settings.tutorialDone -> if (s.from is Screen.Playing) TUTORIAL_ON_LATER else TUTORIAL_ON
                        else -> rowLabel(r.id) ?: r.label(settings)
                    }
                    val enabled = when (r.id) {
                        "fullFlight" -> fullFlightRowOpens(s)
                        "support" -> supportRowOpens(s)
                        else -> !r.info
                    }
                    Button("set:${r.id}", w / 2 - 50 * u, top, w / 2 + 50 * u, top + 10 * u, enabled = enabled, label = label, stepper = r.down != null, info = r.info)
                }
                listOf(Button("back", 4 * u, 4 * u, 22 * u, 16 * u)) + tabButtons + rows
            }
        }
    }

    private fun settingsButton(w: Float, u: Float) = Button("settings", w - 30 * u, 4 * u, w - 4 * u, 16 * u)

    /**
     * Issue #95: the pause menu's SETTINGS, at the right, level with QUIT. The HUD stays visible
     * behind the pause dim, and its right column (stage label, big-coin slots, feather count) fills
     * the top right corner where the title's SETTINGS sits ([HudLayout] keeps the two apart). Above
     * the 88 line, so a toast of any width still fits under the buttons there.
     */
    private fun pauseSettingsButton(w: Float, u: Float) = Button("settings", w - 30 * u, 72 * u, w - 4 * u, 86 * u)

    /** A tap at ([x], [y]) on a [w] x [h] screen. Returns the id of the button it hit, if any. */
    fun tap(x: Float, y: Float, w: Float, h: Float): String? {
        val all = buttons(w, h)
        // A tap on a button goes to it; one just beside a small button, within its 48 dp touch
        // target (#147), goes to the nearest, unless it is on a greyed button (that one says how to open it).
        val b = all.firstOrNull { it.enabled && (x to y) in it }
            ?: TouchTargets.nearest(all, x, y, minTouchPx).takeIf { all.none { o -> !o.enabled && !o.info && (x to y) in o } }
        // A tap anywhere else (empty space, a label, a greyed button) forgets a half-done BUY:
        // only a second tap on the same button confirms.
        if (b?.id != "shopAction" && b?.id != "birdAction") confirmingBuy = false
        if (b == null) {
            // A greyed mode or stage says how to open it (issue #230), once per tap, never stacked.
            val locked = buttons(w, h).firstOrNull { !it.enabled && (x to y) in it } ?: return null
            val hint = lockedHint(locked.id) ?: return null
            queueHint(hint)
            return HINT + locked.id
        }
        // A value row's left half steps down, its right half (and the middle) up (#225).
        val id = if (b.stepper && x < (b.left + b.right) / 2) b.id + STEP_DOWN else b.id
        press(id)
        return id
    }

    /** The hints [queueHint] has queued: told apart from earned toasts (coins, missions, badges). */
    private val hintsGiven = HashSet<String>()

    /**
     * Queues [hint] as a toast, keeping at most one hint waiting: a newer hint replaces a waiting
     * older one (the one on screen plays out), one already queued isn't added again, and a hint
     * never pushes an earned toast out of a full queue. So tapping several greyed buttons in turn
     * leaves no backlog of stale hints to play over the next screen or run.
     */
    private fun queueHint(hint: String) {
        val toasts = progress.goals.toasts
        if (hint in toasts) return
        for (i in toasts.indices.reversed()) if (i > 0 && toasts[i] in hintsGiven) toasts.removeAt(i)
        if (toasts.size >= Goals.MAX_TOASTS) return
        hintsGiven += hint
        progress.goals.notice(hint)
    }

    /**
     * What a tap on greyed button [id] says (issue #230): how to open it, or null for a button that
     * says nothing (a label, a greyed BUY). Endless, Zen and Remix open with World 1's boss
     * ([Progress.endlessUnlocked]); the daily with the tutorial; a stage with the one before it.
     */
    fun lockedHint(id: String): String? = when {
        id == "endless" || id == "zen" -> Text.format("hint_endless_zen", worldName(1))
        // Without Full Flight the button already wears its FULL FLIGHT tag: the hint names only the step play takes.
        id == "remix" -> if (FullFlightRules.open(FullFlightRules.Feature.REMIX, fullFlight)) Text.format("hint_remix", worldName(1)) else Text.format("hint_remix_locked", worldName(1))
        id == "daily" -> Text["hint_daily"]
        id.startsWith("stage:") -> content.stages.firstOrNull { it.id == id.removePrefix("stage:") }?.let { st ->
            val world = Progress.worldOf(st.id)
            val inWorld = content.stages.filter { Progress.worldOf(it.id) == world }
            val i = inWorld.indexOf(st)
            val before = if (i > 0) inWorld[i - 1].id else content.stages.lastOrNull { Progress.worldOf(it.id) in 1 until world }?.id
            before?.let { Text.format("hint_stage", it) }
        }
        else -> null
    }

    /** What a button does. */
    fun press(id: String) {
        val s = screen
        // The confirming tap spends only once the guard has gone by (#159); before that it does nothing.
        val buying = buyConfirmReady
        if (id != "shopAction" && id != "birdAction") confirmingBuy = false
        val leavingResults = s is Screen.Results
        val gated = if (s is Screen.Playing) null else gatedStage(id, s)
        screen = when {
            // The paywall: buying happens in the store (the activity); back and NOT NOW leave.
            s is Screen.Paywall -> when {
                // Back from a later page (#177) is the one before.
                id == "back" -> paywallBack(s)
                id == "notNow" -> s.back
                id == PAYWALL_NEXT -> s.copy(page = s.page + 1)
                // The grown-up check came before this panel (#32): BUY opens the store's own sheet
                // (Google Play's sign-in and Family Link approval still apply there).
                id == "buy" && FullFlightRules.buyButton(price, purchase).second -> {
                    buyRequested = com.jaypetez.byrdman.billing.FullFlight.PRODUCT_ID
                    // A new try: whatever it ends in is news, even the same words as last time.
                    hiddenNote = null
                    s
                }
                // RESTORE: the activity asks the store (as Settings' RESTORE PURCHASE); the paywall stays.
                id == "restore" -> s
                // A tap on the trailer skips it (#277): the still strip shows instead.
                id == TRAILER -> {
                    trailerSkipped = true
                    s
                }
                else -> s
            }
            // The glimpse (#277): ASK A GROWN-UP opens the check (#32); any other tap goes on to the map.
            s is Screen.Glimpse -> if (id == GLIMPSE_ASK) openGate(s.then, ParentGate.For.FULL_FLIGHT) else s.then
            // Support Byrdman: the Supporter Pack is bought here and nowhere else.
            s is Screen.Support -> when {
                // Back from a later page (#177) is the one before.
                id == "back" -> supportBack(s)
                id == "notNow" -> s.back
                id == SUPPORT_NEXT -> s.copy(page = s.page + 1)
                id == "supportBuy" && SupporterRules.buyButton(supporterPrice, supporterState).second -> {
                    buyRequested = com.jaypetez.byrdman.billing.SupporterPack.PRODUCT_ID
                    hiddenSupporterNote = null
                    s
                }
                else -> s
            }
            s is Screen.ParentGate -> when {
                id == "back" -> checkBack(s)
                id == CHECK_NEXT -> s.copy(page = s.page + 1)
                // Its first page of two (#177) has no keypad: nothing can be typed there.
                s.page < checkPageCount - 1 -> s
                // Waiting after too many misses: the keys are greyed, and a press that gets here anyway does nothing.
                gateWaiting -> s
                id == ParentGate.id(ParentGate.OK) && s.entry.isNotEmpty() -> answerGate(s)
                id.startsWith("gate:") && id != ParentGate.id(ParentGate.OK) -> s.copy(entry = ParentGate.type(s.entry, id.removePrefix("gate:")))
                else -> s
            }
            // The open-source licences (#137): turn the pages, or go back where they were opened from.
            s is Screen.Licences -> when (id) {
                "back" -> s.back
                else -> Licences.turn(id, s.page, licencePages.size)?.let { s.copy(page = it) } ?: s
            }
            id == LICENCES && s is Screen.Results && s.credits != null -> Screen.Licences(s)
            // The ending's panels (batch 40): a tap goes on, SKIP goes past them all.
            s is Screen.Ending -> when (id) {
                // A tap in a panel's first second is a tap still coming from the fight: it doesn't count (#189).
                ENDING_NEXT -> when {
                    endingPanelTicks < EndingRules.TAP_GUARD_TICKS -> s
                    s.step + 1 < EndingRules.PANELS.size -> s.copy(step = s.step + 1)
                    else -> after(s.then)
                }
                ENDING_SKIP -> after(s.then)
                else -> s
            }
            // The last world's map, once its boss is beaten: replay the ending, or fly the credits again.
            id == MAP_ENDING && s is Screen.WorldMap && s.world == finalWorld && endingOpen ->
                Screen.Ending()
            id == MAP_CREDITS && s is Screen.WorldMap && s.world == finalWorld && endingOpen -> Screen.Playing(com.jaypetez.byrdman.core.Credits.STAGE_ID)
            // The last boss's first results lead into the ending; the credits' results back to the map.
            id == "continue" && s is Screen.Results && finaleNext(s) != null -> finaleNext(s)!!
            // The credits flight (no world number of its own) goes back to the last world's map.
            id == "quit" && s is Screen.Playing && com.jaypetez.byrdman.core.Credits.isCredits(s.stageId) -> Screen.WorldMap(finalWorld)
            // Full Flight gates: a locked card (stage, Iron, practice) opens the grown-up check, and
            // only past it the paywall (#32). Never mid-run: from a run nothing leads to it.
            gated != null -> openGate(if (s is Screen.WorldMap) s else mapFor(gated), ParentGate.For.FULL_FLIGHT)
            id == "set:fullFlight" && s is Screen.Settings -> if (fullFlightRowOpens(s)) openGate(s, ParentGate.For.FULL_FLIGHT) else s
            id == "set:support" && s is Screen.Settings -> if (supportRowOpens(s)) openGate(s, ParentGate.For.SUPPORTER) else s
            // RESTORE PURCHASE asks a grown-up too (#32); the activity asks the store once it is passed.
            id == "set:restore" && s is Screen.Settings -> openGate(s, ParentGate.For.RESTORE)
            // A locked stage (Full Flight gone mid-run): no restart; quitting goes back to its map (never the paywall, #32).
            id == "restart" && s is Screen.Playing && s.stageId != null && !FullFlightRules.playable(s.stageId, fullFlight) -> s
            id == "quit" && s is Screen.Playing && s.stageId != null && !s.daily && !com.jaypetez.byrdman.core.Bonus.isBonus(s.stageId) &&
                !FullFlightRules.playable(s.stageId, fullFlight) ->
                mapFor(s.stageId)
            // The last free world's boss's results (World 2's), left for the first time without Full Flight: the glimpse, once.
            id == "continue" && s is Screen.Results && paywallAfterResults -> bossPaywall(s)
            id == "shop" && s == Screen.Title -> shopOn(ShopLayout.TABS.first())
            id.startsWith("shop:") && s is Screen.Shop && id.removePrefix("shop:") in shopTabs -> shopOn(id.removePrefix("shop:"))
            id.startsWith("item:") && s is Screen.Shop ->
                s.kind.item(id.removePrefix("item:"))?.takeIf { progress.wardrobe.shown(it) }?.let { s.copy(selected = it.id, page = pageOf(s.kind, it.id)) } ?: s
            // The next page, looking at its first item (#176): the preview and BUY never stay on a card that is off screen.
            id == "shopPage" && s is Screen.Shop -> {
                val shelf = shelf(s.kind)
                val page = (s.page + 1) % ShopLayout.pages(shelf.size)
                s.copy(page = page, selected = shelf.getOrNull(page * ShopLayout.PAGE)?.id ?: s.selected)
            }
            id == "shopAction" && s is Screen.Shop && s.kind == ShopKind.POWER -> {
                val u = Upgrade.of(s.item.id)
                when {
                    u == null -> Unit
                    // The first tap on UPGRADE only asks; a later one spends, once CONFIRM_TICKS have gone by (#159).
                    !buying -> confirmingBuy = progress.upgrades.canBuy(u, progress.goals)
                    else -> {
                        progress.upgrades.buy(u, progress.goals)
                        confirmingBuy = false
                    }
                }
                s
            }
            id == "shopAction" && s is Screen.Shop -> {
                val item = s.item
                val wardrobe = progress.wardrobe
                when {
                    wardrobe.owns(item) -> wardrobe.equip(item)
                    // The first tap on BUY only asks; a later one spends, once CONFIRM_TICKS have gone by (#159).
                    !buying -> confirmingBuy = wardrobe.canBuy(item, progress.goals)
                    else -> {
                        wardrobe.buy(item, progress.goals)
                        confirmingBuy = false
                    }
                }
                s
            }
            // The birds page: opened from the shop's header, back to the shelf it was opened from.
            id == "birds" && s is Screen.Shop -> Screen.Birds(progress.birds.chosen, s)
            id == "back" && s is Screen.Birds -> shopBack(s)
            id.startsWith("bird:") && s is Screen.Birds -> com.jaypetez.byrdman.core.Bird.of(id.removePrefix("bird:"))?.let { s.copy(selected = it) } ?: s
            id == "birdAction" && s is Screen.Birds -> {
                val birds = progress.birds
                when {
                    birds.owns(s.selected) -> birds.choose(s.selected)
                    // The first tap on BUY only asks; a later one spends, once CONFIRM_TICKS have gone by (#159).
                    !buying -> confirmingBuy = birds.canBuy(s.selected, progress.goals)
                    else -> {
                        birds.buy(s.selected, progress.goals)
                        confirmingBuy = false
                    }
                }
                s
            }
            id == "settings" && (s == Screen.Title || s is Screen.Playing && s.paused) -> Screen.Settings(settingTabs.first(), s)
            id == "back" && s is Screen.Settings -> s.from
            id.startsWith("tab:") && s is Screen.Settings -> s.copy(tab = id.removePrefix("tab:"))
            // Erasing everything asks a grown-up first, on its own screen (#180): a double tap can't do it.
            id == "set:reset" && s is Screen.Settings -> {
                eraseNote = null
                openGate(s, ParentGate.For.ERASE)
            }
            // ABOUT (#137, #138): the licences page (text only, no check), and the privacy policy,
            // a link out of the game, so a grown-up opens it.
            id == "set:licences" && s is Screen.Settings -> Screen.Licences(s)
            // The tutorial already on for next time (#153): the row takes the player to Training, where it waits.
            id == "set:replayTutorial" && s is Screen.Settings && !settings.tutorialDone && s.from !is Screen.Playing && 0 in worlds -> Screen.WorldMap(0)
            id == "set:privacy" && s is Screen.Settings -> {
                linkNote = null
                openGate(s, ParentGate.For.PRIVACY)
            }
            id.startsWith("set:") && s is Screen.Settings -> {
                val down = id.endsWith(STEP_DOWN)
                val rowId = id.removeSuffix(STEP_DOWN)
                val row = ROWS.firstOrNull { "set:${it.id}" == rowId }
                if (row != null) settings = if (down) row.down?.invoke(settings) ?: settings else row.change(settings)
                s
            }
            id.startsWith("practice:") && s is Screen.WorldMap && canPractice(id.removePrefix("practice:")) ->
                Screen.PracticeStart(id.removePrefix("practice:"))
            id == "back" && s is Screen.PracticeStart -> Screen.WorldMap(Progress.worldOf(s.stageId))
            id == "piron" && s is Screen.PracticeStart && progress.ironUnlocked(s.stageId) -> s.copy(iron = !s.iron)
            id.startsWith("pstart:") && s is Screen.PracticeStart -> {
                val k = id.removePrefix("pstart:").toIntOrNull()
                if (k != null && k in 0 until startPoints(s.stageId)) Screen.Playing(s.stageId, iron = s.iron, practice = true, start = k) else s
            }
            (id == "retry" || id == "flag" || id == "toStart") && s is Screen.Playing && s.practice -> s.copy(paused = false)
            id == "again" && s is Screen.Results && s.practice != null -> s.practice.copy(paused = false)
            // Remix: the screen, its length, a new course or the best one again, and the ghost setting.
            // Without Full Flight REMIX opens the grown-up check (#32), and only past it the paywall.
            id == "remix" && s == Screen.Title && remixLocked -> openGate(s, ParentGate.For.FULL_FLIGHT)
            // Full Flight gone while on a remix screen: no new remix run; RETRY asks a grown-up, as REMIX does.
            id == "again" && s is Screen.Results && s.remix != null && remixLocked -> openGate(Screen.Title, ParentGate.For.FULL_FLIGHT)
            // Leaving a remix (its results, or quitting it) without Full Flight: the title, not a remix menu that can't start.
            (id == "continue" && s is Screen.Results && s.remix != null || id == "quit" && s is Screen.Playing && s.remix != null) && remixLocked ->
                Screen.Title
            id == "restart" && s is Screen.Playing && s.remix != null && remixLocked -> s
            id == "remix" && s == Screen.Title && remixOpen -> Screen.RemixMenu(lastRemixPieces)
            id.startsWith("pieces:") && s is Screen.RemixMenu ->
                id.removePrefix("pieces:").toIntOrNull()?.takeIf { it in Remix.LENGTHS }?.let { lastRemixPieces = it; Screen.RemixMenu(it) } ?: s
            id == "remixNew" && s is Screen.RemixMenu && remixOpen -> newRemix(s.pieces)
            id == "remixBest" && s is Screen.RemixMenu && remixOpen -> progress.remix.best(s.pieces)?.takeIf { content.remixBuildable(it.course) }?.let { Screen.Playing(Remix.STAGE_ID, remix = it.course) } ?: s
            id == "remixGhost" && s is Screen.RemixMenu -> {
                settings = settings.copy(ghost = !settings.ghost)
                s
            }
            id == "back" && s is Screen.RemixMenu -> Screen.Title
            id == "restart" && s is Screen.Playing && s.remix != null -> Screen.Playing(Remix.STAGE_ID, remix = s.remix)
            id == "quit" && s is Screen.Playing && s.remix != null -> Screen.RemixMenu(s.remix.pieces)
            id == "again" && s is Screen.Results && s.remix != null -> Screen.Playing(Remix.STAGE_ID, remix = s.remix.course)
            id == "continue" && s is Screen.Results && s.remix != null -> Screen.RemixMenu(s.remix.course.pieces)
            id == "goals" && s == Screen.Title -> Screen.Goals(GoalsLayout.TABS.first())
            id == "event" && s == Screen.Title -> Screen.Goals("event")
            id.startsWith("goals:") && s is Screen.Goals -> Screen.Goals(id.removePrefix("goals:"))
            // The free daily reroll (#156): swaps that slot's mission, once a day by the phone's date.
            id.startsWith(GoalsLayout.REROLL) && s is Screen.Goals && s.tab == "missions" -> {
                id.removePrefix(GoalsLayout.REROLL).toIntOrNull()?.let { progress.goals.reroll(it, today().epochDay) }
                s
            }
            id == GoalsLayout.PREV && s is Screen.Goals -> s.copy(page = maxOf(0, s.page - 1))
            id == GoalsLayout.NEXT && s is Screen.Goals -> s.copy(page = minOf(GoalsLayout.ACHIEVEMENT_PAGES.size - 1, s.page + 1))
            id == "play" -> Screen.WorldMap(lastWorld())
            id == "endless" -> Screen.Playing(null)
            id == "zen" && s == Screen.Title -> Screen.Playing(null, zen = true)
            id == "daily" && s == Screen.Title -> startDaily()
            id == "restart" && s is Screen.Playing && s.daily -> startDaily()
            id == "again" && s is Screen.Results && s.daily != null -> startDaily()
            id == "quit" && s is Screen.Playing && s.daily -> Screen.Title
            id == "continue" && s is Screen.Results && s.daily != null -> Screen.Title
            id == "back" -> Screen.Title
            id == "prevWorld" && s is Screen.WorldMap -> Screen.WorldMap(worlds[worlds.indexOf(s.world) - 1])
            id == "nextWorld" && s is Screen.WorldMap -> Screen.WorldMap(worlds[worlds.indexOf(s.world) + 1])
            // A bonus card plays its world's bonus stage, only while it is open (a locked card can't be tapped anyway).
            id.startsWith("bonus:") && s is Screen.WorldMap -> id.removePrefix("bonus:").toIntOrNull()
                ?.takeIf { bonusOpen(it) }?.let { Screen.Playing(com.jaypetez.byrdman.core.Bonus.id(it)) } ?: s
            id == "again" && s is Screen.Results && s.bonus != null ->
                if (bonusOpen(s.bonus.world)) Screen.Playing(s.result.stageId) else Screen.WorldMap(s.bonus.world)
            id == "restart" && s is Screen.Playing && com.jaypetez.byrdman.core.Bonus.isBonus(s.stageId) && !bonusOpen(Progress.worldOf(s.stageId!!)) -> s
            id.startsWith("stage:") -> Screen.Playing(id.removePrefix("stage:"))
            id.startsWith("iron:") && progress.ironUnlocked(id.removePrefix("iron:")) -> Screen.Playing(id.removePrefix("iron:"), iron = true)
            id == "pause" && s is Screen.Playing -> s.copy(paused = true)
            id == "resume" && s is Screen.Playing -> s.copy(paused = false).also { if (s.paused) resumeTicks = RESUME_TICKS }
            id == "restart" && s is Screen.Playing -> Screen.Playing(s.stageId, iron = s.iron, zen = s.zen, practice = s.practice, start = s.start)
            id == "quit" && s is Screen.Playing -> if (s.endless) Screen.Title else Screen.WorldMap(Progress.worldOf(s.stageId!!))
            id == "again" && s is Screen.Results -> Screen.Playing(s.result.stageId, iron = s.result.iron)
            id == "continue" && s is Screen.Results -> Screen.WorldMap(Progress.worldOf(s.result.stageId))
            else -> s
        }
        if (leavingResults && screen !is Screen.Results) paywallAfterResults = false
    }

    /**
     * The stage that [id] would start (or open for practice) from screen [s], when it needs Full
     * Flight and the player hasn't got it; otherwise null.
     */
    private fun gatedStage(id: String, s: Screen): String? {
        val stage = when {
            id.startsWith("stage:") -> id.removePrefix("stage:")
            id.startsWith("iron:") -> id.removePrefix("iron:")
            id.startsWith("practice:") -> id.removePrefix("practice:")
            id.startsWith("pstart:") && s is Screen.PracticeStart -> s.stageId
            // A bonus stage's results lead back to its map, never to the paywall (see [BonusRules]).
            id == "again" && s is Screen.Results && s.daily == null && s.bonus == null -> s.result.stageId
            else -> null
        } ?: return null
        return if (FullFlightRules.playable(stage, fullFlight)) null else stage
    }

    /**
     * Leaving the last free world's boss's results: a look at the next world (#277, once ever), then
     * its world's map. No paywall follows by itself (#32): the glimpse's ASK A GROWN-UP is the way.
     */
    private fun bossPaywall(s: Screen.Results): Screen {
        paywallAfterResults = false
        bossPaywallShown = true
        onBossPaywallShown()
        return Screen.Glimpse(Screen.WorldMap(Progress.worldOf(s.result.stageId)))
    }

    /** The Android back button: pause a stage, unpause, or go up a screen. */
    fun back() {
        val s = screen
        screen = when (s) {
            Screen.Title -> s
            is Screen.WorldMap -> Screen.Title
            // Unpaused by back: the same countdown as RESUME (#165).
            is Screen.Playing -> if (s.paused) s.copy(paused = false).also { resumeTicks = RESUME_TICKS } else s.copy(paused = true)
            is Screen.Results -> when {
                // Into the ending (batch 40), as CONTINUE.
                finaleNext(s) != null -> finaleNext(s)!!
                s.daily != null -> Screen.Title
                // Without Full Flight (refunded during the run), as CONTINUE: the title (#32: never the paywall).
                s.remix != null -> if (remixLocked) Screen.Title else Screen.RemixMenu(s.remix.course.pieces)
                paywallAfterResults -> bossPaywall(s)
                else -> Screen.WorldMap(Progress.worldOf(s.result.stageId))
            }
            is Screen.RemixMenu -> Screen.Title
            is Screen.Paywall -> paywallBack(s)
            is Screen.Glimpse -> s.then
            is Screen.ParentGate -> checkBack(s)
            is Screen.Support -> supportBack(s)
            is Screen.PracticeStart -> Screen.WorldMap(Progress.worldOf(s.stageId))
            is Screen.Settings -> s.from
            is Screen.Goals, is Screen.Shop -> Screen.Title
            is Screen.Birds -> shopBack(s)
            is Screen.Licences -> s.back
            // Back on the ending's panels: as SKIP.
            is Screen.Ending -> after(s.then)
        }
        confirmingBuy = false
        if (screen !is Screen.Results) paywallAfterResults = false
    }

    /**
     * Forgets a half-done BUY, and closes an open grown-up check onto the screen it came from (the
     * app went to the background): coming back never finds a purchase or an erase half answered.
     */
    fun cancelConfirms() {
        confirmingBuy = false
        val s = screen
        if (s is Screen.ParentGate) screen = s.back
    }

    /**
     * The app went out of sight (another app, the lock screen: the activity's onStop, not onPause,
     * which Play's own purchase sheet also causes). As [cancelConfirms], and a Full Flight or Support
     * panel reached through the grown-up check closes onto where the check was opened (#32): the
     * check holds for one visit, so a child handed the phone back never finds a live BUY.
     */
    fun leftApp() {
        cancelConfirms()
        when (val s = screen) {
            is Screen.Paywall -> screen = s.back
            is Screen.Support -> screen = s.back
            else -> Unit
        }
    }

    /**
     * OK on the grown-up check with [s]'s entry. Right: it does what it guards (opens the Full Flight
     * or Support panel, asks the activity to restore or to open the privacy policy, or erases the
     * save). Wrong: back, saying so there; the next try gets a new question, and
     * [ParentGate.MISSES_BEFORE_WAIT] misses in a row make the keypad wait [ParentGate.WAIT_TICKS].
     * Either way the question is used up ([openQuestion]).
     */
    private fun answerGate(s: Screen.ParentGate): Screen {
        openQuestion = null
        if (!ParentGate.right(s.question, s.entry)) {
            gateMisses++
            if (gateMisses >= ParentGate.MISSES_BEFORE_WAIT) gateWaitUntil = ticks + ParentGate.WAIT_TICKS
            onGateChanged(gateMisses, gateWaitTicksLeft)
            // Said on the screen the check was opened from, and only there (never as a store note, #213).
            when (s.gateFor) {
                ParentGate.For.FULL_FLIGHT, ParentGate.For.SUPPORTER, ParentGate.For.RESTORE -> {
                    val row = when (s.gateFor) {
                        ParentGate.For.FULL_FLIGHT -> "fullFlight"
                        ParentGate.For.SUPPORTER -> "support"
                        else -> "restore"
                    }
                    // In Settings on the row it was opened from (no toasts there); elsewhere a toast.
                    if (s.back is Screen.Settings) {
                        rowNote = row to (if (s.gateFor == ParentGate.For.RESTORE) NOT_CHECKED else NOT_OPENED)
                    } else {
                        queueHint(GATE_WRONG)
                    }
                }
                ParentGate.For.ERASE -> eraseNote = NOT_ERASED
                // Nothing opens; the PRIVACY POLICY row says why (#138).
                ParentGate.For.PRIVACY -> linkNote = NOT_OPENED
            }
            return s.back
        }
        if (gateMisses != 0) {
            gateMisses = 0
            onGateChanged(0, gateWaitTicksLeft)
        }
        when (s.gateFor) {
            // Past the check, and only here, the panels with a price open (#32).
            ParentGate.For.FULL_FLIGHT -> return Screen.Paywall(s.back)
            ParentGate.For.SUPPORTER -> return Screen.Support(s.back)
            ParentGate.For.RESTORE -> restoreRequested = true
            ParentGate.For.ERASE -> {
                eraseProgress()
                eraseNote = ERASED
            }
            // The activity opens the policy in the phone's browser (#138), outside the game.
            ParentGate.For.PRIVACY -> linkRequested = PrivacyLink.URL
        }
        return s.back
    }

    /** The shop on [tab], looking at what is worn from it. */
    private fun shopOn(tab: String): Screen.Shop {
        val kind = ShopKind.ofTab(tab) ?: ShopKind.SKIN
        // Power-ups aren't worn: that shelf opens on its first one.
        val on = if (kind.cosmetic) progress.wardrobe.equipped(kind) else kind.items.first().id
        return Screen.Shop(kind.tab, on, pageOf(kind, on))
    }

    /**
     * Back from the birds page: the shop screen it was opened from, as it was, while its tab and
     * item are still shown and its page still exists (a Supporter Pack refund can take them away);
     * otherwise that tab (or the first) through [shopOn].
     */
    private fun shopBack(s: Screen.Birds): Screen.Shop {
        val from = s.from ?: return shopOn(ShopLayout.TABS.first())
        if (from.tab !in shopTabs) return shopOn(ShopLayout.TABS.first())
        val item = from.kind.item(from.selected)
        if (item == null || !progress.wardrobe.shown(item)) return shopOn(from.tab)
        return if (from.page < ShopLayout.pages(shelf(from.kind).size)) from else from.copy(page = pageOf(from.kind, from.selected))
    }

    /** The page of [kind]'s shelf that item [id] is on (0 when it isn't shown). */
    private fun pageOf(kind: ShopKind, id: String) = ShopLayout.pageOf(shelf(kind).indexOfFirst { it.id == id })

    /** Changes the settings from outside the settings screen (e.g. the tutorial marking itself done). */
    fun updateSettings(change: (Settings) -> Settings) {
        settings = change(settings)
    }

    /** A new daily run, for today's date. */
    private fun startDaily(): Screen {
        dailyDate = today()
        return Screen.Playing(Daily.STAGE_ID)
    }

    /**
     * A stage was finished: save it and show the results. A finished daily goes into the daily
     * record instead, and its reward (once per date) into the wallet. A [demo] run (the
     * autopilot played it, or a void one) shows its results but records and pays nothing.
     */
    fun finished(result: StageResult, demo: Boolean = false, practiceDeaths: Int = 0, course: Remix.Course? = null) {
        // Practice records nothing at all: no stars, best, badge or time star, and "again" goes
        // back to the practice run (its flag).
        if (result.practice) {
            val again = (screen as? Screen.Playing)?.takeIf { it.practice }?.copy(paused = false)
                ?: Screen.Playing(result.stageId, iron = result.iron, practice = true)
            screen = Screen.Results(result, false, practice = again, practiceDeaths = practiceDeaths)
            return
        }
        // A remix goes into the remix record (its best per length, by time); a demo run records nothing.
        if (result.stageId == Remix.STAGE_ID) {
            val c = course ?: (screen as? Screen.Playing)?.remix ?: return
            val outcome = if (demo) progress.remix.shown(c, result) else progress.remix.record(c, result)
            screen = Screen.Results(result, outcome.newBest, remix = outcome)
            return
        }
        if (result.stageId == Daily.STAGE_ID) {
            val day = dailyDate.epochDay
            val daily = progress.daily
            val outcome = if (demo) {
                DailyOutcome(dailyDate, result.score, daily.bestOn(day), false, 0, daily.streakOn(day), result.assisted)
            } else {
                daily.record(day, result)
            }
            progress.goals.payDaily(outcome.reward)
            screen = Screen.Results(result, outcome.newBest, outcome)
            return
        }
        // A bonus stage: no stars; its coins against the world's bonus best (a demo run keeps nothing).
        // It pays every coin on the world's first finish of the day, a share after (BonusRecord, #88).
        if (com.jaypetez.byrdman.core.Bonus.isBonus(result.stageId)) {
            val day = today().epochDay
            val outcome = (if (demo) progress.bonus.shown(result, day) else progress.bonus.record(result, day)) ?: return
            if (!demo) progress.goals.payBonus(outcome)
            screen = Screen.Results(result, outcome.newBest, bonus = outcome)
            return
        }
        // The credits flight (batch 40): its coins are paid on its first completion only (the save's
        // "credits paid" flag); a replay, or a demo run, pays and records nothing. It has no stars.
        // A first flight that caught no coins (watched hands-off, #181) doesn't use it up: it waits.
        if (com.jaypetez.byrdman.core.Credits.isCredits(result.stageId)) {
            val first = !demo && !progress.creditsPaid
            val coins = if (first) Goals.runCoins(result.coins, result.bigCoins) else 0
            val paying = first && coins > 0
            if (paying) {
                progress.creditsPaid = true
                progress.goals.payCredits(coins)
            }
            screen = Screen.Results(result, false, credits = CreditsOutcome(coins, paying, waiting = first && !paying))
            return
        }
        // A demo run (the autopilot) or a void one (progress reset during it) records nothing:
        // no stars, no Iron badge, no time star.
        if (demo) {
            screen = Screen.Results(result, false)
            return
        }
        val id = result.stageId
        paywallAfterResults = FullFlightRules.paywallAfterResults(result, demo = false, fullFlight, bossPaywallShown, content.stages)
        val hadIron = progress.hasIron(id)
        val hadTime = progress.hasTimeStar(id)
        // The end of the game: the last boss beaten for the first time, in a normal run.
        val finale = id == finalStage && !result.iron && !progress.finished(id)
        val hatsBefore = (1..com.jaypetez.byrdman.core.Feathers.TIERS).map { progress.feathers.hatEarned(it) }
        val feathersBefore = progress.feathers.totalFound()
        val goldBefore = progress.goldEarned()
        // The clear reward, and the first-clear bonus the first time (#89): seen before the stars are kept.
        progress.goals.payClear(Progress.worldOf(id), first = !progress.finished(id))
        val improved = progress.record(result)
        val newFeather = progress.feathers.totalFound() > feathersBefore
        // A tier's feathers found across a whole world: its feather hat is earned (batch 27).
        for (t in 1..com.jaypetez.byrdman.core.Feathers.TIERS) {
            if (!hatsBefore[t - 1] && progress.feathers.hatEarned(t)) {
                progress.goals.announce(Text.format("toast_feather_hat", com.jaypetez.byrdman.art.Cosmetics.FEATHER_HATS[t - 1].name))
            }
        }
        // The gold Byrdman (batch 40): granted with the ending, on the last boss's first clear.
        if (!goldBefore && progress.goldEarned()) progress.goals.announce(Text["toast_gold"])
        screen = Screen.Results(
            result, improved, newIron = !hadIron && progress.hasIron(id), newTimeStar = !hadTime && progress.hasTimeStar(id), finale = finale,
            newFeather = newFeather,
        )
    }

    companion object {
        private val START = TimeSource.Monotonic.markNow()

        /** Nanoseconds since this class first loaded: the default for [nanoTime] (tests; the app passes its own). */
        val MONOTONIC_NANOS: () -> Long = { START.elapsedNow().inWholeNanoseconds }

        /** What [tap] returns for a tap on a greyed button that told how to open it ([lockedHint]): this, then its id. */
        const val HINT = "hint:"

        /**
         * Taps the view saves for at once, not at the next pause: buying or putting on something in
         * the shop, buying or choosing a bird (#205), and the daily free reroll (SWAP, #156), so a
         * killed app neither loses the swap nor opens the day's reroll again.
         */
        fun savesAtOnce(id: String) = id == "shopAction" || id == "birdAction" || id.startsWith(GoalsLayout.REROLL)

        val TABS = listOf("audio", "feel", "assist", "controls", "data", "about")

        /** The credits flight's results' button to the open-source licences (#137). */
        const val LICENCES = "licences"

        /** The licences page's row of page buttons: its top (units of the safe height). */
        const val LICENCE_BUTTONS_TOP = 88f

        /** The ending's buttons (batch 40): the whole screen (the next panel), and SKIP. */
        const val ENDING_NEXT = "endingNext"
        const val ENDING_SKIP = "endingSkip"

        /** The glimpse's buttons (#277): the whole screen, SKIP, and ASK A GROWN-UP (the grown-up check, #32). */
        const val GLIMPSE_NEXT = "glimpseNext"
        const val GLIMPSE_SKIP = "glimpseSkip"
        const val GLIMPSE_ASK = "glimpseAsk"

        /** The paywall trailer's box (#277): a tap skips it. */
        const val TRAILER = "trailer"

        /**
         * The screen went from [before] to [now] and the activity should ask the store for Full
         * Flight's price: the paywall just opened, which only the grown-up check opens (#32), so the
         * price is never asked for before the check is passed.
         */
        fun asksForPrice(before: Screen, now: Screen): Boolean = now is Screen.Paywall && before !is Screen.Paywall

        /** The last world's map buttons once its boss is beaten (batch 40). */
        const val MAP_ENDING = "mapEnding"
        const val MAP_CREDITS = "mapCredits"

        /**
         * The resume countdown (#165): each number's ticks, and the whole of 3, 2, 1. These are
         * game-loop ticks, which the game-speed assist stretches, so at 70% the countdown lasts
         * about 1.7 s, not 1.2 s. On purpose, like the shop's confirm guard: a player who chose a
         * slower game gets a slower countdown too.
         */
        const val RESUME_STEP_TICKS = 24
        const val RESUME_TICKS = 3 * RESUME_STEP_TICKS

        /** After EXTRA HEARTS in Settings opened from a paused run (#192): they come with the next run. */
        val NEXT_RUN get() = Text["settings_next_run"]
        /** Added to MUSIC: ON and EFFECTS: ON while QUIET ON SILENT is muting the game (#212). */
        val MUTED_BY_PHONE get() = Text["settings_muted_by_phone"]
        /** REDUCED MOTION while it is off here but the phone removes animations (#208): motion is reduced anyway. */
        val MOTION_BY_PHONE get() = Text["settings_motion_by_phone"]

        /** REPLAY TUTORIAL once tapped (#153): the tutorial waits in Training, and a tap goes there; from a paused run, it just says so. */
        val TUTORIAL_ON get() = Text["settings_tutorial_on"]
        val TUTORIAL_ON_LATER get() = Text["settings_tutorial_on_later"]
        /** On a value row's id: the tap was on its left half, a step down (#225). */
        const val STEP_DOWN = ":down"

        /** The tab only debug builds show (the fake store's switches), after the others. */
        const val DEBUG_TAB = "debug"

        /**
         * The title's event banner while an event is on: on the right, under SETTINGS and the title,
         * above REMIX. Tapping it opens the event's missions. On a phone too short for its rows at the smallest text
         * (854 x 444, #189) it is a little taller, upwards into the gap under SETTINGS.
         */
        fun eventCard(w: Float, h: Float): Button {
            val u = h / 100f
            val top = minOf(27 * u, 56 * u - CARD_LEAST * com.jaypetez.byrdman.draw.PixelFont.atLeast(TextFit.MIN_UNITS * u))
            return Button("event", w - 30 * u, top, w - 4 * u, 56 * u, label = Text["button_event"])
        }

        /** The event card's least height, in the smallest text's size: its five rows (#189). */
        private const val CARD_LEAST = 5.3f

        /** From a card's bottom to its PRACTICE button's top when IRON sits between (the target time is on the card, #153). */
        const val IRON_TO_PRACTICE = 14f

        /** Between a world map's stage cards when they are narrower than 20 units (a 4:3 screen), in units. */
        const val NARROW_CARD_GAP = 1.5f

        private fun onOff(b: Boolean) = Text[if (b) "on" else "off"]

        /** A value row: a tap on its right half steps [values] up, on its left half down, stopping at the ends (#225). */
        private fun <T> valueRow(id: String, tab: String, values: List<T>, get: (Settings) -> T, label: (Settings) -> String, set: Settings.(T) -> Settings) =
            SettingRow(id, tab, label, down = { it.set(Settings.step(values, get(it), -1)) }) { it.set(Settings.step(values, get(it), 1)) }

        /** Every setting that works so far. */
        val ROWS = listOf(
            SettingRow("music", "audio", { Text.format("settings_music", onOff(it.music)) }) { it.copy(music = !it.music) },
            valueRow("musicVolume", "audio", Settings.VOLUMES, { it.musicVolume }, { Text.format("settings_music_volume", it.musicVolume) }) { copy(musicVolume = it) },
            SettingRow("sfx", "audio", { Text.format("settings_sfx", onOff(it.sfx)) }) { it.copy(sfx = !it.sfx) },
            valueRow("sfxVolume", "audio", Settings.VOLUMES, { it.sfxVolume }, { Text.format("settings_sfx_volume", it.sfxVolume) }) { copy(sfxVolume = it) },
            SettingRow("quietOnSilent", "audio", { Text.format("settings_quiet_on_silent", onOff(it.quietOnSilent)) }) { it.copy(quietOnSilent = !it.quietOnSilent) },
            SettingRow("haptics", "feel", { Text.format("settings_haptics", onOff(it.haptics)) }) { it.copy(haptics = !it.haptics) },
            SettingRow("screenShake", "feel", { Text.format("settings_screen_shake", onOff(it.screenShake)) }) { it.copy(screenShake = !it.screenShake) },
            SettingRow("reducedMotion", "feel", { Text.format("settings_reduced_motion", onOff(it.reducedMotion)) }) { it.copy(reducedMotion = !it.reducedMotion) },
            SettingRow("ghost", "feel", { Words.ghostSwitch(it.ghost) }) { it.copy(ghost = !it.ghost) },
            SettingRow("eventDecor", "feel", { Text.format("settings_event_decor", onOff(it.eventDecor)) }) { it.copy(eventDecor = !it.eventDecor) },
            valueRow("gameSpeed", "assist", Settings.SPEEDS, { it.gameSpeed }, { Text.format("settings_game_speed", it.gameSpeed) }) { copy(gameSpeed = it) },
            valueRow("extraHearts", "assist", Settings.EXTRA_HEARTS, { it.extraHearts }, { Text.format("settings_extra_hearts", if (it.extraHearts == 0) Text["settings_extra_hearts_none"] else "+" + it.extraHearts) }) {
                copy(extraHearts = it)
            },
            // What assists cost (#185), as plain text (#200): two lines, so it is drawn by [Words.assistNote], not this label.
            SettingRow("assistNote", "assist", { Words.assistNote(it.assisted).joinToString(" ") }, info = true) { it },
            SettingRow("leftHanded", "controls", { Text[if (it.leftHanded) "settings_throw_left" else "settings_throw_right"] }) { it.copy(leftHanded = !it.leftHanded) },
            valueRow("sensitivity", "controls", Sensitivity.entries, { it.sensitivity }, { Text.format("settings_sensitivity", it.sensitivity.label.uppercase()) }) {
                copy(sensitivity = it)
            },
            // Menu text size (#146): on CONTROLS, the one tab with room (FEEL and AUDIO hold five rows).
            valueRow("textSize", "controls", TextSize.entries, { it.textSize }, { Text.format("settings_text_size", it.textSize.label.uppercase()) }) {
                copy(textSize = it)
            },
            SettingRow("replayTutorial", "data", { if (it.tutorialDone) Text["settings_replay_tutorial"] else TUTORIAL_ON }) {
                it.copy(tutorialDone = false)
            },
            SettingRow("reset", "data", { Text["settings_reset"] }) { it },
            // Full Flight: where it stands (a tap opens the grown-up check, then the paywall, when not
            // bought, #32), and restore (behind the check too).
            // Their labels and taps come from the menu and the activity, not from the settings.
            SettingRow("fullFlight", "data", { Text["settings_full_flight"] }) { it },
            SettingRow("restore", "data", { Text["settings_restore"] }) { it },
            // Support Byrdman: opens the grown-up check, then the one screen the Supporter Pack is sold on (no price here).
            SettingRow("support", "data", { Text["settings_support"] }) { it },
            // About (#137, #138): the open-source licences (text in the game), and the privacy
            // policy (a web page: the grown-up check comes first). The data tab has no room left.
            SettingRow("licences", "about", { Text["settings_licences"] }) { it },
            SettingRow("privacy", "about", { Text["settings_privacy"] }) { it },
            // What the game keeps, in words a child can read, with no check (UK Children's code standard 4).
            SettingRow("privacyNote", "about", { PRIVACY_NOTE }, info = true) { it },
        )

        /** Settings' rows: the first one's top, and from one row's top to the next (units of h/100). */
        const val ROWS_TOP = 33f
        const val ROW_PITCH = 12f

        /** The data tab's note lines under the rows: the first baseline, and from one to the next. */
        /** The paywall's and the Support screen's status line (baselines, units of the safe height; #135 keeps them inside it). */
        const val PAYWALL_NOTE_Y = 97f

        /** The paywall's CONTINUE, to the next page (#177). */
        const val PAYWALL_NEXT = "paywallNext"

        /** The Support screen's and the grown-up check's CONTINUE, to the next page (#177). */
        const val SUPPORT_NEXT = "supportNext"
        const val CHECK_NEXT = "checkNext"
        const val SUPPORT_NOTE_Y = 98.5f
        const val NOTES_TOP = 95f
        const val NOTE_PITCH = 4f

        /** A wrong answer to the check before Full Flight, Support or a restore, opened outside Settings: a toast (#32). */
        val GATE_WRONG get() = Text["toast_gate_wrong"]

        /** Settings' RESTORE PURCHASE row after a wrong answer to the check it opened (#32); Full Flight's and Support's say [NOT_OPENED]. */
        val NOT_CHECKED get() = Text["settings_not_checked"]

        /** RESET PROGRESS's row after the grown-up check erased the save (#180), and after a wrong answer. */
        val ERASED get() = Text["settings_erased"]
        val NOT_ERASED get() = Text["settings_not_erased"]

        /** PRIVACY POLICY's row after a wrong answer (#138), and when the phone has no browser (the address, as plain text). */
        val NOT_OPENED get() = Text["settings_not_opened"]
        val NO_BROWSER get() = Text.format("settings_no_browser", PrivacyLink.URL.removePrefix("https://"))

        /**
         * ABOUT's privacy line (UK Children's code standard 4): what the game keeps, in words a child
         * can read, on screen with no grown-up check. The full policy is the gated link above it.
         */
        val PRIVACY_NOTE get() = Text["settings_privacy_note"]

        /**
         * The shop's confirming tap counts only this many menu ticks (half a second; a little longer at a slower game speed) after the first,
         * so a double tap only asks (#159).
         */
        const val CONFIRM_TICKS = 30

        /** The grown-up check's keypad (units of h/100): key width, height, gap, and the top row's top. */
        const val GATE_KEY = 15f
        const val GATE_KEY_H = 12f
        const val GATE_GAP = 2f
        const val GATE_KEYS_TOP = 54f

        /**
         * The toast when the checks clear an owned Full Flight (#218): where the way back is. It names
         * no product (#32: a child may be the one who sees it); RESTORE asks a grown-up first.
         */
        val LAPSED get() = Text["toast_lapsed"]

        /** The Full Flight toasts kept out of runs. */
        val PURCHASE_TOASTS get() = setOf(com.jaypetez.byrdman.billing.FullFlight.INFO.thanks, LAPSED)
    }

    /**
     * The world to open the map on: Training for a new player (tutorial not done, no stars yet),
     * so 0-1 is right there; otherwise the furthest one with an unlocked stage.
     */
    private fun lastWorld(): Int {
        if (!settings.tutorialDone && progress.totalStars() == 0 && 0 in worlds) return 0
        // Where the player can play: not a world Full Flight locks, but World 3 once its free first stage is open (#277).
        return worlds.lastOrNull { w -> stagesIn(w).any { progress.unlocked(it, content.stages) && FullFlightRules.playable(it.id, fullFlight) } }
            ?: worlds.first()
    }
}
