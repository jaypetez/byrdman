package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import kotlinx.datetime.LocalDate

/**
 * Byrdman's Birthday (launch batch 13, #154): it runs for [BIRTHDAY_DAYS] days from [BIRTHDAY], the
 * 1.0 launch day, every year. **Set at launch (#143):** the owner sets [BIRTHDAY] to the real launch
 * day. Until then it is a stand-in in the free days after Winter. `EventsTest` fails if the birthday
 * (or any event) overlaps another, so a launch day inside another event must move one of them.
 */
object Launch {
    val BIRTHDAY: MonthDay = MonthDay.of(1, 7)
    const val BIRTHDAY_DAYS = 14L

    /** The birthday's last day (inclusive), worked out in a year with no Feb 29. */
    val BIRTHDAY_END: MonthDay get() = MonthDay.from(BIRTHDAY.atYear(2027).plusDays(BIRTHDAY_DAYS - 1))
}

/**
 * A seasonal event (batch 34; four more in launch batch 13, #154): switched on by the phone's date,
 * offline. [start] and [end] are inclusive; Winter runs over New Year. No two overlap. Each has three
 * missions (counters that add up over the event's runs) and a hat for finishing all three. Every
 * event is free for everyone (owner decision 2026-12-01, #155), so every mission is one free content
 * can finish ([MissionDef.needsFullFlight] is false for each, `EventsTest`). Wording stays calm: no
 * countdowns, no "hurry", no purchases (DESIGN.md, Monetization: the Families policy).
 */
enum class SeasonEvent(
    val id: String,
    val start: MonthDay,
    val end: MonthDay,
    /** The hat its three missions earn ([com.jaypetez.byrdman.art.Cosmetics.EVENT_HATS]). */
    val hat: String,
    val missions: List<MissionDef>,
) {
    HALLOWEEN(
        "halloween", MonthDay.of(10, 15), MonthDay.of(11, 2), "witch",
        listOf(
            MissionDef(MissionKind.COINS, 150, 30, "mission_collect_coins"),
            MissionDef(MissionKind.DEFEATS, 15, 30, "mission_defeat"),
            MissionDef(MissionKind.STAGES, 3, 40, "mission_finish_stages"),
        ),
    ),
    WINTER(
        "winter", MonthDay.of(12, 15), MonthDay.of(1, 5), "santa",
        listOf(
            MissionDef(MissionKind.DISTANCE, 2000, 30, "mission_run"),
            MissionDef(MissionKind.BIG_COINS, 10, 30, "mission_big_coins"),
            MissionDef(MissionKind.STAGES, 3, 40, "mission_finish_stages"),
        ),
    ),
    SPRING(
        "spring", MonthDay.of(3, 20), MonthDay.of(4, 10), "bunny",
        listOf(
            MissionDef(MissionKind.JUMPS, 150, 30, "mission_jump"),
            MissionDef(MissionKind.COINS, 150, 30, "mission_collect_coins"),
            MissionDef(MissionKind.CHECKPOINTS, 8, 40, "mission_checkpoints"),
        ),
    ),
    SUMMER(
        "summer", MonthDay.of(6, 21), MonthDay.of(7, 15), "shades",
        listOf(
            MissionDef(MissionKind.SLIDES, 30, 30, "mission_slide"),
            MissionDef(MissionKind.THROWS, 40, 30, "mission_throw"),
            MissionDef(MissionKind.DISTANCE, 2000, 40, "mission_run"),
        ),
    ),
    // Launch batch 13 (#154): four more, so events cover about 45% of the year (24% before).
    SNOW_DAY(
        "snowday", MonthDay.of(2, 1), MonthDay.of(2, 21), "earmuffs",
        listOf(
            MissionDef(MissionKind.THROWS, 40, 30, "mission_throw"),
            MissionDef(MissionKind.SLIDES, 30, 30, "mission_slide"),
            MissionDef(MissionKind.STAGES, 3, 40, "mission_finish_stages"),
        ),
    ),
    BIRDWATCH(
        "birdwatch", MonthDay.of(4, 22), MonthDay.of(5, 12), "binoculars",
        listOf(
            MissionDef(MissionKind.CHECKPOINTS, 8, 30, "mission_checkpoints"),
            MissionDef(MissionKind.DISTANCE, 2000, 30, "mission_run"),
            MissionDef(MissionKind.BIG_COINS, 10, 40, "mission_big_coins"),
        ),
    ),
    AUTUMN(
        "autumn", MonthDay.of(9, 15), MonthDay.of(10, 5), "leafcrown",
        listOf(
            MissionDef(MissionKind.COINS, 150, 30, "mission_collect_coins"),
            MissionDef(MissionKind.JUMPS, 150, 30, "mission_jump"),
            MissionDef(MissionKind.DEFEATS, 15, 40, "mission_defeat"),
        ),
    ),
    BIRTHDAY(
        "birthday", Launch.BIRTHDAY, Launch.BIRTHDAY_END, "cake",
        listOf(
            MissionDef(MissionKind.POWER_UPS, 5, 30, "mission_power_ups"),
            MissionDef(MissionKind.DOUBLE_JUMPS, 40, 30, "mission_double_jump"),
            MissionDef(MissionKind.STAGES, 3, 40, "mission_finish_stages"),
        ),
    ),
    ;

    /** Runs over New Year (Winter): its year is the year it started. */
    val wraps get() = end < start

    /** The title card's short name (#193): its first word, so it fits the small card at full size ("WINTER", not "WINTER HOLIDAYS"); the birthday's is "BIRTHDAY", not "BYRDMAN'S" (#154). */
    val card: String get() = Text[cardKey]

    /** Its name (#17): `event_title_<id>` in the string table. */
    val title: String get() = Text[titleKey]

    // The keys, made once: the title's event card reads them each frame.
    private val titleKey = "event_title_$id"
    private val cardKey = "event_card_$id"

    /** "Oct 15 - Nov 2": the same on every phone. */
    val dates: String get() = Text.format("event_dates", short(start), short(end))

    companion object {
        private fun short(d: MonthDay) =
            Text.format("event_day", Dates.monthShort(d.month), d.day)

        fun byId(id: String): SeasonEvent? = entries.firstOrNull { it.id == id }

        /** Every event in calendar order, from January (the Goals calendar lists them so). */
        val CALENDAR: List<SeasonEvent> get() = entries.sortedBy { it.start }
    }
}

