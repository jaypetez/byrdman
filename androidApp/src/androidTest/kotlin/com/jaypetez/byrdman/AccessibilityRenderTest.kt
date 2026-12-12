package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.Cues
import com.jaypetez.byrdman.ui.LockedTag
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.TextFit
import com.jaypetez.byrdman.ui.TextSize
import com.jaypetez.byrdman.ui.Words
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Batch 17 drawn for real: at every TEXT SIZE (#146) and on 16:9, 4:3, 20:9 and 16:10 screens,
 * every menu line [GameRenderer.fitText] draws fits its room and is at least [TextFit.MIN_UNITS]
 * tall; and selected shop cards are drawn with their edge and tick (#145). Frames are saved
 * (`frames/a11y-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val sizes = listOf(1920 to 1080, 1440 to 1080, 2400 to 1080, 2560 to 1600)

    private fun menu(cleared: Int, ff: Boolean, vararg ids: String): Menu {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        for (s in Content.default.stages.filter { Progress.worldOf(it.id) <= cleared }) m.progress.record(StageResult(s.id, 100, 0, 3, 3, 0, 0, 0))
        m.setFullFlight(ff)
        for (id in ids) m.press(id)
        return m
    }

    /** The screens checked: each made fresh (pressing buttons changes a menu). */
    private val screens: List<Pair<String, () -> Menu>> = listOf(
        "title" to { menu(10, true) },
        "title-new" to { menu(0, false) },
        "settings-feel" to { menu(1, false, "settings", "tab:feel") },
        "settings-controls" to { menu(1, false, "settings", "tab:controls") },
        "settings-assist" to { menu(1, false, "settings", "tab:assist") },
        "settings-about" to { menu(1, false, "settings", "tab:about") },
        "shop" to { menu(3, false, "shop") },
        "goals" to { menu(3, false, "goals") },
        "badges" to { menu(3, false, "goals", "goals:achievements") },
        "map" to { menu(2, false, "play") },
        "paywall" to { menu(2, false, "settings", "tab:data", "set:fullFlight").also { m ->
            // The grown-up check comes first (#32): answered, the paywall.
            val q = (m.screen as Screen.ParentGate).question
            for (c in q.answer.toString()) m.press("gate:$c")
            m.press("gate:ok")
        } },
        "results" to {
            menu(1, false, "play", "stage:1-2").apply { finished(StageResult("1-2", 1800, 24, 1, 3, 0, 0, 500)) }
        },
    )

    private fun draw(m: Menu, w: Int, h: Int, name: String?) {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), m)
        if (name != null) File(outDir, "a11y-$name-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun everyMenuLineFitsAndClearsTheFloor_atEveryTextSize_146() {
        renderer.recordFits = true
        try {
            var lines = 0
            val bad = ArrayList<String>()
            for (t in TextSize.entries) {
                renderer.textScale = t.scale
                for ((w, h) in sizes) for ((name, make) in screens) {
                    renderer.fits.clear()
                    draw(make(), w, h, "${t.name.lowercase()}-$name")
                    val drawn = renderer.fits.toList()
                    for (l in drawn) {
                        // (Text measures a pixel or two off its scaled size: half a percent of slack.)
                        if (l.room > 0f && l.width > l.room * 1.005f + 1f) bad += "$t $name ${w}x$h: '${l.text}' ${l.width} > ${l.room}"
                        if (l.units < TextFit.MIN_UNITS - 0.01f) bad += "$t $name ${w}x$h: '${l.text}' at ${l.units}u"
                        // Review of #294: fitText judges a line by its inked width (fake bold's extra
                        // ink, #289), so what it records, and fits to the room, is never the bare width.
                        // Measured in the face it was drawn in (#31: a locked tag on a 4:3 card, or a
                        // crowded badge, falls back to the narrower Regular).
                        val px = l.units * h / 100f
                        if (l.width < TextFit.inked(renderer.menuTextWidth(l.text, px, l.bold), px) - 0.5f) bad += "$t $name ${w}x$h: '${l.text}' fitted by its bare width ${l.width}"
                    }
                    // No two lines overlap (a wrapped or grown line must not run into the next one).
                    for (i in drawn.indices) for (j in i + 1 until drawn.size) {
                        val a = drawn[i]
                        val b = drawn[j]
                        val across = minOf(a.right, b.right) - maxOf(a.left, b.left)
                        val down = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
                        if (across > 2f && down > 2f) bad += "$t $name ${w}x$h: '${a.text}' overlaps '${b.text}'"
                    }
                    lines += drawn.size
                }
            }
            assertTrue("${bad.size} problems:\n" + bad.distinct().take(40).joinToString("\n"), bad.isEmpty())
            assertTrue("lines checked: $lines", lines > 500)
        } finally {
            renderer.recordFits = false
            renderer.textScale = 1f
        }
    }

    @Test
    fun biggerTextDrawsBiggerMenuLines_146() {
        renderer.recordFits = true
        try {
            var lastFits = emptyList<GameRenderer.DrawnLine>()
            fun sizes(t: TextSize): List<Float> {
                renderer.textScale = t.scale
                renderer.fits.clear()
                draw(menu(1, false, "play", "stage:1-2").apply { finished(StageResult("1-2", 1800, 24, 1, 3, 0, 0, 500)) }, 1920, 1080, null)
                lastFits = renderer.fits.toList()
                return renderer.fits.map { it.units }
            }
            // #31: text is drawn in whole pixel-font steps, compared as drawn (the whole step), not as asked.
            // Each line is as big or bigger at each size up. Review of #31: every body line (drawn at NORMAL
            // no bigger than a 3.6-unit line's step) is at least a whole step bigger at LARGE unless its room
            // can't hold that step (a fitted line; never most of them), and LARGEST
            // draws the screen's lines at least 10% bigger in steps than NORMAL (rounding after the 1.15x
            // once left LARGE drawing body text at NORMAL's step, and the old bound didn't notice).
            fun drawn(units: List<Float>) = units.map { com.jaypetez.byrdman.draw.PixelFont.scaleOf(it * 1080 / 100f) }
            val normal = drawn(sizes(TextSize.NORMAL))
            val large = drawn(sizes(TextSize.LARGE))
            val largeFits = lastFits
            val largest = drawn(sizes(TextSize.LARGEST))
            assertEquals(normal.size, large.size)
            assertEquals(normal.size, largest.size)
            assertTrue("$normal vs $large", normal.indices.all { large[it] >= normal[it] })
            assertTrue("$large vs $largest", normal.indices.all { largest[it] >= large[it] })
            val body = com.jaypetez.byrdman.draw.PixelFont.scaleOf(3.6f * 1080 / 100f)
            val bodyLines = normal.indices.filter { normal[it] <= body }
            assertTrue("body lines: $normal", bodyLines.size >= 3)
            // A body line that doesn't grow must be one its room can't hold a step bigger (a fitted line).
            val stuck = bodyLines.filter { large[it] <= normal[it] }
            val unfitted = stuck.filter { val l = largeFits[it]; l.room <= 0f || l.width * (large[it] + 1) / large[it] <= l.room }
            assertTrue("LARGE grows every body line a step, or its room is full: $normal vs $large, ${unfitted.map { largeFits[it].text }}", unfitted.isEmpty())
            assertTrue("LARGE grows most body lines: $normal vs $large", stuck.size * 2 < bodyLines.size)
            assertTrue("LARGEST 10% bigger in steps: $normal vs $largest", largest.sum() >= normal.sum() * 1.1f)
        } finally {
            renderer.recordFits = false
            renderer.textScale = 1f
        }
    }

    /**
     * Review of #146: each [GameRenderer.menuLine] asks for the size the screen set, not the size the
     * line before it was drawn at. The daily's and the remix's three small lines (best, stats, and
     * the daily's reward) are all set at 3.5 units, so at every TEXT SIZE they are drawn at one size.
     */
    @Test
    fun resultsStatLinesShareOneSize_atEveryTextSize_146() {
        val result = StageResult(Daily.STAGE_ID, 1800, 24, 1, 3, 0, 0, 500)
        val daily = Menu(Content.default, Progress(), Settings(tutorialDone = true)) { LocalDate(2026, 12, 3) }.apply {
            press("daily")
            finished(result)
        }
        val remixResult = result.copy(stageId = Remix.STAGE_ID)
        val remix = menu(1, true, "remix", "remixNew").apply { finished(remixResult) }
        assertTrue("${daily.screen}", (daily.screen as Screen.Results).daily != null)
        assertTrue("${remix.screen}", (remix.screen as Screen.Results).remix != null)
        renderer.recordFits = true
        try {
            for (t in TextSize.entries) {
                renderer.textScale = t.scale
                for ((name, m, small) in listOf(
                    Triple("daily", daily, listOf("New best today", Words.dailyStats(result.coins, result.bigCoins, result.deaths), "Daily reward +")),
                    Triple("remix", remix, listOf("New best for", Words.remixStats(remixResult.score, remixResult.coins, remixResult.heartsLost, remixResult.deaths))),
                )) {
                    renderer.fits.clear()
                    draw(m, 1920, 1080, null)
                    val lines = renderer.fits.filter { l -> small.any { l.text.startsWith(it) } }
                    assertEquals("$t $name: ${renderer.fits.map { it.text }}", small.size, lines.size)
                    val sizes = lines.map { it.units }
                    assertTrue("$t $name: ${lines.map { it.text to it.units }}", sizes.max() - sizes.min() < 0.01f)
                }
            }
        } finally {
            renderer.recordFits = false
            renderer.textScale = 1f
        }
    }

    /** Review of #147: a greyed button is drawn with [Cues.DISABLED_FILL], opaque, over the sky. */
    @Test
    fun aGreyedButtonIsFilledWithTheOpaqueGrey_147() {
        val m = menu(0, false)
        val (w, h) = 1920 to 1080
        val b = m.buttons(w.toFloat(), h.toFloat()).first { !it.enabled && !it.info }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), m)
        // Inside the edge, left of the label: the fill alone.
        val x = (b.left + (b.right - b.left) * 0.06f).toInt()
        val y = ((b.top + b.bottom) / 2).toInt()
        assertEquals("${b.id} at ($x, $y)", Integer.toHexString(Cues.DISABLED_FILL), Integer.toHexString(bmp.getPixel(x, y)))
    }

    /**
     * Issue #289, drawn for real: on every screen and TEXT SIZE, each locked World 3 card's FULL
     * FLIGHT words (as the menu paint measures them, with fake bold's ink) are drawn inside the
     * tag [LockedTag] lays out, at least [TextFit.MIN_UNITS] tall; and a phone at the normal text
     * size keeps them on one line under the big lock. Frames: `frames/a11y-*-locked-tag-*.png`.
     */
    @Test
    fun lockedCardTagWordsStayInsideTheTag_289() {
        renderer.recordFits = true
        val bad = ArrayList<String>()
        var lines = 0
        try {
            for (t in TextSize.entries) {
                renderer.textScale = t.scale
                for ((w, h) in sizes) for (starred in listOf(false, true)) {
                    val m = menu(2, false, "play")
                    // Review of #294: stars won before Full Flight was lost still show on the locked cards.
                    if (starred) for (n in 2..5) m.progress.record(StageResult("3-$n", 100, 0, 3, 3, 0, 0, 0))
                    renderer.fits.clear()
                    draw(m, w, h, "${t.name.lowercase()}-locked-tag${if (starred) "-stars" else ""}")
                    val u = h / 100f
                    val cards = m.buttons(w.toFloat(), h.toFloat()).filter { it.id.startsWith("stage:") && it.fullFlight }
                    assertTrue("${w}x$h: locked cards", cards.isNotEmpty())
                    for (card in cards) {
                        // Laid out as the renderer does (#31: Bold, or Regular when Bold won't fit at the floor).
                        val l = LockedTag.layout(card, u, t.scale, { s, size -> renderer.menuTextWidth(s, size) }, stars = starred, light = { s, size -> renderer.menuTextWidth(s, size, false) })
                        val tag = l.tag
                        val drawn = renderer.fits.filter { it.text in l.lines && it.left >= card.left && it.right <= card.right + 1f && it.top >= card.top - 4 * u && it.bottom <= card.bottom + 4 * u }
                        val where = "$t ${w}x$h ${card.id}${if (starred) " stars" else ""}"
                        if (drawn.size != l.lines.size) bad += "$where: drew ${drawn.map { it.text }} for ${l.lines}"
                        for (d in drawn) {
                            lines++
                            if (d.width > d.room + 0.5f) bad += "$where: '${d.text}' ${d.width} > ${d.room}"
                            if (d.left < tag.left || d.right > tag.right) bad += "$where: '${d.text}' runs past the tag's side"
                            if (d.top < tag.top - 0.5f || d.bottom > tag.bottom + 0.5f) bad += "$where: '${d.text}' ${d.top}..${d.bottom} outside the tag ${tag.top}..${tag.bottom}"
                            if (d.units < TextFit.MIN_UNITS - 0.01f) bad += "$where: '${d.text}' at ${d.units}u"
                        }
                        // A phone at the normal size: the words (ASK A over GROWN-UP since #32) under the big lock.
                        if (!starred && t == TextSize.NORMAL && w.toFloat() / h >= 16f / 9f - 0.01f && !l.bigLock) bad += "$where: a phone's card has no big lock: ${l.lines} (GROWN-UP ${renderer.menuTextWidth("GROWN-UP", 100f)} per 100; room ${l.room / u}u)"
                    }
                }
            }
            assertTrue("${bad.size} problems:\n" + bad.distinct().take(40).joinToString("\n"), bad.isEmpty())
            assertTrue("tag lines checked: $lines", lines >= 2 * 4 * sizes.size * TextSize.entries.size)
        } finally {
            renderer.recordFits = false
            renderer.textScale = 1f
        }
    }

    @Test
    fun theSelectedShopCardHasItsEdgeAndTick_145() {
        draw(menu(3, false, "shop"), 1920, 1080, "selected-shop")
        assertEquals(1, renderer.selectedCardsDrawn)
        draw(menu(3, false, "settings"), 1920, 1080, null)
        assertEquals(0, renderer.selectedCardsDrawn)
    }
}
