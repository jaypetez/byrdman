package com.jaypetez.byrdman

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * #71: SharedPreferencesImpl renames a prefs file to `.bak` while it rewrites it, so a device test
 * that reads the file directly can find it gone (ENOENT) and fail for nothing. Every device-test
 * read of a file goes through `storedText(file)` in `androidTest/.../PrefsFiles.kt`, which turns a
 * vanished file into "not written yet". The only other direct reads allowed are of ghost files,
 * which the game writes itself, and a shell command's output pipe.
 */
class PrefsReadGuardTest {
    private fun dir(vararg c: String) = c.map(::File).first { it.isDirectory }

    /** A direct read of a file's contents. */
    private val read = Regex("""\.(readText|readLines|readBytes|bufferedReader|forEachLine|useLines)\s*\(""")

    /** Reads of files that are not SharedPreferences: ghost files, and a shell command's output pipe. */
    private val allowed = listOf("Ghost.decode(", "AutoCloseInputStream(")

    /** [text] with comments removed (line and block), strings kept. */
    private fun code(text: String): String = text
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        .lines().joinToString("\n") { it.substringBefore("//") }

    /** The lines of [text] (a device-test file) that read a file directly, other than the [allowed] ones. */
    fun hits(text: String): List<String> =
        code(text).lines().filter { read.containsMatchIn(it) && allowed.none { a -> a in it } }.map { it.trim() }

    @Test
    fun deviceTestsReadPrefsFilesOnlyThroughStoredText() {
        val bad = ArrayList<String>()
        var files = 0
        for (f in dir("src/androidTest/kotlin", "androidApp/src/androidTest/kotlin").walk().filter { it.extension == "kt" }) {
            files++
            if (f.name == "PrefsFiles.kt") continue
            for (h in hits(f.readText())) bad += "${f.name}: $h"
        }
        assertTrue("scanned $files files", files > 10)
        assertEquals("read these through storedText(file) (#71)", emptyList<String>(), bad)
    }

    @Test
    fun theGuardCatchesTheShapesThatRaced() {
        assertEquals(1, hits("""waitFor("x", 5_000) { prefsFile.isFile && "a" in prefsFile.readText() }""").size)
        assertEquals(1, hits("""val xml = file().readText()""").size)
        assertEquals(1, hits("""private fun storedOwned() = packFile.isFile && packFile.readText().contains("x")""").size)
        assertEquals(1, hits("""val lines = prefsFile.readLines()""").size)
        assertEquals(0, hits("""waitFor("x", 5_000) { storedText(prefsFile)?.contains("a") == true }""").size)
        assertEquals(0, hits("""// prefsFile.readText() in a comment""").size)
        assertEquals(0, hits("""val saved = Ghost.decode(file.readText())""").size)
    }
}
