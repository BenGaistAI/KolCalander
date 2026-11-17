package com.ben.kolcalendar.voice

import com.ben.kolcalendar.reminders.HebrewDurations
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Understands when he wants to be reminded, from spoken Hebrew. Deliberately simple and
 * forgiving: it looks for a few kinds of building blocks anywhere in the sentence and ignores
 * everything else ("תזכיר לי מחר בעשר בבוקר בבקשה" works).
 *
 * Supported:
 *  - relative: "בעוד שעה", "בעוד חצי שעה", "בעוד שעתיים", "בעוד 20 דקות", "בעוד שעה וחצי"
 *  - day: "היום", "מחר", "מחרתיים", "ביום שישי", "בשבת", "הערב", "הלילה"
 *  - time: "בשש", "בשש וחצי", "בעשר ועשרים", "ברבע לשש", "ב-10", "18:30", "בשעה 5"
 *  - part of day: "בבוקר", "בצהריים", "אחרי הצהריים", "בערב", "בלילה"
 *
 * An hour with no part of day ("היום בשש") is resolved to the next sensible time, preferring
 * 7:00-21:59; every result is read back to him for confirmation anyway.
 *
 * Pure Kotlin (no Android), fully unit-tested.
 */
object HebrewTimeParser {

    sealed interface Result {
        /** @param spoken how to read it back: "מחר בעשר בבוקר", "בעוד שעה". */
        data class Ok(val at: LocalDateTime, val spoken: String) : Result
        /** He named a time today that already passed ("היום בתשע" at 10:00). */
        data object InThePast : Result
        data object NotUnderstood : Result
    }

    /** Tries each recognizer alternative; the first one that makes sense wins. */
    fun parse(alternatives: List<String>, now: LocalDateTime): Result {
        var sawPast = false
        for (alt in alternatives) {
            when (val r = parse(alt, now)) {
                is Result.Ok -> return r
                Result.InThePast -> sawPast = true
                Result.NotUnderstood -> Unit
            }
        }
        return if (sawPast) Result.InThePast else Result.NotUnderstood
    }

    fun parse(text: String, now: LocalDateTime): Result {
        val tokens = tokenize(text)
        if (tokens.isEmpty()) return Result.NotUnderstood
        return parseRelative(tokens, now) ?: parseAbsolute(tokens, now)
    }

    // ---------------------------------------------------------------- tokenizing

    fun tokenize(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[\\u0591-\\u05C7]"), "")          // niqqud / cantillation
            .replace(Regex("[\"'׳״]"), "")                     // אחה"צ → אחהצ
            .replace(Regex("(?<=\\p{IsHebrew})(?=\\d)"), " ")  // ב10 → ב 10
            .replace(Regex("(?<=\\d)(?=\\p{IsHebrew})"), " ")
            .replace(Regex("[^\\p{L}\\d:]+"), " ")             // keep 18:30 together
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }

    // ---------------------------------------------------------------- numbers

    private val UNITS = mapOf(
        "אחת" to 1, "אחד" to 1, "שתיים" to 2, "שתים" to 2, "שניים" to 2, "שנים" to 2,
        "שלוש" to 3, "שלושה" to 3, "ארבע" to 4, "ארבעה" to 4, "חמש" to 5, "חמישה" to 5,
        "שש" to 6, "שישה" to 6, "שבע" to 7, "שבעה" to 7, "שמונה" to 8, "תשע" to 9, "תשעה" to 9,
    )
    private val TEN = setOf("עשר", "עשרה")
    private val TENS = mapOf("עשרים" to 20, "שלושים" to 30, "ארבעים" to 40, "חמישים" to 50)

    /**
     * A number written as digits or Hebrew words, starting at words[0] (any ב/ו prefix of
     * the first word already removed). @return value and how many words it used.
     */
    private fun number(words: List<String>): Pair<Int, Int>? {
        val first = words.firstOrNull() ?: return null
        first.toIntOrNull()?.let { return it to 1 }
        val next = words.getOrNull(1)
        TENS[first]?.let { tens ->
            val unit = next?.takeIf { it.startsWith("ו") }?.drop(1)?.let { UNITS[it] }
            return if (unit != null) (tens + unit) to 2 else tens to 1
        }
        UNITS[first]?.let { unit ->
            return if (next in TEN) (unit + 10) to 2 else unit to 1
        }
        if (first in TEN) return 10 to 1
        return null
    }

    // ---------------------------------------------------------------- relative

    private fun parseRelative(t: List<String>, now: LocalDateTime): Result? {
        val i = t.indexOfFirst { it == "בעוד" || it == "עוד" }
        if (i < 0) return null
        val minutes = duration(t, i + 1) ?: return null
        if (minutes <= 0 || minutes > MAX_RELATIVE_MINUTES) return Result.NotUnderstood
        return Result.Ok(now.plusMinutes(minutes.toLong()).truncatedTo(ChronoUnit.MINUTES), "בעוד ${HebrewDurations.duration(minutes)}")
    }

