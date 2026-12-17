package com.jaypetez.byrdman

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * #152: Android's save on leaving banks an Endless record through the shared, tested
 * [com.jaypetez.byrdman.ui.EndlessBests.onLeave] (EraseEndlessBestTest), which counts Settings over a
 * paused run as the run. `MainActivity.onPause` needs an Activity to run, so this pins its call
 * instead: putting back a check of its own (`screen is Screen.Playing`) or dropping the call fails here.
 */
class LeaveSavesEndlessBestTest {
    private val activity: File = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(File(it, "src"), File(it, "androidApp/src")) }
        .map { File(it, "main/kotlin/com/jaypetez/byrdman/MainActivity.kt") }
        .firstOrNull { it.isFile }
        ?: error("MainActivity.kt not found from ${System.getProperty("user.dir")}")

    /** MainActivity.onPause's body, comments removed. */
    private fun onPause(): String {
        val text = activity.readText()
        val start = text.indexOf("override fun onPause()")
        assertTrue("MainActivity has onPause", start >= 0)
        val end = text.indexOf("override fun", start + 1).takeIf { it > 0 } ?: text.length
        return text.substring(start, end)
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("//[^\n]*"), " ")
    }

    @Test
    fun `onPause banks the Endless record through the shared leave step`() {
        val body = onPause()
        assertTrue("onPause calls EndlessBests.onLeave with the menu:\n$body", Regex("""EndlessBests\.onLeave\(\s*gameView\.menu\b""").containsMatchIn(body))
        assertFalse("onPause decides no run on hold of its own:\n$body", body.contains("EndlessBests.onPause(") || body.contains("Screen.Playing"))
    }
}
