package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase

/** A move the tutorial asks for. */
enum class Move { TAP, DOUBLE_JUMP, HOLD, THROW, SLIDE }

/**
 * One stop of the tutorial: once the player is between [from] and [to] world units past the
 * start of chunk [chunk] (its first use in the stage), and able to do [move], the game waits
 * for it. [text] is the big prompt, [hint] the line under it.
 */
data class TutorialStep(val move: Move, val chunk: String, val from: Float, val to: Float, val textKey: String, val hintKey: String) {
    /** The prompt and its hint, from the string table (#17). */
    val text get() = Text[textKey]
    val hint get() = Text[hintKey]
}

/**
 * The guided Training 0-1, as plain Kotlin (no Android, JVM-tested).
 *
 * The game itself never knows about it. After each tick the view calls [check]: when the player
 * reaches the next stop the tutorial starts [waiting], and the view stops stepping the game
 * (no ticks at all, so the simulation and its replays are untouched). While waiting, each
 * tick's input from the touch goes to [accept]: the right gesture ends the wait and is played
 * as that tick's input; anything else is ignored.
 *
 * Resuming is not the same as learning the move: a stop counts as [answered] only once the game
 * shows the move really happened (a jump, a double jump, a seed thrown, a slide, or a jump held
 * for [HOLD_TICKS]). Otherwise the stop stays open and comes back while its window lasts. A stop
 * the player gets past some other way (already in the air, already sliding) is let go, but a
 * death brings back every unanswered stop from the respawn point on.
 */
class Tutorial(chunkStarts: List<Pair<Float, String>>, val steps: List<TutorialStep> = TRAINING) {
    /** Where each stop's window starts and ends, in world x. */
    val spots: List<ClosedFloatingPointRange<Float>> = steps.map { s ->
        val start = chunkStarts.firstOrNull { it.second == s.chunk }?.first
            ?: throw IllegalArgumentException("the stage has no chunk '${s.chunk}' for the ${s.move} stop")
        (start + s.from)..(start + s.to)
    }

    /** The next stop (the one being waited on, while [waiting]). */
    var index = 0
        private set

    /** The game is held until [accept] gets the right gesture. */
    var waiting = false
        private set

    /** Ended early by the skip button. */
    var skipped = false
        private set

    /** Which stops the player has really done. */
    val answered = BooleanArray(steps.size)

    /** The stop whose gesture was just accepted, until the game shows it happened (-1: none). */
    private var confirming = -1
    /** Ticks the "hold" stop's jump has been held so far. */
    private var heldTicks = 0

    /** Every stop has been passed (or skipped). */
    val done get() = index >= steps.size && confirming < 0

    /** The stop on screen now, or null when playing normally. */
    val current: TutorialStep? get() = if (waiting) steps[index] else null

    /** The stops actually shown, in order (tests). */
    val shown = ArrayList<Move>()

    /** Called after every game tick: confirms the move just made, and starts waiting at the next stop. */
    fun check(g: Game) {
        if (skipped) return
        if (GameEvent.RESPAWNED in g.events) {
            // Back at a checkpoint: every stop from here on that wasn't done is on again.
            waiting = false
            confirming = -1
            val x = g.player.x
            index = steps.indices.firstOrNull { !answered[it] && spots[it].endInclusive >= x } ?: steps.size
            return
        }
        if (confirming >= 0) confirm(g)
        if (confirming >= 0 || waiting || g.phase != Phase.RUNNING) return
        while (index < steps.size) {
            val x = g.player.x
            val spot = spots[index]
            if (answered[index] || x > spot.endInclusive) {
                index++ // done, or got past it some other way
                continue
            }
            if (x >= spot.start && ready(steps[index].move, g)) {
                waiting = true
                shown += steps[index].move
            }
            return
        }
    }

