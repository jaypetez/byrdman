package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.ui.Cues
import com.jaypetez.byrdman.ui.EveryScreen
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.TextSize
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Text contrast on every menu screen (#16, Play's pre-launch accessibility check): each screen of
 * [EveryScreen] is drawn at the smallest supported size (854 x 480, hdpi), at every TEXT SIZE, by the
 * reference backend, in the pixel font (#31). Every line of text is logged with its ink box, colour
 * and the first draw op of its glyphs ([Canvas.textLog]); just before that op is drawn the pixels
 * under the box are read. The text's colour over each of them gives a WCAG 2 contrast ratio; the
 * 10th percentile (the darkest tenth of the backdrop behind a white word, not one stray pixel)
 * must reach 4.5:1, or 3:1 for large text (WCAG's 14 pt bold, 18.66 sp, for bold text; 18 pt,
 * 24 sp, otherwise). Text drawn over its dark rim is measured against the rim. A glyph's hard
 * shadow is left out (it only helps), so the measure errs strict.
 *
 * WCAG 1.4.3 [https://www.w3.org/TR/WCAG22/#contrast-minimum]; the numbers are in
 * `docs/research/ACCESSIBILITY.md`.
 */
class MenuContrastTest {
    private val w = 854
    private val h = 480
    private val density = 1.5f

    /** One line of text as drawn: its [ratio] (10th percentile) and the ratio it [needs]. */
    class Sample(val screen: String, val text: String, val sp: Float, val rimmed: Boolean, val ratio: Double, val needs: Double) {
        override fun toString() = "$screen: \"$text\" ${"%.1f".format(sp)} sp${if (rimmed) " rimmed" else ""}: " +
            "${"%.2f".format(ratio)}:1, needs ${needs}:1"
    }

    private fun over(argb: Int, under: Int) = Cues.over(argb, under) and 0xFFFFFF

    /** Every line of text [entry]'s screen draws, measured. */
    private fun measure(entry: EveryScreen.Entry): List<Sample> {
        val m = entry.open()
        m.tick(30)
        val r = GameRenderer(JvmImages)
        // As the host does (GameHost.applySettings): the menus' text at the player's TEXT SIZE.
        r.textScale = m.settings.textSize.scale
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        c.textLog = log
        val s = m.screen
        if (s is Screen.Playing) r.draw(c, Game.stage(s.stageId ?: "1-1"), demo = false)
        r.drawMenu(c, m)
        return measure(entry.name, c.list, log)
    }

    /** Every line in [lines] (logged while [list] was written), measured against what is under it when it is drawn. */
    private fun measure(screen: String, list: DrawList, lines: List<Canvas.TextBox>): List<Sample> {
        val out = ArrayList<Sample>()
        val byOp = lines.withIndex().groupBy { it.value.firstOp }
        // What was under each rim (the same text, stroked, logged just before its fill), by its index.
        val rimUnder = HashMap<Int, IntArray>()
        val backend = ReferenceBackend(w, h)
        backend.beforeOp = hook@{ _, k, _, _ ->
            for ((i, box) in byOp[k] ?: return@hook) {
                val x0 = box.left.toInt().coerceIn(0, w)
                val x1 = kotlin.math.ceil(box.right).toInt().coerceIn(0, w)
                val y0 = box.top.toInt().coerceIn(0, h)
                val y1 = kotlin.math.ceil(box.bottom).toInt().coerceIn(0, h)
                if (x1 <= x0 || y1 <= y0) continue
                val under = IntArray((x1 - x0) * (y1 - y0))
                var n = 0
                for (py in y0 until y1) for (px in x0 until x1) under[n++] = backend.shown(px, py)
                if (box.rim) {
                    rimUnder[i] = under
                    continue
                }
                val rim = lines.getOrNull(i - 1)?.takeIf { it.rim && it.text == box.text }
                val bg = if (rim != null) rimUnder[i - 1]!!.let { u -> IntArray(u.size) { over(rim.color, u[it]) } } else under
                val ratios = DoubleArray(bg.size) { Cues.contrast(over(box.color, bg[it]), bg[it]) }.sorted()
                val ratio = ratios[ratios.size / 10]
                // How big it reads at the smallest screen, in sp (pixels over hdpi's 1.5).
                val sp = box.size / density
                val large = if (box.bold) sp >= 18.66f else sp >= 24f
                out += Sample(screen, box.text, sp, rim != null, ratio, if (large) 3.0 else 4.5)
            }
        }
        backend.replay(list)
        return out
    }

    /** Every screen at every TEXT SIZE (#16 review: the layouts that wrap change with it). */
    private val entries = TextSize.entries.flatMap { EveryScreen.all(textSize = it) }

    private val all: List<Sample> by lazy { entries.flatMap { measure(it) } }

    @Test
    fun everyScreenIsMeasured() {
        val screens = all.map { it.screen }.toSet()
        val missing = entries.map { it.name }.filter { it !in screens && !it.startsWith("playing") }
        assertTrue(missing.isEmpty(), "no text measured on $missing")
        assertTrue(all.size > 1000, "measured ${all.size}")
    }

    @Test
    fun everyMenuTextReadsAtWcagContrast() {
        // Every measurement, for a person to read: build/contrast-report.txt.
        java.io.File("build").mkdirs()
        java.io.File("build/contrast-report.txt").writeText(all.sortedBy { it.ratio / it.needs }.joinToString("\n"))
        val low = all.filter { it.ratio < it.needs }
        assertTrue(low.isEmpty(), "${low.size} of ${all.size} texts below WCAG contrast:\n" + low.joinToString("\n"))
    }

    @Test
    fun theAuditFailsPlainWhiteOnTheDimmedSkyAndPassesItRimmed() {
        // The results lines before #147's rim: plain white on the dimmed menu sky (114, 130, 140), 3.98:1.
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        c.textLog = log
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { color = Color.rgb(114, 130, 140) })
        val white = Paint().apply { color = Color.WHITE; textSize = 18f; isFakeBoldText = true }
        val rim = Paint().apply { color = Color.rgb(30, 20, 30); textSize = 18f; isFakeBoldText = true; style = Paint.Style.STROKE }
        c.drawText("Coins 24", 100f, 100f, white)
        c.drawText("Coins 24", 100f, 200f, rim)
        c.drawText("Coins 24", 100f, 200f, white)
        val (plain, rimmed) = measure("self-check", c.list, log)
        assertTrue(!plain.rimmed && kotlin.math.abs(plain.ratio - 3.98) < 0.05 && plain.ratio < plain.needs, "$plain")
        assertTrue(rimmed.rimmed && rimmed.ratio >= rimmed.needs, "$rimmed")
    }
}
