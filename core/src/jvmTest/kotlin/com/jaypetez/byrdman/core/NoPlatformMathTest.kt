package com.jaypetez.byrdman.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * :core's common code calls no platform transcendental (#28): `kotlin.math.sin` and the rest give
 * different bits on the JVM (even between x86_64 and arm64), on Android and on iOS
 * (docs/research/KN-MATH.md), and a 1-ulp difference can move a hitbox and change a ghost's stamp.
 * Every sin, cos and atan2 goes through [DetMath]. `+ - * /`, `sqrt`, `abs`, `floor`, `ceil` and
 * `round` are bit-identical everywhere and stay allowed. So is `Math.` nowhere: it is JVM-only.
 */
class NoPlatformMathTest {
    private val transcendental = "sin|cos|tan|asin|acos|atan|atan2|sinh|cosh|tanh|asinh|acosh|atanh|pow|exp|expm1|ln|ln1p|log|log10|log2|hypot|cbrt"
    private val rules = listOf(
        Regex("""import\s+kotlin\.math\.(($transcendental)\b|\*)""") to "imports a kotlin.math transcendental",
        Regex("""kotlin\.math\.($transcendental)\s*\(""") to "calls a kotlin.math transcendental",
        Regex("""(?<![\w.])(Math|StrictMath)\.\w""") to "calls java.lang.Math",
        Regex("""\.pow\s*\(""") to "calls pow",
    )

    private fun violations(dir: File): List<String> = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { f ->
        f.readLines().withIndex().flatMap { (i, raw) ->
            val line = raw.substringBefore("//").trim()
            if (line.startsWith("*") || line.startsWith("/*")) emptyList()
            else rules.filter { (re, _) -> re.containsMatchIn(line) }.map { (_, why) -> "${f.name}:${i + 1} $why: ${raw.trim()}" }
        }
    }.toList()

    @Test
    fun `common code calls no platform transcendental`() {
        val dir = File("src/commonMain/kotlin")
        assertTrue(dir.isDirectory, "run from core/: ${dir.absolutePath}")
        assertEquals(emptyList(), violations(dir))
    }

    @Test
    fun `the scan catches each kind of call`() {
        val tmp = kotlin.io.path.createTempDirectory("noplatformmath").toFile()
        try {
            File(tmp, "Bad.kt").writeText(
                "import kotlin.math.sin\nimport kotlin.math.*\nval a = kotlin.math.atan2(1.0, 2.0)\nval b = Math.cos(1.0)\nval c = 2.0.pow(3)\n// kotlin.math.sin(1.0) in a comment is fine\nval d = kotlin.math.sqrt(2.0)\n",
            )
            assertEquals(5, violations(tmp).size, violations(tmp).joinToString("\n"))
        } finally {
            tmp.deleteRecursively()
        }
    }
}
