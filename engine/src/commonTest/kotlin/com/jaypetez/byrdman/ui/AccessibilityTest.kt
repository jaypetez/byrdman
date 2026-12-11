package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.art.Bobbing
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Batch 17, accessibility: bigger menu text with a floor (#146), colour-blind-safe cues (#145),
 * contrast and touch targets (#147), and reduced motion that really stops things (#208).
 */
class AccessibilityTest {
    /** A rough measure: every character is [size] * 0.55 wide. */
    private val measure: TextMeasure = TextMeasure { s, size -> s.length * size * 0.55f }

    // ---- #146: TextFit ----

    @Test
    fun `fitted text is never smaller than the floor - 146`() {
        val u = 10.8f
        val min = TextFit.MIN_UNITS * u
        // A long line in a narrow room: the old maths shrank it to room / wide (here about 4 px).
        val long = "Buying Full Flight costs real money. A grown-up can type the answer to go on:"
        for (room in listOf(40f, 120f, 300f, 900f)) {
            assertTrue("room $room", TextFit.size(3.6f * u, measure(long, 3.6f * u), room, min) >= min)
            val fit = TextFit.fit(long, 3.6f * u, room, min, measure)
            assertTrue("room $room: ${fit.size}", fit.size >= min)
        }
        // Small asks are raised to the floor too (the title's classic best was 2.1 units), rounded up to
        // the pixel font's next whole step (#31), so the text drawn is never under the floor.
        assertEquals(com.jaypetez.byrdman.draw.PixelFont.atLeast(min), TextFit.scaled(2.1f * u, 1f, u), 0.001f)
        assertTrue(com.jaypetez.byrdman.draw.PixelFont.scaleOf(TextFit.scaled(2.1f * u, 1f, u)) * com.jaypetez.byrdman.draw.PixelFont.EM >= min)
    }

    @Test
    fun `text that cannot fit at the floor wraps onto two lines then is cut and never overflows - 146`() {
        val u = 10f
        val min = TextFit.MIN_UNITS * u
        val line = "seed 12345  •  Meadow, Desert, Forest  •  par 1:23.45"
        val room = measure(line, com.jaypetez.byrdman.draw.PixelFont.atLeast(min)) * 0.7f
        val fit = TextFit.fit(line, 4f * u, room, min, measure)
        assertEquals(2, fit.lines)
        assertTrue(fit.size >= min)
        assertTrue(measure(fit.first, fit.size) <= room * 1.001f)
        assertTrue(measure(fit.second!!, fit.size) <= room * 1.001f)
        assertEquals(line, fit.first + " " + fit.second)
        // Far too narrow: each half is cut short with an ellipsis, still inside the room.
        val tiny = TextFit.fit(line, 4f * u, min * 3, min, measure)
        assertTrue(tiny.cut)
        assertTrue(measure(tiny.first, tiny.size) <= min * 3 * 1.001f)
        assertTrue(tiny.first.endsWith(TextFit.ELLIPSIS) || tiny.second!!.endsWith(TextFit.ELLIPSIS))
        // A line that fits is left alone.
        val short = TextFit.fit("BACK", 5f * u, 400f, min, measure)
        assertEquals(TextFit.Fit("BACK", null, 5f * u, shrunk = false, cut = false), short)
    }

    @Test
    fun `bigger text grows body lines not titles and never past the body cap - 146`() {
        val u = 10f
        val step = { s: Float -> com.jaypetez.byrdman.draw.PixelFont.scaleOf(s) }
        assertTrue(step(TextFit.scaled(3.5f * u, TextSize.LARGE.scale, u)) > step(TextFit.scaled(3.5f * u, 1f, u)))
        assertTrue(step(TextFit.scaled(3.5f * u, TextSize.LARGEST.scale, u)) > step(TextFit.scaled(3.5f * u, TextSize.LARGE.scale, u)))
        assertEquals("a title keeps its size", 9f * u, TextFit.scaled(9f * u, TextSize.LARGEST.scale, u), 0.01f)
        assertEquals("capped", step(TextFit.BODY_MAX_UNITS * u), step(TextFit.scaled(5.5f * u, TextSize.LARGEST.scale, u)))
        assertTrue(TextSize.NORMAL.scale < TextSize.LARGE.scale && TextSize.LARGE.scale < TextSize.LARGEST.scale)
    }

    /**
     * #31 review: text is drawn in whole pixel-font steps, and rounding after the 1.15x left LARGE drawing
     * body text at NORMAL's step (every size from 2.8 to 3.6 units at 720 px). LARGE is always at least one
     * step bigger than NORMAL, and LARGEST one step bigger than LARGE while the body cap leaves room.
     */
    @Test
    fun `each bigger TEXT SIZE draws body text at least one whole step bigger - 31`() {
        val step = { s: Float -> com.jaypetez.byrdman.draw.PixelFont.scaleOf(s) }
        val bad = ArrayList<String>()
        for (h in listOf(540, 720, 1080, 1440)) {
            val u = h / 100f
            val cap = step(TextFit.BODY_MAX_UNITS * u)
            for (tenths in 28..36) {
                val s = tenths / 10f * u
                val normal = step(TextFit.scaled(s, TextSize.NORMAL.scale, u))
                val large = step(TextFit.scaled(s, TextSize.LARGE.scale, u))
                val largest = step(TextFit.scaled(s, TextSize.LARGEST.scale, u))
                if (large <= normal) bad += "$h px, ${tenths / 10f} units: LARGE x$large, NORMAL x$normal"
                if (largest < minOf(normal + 2, cap)) bad += "$h px, ${tenths / 10f} units: LARGEST x$largest, NORMAL x$normal (cap x$cap)"
                if (largest > cap) bad += "$h px, ${tenths / 10f} units: LARGEST x$largest past the cap x$cap"
            }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    // ---- #146 / #208: settings ----

    @Test
    fun `text size saves and loads and a version 3 line migrates - 146`() {
        for (t in TextSize.entries) assertEquals(t, Settings.decode(Settings(textSize = t).encode()).textSize)
        assertEquals(4, Settings.VERSION)
        // A version 3 line (no text size): everything it had is kept, the size comes from the phone.
        val v3 = "v=3;music=1;musicVolume=60;sfx=1;sfxVolume=100;quietOnSilent=1;haptics=0;screenShake=1;reducedMotion=1;" +
            "gameSpeed=100;extraHearts=1;leftHanded=1;sensitivity=HIGH;tutorialDone=1;ghost=0;eventDecor=0"
        val old = Settings.decode(v3)
        assertEquals(
            Settings(musicVolume = 60, quietOnSilent = true, haptics = false, reducedMotion = true, extraHearts = 1, leftHanded = true,
                sensitivity = Sensitivity.HIGH, tutorialDone = true, ghost = false, eventDecor = false),
            old,
        )
        assertEquals(TextSize.NORMAL, old.textSize)
        assertEquals(TextSize.LARGE, Settings.decode(v3, phone = PhoneAccess(fontScale = 1.15f)).textSize)
        assertEquals(TextSize.LARGEST, Settings.decode(v3, phone = PhoneAccess(fontScale = 1.5f)).textSize)
        // A version 4 line keeps the player's choice whatever the phone says.
        assertEquals(TextSize.NORMAL, Settings.decode(Settings().encode(), phone = PhoneAccess(fontScale = 2f)).textSize)
    }

    @Test
    fun `a first launch starts with reduced motion on when the phone removes animations - 208`() {
        assertTrue(Settings.decode(null, phone = PhoneAccess(noAnimations = true)).reducedMotion)
        assertFalse(Settings.decode(null, phone = PhoneAccess(noAnimations = false)).reducedMotion)
        // A saved choice stands: the phone's setting is read at launch, not written over the save.
        assertFalse(Settings.decode(Settings(reducedMotion = false).encode(), phone = PhoneAccess(noAnimations = true)).reducedMotion)
    }

    @Test
    fun `the phone's remove animations reduces motion whatever the switch says and the row says why - 208`() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        m.press("settings")
        m.press("tab:feel")
        fun row() = m.buttons(1920f, 1080f).single { it.id == "set:reducedMotion" }.label
        assertFalse(m.motionReduced)
        assertEquals("REDUCED MOTION: OFF", row())
        m.phoneNoAnimations = { true }
        assertTrue(m.motionReduced)
        assertEquals(Menu.MOTION_BY_PHONE, row())
    }

    @Test
    fun `TEXT SIZE is a value row on the controls tab - 146`() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        m.press("settings")
        m.press("tab:controls")
        val b = m.buttons(1920f, 1080f).single { it.id == "set:textSize" }
        assertEquals("TEXT SIZE: NORMAL", b.label)
        assertTrue(b.stepper)
        m.press("set:textSize")
        assertEquals(TextSize.LARGE, m.settings.textSize)
        m.press("set:textSize")
        m.press("set:textSize")
        assertEquals("stops at the end", TextSize.LARGEST, m.settings.textSize)
        assertTrue("the row fits above the bottom", b.bottom <= 1080f)
    }

    // ---- #208: motion ----

    @Test
    fun `pickups do not bob and crumbling tiles do not shake with reduced motion - 208`() {
        val moving = (0 until 60).map { Bobbing.pickup(it, 3, reducedMotion = false) }
        assertTrue(moving.any { it != 0f })
        assertTrue((0 until 600).all { Bobbing.pickup(it, 3, reducedMotion = true) == 0f })
        assertTrue((0 until 60).any { Bobbing.crumble(it, crumbling = true, reducedMotion = false) != 0f })
        assertTrue((0 until 600).all { Bobbing.crumble(it, crumbling = true, reducedMotion = true) == 0f })
        assertTrue((0 until 60).all { Bobbing.crumble(it, crumbling = false, reducedMotion = false) == 0f })
        assertTrue("still cracks to show it is giving way", Bobbing.CRACKS.size >= 8 && Bobbing.CRACKS.all { it in 0f..1f })
    }

    @Test
    fun `motion is reduced by the switch or by the phone and the menu and the renderer share the rule - 208`() {
        assertFalse(Settings(reducedMotion = false).motionReduced(phoneNoAnimations = false))
        assertTrue(Settings(reducedMotion = true).motionReduced(phoneNoAnimations = false))
        assertTrue("the phone's Remove animations wins over the switch", Settings(reducedMotion = false).motionReduced(phoneNoAnimations = true))
        assertTrue(Settings(reducedMotion = true).motionReduced(phoneNoAnimations = true))
        // The menu's flag is the same rule (GameView.applySettings gives the renderer this one too).
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        for (phone in listOf(false, true)) {
            m.phoneNoAnimations = { phone }
            assertEquals(m.settings.motionReduced(phone), m.motionReduced)
        }
    }

    // ---- #146: menu text size, not in play ----

    @Test
    fun `TEXT SIZE grows the menus and the pause menu never an unpaused run's toasts and buttons - 146`() {
        val largest = TextSize.LARGEST.scale
        assertEquals("in play the HUD keeps its own size", 1f, TextFit.menuScale(Screen.Playing("1-1"), largest))
        assertEquals(1f, TextFit.menuScale(Screen.Playing(null), largest))
        assertEquals("the pause menu is a menu", largest, TextFit.menuScale(Screen.Playing("1-1", paused = true), largest))
        assertEquals(largest, TextFit.menuScale(Screen.Title, largest))
        assertEquals(TextSize.LARGE.scale, TextFit.menuScale(Screen.Settings("feel", Screen.Title), TextSize.LARGE.scale))
    }

    // ---- #145: cues ----

    @Test
    fun `selected greyed and plain buttons differ by their edge not only colour - 145`() {
        val plain = Cues.outline(enabled = true, selected = false)
        val selected = Cues.outline(enabled = true, selected = true)
        val greyed = Cues.outline(enabled = false, selected = false)
        assertTrue("a selected edge is thicker", selected.width > plain.width)
        assertTrue(greyed.dashed)
        assertFalse(plain.dashed || selected.dashed)
        assertNotEquals(plain, selected)
        assertNotEquals(plain, greyed)
        assertNotEquals(Cues.priceIcon(true), Cues.priceIcon(false))
    }

    // ---- #147: contrast ----

    @Test
    fun `white on a greyed button reads at 4_5 to 1 over any menu sky - 147`() {
        val white = 0xFFFFFF
        // Opaque, so no sky shows through: the fill is the same over every sky, and that one colour reads.
        assertEquals("the greyed fill is opaque", 0xFF, Cues.DISABLED_FILL ushr 24)
        val fill = Cues.DISABLED_FILL and 0xFFFFFF
        assertTrue("${Cues.contrast(white, fill)}", Cues.contrast(white, fill) >= 4.5)
        // The old see-through grey failed (2.7:1 over the plain sky).
        val old = Cues.over(0x96786E78.toInt(), 0xBFE6F0) and 0xFFFFFF
        assertTrue(Cues.contrast(white, old) < 4.5)
        assertEquals(21.0, Cues.contrast(0xFFFFFF, 0x000000), 0.01)
    }

    // ---- #147: touch targets ----

    /** The smallest supported screen: 854 x 480 at hdpi. */
    private val w = 854f
    private val h = 480f
    private val density = 1.5f

    private fun screens(touchPx: Float = TouchTargets.MIN_DP * density): List<Pair<String, Menu>> {
        val out = ArrayList<Pair<String, Menu>>()
        fun menu(cleared: Int, vararg ids: String): Menu {
            val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
            for (s in Content.default.stages.filter { Progress.worldOf(it.id) <= cleared }) m.progress.record(StageResult(s.id, 100, 0, 3, 3, 0, 0, 0))
            m.minTouchPx = touchPx
            for (id in ids) m.press(id)
            return m
        }
        out += "title new" to menu(0)
        out += "title" to menu(3)
        for (t in Menu.TABS) out += "settings $t" to menu(1, "settings", "tab:$t")
        out += "map" to menu(2, "play")
        out += "shop" to menu(3, "shop")
        out += "goals" to menu(3, "goals")
        out += "licences" to menu(1, "settings", "tab:about", "set:licences")
        return out
    }

    @Test
    fun `every enabled button takes taps over at least 48 dp each way on the smallest screen - 147`() {
        val min = TouchTargets.MIN_DP * density
        val reach = min / 2 - 1f
        var checked = 0
        for ((name, m) in screens()) {
            val all = m.buttons(w, h)
            for (b in all.filter { it.enabled && !it.info }) {
                val cx = (b.left + b.right) / 2
                val cy = (b.top + b.bottom) / 2
                for ((x, y) in listOf(cx - reach to cy, cx + reach to cy, cx to cy - reach, cx to cy + reach)) {
                    // A point on another button belongs to that one.
                    if (all.any { it !== b && (x to y) in it }) continue
                    // Nor may a point be nearer another button (the gap between two small ones is shared).
                    if (all.any { it !== b && it.enabled && !it.info && TouchTargets.distance2(it, x, y) < TouchTargets.distance2(b, x, y) }) continue
                    val copy = screens().first { it.first == name }.second
                    val got = copy.tap(x, y, w, h)
                    assertTrue("$name: ${b.id} at ($x, $y) gave $got", got == b.id || got == b.id + Menu.STEP_DOWN)
                    checked++
                }
            }
        }
        assertTrue("checked $checked", checked > 50)
    }

    @Test
    fun `a tap on a button itself always goes to that button never a neighbour's grown target - 147`() {
        for ((name, m) in screens()) {
            for (b in m.buttons(w, h).filter { it.enabled && !it.info }) {
                assertEquals(name, b, TouchTargets.nearest(listOf(b), (b.left + b.right) / 2, (b.top + b.bottom) / 2, 72f))
                assertEquals(b, TouchTargets.target(b, 0f))
            }
        }
    }

    @Test
    fun `a tap on a greyed button inside a neighbour's grown target says how to open it never presses the neighbour - 147`() {
        // At hdpi no 48 dp target reaches a greyed button on these screens, so the targets here are
        // grown to 48 dp at xxxhdpi (192 px) on the same small layout: then they do, and the rule must hold.
        val touchPx = TouchTargets.MIN_DP * 4f
        var checked = 0
        for ((name, m) in screens(touchPx)) {
            val all = m.buttons(w, h)
            for (g in all.filter { !it.enabled && !it.info && m.lockedHint(it.id) != null }) {
                // Points across the greyed button that an enabled neighbour's grown target also covers.
                for (i in 1..9) for (j in 1..9) {
                    val x = g.left + (g.right - g.left) * i / 10
                    val y = g.top + (g.bottom - g.top) * j / 10
                    if (all.any { it.enabled && (x to y) in it }) continue
                    val neighbour = TouchTargets.nearest(all, x, y, touchPx) ?: continue
                    val copy = screens(touchPx).first { it.first == name }.second
                    assertEquals("$name: ${g.id} at ($x, $y) went to ${neighbour.id}", Menu.HINT + g.id, copy.tap(x, y, w, h))
                    checked++
                }
            }
        }
        assertTrue("greyed points inside a neighbour's target: $checked", checked > 0)
    }
}
