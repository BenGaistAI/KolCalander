package com.ben.kolcalendar.voice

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
    /** Tries each recognizer alternative; the first one understood wins. */
    fun parse(alternatives: List<String>, today: LocalDate): Question =
        alternatives.asSequence().map { parse(it, today) }.firstOrNull { it != Question.Unknown } ?: Question.Unknown

    fun parse(text: String, today: LocalDate): Question {
        val w = HebrewTimeParser.tokenize(text)
        if (w.isEmpty()) return Question.Unknown
        fun has(word: String) = word in w

        // Order matters: "איזה יום היום" contains "היום" but asks for the date, and
        // "ביום שישי הבא" names a day even though it contains "הבא".
        if (has("השעה") || (has("שעה") && (has("מה") || has("כמה")))) return Question.Time
        if (has("תאריך") || has("התאריך") || (has("איזה") && has("יום"))) return Question.Date
        // Any day the reminder parser understands: מחר, ביום שישי, בעוד יומיים, ב-21/11, …
        HebrewTimeParser.dateIn(text, today)?.let { return Question.Day(it) }
        if (w.any { it in NEXT_WORDS }) return Question.Next
        if (has("יש") && has("לי")) return Question.Day(today) // "מה יש לי?" means today
        return Question.Unknown
    }
}
