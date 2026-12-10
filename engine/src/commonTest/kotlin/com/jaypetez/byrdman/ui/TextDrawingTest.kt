package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.math.roundToInt
import kotlin.test.Test

/** Launch batch 16: the text rim (#160), button labels (#162) and HUD icon boxes (#191). */
class TextDrawingTest {
    /** About 0.6 of the text size per character: a wide bold estimate, as other layout tests use. */
    private val measure = { s: String, size: Float -> s.length * 0.6f * size }

    @Test
    fun `small outlined text gets a thinner rim than a title so its letters keep their gaps - issue 160`() {
        for (h in listOf(1080f, 1600f, 720f)) {
            val u = h / 100f
            val small = TextRim.width(3.4f * u, h)
            val title = TextRim.width(12f * u, h)
            // The old rim was 16% of the size at every size: small text now gets 10%.
            assertEquals("3.4u text at $h", maxOf(TextRim.MIN_PX, 3.4f * u * TextRim.SMALL), small, 0.01f)
            if (h >= 1080f) assertTrue("thinner than the old 16% rim", small < 3.4f * u * 0.16f * 0.7f)
            assertEquals("a title keeps its bold rim", 12f * u * 0.16f, title, 0.01f)
            // Never thinner as text grows.
            var last = 0f
            for (k in 10..150) {
                val w = TextRim.width(k / 10f * u, h)
                assertTrue(w >= last)
                last = w
            }
        }
    }

    /** The renderer's own words for a button (prevWorld is "<", pause "II"), not a stand-in. */
    private fun labelOf(b: Button) = ButtonText.labelFor(b)

    /** Every screen with a row of plain buttons, at [w] x [h]. */
    private fun screens(w: Float, h: Float): List<Pair<String, List<Button>>> {
        val p = Progress(Content.default.stages.filter { Progress.worldOf(it.id) <= 1 }.associate { it.id to 3 })
        val out = ArrayList<Pair<String, List<Button>>>()
        val title = Menu(Content.default, p)
        out += "title" to title.layout(w, h)
        val settings = Menu(Content.default, p).also { it.press("settings") }
        for (t in Menu.TABS) {
            settings.press("tab:$t")
            out += "settings $t" to settings.layout(w, h)
        }
        val goals = Menu(Content.default, p).also { it.press("goals") }
        for (t in GoalsLayout.TABS) {
            goals.press("goals:$t")
            out += "goals $t" to goals.layout(w, h)
        }
        val shop = Menu(Content.default, p).also { it.press("shop") }
        for (t in ShopLayout.TABS) {
            shop.press("shop:$t")
            out += "shop $t" to shop.layout(w, h)
        }
        val practice = Menu(Content.default, p).also { it.press("play") }
        while (practice.layout(w, h).none { it.id.startsWith("practice:") } && practice.layout(w, h).any { it.id == "prevWorld" }) practice.press("prevWorld")
        practice.layout(w, h).firstOrNull { it.id.startsWith("practice:") }?.let { practice.press(it.id) }
        out += "practice" to practice.layout(w, h)
        return out
    }

    @Test
    fun `a row of buttons shares one label size and every label keeps 3u clear of its sides - issue 162`() {
        var rows = 0
        for ((w, h) in listOf(2400f to 1080f, 1920f to 1080f, 1440f to 1080f) + PlatformLayoutTest.TABLETS) {
            val u = h / 100f
            for ((name, all) in screens(w, h)) {
                val plain = all.filter(ButtonText::plain)
                for (b in plain) {
                    val size = ButtonText.rowSize(b, all, u, ::labelOf, measure)
                    val arrows = if (b.stepper) 2 * ButtonText.STEPPER_INSET * u else 0f
                    assertTrue("$name ${b.id} at ${w}x$h: 3u clear each side", measure(labelOf(b), size) <= b.right - b.left - 2 * 3f * u - arrows + 0.01f)
                    assertTrue("$name ${b.id}: no bigger than a label's size", size <= ButtonText.labelSize(b, u) + 0.001f)
                    val row = plain.filter { ButtonText.sameRow(it, b) }
                    if (row.size < 2) continue
                    rows++
                    for (o in row) assertEquals("$name at ${w}x$h: ${b.id} and ${o.id} share a size", size, ButtonText.rowSize(o, all, u, ::labelOf, measure), 0.001f)
                }
            }
        }
        assertTrue("rows checked: $rows", rows > 50)
        // The settings tabs on a tablet: CONTROLS no longer smaller than AUDIO (each was fitted alone).
        val u = 16f
        val tabs = Menu(Content.default, Progress()).also { it.press("settings") }.layout(2560f, 1600f).filter { it.id.startsWith("tab:") }
        val sizes = tabs.map { ButtonText.rowSize(it, tabs, u, ::labelOf, measure) }.toSet()
        assertEquals("one size for the tab row: $sizes", 1, sizes.size)
    }

    @Test
    fun `rows are sized by the words the renderer draws and the side room is pinned at 3u - issue 162`() {
        fun b(id: String, label: String? = null) = Button(id, 0f, 0f, 100f, 20f, label = label)
        // The renderer draws these ids as symbols: a stand-in like "PREVWORLD" sized rows it never drew.
        assertEquals("<", ButtonText.labelFor(b("prevWorld")))
        assertEquals(">", ButtonText.labelFor(b("nextWorld")))
        assertEquals("II", ButtonText.labelFor(b("pause")))
        assertEquals("PLAY", ButtonText.labelFor(b("play")))
        assertEquals("a button's own label wins", "MUSIC: ON", ButtonText.labelFor(b("music", "MUSIC: ON")))
        assertEquals("any other id as it is", "tab:audio", ButtonText.labelFor(b("tab:audio")))
        // #162's room, as a number: measuring against PAD itself would pass with PAD back at 1.
        assertEquals(3f, ButtonText.PAD, 0f)
    }

    @Test
    fun `a HUD icon's box sits on whole pixels the same width for every icon of a size - issue 191`() {
        val out = FloatArray(4)
        for (h in listOf(1600f, 1440f, 1080f, 720f)) {
            val hud = HudLayout.unit(h)
            val icon = HudLayout.ICON * hud
            val widths = HashSet<Float>()
            for (i in 0 until 3) {
                HudLayout.iconBox(HudLayout.PAD * hud + i * (icon + 2 * hud), HudLayout.PAD * hud, icon, out)
                for (v in out) assertEquals("whole pixels at $h: ${out.toList()}", v.roundToInt().toFloat(), v, 0f)
                widths += out[2] - out[0]
                assertEquals("square", out[2] - out[0], out[3] - out[1], 0f)
            }
            assertEquals("one width at $h: $widths", 1, widths.size)
        }
    }
}
