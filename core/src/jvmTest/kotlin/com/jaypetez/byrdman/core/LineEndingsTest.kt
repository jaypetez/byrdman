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
    private val root = File("..").canonicalFile // the test runs in core/, at the repo root

    private val textExtensions = setOf("kt", "kts", "md", "txt", "xml", "properties", "pro", "toml", "json")

    // The game's folders and root build files only: never .git, .claude (agent worktrees) or other root files.
    private val scanned = listOf("core", "androidApp", "docs", "store", "scripts", "gradle", "settings.gradle.kts", "build.gradle.kts", "gradle.properties")

    @Test
    fun `every text file in the game and its docs is LF`() {
        assertTrue(File(root, "settings.gradle.kts").isFile, "run from core/ at the repo root: $root")
        val files = scanned.map { File(root, it) }.onEach { assertTrue(it.exists(), "$it is missing: the scan would skip it") }
        val crlf = files.flatMap { top -> top.walkTopDown()
            .onEnter { it.name !in setOf("build", ".gradle", ".kotlin", ".idea", ".cxx") }
            .filter { it.isFile && it.extension in textExtensions && it.name != "local.properties" }
            .toList() }
            .filter { '\r' in it.readText() }
            .map { it.relativeTo(root).path }
        assertTrue(crlf.isEmpty(), "CRLF line endings in: $crlf")
    }
}
