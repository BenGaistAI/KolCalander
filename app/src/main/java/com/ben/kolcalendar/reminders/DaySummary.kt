package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.data.calendar.CalendarEvent
import com.ben.kolcalendar.voice.HebrewTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * One thing on his schedule: a calendar event or one of his own voice memos
 * (memos have an [audioPath] and are announced as "תזכורת שהקלטת", then played).
 */
data class AgendaItem(
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val allDay: Boolean = false,
    val audioPath: String? = null,
    /** One of his own voice reminders (text or recording), not a calendar event. */
    val isMemoItem: Boolean = audioPath != null,
    /** Set for his memos, so they can be deleted or moved. */
    val memoId: Long? = null,
    /** Set for calendar events, so they can be silenced. */
    val eventId: Long? = null,
)

fun CalendarEvent.toAgendaItem() = AgendaItem(title, beginMillis, endMillis, allDay, eventId = eventId)

/**
 * Pure logic: turns a day's agenda into spoken Hebrew. Used by the morning summary and
 * by answers to "מה יש לי היום / מחר".
 */
object DaySummary {

    /** Placeholder text stored for a scheduled summary; the real text is built when it rings. */
    const val MORNING_PLACEHOLDER = "סיכום בוקר"

    /** How a voice memo is named in lists ("בשלוש תזכורת שהקלטת"). */
    const val MEMO_TITLE = "תזכורת שהקלטת"

    /**
     * Items on [day] in time order, all-day ones first. Timed items that already ended
     * before [notBefore] are left out (no point telling him about 7:00 at 8:00).
     */
    fun itemsOn(items: List<AgendaItem>, day: LocalDate, zone: ZoneId, notBefore: Long = Long.MIN_VALUE): List<AgendaItem> {
        val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val allDay = items.filter { it.allDay && it.coversDate(day) }
        val timed = items.filter {
            !it.allDay && it.beginMillis < dayEnd && it.endMillis > dayStart && it.endMillis > notBefore
        }
        return allDay.sortedBy { it.title } + timed.sortedBy { it.beginMillis }.distinctBy { it.title to it.beginMillis }
    }

    /** "בעשר תור לרופא" / "תור לרופא, כל היום". */
    fun item(item: AgendaItem, zone: ZoneId): String {
        val title = item.title.trim().ifEmpty { "אירוע" }
        if (item.allDay) return "$title, כל היום"
        val t = Instant.ofEpochMilli(item.beginMillis).atZone(zone).toLocalTime()
        return "${HebrewTime.at(t.hour, t.minute)} $title"
    }

    /** "היום יש לך: בעשר תור לרופא, בשלוש ביקור של בן." or "היום אין לך שום דבר מתוכנן." */
    fun dayPlan(dayWord: String, items: List<AgendaItem>, zone: ZoneId): String =
        if (items.isEmpty()) "$dayWord אין לך שום דבר מתוכנן."
        else "$dayWord יש לך: ${items.joinToString(", ") { item(it, zone) }}."

    fun greeting(hour: Int): String = when (hour) {
        in 4..11 -> "בוקר טוב"
        in 12..16 -> "צהריים טובים"
        else -> "ערב טוב"
    }

    /** The morning summary sentence for the day containing [now]. */
    fun morningText(items: List<AgendaItem>, now: Long, zone: ZoneId): String {
        val local = Instant.ofEpochMilli(now).atZone(zone)
        val today = itemsOn(items, local.toLocalDate(), zone, notBefore = now)
        return "${greeting(local.hour)}. ${dayPlan("היום", today, zone)}"
    }

    /**
     * All-day instances are stored in UTC (midnight to midnight), not in local time,
     * so the date has to be read in UTC.
     */
    private fun AgendaItem.coversDate(day: LocalDate): Boolean {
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
