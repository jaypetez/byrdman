package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.text.AndroidStrings
import com.jaypetez.byrdman.text.PseudoLocale
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.EveryScreen
import com.jaypetez.byrdman.ui.TextSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #17: the game in the en-XA pseudo-locale ([PseudoLocale]: every word accented, a third longer, in
 * brackets) still fits. Every menu screen ([EveryScreen], but the results, as `TextLayoutTest` leaves
 * them to their own test) at every TEXT SIZE on phones, a 4:3 screen and a tablet, and the run's HUD
 * and banners, are drawn in it: no line leaves the screen, no two lines overlap, and the font has a
 * glyph for every letter drawn.
 */
class PseudoLocaleTest {
    private val sizes = listOf(854 to 480, 960 to 720, 1920 to 1080, 2400 to 1080, 2560 to 1600)

    private class Shot(val name: String, val boxes: List<Canvas.TextBox>, val w: Int, val h: Int)

    private fun shoot(name: String, t: TextSize, w: Int, h: Int, draw: (GameRenderer, Canvas) -> Unit): Shot {
        val r = GameRenderer(JvmImages)
        r.textScale = t.scale
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        c.textLog = log
        draw(r, c)
        return Shot("$name ${w}x$h $t", log, w, h)
    }

    /** [boxes] with each line's rim, fill and shadow (the same words, overlapping) merged into one box. */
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

    private fun problems(s: Shot): List<String> {
        val bad = ArrayList<String>()
        val ls = lines(s.boxes)
        for (b in ls) {
            if (b.left < -0.5f || b.top < -0.5f || b.right > s.w + 0.5f || b.bottom > s.h + 0.5f) bad += "${s.name}: '${b.text}' leaves the screen"
        }
        for (i in ls.indices) for (j in i + 1 until ls.size) {
            if (overlap(ls[i], ls[j]) > 0f) bad += "${s.name}: '${ls[i].text}' overlaps '${ls[j].text}'"
        }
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

    /** [g] played on until it is [until] (a tap to start, then left alone), then 200 ticks more. */
    private fun leftAlone(g: Game, until: Phase): Game {
        var n = 0
        while (g.phase != until && n++ < 60 * 600) g.step(Input(jumpHeld = n % 40 < 2 && g.phase == Phase.READY))
        check(g.phase == until) { "${g.stageId} never reached $until: ${g.phase}" }
        repeat(200) { g.step(Input()) }
        return g
    }

    @Test
    fun everyMenuScreenFitsInEnXa() = speaking {
        val bad = ArrayList<String>()
        val seen = HashSet<String>()
        for ((w, h) in sizes) for (t in TextSize.entries) for (e in EveryScreen.all(textSize = t)) {
            if (e.name.startsWith("results")) continue
            val m = e.open()
            m.tick(30)
            val s = shoot(e.name, t, w, h) { r, c -> r.drawMenu(c, m) }
            if (s.boxes.isNotEmpty()) seen += e.name
            bad += problems(s)
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems in en-XA:\n" + bad.take(120).joinToString("\n"))
        assertTrue(seen.size >= 100, "only ${seen.size} screens drew text")
    }

    @Test
    fun theRunsHudAndBannersFitInEnXa() = speaking {
        val bad = ArrayList<String>()
        for ((w, h) in sizes) {
            val runs = listOf(
                "stage start" to Game.stage("1-1"),
                "stage" to Game.stage("1-1").also { g -> repeat(30) { g.step(Input(jumpHeld = true)) } },
                "endless over" to leftAlone(Game.endless(7L), Phase.GAME_OVER),
                "iron over" to leftAlone(Game.stage("1-1", iron = true), Phase.GAME_OVER),
                "zen fall" to leftAlone(Game.zen(7L), Phase.RESPAWNING),
            )
            for ((name, g) in runs) bad += problems(shoot(name, TextSize.NORMAL, w, h) { r, c -> r.draw(c, g, demo = false) })
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems in en-XA:\n" + bad.take(120).joinToString("\n"))
    }

    @Test
    fun theFontHasEveryLetterEnXaUses() {
        val missing = sortedSetOf<Char>()
        for ((key, _) in AndroidStrings.entries) {
            val text = PseudoLocale.lookup(key) ?: continue
            for (c in text) if (c != '\n' && !(PixelFont.REGULAR.has(c.code) && PixelFont.BOLD.has(c.code))) missing += c
        }
        assertTrue(missing.isEmpty(), "no glyph for: ${missing.joinToString(" ") { "$it (U+${it.code.toString(16)})" }}")
    }

    @Test
    fun enXaAccentsPadsAndBracketsEveryLine() {
        assertEquals("[Pláý óñé]", PseudoLocale.pseudo("Play"))
        assertEquals("[PLÅÝ ÓÑÉ]", PseudoLocale.pseudo("PLAY"))
        assertEquals("[%1\$d stárs óñé]", PseudoLocale.pseudo("%1\$d stars"))
        assertEquals("[Ñéw óñé]\n[líñé óñé]", PseudoLocale.pseudo("New\nline"))
        assertEquals("%1\$d / %2\$d", PseudoLocale.pseudo("%1\$d / %2\$d"))
        assertEquals("", PseudoLocale.pseudo(""))
        assertTrue(PseudoLocale.wants("en-XA") && PseudoLocale.wants("en-xa") && !PseudoLocale.wants("en-US") && !PseudoLocale.wants("en"))
        val placeholder = Regex("""%%|%\d+\$[sd]""")
        for ((key, english) in AndroidStrings.entries) {
            val p = PseudoLocale.lookup(key) ?: error("no en-XA for $key")
            val plain = placeholder.replace(english, "")
            if (plain.any { it.isLetter() }) assertTrue(placeholder.replace(p, "").length * 10 >= plain.length * 13, "$key is not longer: $p")
            assertEquals(placeholder.findAll(english).map { it.value }.toList(), placeholder.findAll(p).map { it.value }.toList(), "$key keeps its placeholders")
        }
    }
}
