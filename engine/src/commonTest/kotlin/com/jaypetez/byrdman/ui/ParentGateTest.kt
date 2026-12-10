package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlin.random.Random

/** The keypad grown-up check (#109). */
class ParentGateTest {
    private val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 2960f to 1440f)

    /** A menu without Full Flight, where a locked card ([ask]) opens the grown-up check (#32). */
    private fun onPaywall(): Menu {
        val m = Menu(Content.default, Progress())
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        return m
    }

    /** Taps the locked 3-2 card, which asks a grown-up (from the paywall a right answer opened: back first). */
    private fun Menu.ask() {
        if (screen is Screen.Paywall) press("back")
        press("stage:3-2")
        assertTrue(screen is Screen.ParentGate)
    }

    /** The check was passed: the Full Flight panel is open (then left, ready for the next [ask]). */
    private fun Menu.passed(): Boolean = (screen is Screen.Paywall).also { if (it) press("back") }

    @Test
    fun `questions are two-digit sums or times tables every answer two digits`() {
        val r = Random(7)
        val seen = HashSet<ParentGate.Question>()
        repeat(5000) {
            val q = ParentGate.next(r)
            seen += q
            assertTrue(q.toString(), q.answer in 10..99)
            if (q.times) {
                assertTrue(q.a in 4..9 && q.b in 4..9)
                assertEquals("What is ${q.a} × ${q.b}?", q.text)
            } else {
                assertTrue(q.a in 11..59 && q.b in 11..39)
                assertEquals("What is ${q.a} + ${q.b}?", q.text)
            }
        }
        assertTrue("both kinds", seen.any { it.times } && seen.any { !it.times })
        assertTrue("a big set, not a short fixed list: ${seen.size}", seen.size > 500)
    }

    @Test
    fun `a retry never gets the question just missed`() {
        val r = Random(3)
        var last = ParentGate.next(r)
        repeat(2000) {
            val q = ParentGate.next(r, last)
            assertNotEquals(last, q)
            last = q
        }
        // And through the menu: each try after an answer asks a new question.
        val m = onPaywall()
        var before: ParentGate.Question? = null
        repeat(50) {
            m.ask()
            val q = (m.screen as Screen.ParentGate).question
            assertNotEquals(before, q)
            before = q
            // A wrong answer (one digit: every answer has two) uses the question up.
            m.press(ParentGate.id("1"))
            m.press(ParentGate.id(ParentGate.OK))
            m.tick(ParentGate.WAIT_TICKS)
        }
    }

    @Test
    fun `back then reopening asks the same question until it is answered so a child can't reroll for an easy one - issue 263`() {
        val m = onPaywall()
        m.gateRandom = Random(11)
        m.ask()
        val q = (m.screen as Screen.ParentGate).question
        repeat(20) {
            m.press("back")
            assertTrue(m.screen is Screen.WorldMap)
            m.ask()
            assertEquals("BACK doesn't draw a new question", q, (m.screen as Screen.ParentGate).question)
        }
        // Going to the background and back doesn't either.
        m.cancelConfirms()
        m.ask()
        assertEquals(q, (m.screen as Screen.ParentGate).question)
        assertEquals("BACK is not a miss", 0, m.gateMisses)
        // A wrong answer uses it up: the next try is a new question.
        m.press(ParentGate.id("1"))
        m.press(ParentGate.id(ParentGate.OK))
        assertEquals(1, m.gateMisses)
        m.ask()
        val r = (m.screen as Screen.ParentGate).question
        assertNotEquals(q, r)
        // A right answer uses it up too.
        for (ch in r.answer.toString()) m.press(ParentGate.id(ch.toString()))
        m.press(ParentGate.id(ParentGate.OK))
        assertTrue(m.passed())
        m.ask()
        assertNotEquals(r, (m.screen as Screen.ParentGate).question)
    }

    @Test
    fun `a killed and reopened app asks the open question again and any answer forgets it - issue 263 review`() {
        // The activity's gatePrefs, as a string (MainActivity keeps ParentGate.encode under "question").
        var kept: String? = null
        fun launch(): Menu = onPaywall().also { m ->
            m.gateRandom = Random(11)
            m.restoreGateQuestion(ParentGate.decode(kept))
            m.onGateQuestion = { q -> kept = q?.let(ParentGate::encode) }
        }
        val first = launch()
        first.ask()
        val q = (first.screen as Screen.ParentGate).question
        assertEquals("kept as soon as it is asked", ParentGate.encode(q), kept)
        // The app is killed on the check; a new process draws from a fresh random.
        repeat(5) {
            val again = launch()
            again.gateRandom = Random(1000L + it)
            again.ask()
            assertEquals("a reopened app asks the same question", q, (again.screen as Screen.ParentGate).question)
        }
        // A wrong answer forgets it: the next launch draws a new one.
        val wrong = launch()
        wrong.ask()
        wrong.press(ParentGate.id("1"))
        wrong.press(ParentGate.id(ParentGate.OK))
        assertEquals(null, kept)
        val next = launch()
        val fresh = ParentGate.next(Random(99))
        next.gateRandom = Random(99)
        next.ask()
        val r = (next.screen as Screen.ParentGate).question
        assertEquals("nothing kept: a newly drawn question", fresh, r)
        assertEquals(ParentGate.encode(r), kept)
        // A right answer forgets it too.
        for (ch in r.answer.toString()) next.press(ParentGate.id(ch.toString()))
        next.press(ParentGate.id(ParentGate.OK))
        assertTrue(next.passed())
        assertEquals(null, kept)
        // Only a question the check could ask comes back from the file.
        assertEquals(q, ParentGate.decode(ParentGate.encode(q)))
        for (bad in listOf("1,1,+", "2,3,x", "12,40,+", "12,12,-", "12,12", "a,b,x", "")) assertEquals(bad, null, ParentGate.decode(bad))
    }

    @Test
    fun `the keypad types up to three digits DEL rubs one out and OK needs an entry`() {
        assertEquals("4", ParentGate.type("", "4"))
        assertEquals("42", ParentGate.type("4", "2"))
        assertEquals("421", ParentGate.type("42", "1"))
        assertEquals("421", ParentGate.type("421", "9"))
        assertEquals("42", ParentGate.type("421", ParentGate.DEL))
        assertEquals("", ParentGate.type("", ParentGate.DEL))
        assertEquals("7", ParentGate.type("0", "7"))
        val m = onPaywall()
        m.ask()
        val (w, h) = 1920f to 1080f
        val ok = m.buttons(w, h).single { it.id == ParentGate.id(ParentGate.OK) }
        assertFalse("nothing typed: OK is greyed", ok.enabled)
        m.press(ParentGate.id(ParentGate.OK))
        assertTrue("and a press does nothing", m.screen is Screen.ParentGate)
        m.press(ParentGate.id("4"))
        assertEquals("4", (m.screen as Screen.ParentGate).entry)
        assertTrue(m.buttons(w, h).single { it.id == ParentGate.id(ParentGate.OK) }.enabled)
    }

    @Test
    fun `random taps on the keypad almost never pass - about 1 in 100`() {
        // A child mashing: 2 to 3 random keys then OK, on fresh questions, many times.
        val keys = listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", ParentGate.DEL)
        val r = Random(11)
        var passed = 0
        val tries = 20_000
        repeat(tries) {
            val q = ParentGate.next(r)
            var entry = ""
            repeat(r.nextInt(2, 4)) { entry = ParentGate.type(entry, keys[r.nextInt(keys.size)]) }
            if (ParentGate.right(q, entry)) passed++
        }
        assertTrue("passed $passed of $tries", passed < tries / 50)
    }

    @Test
    fun `the keys are the same size in two rows and fit every screen without overlapping`() {
        for ((w, h) in sizes) {
            val m = onPaywall()
            m.ask()
            val all = m.buttons(w, h)
            val keys = all.filter { it.id.startsWith("gate:") }
            assertEquals(12, keys.size)
            assertEquals((0..9).map { "gate:$it" }.toSet() + setOf("gate:del", "gate:ok"), keys.map { it.id }.toSet())
            for (b in keys) {
                assertEquals(keys[0].right - keys[0].left, b.right - b.left, 0.01f)
                assertEquals(keys[0].bottom - keys[0].top, b.bottom - b.top, 0.01f)
            }
            for (b in all) assertTrue("${b.id} on screen at ${w}x$h", b.left >= 0 && b.right <= w && b.top >= 0 && b.bottom <= h)
            for (i in all.indices) for (j in i + 1 until all.size) {
                val a = all[i]
                val o = all[j]
                assertFalse("${a.id} overlaps ${o.id}", a.left < o.right && o.left < a.right && a.top < o.bottom && o.top < a.bottom)
            }
        }
    }

    @Test
    fun `three misses in a row make the keypad wait then it wakes with the misses forgotten`() {
        val m = onPaywall()
        val (w, h) = 1920f to 1080f
        repeat(ParentGate.MISSES_BEFORE_WAIT) {
            assertFalse(m.gateWaiting)
            m.ask()
            m.answerGate(right = false)
            assertEquals("said in a toast where the check was opened (#32)", Menu.GATE_WRONG, m.progress.goals.toast)
        }
        assertTrue(m.gateWaiting)
        m.ask()
        assertTrue("the check still opens (back is the way out)", m.screen is Screen.ParentGate)
        assertTrue("every key is greyed", m.buttons(w, h).filter { it.id.startsWith("gate:") }.none { it.enabled })
        // Even the right answer, pressed straight in, does nothing while it waits.
        val q = (m.screen as Screen.ParentGate).question
        for (ch in q.answer.toString()) m.press(ParentGate.id(ch.toString()))
        m.press(ParentGate.id(ParentGate.OK))
        assertTrue(m.screen is Screen.ParentGate)
        assertFalse(m.passed())
        m.tick(ParentGate.WAIT_TICKS - 1)
        assertTrue(m.gateWaiting)
        m.tick(1)
        assertFalse(m.gateWaiting)
        assertEquals(0, m.gateMisses)
        m.answerGate()
        assertTrue(m.passed())
    }

    @Test
    fun `the erase check waits after misses too - counted with buying's - and a right answer then erases nothing - review PR issue 243`() {
        val p = Progress(mapOf("1-1" to 3))
        val m = Menu(Content.default, p)
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        // Two misses before Full Flight, one erasing: three in a row.
        repeat(2) {
            m.ask()
            m.answerGate(right = false)
        }
        m.press("back")
        m.press("settings")
        m.press("tab:data")
        m.press("set:reset")
        m.answerGate(right = false)
        assertTrue(m.gateWaiting)
        m.press("set:reset")
        val (w, h) = 1920f to 1080f
        assertTrue("every key is greyed", m.buttons(w, h).filter { it.id.startsWith("gate:") }.none { it.enabled })
        val q = (m.screen as Screen.ParentGate).question
        for (ch in q.answer.toString()) m.press(ParentGate.id(ch.toString()))
        m.press(ParentGate.id(ParentGate.OK))
        assertFalse(m.takeErased())
        assertEquals("nothing erased while it waits", 3, p.starsFor("1-1"))
        m.tick(ParentGate.WAIT_TICKS)
        m.answerGate()
        assertTrue(m.takeErased())
        assertEquals(0, p.totalStars())
    }

    @Test
    fun `the right answer forgets earlier misses`() {
        val m = onPaywall()
        repeat(ParentGate.MISSES_BEFORE_WAIT - 1) {
            m.ask()
            m.answerGate(right = false)
        }
        m.ask()
        m.answerGate()
        assertTrue(m.passed())
        assertEquals(0, m.gateMisses)
        m.ask()
        m.answerGate(right = false)
        assertFalse("one miss after a pass doesn't wait", m.gateWaiting)
    }

    @Test
    fun `going to the background closes the check onto where it came from`() {
        val m = onPaywall()
        m.ask()
        val from = (m.screen as Screen.ParentGate).back
        m.press(ParentGate.id("4"))
        m.cancelConfirms()
        assertEquals(from, m.screen)
        assertFalse(m.passed())
    }

    @Test
    fun `the check's own words never name a product a price or buying - issue 32`() {
        for (f in ParentGate.For.entries) {
            val why = ParentGate.why(f)
            for (word in listOf("full flight", "supporter", "buy", "price", "$", "real money", "pack")) {
                assertFalse("$f says '$word': $why", why.lowercase().contains(word))
            }
            assertTrue("$f says a grown-up can answer", why.contains("grown-up"))
        }
    }

    @Test
    fun `the harder question set is three-digit sums or sums in words - ready for iOS review and unused by default - issue 32`() {
        assertEquals("the iOS fallback is off until App Review asks", ParentGate.Questions.STANDARD, ParentGate.IOS_QUESTIONS)
        assertEquals("every menu asks the standard set", ParentGate.Questions.STANDARD, Menu(Content.default, Progress()).gateQuestions)
        val r = Random(5)
        val seen = HashSet<ParentGate.Question>()
        repeat(5000) {
            val q = ParentGate.next(r, set = ParentGate.Questions.HARD)
            seen += q
            assertFalse("no times tables", q.times)
            assertTrue("$q fits the keypad", q.answer.toString().length <= ParentGate.MAX_DIGITS)
            if (q.words) {
                assertTrue(q.a in 21..99 && q.b in 21..99)
                assertEquals("What is ${ParentGate.inWords(q.a)} plus ${ParentGate.inWords(q.b)}?", q.text)
                assertFalse("no digits in a sum in words: ${q.text}", q.text.any { it.isDigit() })
            } else {
                assertTrue(q.a in 101..599 && q.b in 101..399)
                assertTrue("three-digit answers", q.answer in 202..998)
            }
            // Kept and read back (#263), like a standard question.
            assertEquals(q, ParentGate.decode(ParentGate.encode(q)))
        }
        assertTrue("both kinds", seen.any { it.words } && seen.any { !it.words })
        assertEquals("forty-seven", ParentGate.inWords(47))
        assertEquals("ninety", ParentGate.inWords(90))
        assertEquals("twenty-one", ParentGate.inWords(21))
        // Random taps pass far less often than the standard set's 1 in 100.
        val keys = listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9")
        var passed = 0
        repeat(20_000) {
            val q = ParentGate.next(r, set = ParentGate.Questions.HARD)
            var entry = ""
            repeat(r.nextInt(2, 4)) { entry = ParentGate.type(entry, keys[r.nextInt(keys.size)]) }
            if (ParentGate.right(q, entry)) passed++
        }
        assertTrue("passed $passed of 20000", passed < 20_000 / 200)
        // Picked on a menu (the iOS shell's switch), the check asks it.
        val m = onPaywall()
        m.gateQuestions = ParentGate.Questions.HARD
        m.gateRandom = Random(2)
        repeat(20) {
            m.ask()
            val q = (m.screen as Screen.ParentGate).question
            assertTrue("$q is from the hard set", q.words || q.a >= 101)
            m.answerGate(right = it % 2 == 0)
            m.tick(ParentGate.WAIT_TICKS)
        }
    }

    @Test
    fun `RESTORE PURCHASE asks the store only once the check is passed - issue 32`() {
        val m = onPaywall()
        m.press("settings")
        m.press("tab:data")
        val settings = m.screen
        m.press("set:restore")
        assertEquals(ParentGate.For.RESTORE, (m.screen as Screen.ParentGate).gateFor)
        m.press("back")
        assertEquals(settings, m.screen)
        assertFalse("BACK asks nothing", m.takeRestoreRequest())
        m.press("set:restore")
        m.answerGate(right = false)
        assertFalse("a wrong answer asks nothing", m.takeRestoreRequest())
        assertEquals(Menu.NOT_CHECKED, m.buttons(1920f, 1080f).single { it.id == "set:restore" }.label)
        m.press("set:restore")
        m.answerGate()
        assertEquals(settings, m.screen)
        assertTrue("the right answer asks the store", m.takeRestoreRequest())
        assertFalse("once", m.takeRestoreRequest())
        // From a paused run's Settings it is still the run on hold (a restore is not a purchase screen).
        val run = onPaywall()
        run.press("stage:1-1")
        run.press("pause")
        run.press("settings")
        run.press("tab:data")
        run.press("set:restore")
        assertTrue(run.inRun(run.screen))
    }
}