/** One event in one year: [year] is the year it started (Winter 2026 ends in January 2027). */
data class EventKey(val event: SeasonEvent, val year: Int) : Comparable<EventKey> {
    val start: LocalDate get() = event.start.atYear(year)
    val end: LocalDate get() = event.end.atYear(if (event.wraps) year + 1 else year)
    /** Save key part: "halloween.2026". */
    val id get() = "${event.id}.$year"
    /**
     * By [start], compared field by field rather than through two new dates (#58: [EventRecord.bump]
     * compares keys on every bump of a run): year, month, then the day [MonthDay.atYear] gives.
     */
    override fun compareTo(other: EventKey): Int {
        if (year != other.year) return year.compareTo(other.year)
        val a = event.start
        val b = other.event.start
        if (a.month != b.month) return a.month.compareTo(b.month)
        return startDay().compareTo(other.startDay())
    }

    /** [start]'s day of the month, without making the date (a 29 February start is the 28th in a common year). */
    private fun startDay(): Int = event.start.let { if (it.month == 2 && it.day == 29 && !Dates.isLeap(year)) 28 else it.day }

    companion object {
        fun parse(s: String): EventKey? {
            val e = SeasonEvent.byId(s.substringBefore('.')) ?: return null
            val y = s.substringAfter('.', "").toIntOrNull()?.takeIf { it in 1..9998 } ?: return null
            return EventKey(e, y)
        }
    }
}

/**
 * Which event is on for a date, and its Full Flight rule. Pure, so the date rules are JVM-tested.
 *
 * Clock-skew rules, the same as the daily's ([DailyRecord]): the phone's date decides, offline,
 * and a wrong clock never locks anyone out. What stops farming is that progress is kept per event
 * and year ([EventRecord]): each mission pays once per event-year and each hat is earned once, so
 * setting the date back or forth inside an event, or to an event already done, pays nothing new.
 * No event before the game existed ([DailyRecord.FIRST_DAY]) ever runs, so the date can't be set
 * back for old years. A run's event is fixed when it starts (like the daily's date), so a run that
 * goes on past midnight on an event's last day still counts for it. As with the daily, an offline
 * game can't stop a player setting the date forward to a future year's event and playing its
 * missions through again: each costs real play (the missions add up over many runs).
 */