    /** "שעה וחצי", "חצי שעה", "20 דקות", "שעתיים ורבע", "שעה ועשר דקות" → minutes. */
    private fun duration(t: List<String>, start: Int): Int? {
        var k = start
        var total = 0
        var any = false
        while (k < t.size) {
            if (any && !t[k].startsWith("ו")) break
            val first = if (any) t[k].drop(1) else t[k]
            val (minutes, used) = durationPart(t, k, first, continuing = any) ?: break
            total += minutes
            any = true
            k += used
        }
        return if (any) total else null
    }

    private fun durationPart(t: List<String>, k: Int, first: String, continuing: Boolean): Pair<Int, Int>? {
        val second = t.getOrNull(k + 1)
        when (first) {
            "שעה" -> return 60 to 1
            "שעתיים" -> return 120 to 1
            "דקה" -> return 1 to 1
            "יום" -> return 1440 to 1
            "יומיים" -> return 2880 to 1
            "חצי" -> return if (second == "שעה") 30 to 2 else if (continuing) 30 to 1 else null
            "רבע" -> return if (second == "שעה") 15 to 2 else if (continuing) 15 to 1 else null
        }
        val (n, used) = number(listOf(first) + t.drop(k + 1)) ?: return null
        return when (t.getOrNull(k + used)) {
            "שעות", "שעה" -> n * 60 to used + 1
            "דקות", "דקה" -> n to used + 1
            "ימים" -> n * 1440 to used + 1
            else -> if (continuing) n to used else null // "שעה ועשר"
        }
    }

    // ---------------------------------------------------------------- absolute

    private enum class Part(val defaultHour: Int) {
        MORNING(9), NOON(12), AFTERNOON(16), EVENING(19), NIGHT(21);

        fun apply(h: Int): Int = when (this) {
            MORNING -> h
            NOON -> if (h in 1..5) h + 12 else h
            AFTERNOON, EVENING -> if (h < 12) h + 12 else h
            NIGHT -> when (h) {
                in 6..11 -> h + 12
                12 -> 0
                else -> h
            }
        }
    }

    private data class ClockTime(val hour: Int, val minute: Int, val explicit24: Boolean)

    private val WEEKDAYS = mapOf(
        "ראשון" to DayOfWeek.SUNDAY, "שני" to DayOfWeek.MONDAY, "שלישי" to DayOfWeek.TUESDAY,
        "רביעי" to DayOfWeek.WEDNESDAY, "חמישי" to DayOfWeek.THURSDAY, "שישי" to DayOfWeek.FRIDAY,
    )

    private fun parseAbsolute(t: List<String>, now: LocalDateTime): Result {
        val today = now.toLocalDate()
        var date: LocalDate? = null
        var part: Part? = null

        t.forEachIndexed { i, w ->
            val prev = t.getOrNull(i - 1)
            when (w) {
                "היום" -> date = today
                "מחר" -> date = today.plusDays(1)
                "מחרתיים" -> date = today.plusDays(2)
                "הערב" -> { date = today; part = Part.EVENING }
                "הלילה" -> { date = today; part = Part.NIGHT }
                "שבת", "בשבת" -> date = nextWeekday(today, DayOfWeek.SATURDAY)
                "בבוקר", "בוקר" -> part = Part.MORNING
                "בצהריים", "בצהרים", "צהריים", "צהרים" -> part = Part.NOON
                "הצהריים", "הצהרים" -> part = if (prev == "אחר" || prev == "אחרי") Part.AFTERNOON else Part.NOON
                "אחהצ" -> part = Part.AFTERNOON
                "בערב", "ערב" -> part = Part.EVENING
                "בלילה", "לילה" -> part = Part.NIGHT
            }
            if (prev == "ביום" || prev == "יום") WEEKDAYS[w]?.let { date = nextWeekday(today, it) }
        }

        val time = findTime(t)
        if (time == null && part == null && date == null) return Result.NotUnderstood

        val minute = time?.minute ?: 0
        val candidates: List<Int> = when {
            time == null -> listOf(part?.defaultHour ?: DEFAULT_HOUR)
            time.explicit24 -> listOf(time.hour)
            part != null -> listOf(part!!.apply(time.hour))
            time.hour == 12 -> listOf(12)
            time.hour in 1..11 -> listOf(time.hour, time.hour + 12)
            else -> listOf(time.hour)
        }

        fun isFuture(d: LocalDate, h: Int) = LocalDateTime.of(d, LocalTime.of(h, minute)).isAfter(now)

        val day = date
        val (chosenDate, hour) = if (day != null) {
            val options = candidates.filter { day != today || isFuture(day, it) }
            if (options.isEmpty()) return Result.InThePast
            day to choose(options)
        } else {
            // No day said: today if that time is still ahead, otherwise tomorrow.
            val todayOptions = candidates.filter { isFuture(today, it) }
            if (todayOptions.isNotEmpty()) today to choose(todayOptions)
            else today.plusDays(1) to choose(candidates)
        }
        val at = LocalDateTime.of(chosenDate, LocalTime.of(hour, minute))
        return Result.Ok(at, "${dayPhrase(chosenDate, today)} ${HebrewTime.at(hour, minute, alwaysPartOfDay = true)}")
    }

