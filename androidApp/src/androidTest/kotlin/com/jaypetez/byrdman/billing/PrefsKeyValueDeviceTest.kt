package com.jaypetez.byrdman.billing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jaypetez.byrdman.storedText
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Issue #52 on a real SharedPreferences: puts through [PrefsKeyValue] are `apply()` (disk later),
 * and [PrefsKeyValue.flush] returns only once they are in the file. The file is read straight after
 * the flush, with no wait, so a flush that didn't block would usually miss the 100 ms-delayed write.
 */
@RunWith(AndroidJUnit4::class)
class PrefsKeyValueDeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private fun file() = File(File(context.applicationInfo.dataDir, "shared_prefs"), "$NAME.xml")

    @After
    fun tearDown() {
        prefs.edit().clear().commit()
        context.deleteSharedPreferences(NAME)
    }

    @Test
    fun flushPutsTheAppliedWritesInTheFile() {
        prefs.edit().clear().commit()
        val kv = PrefsKeyValue(prefs)
        // A value no earlier run wrote, so an old file can't pass.
        val token = "t${System.nanoTime()}"
        kv.putBoolean(OneTimeProduct.KEY_OWNED, true)
        kv.putString("token", token)
        assertTrue("flush reports success", kv.flush())
        // flush() committed, so nothing is rewriting the file now: it must be there to read.
        val xml = checkNotNull(storedText(file())) { "no ${file()} after flush" }
        assertTrue("owned is in the file: $xml", xml.contains("<boolean name=\"${OneTimeProduct.KEY_OWNED}\" value=\"true\" />"))
        assertTrue("the latest put is in the file: $xml", xml.contains(token))
    }

    private companion object {
        const val NAME = "prefs_kv_device_test"
    }
}
