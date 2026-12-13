package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.ResumePoint
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * Launch batch 18: the stage run on hold in the save (#246, save version 15), what a resumed clear
 * records, the Iron and resumed start-card lines and the target time on the stage card (#153).
 */
class ResumeAndCardsTest {
    private val point = ResumePoint("1-2", 1, 120, 14, 1, 0, 0, 2, taken = listOf(3, 4, 9), defeated = listOf(7))

    private fun clear(id: String, stars: Int) = StageResult(
        id, 100, 0, if (stars >= 2) 3 else 0, 3, if (stars == 3) 0 else 1, 0, 0,
    )

    // ------------------------------------------------------------------ the save (version 15)

    @Test
    fun `the run on hold is saved in the progress line and read back`() {
        val p = Progress().also { it.record(clear("1-1", 1)); it.resume = point }
        val line = p.encode()
        assertTrue(line, line.startsWith("v=${Progress.VERSION};"))
        assertTrue(line, ";run=${point.encode()}" in line)
        assertEquals(point, Progress.decode(line).resume)
        // None kept: no key at all.
        assertFalse(";run=" in Progress().encode())
        assertNull(Progress.decode(Progress().encode()).resume)
    }

    @Test
    fun `migration - a version 14 save reads the same and has no run on hold and a run key in it is junk`() {
        assertEquals(15, Progress.RESUME_VERSION)
        assertTrue(Progress.VERSION >= Progress.RESUME_VERSION)
        val v14 = Progress().also { it.record(clear("1-1", 3)); it.record(clear("1-2", 2)); it.goals.payDaily(40) }.encode()
            .replaceFirst("v=${Progress.VERSION};", "v=14;")
        val p = Progress.decode(v14)
        assertNull(p.resume)
        assertEquals(3, p.starsFor("1-1"))
        assertEquals(2, p.starsFor("1-2"))
        assertEquals("only the version changes", v14.replaceFirst("v=14;", "v=${Progress.VERSION};"), p.encode())
        // A `run=` key in a save from before version 15 (an edited save) is dropped, not played on.
        assertNull(Progress.decode("$v14;run=${point.encode()}").resume)
        // And in version 15 it is read.
        assertEquals(point, Progress.decode(v14.replaceFirst("v=14;", "v=15;") + ";run=${point.encode()}").resume)
    }

    @Test
    fun `migration - a version 15 run on hold reads with how far it got unknown and version 16 keeps it - issue 283`() {
        assertEquals(16, Progress.RESUME_REACHED_VERSION)
        assertTrue(Progress.VERSION >= Progress.RESUME_REACHED_VERSION)
        val far = point.copy(reached = 3104)
        val v16 = Progress().also { it.record(clear("1-1", 2)); it.resume = far }.encode()
        assertTrue(v16, v16.startsWith("v=16;") || Progress.VERSION > 16)
        assertEquals(far, Progress.decode(v16).resume)
        // What version 15 wrote: the run without the last field. It reads, with 0 (unknown) for how far.
        val v15 = v16.replaceFirst("v=${Progress.VERSION};", "v=15;").replace(far.encode(), far.encode().substringBeforeLast(','))
        val p = Progress.decode(v15)
        assertEquals(far.copy(reached = 0), p.resume)
        assertEquals(2, p.starsFor("1-1"))
        // A field version 15 never wrote (an edited save) is junk: unknown.
        assertEquals(far.copy(reached = 0), Progress.decode(v16.replaceFirst("v=${Progress.VERSION};", "v=15;")).resume)
        // Saved again, it is a version 16 line with the field.
        assertEquals(v16.replace(far.encode(), far.copy(reached = 0).encode()), p.encode())
    }

    @Test
    fun `a damaged run on hold is dropped and the rest of the save is kept`() {
        val line = Progress().also { it.record(clear("1-1", 2)); it.resume = point }.encode().replace(point.encode(), "1-2,zz")
        val p = Progress.decode(line)
        assertNull(p.resume)
        assertEquals(2, p.starsFor("1-1"))
    }

    @Test
    fun `reset progress forgets the run on hold`() {
        val p = Progress().also { it.resume = point }
        p.clear()
        assertNull(p.resume)
    }

    // ------------------------------------------------------------------ what a resumed clear records

    @Test
    fun `a resumed clear records its stars but no time star and no Iron badge`() {
        val p = Progress().also { it.record(clear("1-1", 3)) }
        val fast = StageResult("1-1", 1, 10, 3, 3, 0, 0, 0, targetTicks = 5000, resumed = true)
        assertEquals(3, fast.stars)
        p.record(fast)
        assertFalse("no time star", p.hasTimeStar("1-1"))
        p.record(fast.copy(iron = true))
        assertFalse("no Iron badge", p.hasIron("1-1"))
        // The same runs, not resumed, earn both: only the resume holds them back.
        p.record(fast.copy(resumed = false))
        p.record(fast.copy(iron = true, resumed = false))
        assertTrue(p.hasTimeStar("1-1") && p.hasIron("1-1"))
    }

    @Test
    fun `a resumed run of a real stage saves no ghost`() {
        val g = Game.stage("1-1").also { it.step(com.jaypetez.byrdman.core.Input.JUMP) }
        val r = Game.resume(g.resumePoint()!!)!!
        assertNull(GhostStore.keyFor(r, LocalDate(2026, 12, 3)))
        assertNotNull(GhostStore.keyFor(g, LocalDate(2026, 12, 3)))
    }

    // ------------------------------------------------------------------ which run is kept

    @Test
    fun `only a stage run on hold is kept - not a demo a void run or the tutorial's first run`() {
        val g = Game.stage("1-1").also { it.step(com.jaypetez.byrdman.core.Input.JUMP) }
        val kept = ResumeRules.keep(g, inRun = true, demo = false, void = false, tutorialFirstRun = false)
        assertEquals(g.resumePoint(), kept)
        assertNotNull(kept)
        assertNull("not on hold in a run", ResumeRules.keep(g, inRun = false, demo = false, void = false, tutorialFirstRun = false))
        assertNull("a demo run", ResumeRules.keep(g, inRun = true, demo = true, void = false, tutorialFirstRun = false))
        assertNull("a void run", ResumeRules.keep(g, inRun = true, demo = false, void = true, tutorialFirstRun = false))
        assertNull("the tutorial's first run", ResumeRules.keep(g, inRun = true, demo = false, void = false, tutorialFirstRun = true))
        // A run that can't be kept (not started) clears what was kept.
        assertNull(ResumeRules.keep(Game.stage("1-1"), inRun = true, demo = false, void = false, tutorialFirstRun = false))
    }

    @Test
    fun `the tutorial's first run is the coached tutorial stage before the tutorial is done`() {
        assertTrue(ResumeRules.tutorialFirstRun(Tutorial.STAGE, coaching = true, tutorialDone = false))
        assertFalse("done", ResumeRules.tutorialFirstRun(Tutorial.STAGE, coaching = true, tutorialDone = true))
        assertFalse("replayed, not coached", ResumeRules.tutorialFirstRun(Tutorial.STAGE, coaching = false, tutorialDone = false))
        assertFalse("another stage", ResumeRules.tutorialFirstRun("1-1", coaching = true, tutorialDone = false))
    }

    @Test
    fun `a resumed clear says it earns no time star only where the time line shows`() {
        val r = StageResult("1-1", 1800, 10, 3, 3, 0, 0, 0, targetTicks = 2400)
        assertEquals("Time 0:30 (target 0:40)", ResumeRules.timeNote(r, timeStarOpen = true))
        assertEquals(Words.RESUMED_RESULT, ResumeRules.timeNote(r.copy(resumed = true), timeStarOpen = true))
        // The time star isn't open yet (under 3 stars), or the stage has no target: no time line, and no note.
        assertNull(ResumeRules.timeNote(r.copy(resumed = true), timeStarOpen = false))
        assertNull(ResumeRules.timeNote(r, timeStarOpen = false))
        assertNull(ResumeRules.timeNote(r.copy(resumed = true, targetTicks = 0), timeStarOpen = true))
    }

    // ------------------------------------------------------------------ the menus

    @Test
    fun `a kept run comes back on its stage's pause menu only when the stage can be played`() {
        val p = Progress().also { it.record(clear("1-1", 1)) }
        val m = Menu(Content.default, p)
        assertTrue(m.resumeHeldRun("1-2"))
        assertEquals(Screen.Playing("1-2", paused = true), m.screen)
        // Locked (1-3 needs 1-2 finished), or no such stage: the title stays.
        val m2 = Menu(Content.default, p)
        assertFalse(m2.resumeHeldRun("1-3"))
        assertFalse(m2.resumeHeldRun("99-1"))
        assertEquals(Screen.Title, m2.screen)
        // A world behind Full Flight once it has lapsed.
        val all = Progress().also { pr -> Content.default.stages.forEach { pr.record(clear(it.id, 1)) } }
        val m3 = Menu(Content.default, all).also { it.setFullFlight(false) }
        assertFalse(m3.resumeHeldRun("3-2"))
        // World 3's first stage is the free taste (#277): it comes back.
        assertTrue(m3.resumeHeldRun("3-1"))
    }

    // ------------------------------------------------------------------ the start card's line

    private val measure: (String) -> Float = { it.length * 0.62f }

    @Test
    fun `the start card's note sits first in the panel above the rows and fits on every screen`() {
        val screens = listOf(1920f to 1080f, 2400f to 1080f, 1280f to 720f, 800f to 480f, 1024f to 768f, 640f to 480f, 2560f to 1600f)
        for (note in listOf(Words.IRON_START, Words.RESUMED_START)) for ((w, h) in screens) {
            val r = ReadyLayout.layout(w, h, false, measure, note = note)
            val what = "$note on ${w.toInt()}x${h.toInt()}"
            assertEquals(note, r.note)
            assertTrue("$what: on screen", r.panel.bottom <= h && r.panel.right <= w)
            assertTrue("$what: inside the panel", r.noteBaseline - r.footerSize * 0.74f > r.panel.top && r.noteBaseline < r.rows.first().icon.top)
            assertTrue("$what: fits across", measure(note) * r.footerSize < r.panel.right - r.panel.left)
            assertTrue("$what: the footer is still last", r.footerBaseline > r.rows.last().icon.bottom)
        }
        assertNull(ReadyLayout.layout(1920f, 1080f, false, measure).note)
    }

    // ------------------------------------------------------------------ the target time on the card

    @Test
    fun `the target time sits on the stage card between its badges and above its name on every card size`() {
        // 479: a safe area's height that puts the card's top between pixels (#76 review).
        for (h in listOf(479f, 480f, 720f, 1080f, 1600f)) for (size in listOf(14f, 17f, 20f)) for (nudge in listOf(0f, 0.3f, 0.5f, 0.7f)) {
            val u = h / 100f
            val top = 40 * u + nudge
            val card = Button("stage:1-1", 100f, top, 100f + size * u, top + size * u)
            val t = FloatArray(4).also { StageCard.target(card, u, it) }
            val right = t[StageCard.RIGHT]
            val baseline = t[StageCard.BASELINE]
            val room = t[StageCard.ROOM]
            val textSize = t[StageCard.SIZE]
            val clockLeft = card.right - (StageCard.BADGE_INSET + StageCard.BADGE_R) * u
            val ironRight = card.left + (StageCard.BADGE_INSET + StageCard.BADGE_R) * u
            assertTrue("beside the clock badge, left of it", right < clockLeft && right > clockLeft - u)
            assertTrue("clear of the Iron badge", right - room >= ironRight)
            assertTrue("on the card", baseline - textSize * 0.74f >= card.top && baseline < card.bottom)
            // The stage's name is drawn at 7.4 (feathers) or 9 units down, 4.4 or 5 units tall.
            val floorCaps = (com.jaypetez.byrdman.draw.PixelFont.CAP * com.jaypetez.byrdman.draw.PixelFont.scaleOf(com.jaypetez.byrdman.draw.PixelFont.atLeast(TextFit.MIN_UNITS * u))).toFloat()
            if (floorCaps <= StageCard.TARGET_BASELINE * u) {
                assertTrue("above the stage's name, with a gap", baseline + 0.5f * u <= card.top + (7.4f - 4.4f * 0.74f) * u)
                for (feathers in listOf(false, true)) assertEquals(card.top + (if (feathers) 7.4f else 9f) * u, StageCard.nameBaseline(card, u, feathers))
            } else {
                // #76: at 854 x 480 the floor's capitals are taller than the room above the name. As drawn (each
                // baseline on a whole pixel), the time's capitals stay on the card and end at least a font pixel
                // above the name's, with the feather row and without, whatever the card's top.
                val pixel = com.jaypetez.byrdman.draw.PixelFont.scaleOf(com.jaypetez.byrdman.draw.PixelFont.atLeast(TextFit.MIN_UNITS * u))
                fun whole(y: Float) = kotlin.math.floor(y + 0.5f)
                assertTrue("on the card at the floor ($h, top ${card.top})", whole(baseline) - floorCaps >= card.top)
                for (feathers in listOf(false, true)) {
                    val nameSize = (if (feathers) 4.4f else 5f) * u
                    val nameTop = whole(StageCard.nameBaseline(card, u, feathers)) - com.jaypetez.byrdman.draw.PixelFont.CAP * com.jaypetez.byrdman.draw.PixelFont.scaleOf(nameSize)
                    assertTrue("a font pixel above the name ($h, top ${card.top}, feathers $feathers)", whole(baseline) + pixel <= nameTop)
                    if (size >= 20f) assertTrue("the name stays above the stars", StageCard.nameBaseline(card, u, feathers) <= card.bottom - 7 * u)
                }
            }
            assertTrue("room for a time like 1:16 on a full-size card", size < 20f || measure("1:16") * textSize <= room)
        }
    }
}
