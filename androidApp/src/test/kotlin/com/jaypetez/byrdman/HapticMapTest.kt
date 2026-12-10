package com.jaypetez.byrdman

import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.feel.Buzz
import com.jaypetez.byrdman.feel.HapticMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HapticMapTest {
    @Test
    fun `big moments buzz, and the strongest one wins a tick`() {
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
}
