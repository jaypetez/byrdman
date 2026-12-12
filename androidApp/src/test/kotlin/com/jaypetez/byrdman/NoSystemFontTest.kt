package com.jaypetez.byrdman

import com.jaypetez.byrdman.draw.DrawList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * #31: the game draws text only in its pixel font. Nothing in the app's code or the shared renderer
 * may draw text with the platform or measure it with a system font again: no `drawText` on an
 * Android canvas, no `Typeface`, `Paint.measureText`/`getTextBounds` on an Android paint, no
 * `android.graphics.text` or `android.graphics.fonts`, no font resources. And the draw list has no
 * text op for a backend to replay (the iOS backend must never need a text engine).
 */
class NoSystemFontTest {
    private fun dir(vararg c: String) = c.map(::File).first { it.isDirectory }

    /** Tokens that mean a system font is back, matched in code (comments stripped). */
    private val banned = listOf(
        Regex("""\bTypeface\b"""),
        Regex("""android\.graphics\.text"""),
        Regex("""android\.graphics\.fonts"""),
        Regex("""\bFontFamily\b"""),
        Regex("""\bandroid\.graphics\.Paint\b[^\n]*\.(measureText|getTextBounds|breakText|getTextWidths|getFontMetrics)"""),
        Regex("""\bStaticLayout\b|\bTextPaint\b|\bTextView\b|\bResourcesCompat\.getFont\b"""),
        // The app only: an Android canvas's drawText, a system font's measure.
        Regex("""\.drawText(Run|OnPath)?\s*\("""),
        Regex("""\.(measureText|getTextBounds|breakText|getTextWidths|getFontMetrics)\s*\("""),
    )

    /** [text] with comments removed (line and block), strings kept: a token in a comment is fine. */
    private fun code(text: String): String = text
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        .lines().joinToString("\n") { it.substringBefore("//") }

    /** Hits of [banned] in [text] (a file of the app). */
    fun hits(text: String): List<String> {
        val c = code(text)
        return banned.flatMap { r -> r.findAll(c).map { it.value }.toList() }
    }

    @Test
    fun theAppNeverDrawsOrMeasuresTextWithTheSystem() {
        val bad = ArrayList<String>()
        var files = 0
        for (f in dir("src/main/kotlin", "androidApp/src/main/kotlin").walk().filter { it.extension == "kt" }) {
            files++
            for (h in hits(f.readText())) bad += "${f.name}: $h"
        }
        assertTrue("scanned $files files", files > 10)
        assertEquals(emptyList<String>(), bad)
    }

    @Test
    fun theSharedRendererOnlyDrawsTextThroughThePixelFont() {
        val bad = ArrayList<String>()
        val root = dir("../engine/src/commonMain/kotlin", "engine/src/commonMain/kotlin")
        for (f in root.walk().filter { it.extension == "kt" }) {
            val c = code(f.readText())
            // Its own Paint.measureText and Canvas.drawText are the pixel font's; nothing else may name a font.
            for (r in banned.take(6)) for (m in r.findAll(c)) bad += "${f.name}: ${m.value}"
        }
        assertEquals(emptyList<String>(), bad)
        // The draw list has no text op: Canvas.drawText writes glyph sprites.
        val ops = DrawList::class.java.declaredFields.map { it.name }
        assertTrue(ops.toString(), "BITMAP" in ops && "TEXT" !in ops)
        val c = com.jaypetez.byrdman.draw.Canvas()
        c.begin(100, 100)
        c.drawText("Hello", 10f, 50f, com.jaypetez.byrdman.draw.Paint().apply { textSize = 25f })
        for (k in 0 until c.list.opCount) assertEquals(DrawList.BITMAP, c.list.ops[k])
    }

    @Test
    fun theScanCatchesASystemFont() {
        // The checks above can fail: each kind of comeback is caught, and a comment isn't.
        assertEquals(1, hits("fun f(c: android.graphics.Canvas, p: android.graphics.Paint) { c.drawText(\"a\", 0f, 0f, p) }").size)
        assertTrue(hits("val t = android.graphics.Typeface.DEFAULT").isNotEmpty())
        assertTrue(hits("val w = paint.measureText(s)").isNotEmpty())
        assertTrue(hits("import android.graphics.text.LineBreaker").isNotEmpty())
        assertEquals(0, hits("// c.drawText(s, x, y, p)\n/* Typeface */ val a = 1").size)
    }
}
