package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.art.EventDecor
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertSame
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.testing.format
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/** Seasonal events (batch 34): dates, clock rules, missions, hats, the save and the decorations switch. */
class EventsTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate(y, m, day)
    private fun key(e: SeasonEvent, y: Int) = EventKey(e, y)

    @Test
    fun `each event is on from its first day to its last inclusive and off either side`() {
        val cases = listOf(
            Triple(SeasonEvent.HALLOWEEN, d(2026, 10, 15), d(2026, 11, 2)),
            Triple(SeasonEvent.SPRING, d(2027, 3, 20), d(2027, 4, 10)),
            Triple(SeasonEvent.SUMMER, d(2027, 6, 21), d(2027, 7, 15)),
            Triple(SeasonEvent.WINTER, d(2026, 12, 15), d(2027, 1, 5)),
        )
        for ((e, first, last) in cases) {
            val k = key(e, first.year)
            assertEquals("$e first day", k, Events.at(first))
            assertEquals("$e last day", k, Events.at(last))
            assertNull("$e the day before", Events.at(first.plusDays(-1)))
            assertNull("$e the day after", Events.at(last.plusDays(1)))
            assertEquals(first, k.start)
            assertEquals(last, k.end)
        }
    }

    @Test
    fun `winter wraps over New Year and belongs to the year it started`() {
        assertEquals(key(SeasonEvent.WINTER, 2026), Events.at(d(2026, 12, 31)))
        assertEquals(key(SeasonEvent.WINTER, 2026), Events.at(d(2027, 1, 1)))
        assertEquals(key(SeasonEvent.WINTER, 2026), Events.at(d(2027, 1, 5)))
        assertNull(Events.at(d(2027, 1, 6)))
        assertEquals(key(SeasonEvent.WINTER, 2027), Events.at(d(2027, 12, 15)))
        // Every day of a year is in at most one event, and the days add up.
        val days = (0 until 365).map { d(2027, 1, 1).plusDays(it.toLong()) }.mapNotNull { Events.at(it) }
        assertEquals("the first four, then #154's four", 19 + 22 + 25 + 5 + 17 + 21 + 21 + 21 + 14, days.size)
        assertNull("a leap day is in no event", Events.at(d(2028, 2, 29)))
    }

    @Test
    fun `no event from before the game existed ever runs so the date can't be set back for old years`() {
        assertNull("winter 2025 started before the game", Events.at(d(2026, 1, 3)))
        assertNull(Events.at(d(2025, 10, 20)))
        assertNull(Events.at(d(1999, 12, 25)))
        assertEquals(key(SeasonEvent.SPRING, 2026), Events.at(d(2026, 3, 25)))
    }

    @Test
    fun `a mission pays once per event-year and the hat once ever`() {
        val r = EventRecord()
        val k = key(SeasonEvent.HALLOWEEN, 2026)
        r.observe(k)
        assertNull("not a Halloween counter", r.bump(k, MissionKind.JUMPS, 500))
        assertNull(r.bump(k, MissionKind.STAGES, 2))
        val third = r.bump(k, MissionKind.STAGES, 1)!!
        assertEquals(listOf("Finish %d stages".replace("%d", "3")), third.missions.map { it.text(it.goal) })
        assertNull("only once all three are done", third.hat)
        assertNull("done: no more pay", r.bump(k, MissionKind.STAGES, 5))
        r.bump(k, MissionKind.DEFEATS, 15)
        val last = r.bump(k, MissionKind.COINS, 999)!!
        assertEquals("witch", last.hat)
        assertTrue(r.hasHat("witch"))
        assertEquals(3, r.doneCount(k))
        // Setting the date back or forth inside the event is the same event-year: nothing again.
        assertEquals(k, Events.at(d(2026, 10, 16)))
        assertNull(r.bump(Events.at(d(2026, 10, 16))!!, MissionKind.COINS, 999))
        // Next year's Halloween has new missions that pay, but the hat is already earned.
        val next = key(SeasonEvent.HALLOWEEN, 2027)
        r.observe(next)
        r.bump(next, MissionKind.STAGES, 3)
        r.bump(next, MissionKind.DEFEATS, 15)
        val again = r.bump(next, MissionKind.COINS, 150)!!
        assertNull("the hat is earned once", again.hat)
        // Back to the year already done (a wrong clock): it never pays twice, and isn't locked out either.
        r.observe(k)
        assertNull(r.bump(k, MissionKind.COINS, 1))
        assertEquals(3, r.doneCount(k))
    }

    @Test
    fun `progress is kept for many event-years and forgotten ones earn nothing again`() {
        val r = EventRecord()
        val keys = (2026 until 2026 + 20).flatMap { y -> SeasonEvent.entries.map { key(it, y) } }.sorted()
        for (k in keys) {
            r.observe(k)
            r.bump(k, k.event.missions[0].kind, 1)
        }
        val forgotten = keys.first()
        assertNull("dropped to keep the save small: earns nothing", r.bump(forgotten, forgotten.event.missions[0].kind, 1_000_000))
        val p = Progress()
        for (line in r.encode()) p.events.decodeKey(line.substringBefore('='), line.substringAfter('='))
        p.events.repair()
        assertNull("still after a save and load", p.events.bump(forgotten, forgotten.event.missions[0].kind, 1_000_000))
        assertEquals(1, p.events.progress(keys.last(), 0))
    }

    /** Plays [g] with the autopilot through [p]'s goals until it ends. */
    private fun play(g: Game, p: Progress) {
        var first = true
        repeat(60 * 60 * 5) {
            if (g.result != null) return
            g.step(if (first) Input.JUMP else Input.NONE)
            first = false
            p.goals.record(g.events, g, p)
        }
    }

    private fun flat() = Game.fromRows(".".repeat(40), "F".padStart(30, '.').padEnd(40, '.'), "#".repeat(40), "#".repeat(40))

    @Test
    fun `runs count for the event that was on when they started and its hat is then kept for good`() {
        val p = Progress()
        var today: EventKey? = key(SeasonEvent.HALLOWEEN, 2026)
        p.goals.eventSource = { today?.also { p.events.observe(it) } }
        val k = today!!
        play(flat(), p)
        assertEquals("a finished stage counts", 1, p.events.progress(k, 2))
        // A run started on the event's last day still counts after midnight.
        val g = flat()
        g.step(Input.JUMP)
        p.goals.record(g.events, g, p)
        today = null
        play(g, p)
        assertEquals(2, p.events.progress(k, 2))
        // With no event on, runs count for nothing.
        play(flat(), p)
        assertEquals(2, p.events.progress(k, 2))
        today = k
        play(flat(), p)
        assertEquals(1, p.events.doneCount(k))
        assertTrue(p.goals.lastRun.completed.any { it.startsWith("Halloween: Finish 3 stages") })
        // The other two, then the hat.
        val wallet = p.goals.wallet
        p.events.bump(k, MissionKind.DEFEATS, 15)
        assertFalse(p.wardrobe.owns(ShopKind.EVENT, "witch"))
        p.events.bump(k, MissionKind.COINS, 150)
        assertTrue(p.wardrobe.owns(ShopKind.EVENT, "witch"))
        assertTrue(p.goals.wallet >= wallet)
        assertTrue(p.wardrobe.equip(ShopKind.EVENT.item("witch")!!))
        // Saved and loaded: still owned and worn, after the event too.
        val back = Progress.decode(p.encode())
        assertTrue(back.wardrobe.owns(ShopKind.EVENT, "witch"))
        assertEquals("witch", back.wardrobe.outfit.hat)
        assertEquals(3, back.events.doneCount(k))
        // Only "reset progress" takes it away.
        back.clear()
        assertFalse(back.wardrobe.owns(ShopKind.EVENT, "witch"))
    }

    @Test
    fun `a free player gets the event's missions its hat and its shelf - nothing locked or for sale - issue 155`() {
        val p = Progress()
        val m = Menu(Content.default, p) { d(2026, 10, 20) }
        m.setFullFlight(false)
        val k = m.eventNow()!!
        val lines = m.eventCardLines(k)
        assertEquals("HALLOWEEN", lines.first())
        assertTrue(lines.toString(), lines.any { "Missions" in it })
        for (line in lines) for (bad in listOf("full flight", "lock", "buy", "unlock")) {
            assertFalse("card line '$line' says $bad", line.lowercase().contains(bad))
        }
        assertTrue(m.eventMissionsShown)
        assertEquals("a run counts for the event", k, p.goals.eventSource())
        // The event shelf, with its hats to earn.
        m.press("shop")
        assertTrue(ShopKind.EVENT.tab in m.shopTabs)
        m.press("shop:event")
        assertEquals("event", (m.screen as Screen.Shop).tab)
        // Full Flight changes nothing about events.
        m.setFullFlight(true)
        assertEquals(lines, m.eventCardLines(k))
    }

    @Test
    fun `setting the clock forward through many event-years never locks the real event out`() {
        val r = EventRecord()
        val real = key(SeasonEvent.HALLOWEEN, 2026)
        r.observe(real)
        r.bump(real, MissionKind.STAGES, 1)
        // A wrong clock (or a player) steps through 80 future event-years, playing each a little.
        val future = (2027 until 2047).flatMap { y -> SeasonEvent.entries.map { key(it, y) } }.sorted()
        for (k in future) {
            r.observe(k)
            r.bump(k, k.event.missions[0].kind, 1)
        }
        assertTrue(r.remembered <= EventRecord.MEMORY)
        // Back to the real date: its event still counts and still pays (its old progress may have
        // made room for the 80 years, but it is never shut out).
        r.observe(real)
        assertNotNull("the real event pays", r.bump(real, MissionKind.STAGES, 3))
        assertEquals(3, r.progress(real, 2))
        // And the years seen meanwhile stay remembered, so they don't pay twice.
        val last = future[future.size - 2] // (the furthest one made room for the real event)
        assertEquals(1, r.progress(last, 0))
    }

    @Test
    fun `missions only count up to the newest event-year the date has shown and only real progress makes an entry`() {
        val r = EventRecord()
        val now = key(SeasonEvent.WINTER, 2026)
        assertNull("no date seen yet", r.bump(now, MissionKind.STAGES, 3))
        r.observe(now)
        val ahead = key(SeasonEvent.WINTER, 2027)
        assertNull("a year the date never showed", r.bump(ahead, MissionKind.STAGES, 3))
        assertNull("not one of its counters", r.bump(now, MissionKind.JUMPS, 3))
        assertEquals("nothing moved: no entry", 0, r.remembered)
        assertNotNull(r.bump(now, MissionKind.STAGES, 3))
        assertEquals(1, r.remembered)
        // The latest seen is saved, so a reload doesn't open years ahead either.
        val p = Progress.decode(Progress().also { it.events.observe(now) }.encode())
        assertEquals(now, p.events.latest)
        assertNull(p.events.bump(ahead, MissionKind.STAGES, 3))
    }

    @Test
    fun `only the event keys are read as events others are left for whoever owns them`() {
        val r = EventRecord()
        assertFalse(r.decodeKey("ev.x", "1"))
        assertFalse(r.decodeKey("ev.easter.2026", "1,1,1"))
        assertFalse(r.decodeKey("ev.halloween.2026.extra", "1"))
        assertFalse(r.decodeKey("evx.hats", "witch"))
        assertTrue(r.decodeKey("ev.halloween.2026", "1,2,3"))
        assertTrue(r.decodeKey("ev.hats", "witch"))
        assertTrue(r.decodeKey("ev.latest", "halloween.2026"))
    }

    @Test
    fun `the title works out today's event once a day and its card lines only when they change`() {
        var today = d(2026, 10, 20)
        val p = Progress()
        val m = Menu(Content.default, p) { today }
        val k = m.eventNow()!!
        assertSame("cached for the day", k, m.eventNow())
        val lines = m.eventCardLines(k)
        assertSame("cached while nothing changes", lines, m.eventCardLines(k))
        p.events.observe(k)
        p.events.bump(k, MissionKind.STAGES, 3)
        assertEquals("Missions 1 / 3", m.eventCardLines(k)[2])
        today = d(2026, 11, 3)
        assertNull("a new day is worked out again", m.eventNow())
    }

    @Test
    fun `event hats are never sold never free and a save can't wear one not earned`() {
        val p = Progress.decode("v=6;wallet=99999")
        for (item in ShopKind.EVENT.items) {
            assertFalse(item.free)
            assertFalse(p.wardrobe.canBuy(item, p.goals))
            assertFalse(p.wardrobe.buy(item, p.goals))
            assertFalse(p.wardrobe.equip(item))
            assertNotNull("${item.id} is a real hat", Cosmetics.hat(item.id))
            assertNotNull("${item.id} has an event", item.event)
        }
        assertEquals(99999, p.goals.wallet)
        assertEquals("not earned: back to no hat", "none", Progress.decode("v=6;hat=witch").wardrobe.outfit.hat)
        assertEquals(SeasonEvent.entries.map { it.hat }.sorted(), Cosmetics.EVENT_HATS.map { it.id }.sorted())
        val m = Menu(Content.default, p) { d(2026, 10, 20) }
        m.press("shop")
        m.press("shop:event")
        assertEquals("EVENT MISSIONS REWARD" to false, m.shopAction(m.screen as Screen.Shop))
    }

    @Test
    fun `a version 5 save reads with no event progress and version 6 keeps it`() {
        val old = "v=5;endless=40;1-1=3;wallet=120;hats=none,cap;hat=cap;d.last=20418;iron=;time="
        val p = Progress.decode(old)
        assertTrue(p.events.hats.isEmpty())
        assertEquals(0, p.events.progress(key(SeasonEvent.HALLOWEEN, 2026), 0))
        assertEquals("cap", p.wardrobe.outfit.hat)
        val line = p.encode()
        assertTrue(line, line.startsWith("v=${Progress.VERSION};") && Progress.VERSION >= 7)
        assertTrue(line, "ev.hats=" in line)
        // Damaged and unknown event keys are skipped or clamped, the rest kept.
        val q = Progress.decode("v=6;ev.halloween.2026=99999,x,3;ev.easter.2026=1,1,1;ev.winter.abc=1;ev.hats=santa,crown;hat=santa;1-1=2")
        val k = key(SeasonEvent.HALLOWEEN, 2026)
        assertEquals(150, q.events.progress(k, 0))
        assertEquals(0, q.events.progress(k, 1))
        assertEquals(3, q.events.progress(k, 2))
        assertEquals(setOf("santa"), q.events.hats)
        assertEquals("santa", q.wardrobe.outfit.hat)
        assertEquals(2, q.starsFor("1-1"))
        assertEquals(q.encode(), Progress.decode(q.encode()).encode())
    }

    @Test
    fun `event missions and the banner are for everyone with or without Full Flight - issue 155`() {
        val p = Progress()
        val m = Menu(Content.default, p) { d(2026, 12, 20) }
        assertEquals(key(SeasonEvent.WINTER, 2026), p.goals.eventSource())
        m.setFullFlight(false)
        assertEquals("missions open without Full Flight", key(SeasonEvent.WINTER, 2026), p.goals.eventSource())
        assertTrue("the banner shows", m.buttons(1920f, 1080f).any { it.id == "event" })
        assertFalse(Events.NEEDS_FULL_FLIGHT)
        assertTrue(Events.missionsOpen(false))
        assertTrue(Events.missionsOpen(true))
    }

    @Test
    fun `the four new events turn on exactly within their dates - issue 154`() {
        val bday = Launch.BIRTHDAY.atYear(2027)
        val cases = listOf(
            Triple(SeasonEvent.SNOW_DAY, d(2027, 2, 1), d(2027, 2, 21)),
            Triple(SeasonEvent.BIRDWATCH, d(2027, 4, 22), d(2027, 5, 12)),
            Triple(SeasonEvent.AUTUMN, d(2027, 9, 15), d(2027, 10, 5)),
            Triple(SeasonEvent.BIRTHDAY, bday, bday.plusDays(Launch.BIRTHDAY_DAYS - 1)),
        )
        for ((e, first, last) in cases) {
            val k = key(e, first.year)
            for (day in 0..last.epochDay - first.epochDay) assertEquals("$e day $day", k, Events.at(first.plusDays(day)))
            assertNull("$e the day before", Events.at(first.plusDays(-1)))
            assertNull("$e the day after", Events.at(last.plusDays(1)))
            assertEquals(first, k.start)
            assertEquals(last, k.end)
        }
        assertEquals("the birthday runs two weeks", 14L, Launch.BIRTHDAY_DAYS)
        assertEquals(8, SeasonEvent.entries.size)
    }

    @Test
    fun `no two events overlap on any day in a leap year or not`() {
        // Every day of the date rule's own lists, checked by hand (not through Events.at, which takes the first match).
        for (year in listOf(2027, 2028)) {
            var day = d(year, 1, 1)
            while (day.year == year) {
                val md = MonthDay.from(day)
                val on = SeasonEvent.entries.filter { e -> if (e.wraps) md >= e.start || md <= e.end else md >= e.start && md <= e.end }
                assertTrue("$day is in ${on.map { it.id }}", on.size <= 1)
                day = day.plusDays(1)
            }
        }
        // Ids, titles and hats are each the event's own.
        for (f in listOf<(SeasonEvent) -> String>({ it.id }, { it.title }, { it.hat })) assertEquals(8, SeasonEvent.entries.map(f).distinct().size)
    }

    @Test
    fun `the calendar lists all eight events in date order two a line`() {
        val lines = Events.CALENDAR_LINES
        assertEquals(4, lines.size)
        for (e in SeasonEvent.entries) assertEquals("${e.title} once", 1, lines.count { "${e.title} ${e.dates}" in it })
        assertEquals(SeasonEvent.entries.sortedBy { it.start }, SeasonEvent.CALENDAR)
        assertTrue(lines.first(), lines.first().startsWith(SeasonEvent.CALENDAR.first().title))
    }

    @Test
    fun `the EVENT tab's calendar panel shows every calendar line in order once`() {
        // The panel (Words.eventCalendar, drawn by GameRenderer) is its heading, then the calendar.
        for (on in listOf(null, SeasonEvent.BIRDWATCH)) assertEquals(Events.CALENDAR_LINES, Words.eventCalendar(on).drop(1))
        assertTrue(Words.eventCalendar(null)[1].startsWith(SeasonEvent.CALENDAR.first().title))
    }

    @Test
    fun `every event mission can be finished with free content only - issue 155`() {
        for (e in SeasonEvent.entries) for (m in e.missions) {
            assertFalse("${e.id}: ${m.text(m.goal)} needs Full Flight", m.needsFullFlight)
            assertTrue("${e.id}: ${m.kind} is a counter free play moves", m.kind in FreeContent.reached)
            assertTrue("${e.id}: adds up over runs", !m.kind.singleRun)
        }
        // The check bites: a mission of a paid world would fail it.
        assertTrue(MissionDef(MissionKind.WORLD_STAGES, 1, 1, "x", world = 3).needsFullFlight)
    }

    @Test
    fun `each new event's missions pay once per event-year and its hat once ever`() {
        for (e in listOf(SeasonEvent.SNOW_DAY, SeasonEvent.BIRDWATCH, SeasonEvent.AUTUMN, SeasonEvent.BIRTHDAY)) {
            val r = EventRecord()
            val k = key(e, 2027)
            r.observe(k)
            val hats = e.missions.mapNotNull { m -> r.bump(k, m.kind, m.goal)?.hat }
            assertEquals(listOf(e.hat), hats)
            assertNotNull("${e.hat} is a hat", Cosmetics.hat(e.hat))
            for (m in e.missions) assertNull("${e.id} pays once", r.bump(k, m.kind, m.goal))
            val next = key(e, 2028)
            r.observe(next)
            val again = e.missions.mapNotNull { m -> r.bump(next, m.kind, m.goal) }
            assertEquals("next year pays again", 3, again.sumOf { it.missions.size })
            assertTrue("but no second hat", again.all { it.hat == null })
            assertTrue(EventDecor.ground(e).isNotEmpty() && EventDecor.sky(e).isNotEmpty())
        }
    }

    @Test
    fun `the title shows the event banner only during an event and it opens the event's missions`() {
        val on = Menu(Content.default, Progress()) { d(2027, 4, 1) }
        val b = on.buttons(1920f, 1080f).single { it.id == "event" }
        assertEquals("event", on.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, 1920f, 1080f))
        assertEquals(Screen.Goals("event"), on.screen)
        val off = Menu(Content.default, Progress()) { d(2027, 5, 15) }
        assertTrue(off.buttons(1920f, 1080f).none { it.id == "event" })
        // Calm words only: no countdown or hurry anywhere in an event's text.
        val words = SeasonEvent.entries.flatMap { e -> listOf(e.title, e.dates) + e.missions.map { it.text(it.goal) } }
        for (w in words) for (bad in listOf("left", "hurry", "only", "ends", "last chance", "!", "buy")) assertFalse("$w says $bad", w.lowercase().contains(bad))
    }

    @Test
    fun `a version 6 save - remix bests - keeps them alongside the event keys`() {
        val p = Progress.decode("v=6;1-1=3;ev.hats=bunny")
        assertTrue(p.events.hasHat("bunny"))
        val back = Progress.decode(p.encode())
        assertTrue(back.events.hasHat("bunny"))
        assertEquals(p.encode(), back.encode())
    }

    @Test
    fun `the title fits with the event banner and every other button on 16 by 9 and 4 by 3`() {
        for ((w, h) in listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f) + PlatformLayoutTest.TABLETS) {
            val m = Menu(Content.default, Progress.decode("v=7;1-1=3;1-5=3"), Settings(tutorialDone = true)) { d(2026, 10, 20) }
            val all = m.buttons(w, h) + com.jaypetez.byrdman.ui.DailyLayout.card(h)
            assertTrue(all.any { it.id == "event" })
            for (b in all) assertTrue("${b.id} on screen at ${w}x$h", b.top >= 0 && b.bottom <= h && b.left >= 0 && b.right <= w)
            for (i in all.indices) for (j in i + 1 until all.size) {
                val a = all[i]
                val o = all[j]
                assertFalse("${a.id} overlaps ${o.id} at ${w}x$h", a.left < o.right && o.left < a.right && a.top < o.bottom && o.top < a.bottom)
            }
        }
    }

    @Test
    fun `the decorations switch is on by default saved read from old settings and in Feel`() {
        assertTrue(Settings().eventDecor)
        assertTrue("an old save without the key: on", Settings.decode("v=2;music=1").eventDecor)
        val off = Settings(eventDecor = false)
        assertFalse(Settings.decode(off.encode()).eventDecor)
        val m = Menu(Content.default, Progress())
        m.press("settings")
        m.press("tab:feel")
        val row = m.buttons(1920f, 1080f).single { it.id == "set:eventDecor" }
        assertEquals("EVENT DECORATIONS: ON", row.label)
        m.press("set:eventDecor")
        assertFalse(m.settings.eventDecor)
        assertEquals("EVENT DECORATIONS: OFF", m.buttons(1920f, 1080f).single { it.id == "set:eventDecor" }.label)
    }

    @Test
    fun `decorations keep away from hazard and pickup colours stay small and sit inside the ground`() {
        for (c in EventDecor.COLORS) assertFalse("%06x looks like a hazard or pickup".format(c and 0xFFFFFF), EventDecor.hazardLike(c))
        // The check bites: an orange pumpkin (the scorpion's colour) or a gold one would fail.
        assertTrue(EventDecor.hazardLike(0xFFC0632F.toInt()))
        assertTrue(EventDecor.hazardLike(0xFFFFD641.toInt()))
        for (e in SeasonEvent.entries) {
            for (p in EventDecor.ground(e)) {
                assertTrue("${p.name} fits inside its tile", p.width <= Config.TILE && EventDecor.INSET + p.height <= Config.TILE)
            }
            for (p in EventDecor.sky(e)) assertTrue("${p.name} is small", p.width <= 7 && p.height <= 7)
        }
        assertTrue(EventDecor.SKY_ALPHA < 200)
        val spot = FloatArray(3)
        val still = FloatArray(3)
        for (i in 0 until EventDecor.SKY_COUNT) for (t in listOf(0, 37, 5000, 99999)) {
            EventDecor.skySpot(i, t, false, spot)
            assertTrue("sky piece $i in the top band", spot[1] + 7f / (Config.VIEW_ROWS * Config.TILE) <= EventDecor.SKY_BAND)
            assertTrue(spot[0] in 0f..1f)
            // Reduced motion: the same spot and frame at every tick.
            EventDecor.skySpot(i, t, true, still)
            val first = FloatArray(3).also { EventDecor.skySpot(i, 0, true, it) }
            assertEquals(first.toList(), still.toList())
        }
    }
}
