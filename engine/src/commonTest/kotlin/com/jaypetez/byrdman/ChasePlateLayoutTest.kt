package com.jaypetez.byrdman

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.ui.CreditsRoll
import com.jaypetez.byrdman.ui.HudLayout
import com.jaypetez.byrdman.ui.PowerRings
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * The dark plate a chasing wall draws behind the HUD's corner ([HudLayout.chasePlate], the rect
 * GimmickPainter.drawChase draws), against where the HUD's left column is drawn on a phone: from
 * the safe area's corner, at the phone's larger HUD unit (#195: [HudLayout.unit]), #296.
 */
class ChasePlateLayoutTest {
    // A 2400x1080 phone at 420 dpi (2.625 px a dp), as in PlatformLayoutTest and SafeAreaRenderTest.
    private val h = 1080f
    private val scale = h / (Config.VIEW_ROWS * Config.TILE)
    private val phone = HudLayout.unit(h, HudLayout.minUnit(2.625f))

    // A safe area inset by a cutout on the left and a status bar on top: the HUD's corner, in pixels.
    private val safeLeft = 126f
    private val safeTop = 63f

    // As drawHud places them, in HUD units from the HUD's corner: hearts ICON + 2 apart from PAD, a
    // count from PAD + ICON + 3 with digits ~0.62 of the text size, and the coin row's bottom.
    private fun lastHeart(hearts: Int) = HudLayout.PAD + hearts * (HudLayout.ICON + 2f) - 2f
    private val count = HudLayout.PAD + HudLayout.ICON + 3f + 3 * 0.62f * HudLayout.LABEL_SIZE
    private val coinsBottom = PowerRings.rowAbove(zen = false)

    private fun plate(hudUnit: Float, hearts: Int) = FloatArray(4).also { HudLayout.chasePlate(safeLeft, safeTop, hudUnit, scale, hearts, it) }

    @Test
    fun `the chase's HUD plate covers the phone-sized HUD from the safe area's corner - 296`() {
        assertTrue("the phone's HUD is larger than the world's scale ($phone > $scale)", phone > scale)
        for (hearts in listOf(3, 6)) {
            val (l, t, r, b) = plate(phone, hearts).toList()
            // Out to the screen's corner, so nothing of the wall shows above or left of the HUD.
            assertTrue("$hearts hearts: the plate starts at the screen's corner ($l, $t)", l <= 0f && t <= 0f)
            // Down past the coin row and right past the last heart and a 3-digit count, as the HUD draws them.
            val coinsPx = safeTop + coinsBottom * phone
            assertTrue("$hearts hearts: the plate ends at y=$b px, the coin row at $coinsPx px", b >= coinsPx)
            val heartPx = safeLeft + lastHeart(hearts) * phone
            assertTrue("$hearts hearts: the plate ends at x=$r px, the last heart at $heartPx px", r > heartPx)
            val countPx = safeLeft + count * phone
            assertTrue("$hearts hearts: the plate ends at x=$r px, a 3-digit count at $countPx px", r > countPx)
        }
    }

    @Test
    fun `with no HUD unit set the chase's plate keeps the world's scale and its old size - 296`() {
        // hudUnit 0 (as before the renderer says where the HUD is): the world's scale, and with three
        // hearts the width it always had.
        val (_, _, r, b) = plate(0f, 3).toList()
        assertEquals(safeTop + HudLayout.CHASE_PLATE_H * scale, b, 0.001f)
        assertEquals(safeLeft + HudLayout.CHASE_PLATE_W * scale, r, 0.001f)
    }

    @Test
    fun `the credits roll's top line stays under the credits flight's HUD on a phone - 296 sibling`() {
        // The credits flight is no boss stage, so its HUD is drawn at the phone's larger unit. It shows
        // one row only (its coins, PAD..PAD + ICON). The roll's lines start at CreditsRoll.TOP (h/100
        // units, a baseline); the title is drawn at twice SIZE, so its glyphs reach about that far above.
        val hudBottom = (HudLayout.PAD + HudLayout.ICON) * phone
        val titleTop = (CreditsRoll.TOP - 2 * CreditsRoll.SIZE) * h / 100f
        assertTrue("the credits HUD ends at $hudBottom px; the roll's highest glyph at $titleTop px", hudBottom < titleTop)
    }
}
