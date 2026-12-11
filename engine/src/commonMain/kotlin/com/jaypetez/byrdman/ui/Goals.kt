package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Rng

/** A lifetime number on the stats screen. [key] is its save key (after "s."): never change one. */
enum class Stat(val key: String, val label: String) {
    COINS_EARNED("earned", "Coins earned"),
    RUNS("runs", "Runs started"),
    STAGES("stages", "Stages cleared"),
    JUMPS("jumps", "Jumps"),
    DOUBLE_JUMPS("doubles", "Double jumps"),
    SLIDES("slides", "Slides"),
    THROWS("throws", "Seeds thrown"),
    COINS("coins", "Coins collected"),
    BIG_COINS("big", "Big coins"),
    DEFEATS("defeats", "Critters defeated"),
    BOSSES("bosses", "Bosses defeated"),
    DEATHS("deaths", "Deaths"),
    CHECKPOINTS("checkpoints", "Checkpoints"),
    POWER_UPS("powerups", "Power-ups"),
    DISTANCE("dist", "Distance run (m)"),
    TICKS("ticks", "Time played"),
    MISSIONS("missions", "Missions done"),
    DAILIES("dailies", "Daily challenges"),
    /** Hidden feathers found (batch 27): counted when their run finishes, so only new ones count. */
    FEATHERS("feathers", "Feathers found"),
}

/**
 * What a mission counts. Counters add up across runs; the `RUN_` and `*_STAGE` kinds need one
 * run to do it all ("in one run"), and the stage ones need a run with no assists.
 */
enum class MissionKind(val stat: Stat? = null, val singleRun: Boolean = false, val event: GameEvent? = null) {
    COINS(Stat.COINS), BIG_COINS(Stat.BIG_COINS), JUMPS(Stat.JUMPS), DOUBLE_JUMPS(Stat.DOUBLE_JUMPS),
    SLIDES(Stat.SLIDES), THROWS(Stat.THROWS), DEFEATS(Stat.DEFEATS), BOSSES(Stat.BOSSES), STAGES(Stat.STAGES),
    CHECKPOINTS(Stat.CHECKPOINTS), POWER_UPS(Stat.POWER_UPS), DISTANCE(Stat.DISTANCE),
    // Launch batch 13 (#156): counters for the bigger pool.
    /** Finish daily challenges. */
    DAILIES(Stat.DAILIES),
    /** Finish stages of one world ([MissionDef.world]); dealt only while that world can be played. */
    WORLD_STAGES,
    /** Run this far in Zen: the one thing a Zen run counts (it earns nothing else). */
    ZEN_DISTANCE,
    SHIELDS(event = GameEvent.SHIELD), MAGNETS(event = GameEvent.MAGNET),
    ROCKETS(event = GameEvent.ROCKET), MEGAS(event = GameEvent.MEGA),
    SPRINGS(event = GameEvent.SPRING), BREAKS(event = GameEvent.BREAK), BOSS_HITS(event = GameEvent.BOSS_HIT),
    /** Collect this many coins in one run. */
    RUN_COINS(singleRun = true),
    /** Score this much in one unassisted Endless run. */
    ENDLESS_SCORE(singleRun = true),
    /** Finish a stage without losing a heart, unassisted. */
    FLAWLESS_STAGE(singleRun = true),
    /** Finish a stage with every big coin in it. */
    ALL_BIG_COINS_STAGE(singleRun = true),
    /** Find hidden feathers (batch 27; new ones, in finished runs). */
    FEATHERS(Stat.FEATHERS),
    /** Finish a run that completes a tier of a stage's feathers. */
    FEATHER_SET(singleRun = true),
    ;

    /** A yes-or-no mission: its goal stays 1 on every lap of the pool. */
    val yesNo get() = this == FLAWLESS_STAGE || this == ALL_BIG_COINS_STAGE || this == FEATHER_SET

    companion object {
        /** The kind a [GameEvent] moves on its own (one each), for the event counters. */
        val BY_EVENT: Map<GameEvent, MissionKind> = entries.filter { it.event != null }.associateBy { it.event!! }

        /** Per [Stat] (by ordinal), the first kind that counts it. */
        private val BY_STAT: Array<MissionKind?> = Array(Stat.entries.size) { s -> entries.firstOrNull { it.stat?.ordinal == s } }

        /** The kind that counts [stat] (the first, as `entries.firstOrNull`), looked up without an iterator (#58). */
        fun byStat(stat: Stat): MissionKind? = BY_STAT[stat.ordinal]
    }
}

/**
 * One mission of the pool: [text] has `%d` for the goal. [world] ties it to one world (0: none):
 * such a mission is dealt only while that world can be played ([needsFullFlight]).
 */
class MissionDef(val kind: MissionKind, val goal: Int, val reward: Int, private val text: String, val world: Int = 0) {
    fun text(goal: Int) = text.replace("%d", goal.toString())

    /** Only a mission of a world that needs Full Flight does. Every event mission is free (#155). */
    val needsFullFlight get() = world > 0 && FullFlightRules.needsFullFlight(world)
}

/** A long-term badge. Its place in [Goals.ACHIEVEMENTS] is its save bit: only ever add at the end. */
class AchievementDef(val id: String, val name: String, val text: String, val reward: Int)

/**
 * A mission in one of the three slots, and how far along it is. [seq] names it: pool mission
 * `seq % POOL.size` on lap `seq / POOL.size` (the order it is dealt in is [Goals]' shuffled deal).
 */
data class ActiveMission(val seq: Int, val progress: Int) {
    val def get() = Goals.POOL[seq % Goals.POOL.size]
    /** Later laps of the pool ask for more: counters and scores double each lap (x2, x4, x8...). */
    val lap get() = seq / Goals.POOL.size
    val goal get() = goalOf(seq)
    /** The reward grows by 10 coins a lap. */
    val reward get() = def.reward + 10 * lap
    val text get() = def.text(goal)

    companion object {
        /** The goal of mission [seq] ([goal]), worked out without an [ActiveMission] (#58: [Goals.record] allocates nothing). */
        internal fun goalOf(seq: Int): Int {
            val def = Goals.POOL[seq % Goals.POOL.size]
            return if (def.kind.yesNo) def.goal
                else (def.goal.toLong() shl minOf(seq / Goals.POOL.size, 20)).coerceAtMost(1_000_000_000L).toInt()
        }
    }
}

/**
 * The three mission slots (#58): each slot's mission number and progress live in arrays, so a
 * mission moving on during a tick allocates nothing. [get] hands out an [ActiveMission] for a
 * slot, made again only when the slot changed since the last one it handed out, so a list read
 * earlier ([Goals.missions]`.toList()`) keeps what it saw.
 */
private class MissionSlots : AbstractList<ActiveMission>() {
    val seq = IntArray(SLOTS) { it }
    val progress = IntArray(SLOTS)
    private val shown = arrayOfNulls<ActiveMission>(SLOTS)

    override val size: Int get() = SLOTS

    override fun get(index: Int): ActiveMission {
        if (index !in 0 until SLOTS) throw IndexOutOfBoundsException("slot $index")
        val s = shown[index]
        if (s != null && s.seq == seq[index] && s.progress == progress[index]) return s
        return ActiveMission(seq[index], progress[index]).also { shown[index] = it }
    }

    operator fun set(index: Int, m: ActiveMission) {
        if (index !in 0 until SLOTS) throw IndexOutOfBoundsException("slot $index")
        seq[index] = m.seq
        progress[index] = m.progress
        shown[index] = m
    }

    /** Slot [i]'s mission in the pool, and its goal: as its [ActiveMission]'s, without making one. */
    fun def(i: Int): MissionDef = Goals.POOL[seq[i] % Goals.POOL.size]
    fun goal(i: Int): Int = ActiveMission.goalOf(seq[i])

