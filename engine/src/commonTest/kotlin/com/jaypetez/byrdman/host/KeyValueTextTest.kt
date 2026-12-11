package com.jaypetez.byrdman.host

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The iOS app's backup-excluded files (#33): what is put comes back after a relaunch, whatever it holds. */
class KeyValueTextTest {
    @Test
    fun whatIsPutIsReadBackFromTheFile() {
        var file: String? = null
        val kv = KeyValueText(null) { file = it; true }
        kv.putString("misses", "2")
        kv.putString("question", "3,4,w")
        kv.putBoolean("owned", true)
        kv.putString("odd=key\\", "line\nbreak = and \\ slash\r")
        val again = KeyValueText(file) { true }
        assertEquals("2", again.getString("misses"))
        assertEquals("3,4,w", again.getString("question"))
        assertTrue(again.getBoolean("owned", false))
        assertEquals("line\nbreak = and \\ slash\r", again.getString("odd=key\\"))
        assertFalse(again.getBoolean("missing", false))
    }

    @Test
    fun aRemovedKeyIsGoneAndUnchangedPutsDoNotWrite() {
        var writes = 0
        var file: String? = null
        val kv = KeyValueText(null) { file = it; writes++; true }
        kv.putString("a", "1")
        kv.putString("a", "1")
        assertEquals(1, writes)
        kv.putString("a", null)
        assertEquals(2, writes)
        assertNull(KeyValueText(file) { true }.getString("a"))
    }

    @Test
    fun aFailedWriteMakesFlushSaySo() {
        val kv = KeyValueText(null) { false }
        kv.putString("a", "1")
        assertFalse(kv.flush())
    }
}
