package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.PhoneAccess
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.TextSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The phone's Reduce Motion and text size reach the iOS app's game (#99), as Android's do (#146, #208): a
 * first launch starts with them, and Reduce Motion counts from the moment it is turned on.
 */
class GameHostPhoneAccessTest {
    private class Mem : KeyValue {
        val map = HashMap<String, Any>()
        override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getString(key: String) = map[key] as? String
        override fun putString(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
        override fun flush() = true
    }

    private fun host(main: Mem, phone: PhoneAccess) =
        HostSetup.create(JvmImages, HostSaves(main, Mem(), Mem()) { 0L }, phone = phone, nanoTime = { 0L })

    /** The shared rule the iOS app now relies on; that the app passes its settings in is IosNoNetworkTest's. */
    @Test
    fun aFirstLaunchTakesThePhonesMotionAndTextSize() {
        val h = host(Mem(), PhoneAccess(noAnimations = true, fontScale = 1.3f))
        assertTrue(h.renderer.reducedMotion, "motion is reduced")
        assertTrue(h.menu.motionReduced)
        assertEquals(TextSize.LARGEST.scale, h.renderer.textScale)
        val plain = host(Mem(), PhoneAccess.DEFAULT)
        assertFalse(plain.renderer.reducedMotion)
        assertEquals(TextSize.NORMAL.scale, plain.renderer.textScale)
    }

    @Test
    fun aPlayersSavedTextSizeStaysAndThePhonesReduceMotionStillCounts() {
        val main = Mem()
        main.putString(HostSetup.KEY_SETTINGS, Settings(reducedMotion = false, textSize = TextSize.NORMAL).encode())
        val h = host(main, PhoneAccess(noAnimations = true, fontScale = 1.3f))
        assertEquals(TextSize.NORMAL.scale, h.renderer.textScale, "the size they chose")
        assertFalse(h.menu.settings.reducedMotion, "the switch is as they left it")
        assertTrue(h.renderer.reducedMotion, "the phone's setting wins")
        assertTrue(h.menu.phoneNoAnimations(), "and the Settings row can say so")
    }

    @Test
    fun reduceMotionTurnedOnAndOffWhileTheGameIsOpenCountsAtOnceAndIsNotSaved() {
        val main = Mem()
        val h = host(main, PhoneAccess.DEFAULT)
        val saved = main.getString(HostSetup.KEY_SETTINGS)
        h.phoneNoAnimations = true
        assertTrue(h.renderer.reducedMotion && h.menu.motionReduced, "on")
        h.phoneNoAnimations = false
        assertFalse(h.renderer.reducedMotion || h.menu.motionReduced, "off")
        assertEquals(saved, main.getString(HostSetup.KEY_SETTINGS), "the phone's setting is not the player's")
        // A settings change puts the settings into effect again: the phone's still counts.
        h.phoneNoAnimations = true
        h.applySettings(h.menu.settings.copy(music = false))
        assertTrue(h.renderer.reducedMotion)
        // The player's own switch stays on when the phone's goes off.
        h.applySettings(h.menu.settings.copy(reducedMotion = true))
        h.phoneNoAnimations = false
        assertTrue(h.renderer.reducedMotion)
    }
}
