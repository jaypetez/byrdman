package com.jaypetez.byrdman.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every source and text file in the game is LF (`.gitattributes`: `* text=auto eol=lf`). A CRLF
 * file rewrites every line in a diff, loses blame and conflicts with every other branch.
 * Windows batch files are the exception (CRLF by design).
 */
class LineEndingsTest {
    private val root = File("..").canonicalFile // the test runs in core/

    private val textExtensions = setOf("kt", "kts", "md", "txt", "xml", "properties", "pro", "toml", "json")

    @Test
    fun `every text file under android-game is LF`() {
        assertTrue(File(root, "settings.gradle.kts").isFile, "run from android-game/core: $root")
        val crlf = root.walkTopDown()
            .onEnter { it.name !in setOf("build", ".gradle", ".kotlin", ".idea", ".cxx") }
            .filter { it.isFile && it.extension in textExtensions && it.name != "local.properties" }
            .filter { '\r' in it.readText() }
            .map { it.relativeTo(root).path }
            .toList()
        assertTrue(crlf.isEmpty(), "CRLF line endings in: $crlf")
    }
}
