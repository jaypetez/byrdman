package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.feel.Buzz
import com.jaypetez.byrdman.feel.HapticMap

/**
 * The sounds and the buzz a [GameHost] asked for since the shell last took them (#36): the iOS app reads
 * them after each frame, plays them, and [clear]s. The same choices Android's GameView makes as it ticks:
 * each tick's effects are [SoundMap.sfxFor]'s (each at most once a tick, a death alone, a run's end the
 * game-over jingle alone), a menu tap clicks, and a tick's strongest buzz is [HapticMap]'s, only while
 * the haptics setting is on.
 *
 * Allocates nothing: the ids are [SoundMap]'s own strings, kept in a fixed array. Past [CAPACITY]
 * sounds in one frame (only at the test hooks' 8x speed), the rest are dropped.
 */
class HostCues {
    private val sounds = arrayOfNulls<String>(CAPACITY)

    /** Sounds waiting, oldest first; read each with [sound]. */
    var soundCount = 0
        private set

    /** The strongest buzz waiting (null: none). */
    var buzz: Buzz? = null
        private set

    /** The haptics setting: off, no buzz is kept. */
    var hapticsOn = true
        set(v) {
            field = v
            if (!v) buzz = null
        }

    fun sound(i: Int): String = sounds[i] ?: error("no sound $i of $soundCount")

    /** Everything was played: start again. */
    fun clear() {
        for (i in 0 until soundCount) sounds[i] = null
        soundCount = 0
        buzz = null
    }

    /** A sound outside the sim (a menu's click). */
    fun addSound(id: String) {
        if (soundCount < CAPACITY) sounds[soundCount++] = id
    }

    /** One tick's [events] at [phase]: its effects, as [SoundMap.sfxFor] picks them, and its buzz. */
    fun addTick(events: List<GameEvent>, phase: Phase) {
        if (events.isEmpty()) return
        val died = events.contains(GameEvent.DIED)
        val over = died && phase == Phase.GAME_OVER
        val from = soundCount
        for (i in events.indices) {
            val e = events[i]
            val id = SoundMap.EVENT_SOUNDS[e] ?: continue
            // A death plays alone, without the hit that caused it; a run's end is the jingle alone.
            if (died && id == HURT) continue
            if (over && id == DEATH) continue
            addOnce(id, from)
        }
        if (over) addOnce(SoundMap.GAME_OVER, from)
        // The buzz is HapticMap.buzzFor's: the strongest of every event's, the hit's too.
        if (hapticsOn) {
            for (i in events.indices) {
                val b = HapticMap.buzzOf(events[i]) ?: continue
                val was = buzz
                if (was == null || b > was) buzz = b
            }
        }
    }

    /** [id], unless this tick (from [from] on) already has it. */
    private fun addOnce(id: String, from: Int) {
        for (i in from until soundCount) if (sounds[i] == id) return
        addSound(id)
    }

    companion object {
        const val CAPACITY = 32
        private val HURT = SoundMap.EVENT_SOUNDS.getValue(GameEvent.HURT)
        private val DEATH = SoundMap.EVENT_SOUNDS.getValue(GameEvent.DIED)
    }
}
