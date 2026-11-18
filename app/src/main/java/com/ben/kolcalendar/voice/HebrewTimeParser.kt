package com.ben.kolcalendar.voice

import com.ben.kolcalendar.reminders.HebrewDurations
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Understands when he wants to be reminded, from spoken Hebrew. Deliberately forgiving: it looks
 * for a few kinds of building blocks anywhere in the sentence and ignores everything else
 * ("תזכיר לי מחר בעשר בבוקר בבקשה" works).
 *
 * Supported:
 *  - relative time: "בעוד שעה", "בעוד חצי שעה", "בעוד שעתיים", "בעוד 20 דקות", "בעוד שעה וחצי"
 *  - relative days: "בעוד יומיים", "בעוד 3 ימים", "בעוד שבוע", "בעוד שבועיים", "בעוד חודש"
 *  - named days: "היום", "מחר", "מחרתיים", "ביום שישי", "בשבת", "הערב", "הלילה",
 *    "בשבוע הבא", "ביום שלישי בשבוע הבא"
 *  - dates: "21/11", "21.11.2027", "ב-21 בנובמבר", "בעשרים ואחד בנובמבר", "הראשון בדצמבר",
 *    "ב-25 לחודש", "ב-5 בחודש הבא"
 *  - time: "בשש", "בשש וחצי", "בעשר ועשרים", "ברבע לשש", "ב-10", "18:30", "בשעה 5"
 *  - part of day: "בבוקר", "בצהריים", "אחרי הצהריים", "בערב", "בלילה"
 *
 * A day without a time means 9:00. An hour with no part of day ("היום בשש") is resolved to the
 * next sensible time, preferring 7:00-21:59. Every result is read back for confirmation anyway.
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
        val today = now.toLocalDate()
        // Date parts are taken out of the sentence first, so "ב-21/11 בעשר" doesn't read 21 as an hour.
        relativeDate(tokens, today)?.let { (date, rest) -> return parseAbsolute(rest, now, date) }
        parseRelativeTime(tokens, now)?.let { return it }
        explicitDate(tokens, today)?.let { (date, rest) -> return parseAbsolute(rest, now, date, saidDate = true) }
        return parseAbsolute(tokens, now, presetDate = null)
    }

    /**
     * Only the day mentioned in [text], for questions like "מה יש לי ב-21/11?".
     * For questions, a weekday that is today means today, and "בשבוע הבא" alone isn't a day.
     */
    fun dateIn(text: String, today: LocalDate): LocalDate? {
        val tokens = tokenize(text)
        relativeDate(tokens, today)?.let { return it.first }
        explicitDate(tokens, today)?.let { return it.first }
        return namedDay(tokens, today, forQuestion = true)
    }

    // ---------------------------------------------------------------- tokenizing

    fun tokenize(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[\\u0591-\\u05C7]"), "")          // niqqud / cantillation
            .replace(Regex("[\"'׳״]"), "")                     // אחה"צ → אחהצ
            .replace(Regex("(?<=\\d)[./](?=\\d)"), "/")        // 21.11 → 21/11
            .replace(Regex("(?<=\\p{IsHebrew})(?=\\d)"), " ")  // ב10 → ב 10
            .replace(Regex("(?<=\\d)(?=\\p{IsHebrew})"), " ")
            .replace(Regex("[^\\p{L}\\d:/]+"), " ")            // keep 18:30 and 21/11 together
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }
            .map(::fixSpelling)

    /**
     * Speech is sometimes written the way it sounds: א instead of ע ("אשרים" for "עשרים").
     * Fix the words that matter here, also behind a one-letter prefix ("באשרים" → "בעשרים").
     */
    private val SPELLING = mapOf(
        "אשר" to "עשר", "אשרה" to "עשרה", "אשרים" to "עשרים",
        "ארבא" to "ארבע", "ארבאה" to "ארבעה", "ארבאים" to "ארבעים",
        "שבא" to "שבע", "שבאה" to "שבעה", "תשא" to "תשע", "תשאה" to "תשעה",
        "שאה" to "שעה", "שאות" to "שעות", "שאתיים" to "שעתיים", "רבא" to "רבע",
        "ארב" to "ערב", "אכשיו" to "עכשיו", "אוד" to "עוד",
    )

    private fun fixSpelling(word: String): String {
        SPELLING[word]?.let { return it }
        if (word.length > 2 && word[0] in "בולה") SPELLING[word.drop(1)]?.let { return word[0] + it }
        return word
    }

    // ---------------------------------------------------------------- numbers

    private val UNITS = mapOf(
        "אחת" to 1, "אחד" to 1, "שתיים" to 2, "שתים" to 2, "שניים" to 2, "שנים" to 2,
        "שלוש" to 3, "שלושה" to 3, "ארבע" to 4, "ארבעה" to 4, "חמש" to 5, "חמישה" to 5,
        "שש" to 6, "שישה" to 6, "שבע" to 7, "שבעה" to 7, "שמונה" to 8, "תשע" to 9, "תשעה" to 9,
    )
    private val TEN = setOf("עשר", "עשרה")
    private val TENS = mapOf("עשרים" to 20, "שלושים" to 30, "ארבעים" to 40, "חמישים" to 50)

    /** "הראשון בדצמבר": ordinals, only used right before a month name. */
    private val ORDINALS = mapOf(
        "ראשון" to 1, "שני" to 2, "שלישי" to 3, "רביעי" to 4, "חמישי" to 5,
        "שישי" to 6, "שביעי" to 7, "שמיני" to 8, "תשיעי" to 9, "עשירי" to 10,
    )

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

    // ---------------------------------------------------------------- relative time (minutes/hours)

    private fun parseRelativeTime(t: List<String>, now: LocalDateTime): Result? {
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
            "חצי" -> return if (second == "שעה") 30 to 2 else if (continuing) 30 to 1 else null
            "רבע" -> return if (second == "שעה") 15 to 2 else if (continuing) 15 to 1 else null
        }
        val (n, used) = number(listOf(first) + t.drop(k + 1)) ?: return null
        return when (t.getOrNull(k + used)) {
            "שעות", "שעה" -> n * 60 to used + 1
            "דקות", "דקה" -> n to used + 1
            else -> if (continuing) n to used else null // "שעה ועשר"
        }
    }

    // ---------------------------------------------------------------- relative days

    /**
     * "בעוד יומיים", "בעוד 3 ימים", "בעוד שבוע", "בעוד חודשיים" → that date, plus the sentence
     * without those words (so a time can still be found: "בעוד יומיים בעשר").
     */
    private fun relativeDate(t: List<String>, today: LocalDate): Pair<LocalDate, List<String>>? {
        val i = t.indexOfFirst { it == "בעוד" || it == "עוד" }
        if (i < 0) return null
        val (date, used) = when (t.getOrNull(i + 1)) {
            "יום" -> today.plusDays(1) to 1
            "יומיים" -> today.plusDays(2) to 1
            "שבוע" -> today.plusWeeks(1) to 1
            "שבועיים" -> today.plusWeeks(2) to 1
            "חודש" -> today.plusMonths(1) to 1
            "חודשיים" -> today.plusMonths(2) to 1
            "שנה" -> today.plusYears(1) to 1
            null -> return null
            else -> {
                val (n, c) = number(t.drop(i + 1)) ?: return null
                if (n !in 1..MAX_RELATIVE_UNITS) return null
                val d = when (t.getOrNull(i + 1 + c)) {
                    "ימים", "יום" -> today.plusDays(n.toLong())
                    "שבועות", "שבוע" -> today.plusWeeks(n.toLong())
                    "חודשים", "חודש" -> today.plusMonths(n.toLong())
                    else -> return null // minutes/hours: handled by parseRelativeTime
                }
                d to c + 1
            }
        }
        return date to (t.take(i) + t.drop(i + 1 + used))
    }

    // ---------------------------------------------------------------- explicit dates

    private val MONTHS = mapOf(
        "ינואר" to 1, "פברואר" to 2, "מרץ" to 3, "מרס" to 3, "אפריל" to 4, "מאי" to 5, "יוני" to 6,
        "יולי" to 7, "אוגוסט" to 8, "ספטמבר" to 9, "אוקטובר" to 10, "נובמבר" to 11, "דצמבר" to 12,
    )
    private val LONE_PREFIXES = setOf("ב", "ה", "ל")

    /** "21/11", "ב-21 בנובמבר", "הראשון בדצמבר", "ב-25 לחודש" → that date + the rest of the sentence. */
    private fun explicitDate(t: List<String>, today: LocalDate): Pair<LocalDate, List<String>>? {
        // 21/11 or 21/11/2027
        for (i in t.indices) {
            val m = Regex("^(\\d{1,2})/(\\d{1,2})(?:/(\\d{2}|\\d{4}))?$").find(t[i]) ?: continue
            val month = m.groupValues[2].toInt()
            if (month !in 1..12) continue // "10/30" is 10:30, not a date
            val year = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { if (it < 100) 2000 + it else it }
            val date = makeDate(m.groupValues[1].toInt(), month, year, today) ?: return null
            return date to without(t, withLonePrefix(t, i), i + 1)
        }
        // 21 בנובמבר / עשרים ואחד לנובמבר / הראשון בדצמבר [2027]
        for (m in t.indices) {
            val month = monthOf(t[m]) ?: continue
            val (day, start) = dayNumberBefore(t, m) ?: continue
            val year = t.getOrNull(m + 1)?.toIntOrNull()?.takeIf { it in 2000..2100 }
            val date = makeDate(day, month, year, today) ?: return null
            return date to without(t, withLonePrefix(t, start), if (year != null) m + 2 else m + 1)
        }
        // Month said as a number: "בעשרים ואחת לאחת עשרה", "21 ל-11", "ב-5 לשתיים"
        for (m in t.indices) {
            val w = t[m]
            if (!w.startsWith("ל")) continue
            val monthWords = if (w == "ל") t.drop(m + 1) else listOf(w.drop(1)) + t.drop(m + 1)
            val (month, used) = number(monthWords) ?: continue
            if (month !in 1..12) continue
            val (day, start) = dayNumberBefore(t, m) ?: continue
            val end = m + used + (if (w == "ל") 1 else 0)
            val year = t.getOrNull(end)?.toIntOrNull()?.takeIf { it in 2000..2100 }
            val date = makeDate(day, month, year, today) ?: return null
            return date to without(t, withLonePrefix(t, start), if (year != null) end + 1 else end)
        }
        // ב-25 לחודש / ב-5 בחודש הבא
        for (m in t.indices) {
            if (t[m] !in setOf("לחודש", "בחודש", "חודש", "החודש")) continue
            val (day, start) = dayNumberBefore(t, m) ?: continue
            val nextMonth = t.getOrNull(m + 1) == "הבא"
            val base = if (nextMonth) today.plusMonths(1) else today
            var date = runCatching { base.withDayOfMonth(day) }.getOrNull() ?: return null
            if (!nextMonth && date.isBefore(today)) date = runCatching { today.plusMonths(1).withDayOfMonth(day) }.getOrNull() ?: return null
            return date to without(t, withLonePrefix(t, start), if (nextMonth) m + 2 else m + 1)
        }
        return null
    }

    private fun monthOf(word: String): Int? =
        MONTHS[word] ?: word.takeIf { it.length > 2 && it[0] in "בלה" }?.let { MONTHS[it.drop(1)] }

    /** The day number written just before index [m]: "21", "ב21", "עשרים ואחד", "הראשון". */
    private fun dayNumberBefore(t: List<String>, m: Int): Pair<Int, Int>? {
        for (s in maxOf(0, m - 3) until m) {
            val rest = t.subList(s + 1, m)
            for (first in listOf(t[s], t[s].drop(1), t[s].drop(2)).filter { it.isNotEmpty() }) {
                val n = if (rest.isEmpty()) ORDINALS[first] ?: number(listOf(first))?.first
                else number(listOf(first) + rest)?.takeIf { it.second == rest.size + 1 }?.first
                if (n != null && n in 1..31) return n to s
            }
        }
        return null
    }

    private fun makeDate(day: Int, month: Int, year: Int?, today: LocalDate): LocalDate? {
        val date = runCatching { LocalDate.of(year ?: today.year, month, day) }.getOrNull() ?: return null
        // No year said and the date already passed: he means next year.
        return if (year == null && date.isBefore(today)) runCatching { date.plusYears(1) }.getOrNull() else date
    }

    private fun withLonePrefix(t: List<String>, i: Int) = if (i > 0 && t[i - 1] in LONE_PREFIXES) i - 1 else i

    private fun without(t: List<String>, from: Int, until: Int) = t.take(from) + t.drop(until)

    // ---------------------------------------------------------------- named days

    private val WEEKDAYS = mapOf(
        "ראשון" to DayOfWeek.SUNDAY, "שני" to DayOfWeek.MONDAY, "שלישי" to DayOfWeek.TUESDAY,
        "רביעי" to DayOfWeek.WEDNESDAY, "חמישי" to DayOfWeek.THURSDAY, "שישי" to DayOfWeek.FRIDAY,
    )

    /** היום / מחר / מחרתיים / ביום שישי / בשבת / בשבוע הבא / ביום שלישי בשבוע הבא. */
    private fun namedDay(t: List<String>, today: LocalDate, forQuestion: Boolean = false): LocalDate? {
        var date: LocalDate? = null
        t.forEach { w ->
            when (w) {
                "היום", "הערב", "הלילה" -> date = today
                "מחר" -> date = today.plusDays(1)
                "מחרתיים" -> date = today.plusDays(2)
            }
        }
        val nextWeek = t.indices.any { i ->
            t[i] in setOf("הבא", "הבאה") && t.getOrNull(i - 1) in setOf("שבוע", "בשבוע", "השבוע")
        }
        val weekday = weekdayIn(t)
        return when {
            weekday != null && nextWeek -> weekdayInNextWeek(today, weekday)
            weekday != null -> if (forQuestion && today.dayOfWeek == weekday) today else nextWeekday(today, weekday)
            nextWeek && date == null && !forQuestion -> today.plusWeeks(1)
            else -> date
        }
    }

    private fun weekdayIn(t: List<String>): DayOfWeek? {
        if ("שבת" in t || "בשבת" in t) return DayOfWeek.SATURDAY
        t.forEachIndexed { i, w ->
            val prev = t.getOrNull(i - 1)
            if (prev == "יום" || prev == "ביום") WEEKDAYS[w]?.let { return it }
        }
        return null
    }

    /** The coming [day]; if today is that day, next week's. */
    private fun nextWeekday(today: LocalDate, day: DayOfWeek): LocalDate {
        var d = today.plusDays(1)
        while (d.dayOfWeek != day) d = d.plusDays(1)
        return d
    }

    /** [day] in next week. Israeli weeks start on Sunday. */
    private fun weekdayInNextWeek(today: LocalDate, day: DayOfWeek): LocalDate {
        val nextSunday = today.plusDays((7 - today.dayOfWeek.value % 7).toLong())
        return nextSunday.plusDays((day.value % 7).toLong())
    }

    // ---------------------------------------------------------------- absolute (time of day)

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

    private fun partOfDay(t: List<String>): Part? {
        var part: Part? = null
        t.forEachIndexed { i, w ->
            val prev = t.getOrNull(i - 1)
            when (w) {
                "הערב" -> part = Part.EVENING
                "הלילה" -> part = Part.NIGHT
                "בבוקר", "בוקר" -> part = Part.MORNING
                "בצהריים", "בצהרים", "צהריים", "צהרים" -> part = Part.NOON
                "הצהריים", "הצהרים" -> part = if (prev == "אחר" || prev == "אחרי") Part.AFTERNOON else Part.NOON
                "אחהצ" -> part = Part.AFTERNOON
                "בערב", "ערב" -> part = Part.EVENING
                "בלילה", "לילה" -> part = Part.NIGHT
            }
        }
        return part
    }

    private data class ClockTime(val hour: Int, val minute: Int, val explicit24: Boolean)

    /** @param saidDate he named a calendar date, so the read-back repeats it. */
    private fun parseAbsolute(t: List<String>, now: LocalDateTime, presetDate: LocalDate?, saidDate: Boolean = false): Result {
        val today = now.toLocalDate()
        val date = presetDate ?: namedDay(t, today)
        val part = partOfDay(t)
        val time = findTime(t)
        if (time == null && part == null && date == null) return Result.NotUnderstood

        val minute = time?.minute ?: 0
        val candidates: List<Int> = when {
            time == null -> listOf(part?.defaultHour ?: DEFAULT_HOUR)
            time.explicit24 -> listOf(time.hour)
            part != null -> listOf(part.apply(time.hour))
            time.hour == 12 -> listOf(12)
            time.hour in 1..11 -> listOf(time.hour, time.hour + 12)
            else -> listOf(time.hour)
        }

        fun isFuture(d: LocalDate, h: Int) = LocalDateTime.of(d, LocalTime.of(h, minute)).isAfter(now)

        val (chosenDate, hour) = if (date != null) {
            val options = candidates.filter { date != today || isFuture(date, it) }
            if (options.isEmpty()) return Result.InThePast
            date to choose(options)
        } else {
            // No day said: today if that time is still ahead, otherwise tomorrow.
            val todayOptions = candidates.filter { isFuture(today, it) }
            if (todayOptions.isNotEmpty()) today to choose(todayOptions)
            else today.plusDays(1) to choose(candidates)
        }
        val at = LocalDateTime.of(chosenDate, LocalTime.of(hour, minute))
        val separator = if (saidDate || ChronoUnit.DAYS.between(today, chosenDate) >= 3) ", " else " "
        return Result.Ok(at, "${dayPhrase(chosenDate, today, includeDate = saidDate)}$separator${HebrewTime.at(hour, minute, alwaysPartOfDay = true)}")
    }

    /** Prefer a daytime hour (7:00-21:59); otherwise the earliest. */
    private fun choose(hours: List<Int>): Int = hours.sorted().let { s -> s.firstOrNull { it in 7..21 } ?: s.first() }

    private fun findTime(t: List<String>): ClockTime? {
        for (i in t.indices) {
            val w = t[i]

            // 18:30, or 10/30 (the recognizer sometimes writes 10.30)
            Regex("^(\\d{1,2})[:/](\\d{2})$").find(w)?.let { m ->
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

    /** "ביום שישי" / "בשבת". */
    fun weekdayPhrase(date: LocalDate): String = WEEKDAY_NAMES.getValue(date.dayOfWeek)

    /**
     * "היום", "מחר", "מחרתיים" for the next two days; from 3 days on, the weekday AND the date in
     * words, so there's no doubt: "בשבת, עשרים ואחד בנובמבר". Someone who said "ב-21 לנובמבר"
     * and only heard "בשבת" back would think he was misunderstood, so [includeDate] adds the
     * date to the near days too.
     */
    fun dayPhrase(date: LocalDate, today: LocalDate, includeDate: Boolean = false): String {
        val dateWords = buildString {
            append(HebrewTime.masculineNumber(date.dayOfMonth))
            append(" ב")
            append(HebrewTime.MONTHS[date.monthValue - 1])
            if (date.year != today.year) append(" ${date.year}")
        }
        val near = when (ChronoUnit.DAYS.between(today, date)) {
            0L -> "היום"
            1L -> "מחר"
            2L -> "מחרתיים"
            else -> return "${WEEKDAY_NAMES.getValue(date.dayOfWeek)}, $dateWords"
        }
        return if (includeDate) "$near, $dateWords" else near
    }

    private const val DEFAULT_HOUR = 9
    private const val MAX_RELATIVE_MINUTES = 7 * 24 * 60
    private const val MAX_RELATIVE_UNITS = 400
}
