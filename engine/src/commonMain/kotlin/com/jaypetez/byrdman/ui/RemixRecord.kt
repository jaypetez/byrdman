package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.core.StageDef
import com.jaypetez.byrdman.core.StageResult

/**
 * A remix best: the time to the flag, the course's [par] ([Remix.par]), the score on that run,
 * the course it was set on (so it can be raced again) and its content [stamp] ([Remix.stamp]).
 */
data class RemixBest(val ticks: Int, val score: Int, val course: Remix.Course, val par: Int, val stamp: String) {
    /** The time over par: what a best is ranked by, so a short course is no advantage. */
    val margin get() = ticks - par

    /** Does a finish [margin] over par scoring [score] beat this? The smaller margin wins; on a tie, the higher score. */
    fun beatenBy(margin: Int, score: Int) = margin < this.margin || (margin == this.margin && score > this.score)
}

/** What a finished remix did to the record: shown on its results screen. */
data class RemixOutcome(
    val course: Remix.Course,
    val ticks: Int,
    val score: Int,
    /** The best for this length after the run (null: none yet, e.g. only assisted runs). */
    val best: RemixBest?,
    val newBest: Boolean,
    val assisted: Boolean,
    /** This course's par: the run's [ticks] minus it is its margin. */
    val par: Int = 0,
) {
    val margin get() = ticks - par
}

/**
 * Remix records: the best per length ([Remix.LENGTHS]), ranked by time over the course's par,
 * with its course. Pure Kotlin, saved with [Progress] as
 * `r.5=<ticks>/<score>/<course>/<par>/<stamp>`.
 *
 * Rules (DESIGN.md, "Remix mode"): only a finished, unassisted run that a person played counts
 * (the menus pass no demo run here); a remix is never practice and has no Iron version. Any
 * course of the length counts: the bird can't stop, so the raw time mostly measures the course's
 * width, and the record is the margin over par instead. The best keeps its course so the player
 * can race it (and its ghost) again. A saved best whose course no longer builds the same pieces
 * from [content] (its stamp differs, or it can't be built at all) is dropped when read.
 */
class RemixRecord(private val content: Content = Content.default) {
    private val bests = SortedMap<Int, RemixBest>()

    fun best(pieces: Int): RemixBest? = bests[pieces]

    /** Records a finished remix of [course] with [result]. */
    fun record(course: Remix.Course, result: StageResult): RemixOutcome {
        val old = bests[course.pieces]
        val par = content.remixPar(course)
        val newBest = !result.assisted && !result.practice && (old == null || old.beatenBy(result.ticks - par, result.score))
        if (newBest) bests[course.pieces] = RemixBest(result.ticks, result.score, course, par, content.remixStamp(course))
        return RemixOutcome(course, result.ticks, result.score, bests[course.pieces], newBest, result.assisted, par)
    }

    /** What [record] would show for a run that records nothing (a demo run): the best as it stands. */
    fun shown(course: Remix.Course, result: StageResult) =
        RemixOutcome(course, result.ticks, result.score, bests[course.pieces], false, result.assisted, content.remixPar(course))

    /** Is the ghost of [course]'s length worth loading for a run of [course]? Only when it is the best's own course. */
    fun ghostWorthLoading(course: Remix.Course) = bests[course.pieces]?.course == course

    /** Forgets every best (Settings, "reset progress"). */
    fun clear() = bests.clear()

    /** Save keys, added to [Progress.encode]. None of them looks like a stage id. */
    fun encode(): List<String> =
        bests.map { (pieces, b) -> "${KEY}$pieces=${b.ticks}/${b.score}/${b.course.encode()}/${b.par}/${b.stamp}" }

    /** Reads one save key. Returns false if it isn't one of ours (only `r.5` and `r.10`). A damaged or stale value is dropped. */
    internal fun decodeKey(key: String, raw: String): Boolean {
        val pieces = Remix.LENGTHS.firstOrNull { key == "$KEY$it" } ?: return false
        val parts = raw.split('/')
        if (parts.size != 5) return true
        val ticks = parts[0].toIntOrNull()?.takeIf { it > 0 } ?: return true
        val score = parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return true
        val course = try { Remix.Course.decode(parts[2]) } catch (_: IllegalArgumentException) { return true }
        if (course.pieces != pieces) return true
        // Rebuilt from today's content: it must still build, to the same pieces, with the same par.
        if (!content.remixBuildable(course) || content.remixStamp(course) != parts[4]) return true
        val par = content.remixPar(course)
        if (parts[3].toIntOrNull() != par) return true
        bests[pieces] = RemixBest(ticks, score, course, par, parts[4])
        return true
    }

    companion object {
        private const val KEY = "r."

        /** "0:23.4": minutes, seconds and tenths (remixes are short, so tenths matter). */
        fun format(ticks: Int): String {
            val tenths = (ticks.toLong() * 10 + Config.TICKS_PER_SECOND - 1) / Config.TICKS_PER_SECOND
            return "${tenths / 600}:${(tenths / 10 % 60).toString().padStart(2, '0')}.${tenths % 10}"
        }

        /** "+1.2 s" or "-0.3 s": a margin over par, in seconds and tenths. */
        fun formatMargin(ticks: Int): String {
            val sign = if (ticks < 0) "-" else "+"
            val tenths = (kotlin.math.abs(ticks).toLong() * 10 + Config.TICKS_PER_SECOND - 1) / Config.TICKS_PER_SECOND
            return Text.format("remix_margin", "$sign${tenths / 10}.${tenths % 10}")
        }
    }
}

/**
 * When remix opens and what it draws from (see DESIGN.md, "Remix mode").
 *
 * - It opens once World 1 is finished (its boss beaten), as Endless does: before that there is
 *   only one world of pieces.
 * - A course draws from every world (1 and up) the player has unlocked: a world counts once its
 *   first stage is open. Training never counts (its pieces that a world uses count as World 1).
 * - Remix needs Full Flight ([FullFlightRules.Feature.REMIX]): [available] takes the player's
 *   entitlement ([Menu.fullFlight]). Without it the title's REMIX button opens the paywall.
 */
object RemixRules {
    /** Remix needs the Full Flight unlock (per the monetization rule). */
    val needsFullFlight: Boolean get() = FullFlightRules.Feature.REMIX.needsFullFlight

    /** The worlds a new course draws from: every unlocked world with remix pieces, sorted. */
    fun worlds(progress: Progress, stages: List<StageDef>, pieceWorlds: Set<Int>): List<Int> =
        stages.filter { progress.unlocked(it, stages) }.map { Progress.worldOf(it.id) }
            .filter { it >= 1 && it in pieceWorlds }.distinct().sorted()

    /** Remix can be played: World 1 is finished, and (since it needs it) the player has [fullFlight]. */
    fun available(progress: Progress, stages: List<StageDef>, fullFlight: Boolean): Boolean =
        FullFlightRules.open(FullFlightRules.Feature.REMIX, fullFlight) && progress.endlessUnlocked(stages)
}
