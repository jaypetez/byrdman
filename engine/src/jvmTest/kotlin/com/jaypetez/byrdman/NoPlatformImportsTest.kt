package com.jaypetez.byrdman

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import java.io.File
import kotlin.test.Test

/**
 * `:engine`'s shared code is the same on Android and iOS (#29), so `src/commonMain` uses no platform
 * API: no import from `android.*`, `androidx.*`, `java.*` or `javax.*`, and no fully qualified use
 * of one in the code (`java.util.TreeMap()`), which an import check alone would miss. The compiler
 * already refuses most of these for iOS (`:engine:compileKotlinIosSimulatorArm64`), but CI's
 * Linux job doesn't compile iOS, and this names the line.
 */
class NoPlatformImportsTest {
    private val forbidden = Regex("""(?<![\w.])(android|androidx|java|javax)\.[a-z]""")

    /** The offending lines of one source text, as `line: text`, with comments and strings left out. */
    private fun offending(text: String): List<String> =
        text.lines().mapIndexedNotNull { i, raw ->
            val line = raw.substringBefore("//").replace(Regex(""""(?:\\.|[^"\\])*""""), "\"\"")
            val trimmed = line.trimStart()
            if (trimmed.startsWith("*") || trimmed.startsWith("/*")) return@mapIndexedNotNull null
            if (forbidden.containsMatchIn(line)) "${i + 1}: ${raw.trim()}" else null
        }

    @Test
    fun `commonMain uses nothing from android java or javax`() {
        val root = File("src/commonMain/kotlin")
        val files = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("found engine's common sources in ${root.absolutePath}", files.size > 50)
        val found = files.flatMap { f -> offending(f.readText()).map { "${f.relativeTo(root).invariantSeparatorsPath}:$it" } }
        assertEquals("platform API in engine/src/commonMain", emptyList<String>(), found)
    }

    @Test
    fun `the check catches an import and a qualified use but not a comment or a string`() {
        assertEquals(1, offending("import java.io.File").size)
        assertEquals(1, offending("import android.graphics.Canvas").size)
        assertEquals(1, offending("import javax.inject.Inject").size)
        assertEquals(1, offending("    private val m = java.util.TreeMap<Int, Int>()").size)
        assertEquals(1, offending("    val s = java.lang.Long.toHexString(x)").size)
        assertEquals(0, offending("// java.time is JVM-only").size)
        assertEquals(0, offending(" * `java.util.concurrent.Executor` on Android").size)
        assertEquals(0, offending("    val s = \"java.io\"").size)
        assertEquals(0, offending("import kotlin.concurrent.Volatile").size)
        assertEquals(0, offending("import kotlinx.datetime.LocalDate").size)
        assertEquals(0, offending("    fun javaStyle() = myjava.util").size)
    }
}
