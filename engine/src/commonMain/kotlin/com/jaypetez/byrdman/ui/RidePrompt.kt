package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.RideKind

/**
 * What a ride's press does, said on screen when the bird gets on (#204): a ride changes the
 * controls (hold to rise, tap to dodge, tap in the air to flip), and a player who isn't told
 * guesses and falls. Shown for the first seconds of every ride, the tutorial's way ("TAP TO JUMP"
 * and a line under it), with the gesture's icon. Looks only: the sim never knows about it.
 */
object RidePrompt {
    /** How long a prompt stays up after getting on (it goes sooner if he gets off). */
    const val SHOW_TICKS = 4 * Config.TICKS_PER_SECOND

    /** One ride's prompt: the [gesture]'s icon, the [title] and a [hint] under it. */
    data class Prompt(val gesture: Gesture, val titleKey: String, val hintKey: String) {
        /** From the string table (#17). */
        val title get() = Text[titleKey]
        val hint get() = Text[hintKey]
    }

    private val PROMPTS: Map<RideKind, Prompt> = mapOf(
        RideKind.GLIDER to Prompt(Gesture.HOLD, "ride_glider", "ride_glider_hint"),
        RideKind.CART to Prompt(Gesture.TAP, "ride_cart", "ride_cart_hint"),
        RideKind.BOARD to Prompt(Gesture.TAP, "ride_board", "ride_board_hint"),
        RideKind.BUBBLE to Prompt(Gesture.TAP, "ride_bubble", "ride_bubble_hint"),
    )

    /** [kind]'s prompt. */
    fun of(kind: RideKind): Prompt = PROMPTS.getValue(kind)

    /**
     * The prompt's panel on a [w] x [h] screen, [half] wide either side of the centre (from its
     * measured text): just under the HUD, 15 units tall. Toasts keep clear of it
     * ([GoalsLayout.toastAvoids]).
     */
    fun panel(w: Float, h: Float, half: Float): Button {
        val u = h / 100f
        val top = ReadyLayout.hudBottom(h) + 1.5f * u
        return Button("ridePrompt", w / 2 - half, top, w / 2 + half, top + 15 * u, enabled = false)
    }

    /**
     * Which prompt is up, if any: set by a MOUNT event, kept for [SHOW_TICKS] game ticks while the
     * bird stays on, and gone when he gets off or the run stops (a death, the finish). Fed one game
     * tick at a time ([update]); allocates nothing.
     */
    class Timer {
        private var kind: RideKind? = null
        private var left = 0

        /** The prompt to draw now, or null. */
        val showing: Prompt? get() = kind?.let { if (left > 0) of(it) else null }

        /** Ticks the prompt has left (tests). */
        val ticksLeft: Int get() = if (kind == null) 0 else left

        /** One game tick: its [events], the [ride] the bird is on after it, and the [phase]. */
        fun update(events: List<GameEvent>, ride: RideKind?, phase: Phase) {
            if (GameEvent.MOUNT in events && ride != null) {
                kind = ride
                left = SHOW_TICKS
                return
            }
            if (ride == null || ride != kind || phase != Phase.RUNNING) {
                clear()
                return
            }
            if (left > 0) left--
            if (left == 0) kind = null
        }

        /** Nothing up (a new game). */
        fun clear() {
            kind = null
            left = 0
        }
    }
}
