package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.data.calendar.CalendarEvent
import com.ben.kolcalendar.voice.HebrewTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Pure logic: turns a day's events into spoken Hebrew. Used by the morning summary and
 * (phase 5) by answers to "מה יש לי היום / מחר".
 */
object DaySummary {

    /** Placeholder text stored for a scheduled summary; the real text is built when it rings. */
    const val MORNING_PLACEHOLDER = "סיכום בוקר"

    /**
     * Events on [day] in time order, all-day ones first. Timed events that already ended
     * before [notBefore] are left out (no point telling him about 7:00 at 8:00).
     */
    fun eventsOn(events: List<CalendarEvent>, day: LocalDate, zone: ZoneId, notBefore: Long = Long.MIN_VALUE): List<CalendarEvent> {
        val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val allDay = events.filter { it.allDay && it.coversDate(day) }
        val timed = events.filter {
            !it.allDay && it.beginMillis < dayEnd && it.endMillis > dayStart && it.endMillis > notBefore
        }
        return allDay.sortedBy { it.title } + timed.sortedBy { it.beginMillis }.distinctBy { it.eventId to it.beginMillis }
    }

    /** "בעשר תור לרופא" / "תור לרופא, כל היום". */
    fun item(event: CalendarEvent, zone: ZoneId): String {
        val title = event.title.trim().ifEmpty { "אירוע" }
        if (event.allDay) return "$title, כל היום"
        val t = Instant.ofEpochMilli(event.beginMillis).atZone(zone).toLocalTime()
        return "${HebrewTime.at(t.hour, t.minute)} $title"
    }

    /** "היום יש לך: בעשר תור לרופא, בשלוש ביקור של בן." or "היום אין לך שום דבר מתוכנן." */
    fun dayPlan(dayWord: String, events: List<CalendarEvent>, zone: ZoneId): String =
        if (events.isEmpty()) "$dayWord אין לך שום דבר מתוכנן."
        else "$dayWord יש לך: ${events.joinToString(", ") { item(it, zone) }}."

    fun greeting(hour: Int): String = when (hour) {
        in 4..11 -> "בוקר טוב"
        in 12..16 -> "צהריים טובים"
        else -> "ערב טוב"
    }

    /** The full morning summary for the day containing [now]. */
    fun morningText(events: List<CalendarEvent>, now: Long, zone: ZoneId): String {
        val local = Instant.ofEpochMilli(now).atZone(zone)
        val today = eventsOn(events, local.toLocalDate(), zone, notBefore = now)
        return "${greeting(local.hour)}. ${dayPlan("היום", today, zone)}"
    }

    /**
     * All-day instances are stored in UTC (midnight to midnight), not in local time,
     * so the date has to be read in UTC.
     */
    private fun CalendarEvent.coversDate(day: LocalDate): Boolean {
        val start = Instant.ofEpochMilli(beginMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val endExclusive = Instant.ofEpochMilli(endMillis).atZone(ZoneOffset.UTC).toLocalDate()
        return !day.isBefore(start) && (day.isBefore(endExclusive) || (start == endExclusive && day == start))
    }
}

/** When the next morning summary should ring. */
object MorningSchedule {

    data class Next(val date: LocalDate, val triggerAtMillis: Long) {
        val key get() = "morning:$date"
    }

    /** Today at [minuteOfDay] if that's still ahead, otherwise tomorrow. */
    fun next(now: Long, minuteOfDay: Int, zone: ZoneId): Next {
        val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val todayAt = today.atTime(time).atZone(zone).toInstant().toEpochMilli()
        return if (todayAt > now) Next(today, todayAt)
        else {
            val tomorrow = today.plusDays(1)
            Next(tomorrow, tomorrow.atTime(time).atZone(zone).toInstant().toEpochMilli())
        }
    }
}
