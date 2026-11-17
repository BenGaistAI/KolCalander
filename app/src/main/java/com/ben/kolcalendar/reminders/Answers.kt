package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.voice.HebrewTime
import com.ben.kolcalendar.voice.HebrewTimeParser
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil

/** Something to say or play, in order. Answers mix speech with his own recordings. */
sealed interface SpokenPart {
    data class Say(val text: String) : SpokenPart
    data class Play(val audioPath: String) : SpokenPart
}

/** Joins only the spoken text, e.g. for showing on the alarm screen. */
fun List<SpokenPart>.textOnly(): String = filterIsInstance<SpokenPart.Say>().joinToString(" ") { it.text }

/** Pure logic: builds spoken answers. No Android, fully unit-tested. */
object Answers {

    /**
     * "מה יש לי היום?": what's still ahead today.
     * @param todaysItems everything on today's agenda, including what's already over.
     */
    fun today(todaysItems: List<AgendaItem>, now: Long, zone: ZoneId): List<SpokenPart> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val all = DaySummary.itemsOn(todaysItems, today, zone)
        val remaining = DaySummary.itemsOn(todaysItems, today, zone, notBefore = now)
        if (remaining.isEmpty() && all.isNotEmpty()) return listOf(SpokenPart.Say("היום לא נשאר לך שום דבר נוסף מתוכנן."))
        return day("היום", remaining, zone)
    }

    /** "מה יש לי מחר?" and other days. */
    fun day(dayWord: String, items: List<AgendaItem>, zone: ZoneId): List<SpokenPart> =
        listOf(SpokenPart.Say(DaySummary.dayPlan(dayWord, items, zone))) + recordings(items, zone)

    /** The morning summary, followed by any recordings he made for today. */
    fun morning(todaysItems: List<AgendaItem>, now: Long, zone: ZoneId): List<SpokenPart> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val remaining = DaySummary.itemsOn(todaysItems, today, zone, notBefore = now)
        return listOf(SpokenPart.Say(DaySummary.morningText(todaysItems, now, zone))) + recordings(remaining, zone)
    }

    /** "מה הדבר הבא?": the next timed item, with "in how long" when it's soon. */
    fun next(upcoming: List<AgendaItem>, now: Long, zone: ZoneId): List<SpokenPart> {
        val item = upcoming.filter { !it.allDay && it.beginMillis > now }.minByOrNull { it.beginMillis }
            ?: return listOf(SpokenPart.Say("אין לך שום דבר מתוכנן בשבוע הקרוב."))
        val at = Instant.ofEpochMilli(item.beginMillis).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val title = item.title.trim().ifEmpty { "אירוע" }
        val whenText = "${HebrewTimeParser.dayPhrase(at.toLocalDate(), today)} ${HebrewTime.at(at.hour, at.minute, alwaysPartOfDay = true)}"
        val minutes = ceil((item.beginMillis - now) / 60_000.0).toInt()
        val soon = if (minutes in 1 until SOON_MINUTES) " כלומר בעוד ${HebrewDurations.duration(minutes)}." else ""
        return listOf(SpokenPart.Say("הדבר הבא שלך: $whenText, $title.$soon")) + recordings(listOf(item), zone)
    }

    fun time(now: LocalDateTime): List<SpokenPart> =
        listOf(SpokenPart.Say("השעה עכשיו ${HebrewTime.clock(now.hour, now.minute)} ${HebrewTime.partOfDay(now.hour)}."))

    fun date(today: LocalDate): List<SpokenPart> {
        val dayName = if (today.dayOfWeek == DayOfWeek.SATURDAY) "שבת" else "יום ${WEEKDAY[today.dayOfWeek]}"
        return listOf(SpokenPart.Say("היום $dayName, ${today.dayOfMonth} ב${MONTH[today.monthValue - 1]}."))
    }

    /**
     * After naming his memos in the list, play them so he hears what they were about:
     * "ההקלטה שלך:" ▶ (one) or "ההקלטות שלך: בעשר: ▶ בשלוש: ▶" (several).
     */
    fun recordings(items: List<AgendaItem>, zone: ZoneId): List<SpokenPart> {
        val memos = items.filter { it.audioPath != null }
        if (memos.isEmpty()) return emptyList()
        if (memos.size == 1) return listOf(SpokenPart.Say("ההקלטה שלך:"), SpokenPart.Play(memos[0].audioPath!!))
        return listOf(SpokenPart.Say("ההקלטות שלך:")) + memos.flatMap { memo ->
            val t = Instant.ofEpochMilli(memo.beginMillis).atZone(zone)
            listOf(SpokenPart.Say("${HebrewTime.at(t.hour, t.minute)}:"), SpokenPart.Play(memo.audioPath!!))
        }
    }

    private const val SOON_MINUTES = 3 * 60

    private val WEEKDAY = mapOf(
        DayOfWeek.SUNDAY to "ראשון", DayOfWeek.MONDAY to "שני", DayOfWeek.TUESDAY to "שלישי",
        DayOfWeek.WEDNESDAY to "רביעי", DayOfWeek.THURSDAY to "חמישי", DayOfWeek.FRIDAY to "שישי",
    )
    private val MONTH = listOf(
        "ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני",
        "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר",
    )
}