    /** A new player's slots: pool missions 0, 1 and 2, from nothing. */
    fun reset() {
        for (i in 0 until SLOTS) this[i] = ActiveMission(i, 0)
    }

    companion object {
        const val SLOTS = 3
    }
}

/** What happened in the run that just ended or is on: shown on the results screen. */
class RunReport {
    /** Coins paid into the wallet when the run ended: its coins, and a stage's clear reward. */
    var banked = 0
    val completed = ArrayList<String>()
    /** Short notes for the coins line ("first clear bonus!"). */
    val notes = ArrayList<String>()

    /** The results' coins line: "+N coins (first clear bonus!)  •  wallet W". */
    fun header(wallet: Int): String {
        val note = if (notes.isEmpty()) "" else " (${notes.joinToString(", ")})"
        return "${Counts.plusCoins(banked)}$note  •  wallet $wallet"
    }
}

/**
 * The coin wallet, lifetime stats, the three active missions and the achievements. Pure Kotlin:
 * [record] reads each tick's [GameEvent]s, so all of it runs on the JVM.
 *
 * Coins reach the wallet when a run ends: a finished stage pays its coins (each big coin is worth
 * [BIG_COIN_WORTH]) and, through [payClear], its clear reward ([clearReward], plus
 * [firstClearBonus] the first time); an Endless run pays when it ends, by game over or by quitting it
 * (and what it has so far when the app goes to the background, [bankSoFar]).
 * A bonus stage's coins are paid by the menus through [payBonus] (in full once a day, see [BonusRecord]). Quitting or
 * restarting a stage part way keeps nothing for the wallet (the coins still count in the stats and
 * for missions). Assisted runs earn coins like any other; only records, no-damage stars and the
 * "unassisted" missions and badges ignore them. Missions and badges pay their reward at once.
 *
 * A daily challenge run counts like an Endless run: every stat and counter mission, but not as a
 * stage cleared, and not for the one-stage missions and badges. It has a finish, so its coins bank
 * once when it is finished (left part way, like a stage, it keeps none); the daily reward is paid
 * on top through [payDaily].
 */
