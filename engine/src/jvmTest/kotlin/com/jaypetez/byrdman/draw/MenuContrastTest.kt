package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.ui.Cues
import com.jaypetez.byrdman.ui.EveryScreen
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.TextSize
import java.awt.geom.Rectangle2D
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Text contrast on every menu screen (#16, Play's pre-launch accessibility check): each screen of
 * [EveryScreen] is drawn at the smallest supported size (854 x 480, hdpi), at every TEXT SIZE, by the reference backend,
 * and before each piece of text is drawn the pixels under it are read. The text's colour over each
 * of them gives a WCAG 2 contrast ratio; the 10th percentile (the darkest tenth of the backdrop
 * behind a white word, not one stray pixel) must reach 4.5:1, or 3:1 for large text (WCAG's 14 pt
 * bold, 18.66 sp: the menu font is bold). Text drawn over a dark rim is measured against the rim.
 *
 * WCAG 1.4.3 [https://www.w3.org/TR/WCAG22/#contrast-minimum]; the numbers are in
 * `docs/research/ACCESSIBILITY.md`.
 */
class MenuContrastTest {
    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    private val w = 854
    private val h = 480
    private val density = 1.5f

    /** One piece of text as drawn: its [ratio] (10th percentile) and the ratio it [needs]. */
    class Sample(val screen: String, val text: String, val sp: Float, val rimmed: Boolean, val ratio: Double, val needs: Double) {
        override fun toString() = "$screen: \"$text\" ${"%.1f".format(sp)} sp${if (rimmed) " rimmed" else ""}: " +
            "${"%.2f".format(ratio)}:1, needs ${needs}:1"
    }

    private fun over(argb: Int, under: Int) = Cues.over(argb, under) and 0xFFFFFF

    /** Every piece of text [entry]'s screen draws, measured. */
    private fun measure(entry: EveryScreen.Entry): List<Sample> {
        val m = entry.open()
        m.tick(30)
        val r = GameRenderer(JvmImages)
        // As the host does (GameHost.applySettings): the menus' text at the player's TEXT SIZE.
        r.textScale = m.settings.textSize.scale
        val c = Canvas()
        c.begin(w, h)
        val s = m.screen
        if (s is Screen.Playing) r.draw(c, Game.stage(s.stageId ?: "1-1"), demo = false)
        r.drawMenu(c, m)
        return measure(entry.name, c.list)
    }

    /** Every piece of text in [list], measured against what is under it when it is drawn. */
    private fun measure(screen: String, list: DrawList): List<Sample> {
        val out = ArrayList<Sample>()
        val backend = ReferenceBackend(w, h)
        // A rim (the same text, stroked) is drawn just before its text: what was under the rim, and its colour.
        var rimKey: String? = null
        var rimUnder: IntArray? = null
        var rimColor = 0
        backend.beforeOp = hook@{ list, k, fi, ii ->
            if (list.ops[k] != DrawList.TEXT) return@hook
            val start = list.ints[ii]
            val count = list.ints[ii + 1]
            val row = list.ints[ii + 2]
            val x = list.floats[fi]
            val y = list.floats[fi + 1]
            val str = String(list.chars, start, count)
            if (str.isBlank()) return@hook
            val pi = row * DrawList.PI_STRIDE
            val pf = row * DrawList.PF_STRIDE
            val color = list.paintInts[pi + DrawList.PI_COLOR]
            val style = list.paintInts[pi + DrawList.PI_STYLE]
            val size = list.paintFloats[pf + DrawList.PF_TEXT_SIZE].let { if (it.isNaN()) Paint.DEFAULT_TEXT_SIZE else it }
            val flags = list.paintInts[pi + DrawList.PI_TRI_FLAGS] shr Paint.BOLD_SHIFT and 3
            val bold = if (flags == 0) list.paintInts[pi + DrawList.PI_CTOR_FLAGS] and Paint.FAKE_BOLD_TEXT_FLAG != 0 else flags == 2
            val adv = size * if (bold) 0.6f else 0.55f
            val wide = adv * count
            val left = when (list.paintInts[pi + DrawList.PI_ALIGN]) {
                Paint.Align.CENTER.ordinal -> x - wide / 2
                Paint.Align.RIGHT.ordinal -> x - wide
                else -> x
            }
            val box = backend.transform.createTransformedShape(Rectangle2D.Float(left, y - size * 0.7f, wide, size * 0.7f)).bounds2D
            val x0 = box.minX.toInt().coerceIn(0, w)
            val x1 = box.maxX.toInt().coerceIn(0, w)
            val y0 = box.minY.toInt().coerceIn(0, h)
            val y1 = box.maxY.toInt().coerceIn(0, h)
            if (x1 <= x0 || y1 <= y0) return@hook
            val under = IntArray((x1 - x0) * (y1 - y0))
            var n = 0
            for (py in y0 until y1) for (px in x0 until x1) under[n++] = backend.shown(px, py)
            val key = "$str@$x,$y"
            if (style == Paint.Style.STROKE.ordinal) {
                rimKey = key
                rimUnder = under
                rimColor = color
                return@hook
            }
            val rimmed = rimKey == key && rimUnder?.size == under.size
            val bg = if (rimmed) IntArray(under.size) { over(rimColor, rimUnder!![it]) } else under
            rimKey = null
            val ratios = DoubleArray(bg.size) { Cues.contrast(over(color, bg[it]), bg[it]) }.sorted()
            val ratio = ratios[ratios.size / 10]
            // How big it reads at the smallest screen, in sp (device pixels over hdpi's 1.5).
            val sp = (size * kotlin.math.sqrt(kotlin.math.abs(backend.transform.determinant)).toFloat()) / density
            val large = if (bold) sp >= 18.66f else sp >= 24f
            out += Sample(screen, str, sp, rimmed, ratio, if (large) 3.0 else 4.5)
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
        assertTrue(all.size > 300, "measured ${all.size}")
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
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { color = Color.rgb(114, 130, 140) })
        val white = Paint().apply { color = Color.WHITE; textSize = 17f; isFakeBoldText = true }
        val rim = Paint().apply { color = Color.rgb(30, 20, 30); textSize = 17f; isFakeBoldText = true; style = Paint.Style.STROKE; strokeWidth = 3f }
        c.drawText("Coins 24", 100f, 100f, white)
        c.drawText("Coins 24", 100f, 200f, rim)
        c.drawText("Coins 24", 100f, 200f, white)
        val (plain, rimmed) = measure("self-check", c.list)
        assertTrue(!plain.rimmed && kotlin.math.abs(plain.ratio - 3.98) < 0.05 && plain.ratio < plain.needs, "$plain")
        assertTrue(rimmed.rimmed && rimmed.ratio >= rimmed.needs, "$rimmed")
    }
}