    /** Prefer a daytime hour (7:00-21:59); otherwise the earliest. */
    private fun choose(hours: List<Int>): Int = hours.sorted().let { s -> s.firstOrNull { it in 7..21 } ?: s.first() }

    private fun findTime(t: List<String>): ClockTime? {
        for (i in t.indices) {
            val w = t[i]

            // 18:30
            Regex("^(\\d{1,2}):(\\d{2})$").find(w)?.let { m ->
                val h = m.groupValues[1].toInt()
                val min = m.groupValues[2].toInt()
                if (h in 0..23 && min in 0..59) {
                    return ClockTime(h, min, explicit24 = h >= 13 || h == 0 || m.groupValues[1].startsWith("0"))
                }
            }

            // ברבע לשש / רבע ל-6
            if (w == "ברבע" || w == "רבע") {
                val target = t.getOrNull(i + 1)
                val n = when {
                    target == "ל" -> number(t.drop(i + 2))?.first
                    target != null && target.startsWith("ל") -> number(listOf(target.drop(1)) + t.drop(i + 2))?.first
                    else -> null
                }
                if (n != null && n in 1..24) {
                    val h = if (n == 1) 12 else n - 1
                    return ClockTime(h, 45, explicit24 = n > 12)
                }
            }

            // בשעה 5 / בשעה חמש / ב 10 / בעשר / באחת עשרה
            val hourStart: List<String>? = when {
                w == "בשעה" || w == "ב" -> t.drop(i + 1)
                w.startsWith("ב") && w.length > 1 && number(listOf(w.drop(1)) + t.drop(i + 1)) != null ->
                    listOf(w.drop(1)) + t.drop(i + 1)
                else -> null
            }
            if (hourStart != null) {
                val (h, used) = number(hourStart) ?: continue
                if (h !in 0..23) continue
                val consumedEnd = i + (if (w == "בשעה" || w == "ב") 1 else 0) + used
                val minute = minutesAfter(t, consumedEnd)
                return ClockTime(h, minute, explicit24 = hourStart.first().toIntOrNull()?.let { it >= 13 || it == 0 } ?: false)
            }
        }
        // Last resort: a bare number like "מחר 10".
        for (i in t.indices) {
            val h = t[i].toIntOrNull() ?: continue
            if (h in 0..23) return ClockTime(h, minutesAfter(t, i + 1), explicit24 = h >= 13 || h == 0)
        }
        return null
    }

    /** "וחצי", "ורבע", "ועשרים", "ועשרים וחמש", "ו 10" after the hour; 0 if none. */
    private fun minutesAfter(t: List<String>, i: Int): Int {
        val w = t.getOrNull(i) ?: return 0
        if (w == "וחצי") return 30
        if (w == "ורבע") return 15
        val words = when {
            w == "ו" -> t.drop(i + 1)
            w.startsWith("ו") && w.length > 1 -> listOf(w.drop(1)) + t.drop(i + 1)
            else -> return 0
        }
        val m = number(words)?.first ?: return 0
        return if (m in 1..59) m else 0
    }

    // ---------------------------------------------------------------- read-back

    private val WEEKDAY_NAMES = mapOf(
        DayOfWeek.SUNDAY to "ביום ראשון", DayOfWeek.MONDAY to "ביום שני", DayOfWeek.TUESDAY to "ביום שלישי",
        DayOfWeek.WEDNESDAY to "ביום רביעי", DayOfWeek.THURSDAY to "ביום חמישי", DayOfWeek.FRIDAY to "ביום שישי",
        DayOfWeek.SATURDAY to "בשבת",
    )

    fun dayPhrase(date: LocalDate, today: LocalDate): String =
        when (val diff = ChronoUnit.DAYS.between(today, date)) {
            0L -> "היום"
            1L -> "מחר"
            2L -> "מחרתיים"
            in 3L..6L -> WEEKDAY_NAMES.getValue(date.dayOfWeek)
            7L -> "${WEEKDAY_NAMES.getValue(date.dayOfWeek)} הבא"
            else -> "בתאריך ${date.dayOfMonth} ב${date.monthValue}"
        }

    /** The coming [day]; if today is that day, next week's. */
    private fun nextWeekday(today: LocalDate, day: DayOfWeek): LocalDate {
        var d = today.plusDays(1)
        while (d.dayOfWeek != day) d = d.plusDays(1)
        return d
    }

    private const val DEFAULT_HOUR = 9
    private const val MAX_RELATIVE_MINUTES = 7 * 24 * 60
}
