package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.ResumePoint
import com.jaypetez.byrdman.core.StageDef
import com.jaypetez.byrdman.core.StageResult

/**
 * What the player has done: best stars per stage and the Endless best score. Pure Kotlin, saved
 * as one line of text (see [encode]) so the app can keep it in SharedPreferences.
 *
 * Unlocking: the first stage of world 0 and world 1 are open; every other stage opens when the
 * stage before it in its world is finished; a world's first stage opens when the previous world's
 * last stage (its boss) is finished. The previous world is the nearest one before it that has
 * stages, so World 7 opens after World 6's boss, or after World 5's while World 6 isn't built. A
 * world with any stage finished stays open. Endless opens once world 1 is finished (or, until worlds exist, any stage).
 *
 * Iron and time stars: once a stage has 3 stars its Iron version opens, and its target time
 * counts. An unassisted Iron clear earns the stage's Iron badge; an unassisted clear (Iron or not)
 * within [com.jaypetez.byrdman.core.TargetTimes] earns its time star.
 *
 * Two Endless bests: [endlessBest] is the **classic** best (key `endless`), from runs before
 * power-ups; it is kept and shown, small, but no run with power-ups ever changes it. Endless runs
 * now have power-ups (version 8), so their best is [endlessPowerBest] (key `endless.pu`): the
 * two are never compared (see DESIGN.md, for batch 18's leaderboards).
 */
class Progress(stars: Map<String, Int> = emptyMap(), var endlessBest: Int = 0) {
    private val _stars = HashMap(stars)

    /** The Endless best under the power-up rules (version 8): what an Endless run plays against and records. */
    var endlessPowerBest = 0

    /** Seasonal events' mission progress per event-year and the event hats earned (saved in the same line). */
    val events = EventRecord()

    /** The hidden feathers found, per stage and tier (batch 27, saved in the same line). */
    val feathers = FeatherRecord()

    /** The coin wallet, missions, achievements and lifetime stats (saved in the same line). */
    val goals = Goals(events, feathers)

    /** The skins and hats bought in the shop (and event and feather hats earned), and the ones on (saved in the same line). */
    val wardrobe = Wardrobe(events, feathers)

    /** The daily challenge's best of the day, streak and last reward paid (saved in the same line). */
    val daily = DailyRecord()

    /** Remix bests, one per length, each with its course (saved in the same line). */
    val remix = RemixRecord()
    /** The power-up upgrade levels bought in the shop (saved in the same line, version 8). */
    val upgrades = Upgrades()
    /** The birds bought in the shop and the one chosen (saved in the same line, version 10). */
    val birds = Birds()

    /** The secret bonus stages' coin bests (batch 28, saved in the same line, version 11). */
    val bonus = BonusRecord()

    /**
     * The credits flight's coins have been paid (batch 40, saved in the same line, version 13): its
     * first completion that caught coins pays them and sets this; a first flight that caught none
     * pays nothing and leaves it unset, so the coins wait for one that does (#181). A replay pays
     * and counts nothing.
     */
    var creditsPaid = false

    /**
     * The stage run on hold when the app last went to the background (#246, saved in the same line,
     * version 15), or null. If Android kills the app there, the next start plays it on from its last
     * checkpoint ([com.jaypetez.byrdman.core.Game.resume]). Set and cleared on every pause, used up
     * when it is played on.
     */
    var resume: ResumePoint? = null

    init {
        wardrobe.goldEarned = ::goldEarned
    }

    /**
     * The gold Byrdman is earned (batch 40, owner decision relayed mid-batch): granted with the
     * ending, by beating the last world's boss ([FINAL_STAGE]) once. Worked out from the stars,
     * never saved, so it can't disagree with them; a save that beat him before this version has it.
     */
    fun goldEarned(): Boolean = FINAL_STAGE?.let(::finished) == true

    val stars: Map<String, Int> get() = _stars

    private val _iron = SortedSet<String>()
    private val _timeStars = SortedSet<String>()

    /** Stages cleared in Iron, unassisted. */
    val ironBadges: Set<String> get() = _iron

    /** Stages finished within their target time, unassisted, with 3 stars. */
    val timeStars: Set<String> get() = _timeStars