class Goals(
    /** Event missions and hats (batch 34): counted here, kept in the progress line. */
    val events: EventRecord = EventRecord(),
    /** The feathers found (batch 27): feather missions are only handed out while enough are left to find. */
    private val feathers: FeatherRecord = FeatherRecord(),
) {
    /**
     * Whether a world can be played now (World 3 and up needs Full Flight): [Menu] sets it. Feathers
     * in a closed world can't be found, so they don't count toward a feather mission.
     */
    var worldOpen: (Int) -> Boolean = { true }

    /**
     * Whether a closed world ([worldOpen] false) is known to be closed: the store has confirmed that
     * Full Flight lapsed (issue #267). Otherwise a closed world may only be the stored unlock of a
     * restored or reinstalled owner (`full_flight.xml` isn't backed up), so [retireStuck] treats every
     * world as open and keeps that world's missions, and feather missions, dormant instead of
     * dropping them. Dealing still uses [worldOpen]: nothing new is dealt from a closed world.
     */
    var closedKnown: () -> Boolean = { true }

    /** The pool size the loaded save numbered its missions against (`pool=`), or null when it had no such key. */
    internal var savedPool: Int? = null
        private set

    /**
     * The event (and year) a run starting now counts for, or null: none on, or its missions
     * closed (they need Full Flight). [Menu] sets it from the phone's date. It is read once, when
     * a run starts, so a run that goes on past an event's last midnight still counts for it.
     */
    var eventSource: () -> EventKey? = { null }

    /** The event the run on counts for (fixed at its start). */
    var eventRun: EventKey? = null
        private set

    /** An event mission finished this tick: save at once. */
    private var eventSaveDue = false

    var wallet = 0
        private set
    private val stats = LongArray(Stat.entries.size)
    private val _missions = MissionSlots()
    val missions: List<ActiveMission> get() = _missions
    /** The next pool number to hand out. */
    private var nextSeq = 3
    /** Unlocked achievements, one bit each by their place in [ACHIEVEMENTS]. */
    var achievements = 0L
        private set

    /** The current (or last) run's coins and completions. */
    var lastRun = RunReport()
        private set

    /** Short messages to show for a moment ("Mission done"), oldest first. */
    val toasts = ArrayDeque<String>()
    /** Ticks the front toast has been up. */
    private var toastAge = 0

    // Not saved: following the player between ticks.
    private var lastGame: Game? = null
    private var lastRunIndex = -1
    /** The furthest x reached this run: only new ground counts as distance (not ground run again after a respawn). */
    private var furthestX = 0f
    /** The run's landed snowboard flips so far (batch 31): each paid coins, counted with the coins picked up. */
    private var lastFlips = 0
    /**
     * The run followed is one played on after the app's process was killed (#246), not started yet
     * here: its start is the same run going on, already counted before the kill (#283), not a new one.
     */
    private var playingOn = false
    private var distanceUnits = 0f
    /** The game whose coins are already banked (so a quit after game over doesn't pay twice). */
    private var bankedRunOf: Game? = null
    private var bankedRunIndex = -1
    /** Of [bankedRunOf]'s coins, how many are paid so far (a paused Endless run pays part way, #163). */
    private var bankedSoFar = 0
    /** [bankedRunOf] is banked in full (it ended): nothing more is paid for it. */
    private var bankedAll = false
    /** The run that was on when progress was reset: it counts for nothing (no stats, coins or missions). */
    private var voidRunOf: Game? = null
    private var voidRunIndex = -1
    /** Per slot, the run during which its mission was handed out: a one-run mission only counts from the next run. */
    private val handedOutIn = arrayOfNulls<Pair<Game, Int>>(3)

    /**
     * The slots ([dealtThisRun]) whose missions were handed out during the run on hold, read from the
     * save (version 17, #292): a run played on after the process was killed is the same run (#283),
     * so once [follow] sees it, those one-run missions still count only from the next run.
     */
    internal var dealtOnHold = 0
        set(value) { field = value and ALL_SLOTS }

    /**
     * The slots, as bits (slot i is 1 shl i), whose missions were handed out during the run followed
     * now: saved with the run on hold ([Progress.resume]) so they survive the process being killed.
     */
    internal fun dealtThisRun(): Int {
        val game = lastGame ?: return 0
        var bits = 0
        for (i in handedOutIn.indices) {
            val from = handedOutIn[i]
            if (from != null && from.first === game && from.second == lastRunIndex) bits = bits or (1 shl i)
        }
        return bits
    }

    operator fun get(s: Stat): Long = stats[s.ordinal]

    fun unlocked(i: Int) = achievements and (1L shl i) != 0L
    fun unlocked(id: String) = unlocked(ACHIEVEMENTS.indexOfFirst { it.id == id })
    val unlockedCount get() = achievements.countOneBits()

    private fun add(s: Stat, n: Long = 1) {
        if (!missionsOn) return // a bonus run counts in no stat (see [record])
        stats[s.ordinal] = (stats[s.ordinal] + n).coerceAtMost(MAX)
    }

    private fun pay(coins: Int) {
        if (coins <= 0) return
        wallet = (wallet.toLong() + coins).coerceAtMost(MAX).toInt()
        add(Stat.COINS_EARNED, coins.toLong())
    }

    /**
     * Takes [coins] out of the wallet (the shop). Returns false, and takes nothing, when there
     * aren't enough or [coins] isn't a price (zero or less).
     */
    fun spend(coins: Int): Boolean {
        if (coins <= 0 || coins > wallet) return false
        wallet -= coins
        return true
    }

    /**
     * One tick of [game] (its [events] are what this tick did). Counts stats, moves missions on,
     * banks a run's coins when it ends and unlocks achievements ([progress] holds the stars).
     * Returns true when something worth saving at once happened (a run ended, something completed).
     */
    fun record(events: List<GameEvent>, game: Game, progress: Progress): Boolean {
        follow(game)
        if (isVoid(game)) return false
        // Zen earns nothing: no stats, coins or badges (it is for unwinding, and has no score). Only
        // a Zen mission counts it (#156): how far it runs, paid when the mission is done.
        if (game.zen) return recordZen(events, game)
        // A bonus stage (batch 28) pays its coins into the wallet, and that is all: no lifetime stat
        // (the threshold badges read them, so a coin-rich stage would farm them), no mission, no event
        // mission and no badge. Back on as the record ends, so nothing outside a run is affected.
        // The credits flight (batch 40) likewise counts in no stat, mission or badge, ever; its coins
        // are paid by the menus, once, on its first completion ([payCredits]).
        missionsOn = !game.bonus && !game.credits
        var save = false
        if (GameEvent.STARTED in events) {
            // A run played on after a process kill (#283) was counted when it first started.
            if (playingOn) {
                playingOn = false
            } else {
                lastRun = RunReport()
                add(Stat.RUNS)
            }
            eventRun = if (game.bonus || game.credits) null else eventSource()
        }
        if (game.phase == Phase.RUNNING || game.phase == Phase.RESPAWNING) add(Stat.TICKS)
        // Distance: only new ground this run counts (a respawn goes back over ground already run).
        val dx = game.player.x - furthestX
        if (dx > 0f) furthestX = game.player.x
        if (game.phase == Phase.RUNNING && dx > 0f && dx < 3 * Config.TILE) {
            distanceUnits += dx
            val metres = (distanceUnits / Config.TILE).toInt()
            if (metres > 0) {
                distanceUnits -= metres * Config.TILE
                add(Stat.DISTANCE, metres.toLong())
                bump(MissionKind.DISTANCE, metres)
            }
        }
        // By index, as everything here each tick (#58): an iterator would be garbage every tick.
        for (j in 0 until events.size) {
            val e = events[j]
            // The counters of one event (shields, springs, boss hits...): no lifetime stat of their own.
            MissionKind.BY_EVENT[e]?.let { bump(it, 1) }
            val stat = when (e) {
                GameEvent.JUMP -> Stat.JUMPS
                GameEvent.DOUBLE_JUMP -> Stat.DOUBLE_JUMPS
                GameEvent.SLIDE -> Stat.SLIDES
                GameEvent.THROW -> Stat.THROWS
                GameEvent.COIN -> Stat.COINS
                GameEvent.BIG_COIN -> Stat.BIG_COINS
                GameEvent.DEFEAT -> Stat.DEFEATS
                GameEvent.BOSS_DEFEATED -> Stat.BOSSES
                GameEvent.DIED -> Stat.DEATHS
                GameEvent.FINISHED -> when (game.mode) {
                    Mode.STAGE -> if (game.bonus) null else Stat.STAGES // a bonus stage is no stage cleared
                    Mode.DAILY -> Stat.DAILIES
                    else -> null // a remix is no stage and no daily (its coins and moves still count)
                }
                GameEvent.CHECKPOINT -> Stat.CHECKPOINTS
                GameEvent.SHIELD, GameEvent.MAGNET, GameEvent.RAPID, GameEvent.HEART, GameEvent.MEGA, GameEvent.ROCKET -> Stat.POWER_UPS
                else -> null
            } ?: continue
            add(stat)
            MissionKind.byStat(stat)?.let { bump(it, 1) }
        }
        // Landed flips pay coins straight into the run's coins (batch 31; there is no COIN event for
        // them), so they count as coins collected too: the stat and the coin missions match the wallet.
        val flipped = game.flips - lastFlips
        lastFlips = game.flips
        if (flipped > 0) {
            val coins = flipped * Config.FLIP_COINS
            add(Stat.COINS, coins.toLong())
            bump(MissionKind.COINS, coins)
        }
        // One-run missions that can be seen as they happen.
        best(MissionKind.RUN_COINS, game.coinsCollected, game)
        if (game.mode == Mode.ENDLESS && !game.assist.any) best(MissionKind.ENDLESS_SCORE, game.score, game)

        val result = game.result
        if (GameEvent.FINISHED in events && result != null) {
            // A bonus run is paid by the menus ([payBonus]): in full once a day, then at the repeat rate.
            if (!game.bonus && !game.credits) bank(game, Goals.runCoins(result.coins, result.bigCoins))
            // A stage of one world finished (not a bonus stage, which counts in nothing).
            if (game.mode == Mode.STAGE && !game.bonus) bump(MissionKind.WORLD_STAGES, 1, Progress.worldOf(result.stageId))
            if (game.mode == Mode.STAGE && result.flawless) best(MissionKind.FLAWLESS_STAGE, 1, game)
            if (game.mode == Mode.STAGE && result.allBigCoins) best(MissionKind.ALL_BIG_COINS_STAGE, 1, game)
            // Feathers count when their run finishes (batch 27): only new ones reach the result.
            val feathers = com.jaypetez.byrdman.core.Feathers.count(result.feathers)
            if (game.mode == Mode.STAGE && feathers > 0) {
                add(Stat.FEATHERS, feathers.toLong())
                bump(MissionKind.FEATHERS, feathers)
                if (result.featherTierComplete) best(MissionKind.FEATHER_SET, 1, game)
            }
            // A feather mission no feathers left could finish gives its slot to another.
            if (retireStuck(game)) save = true
            save = true
        }
        if (game.mode == Mode.ENDLESS && GameEvent.DIED in events) {
            bank(game, Goals.runCoins(game.coinsCollected, game.bigCoinsCollected))
            save = true
        }
        if (eventSaveDue) {
            eventSaveDue = false
            save = true
        }
        if (completeMissions(game)) save = true
        if (!game.bonus && !game.credits && checkAchievements(events, game, progress)) save = true
        missionsOn = true
        return save
    }

    /**
     * [game]'s current run is the run on screen from now on: what [record] counts, and what [clear]
     * voids. [record] calls it each tick; the view calls it when it puts a run on screen without a
     * tick, as a run played on after the app's process was killed comes back paused (#246): until
     * then a reset from its pause menu would void the run before it (#282). A run played on that way
     * is the same run as before the kill (#283): its start is not counted again, and only ground past
     * where it had got ([Game.reachedX]) counts as distance.
     */
    fun follow(game: Game) {
        if (game === lastGame && game.runIndex == lastRunIndex) return
        lastGame = game
        lastRunIndex = game.runIndex
        furthestX = maxOf(game.player.x, game.reachedX)
        eventRun = null
        lastFlips = game.flips
        playingOn = game.resumed && game.runIndex == 0
        // The same run as before the kill: its missions handed out before the kill (#292) still wait
        // for the next run. Kept for a resumed run only: no other run reads the bits.
        if (playingOn) {
            for (i in handedOutIn.indices) if (dealtOnHold and (1 shl i) != 0) handedOutIn[i] = game to game.runIndex
            dealtOnHold = 0
        }
    }

    /** Zen's ground not yet counted as a whole metre (like [distanceUnits], kept apart from it). */
    private var zenUnits = 0f

    /**
     * A tick of a Zen run: only new ground moves a Zen mission ([MissionKind.ZEN_DISTANCE]); no
     * stat, coin, event mission or badge. Returns true when a mission finished.
     */
    private fun recordZen(events: List<GameEvent>, game: Game): Boolean {
        if (GameEvent.STARTED in events) lastRun = RunReport()
        val dx = game.player.x - furthestX
        if (dx > 0f) furthestX = game.player.x
        if (game.phase == Phase.RUNNING && dx > 0f && dx < 3 * Config.TILE) {
            zenUnits += dx
            val metres = (zenUnits / Config.TILE).toInt()
            if (metres > 0) {
                zenUnits -= metres * Config.TILE
                for (i in 0 until MissionSlots.SLOTS) {
                    if (_missions.def(i).kind == MissionKind.ZEN_DISTANCE) moveOn(i, metres)
                }
            }
        }
        return completeMissions(game)
    }

    /**
     * The player left a run from the pause menu (quit or restart). An Endless run ends here and
     * pays its coins; a stage left part way pays nothing. Returns true if coins were banked.
     */
    fun leftRun(game: Game): Boolean {
        if (game.mode != Mode.ENDLESS || game.zen || game.phase == Phase.GAME_OVER || isVoid(game)) return false
        bank(game, Goals.runCoins(game.coinsCollected, game.bigCoinsCollected))
        return true
    }

    /**
     * The daily reward for a finished daily: [coins] into the wallet (they count as earned), shown
     * with the run's goals. The caller ([DailyRecord]) makes sure each date pays only once.
     */
    fun payDaily(coins: Int) {
        if (coins <= 0) return
        pay(coins)
        lastRun.completed += "Daily reward (+$coins)"
        toast("Daily reward  +$coins")
    }

    /**
     * A world or training stage finished (not practice, a remix, the daily or a bonus stage: the menus
     * call this only for those, and never for a demo or void run). Pays the stage's clear reward for
     * its [world], with the first-clear bonus on top when it is the stage's [first] clear.
     */
    fun payClear(world: Int, first: Boolean) {
        val coins = clearReward(world) + if (first) firstClearBonus(world) else 0
        pay(coins)
        // Counted in the results' coins line, with a short note there ([RunReport.header]), so the
        // two goal lines below it stay free for the missions and badges this run finished.
        lastRun.banked += coins
        lastRun.notes += if (first) "first clear bonus!" else "clear bonus"
        toast(if (first) "First clear bonus  +$coins" else "Clear bonus  +$coins")
    }

    /**
     * A finished bonus run's pay ([BonusOutcome.paid]: every coin on the world's first finish of
     * the day, a share of them after). Into the wallet only: like the run itself it moves no
     * lifetime stat, so it can't farm a coin badge.
     */
    fun payBonus(outcome: BonusOutcome) {
        val coins = outcome.paid.coerceAtLeast(0)
        wallet = (wallet.toLong() + coins).coerceAtMost(MAX).toInt()
        lastRun.banked += coins
        lastRun.completed += outcome.payLine
        toast("${Counts.plusCoins(coins)}: ${outcome.payLine}")
    }

    /**
     * The credits flight's coins (batch 40), paid by the menus on its first completion only. Into
     * the wallet only: like the run itself it moves no lifetime stat, mission or badge.
     */
    fun payCredits(coins: Int) {
        val paid = coins.coerceAtLeast(0)
        wallet = (wallet.toLong() + paid).coerceAtMost(MAX).toInt()
        lastRun.banked += paid
        if (paid > 0) toast(Counts.plusCoins(paid))
    }

    /** True when [game]'s run is the one [bankedRunOf] follows. */
    private fun bankedRun(game: Game) = bankedRunOf === game && bankedRunIndex == game.runIndex

    /** The run ended: pays the rest of its [coins] (all of them, unless some were paid on a pause). Once per run. */
    private fun bank(game: Game, coins: Int) {
        val paid = if (bankedRun(game)) {
            if (bankedAll) return
            bankedSoFar
        } else {
            0
        }
        bankedRunOf = game
        bankedRunIndex = game.runIndex
        bankedSoFar = coins
        bankedAll = true
        val due = (coins - paid).coerceAtLeast(0)
        pay(due)
        lastRun.banked += due
        if (coins > 0) toast(Counts.plusCoins(coins))
    }

    /**
     * The app went to the background with an Endless run on (#163): its coins so far go into the
     * wallet now, so a process killed in the background doesn't lose them. Only what wasn't paid
     * yet is paid, and the run's end ([bank]) pays the rest, so nothing is paid twice. A stage pays
     * nothing part way (as when it is quit). Returns true if coins were paid.
     */
    fun bankSoFar(game: Game): Boolean {
        if (game.mode != Mode.ENDLESS || game.zen || game.phase == Phase.GAME_OVER || isVoid(game)) return false
        val paid = if (bankedRun(game)) {
            if (bankedAll) return false
            bankedSoFar
        } else {
            0
        }
        val coins = Goals.runCoins(game.coinsCollected, game.bigCoinsCollected)
        if (coins <= paid) return false
        bankedRunOf = game
        bankedRunIndex = game.runIndex
        bankedSoFar = coins
        bankedAll = false
        pay(coins - paid)
        lastRun.banked += coins - paid
        return true
    }

    /** Off while recording a bonus run: [add], [bump] and [best] then move no stat or mission (see [record]). */
    private var missionsOn = true

    /** Moves every mission counting [kind] on by [n]; one tied to a world ([MissionDef.world]) only for that [world]. */
    private fun bump(kind: MissionKind, n: Int, world: Int = 0) {
        if (!missionsOn) return
        eventRun?.let { key ->
            val done = events.bump(key, kind, n) ?: return@let
            for (m in done.missions) {
                val text = m.text(m.goal)
                pay(m.reward)
                lastRun.completed += "${key.event.title}: $text (+${m.reward})"
                toast("${key.event.title} mission: $text  +${m.reward}")
            }
            done.hat?.let { id ->
                val name = com.jaypetez.byrdman.art.Cosmetics.hat(id)?.name ?: id
                lastRun.completed += "Event hat earned: $name"
                toast("Event hat earned: $name")
            }
            eventSaveDue = true
        }
        for (i in 0 until MissionSlots.SLOTS) {
            val def = _missions.def(i)
            if (def.kind == kind && (def.world == 0 || def.world == world)) moveOn(i, n)
        }
    }

    /** Moves slot [i]'s mission on by [n], up to its goal. */
    private fun moveOn(i: Int, n: Int) {
        _missions.progress[i] = (_missions.progress[i].toLong() + n).coerceAtMost(_missions.goal(i).toLong()).toInt()
    }

    /**
     * [game] earns and records nothing: a practice run (always), or its current run started
     * before progress was reset.
     */
    fun isVoid(game: Game) = game.practice || (game === voidRunOf && game.runIndex == voidRunIndex)

    /** A one-run mission's progress is the best single run, counting only runs that began after it was handed out. */
    private fun best(kind: MissionKind, value: Int, game: Game) {
        if (!missionsOn) return
        for (i in 0 until MissionSlots.SLOTS) {
            val from = handedOutIn[i]
            if (from != null && from.first === game && from.second == game.runIndex) continue
            if (_missions.def(i).kind == kind && value > _missions.progress[i]) _missions.progress[i] = minOf(value, _missions.goal(i))
        }
    }

    /** Pays and replaces every finished mission. The new one starts from nothing (one-run ones from the next run). */
    private fun completeMissions(game: Game): Boolean {
        var any = false
        for (i in 0 until MissionSlots.SLOTS) {
            if (_missions.progress[i] < _missions.goal(i)) continue
            val m = _missions[i]
            any = true
            pay(m.reward)
            add(Stat.MISSIONS)
            lastRun.completed += "Mission: ${m.text} (+${m.reward})"
            toast("Mission done: ${m.text}  +${m.reward}")
            _missions[i] = ActiveMission(takeSeq(), 0)
            handedOutIn[i] = game to game.runIndex
        }
        return any
    }

    /**
     * The deal (#156): the pool is dealt in a shuffled order, a new shuffle each lap ([dealOrder],
     * seeded by [dealSeed] and the lap through [Rng], so it is the same on every load), and no
     * mission comes twice in a lap. The next mission dealt is the one at place [nextSeq] in it
     * that isn't already in a slot, skipping one that can't be finished now: a feather mission
     * the feathers left to find (in the worlds open now) could never finish, or one of a world
     * that can't be played (it needs Full Flight). A skipped one waits for the next lap.
     */
    private fun takeSeq(): Int {
        val n = POOL.size
        var tries = 0
        while (true) {
            val seq = dealtAt(nextSeq++)
            if (_missions.none { it.seq % n == seq % n } && possible(ActiveMission(seq, 0))) return seq
            // A whole lap with nothing dealable can't happen (most missions always are): never spin.
            if (++tries > 2 * n) return seq
        }
    }

    /** The mission (its [ActiveMission.seq]) at place [pos] of the deal: lap `pos / n`, in that lap's shuffled order. */
    internal fun dealtAt(pos: Int): Int {
        val n = POOL.size
        val lap = pos / n
        return lap * n + dealOrder(lap)[pos % n]
    }

    private var orderLap = -1
    private var orderSeed = 0L
    private var order = IntArray(0)

    /**
     * Lap [lap]'s order of the pool: a Fisher-Yates shuffle by [Rng] from [dealSeed] and the lap.
     * The first lap starts with the [STARTERS] gentle missions, in order, for a new player.
     */
    private fun dealOrder(lap: Int): IntArray {
        if (lap == orderLap && dealSeed == orderSeed && order.size == POOL.size) return order
        val n = POOL.size
        val a = IntArray(n) { it }
        val from = if (lap == 0) STARTERS else 0
        val rng = Rng(dealSeed * 1_000_003L + lap)
        for (i in n - 1 downTo from + 1) {
            val j = from + rng.nextInt(i - from + 1)
            val t = a[i]
            a[i] = a[j]
            a[j] = t
        }
        orderLap = lap
        orderSeed = dealSeed
        order = a
        return a
    }

    /** The seed of the shuffled deal (saved as `mseed`): one per save, from the day it was made ([seedDeal]). */
    var dealSeed = 0L
        private set
    private var seeded = false

    /**
     * Gives a save without one its deal's seed ([Menu] passes the phone's date, once). A save's seed
     * never changes after. Reading the save may already have dealt a mission from the unseeded
     * order ([repair], [retireStuck]): the new order is a different shuffle of the same lap, so the
     * deal goes back to the start of its lap ([takeSeq] skips the missions in slots).
     */
    fun seedDeal(seed: Long) {
        if (seeded) return
        dealSeed = seed
        seeded = true
        restartLap()
    }

    /** Moves the deal to the start of the lap it is on (after the [STARTERS] on the first lap). */
    private fun restartLap() {
        val n = POOL.size
        // A slot's own lap (seq / n), never seq + 1: a shuffled deal's slot can hold the pool's last mission.
        val lap = maxOf(nextSeq / n, _missions.maxOf { it.seq } / n)
        nextSeq = lap * n + if (lap == 0) STARTERS else 0
    }

    /**
     * A save from before the shuffled deal (version 13 and older) numbered its deal in pool
     * order: its slots keep their missions and progress, and the deal starts again at the start
     * of the lap it was on, shuffled (after the starters on the first lap).
     */
    internal fun restartDeal() {
        restartLap()
        // No seed or reroll day before version 14: such keys in an older save are junk.
        dealSeed = 0L
        seeded = false
        rerollDay = NO_DAY
    }

    /** The day (from the phone's date) the free reroll was last used, or [NO_DAY]. */
    var rerollDay = NO_DAY
        private set

    /**
     * One free reroll a day (#156), on one slot: earn-only, never sold. The daily's clock rules: a
     * different date from the last reroll's opens it again, so a wrong clock never locks it away
     * (moving the date about only buys more rerolls, and a reroll pays nothing).
     */
    fun canReroll(day: Long) = day != rerollDay

    /** Swaps slot [slot]'s mission for the next one dealt, from nothing, using [day]'s free reroll. False when it is used. */
    fun reroll(slot: Int, day: Long): Boolean {
        if (slot !in _missions.indices || !canReroll(day)) return false
        _missions[slot] = ActiveMission(takeSeq(), 0)
        // A one-run mission counts from the next run on (the menus are between runs).
        handedOutIn[slot] = lastGame?.let { it to it.runIndex }
        rerollDay = day
        return true
    }

    /**
     * Can [m] still be finished? Feather missions may not: feathers run out (each is found once).
     * A mission of one world can't while that world can't be played ([worldOpen]: Full Flight).
     */
    private fun possible(m: ActiveMission, open: (Int) -> Boolean = worldOpen): Boolean = when {
        m.def.world > 0 && !open(m.def.world) -> false
        m.def.kind == MissionKind.FEATHERS -> feathers.left(open) >= m.goal - m.progress
        m.def.kind == MissionKind.FEATHER_SET -> m.progress >= m.goal || feathers.setsLeft(open) > 0
        else -> true
    }

    /**
     * Swaps any feather mission that can't be finished any more (every feather it needs is found,
     * or locked away by a lapsed Full Flight) for the next mission, paying nothing. Returns true if
     * one was swapped. Runs after a finished run, on reading a save and when Full Flight changes.
     * A world closed only by an unconfirmed unlock ([closedKnown]) doesn't make a mission stuck.
     */
    fun retireStuck(game: Game? = null): Boolean {
        // A closed world the store hasn't confirmed (#267) counts as open here: never retire on it.
        val open: (Int) -> Boolean = if (closedKnown()) worldOpen else { _ -> true }
        var any = false
        for (i in _missions.indices) {
            val m = _missions[i]
            if (m.progress >= m.goal || possible(m, open)) continue
            _missions[i] = ActiveMission(takeSeq(), 0)
            handedOutIn[i] = game?.let { it to it.runIndex }
            any = true
        }
        return any
    }

    private fun checkAchievements(events: List<GameEvent>, game: Game, progress: Progress): Boolean {
        // A finished stage (not the daily) for the badges about clearing one.
        val result = if (GameEvent.FINISHED in events && game.mode == Mode.STAGE) game.result else null
        val bossDefeated = GameEvent.BOSS_DEFEATED in events
        var any = false
        // Every tick of a run: by index and with no lambda over a list (#58), so it allocates nothing
        // until a badge is earned.
        for (i in 0 until ACHIEVEMENTS.size) {
            val a = ACHIEVEMENTS[i]
            if (unlocked(i)) continue
            val earned = when (a.id) {
                // Old saves have stars but no stage count yet.
                "first" -> this[Stat.STAGES] >= 1 || progress.stars.isNotEmpty()
                "training3" -> threeStars(progress, 0)
                "meadow3" -> threeStars(progress, 1)
                "forest3" -> threeStars(progress, 2)
                "peak3" -> threeStars(progress, 3)
                "crow" -> bossDefeated && defeated(game, EntityKind.CROW)
                "owl" -> bossDefeated && defeated(game, EntityKind.OWL)
                "hawk" -> bossDefeated && defeated(game, EntityKind.HAWK)
                "dune4" -> threeStars(progress, 4)
                "vulture" -> bossDefeated && defeated(game, EntityKind.VULTURE)
                "volcano5" -> threeStars(progress, 5)
                "phoenix" -> bossDefeated && defeated(game, EntityKind.PHOENIX)
                "sky6" -> threeStars(progress, 6)
                "eagle" -> bossDefeated && defeated(game, EntityKind.STORM_EAGLE)
                "night7" -> threeStars(progress, 7)
                "bat" -> bossDefeated && defeated(game, EntityKind.BAT)
                "reef8" -> threeStars(progress, 8)
                "crab" -> bossDefeated && defeated(game, EntityKind.CRAB)
                "moon9" -> threeStars(progress, 9)
                "ufo" -> bossDefeated && defeated(game, EntityKind.UFO)
                "clock10" -> threeStars(progress, 10)
                "crowking" -> bossDefeated && defeated(game, EntityKind.CROW_KING)
                "bossFlawless" -> result != null && result.flawless && bossStage(game)
                "coins1000" -> this[Stat.COINS_EARNED] >= 1000
                "jumps500" -> this[Stat.JUMPS] >= 500
                "endless2000" -> game.mode == Mode.ENDLESS && !game.assist.any && game.score >= 2000
                "defeats100" -> this[Stat.DEFEATS] >= 100
                "throws200" -> this[Stat.THROWS] >= 200
                "missions10" -> this[Stat.MISSIONS] >= 10
                "distance10k" -> this[Stat.DISTANCE] >= 10_000
                "stars30" -> progress.totalStars() >= 30
                "allBig" -> result != null && result.allBigCoins && result.totalBigCoins >= 3
                "iron" -> progress.ironBadges.isNotEmpty()
                "time10" -> progress.timeStars.size >= 10
                // Feathers change only when a stage run finishes: checked then, not every tick.
                "feather1" -> result != null && stageIds.any { progress.feathers.complete(it, 1) }
                "feather3" -> result != null && stageIds.any { progress.feathers.complete(it, 3) }
                "featherWorld" -> result != null && worlds.any { progress.feathers.worldComplete(it) }
                // The true ending (batch 40): the gold Byrdman, granted with the ending (the last boss beaten).
                "golden" -> result != null && progress.goldEarned()
                else -> false
            }
            if (!earned) continue
            achievements = achievements or (1L shl i)
            pay(a.reward)
            lastRun.completed += "Achievement: ${a.name} (+${a.reward})"
            toast("Achievement: ${a.name}  +${a.reward}")
            any = true
        }
        return any
    }

    /** Every stage of [world] has 3 stars (false for a world with no stages). */
    private fun threeStars(progress: Progress, world: Int): Boolean {
        val ids = stageIdsByWorld.getOrNull(world) ?: return false
        if (ids.isEmpty()) return false
        for (i in 0 until ids.size) if (progress.starsFor(ids[i]) != 3) return false
        return true
    }

    /** A boss of [kind] in [game]'s stage is defeated. */
    private fun defeated(game: Game, kind: EntityKind): Boolean {
        val entities = game.level.entities
        for (i in 0 until entities.size) {
            val e = entities[i]
            if (e.kind == kind && game.isDefeated(e)) return true
        }
        return false
    }

    /** [game]'s stage has a boss in it. */
    private fun bossStage(game: Game): Boolean {
        val entities = game.level.entities
        for (i in 0 until entities.size) if (entities[i].kind.boss) return true
        return false
    }

    /** Something earned outside the goals (a feather hat): shown with the run's goals and as a toast. */
    fun announce(text: String) {
        lastRun.completed += text
        toast(text)
    }

    /**
     * A save numbered its missions against a pool of [oldSize] (before version 9, or any save from
     * before a later batch appended missions): move each slot's number to the same mission and
     * lap in today's longer pool. Missions are only ever appended to [POOL], so a mission keeps its
     * place within a lap. The deal's order is a shuffle of the whole pool, so a longer pool is a
     * different order: the deal goes back to the start of its lap ([takeSeq] skips the slots).
     */
    internal fun migratePool(oldSize: Int) {
        savedPool = null
        if (oldSize >= POOL.size) return
        fun move(seq: Int) = (seq / oldSize) * POOL.size + seq % oldSize
        for (i in _missions.indices) {
            _missions[i] = _missions[i].copy(seq = move(_missions[i].seq))
            // The progress read was clamped to the goal of the mission the old number meant today: read it again.
            pendingProgress[i]?.let { setProgress(i, it) }
        }
        nextSeq = move(nextSeq)
        restartLap()
    }

    /** A toast only, not a line in the run's results (the purchase arriving or lapsing, #196 #218). */
    fun notice(text: String) = toast(text)

    private fun toast(text: String) {
        if (toasts.size >= MAX_TOASTS) toasts.removeFirst()
        toasts.addLast(text)
    }

    /** The message to show now, if any. */
    val toast: String? get() = toasts.firstOrNull()

    /**
     * Moves the toasts on by one tick (call every tick, menus too). A toast only ages while it can
     * be seen ([shown], see [GoalsLayout.toastShown]), so one earned before opening Goals or
     * Settings, or before a tutorial prompt, is still there afterwards.
     */
    fun tickToasts(shown: Boolean = true) {
        if (toasts.isEmpty() || !shown) return
        if (++toastAge >= TOAST_TICKS) {
            toasts.removeFirst()
            toastAge = 0
        }
    }

    /**
     * Forgets everything (Settings, "reset progress"). The run on screen, if any, counts for
     * nothing afterwards: it banks no coins and moves no stats or missions.
     */
    fun clear() {
        voidRunOf = lastGame
        voidRunIndex = lastGame?.runIndex ?: -1
        bankedRunOf = null
        bankedRunIndex = -1
        bankedSoFar = 0
        bankedAll = false
        handedOutIn.fill(null)
        dealtOnHold = 0
        distanceUnits = 0f
        wallet = 0
        stats.fill(0)
        _missions.reset()
        nextSeq = 3
        rerollDay = NO_DAY
        zenUnits = 0f
        achievements = 0
        events.clear()
        eventRun = null
        eventSaveDue = false
        lastRun = RunReport()
        toasts.clear()
        toastAge = 0
    }

    /** Save keys, added to [Progress.encode]. None of them looks like a stage id. */
    fun encode(): List<String> =
        listOf("wallet=$wallet", "ach=$achievements", "mseq=$nextSeq", "pool=${POOL.size}") +
            listOfNotNull(if (seeded) "mseed=$dealSeed" else null, if (rerollDay != NO_DAY) "mroll=$rerollDay" else null) +
            _missions.withIndex().flatMap { (i, m) -> listOf("m$i=${m.seq}", "mp$i=${m.progress}") } +
            Stat.entries.map { "s.${it.key}=${stats[it.ordinal]}" }

    /** Reads one save key. Returns false if it isn't one of ours. Values are clamped. */
    internal fun decodeKey(key: String, raw: String): Boolean {
        val value = raw.toLongOrNull()
        when {
            key == "wallet" -> wallet = (value ?: 0).coerceIn(0, MAX).toInt()
            key == "ach" -> achievements = (value ?: 0) and ((1L shl ACHIEVEMENTS.size) - 1)
            key == "mseq" -> nextSeq = (value ?: 3).coerceIn(0, MAX_SEQ.toLong()).toInt()
            key == "pool" -> savedPool = value?.takeIf { it in 1..POOL.size.toLong() }?.toInt()
            // The shuffled deal's seed and the free reroll's day (version 14, #156).
            key == "mseed" -> value?.let { dealSeed = it; seeded = true }
            key == "mroll" -> rerollDay = value ?: NO_DAY
            key.length == 2 && key[0] == 'm' && key[1] in '0'..'2' -> {
                val i = key[1] - '0'
                val seq = value?.takeIf { it in 0..MAX_SEQ } ?: return true
                _missions[i] = ActiveMission(seq.toInt(), 0)
                pendingProgress[i]?.let { setProgress(i, it) }
            }
            key.length == 3 && key.startsWith("mp") && key[2] in '0'..'2' -> {
                val i = key[2] - '0'
                pendingProgress[i] = value ?: 0
                setProgress(i, value ?: 0)
            }
            key.startsWith("s.") -> {
                val s = Stat.entries.firstOrNull { it.key == key.removePrefix("s.") } ?: return true
                stats[s.ordinal] = (value ?: 0).coerceIn(0, MAX)
            }
            else -> return false
        }
        return true
    }

    private val pendingProgress = HashMap<Int, Long>()

    private fun setProgress(i: Int, p: Long) {
        val m = _missions[i]
        _missions[i] = m.copy(progress = p.coerceIn(0, m.goal.toLong()).toInt())
    }

    /** After decoding: no mission twice, and the deal is on no earlier lap than any mission in a slot. */
    internal fun repair() {
        pendingProgress.clear()
        val seen = HashSet<Int>()
        for (i in _missions.indices) {
            if (!seen.add(_missions[i].seq % POOL.size)) _missions[i] = ActiveMission(-1, 0)
        }
        nextSeq = maxOf(nextSeq, (_missions.maxOf { it.seq } / POOL.size) * POOL.size)
        for (i in _missions.indices) if (_missions[i].seq < 0) _missions[i] = ActiveMission(takeSeq(), 0)
        retireStuck()
    }

    companion object {
        /** [Goals.dealtOnHold]'s bits: one per slot. */
        const val ALL_SLOTS = 0b111

        const val BIG_COIN_WORTH = 5
        const val TOAST_TICKS = 150
        private const val MAX = 1_000_000_000L
        private const val MAX_SEQ = 1_000_000L

        fun runCoins(coins: Int, bigCoins: Int) = coins + BIG_COIN_WORTH * bigCoins

        /**
         * Stage rewards (polish P4, #89): every finish of a stage in [world] pays [clearReward], and its
         * first finish [firstClearBonus] on top. Both grow with the world, so the harder, longer later
         * stages (with fewer coins in them) pay more for a clear, and a player who finishes the whole
         * game buys about 60% of the shop taking 60% of the coins, about 70% taking them all (EconomyTest).
         */
        const val CLEAR_BASE = 10
        const val CLEAR_STEP = 3
        const val FIRST_CLEAR_BASE = 25
        const val FIRST_CLEAR_STEP = 11

        fun clearReward(world: Int) = CLEAR_BASE + CLEAR_STEP * world.coerceAtLeast(0)
        fun firstClearBonus(world: Int) = FIRST_CLEAR_BASE + FIRST_CLEAR_STEP * world.coerceAtLeast(0)

        private val stageIds: List<String> by lazy { Content.default.stages.map { it.id } }

        /** Every world with a stage, so a new world counts for the badges about "a whole world" without a list to update. */
        private val worlds: List<Int> by lazy { stageIds.map(Progress::worldOf).distinct() }

        /** Per world (by number), its stage ids in order: the 3-star badges read it every tick without filtering (#58). */
        private val stageIdsByWorld: List<List<String>> by lazy {
            val top = worlds.maxOrNull() ?: -1
            List(top + 1) { w -> stageIds.filter { Progress.worldOf(it) == w } }
        }

        /**
         * The missions (#156: about 60, across every world, power-ups, bosses, feathers, Zen,
         * Endless and the daily), three at a time in a shuffled deal (see `takeSeq`); after a lap
         * the pool starts again, harder. A mission's place here is its save number: only ever
         * append. The first [STARTERS] open a new player's first lap, in order.
         */
        val POOL = listOf(
            MissionDef(MissionKind.COINS, 50, 20, "Collect %d coins"),
            MissionDef(MissionKind.JUMPS, 100, 20, "Jump %d times"),
            MissionDef(MissionKind.SLIDES, 20, 25, "Slide %d times"),
            MissionDef(MissionKind.DEFEATS, 5, 30, "Defeat %d critters"),
            MissionDef(MissionKind.STAGES, 3, 40, "Finish %d stages"),
            MissionDef(MissionKind.THROWS, 30, 30, "Throw %d seeds"),
            MissionDef(MissionKind.DOUBLE_JUMPS, 40, 30, "Double jump %d times"),
            MissionDef(MissionKind.BIG_COINS, 5, 40, "Collect %d big coins"),
            MissionDef(MissionKind.FLAWLESS_STAGE, 1, 60, "Finish a stage without damage (one run, no assists)"),
            MissionDef(MissionKind.CHECKPOINTS, 10, 30, "Reach %d checkpoints"),
            MissionDef(MissionKind.ALL_BIG_COINS_STAGE, 1, 60, "Get every big coin in a stage (one run)"),
            MissionDef(MissionKind.COINS, 200, 50, "Collect %d coins"),
            MissionDef(MissionKind.ENDLESS_SCORE, 500, 60, "Score %d in Endless (one run, no assists)"),
            MissionDef(MissionKind.DEFEATS, 25, 60, "Defeat %d critters"),
            MissionDef(MissionKind.BOSSES, 1, 80, "Beat a boss"),
            MissionDef(MissionKind.POWER_UPS, 5, 40, "Pick up %d power-ups"),
            MissionDef(MissionKind.RUN_COINS, 40, 50, "Collect %d coins in one run"),
            MissionDef(MissionKind.DISTANCE, 3000, 50, "Run %d m"),
            MissionDef(MissionKind.STAGES, 10, 80, "Finish %d stages"),
            MissionDef(MissionKind.ENDLESS_SCORE, 1500, 100, "Score %d in Endless (one run, no assists)"),
            // Batch 27 (save version 9): appended, so every earlier mission keeps its place in a lap.
            MissionDef(MissionKind.FEATHERS, 5, 40, "Find %d hidden feathers"),
            MissionDef(MissionKind.FEATHER_SET, 1, 60, "Find every feather of one colour in a stage"),
            // Launch batch 13 (#156, save version 14): appended, so every earlier mission keeps its number.
            MissionDef(MissionKind.DAILIES, 2, 50, "Finish %d daily challenges"),
            MissionDef(MissionKind.DAILIES, 5, 90, "Finish %d daily challenges"),
            MissionDef(MissionKind.WORLD_STAGES, 3, 40, "Finish %d stages in ${Words.badgeWorld(1)}", world = 1),
            MissionDef(MissionKind.WORLD_STAGES, 3, 50, "Finish %d stages in ${Words.badgeWorld(2)}", world = 2),
            // One for each world that needs Full Flight: dealt only while it can be played.
            MissionDef(MissionKind.WORLD_STAGES, 2, 50, "Finish %d stages in ${Words.badgeWorld(3)}", world = 3),
            MissionDef(MissionKind.WORLD_STAGES, 2, 55, "Finish %d stages in ${Words.badgeWorld(4)}", world = 4),
            MissionDef(MissionKind.WORLD_STAGES, 2, 60, "Finish %d stages in ${Words.badgeWorld(5)}", world = 5),
            MissionDef(MissionKind.WORLD_STAGES, 2, 65, "Finish %d stages in ${Words.badgeWorld(6)}", world = 6),
            MissionDef(MissionKind.WORLD_STAGES, 2, 70, "Finish %d stages in ${Words.badgeWorld(7)}", world = 7),
            MissionDef(MissionKind.WORLD_STAGES, 2, 75, "Finish %d stages in ${Words.badgeWorld(8)}", world = 8),
            MissionDef(MissionKind.WORLD_STAGES, 2, 80, "Finish %d stages in ${Words.badgeWorld(9)}", world = 9),
            MissionDef(MissionKind.WORLD_STAGES, 2, 85, "Finish %d stages in ${Words.badgeWorld(10)}", world = 10),
            MissionDef(MissionKind.ZEN_DISTANCE, 500, 30, "Run %d m in Zen"),
            MissionDef(MissionKind.ZEN_DISTANCE, 2000, 60, "Run %d m in Zen"),
            MissionDef(MissionKind.SHIELDS, 3, 30, "Pick up %d shields"),
            MissionDef(MissionKind.MAGNETS, 3, 30, "Pick up %d magnets"),
            MissionDef(MissionKind.CHECKPOINTS, 50, 90, "Reach %d checkpoints"),
            MissionDef(MissionKind.ROCKETS, 2, 40, "Pick up %d rockets"),
            MissionDef(MissionKind.MEGAS, 2, 40, "Pick up %d mega power-ups"),
            MissionDef(MissionKind.SPRINGS, 10, 30, "Bounce on %d springs"),
            MissionDef(MissionKind.BREAKS, 5, 30, "Break %d blocks"),
            MissionDef(MissionKind.BOSS_HITS, 10, 50, "Hit bosses %d times"),
            MissionDef(MissionKind.BOSSES, 3, 100, "Beat %d bosses"),
            MissionDef(MissionKind.THROWS, 100, 50, "Throw %d seeds"),
            MissionDef(MissionKind.DEFEATS, 50, 80, "Defeat %d critters"),
            MissionDef(MissionKind.JUMPS, 300, 40, "Jump %d times"),
            MissionDef(MissionKind.DOUBLE_JUMPS, 100, 50, "Double jump %d times"),
            MissionDef(MissionKind.SLIDES, 60, 40, "Slide %d times"),
            MissionDef(MissionKind.CHECKPOINTS, 25, 60, "Reach %d checkpoints"),
            MissionDef(MissionKind.BIG_COINS, 15, 70, "Collect %d big coins"),
            MissionDef(MissionKind.COINS, 500, 80, "Collect %d coins"),
            MissionDef(MissionKind.DISTANCE, 8000, 80, "Run %d m"),
            MissionDef(MissionKind.STAGES, 5, 50, "Finish %d stages"),
            MissionDef(MissionKind.RUN_COINS, 80, 70, "Collect %d coins in one run"),
            MissionDef(MissionKind.ENDLESS_SCORE, 1000, 80, "Score %d in Endless (one run, no assists)"),
            MissionDef(MissionKind.POWER_UPS, 15, 60, "Pick up %d power-ups"),
            MissionDef(MissionKind.FEATHERS, 10, 70, "Find %d hidden feathers"),
        )

        /** The first missions of a new player's first lap, dealt in order before the shuffle: coins, jumps, slides. */
        const val STARTERS = 3

        /** No reroll used yet ([rerollDay]). */
        const val NO_DAY = Long.MIN_VALUE

        /** [POOL]'s size before the feather missions (save version 8 and older number their missions against it). */
        const val POOL_BEFORE_FEATHERS = 20

        /** [POOL]'s size before #156 grew it (save versions 9 to 13 number their missions against it). */
        const val POOL_BEFORE_DEAL = 22

        /** The most toasts waiting at once: a new one past this drops the oldest. */
        const val MAX_TOASTS = 6

        val ACHIEVEMENTS = listOf(
            AchievementDef("first", "First Flight", "Finish a stage", 20),
            AchievementDef("training3", "Top of the Class", "3 stars on all of ${Words.badgeWorld(0)}", 50),
            AchievementDef("meadow3", "Meadow Master", "3 stars on all of ${Words.badgeWorld(1)}", 100),
            AchievementDef("forest3", "Woods Master", "3 stars on all of ${Words.badgeWorld(2)}", 150),
            AchievementDef("crow", "Crow Tamer", "Beat the Giant Crow", 50),
            AchievementDef("owl", "Owl Outwitted", "Beat the Great Owl", 80),
            AchievementDef("bossFlawless", "Untouchable", "Finish a boss stage without damage, no assists", 100),
            AchievementDef("coins1000", "Nest Egg", "Earn 1000 coins", 50),
            AchievementDef("jumps500", "Bouncy", "Jump 500 times", 30),
            AchievementDef("endless2000", "Long Haul", "Score 2000 in one Endless run, no assists", 100),
            AchievementDef("defeats100", "Pest Control", "Defeat 100 critters", 60),
            AchievementDef("throws200", "Seed Slinger", "Throw 200 seeds", 30),
            AchievementDef("missions10", "Busy Bird", "Complete 10 missions", 50),
            AchievementDef("distance10k", "Marathon", "Run 10000 m", 50),
            AchievementDef("stars30", "Star Collector", "Earn 30 stars", 60),
            AchievementDef("allBig", "Treasure Hunter", "Every big coin in a stage", 30),
            // World 3 badges go last: a badge is a save bit, so earlier badges keep their bits.
            AchievementDef("peak3", "Peak Master", "3 stars on all of ${Words.badgeWorld(3)}", 200),
            AchievementDef("hawk", "Hawk Hunter", "Beat the Snow Hawk", 100),
            // Batch 16: Iron and time stars.
            AchievementDef("iron", "Iron Will", "Clear any stage in Iron, no assists", 100),
            AchievementDef("time10", "Speedster", "Earn 10 time stars", 100),
            // Batch 23: World 4, appended so every earlier badge keeps its bit.
            AchievementDef("dune4", "Dune Master", "3 stars on all of ${Words.badgeWorld(4)}", 250),
            AchievementDef("vulture", "Vulture Vanquisher", "Beat the Vulture", 120),
            // Batch 24: World 5, appended so every earlier badge keeps its bit.
            AchievementDef("volcano5", "Fire Walker", "3 stars on all of ${Words.badgeWorld(5)}", 250),
            AchievementDef("phoenix", "Phoenix Feather", "Beat the Phoenix", 120),
            // Batch 25: World 6, appended so every earlier badge keeps its bit (24 and 25).
            AchievementDef("sky6", "Cloud Walker", "3 stars on all of ${Words.badgeWorld(6)}", 250),
            AchievementDef("eagle", "Storm Chaser", "Beat the Thunder Hawk", 120),
            // Batch 26: World 7, the night city, the last world.
            AchievementDef("night7", "Rooftop Runner", "3 stars on all of ${Words.badgeWorld(7)}", 300),
            AchievementDef("bat", "Belfry Hero", "Beat the Giant Bat", 150),
            // Batch 27: hidden feathers, appended so every earlier badge keeps its bit (28 to 30).
            AchievementDef("feather1", "Feather Finder", "Find every Sky feather in a stage", 40),
            AchievementDef("feather3", "Rare Plumage", "Find every Violet feather in a stage", 100),
            AchievementDef("featherWorld", "Fully Fledged", "Find every Sky, Rose and Violet feather in a whole world", 300),
            // Batch 37: World 8, the coral reef, appended so every earlier badge keeps its bit (31 and 32).
            AchievementDef("reef8", "Reef Diver", "3 stars on all of ${Words.badgeWorld(8)}", 300),
            AchievementDef("crab", "Shell Shocker", "Beat the Giant Crab", 160),
            // Batch 38: World 9, the Moon, appended so every earlier badge keeps its bit (33 and 34).
            AchievementDef("moon9", "Moonwalker", "3 stars on all of ${Words.badgeWorld(9)}", 300),
            AchievementDef("ufo", "Close Encounter", "Beat the Giant UFO", 170),
            // Batch 39: World 10, the Clockwork Tower, appended so every earlier badge keeps its bit (35 and 36).
            AchievementDef("clock10", "Clockwork Climber", "3 stars on all of ${Words.badgeWorld(10)}", 300),
            AchievementDef("crowking", "Crow King Toppled", "Beat the Mecha Crow King", 200),
            // Batch 40: the true ending, appended so every earlier badge keeps its bit (37).
            AchievementDef("golden", "Golden Byrd", "Reach the ending and earn the gold Byrdman", 50),
        )

    }
}