    /** The game stepped once after [accept]: did the move happen? */
    private fun confirm(g: Game) {
        val move = steps[confirming].move
        val ok: Boolean? = when (move) {
            Move.TAP -> GameEvent.JUMP in g.events
            Move.DOUBLE_JUMP -> GameEvent.DOUBLE_JUMP in g.events
            Move.THROW -> GameEvent.THROW in g.events
            Move.SLIDE -> GameEvent.SLIDE in g.events
            Move.HOLD -> when {
                heldTicks == 0 && GameEvent.JUMP !in g.events -> false
                !g.lastHeld -> false // let go too soon: that was a hop
                ++heldTicks >= HOLD_TICKS -> true
                else -> null // still holding: keep watching
            }
        }
        when (ok) {
            true -> {
                answered[confirming] = true
                index = confirming + 1
                confirming = -1
            }
            false -> confirming = -1 // not done: the stop stays open
            null -> Unit
        }
    }

    /**
     * While [waiting]: is [input] the gesture asked for? If so the wait ends and the caller plays
     * [input] this tick. [holding] says the finger was down as a held jump when [input] was read
     * (a quick tap is not a hold).
     */
    fun accept(input: Input, holding: Boolean): Boolean {
        if (!waiting) return true
        val ok = when (steps[index].move) {
            Move.TAP, Move.DOUBLE_JUMP -> input.jumpHeld
            Move.HOLD -> input.jumpHeld && holding
            Move.SLIDE -> input.slide
            Move.THROW -> input.throwSeed
        }
        if (ok) {
            waiting = false
            confirming = index
            heldTicks = 0
        }
        return ok
    }

    /** The skip button: the tutorial ends here. */
    fun skip() {
        waiting = false
        skipped = true
        confirming = -1
        index = steps.size
    }

    companion object {
        /** The stage the tutorial runs on. */
        const val STAGE = "0-1"

        /** The "hold" stop counts once the jump is held this many ticks (a tap lets go within ~7). */
        const val HOLD_TICKS = 15

        /**
         * The stops in 0-1, in the order the stage reaches them (see levels/stages.txt).
         * Offsets are world units from the chunk's left edge (a tile is 18).
         */
        val TRAINING = listOf(
            // gap2's hole is at 72..108: a tap here hops it (a hop carries ~53 units).
            TutorialStep(Move.TAP, "gap2", 58f, 66f, "tutorial_1", "tutorial_1_hint"),
            // gap3's hole is at 72..126, too wide for one hop: hop, then jump again at the top.
            TutorialStep(Move.TAP, "gap3", 56f, 64f, "tutorial_2", "tutorial_2_hint"),
            TutorialStep(Move.DOUBLE_JUMP, "gap3", 66f, 110f, "tutorial_3", "tutorial_3_hint"),
            // Open ground under the high big coin: room for a full held jump (~4.5 tiles up). The
            // window is long, so a hop that wasn't held lands inside it and is asked again.
            TutorialStep(Move.HOLD, "big_coin_high", 50f, 130f, "tutorial_4", "tutorial_4_hint"),
            // The cracked wall is at 162; the seed pouch at 36 is already picked up.
            TutorialStep(Move.THROW, "breakable_wall", 54f, 66f, "tutorial_5", "tutorial_5_hint"),
            // The low wall starts at 90: a slide from here gets under it.
            TutorialStep(Move.SLIDE, "low_ceiling", 66f, 74f, "tutorial_6", "tutorial_6_hint"),
        )

        /** The prompt for [step], with the throw mirrored for left-handed controls. */
        fun text(step: TutorialStep, leftHanded: Boolean): String =
            if (step.move == Move.THROW && leftHanded) Text["tutorial_throw_left"] else step.text

        /** Ready for [move] here: on the ground (or, for a double jump, at the top of a jump), finger up. */
        private fun ready(move: Move, g: Game): Boolean {
            val p = g.player
            return when (move) {
                Move.TAP, Move.HOLD -> p.onGround && !p.sliding && !g.lastHeld
                // Past coyote time, or the tap would be a ground jump, not a double jump.
                Move.DOUBLE_JUMP -> !p.onGround && p.coyote == 0 && !p.airJumpUsed && p.vy <= 0f && !g.lastHeld
                Move.SLIDE -> p.onGround && !p.sliding
                // A swipe during the cooldown throws nothing.
                Move.THROW -> p.onGround && g.seeds > 0 && g.seedCooldown == 0
            }
        }
    }
}
