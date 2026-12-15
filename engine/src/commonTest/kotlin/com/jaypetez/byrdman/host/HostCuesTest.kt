package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.feel.Buzz
import com.jaypetez.byrdman.feel.HapticMap
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNull
import kotlin.test.Test

/** The iOS app's sound and haptics cues (#36) choose what Android's GameView plays and buzzes, tick by tick. */
class HostCuesTest {
    private fun HostCues.list(): List<String> = (0 until soundCount).map { sound(it) }

    private fun tick(events: List<GameEvent>, phase: Phase, haptics: Boolean = true): HostCues =
        HostCues().apply {
            hapticsOn = haptics
            addTick(events, phase)
        }

    @Test
    fun `every tick plays what SoundMap sfxFor plays and buzzes what HapticMap buzzFor buzzes`() {
        val all = GameEvent.entries
        val ticks = ArrayList<List<GameEvent>>()
        for (e in all) {
            ticks += listOf(e)
            ticks += listOf(e, e)
            ticks += listOf(e, GameEvent.DIED)
            ticks += listOf(GameEvent.HURT, e, GameEvent.DIED)
            ticks += listOf(GameEvent.COIN, e, GameEvent.COIN)
        }
        ticks += emptyList<GameEvent>()
        for (events in ticks) for (phase in Phase.entries) {
            val c = tick(events, phase)
            assertEquals("$events at $phase", SoundMap.sfxFor(events, phase), c.list())
            assertEquals("$events at $phase", HapticMap.buzzFor(events), c.buzz)
        }
    }

    @Test
    fun `a death that ends the run is the game-over jingle alone`() {
        assertEquals(listOf(SoundMap.GAME_OVER), tick(listOf(GameEvent.HURT, GameEvent.DIED), Phase.GAME_OVER).list())
        assertEquals(listOf("death"), tick(listOf(GameEvent.HURT, GameEvent.DIED), Phase.RUNNING).list())
    }

    @Test
    fun `haptics off keeps no buzz and turning them off drops the one waiting`() {
        assertNull(tick(listOf(GameEvent.DIED), Phase.RUNNING, haptics = false).buzz)
        val c = tick(listOf(GameEvent.DIED), Phase.RUNNING)
        assertEquals(Buzz.HEAVY, c.buzz)
        c.hapticsOn = false
        assertNull(c.buzz)
    }

    @Test
    fun `each tick of a frame keeps its own sounds and the strongest buzz of the frame waits`() {
        val c = HostCues()
        c.addTick(listOf(GameEvent.COIN, GameEvent.BOSS_HIT), Phase.RUNNING)
        c.addTick(listOf(GameEvent.COIN, GameEvent.HURT), Phase.RUNNING)
        c.addTick(listOf(GameEvent.BIG_COIN), Phase.RUNNING)
        assertEquals(listOf("coin", "boss_hit", "coin", "hurt", "big_coin"), c.list())
        assertEquals(Buzz.MEDIUM, c.buzz)
        c.clear()
        assertEquals(0, c.soundCount)
        assertNull(c.buzz)
    }

    @Test
    fun `past its capacity a frame's extra sounds are dropped`() {
        val c = HostCues()
        repeat(HostCues.CAPACITY + 5) { c.addSound(SoundMap.CLICK) }
        assertEquals(HostCues.CAPACITY, c.soundCount)
    }
}
