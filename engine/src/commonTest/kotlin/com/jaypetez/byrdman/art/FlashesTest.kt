package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Issue #70 (photosensitivity): nothing the game draws may flash more than three times a second
 * (WCAG 2.3.1). A flash is a pair of opposite changes, so no state here may change more than six
 * times in any one second (60 ticks). On a device, `RenderTest.noBossBlinksWhenHit` and
 * `theInvinciblePlayerNeverBlinks` check real frames, and `SkyRenderTest` / `VolcanoRenderTest`
 * check the crackle and the burning fireball as their painters really draw them.
 */
class FlashesTest {
    private val second = Config.TICKS_PER_SECOND
    private val maxChanges = 2 * Flashes.MAX_HZ

    /** The most times [states] changes in any window of one second. */
    private fun worstSecond(states: List<Int>): Int {
        val changes = IntArray(states.size) { if (it > 0 && states[it] != states[it - 1]) 1 else 0 }
        return (0..states.size - second).maxOf { from -> (from until from + second).sumOf { changes[it] } }
    }

    @Test
    fun `a hit boss is steadily faded the whole flash never blinking`() {
        // The worst case: hit again the very tick its flash ends, over and over.
        val states = (0 until 10 * second).map { t ->
            Flashes.bossAlpha(flashing = t % (Config.BOSS_HURT_TICKS + 1) < Config.BOSS_HURT_TICKS)
        }
        assertTrue("changes ${worstSecond(states)} times a second", worstSecond(states) <= maxChanges)
        // Within one flash it never changes at all, and it is plainly faded but still there.
        val oneFlash = (0 until Config.BOSS_HURT_TICKS).map { Flashes.bossAlpha(flashing = true) }.toSet()
        assertEquals(setOf(Flashes.BOSS_HURT_ALPHA), oneFlash)
        assertTrue(Flashes.BOSS_HURT_ALPHA in 60..180)
        assertEquals(255, Flashes.bossAlpha(flashing = false))
    }

    @Test
    fun `a player who can't be hit is steadily faded never blinking`() {
        // Invincible for a while, counting down to 0, then hit again (a second, and a long spell).
        for (spell in listOf(second, 3 * second)) {
            val ticks = (0 until 10 * second).map { t -> spell - t % (spell + 1) }
            val states = ticks.map { Flashes.playerAlpha(it) }
            assertTrue("changes ${worstSecond(states)} times a second", worstSecond(states) <= maxChanges)
            assertEquals(setOf(Flashes.INVINCIBLE_ALPHA), (1..spell).map { Flashes.playerAlpha(it) }.toSet())
        }
        assertTrue(Flashes.INVINCIBLE_ALPHA in 60..180)
        assertEquals(255, Flashes.playerAlpha(0))
    }

    @Test
    fun `two-frame flickers - crackle burning fireball - swap at 3 Hz at most and hold with reduced motion`() {
        val moving = (0 until 10 * second).map { if (Flashes.firstFrame(it, still = false)) 1 else 0 }
        assertTrue("changes ${worstSecond(moving)} times a second", worstSecond(moving) <= maxChanges)
        assertTrue("it still flickers", moving.toSet().size == 2)
        assertTrue((0 until 10 * second).all { Flashes.firstFrame(it, still = true) })
    }

    @Test
    fun `the flicker's hold rounds up so no tick rate flickers faster than 3 Hz`() {
        assertEquals(10, Flashes.FLICKER_FRAME_TICKS)
        for (tps in 1..240) {
            val hold = Flashes.frameTicks(tps)
            // A full cycle is two holds: cycles a second = tps / (2 * hold), at most MAX_HZ.
            assertTrue("$tps ticks a second: a $hold-tick hold flickers too fast", tps <= 2 * hold * Flashes.MAX_HZ)
            // And no slower than it needs to be (rounding up by less than a tick).
            assertTrue("$tps ticks a second: a $hold-tick hold is more than needed", tps > 2 * (hold - 1) * Flashes.MAX_HZ)
        }
    }
}
