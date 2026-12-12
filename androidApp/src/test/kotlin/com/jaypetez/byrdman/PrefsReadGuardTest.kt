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

    /**
     * The lines of [text] that negate a check built on `storedText` (#71, review of PR #72). Such a
     * check defaults a missed read (null) to false, so `!check()` or `assertFalse(check())` passes on
     * a read that found nothing. "Cleared" or "not saved" needs a real read: `?.contains(x) == false`.
     * Derived checks are the functions whose body calls `storedText` or another derived check.
     */
    fun negatedHits(text: String): List<String> {
        val c = code(text)
        val funs = Regex("""\bfun\s+(\w+)\s*\(""").findAll(c).toList()
        val bodies = funs.mapIndexed { i, m ->
            m.groupValues[1] to c.substring(m.range.last + 1, if (i + 1 < funs.size) funs[i + 1].range.first else c.length)
        }
        fun call(name: String) = Regex("""\b$name\s*\(""")
        val derived = mutableSetOf("storedText")
        do {
            val before = derived.size
            for ((name, body) in bodies) if (name !in derived && derived.any { call(it).containsMatchIn(body) }) derived += name
        } while (derived.size != before)
        return c.lines().filter { line ->
            derived.any { d ->
                Regex("""!\s*\(?\s*(\w+\.)?$d\s*\(""").containsMatchIn(line) ||
                    (call(d).containsMatchIn(line) && ("assertFalse(" in line || "!= true" in line))
            }
        }.map { it.trim() }
    }

    @Test
    fun noDeviceTestNegatesACheckBuiltOnStoredText() {
        val bad = ArrayList<String>()
        for (f in dir("src/androidTest/kotlin", "androidApp/src/androidTest/kotlin").walk().filter { it.extension == "kt" }) {
            if (f.name == "PrefsFiles.kt") continue
            for (h in negatedHits(f.readText())) bad += "${f.name}: $h"
        }
        assertEquals("a missed read must not pass as 'not stored': read it, then check (#71)", emptyList<String>(), bad)
    }

    @Test
    fun theNegationGuardCatchesANullReadPassingAsCleared() {
        val owned = """
            private fun storedOwned(): Boolean {
                return storedText(unlockFile)?.contains("owned") == true
            }
            private fun storedCleared() = ownedOnDisk() == false
        """
        assertEquals(1, negatedHits("$owned\nwaitFor(\"cleared\", 3_000) { !storedOwned() }").size)
        assertEquals(1, negatedHits("$owned\nassertFalse(storedOwned())").size)
        assertEquals(1, negatedHits("""assertFalse("x", storedText(f)?.contains("a") == true)""").size)
        assertEquals(1, negatedHits("""waitFor("x", 1) { storedText(f)?.contains("a") != true }""").size)
        assertEquals(0, negatedHits("$owned\nwaitFor(\"cleared\", 3_000) { storedText(f)?.contains(\"owned\") == false }").size)
        assertEquals(0, negatedHits("$owned\nwaitFor(\"owned\", 3_000) { storedOwned() }").size)
        assertEquals(0, negatedHits("""waitFor("x", 1) { !unlocked() }""").size)
        assertEquals(0, negatedHits("""storedText(f)?.let { "a" in it && "b" !in it } == true""").size)
    }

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
