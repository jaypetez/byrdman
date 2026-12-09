package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config

/**
 * Photosensitivity (issue #70): how the things that used to blink are drawn. Pure Kotlin (JVM
 * tested by `FlashesTest`), shared by every renderer so no one draws a fast blink of its own.
 *
 * WCAG 2.3.1 allows at most three flashes a second. So nothing here toggles on and off: a hit boss
 * and a player who can't be hit are drawn steadily faded for as long as it lasts (the same look
 * reduced motion always had), and the two-frame flickers (the lightning crackle, a burning
 * fireball) swap frames no faster than three full cycles a second.
 */
object Flashes {
    /** A boss's alpha while it flashes from a hit: steadily faded, never blinking. */
    const val BOSS_HURT_ALPHA = 110

    /** The player's alpha while he can't be hit: steadily faded, never blinking. */
    const val INVINCIBLE_ALPHA = 120

    /** The most on/off cycles a second anything may make (WCAG 2.3.1). */
    const val MAX_HZ = 3

    /**
     * Ticks each frame of a two-frame flicker holds at [ticksPerSecond]: a full cycle is two of
     * these, so [MAX_HZ] at most. Rounded up, so a tick rate that doesn't divide evenly flickers
     * slower than the cap, never faster.
     */
    fun frameTicks(ticksPerSecond: Int): Int = (ticksPerSecond + 2 * MAX_HZ - 1) / (2 * MAX_HZ)

    /** [frameTicks] at the game's own tick rate. */
    val FLICKER_FRAME_TICKS = frameTicks(Config.TICKS_PER_SECOND)

    /** A boss's sprite alpha: [BOSS_HURT_ALPHA] the whole time it is [flashing], else opaque. */
    fun bossAlpha(flashing: Boolean): Int = if (flashing) BOSS_HURT_ALPHA else 255

    /** The player's sprite alpha: [INVINCIBLE_ALPHA] while [invincibleTicks] > 0, else opaque. */
    fun playerAlpha(invincibleTicks: Int): Int = if (invincibleTicks > 0) INVINCIBLE_ALPHA else 255

    /**
     * Which of a two-frame flicker's frames shows at [tick]: true for the first. It holds the first
     * frame with [still] (reduced motion), and otherwise swaps every [FLICKER_FRAME_TICKS].
     */
    fun firstFrame(tick: Int, still: Boolean): Boolean = still || (tick / FLICKER_FRAME_TICKS) % 2 == 0
}