    fun hasIron(stageId: String) = stageId in _iron
    fun hasTimeStar(stageId: String) = stageId in _timeStars

    /** A stage's Iron version and its target time open once it has 3 stars. */
    fun ironUnlocked(stageId: String) = starsFor(stageId) == 3

    fun starsFor(stageId: String) = _stars[stageId] ?: 0
    fun finished(stageId: String) = starsFor(stageId) > 0

    /**
     * Records a finished stage, keeping the best stars, and any Iron badge or time star it earned
     * (both need 3 stars, which this run itself may bring). Returns true if anything improved.
     */
    fun record(result: StageResult): Boolean {
        // Practice records nothing (the menus never pass one here; this is the last guard).
        if (result.practice) return false
        // A remix is no stage: its best goes to [remix] (the menus never pass one here either).
        if (result.stageId == com.jaypetez.byrdman.core.Remix.STAGE_ID) return false
        // A bonus stage has no stars: its coin best goes to [bonus] (the menus never pass one here either).
        if (com.jaypetez.byrdman.core.Bonus.isBonus(result.stageId)) return false
        val id = result.stageId
        var improved = false
        if (result.stars > starsFor(id)) {
            _stars[id] = result.stars
            starsTotal = -1
            improved = true
        }
        if (ironUnlocked(id)) {
            if (result.ironClear && _iron.add(id)) improved = true
            if (result.beatTarget && _timeStars.add(id)) improved = true
        }
        // Feathers found count once their run finishes (batch 27). Not an improvement: the results
        // say "New feather!" for them, never "New best!".
        feathers.record(result)
        return improved
    }

    /** An Endless run (with power-ups) scored [score]: it may beat [endlessPowerBest], never the classic [endlessBest]. */
    fun recordEndless(score: Int) {
        if (score > endlessPowerBest) endlessPowerBest = score
    }

    /** A classic best kept elsewhere (the app's old separate key, from before power-ups) joins [endlessBest]. */
    fun keepClassicBest(score: Int) {
        if (score > endlessBest) endlessBest = score
    }

    fun unlocked(stage: StageDef, stages: List<StageDef>): Boolean {
        val world = worldOf(stage.id)
        val inWorld = stages.filter { worldOf(it.id) == world }
        val i = inWorld.indexOf(stage)
        if (i > 0) return finished(inWorld[i - 1].id)
        if (world <= 1) return true
        // A world once played stays open, whatever opened it (World 7 opened by 5-5 before World 6
        // was built doesn't lock again when it is).
        if (inWorld.any { finished(it.id) }) return true
        val before = stages.map { worldOf(it.id) }.filter { it in 1 until world }.maxOrNull() ?: return false
        val previous = stages.filter { worldOf(it.id) == before }
        return finished(previous.last().id)
    }

    fun endlessUnlocked(stages: List<StageDef>): Boolean {
        val world1 = stages.filter { worldOf(it.id) == 1 }
        return if (world1.isNotEmpty()) finished(world1.last().id) else _stars.isNotEmpty()
    }

    /**
     * [totalStars] as last summed, or -1 when the stars changed since: the "30 stars" badge reads it
     * every tick of a run (#58), and summing a map's values makes an iterator each time.
     */
    private var starsTotal = -1

    fun totalStars(): Int {
        if (starsTotal < 0) starsTotal = _stars.values.sum()
        return starsTotal
    }

    /** Forgets everything: no stars, no Endless best, no coins, missions, badges, stats, shop items or daily record (Settings, "reset progress"). */
    fun clear() {
        _stars.clear()
        starsTotal = -1
        _iron.clear()
        _timeStars.clear()
        endlessBest = 0
        endlessPowerBest = 0
        goals.clear()
        wardrobe.clear()
        daily.clear()
        remix.clear()
        upgrades.clear()
        events.clear()
        feathers.clear()
        birds.clear()
        bonus.clear()
        creditsPaid = false
        resume = null
    }

