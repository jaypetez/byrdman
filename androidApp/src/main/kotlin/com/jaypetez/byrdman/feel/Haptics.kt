package com.jaypetez.byrdman.feel

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.jaypetez.byrdman.core.GameEvent

/** How strong a buzz is. */
enum class Buzz { LIGHT, MEDIUM, HEAVY }

/**
 * Which game moments buzz the phone. Pure Kotlin, tested on the JVM. Kept sparing on purpose
 * (Android's haptics guidance): only hits, deaths, boss moments, a big coin, the finish, and a
 * power-up (mega or a rocket) starting or running out.
 * Jumps, landings and coins happen too often to buzz.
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

    /** The one buzz for a tick's [events]: the strongest, or null for none. */
    fun buzzFor(events: Collection<GameEvent>): Buzz? = events.mapNotNull { BUZZES[it] }.maxOrNull()
}

/**
 * Plays [Buzz]es on the phone's vibrator, when the haptics setting is on. [play] only posts to
 * its own thread (the vibrator calls are IPC), so the game can call it while holding its lock.
 */
class Haptics(context: Context) {
    private val thread = android.os.HandlerThread("byrdman-haptics").apply { start() }
    private val handler = android.os.Handler(thread.looper)

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    @Volatile var enabled = true

    /** Buzzes asked for while haptics are on, vibrator or not (device tests check it: emulators often have none). */
    @Volatile var requested = 0
        private set

    fun play(buzz: Buzz) {
        if (!enabled) return
        requested++
        handler.post { vibrate(buzz) }
    }

    /** Stops the haptics thread (the activity is going away). */
    fun release() {
        thread.quitSafely()
    }

    private fun vibrate(buzz: Buzz) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(
                when (buzz) {
                    Buzz.LIGHT -> VibrationEffect.EFFECT_TICK
                    Buzz.MEDIUM -> VibrationEffect.EFFECT_CLICK
                    Buzz.HEAVY -> VibrationEffect.EFFECT_HEAVY_CLICK
                },
            )
        } else {
            val ms = when (buzz) {
                Buzz.LIGHT -> 12L
                Buzz.MEDIUM -> 25L
                Buzz.HEAVY -> 45L
            }
            VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        try {
            v.vibrate(effect)
        } catch (_: SecurityException) {
            // No VIBRATE permission (shouldn't happen: it's in the manifest). Stay quiet.
        }
    }
}
