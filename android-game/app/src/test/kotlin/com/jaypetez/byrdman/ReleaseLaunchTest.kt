package com.jaypetez.byrdman

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A release build ignores the test and adb launch extras (stage, seed, autopilot; #157, #227).
 * The activity is exported, so any app could send them. Only `src/debug`'s `DevLaunch` reads an
 * intent's extras; the code a release build compiles (`src/main`, `src/release`) never does, and
 * the release `DevLaunch` answers [LaunchRequest.NONE]. Debug builds are checked on a device
 * (the E2E tests start stages and the autopilot through these extras).
 */
class ReleaseLaunchTest {
    private val src: File = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(File(it, "src"), File(it, "app/src"), File(it, "android-game/app/src")) }
        .firstOrNull { File(it, "main/kotlin").isDirectory && File(it, "release/kotlin").isDirectory }
        ?: error("app/src not found from ${System.getProperty("user.dir")}")

    private fun kotlin(set: String) = File(src, "$set/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    /** [text] without its comments or string literals' contents. */
    private fun code(text: String): String = text
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
        .replace(Regex(""""(?:\\.|[^"\\])*""""), "\"\"")
        .replace(Regex("//[^\n]*"), " ")

    /** Any way of reading an intent's extras. */
    private val readsExtras = Regex("""\b(get\w*Extra|hasExtra|getExtras|extras)\b""")

    @Test
    fun `the extras pattern catches every way of reading them`() {
        for (s in listOf("intent.getStringExtra(X)", "i.getLongExtra(A, 0)", "intent.getBooleanExtra(A, false)",
            "intent.hasExtra(X)", "intent.extras?.get(\"x\")", "intent.getExtras()", "intent.getParcelableExtra(X)")) {
            assertTrue(s, readsExtras.containsMatchIn(code(s)))
        }
        assertFalse(readsExtras.containsMatchIn(code("putExtra(EXTRA_STAGE, s) // getStringExtra")))
    }

    @Test
    fun `nothing a release build compiles reads launch extras`() {
        val readers = (kotlin("main") + kotlin("release")).filter { readsExtras.containsMatchIn(code(it.readText())) }.map { it.name }
        assertEquals("read extras only in src/debug's DevLaunch", emptyList<String>(), readers)
    }

    @Test
    fun `the release DevLaunch answers a plain launch`() {
        val release = kotlin("release").single { it.name == "DevLaunch.kt" }
        val body = code(release.readText())
        assertTrue("release DevLaunch.read returns LaunchRequest.NONE", Regex("""fun\s+read\s*\(\s*intent\s*:\s*Intent\s*\)\s*:\s*LaunchRequest\s*=\s*LaunchRequest\.NONE\b""").containsMatchIn(body))
        assertEquals(LaunchRequest(), LaunchRequest.NONE)
        assertFalse(LaunchRequest.NONE.autopilot)
    }

    @Test
    fun `the activity takes launches only through DevLaunch`() {
        val activity = code(kotlin("main").single { it.name == "MainActivity.kt" }.readText())
        assertTrue(activity.contains("DevLaunch.read(intent)"))
        assertTrue("debug DevLaunch exists", kotlin("debug").any { it.name == "DevLaunch.kt" })
    }

    @Test
    fun `one game per task without clearing what is above it`() {
        // #227: a second copy in a task that holds a game finishes itself in onCreate. The launch
        // mode stays the default: singleTask or singleInstance would make a launcher start clear
        // Play Billing's purchase sheet above the game, and clearTaskOnLaunch would do the same.
        val manifest = File(src, "main/AndroidManifest.xml").readText()
        val activity = Regex("""<activity\b[^>]*android:name="\.MainActivity"[^>]*>""").find(manifest)?.value ?: error("no MainActivity")
        assertFalse(activity, activity.contains("android:launchMode"))
        assertFalse(activity, activity.contains("clearTaskOnLaunch"))
        assertFalse(activity, activity.contains("finishOnTaskLaunch"))
        val code = code(kotlin("main").single { it.name == "MainActivity.kt" }.readText())
        assertTrue("MainActivity finishes a second copy in its task", Regex("""liveGames\[taskId]""").containsMatchIn(code))
    }
}
