package com.jaypetez.byrdman.feel

import com.jaypetez.byrdman.core.GameEvent

/** How strong a buzz is. */
enum class Buzz { LIGHT, MEDIUM, HEAVY }

/**
 * Which game moments buzz the phone. Pure Kotlin, shared by Android's vibrator and iOS's impact
 * feedback (#36), tested on the JVM and the iOS simulator. Kept sparing on purpose (Android's
 * haptics guidance): only hits, deaths, boss moments, a big coin, the finish, and a power-up (mega or
 * a rocket) starting or running out. Jumps, landings and coins happen too often to buzz.
 */
object HapticMap {
    private val BUZZES = mapOf(
        GameEvent.DIED to Buzz.HEAVY,
        GameEvent.BOSS_DEFEATED to Buzz.HEAVY,
        GameEvent.HURT to Buzz.MEDIUM,
        GameEvent.SHIELD_BREAK to Buzz.MEDIUM,
        GameEvent.FINISHED to Buzz.MEDIUM,
        GameEvent.BOSS_HIT to Buzz.LIGHT,
        GameEvent.BIG_COIN to Buzz.LIGHT,
        // Power-ups (batch 30): a light tick as mega or a rocket starts and as it runs out (the bird
        // can be hurt again); a magnet running out (MAGNET_END) doesn't buzz.
        GameEvent.MEGA to Buzz.LIGHT,
        GameEvent.ROCKET to Buzz.LIGHT,
        GameEvent.POWER_END to Buzz.LIGHT,
        GameEvent.FEATHER to Buzz.LIGHT,
    )

    /** The buzz for one event, or null for none. */
    fun buzzOf(event: GameEvent): Buzz? = BUZZES[event]

    /** The one buzz for a tick's [events]: the strongest, or null for none. */
    fun buzzFor(events: Collection<GameEvent>): Buzz? = events.mapNotNull { BUZZES[it] }.maxOrNull()
}
