package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.data.calendar.CalendarEvent
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class DaySummaryTest {

    private val zone = ZoneId.of("Asia/Jerusalem")
    private val day = LocalDate.of(2026, 11, 18)

    private fun at(h: Int, m: Int = 0, date: LocalDate = day) =
        LocalDateTime.of(date, java.time.LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()

    private fun timed(id: Long, title: String, h: Int, m: Int = 0, date: LocalDate = day) =
        CalendarEvent(id, title, at(h, m, date), at(h, m, date) + 3_600_000, allDay = false).toAgendaItem()

    /** All-day instances are stored as UTC midnight to UTC midnight. */
    private fun allDay(id: Long, title: String, date: LocalDate = day) = AgendaItem(
        title,
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        allDay = true,
    )

    @Test
    fun morningSummaryMatchesSpecExample() {
        val events = listOf(timed(2, "ביקור של בן", 15), timed(1, "תור לרופא", 10))
        assertEquals(
            "בוקר טוב. היום יש לך: בעשר תור לרופא, בשלוש ביקור של בן.",
            DaySummary.morningText(events, at(8), zone),
        )
    }

    @Test
    fun emptyDay() {
        assertEquals("בוקר טוב. היום אין לך שום דבר מתוכנן.", DaySummary.morningText(emptyList(), at(8), zone))
    }

    @Test
    fun otherDaysAndFinishedEventsAreLeftOut() {
        val events = listOf(
            timed(1, "ארוחת בוקר", 6),                         // ended at 7:00, before an 8:00 summary
            timed(2, "מחר", 10, date = day.plusDays(1)),
            timed(3, "אתמול", 10, date = day.minusDays(1)),
            timed(4, "תור לרופא", 11),
        )
        assertEquals("בוקר טוב. היום יש לך: באחת עשרה תור לרופא.", DaySummary.morningText(events, at(8), zone))
    }

    @Test
    fun allDayEventsComeFirst() {
        val events = listOf(timed(1, "תור לרופא", 10), allDay(2, "יום הולדת לשרה"))
        assertEquals(
            "בוקר טוב. היום יש לך: יום הולדת לשרה, כל היום, בעשר תור לרופא.",
            DaySummary.morningText(events, at(8), zone),
        )
    }

    @Test
    fun allDayEventOfNeighbourDayIsNotToday() {
        val events = listOf(allDay(1, "אתמול", day.minusDays(1)), allDay(2, "מחר", day.plusDays(1)))
        assertEquals("בוקר טוב. היום אין לך שום דבר מתוכנן.", DaySummary.morningText(events, at(8), zone))
    }

    @Test
    fun eveningEventSaysEvening() {
        assertEquals(
            "היום יש לך: בשבע בערב קונצרט.",
            DaySummary.dayPlan("היום", listOf(timed(1, "קונצרט", 19)), zone),
        )
    }

    @Test
    fun greetingFollowsTimeOfDay() {
        assertEquals("בוקר טוב", DaySummary.greeting(8))
        assertEquals("צהריים טובים", DaySummary.greeting(13))
        assertEquals("ערב טוב", DaySummary.greeting(20))
    }

    @Test
    fun morningScheduleTodayOrTomorrow() {
        val eight = 8 * 60
        val before = MorningSchedule.next(at(7), eight, zone)
        assertEquals(day, before.date)
        assertEquals(at(8), before.triggerAtMillis)
        assertEquals("morning:2026-11-18", before.key)

        val after = MorningSchedule.next(at(8), eight, zone) // exactly 8:00 → already passed
        assertEquals(day.plusDays(1), after.date)
        assertEquals(at(8, date = day.plusDays(1)), after.triggerAtMillis)
    }
}
