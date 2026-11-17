package com.ben.kolcalendar.data.calendar

/**
 * One occurrence of an event from the shared Google Calendar.
 * (Read from CalendarContract in phase 3; recurring events produce one instance each.)
 */
data class CalendarEvent(
    /** CalendarContract event id. Together with [beginMillis] it identifies one occurrence. */
    val eventId: Long,
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
)
