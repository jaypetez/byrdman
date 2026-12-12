package com.jaypetez.byrdman.feel

import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNull
import kotlin.random.Random
import kotlin.test.Test

class HapticMapTest {
    @Test
    fun `big moments buzz and the strongest one wins a tick`() {
        assertEquals(Buzz.MEDIUM, HapticMap.buzzFor(listOf(GameEvent.HURT)))
        assertEquals(Buzz.HEAVY, HapticMap.buzzFor(listOf(GameEvent.HURT, GameEvent.DIED)))
        assertEquals(Buzz.LIGHT, HapticMap.buzzFor(listOf(GameEvent.BOSS_HIT, GameEvent.COIN)))
        assertEquals(Buzz.HEAVY, HapticMap.buzzFor(listOf(GameEvent.BOSS_DEFEATED)))
    }

    @Test
    fun `everyday moves never buzz`() {
        for (e in listOf(GameEvent.JUMP, GameEvent.DOUBLE_JUMP, GameEvent.LANDED, GameEvent.COIN, GameEvent.SLIDE)) {
            assertNull("$e", HapticMap.buzzFor(listOf(e)))
        }
        assertNull(HapticMap.buzzFor(emptyList()))
    }

    @Test
    fun `a power-up buzzes lightly as it starts and as it runs out`() {
        for (e in listOf(GameEvent.MEGA, GameEvent.ROCKET, GameEvent.POWER_END)) assertEquals("$e", Buzz.LIGHT, HapticMap.buzzFor(listOf(e)))
        // A hit in the same tick still wins.
        assertEquals(Buzz.MEDIUM, HapticMap.buzzFor(listOf(GameEvent.POWER_END, GameEvent.HURT)))
        // A magnet running out changes nothing about danger: no buzz.
        assertNull(HapticMap.buzzFor(listOf(GameEvent.MAGNET_END)))
    }

    @Test
    fun `the buzz is the strongest of the tick's events as the list it was worked out from gave - 61`() {
        // The old way: every event's buzz in a list, then its strongest.
        fun listed(events: List<GameEvent>): Buzz? = events.mapNotNull { e ->
            when (e) {
                GameEvent.DIED, GameEvent.BOSS_DEFEATED -> Buzz.HEAVY
                GameEvent.HURT, GameEvent.SHIELD_BREAK, GameEvent.FINISHED -> Buzz.MEDIUM
                GameEvent.BOSS_HIT, GameEvent.BIG_COIN, GameEvent.MEGA, GameEvent.ROCKET, GameEvent.POWER_END, GameEvent.FEATHER -> Buzz.LIGHT
                else -> null
            }
        }.maxOrNull()
        val r = Random(61)
        val all = GameEvent.entries
        for (n in 0 until 2000) {
            val events = List(r.nextInt(0, 6)) { all[r.nextInt(all.size)] }
            assertEquals("$events", listed(events), HapticMap.buzzFor(events))
        }
        for (e in all) assertEquals("$e", listed(listOf(e)), HapticMap.buzzFor(listOf(e)))
    }
}
