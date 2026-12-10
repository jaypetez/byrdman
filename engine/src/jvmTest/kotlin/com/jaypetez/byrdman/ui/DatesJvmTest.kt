package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.testing.assertEquals
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.test.Test

/**
 * The calendar code `:engine` writes by hand (#29) prints and counts exactly what `java.time` did
 * before the move, on every day from the first daily (2026) to [DailyRecord.MAX_DAY]: the daily's
 * label, the events' dates, the daily ghosts' file names, epoch days and [MonthDay].
 */
class DatesJvmTest {
    private val first = java.time.LocalDate.of(2026, 1, 1)
    private val last = java.time.LocalDate.of(9999, 12, 31)
    private val label = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)

    private fun everyDay() = generateSequence(first) { d -> d.plusDays(1).takeIf { it <= last } }

    private fun kx(d: java.time.LocalDate) = kotlinx.datetime.LocalDate(d.year, d.monthValue, d.dayOfMonth)

    @Test
    fun `the daily label and the ghost file names read as java time printed them on every day`() {
        var n = 0
        for (d in everyDay()) {
            val k = kx(d)
            assertEquals(d.toString(), d.format(label).uppercase(Locale.ENGLISH), DailyRecord.label(k))
            assertEquals(d.toString(), "daily-" + "%04d%02d%02d".format(d.year, d.monthValue, d.dayOfMonth), GhostStore.dailyKey(k))
            assertEquals(d.toString(), d.toEpochDay(), k.epochDay)
            assertEquals(d.toString(), k, Dates.ofEpochDay(d.toEpochDay()))
            assertEquals(d.toString(), d.plusDays(13).toString(), k.plusDays(13).toString())
            n++
        }
        assertEquals(java.time.temporal.ChronoUnit.DAYS.between(first, last).toInt() + 1, n)
        assertEquals(first.toEpochDay(), DailyRecord.FIRST_DAY)
        assertEquals(last.toEpochDay(), DailyRecord.MAX_DAY)
    }

    @Test
    fun `month names and month days match java time`() {
        for (m in 1..12) {
            assertEquals(java.time.Month.of(m).getDisplayName(TextStyle.SHORT, Locale.ENGLISH), Dates.monthShort(m))
        }
        for (d in generateSequence(java.time.LocalDate.of(2028, 1, 1)) { it.plusDays(1).takeIf { n -> n.year == 2028 } }) {
            val jm = java.time.MonthDay.from(d)
            val km = MonthDay.from(kx(d))
            assertEquals(jm.toString(), km.toString())
            for (year in listOf(2026, 2027, 2028, 2100, 2400)) {
                assertEquals("$jm in $year", jm.atYear(year).toString(), km.atYear(year).toString())
            }
            val other = java.time.MonthDay.of(7, 1)
            assertEquals("$jm vs $other", jm.compareTo(other).coerceIn(-1, 1), km.compareTo(MonthDay.of(7, 1)).coerceIn(-1, 1))
        }
        for (e in SeasonEvent.entries) {
            val short = { md: MonthDay -> java.time.MonthDay.of(md.month, md.day).let { it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + it.dayOfMonth } }
            assertEquals(e.id, "${short(e.start)} - ${short(e.end)}", e.dates)
        }
    }

    @Test
    fun `the birthday's last day is what java time worked out`() {
        val end = java.time.MonthDay.from(java.time.MonthDay.of(Launch.BIRTHDAY.month, Launch.BIRTHDAY.day).atYear(2027).plusDays(Launch.BIRTHDAY_DAYS - 1))
        assertEquals(end.toString(), Launch.BIRTHDAY_END.toString())
    }
}
