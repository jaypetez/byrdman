package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.TextSize
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A world's bonus card holds its title and hint (#16 review): every line of both lies inside the
 * card on every world, locked and open, at every TEXT SIZE, on the smallest supported screen. At
 * LARGEST the title over a wrapped hint is taller than the card, so the block shrinks to fit.
 */
class BonusCardLayoutTest {
    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    private val w = 854f
    private val h = 480f
    private val content = Content.default

    private fun menu(textSize: TextSize, open: Boolean): Menu {
        val p = Progress()
        for (s in content.stages) p.record(StageResult(s.id, 1000, 0, 3, 3, 0, 0, 0))
        if (open) for (s in content.stages) p.feathers.grantForTests(s.id, 1)
        return Menu(content, p, Settings(tutorialDone = true, textSize = textSize), { 0L }, { LocalDate(2026, 3, 3) }).also {
            it.setFullFlight(true, Entitlement.OWNED, "$4.99")
        }
    }

    @Test
    fun everyLineOfEveryBonusCardLiesInsideTheCard() {
        var checked = 0
        for (size in TextSize.entries) for (open in listOf(false, true)) {
            val m = menu(size, open)
            m.press("play")
            while ((m.screen as Screen.WorldMap).world > m.worlds.first()) m.press("prevWorld")
            while (true) {
                val world = (m.screen as Screen.WorldMap).world
                val card = m.buttons(w, h).firstOrNull { it.id == "bonus:$world" }
                if (card != null) {
                    val r = GameRenderer(JvmImages)
                    r.textScale = size.scale
                    r.recordFits = true
                    r.fits.clear()
                    val c = Canvas()
                    c.begin(w.toInt(), h.toInt())
                    r.drawMenu(c, m)
                    val words = r.bonusCards[world].orEmpty()
                    val lines = r.fits.filter { f -> words.any { it.contains(f.text) } && f.top >= card.top - 20f }
                    assertTrue(lines.size >= 2, "world $world ${size.name} open=$open: drew ${lines.map { it.text }}")
                    for (l in lines) {
                        assertTrue(
                            l.top >= card.top && l.bottom <= card.bottom && l.left >= card.left && l.right <= card.right,
                            "world $world ${size.name} open=$open: \"${l.text}\" ${l.left},${l.top} to ${l.right},${l.bottom} " +
                                "outside the card ${card.left},${card.top} to ${card.right},${card.bottom}",
                        )
                        checked++
                    }
                }
                if (world == m.worlds.last()) break
                m.press("nextWorld")
            }
        }
        assertTrue(checked > 40, "checked $checked lines")
    }
}
