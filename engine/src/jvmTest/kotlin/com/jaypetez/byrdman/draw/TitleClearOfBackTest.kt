package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.EveryScreen
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * #171 review: the grown-up check's and Support's titles shrink only to keep clear of BACK's label as drawn. A flat
 * margin shrank the English titles on near-square screens where they already cleared it (Support at 2208 x 1768,
 * a Z Fold's inner screen, and 2208 x 1840, a Pixel Fold's; the grown-up check at 600 x 500).
 */
class TitleClearOfBackTest {
    private fun titleSize(screen: String, key: String, w: Int, h: Int): Float {
        val m = EveryScreen.all().first { it.name == screen }.open()
        m.tick(30)
        val r = GameRenderer(JvmImages)
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        c.textLog = log
        r.drawMenu(c, m)
        val title = Text[key]
        return log.first { it.text == title }.size
    }

    @Test
    fun englishTitlesThatClearBacksLabelKeepTheirSize() {
        val cases = listOf(
            Triple("support", "support_title", 2208 to 1768), Triple("support", "support_title", 2208 to 1840),
            Triple("grown-up check", "gate_title", 2208 to 1768), Triple("grown-up check", "gate_title", 2208 to 1840),
            Triple("grown-up check", "gate_title", 600 to 500),
        )
        val shrunk = cases.mapNotNull { (screen, key, wh) ->
            val (w, h) = wh
            val size = titleSize(screen, key, w, h)
            if (abs(size - 9 * h / 100f) > 0.01f) "$screen at ${w}x$h: drawn at $size, not ${9 * h / 100f}" else null
        }
        assertTrue(shrunk.isEmpty(), "English titles shrunk though they clear BACK's label:\n" + shrunk.joinToString("\n"))
    }
}
