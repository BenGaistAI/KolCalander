package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.data.calendar.CalendarEvent

/**
 * Pure logic: which alarms should exist for a set of calendar events.
 * No Android dependencies, so it is fully unit-tested.
 */
object ReminderPlanner {

    /** Default: one reminder an hour before, one at the event time. */
    val DEFAULT_OFFSETS_MINUTES = listOf(60, 0)

    /**
     * @param offsetsMinutes how many minutes before each event to remind (0 = at the event time).
     * @param now alarms whose time already passed are not planned.
     */
    fun planEventAlarms(
        events: List<CalendarEvent>,
        offsetsMinutes: List<Int>,
        now: Long,
    ): List<PlannedAlarm> =
        events
            .filterNot { it.allDay } // all-day events are only mentioned in the morning summary
            .flatMap { event ->
                offsetsMinutes.distinct().filter { it >= 0 }.mapNotNull { offset ->
                    val trigger = event.beginMillis - offset * MINUTE
                    if (trigger <= now) return@mapNotNull null
                    PlannedAlarm(
                        key = eventKey(event, offset),
                        kind = AlarmKind.EVENT,
                        triggerAtMillis = trigger,
                        spokenText = eventPhrase(event.title, offset),
                        sourceId = event.eventId,
                    )
                }
            }
            .sortedBy { it.triggerAtMillis }

    fun eventKey(event: CalendarEvent, offsetMinutes: Int) =
        "event:${event.eventId}:${event.beginMillis}:$offsetMinutes"

    /** "בעוד שעה יש לך תור לרופא" / "עכשיו יש לך תור לרופא". */
    fun eventPhrase(title: String, offsetMinutes: Int): String {
        val what = title.trim().ifEmpty { "אירוע" }
        return "${HebrewDurations.untilPhrase(offsetMinutes)} יש לך $what"
    }

    private const val MINUTE = 60_000L
}

/** Hebrew phrases for "in N minutes". */
object HebrewDurations {

    fun untilPhrase(minutes: Int): String = when {
        minutes <= 0 -> "עכשיו"
        else -> "בעוד ${duration(minutes)}"
    }

    /** 60 → "שעה", 30 → "חצי שעה", 90 → "שעה וחצי", 45 → "45 דקות", 180 → "3 שעות". */
    fun duration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        val hours = when (h) {
            0 -> null
            1 -> "שעה"
            2 -> "שעתיים"
            else -> "$h שעות"
        }
        return when {
            hours == null -> when (m) {
                1 -> "דקה"
                15 -> "רבע שעה"
                30 -> "חצי שעה"
                else -> "$m דקות"
            }
            m == 0 -> hours
            m == 15 -> "$hours ורבע"
            m == 30 -> "$hours וחצי"
            m == 1 -> "$hours ודקה"
            else -> "$hours ו-$m דקות"
        }
    }
}
