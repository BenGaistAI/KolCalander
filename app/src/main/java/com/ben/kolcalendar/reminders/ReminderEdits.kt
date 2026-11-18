package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.voice.DayPart
import com.ben.kolcalendar.voice.HebrewTime
import com.ben.kolcalendar.voice.HebrewTimeParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Pure logic for deleting / moving reminders by voice. No Android, unit-tested. */
object ReminderEdits {

    /** At most this many are offered one by one ("בדיקת דם בעשר? כן או לא"). */
    const val MAX_OFFERED = 5

    /**
     * Which upcoming items he probably means.
     *  - words ("בדיקת הדם") → best title matches
     *  - a day ("של מחר"), optionally part of it ("של מחר בבוקר") → items then
     *  - neither ("תמחק את התזכורת") → his own reminders
     */
    fun candidates(
        items: List<AgendaItem>,
        keywords: List<String>,
        date: LocalDate?,
        part: DayPart?,
        now: Long,
        zone: ZoneId,
    ): List<AgendaItem> {
        var c = items.filter { if (it.allDay) it.endMillis > now else it.beginMillis > now }
        if (date != null) c = DaySummary.itemsOn(c, date, zone)
        if (part != null) c = c.filter { !it.allDay && part.contains(Instant.ofEpochMilli(it.beginMillis).atZone(zone).hour) }
        if (keywords.isNotEmpty()) {
            val scored = c.map { it to Answers.matchScore(it.title, keywords) }.filter { it.second > 0 }
            val best = scored.maxOfOrNull { it.second } ?: return emptyList()
            c = scored.filter { it.second == best }.map { it.first }
        } else if (date == null) {
            c = c.filter { it.isMemoItem }
        }
        return c.sortedBy { it.beginMillis }.take(MAX_OFFERED)
    }

    /** "בדיקת דם, מחר בעשר בבוקר" / "תור לרופא, ביום שלישי, עשרים וארבעה בנובמבר, בעשר בבוקר". */
    fun describe(item: AgendaItem, now: Long, zone: ZoneId): String {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val title = item.title.trim().ifEmpty { "אירוע" }
        if (item.allDay) {
            val d = Instant.ofEpochMilli(item.beginMillis).atZone(ZoneOffset.UTC).toLocalDate()
            return "$title, ${HebrewTimeParser.dayPhrase(d, today)}, כל היום"
        }
        val t = Instant.ofEpochMilli(item.beginMillis).atZone(zone)
        val day = HebrewTimeParser.dayPhrase(t.toLocalDate(), today)
        val sep = if (day.contains(',')) ", " else " "
        return "$title, $day$sep${HebrewTime.at(t.hour, t.minute, alwaysPartOfDay = true)}"
    }
}
