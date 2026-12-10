package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Bird
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Replay
import com.jaypetez.byrdman.core.StageResult
import kotlin.concurrent.Volatile
import kotlinx.datetime.LocalDate

/**
 * A saved ghost: the replay of the best run on one stage (or one day's daily), what it scored,
 * and [stamp], a hash of the game's state at its finish.
 *
 * The rules:
 *  - Only a finished, unassisted run that a person played becomes a ghost (no autopilot, no
 *    extra hearts, no slowed game), so every ghost is a run the player could match at full speed.
 *  - "Best" is the higher score; on a tie, the faster finish (fewer ticks). A run that only ties
 *    on both keeps the older ghost. A remix ranks like its record ([RemixBest]): the smaller
 *    time over its course's par, then the higher score (see [GhostStore.offer]).
 *
 * The stamp is the content check: a ghost is only played if replaying it today still reaches
 * the same finish. Any change to a stage's chunks, the daily course or the physics that the run
 * touches changes the end state, so such a ghost is dropped instead of wandering through walls.
 */
data class Ghost(val score: Int, val ticks: Int, val stamp: Long, val replay: Replay) {

    /** True when a run that scored [score] in [ticks] beats this ghost. */
    fun beatenBy(score: Int, ticks: Int) = score > this.score || (score == this.score && ticks < this.ticks)

    /** Replays the run now and checks it still finishes exactly as recorded (see [stamp]). */
    fun stillValid(content: Content = Content.default): Boolean {
        val g = try { replay.play(content) } catch (_: Exception) { return false }
        val r = g.result ?: return false
        return g.phase == Phase.FINISHED && r.score == score && r.ticks == ticks && stampOf(g) == stamp
    }

    /** `ghost2;score=1234;ticks=3456;end=<hex>` on the first line, the replay text on the second. */
    fun encode(): String = "$HEADER;score=$score;ticks=$ticks;end=${stamp.toULong().toString(16)}\n${replay.encode()}\n"

