package com.ben.kolcalendar.voice

import java.time.DayOfWeek
import java.time.LocalDate

/** What he asked after pressing "שאל". Pure Kotlin, unit-tested. */
sealed interface Question {
    /** "מה יש לי היום / מחר / ביום שישי?" */
    data class Day(val date: LocalDate) : Question
    /** "מה הדבר הבא?" */
    data object Next : Question
    /** "מה השעה?" */
    data object Time : Question
    /** "איזה יום היום?" / "מה התאריך?" */
    data object Date : Question
    data object Unknown : Question
}

object QuestionParser {

    private val NEXT_WORDS = setOf("הבא", "הבאה", "הקרוב", "הקרובה", "בהמשך", "עכשיו")
    private val WEEKDAYS = mapOf(
        "ראשון" to DayOfWeek.SUNDAY, "שני" to DayOfWeek.MONDAY, "שלישי" to DayOfWeek.TUESDAY,
        "רביעי" to DayOfWeek.WEDNESDAY, "חמישי" to DayOfWeek.THURSDAY, "שישי" to DayOfWeek.FRIDAY,
    )

    /** Tries each recognizer alternative; the first one understood wins. */
    fun parse(alternatives: List<String>, today: LocalDate): Question =
        alternatives.asSequence().map { parse(it, today) }.firstOrNull { it != Question.Unknown } ?: Question.Unknown

    fun parse(text: String, today: LocalDate): Question {
        val w = HebrewTimeParser.tokenize(text)
        if (w.isEmpty()) return Question.Unknown
        fun has(word: String) = word in w

        // Order matters: "איזה יום היום" contains "היום" but asks for the date.
        return when {
            has("השעה") || (has("שעה") && (has("מה") || has("כמה"))) -> Question.Time
            has("תאריך") || has("התאריך") || (has("איזה") && has("יום")) -> Question.Date
            w.any { it in NEXT_WORDS } -> Question.Next
            has("מחרתיים") -> Question.Day(today.plusDays(2))
            has("מחר") -> Question.Day(today.plusDays(1))
            weekday(w) != null -> Question.Day(upcoming(today, weekday(w)!!))
            has("היום") -> Question.Day(today)
            has("יש") && has("לי") -> Question.Day(today) // "מה יש לי?" means today
            else -> Question.Unknown
        }
    }

    private fun weekday(w: List<String>): DayOfWeek? {
        if ("שבת" in w || "בשבת" in w) return DayOfWeek.SATURDAY
        w.forEachIndexed { i, word ->
            val prev = w.getOrNull(i - 1)
            if (prev == "יום" || prev == "ביום") WEEKDAYS[word]?.let { return it }
        }
        return null
    }

    /** For a question, "ביום רביעי" on a Wednesday means today. */
    private fun upcoming(today: LocalDate, day: DayOfWeek): LocalDate {
        var d = today
        while (d.dayOfWeek != day) d = d.plusDays(1)
        return d
    }
}
