package com.jaypetez.byrdman

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Issue #81: reading a prefs file while it is being rewritten. SharedPreferencesImpl renames it
 * to `.bak` and writes a new one; a reader that checked `isFile` and then read could find it gone.
 */
@RunWith(AndroidJUnit4::class)
class PrefsFilesTest {
    private val dir get() = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "prefs-race").apply { mkdirs() }

    @Test
    fun aMissingFileReadsAsNotStoredYet() {
        val f = File(dir, "gone.xml").also { it.delete() }
        assertNull(storedText(f))
        f.writeText("<map />")
        assertEquals("<map />", storedText(f))
    }

    @Test
    fun aFileRenamedAwayWhileReadNeverThrows() {
        val f = File(dir, "flip.xml")
        val bak = File(dir, "flip.xml.bak")
        f.writeText("<map><boolean name=\"owned\" value=\"true\" /></map>")
        bak.delete()
        val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        // The writer, as SharedPreferencesImpl does it: away to .bak, then a fresh file, again and again.
        val writer = Thread {
            while (!stop.get()) {
                f.renameTo(bak)
                f.writeText("<map><boolean name=\"owned\" value=\"true\" /></map>")
                bak.delete()
            }
        }.apply { start() }
        var seen = 0
        var missing = 0
        try {
            val end = android.os.SystemClock.uptimeMillis() + 2_000
            while (android.os.SystemClock.uptimeMillis() < end) {
                // The read the test makes (storedOwned): a vanished file is "not yet", not a crash.
                val owned = (f.isFile && storedText(f) != null)
                if (owned) seen++ else missing++
            }
        } finally {
            stop.set(true)
            writer.join()
        }
        assertTrue("read it at least once ($seen seen, $missing missing)", seen > 0)
    }
}