object Events {
    /** The event and year on [date], or null. Inclusive at both ends; Winter wraps over New Year. */
    fun at(date: LocalDate): EventKey? {
        for (e in SeasonEvent.entries) {
            val md = MonthDay.from(date)
            val on = if (e.wraps) md >= e.start || md <= e.end else md >= e.start && md <= e.end
            if (!on) continue
            val year = if (e.wraps && md <= e.end) date.year - 1 else date.year
            val key = EventKey(e, year)
            if (key.start.epochDay < DailyRecord.FIRST_DAY || year > 9998) return null
            return key
        }
        return null
    }

    /**
     * Whether events' missions and hats need Full Flight ([FullFlightRules.Feature.SEASONAL_EVENT]):
     * no, events are free for everyone (owner decision 2026-12-01, #155), like their decorations
     * and banner ([FullFlightRules.Feature.EVENT_DECORATIONS]).
     */
    val NEEDS_FULL_FLIGHT get() = FullFlightRules.Feature.SEASONAL_EVENT.needsFullFlight

    /**
     * The Goals EVENT tab's calendar between events: every event in date order, one a line
     * (two didn't fit across the panel, #117), under the heading of [Words.eventCalendar]'s panel.
     */
    val CALENDAR_LINES: List<String> get() = SeasonEvent.CALENDAR.map { Text.format("event_calendar_line", it.title, it.dates) }

    /** Whether event missions count (and so the hat can be earned) for a player with or without [fullFlight]: always. */
    fun missionsOpen(fullFlight: Boolean) = FullFlightRules.open(FullFlightRules.Feature.SEASONAL_EVENT, fullFlight)
}

/**
 * Event missions' progress per event-year and the event hats earned. Pure Kotlin, saved with
 * [Progress] under `ev.` keys: `ev.halloween.2026=150,3,1` (each mission's count), `ev.hats=witch`
 * (kept forever, even after the event; only "reset progress" clears them), `ev.latest=winter.2026`
 * and `ev.floor=...`.
 *
 * Clock rules, as [DailyRecord]'s `lastDay`: [latest] is the newest event-year the phone's date
 * has shown ([observe], when a run starts). Missions only count for event-years up to it. A date
 * back behind it was a wrong clock: [latest] is forgotten down to that date's event, so the real
 * date always counts (nothing locks anyone out), while event-years already played keep what they
 * paid (each mission pays once per event-year, the hat once ever). An entry is made only when a
 * mission really moves. To keep the save small, at most [MEMORY] event-years are kept: the oldest
 * before [latest] go first (and earn nothing again: [floor]), never [latest] itself, and [floor]
 * never reaches the event on now.
 */
class EventRecord {
    private val progress = SortedMap<EventKey, IntArray>()
    private val _hats = SortedSet<String>()
    /** Event-years at or before this were forgotten to keep the save small: they earn nothing again. */
    private var floor: EventKey? = null

    /** The newest event-year the phone's date has shown (see the class notes), or null. */
    var latest: EventKey? = null
        private set

    val hats: Set<String> get() = _hats
    fun hasHat(id: String) = id in _hats

    /** How far mission [i] of [key] is (0 if never played). */
    fun progress(key: EventKey, i: Int): Int = progress[key]?.get(i) ?: 0

    fun done(key: EventKey, i: Int) = progress(key, i) >= key.event.missions[i].goal
    fun doneCount(key: EventKey) = key.event.missions.indices.count { done(key, it) }

    /** Event-years with progress kept (tests). */
    val remembered: Int get() = progress.size

    /**
     * The phone's date shows [key] (a run starts in it). A newer event-year becomes [latest]; an
     * older one means the clock was wrong before: [latest] comes back to it, and [floor] is kept
     * below it, so the event on now always counts.
     */
    fun observe(key: EventKey) {
        val l = latest
        if (l == null || key != l) latest = key
        if (floor?.let { it >= key } == true) floor = lower(key)
    }

    /** The event-year just before [key] in the calendar (a floor that never reaches [key]). */
    private fun lower(key: EventKey): EventKey? {
        val order = SeasonEvent.entries.sortedBy { it.start.month * 100 + it.start.day }
        val all = (key.year - 1..key.year).flatMap { y -> order.map { EventKey(it, y) } }.sorted()
        return all.lastOrNull { it < key }
    }