    companion object {
        private const val HEADER = "ghost2"

        /** The longest run a ghost may hold: 30 minutes of ticks. */
        const val MAX_TICKS = 60 * 60 * 30

        /** The game's state at the end of a run, hashed (64-bit FNV-1a of its fingerprint). */
        fun stampOf(g: Game): Long {
            var h = -0x340d631b7bdddcdbL
            for (ch in g.fingerprint()) {
                h = h xor ch.code.toLong()
                h *= 0x100000001b3L
            }
            return h
        }

        /** Reads [encode]'s text, or null when it is damaged in any way. Never expands more than [MAX_TICKS] inputs. */
        fun decode(text: String): Ghost? = try {
            val lines = text.trim().lines()
            require(lines.size == 2)
            val head = lines[0].split(';')
            require(head[0] == HEADER)
            val map = head.drop(1).associate { it.substringBefore('=') to it.substringAfter('=') }
            val score = map.getValue("score").toInt()
            val ticks = map.getValue("ticks").toInt()
            val stamp = map.getValue("end").toULong(16).toLong()
            val replay = Replay.decode(lines[1], maxInputs = MAX_TICKS)
            // [ticks] is the stage time; the inputs also hold the ticks spent waiting for the first tap.
            require(score >= 0 && ticks > 0 && replay.inputs.size >= ticks && !replay.assist.any)
            Ghost(score, ticks, stamp, replay)
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * The folder ghost files live in (#29): one text file per key (`<key>.txt`). The engine sees keys and
 * text only; `:androidApp`'s `FileGhostDir` keeps them in a folder of the app's files, and the iOS
 * app will keep them in its own.
 */
interface GhostDir {
    /** The size in bytes of [key]'s file, or null when there is none. */
    fun size(key: String): Long?

    /** [key]'s text, or null when reading it fails (an I/O error: the file is then left alone). */
    fun read(key: String): String?

    /**
     * Saves [text] as [key]'s file, whole or not at all: written beside it, then put in its place, so a
     * crash mid-write never leaves half a ghost. False when it could not be saved; it may also throw.
     */
    fun write(key: String, text: String): Boolean

    fun delete(key: String)

    /** Every saved key, with when its file was last written (any clock: only the order matters). */
    fun saved(): List<Pair<String, Long>>

    /** Deletes every file in the folder. */
    fun clear()
}

/**
 * Runs jobs one at a time, in the order given, off the game and UI threads (#29): the app's single
 * background thread (`java.util.concurrent.Executor` on Android, which is JVM-only).
 */
fun interface JobQueue {
    fun execute(job: () -> Unit)
}

/**
 * Ghost files: one small text file per stage (`ghosts/1-2.txt`), per day of the daily
 * (`ghosts/daily-20261126.txt`, only the [KEEP_DAILIES] most recently saved kept) and per remix
 * length (`ghosts/remix-5.txt`: the best run of that length, on its own course). Replays run
 * to a few kilobytes, so they stay out of the one-line progress save.
 *
 * Every read is checked: a file too big to be a ghost, damaged, saved under the wrong name, or
 * one that no longer replays to its recorded finish (see [Ghost.stamp]) is removed as if there
 * were no ghost. A read that merely fails (an I/O error) leaves the file alone.
 *
 * Its methods do disk I/O and replay whole runs: call them off the game and UI threads
 * (see [GhostKeeper]).
 */
class GhostStore(private val dir: GhostDir, private val content: Content = Content.default) {

    /** The ghost saved under [key], or null. */
    fun load(key: String): Ghost? {
        val size = dir.size(key) ?: return null
        if (size > MAX_FILE_BYTES) {
            dir.delete(key)
            return null
        }
        val text = dir.read(key) ?: return null
        val g = Ghost.decode(text)
        if (g == null || !fits(key, g.replay) || !g.stillValid(content)) {
            dir.delete(key)
            return null
        }
        return g
    }

    /**
     * A run under [key] finished with [result] and its [replay]. Saves it when it is the best
     * (see [Ghost]) and returns true. Refused: an assisted run, a replay that isn't of [key]'s
     * stage or day, and one that doesn't replay to [result].
     */
    fun offer(key: String, result: StageResult, replay: Replay): Boolean {
        if (result.assisted || replay.assist.any || result.ticks <= 0 || replay.inputs.size < result.ticks) return false
        if (replay.inputs.size > Ghost.MAX_TICKS || !fits(key, replay)) return false
        val end = try { replay.play(content) } catch (_: Exception) { return false }
        if (end.result?.score != result.score || end.result?.ticks != result.ticks) return false
        val ghost = Ghost(result.score, result.ticks, Ghost.stampOf(end), replay)
        val old = load(key)
        if (old != null && !beats(old, result, replay)) return false
        return try {
            // Written beside it and renamed (see [GhostDir.write]), so a crash mid-write never leaves half a ghost.
            if (!dir.write(key, ghost.encode())) return false
            if (key.startsWith(DAILY)) pruneDailies(key)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Keeps only the [KEEP_DAILIES] most recently saved daily ghosts, [justSaved] always among
     * them. By save time, not by the date in the name: days from a wrong clock (far in the
     * future) would otherwise sort first and push every real day out.
     */
    private fun pruneDailies(justSaved: String) {
        val others = dir.saved().filter { (key, _) -> key.startsWith(DAILY) && key != justSaved }
            .sortedByDescending { (_, written) -> written }
        others.drop(KEEP_DAILIES - 1).forEach { (key, _) -> dir.delete(key) }
    }

    /**
     * Does a run that finished with [result] ([replay]) beat [old]? A remix compares the time over
     * each course's par (the courses differ in width), then the score; everything else uses
     * [Ghost.beatenBy].
     */
    private fun beats(old: Ghost, result: StageResult, replay: Replay): Boolean {
        val course = replay.course
        val oldCourse = old.replay.course
        if (course == null || oldCourse == null) return old.beatenBy(result.score, result.ticks)
        val margin = result.ticks - content.remixPar(course)
        val oldMargin = old.ticks - content.remixPar(oldCourse)
        return margin < oldMargin || (margin == oldMargin && result.score > old.score)
    }

    /** All the saved ghost keys (tests). */
    fun keys(): List<String> = dir.saved().map { it.first }.sorted()

    /** Reset progress: every ghost goes too. */
    fun clear() = dir.clear()

    companion object {
        const val KEEP_DAILIES = 3

        /** No real ghost comes near this (a 30-minute run is a few kilobytes). */
        const val MAX_FILE_BYTES = 64 * 1024L
        private const val DAILY = "daily-"
        private const val REMIX = "remix-"

        /**
         * The key a stage's ghost is saved under: the stage id for the standard bird (as before
         * birds), `1-2.hopper` for another (batch 32). Ghosts are keyed by bird, so a run races
         * only its own bird's best: a dash or a glide never sets a ghost the standard bird can't
         * match, and a ghost always replays with the bird it was recorded with.
         */
        fun stageKey(stageId: String, bird: Bird = Bird.STANDARD) = if (bird == Bird.STANDARD) stageId else "$stageId.${bird.id}"

        /**
         * The key [game]'s ghost is recorded, loaded and saved under, or null for a run that has
         * no ghost: Endless and Zen, test levels, Iron (its runs restart in place, and its best
         * would mix with the plain stage's) and practice (it records nothing, and its retries jump
         * about the stage). A daily is keyed by [dailyDate], the date it is played for.
         */
        fun keyFor(game: Game, dailyDate: LocalDate): String? = when (game.mode) {
            // No ghost for a bonus stage (batch 28): its record is coins, not time. None for the credits flight (batch 40) either.
            // None for a run played on from its checkpoint (#246): its replay doesn't start at the stage's start.
            Mode.STAGE -> if (game.stageId == Game.CUSTOM || game.iron || game.practice || game.bonus || game.credits || game.resumed) null else stageKey(game.stageId, game.bird)
            Mode.DAILY -> dailyKey(dailyDate)
            Mode.ENDLESS -> null
            Mode.REMIX -> game.course?.let { remixKey(it.pieces) }
        }

        /** The key a remix length's ghost is saved under: `remix-5`, `remix-10`. */
        fun remixKey(pieces: Int) = REMIX + pieces

        /**
         * May [ghost] run beside [game]? Only on its own course: a remix ghost is the best of its
         * length, set on one seed and set of worlds, so a new course (or the same seed once more
         * worlds are open) has no ghost. Every other ghost is keyed by exactly what it runs on.
         */
        fun showsOn(ghost: Ghost, game: Game): Boolean = ghost.replay.course == game.course

        /** The key a day's daily ghost is saved under: `daily-yyyymmdd`. */
        fun dailyKey(date: LocalDate) = DAILY + date.year.toString().padStart(4, '0') +
            date.monthValue.toString().padStart(2, '0') + date.day.toString().padStart(2, '0')

        /** True when [replay] is a run of what [key] names: that stage, or that day's daily. */
        fun fits(key: String, replay: Replay): Boolean = when {
            key.startsWith(DAILY) -> replay.mode == Mode.DAILY && replay.seed == dailySeed(key)
            key.startsWith(REMIX) -> replay.mode == Mode.REMIX && replay.course?.let { remixKey(it.pieces) } == key
            else -> replay.mode == Mode.STAGE && stageKey(replay.stageId, replay.bird) == key
        }

        private fun dailySeed(key: String): Long? {
            val d = key.removePrefix(DAILY)
            if (d.length != 8 || !d.all(Char::isDigit)) return null
            return try {
                DailyRecord.seedFor(LocalDate(d.substring(0, 4).toInt(), d.substring(4, 6).toInt(), d.substring(6).toInt()))
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * Runs every [GhostStore] read and write on [executor] (one background thread in the app), so
 * the game and UI threads never wait on the disk or on a whole run being replayed. Jobs run in
 * the order given, so a save queued before a reset is erased by it.
 */
class GhostKeeper(val store: GhostStore, private val executor: JobQueue) {

    /** Ghosts saved so far (tests wait on it). */
    @Volatile var saved = 0
        private set

    /** Loads [key]'s ghost in the background and hands it (or null) to [then], on the background thread. */
    fun load(key: String, then: (Ghost?) -> Unit) = executor.execute { then(store.load(key)) }

    /** Offers a finished run in the background (see [GhostStore.offer]). */
    fun save(key: String, result: StageResult, replay: Replay) = executor.execute {
        if (store.offer(key, result, replay)) saved++
    }

    /** Reset progress: erases every ghost, after any save already queued. */
    fun clear() = executor.execute { store.clear() }
}

/**
 * A ghost playing alongside a run: its own [Game], built the way the recorded one was, stepped
 * one input per tick of the player's game. It never touches the player's game: no collisions,
 * no events, no sounds. It is [gone] once it finishes or runs out of inputs.
 */
class GhostRun(ghost: Ghost, content: Content = Content.default) {
    private val inputs: IntArray = ghost.replay.inputs.toIntArray()
    val game: Game = ghost.replay.start(content)
    var index = 0
        private set

    val gone get() = index >= inputs.size || game.phase == Phase.FINISHED

    /**
     * Player steps minus ghost inputs, fixed once both have started: while the ghost runs it
     * stays the same every tick (that is lockstep). [Long.MIN_VALUE] until then.
     */
    var lag = Long.MIN_VALUE
        private set

    /**
     * One tick of the [player]'s game just ran (it may still be waiting for its first tap). The
     * ghost waits with it, then starts on the same tick the player does (its own waiting ticks
     * are skipped at once), and from there steps once per tick. Only the ghost's own inputs ever
     * reach its game, so it plays back exactly as recorded. No allocation.
     */
    fun follow(player: Game) {
        if (game.phase == Phase.READY) {
            if (player.phase == Phase.READY) return
            while (!gone && game.phase == Phase.READY) step()
            lag = player.steps - index
            return
        }
        step()
    }

    /**
     * The ghost arrived (loaded in the background) after the player may have started, on the
     * step count [startedAt] (the player's [Game.steps] right after its first tap). Brings the
     * ghost to where lockstep puts it now: its start, plus one input per player tick since.
     */
    fun catchUp(player: Game, startedAt: Long) {
        if (player.phase == Phase.READY) return
        while (!gone && game.phase == Phase.READY) step()
        lag = startedAt - index
        while (!gone && player.steps - index > lag) step()
    }

    /** Steps the ghost's next recorded input. */
    fun step() {
        if (gone) return
        game.step(INPUTS[inputs[index++] and 7])
    }

    private companion object {
        /** Every input a replay letter can stand for, made once, so a tick allocates nothing. */
        val INPUTS = Array(8) { Input.fromCode(it) }
    }
}
