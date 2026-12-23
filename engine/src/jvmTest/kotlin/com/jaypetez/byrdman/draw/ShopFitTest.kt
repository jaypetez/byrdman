package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.text.PseudoLocale
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.EveryScreen
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.ShopLayout
import com.jaypetez.byrdman.ui.TextSize
import com.jaypetez.byrdman.ui.Upgrade
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #169: the shop's names, tags, prices and preview lines clear each other by the letters drawn. `PseudoLocaleTest`
 * draws each shop tab as it opens; here every item of every tab is selected in turn, on every page, in en-XA on the
 * smallest screen, and the cards' birds and the power-up preview's name are checked too.
 */
class ShopFitTest {
    private class Shot(val name: String, val boxes: List<Canvas.TextBox>, val images: List<RectF>)

    private fun shoot(name: String, m: Menu, t: TextSize, w: Int, h: Int): Shot {
        val r = GameRenderer(JvmImages)
        r.textScale = t.scale
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        val images = ArrayList<RectF>()
        c.textLog = log
        c.imageLog = images
        r.drawMenu(c, m)
        return Shot("$name ${w}x$h $t", log, images)
    }

    /** [boxes] with each line's rim and fill (the same words, overlapping) merged into one box. */
    private fun lines(boxes: List<Canvas.TextBox>): List<Canvas.TextBox> {
        val out = ArrayList<Canvas.TextBox>()
        for (b in boxes) {
            val i = out.indexOfFirst { it.text == b.text && overlap(it, b) > 0f }
            if (i < 0) out += b else {
                val a = out[i]
                out[i] = Canvas.TextBox(a.text, minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom), a.size)
            }
        }
        return out
    }

    private fun overlap(a: Canvas.TextBox, b: Canvas.TextBox): Float {
        val x = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val y = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return if (x > 0f && y > 0f) x * y else 0f
    }

    /** As `PseudoLocaleTest`: no line leaves the screen, no two lines overlap. */
    private fun problems(s: Shot, w: Int, h: Int): List<String> {
        val bad = ArrayList<String>()
        val ls = lines(s.boxes)
        for (b in ls) if (b.left < -0.5f || b.top < -0.5f || b.right > w + 0.5f || b.bottom > h + 0.5f) bad += "${s.name}: '${b.text}' leaves the screen"
        for (i in ls.indices) for (j in i + 1 until ls.size) if (overlap(ls[i], ls[j]) > 0f) bad += "${s.name}: '${ls[i].text}' overlaps '${ls[j].text}'"
        return bad
    }

    private fun <T> speaking(body: () -> T): T {
        val before = Text.strings
        Text.strings = PseudoLocale
        try {
            return body()
        } finally {
            Text.strings = before
        }
    }

    /** Every shop tab at [t], each item selected in turn on every page of its shelf: [body] gets each, with what is selected. */
    private fun everyItem(t: TextSize, w: Int, h: Int, body: (String, Menu) -> Unit) {
        val suffix = if (t == TextSize.NORMAL) "" else " (${t.name.lowercase()})"
        for (tab in ShopLayout.TABS) {
            val m = EveryScreen.all(textSize = t).first { it.name == "shop $tab$suffix" }.open()
            do {
                for (id in m.buttons(w.toFloat(), h.toFloat()).map { it.id }.filter { it.startsWith("item:") }) {
                    m.press(id)
                    body("shop $tab $id page ${(m.screen as Screen.Shop).page}", m)
                }
                if (m.buttons(w.toFloat(), h.toFloat()).none { it.id == "shopPage" }) break
                m.press("shopPage")
            } while ((m.screen as Screen.Shop).page != 0)
        }
    }

    @Test
    fun everyShopItemAndPageFitsInEnXaOnTheSmallestScreen() = speaking {
        val bad = ArrayList<String>()
        var shots = 0
        for (t in listOf(TextSize.NORMAL, TextSize.LARGEST)) everyItem(t, 854, 480) { name, m ->
            val s = shoot(name, m, t, 854, 480)
            assertTrue(s.boxes.isNotEmpty(), "${s.name} drew text")
            bad += problems(s, 854, 480)
            shots++
        }
        // Skins and hats take two pages each, the event hats two: at least one shot per item.
        assertTrue(shots >= 2 * 30, "only $shots shots")
        assertEquals(emptyList(), bad)
    }

    /** A card's bird stands on its name: its feet at or above the name's ink (an accent over a capital), never on it. */
    @Test
    fun theCardsBirdsStayAboveTheirNamesInEnXa() = speaking {
        val bad = ArrayList<String>()
        var birds = 0
        for (t in listOf(TextSize.NORMAL, TextSize.LARGEST)) everyItem(t, 854, 480) { name, m ->
            if ((m.screen as Screen.Shop).tab == "power-ups") return@everyItem
            val s = shoot(name, m, t, 854, 480)
            for (card in m.buttons(854f, 480f).filter { it.id.startsWith("item:") }) {
                val cx = (card.left + card.right) / 2
                // The bird is the card's one bitmap centred on it (the price's coin or lock sits left of the number).
                val bird = s.images.filter { kotlin.math.abs((it.left + it.right) / 2 - cx) < 1f && it.right > it.left && it.bottom > card.top && it.bottom <= card.bottom }
                    .maxByOrNull { it.bottom - it.top } ?: continue
                // Its own lines only: the row above ends a gap higher.
                val inCard = s.boxes.filter { (it.left + it.right) / 2 in card.left..card.right && it.bottom > card.top && it.bottom <= card.bottom + 1f }
                val nameTop = inCard.minOfOrNull { it.top } ?: continue
                birds++
                if (bird.bottom > nameTop + 0.5f) bad += "${s.name} ${card.id}: the bird's feet at ${bird.bottom}, the name's ink from $nameTop"
            }
        }
        assertTrue(birds >= 60, "only $birds birds checked")
        assertEquals(emptyList(), bad)
    }

    /**
     * On screens 417 to 464 px tall the magnet's blurb wraps at the text floor in English too, and its name rose into the
     * tabs: there the blurb is cut short to one row, and the name's ink stays under the tabs' bottom.
     */
    @Test
    fun theMagnetsNameStaysUnderTheTabsInEnglishAt854x440() {
        val (w, h) = 854 to 440
        val u = h / 100f
        val p = ShopLayout.preview(w.toFloat(), h.toFloat())
        val label = Upgrade.MAGNET.label.uppercase()
        val blurb = Upgrade.MAGNET.blurb
        for (t in TextSize.entries) {
            val suffix = if (t == TextSize.NORMAL) "" else " (${t.name.lowercase()})"
            val m = EveryScreen.all(textSize = t).first { it.name == "shop power-ups$suffix" }.open()
            m.press("item:magnet")
            val s = shoot("magnet", m, t, w, h)
            val inPreview = s.boxes.filter { it.right <= p.right + 1f && it.left >= p.left - 1f }
            val name = inPreview.filter { it.text.isNotBlank() && label.contains(it.text) }
            assertTrue(name.isNotEmpty(), "$t: no name drawn in the preview: ${inPreview.map { it.text }}")
            val top = name.minOf { it.top }
            assertTrue(top >= ShopLayout.TABS_BOTTOM * u - 0.5f, "$t: the name's ink from $top, the tabs' bottom at ${ShopLayout.TABS_BOTTOM * u}")
            val cut = inPreview.filter { it.text.endsWith(com.jaypetez.byrdman.ui.TextFit.ELLIPSIS) && blurb.startsWith(it.text.removeSuffix(com.jaypetez.byrdman.ui.TextFit.ELLIPSIS)) }
            assertTrue(cut.isNotEmpty(), "$t: the blurb isn't cut short to one row: ${inPreview.map { it.text }}")
        }
    }
}