    /**
     * `v=4;endless=123;0-1=3;0-2=1;wallet=40;ach=5;mseq=4;m0=0;mp0=12;...;s.jumps=310;...;skins=classic,robin;hats=none;skin=robin;hat=none;d.last=20418;d.streak=3;d.top=5;d.bday=20418;d.best=2140`.
     * Version 5 adds `iron=1-1,2-3` (Iron badges) and `time=1-1` (time stars).
     * Version 6 adds the remix bests, `r.5=<ticks>/<score>/<pieces>_<worlds>_<seed>` and `r.10=...`.
     * Version 7 adds `ev.halloween.2026=150,3,1` (event missions per event-year), `ev.hats=witch`
     * (event hats) and `ev.latest` / `ev.floor` (the events' clock rules).
     * Version 8 adds `up.magnet=1;up.mega=0;up.rocket=2` (power-up upgrade levels, [Upgrades]) and
     * `endless.pu=` (the Endless best with power-ups; `endless=` stays the classic one).
     * Version 9 (batch 27) adds the hidden feathers found, `fe.1-1=31,4,0` (each tier's bits, see
     * [FeatherRecord]), and two missions at the end of [Goals.POOL]: a save from before it has its
     * missions' numbers moved to the longer pool, so each slot keeps the same mission and progress.
     * Version 10 (batch 32) adds `birds=standard,hopper;bird=hopper` (the birds bought and the one
     * chosen, [Birds]); a save from before it has only the standard bird.
     * Version 11 (batch 28) adds the bonus stages' coin bests, `bn.1=121` ([BonusRecord]); a bonus
     * stage's unlock is never saved (it comes from the feathers).
     * Version 12 (polish P4) adds the day each bonus stage last paid its coins in full, `bd.1=20418`
     * ([BonusRecord]); a save from before it has none, so each pays in full on its next finish.
     * Version 13 (batch 40) adds `credits=1`: the credits flight's coins are paid ([creditsPaid]); a
     * save from before it has them unpaid, so the flight pays on its first completion that catches
     * coins (a coinless one leaves them waiting, #181).
     * Version 14 (launch batch 13, #156) deals the missions in a shuffled order: `mseq=` becomes the
     * place in that deal, `mseed=` its seed and `mroll=` the day the free reroll was last used. A
     * save from before it keeps every slot's mission and progress, and its deal starts again at the
     * start of the lap it was on ([Goals.restartDeal]); a `mseed` or `mroll` key in it is junk and goes.
     * Version 15 (launch batch 18, #246) adds `run=1-3,2,...` ([resume], see [ResumePoint.encode]): the
     * stage run on hold when the app was last put in the background. A save from before it has none,
     * so a `run=` key in it is junk and goes.
     * Version 16 (launch batch 25, #283) adds the furthest x the run on hold had reached, as `run=`'s
     * last field ([ResumePoint.reached]), so its stats count only new ground once it plays on. A run
     * kept by version 15 has no such field and reads it as 0 (unknown: the stats count from its
     * checkpoint, as before); one in an older save is junk and goes.
     * Version 17 (launch batch 27, #292) adds `run.m=5`, saved only with a run on hold: the mission
     * slots (bits, slot i is 1 shl i) handed out during that run, so once it plays on after the
     * process is killed their one-run missions still count only from the next run. A save from before
     * it has none (those missions count the run on hold, as before); a `run.m` key in it is junk and goes.
     * Version 1 had no goal keys, version 2 no shop keys, version 3 no daily keys, version 4 no
     * Iron or time keys, version 5 no remix keys, version 6 no event keys, version 7 no upgrade
     * keys, version 8 no feather keys, versions 9 and 10 no bonus keys and version 11 no bonus pay days; they and saves from before
     * the version key read the same way (with only the free skin and hat, no daily played, no badges,
     * no remix bests, no event progress, every power-up at level 0, no feathers found, no bonus bests or pay days).
     */
    fun encode(): String =
        (
            listOf("v=$VERSION", "endless=$endlessBest", "endless.pu=$endlessPowerBest") + _stars.toSorted().map { (k, v) -> "$k=$v" } +
                listOf("iron=${_iron.joinToString(",")}", "time=${_timeStars.joinToString(",")}") +
                goals.encode() + wardrobe.encode() + daily.encode() + remix.encode() +
                events.encode() + upgrades.encode() + feathers.encode() + birds.encode() + bonus.encode() +
                listOfNotNull(
                    if (creditsPaid) "$CREDITS_KEY=1" else null,
                    resume?.let { "$RESUME_KEY=${it.encode()}" },
                    // The missions handed out during the run on hold (17, #292): only with a run on hold.
                    goals.dealtThisRun().takeIf { resume != null && it != 0 }?.let { "$RESUME_DEALT_KEY=$it" },
                )
            ).joinToString(";")

