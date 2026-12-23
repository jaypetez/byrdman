package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn

/**
 * The calendar bits the menus use, in common Kotlin (#29): `kotlinx-datetime` in place of
 * `java.time`, which is JVM-only. Day and month names are written out here, because
 * kotlinx-datetime has no `DateTimeFormatter` or `TextStyle`: they are the English short names
 * `java.time` printed with `Locale.ENGLISH` ("Thu", "Nov"), so every label reads as before
 * (`DatesJvmTest` compares them with `java.time` over every day of the years the game runs in).
 */
object Dates {
    /** The names' keys in the string table (#17): `month_short_1` to `_12`, `day_short_1` (Monday) to `_7`. */
    private val MONTHS = List(12) { "month_short_${it + 1}" }
    private val DAYS = List(7) { "day_short_${it + 1}" }

    /** Today on the phone's calendar, in its time zone (`LocalDate.now()`). */
    fun today(): LocalDate = Clock.System.todayIn(TimeZoneContext.System.currentTimeZone())

    /** "Nov" for 11: the English short month name (`TextStyle.SHORT`, `Locale.ENGLISH`). */
    fun monthShort(month: Int): String = Text[MONTHS[month - 1]]

    /** "Thu": the English short day name (`EEE`, `Locale.ENGLISH`) of [date]. */
    fun dayShort(date: LocalDate): String = Text[DAYS[date.dayOfWeek.ordinal]]

    /** The date [epochDay] days after 1970-01-01 (`LocalDate.ofEpochDay`). */
    fun ofEpochDay(epochDay: Long): LocalDate = LocalDate.fromEpochDays(epochDay)

    /** True in a leap year of the proleptic Gregorian calendar, as `java.time` counts them. */
    fun isLeap(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
}

/** Days since 1970-01-01 (`LocalDate.toEpochDay`). */
val LocalDate.epochDay: Long get() = toEpochDays()

/** The month as 1 to 12 (`LocalDate.getMonthValue`). */
val LocalDate.monthValue: Int get() = month.number

/** The date [days] later (`LocalDate.plusDays`). */
fun LocalDate.plusDays(days: Long): LocalDate = plus(days, DateTimeUnit.DAY)

/**
 * A day of the year with no year: `java.time.MonthDay`, which kotlinx-datetime has no match for.
 * Ordered through the year (Jan 1 first). [atYear] puts Feb 29 on Feb 28 in a year with no leap day,
 * as `MonthDay.atYear` does.
 */
data class MonthDay(val month: Int, val day: Int) : Comparable<MonthDay> {
    init {
        require(month in 1..12) { "month $month" }
        require(day in 1..maxDays(month)) { "day $day of month $month" }
    }

    override fun compareTo(other: MonthDay): Int = if (month != other.month) month.compareTo(other.month) else day.compareTo(other.day)

    fun atYear(year: Int): LocalDate = LocalDate(year, month, if (month == 2 && day == 29 && !Dates.isLeap(year)) 28 else day)

    /** `--10-15`, as `MonthDay.toString` prints. */
    override fun toString(): String = "--" + month.toString().padStart(2, '0') + "-" + day.toString().padStart(2, '0')

    companion object {
        fun of(month: Int, day: Int) = MonthDay(month, day)
        fun from(date: LocalDate) = MonthDay(date.monthValue, date.day)
        private fun maxDays(month: Int) = when (month) {
            2 -> 29
            4, 6, 9, 11 -> 30
            else -> 31
        }
    }
}
