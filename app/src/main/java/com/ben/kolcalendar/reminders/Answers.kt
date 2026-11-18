package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.voice.DayPart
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

    /**
     * One day, optionally narrowed to part of it: "מחר בבוקר יש לך: בתשע תור לרופא."
     * Today only counts what's still ahead.
     */
    fun dayPart(date: LocalDate, part: DayPart, items: List<AgendaItem>, now: Long, zone: ZoneId): List<SpokenPart> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val notBefore = if (date == today) now else Long.MIN_VALUE
        val inPart = DaySummary.itemsOn(items, date, zone, notBefore).filter { !it.allDay && part.contains(hourOf(it, zone)) }
        val label = when {
            date == today && part == DayPart.EVENING -> "הערב"
            date == today && part == DayPart.NIGHT -> "הלילה"
            else -> "${HebrewTimeParser.dayPhrase(date, today)} ${part.word}"
        }
        return day(label, inPart, zone)
    }

    /** "אתמול היה לך: בעשר תור לרופא." — helps him remember what already happened. */
    fun pastDay(date: LocalDate, items: List<AgendaItem>, now: Long, zone: ZoneId): List<SpokenPart> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val word = when (date) {
            today -> "היום"
            today.minusDays(1) -> "אתמול"
            today.minusDays(2) -> "שלשום"
            else -> "${HebrewTimeParser.weekdayPhrase(date)}, ${HebrewTime.masculineNumber(date.dayOfMonth)} ב${HebrewTime.MONTHS[date.monthValue - 1]}"
        }
        val dayItems = DaySummary.itemsOn(items, date, zone)
        val text = if (dayItems.isEmpty()) "$word לא היה לך שום דבר מתוכנן."
        else "$word היה לך: ${dayItems.joinToString(", ") { DaySummary.item(it, zone) }}."
        return listOf(SpokenPart.Say(text))
    }

    /**
     * A period, grouped by day: "השבוע יש לך: היום: בשש בערב קונצרט. ביום שישי: בעשר תור לרופא."
     * Long lists end with "ועוד 3 דברים" so he isn't buried in speech.
     */
    fun range(label: String, from: LocalDate, to: LocalDate, items: List<AgendaItem>, now: Long, zone: ZoneId): List<SpokenPart> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }
            .map { d -> d to DaySummary.itemsOn(items, d, zone, notBefore = if (d == today) now else Long.MIN_VALUE) }
            .filter { it.second.isNotEmpty() }
            .toList()
        if (days.isEmpty()) return listOf(SpokenPart.Say("$label אין לך שום דבר מתוכנן."))

        var spoken = 0
        val parts = mutableListOf<String>()
        for ((d, dayItems) in days) {
            if (spoken >= MAX_LISTED) break
            val take = dayItems.take(MAX_LISTED - spoken)
            spoken += take.size
            parts += "${rangeDayLabel(d, today)}: ${take.joinToString(", ") { DaySummary.item(it, zone) }}"
        }
        val total = days.sumOf { it.second.size }
        val more = total - spoken
        val tail = when {
            more <= 0 -> ""
            more == 1 -> " ועוד דבר אחד."
            else -> " ועוד $more דברים."
        }
        return listOf(SpokenPart.Say("$label יש לך: ${parts.joinToString(". ")}.$tail"))
    }

    /** "מתי התור לרופא?" → the soonest upcoming item whose title matches best. */
    fun find(keywords: List<String>, upcoming: List<AgendaItem>, now: Long, zone: ZoneId): List<SpokenPart> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val best = upcoming
            .filter { if (it.allDay) it.endMillis > now else it.beginMillis > now }
            .map { it to matchScore(it.title, keywords) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<AgendaItem, Int>> { it.second }.thenBy { it.first.beginMillis })
            .firstOrNull()?.first
            ?: return listOf(SpokenPart.Say("לא מצאתי ביומן משהו כזה בחודשיים הקרובים."))

        val title = best.title.trim().ifEmpty { "אירוע" }
        val at = Instant.ofEpochMilli(best.beginMillis).atZone(zone)
        if (best.allDay) {
            return listOf(SpokenPart.Say("$title: ${HebrewTimeParser.dayPhrase(at.withZoneSameInstant(java.time.ZoneOffset.UTC).toLocalDate(), today, includeDate = true)}, כל היום."))
        }
        val dayWords = HebrewTimeParser.dayPhrase(at.toLocalDate(), today, includeDate = true)
        val minutes = ceil((best.beginMillis - now) / 60_000.0).toInt()
        val soon = if (minutes in 1 until SOON_MINUTES) " כלומר בעוד ${HebrewDurations.duration(minutes)}." else ""
        return listOf(SpokenPart.Say("$title: $dayWords, ${HebrewTime.at(at.hour, at.minute, alwaysPartOfDay = true)}.$soon"))
    }

    /** "מה התזכורות שלי?" — the reminders he added himself, soonest first. */
    fun reminders(memos: List<AgendaItem>, now: Long, zone: ZoneId): List<SpokenPart> {
        val upcoming = memos.filter { it.beginMillis > now }.sortedBy { it.beginMillis }
        if (upcoming.isEmpty()) return listOf(SpokenPart.Say("אין לך תזכורות שהוספת."))
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val listed = upcoming.take(MAX_LISTED).joinToString(", ") { m ->
            val t = Instant.ofEpochMilli(m.beginMillis).atZone(zone)
            "${rangeDayLabel(t.toLocalDate(), today)} ${HebrewTime.at(t.hour, t.minute)} ${m.title}"
        }
        val more = upcoming.size - MAX_LISTED
        val tail = if (more > 0) " ועוד $more." else ""
        val opening = if (upcoming.size == 1) "יש לך תזכורת אחת:" else "התזכורות שלך:"
        return listOf(SpokenPart.Say("$opening $listed.$tail")) + recordings(upcoming.take(MAX_LISTED), zone)
    }

    /** Short day names inside lists: "היום", "מחר", "ביום שישי", then the full date beyond a week. */
    private fun rangeDayLabel(d: LocalDate, today: LocalDate): String =
        when (java.time.temporal.ChronoUnit.DAYS.between(today, d)) {
            0L -> "היום"
            1L -> "מחר"
            in 2L..6L -> HebrewTimeParser.weekdayPhrase(d)
            else -> HebrewTimeParser.dayPhrase(d, today)
        }

    /**
     * How well a title matches the words he used, forgiving prefixes and endings:
     * "התור" ~ "תור", "לרופא" ~ "רופא", "בדיקה" ~ "בדיקת", "הדם" ~ "דם".
     */
    fun matchScore(title: String, keywords: List<String>): Int {
        val titleForms = HebrewTimeParser.tokenize(title).flatMap(::forms).toSet()
        return keywords.count { k ->
            forms(k).any { kf -> titleForms.any { tf -> tf == kf || sameStem(kf, tf) } }
        }
    }

    private fun sameStem(a: String, b: String): Boolean {
        val n = minOf(a.length, b.length, 4)
        return n >= 3 && a.take(n) == b.take(n)
    }

    /** A word plus the word without a one-letter prefix (ה, ל, ב, ו, ש). */
    private fun forms(word: String): List<String> =
        if (word.length > 3 && word[0] in "הלבוש") listOf(word, word.drop(1)) else listOf(word)

    private fun hourOf(item: AgendaItem, zone: ZoneId) = Instant.ofEpochMilli(item.beginMillis).atZone(zone).hour

    fun time(now: LocalDateTime): List<SpokenPart> =
        listOf(SpokenPart.Say("השעה עכשיו ${HebrewTime.clock(now.hour, now.minute)} ${HebrewTime.partOfDay(now.hour)}."))

    fun date(today: LocalDate): List<SpokenPart> {
        val dayName = if (today.dayOfWeek == DayOfWeek.SATURDAY) "שבת" else "יום ${WEEKDAY[today.dayOfWeek]}"
        return listOf(SpokenPart.Say("היום $dayName, ${today.dayOfMonth} ב${HebrewTime.MONTHS[today.monthValue - 1]}."))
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
    /** More than this in one answer is too much to listen to. */
    private const val MAX_LISTED = 10

    private val WEEKDAY = mapOf(
        DayOfWeek.SUNDAY to "ראשון", DayOfWeek.MONDAY to "שני", DayOfWeek.TUESDAY to "שלישי",
        DayOfWeek.WEDNESDAY to "רביעי", DayOfWeek.THURSDAY to "חמישי", DayOfWeek.FRIDAY to "שישי",
    )
}
