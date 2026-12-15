package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Recorder
import com.jaypetez.byrdman.ui.Ghost
import com.jaypetez.byrdman.ui.GhostKeeper
import com.jaypetez.byrdman.ui.GhostRun
import com.jaypetez.byrdman.ui.GhostStore
import com.jaypetez.byrdman.ui.JobQueue

/**
 * A [GameHost]'s best-run ghosts (#110), by Android's `GameView` rules: every run that can have a ghost is
 * recorded, the saved one runs beside it, and a finished run is offered as the new best ([GhostStore.offer]).
 *
 * [keeper] reads, replays and writes ghosts on its own thread. What it loaded comes back through [onHost],
 * which runs jobs on the host's thread (the iOS app's main queue): everything here is used from that one only.
 */
class HostGhosts(private val keeper: GhostKeeper, private val onHost: JobQueue) {
    /** Which run is on: a ghost that arrives for an older one is dropped. */
    private var token = 0
    private var key: String? = null
    private var recorder: Recorder? = null
    private var showing = false

    /** The player's [Game.steps] right after the first tap of this run, or -1 before it (for a ghost that arrives late). */
    private var startedAt = -1L

    /** The ghost running beside the player now, or null. */
    var running: GhostRun? = null
        private set

    /** Its game, to draw; null once it has finished. */
    val game: Game? get() = running?.takeIf { !it.gone }?.game

    /** Ghosts saved so far (tests). */
    val saved: Int get() = keeper.saved

    /**
     * [g] is a new run, whose ghost is kept under [key] (null: a run that has none, [GhostStore.keyFor]).
     * With [show], the saved ghost is loaded and joins it.
     */
    fun begin(g: Game, key: String?, show: Boolean) {
        forget()
        if (key == null) return
        this.key = key
        recorder = Recorder(g)
        showing = show
        if (!show) return
        val mine = token
        keeper.load(key) { ghost -> if (ghost != null) onHost.execute { join(mine, g, ghost) } }
    }

    /** A loaded ghost joins run [mine], caught up to the player when they have already started. */
    private fun join(mine: Int, g: Game, ghost: Ghost) {
        if (mine != token || !showing || !GhostStore.showsOn(ghost, g)) return
        val run = GhostRun(ghost)
        if (startedAt >= 0) {
            // Started long ago (a slow disk): skip this run's ghost rather than freeze to catch up.
            if (g.steps - startedAt > MAX_CATCH_UP) return
            run.catchUp(g, startedAt)
        }
        if (!run.gone) running = run
    }

    /** One tick of [g] with [input], recorded; then the ghost's own tick. */
    fun step(g: Game, input: Input) {
        val rec = recorder
        if (rec != null && rec.game === g) rec.step(input) else g.step(input)
        if (startedAt < 0 && GameEvent.STARTED in g.events) startedAt = g.steps
        val run = running ?: return
        run.follow(g)
        if (run.gone) running = null
    }

    /** [g] finished. With [keep] (a person's run, that counts) it is offered as the best; the rest is checked in the background. */
    fun finished(g: Game, keep: Boolean) {
        val rec = recorder?.takeIf { it.game === g }
        val k = key
        val r = g.result
        forget()
        if (keep && rec != null && k != null && r != null) keeper.save(k, r, rec.replay())
    }

    /** GHOST: OFF stops the ghost at once; turned on again, it shows from the next run. The run is still recorded. */
    fun hide() {
        showing = false
        running = null
    }

    /** The run being played has no ghost and leaves none. */
    fun forget() {
        token++
        key = null
        recorder = null
        startedAt = -1
        hide()
    }

    /** The progress was erased: every ghost goes too, and the run on hold can't save one any more. */
    fun clear() {
        keeper.clear()
        forget()
    }

    private companion object {
        /** The most ticks a late ghost may be caught up by (2 s), as on Android. */
        const val MAX_CATCH_UP = 120
    }
}