    /** What [bump] finished: the missions that just completed (their rewards) and the hat, if it was earned now. */
    class Bumped(val missions: List<MissionDef>, val hat: String?)

    /**
     * Adds [n] to every mission of [key] that counts [kind]. Returns what completed just now (each
     * mission once per event-year, the hat once ever), or null when nothing did. Only for
     * event-years up to [latest], and not ones forgotten ([floor]).
     */
    fun bump(key: EventKey, kind: MissionKind, n: Int): Bumped? {
        // Goals bumps on every counted event and metre of a run with an event on (#58): by index,
        // with no iterator, and a list made only when a mission finishes.
        val missions = key.event.missions
        if (n <= 0) return null
        var counts = false
        for (i in 0 until missions.size) if (missions[i].kind == kind) counts = true
        if (!counts) return null
        if (latest.let { it == null || key > it }) return null
        if (floor?.let { key <= it } == true) return null
        val old = progress[key]
        var moves = false
        for (i in 0 until missions.size) {
            val m = missions[i]
            if (m.kind == kind && (old?.get(i) ?: 0) < m.goal) moves = true
        }
        if (!moves) return null
        val p = old ?: IntArray(3).also { progress[key] = it }
        var finished: ArrayList<MissionDef>? = null
        for (i in 0 until missions.size) {
            val m = missions[i]
            if (m.kind != kind || p[i] >= m.goal) continue
            p[i] = (p[i].toLong() + n).coerceAtMost(m.goal.toLong()).toInt()
            if (p[i] >= m.goal) (finished ?: ArrayList<MissionDef>().also { finished = it }) += m
        }
        trim()
        val done = finished ?: return null
        val hat = key.event.hat.takeIf { doneCount(key) == 3 && _hats.add(it) }
        return Bumped(done, hat)
    }

    /** Keeps at most [MEMORY] event-years: the oldest before [latest] go first (and earn nothing again), then the furthest after it. */
    private fun trim() {
        while (progress.size > MEMORY) {
            val l = latest
            val first = progress.firstKey()
            if (l == null || first < l) {
                progress.remove(first)
                floor = floor?.let { maxOf(it, first) } ?: first
            } else {
                // Only [latest] and wrong-clock years after it are left: drop the furthest one.
                progress.remove(progress.lastKey().takeIf { it != l } ?: break)
            }
        }
    }

    fun clear() {
        progress.clear()
        _hats.clear()
        floor = null
        latest = null
    }

    fun encode(): List<String> =
        progress.map { (k, v) -> "ev.${k.id}=${v.joinToString(",")}" } +
            listOf("ev.hats=${_hats.joinToString(",")}") +
            listOfNotNull(floor?.let { "ev.floor=${it.id}" }, latest?.let { "ev.latest=${it.id}" })

    /**
     * Reads one save key: only `ev.hats`, `ev.floor`, `ev.latest` and `ev.<event>.<year>`. Any
     * other key (a newer version's) is not ours: false, so it is left alone. Damaged values are
     * skipped or clamped.
     */
    internal fun decodeKey(key: String, raw: String): Boolean {
        if (!key.startsWith("ev.")) return false
        val rest = key.removePrefix("ev.")
        when (rest) {
            "hats" -> raw.split(',').filter { id -> SeasonEvent.entries.any { it.hat == id } }.forEach { _hats += it }
            "floor" -> floor = EventKey.parse(raw)
            "latest" -> latest = EventKey.parse(raw)
            else -> {
                if (!EVENT_YEAR.matches(rest)) return false
                val k = EventKey.parse(rest) ?: return false
                val nums = raw.split(',').map { it.toIntOrNull() ?: 0 }
                progress[k] = IntArray(3) { i -> (nums.getOrNull(i) ?: 0).coerceIn(0, k.event.missions[i].goal) }
            }
        }
        return true
    }

    internal fun repair() {
        floor?.let { f -> progress.keys.removeAll { it <= f } }
        // A save from before `ev.latest`: the newest event-year played stands in for it.
        if (latest == null) latest = progress.keys.lastOrNull()
        trim()
    }

    companion object {
        /** Event-years remembered: 128 is 16 years of eight events. */
        const val MEMORY = 128

        private val EVENT_YEAR = Regex("""[a-z]+\.\d{1,4}""")
    }
}