    companion object {
        /** The save format. Bump it when the meaning of a key changes, and read the old one in [decode]. */
        const val VERSION = 17

        /** The first version that saves which missions were handed out during the run on hold (#292, `run.m=`). */
        const val RESUME_DEALT_VERSION = 17

        /** The save key of the missions handed out during the run on hold ([Goals.dealtOnHold]). */
        const val RESUME_DEALT_KEY = "run.m"

        /** The first version whose run on hold says how far it had got (#283, `run=`'s last field). */
        const val RESUME_REACHED_VERSION = 16

        /** The first version with the stage run on hold (#246, `run=`). */
        const val RESUME_VERSION = 15

        /** The save key of [resume]. */
        const val RESUME_KEY = "run"

        /** The first version whose missions are dealt in a shuffled order, with a daily reroll (#156, `mseed=`, `mroll=`). */
        const val DEAL_VERSION = 14

        /** The first version with the credits flight's "paid" flag (batch 40, `credits=`). */
        const val CREDITS_VERSION = 13

        /** The save key of [creditsPaid]. */
        const val CREDITS_KEY = "credits"

        /** The last world's last stage (its boss), from the game's content: beating it is the end of the game. */
        val FINAL_STAGE: String? by lazy { finalStageOf(com.jaypetez.byrdman.core.Content.default.stages) }

        /** The last world's (1 and up) last stage in [stages], or null. */
        fun finalStageOf(stages: List<StageDef>): String? =
            stages.map { worldOf(it.id) }.filter { it >= 1 }.maxOrNull()?.let { w -> stages.lastOrNull { worldOf(it.id) == w }?.id }

        /** The first version with the bonus stages' full-pay days (polish P4, `bd.`, after 11's bests). */
        const val BONUS_PAY_VERSION = 12

        /** The first version with the bonus stages' bests (batch 28, after batch 32's birds at 10). */
        const val BONUS_VERSION = 11

        /** The first version whose missions are numbered against the pool with the feather missions (see [Goals.migratePool]). */
        const val FEATHER_VERSION = 9

        /** The first version with birds (batch 32): older saves have only the standard bird. */
        const val BIRDS_VERSION = 10

        private val STAGE_ID = Regex("""\d+-\d+""")

        /** The world number of a stage id like "1-3" (the part before the dash). */
        fun worldOf(stageId: String) = stageId.substringBefore('-').toIntOrNull() ?: 0

        /** Reads [encode]'s text; anything unreadable is skipped rather than lost wholesale. */
        fun decode(text: String?): Progress {
            val p = Progress()
            if (text.isNullOrBlank()) return p
            var version = 0
            for (part in text.split(';')) {
                val key = part.substringBefore('=', "")
                val raw = part.substringAfter('=', "")
                // Wallet, missions, badges and stats (version 2). Other keys fall through.
                if (p.goals.decodeKey(key, raw)) continue
                // Shop items bought and worn (version 3).
                if (p.wardrobe.decodeKey(key, raw)) continue
                // The daily challenge's record (version 4).
                if (p.daily.decodeKey(key, raw)) continue
                // Remix bests (version 6).
                if (p.remix.decodeKey(key, raw)) continue
                // Seasonal events: mission progress per event-year and event hats (version 7).
                if (p.events.decodeKey(key, raw)) continue
                // Power-up upgrade levels (version 8).
                if (p.upgrades.decodeKey(key, raw)) continue
                // Hidden feathers found (version 9).
                if (p.feathers.decodeKey(key, raw)) continue
                // Birds bought and chosen (version 10).
                if (p.birds.decodeKey(key, raw)) continue
                // Bonus stages' coin bests (version 11) and full-pay days (version 12).
                if (p.bonus.decodeKey(key, raw)) continue
                // The stage run on hold (version 15): unreadable text is dropped, never half-used.
                if (key == RESUME_KEY) {
                    p.resume = ResumePoint.decode(raw)
                    continue
                }
                // The missions handed out during it (version 17): slot bits; anything else reads as none.
                if (key == RESUME_DEALT_KEY) {
                    p.goals.dealtOnHold = raw.toIntOrNull()?.takeIf { it in 0..Goals.ALL_SLOTS } ?: 0
                    continue
                }
                // Iron badges and time stars (version 5): stage ids, anything else is skipped.
                if (key == "iron" || key == "time") {
                    val ids = raw.split(',').filter { STAGE_ID.matches(it) }
                    (if (key == "iron") p._iron else p._timeStars).addAll(ids)
                    continue
                }
                val value = raw.toIntOrNull() ?: continue
                when {
                    // The format version: 2 to 8 only added keys; 9 also moved the mission numbers, 10 added birds (below), 11 to 13 only added keys.
                    key == "v" -> version = value
                    key == "endless" -> p.endlessBest = maxOf(0, value)
                    key == "endless.pu" -> p.endlessPowerBest = maxOf(0, value)
                    // The credits flight's coins paid (version 13): only 1 means paid.
                    key == CREDITS_KEY -> p.creditsPaid = value == 1
                    // Only stage ids ("1-3") hold stars: a key from a newer save is skipped, not miscounted.
                    STAGE_ID.matches(key) && value in 1..3 -> {
                        p._stars[key] = value
                        p.starsTotal = -1
                    }
                }
            }
            // A badge or time star needs 3 stars: one without them (an edited save) is dropped.
            p._iron.retainAll { p.ironUnlocked(it) }
            p._timeStars.retainAll { p.ironUnlocked(it) }
            // Missions are numbered against the pool's size, saved as `pool=` (version 9 on). A save
            // without it is from before the feather missions (version 8 and older: 20), or from this
            // batch's own builds before the key (today's size). Renumbering to today's pool is then
            // a no-op on every later read. A later growth of the pool (a saved `pool=` below today's)
            // renumbers too, and starts the deal again at the start of its lap: the shuffle of a
            // longer pool is a different order (`Goals.migratePool`).
            p.goals.migratePool(
                p.goals.savedPool ?: when {
                    version < FEATHER_VERSION -> Goals.POOL_BEFORE_FEATHERS
                    version < DEAL_VERSION -> Goals.POOL_BEFORE_DEAL
                    else -> Goals.POOL.size
                },
            )
            // The shuffled deal (14): an older save's deal was in pool order; it starts again, shuffled.
            if (version < DEAL_VERSION) p.goals.restartDeal()
            p.goals.repair()
            p.events.repair()
            p.feathers.repair()
            // Migrations run in version order: nothing before 11 had bonus keys, so a `bn.` key in an
            // older save is junk (an edited save) and goes.
            if (version < BONUS_VERSION) p.bonus.clear()
            // Pay days (12): none before it, so a `bd.` key in an older save is junk too.
            if (version < BONUS_PAY_VERSION) p.bonus.clearPayDays()
            p.bonus.repair()
            // The credits flight's "paid" flag (13): none before it, so a `credits=` key in an older save is junk too.
            if (version < CREDITS_VERSION) p.creditsPaid = false
            // The run on hold (15): none before it, so a `run=` key in an older save is junk too.
            if (version < RESUME_VERSION) p.resume = null
            // How far the run on hold had got (16): unknown before it, so it reads as 0.
            if (version < RESUME_REACHED_VERSION) p.resume = p.resume?.copy(reached = 0)
            // The missions handed out during the run on hold (17): unknown before it (none held back, as
            // before), and meaningless without a run on hold.
            if (version < RESUME_DEALT_VERSION || p.resume == null) p.goals.dealtOnHold = 0
            // Before the wardrobe's repair: the gold Byrdman skin worn is kept only while it is granted with the ending (the last boss beaten once, `goldEarned`).
            p.wardrobe.repair()
            p.daily.repair()
            // Migrations, oldest first, each for saves older than its version. Birds (10): a save from
            // before them has only the standard bird, chosen, whatever bird keys an edit left in it.
            if (version < BIRDS_VERSION) p.birds.clear()
            p.birds.repair()
            return p
        }
    }
}
