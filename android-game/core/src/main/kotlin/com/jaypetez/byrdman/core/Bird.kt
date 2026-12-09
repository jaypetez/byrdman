package com.jaypetez.byrdman.core

/**
 * Which bird plays (batch 32): the [STANDARD] bird, or one of four with an ability. Bought in the
 * shop with coins earned in play, never with money.
 *
 * A game option like [Assist] and [PowerUps]: kept by [Game.copy], written into [Game.fingerprint]
 * and [Replay] only when it isn't [STANDARD] (so every run without one, every golden digest and
 * every saved ghost keeps its text), and recorded in a stage's [StageResult].
 *
 * **Ranked runs use the standard bird** (the owner's decision on #47): Endless (its best is the
 * leaderboard's), the daily, Iron and remixes (bests compared per length) always play [STANDARD],
 * whatever is asked for ([Game.birdAllowed]). Stages, practice and Zen play the chosen bird.
 *
 * An ability changes only how the bird moves on foot. A ride keeps its own physics, so while
 * riding ([Game.ridesIgnore]) no ability acts; the tough bird's extra heart stays (it is no
 * movement). A rocket burst flies itself at the standard pace.
 */
enum class Bird(val id: String) {
    STANDARD("standard"),

    /** The high jumper: while jump is held on the way up, gravity is [Config.HOPPER_RISE] of the usual, so a held jump (or double jump) goes about a quarter higher; a tap hops as usual, and a spring, cloud or updraft is not its jump ([Game.ownJump]). */
    HOPPER("hopper"),

    /** The quick dasher: a slide on the ground is a dash, at [Config.DASH_FACTOR] times the run speed for up to [Config.DASH_TICKS], then a [Config.DASH_COOLDOWN] wait ([Game.dashLeft]). */
    DASHER("dasher"),

    /** The glider: holding jump while falling glides, the fall held to [Config.GLIDE_FALL] a tick. */
    GLIDER("glider"),

    /** The tough bird: one extra heart ([Config.TOUGH_HEARTS]), but it runs at [Config.TOUGH_PACE] of the run speed (a chasing wall and a flood keep pace with it). */
    TOUGH("tough");

    /** Hearts on top of the usual (and any assist's). */
    val extraHearts get() = if (this == TOUGH) Config.TOUGH_HEARTS else 0

    /** How a replay writes it (only when not [STANDARD]): `b` and the id, e.g. `bhopper`. */
    val code get() = "b$id"

    companion object {
        /** The bird with [id], or null. */
        fun of(id: String?): Bird? = entries.firstOrNull { it.id == id }

        /** Reads [code]'s text, or null when it isn't a bird's (the standard bird is never written). */
        fun decode(text: String): Bird? =
            if (text.startsWith("b")) of(text.removePrefix("b"))?.takeIf { it != STANDARD } else null
    }
}
