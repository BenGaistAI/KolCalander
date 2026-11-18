package com.ben.kolcalendar.voice

import java.time.DayOfWeek
import java.time.LocalDate

/** Part of a day, for "מה יש לי הערב / מחר בבוקר". Matches items by their start hour. */
enum class DayPart(val word: String) {
    MORNING("בבוקר"), NOON("בצהריים"), AFTERNOON("אחר הצהריים"), EVENING("בערב"), NIGHT("בלילה");

    fun contains(hour: Int): Boolean = when (this) {
        MORNING -> hour in 4..11
        NOON -> hour in 12..14
        AFTERNOON -> hour in 12..17
        EVENING -> hour in 17..23
        NIGHT -> hour >= 20 || hour < 4
    }
}

enum class EditAction { DELETE, MOVE }

/** What he asked after pressing "שאל". Pure Kotlin, unit-tested. */
sealed interface Question {
    /** "מה יש לי היום / מחר / ביום שישי / ב-21/11 / הערב?"; a past date means "מה היה לי". */
    data class Day(val date: LocalDate, val part: DayPart? = null, val pastTense: Boolean = false) : Question
    /** "מה יש לי השבוע / בשבוע הבא / החודש?" — both dates inclusive. */
    data class Range(val from: LocalDate, val to: LocalDate, val label: String) : Question
    /** "מתי התור לרופא?" */
    data class Find(val keywords: List<String>) : Question
    /** "מה התזכורות שלי?" — the reminders he added by voice. */
    data object Reminders : Question
    /**
     * "תמחק את בדיקת הדם" / "תזיז את בדיקת הדם למחר בשמונה".
     * @param newTimeText for a move, the new time as he said it (parsed later, with the clock).
     */
    data class Edit(
        val action: EditAction,
        val keywords: List<String>,
        val date: LocalDate?,
        val part: DayPart?,
        val newTimeText: String? = null,
    ) : Question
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
    private val REMINDER_WORDS = setOf("תזכורות", "התזכורות", "תזכורת", "והתזכורות")
    private val PAST_WORDS = setOf("היה", "היו", "הייתה")

    /** Words that don't help find an event in "מתי ...". */
    private val FIND_STOPWORDS = setOf(
        "מתי", "יש", "לי", "את", "של", "שלי", "זה", "הוא", "היא", "אני", "צריך", "צריכה", "ללכת",
        "עם", "כבר", "עוד", "יהיה", "יהיו", "תהיה", "הבא", "הבאה", "הקרוב", "הקרובה", "ה", "ב", "ל",
        "הדבר", "דבר", // "מתי הדבר הבא" is "what's next", not a search
    )

    /** Tries each recognizer alternative; the first one understood wins. */
    fun parse(alternatives: List<String>, today: LocalDate): Question =
        alternatives.asSequence().map { parse(it, today) }.firstOrNull { it != Question.Unknown } ?: Question.Unknown

    fun parse(text: String, today: LocalDate): Question {
        val w = HebrewTimeParser.tokenize(text)
        if (w.isEmpty()) return Question.Unknown
        fun has(word: String) = word in w
        fun hasAny(vararg words: String) = words.any { it in w }
        val past = w.any { it in PAST_WORDS }
        val part = partOfDay(w)

        // Order matters: "איזה יום היום" contains "היום" but asks for the date, "ביום שישי הבא"
        // names a day even though it contains "הבא", and "ב-5 בחודש הבא" is a day, not a month.
        edit(w, today)?.let { return it }
        if (has("השעה") || (has("שעה") && hasAny("מה", "כמה"))) return Question.Time
        if (hasAny("תאריך", "התאריך") || (has("איזה") && has("יום"))) return Question.Date

        if (has("מתי")) {
            val keywords = w.filter { it !in FIND_STOPWORDS && it.length >= 2 }
            if (keywords.isNotEmpty()) return Question.Find(keywords)
        }
        if (w.any { it in REMINDER_WORDS }) return Question.Reminders

        if (has("אתמול")) return Question.Day(today.minusDays(1), part, pastTense = true)
        if (has("שלשום")) return Question.Day(today.minusDays(2), part, pastTense = true)

        // Any day the reminder parser understands: מחר, ביום שישי, בעוד יומיים, ב-21/11, …
        HebrewTimeParser.dateIn(text, today)?.let { date ->
            val d = when {
                !past -> date
                // "מה היה לי ביום שני" means last Monday, not the coming one.
                date.isAfter(today) && date <= today.plusDays(7) -> date.minusWeeks(1)
                // "מה היה לי ב-15/11": the reminder parser moved a past date to next year; undo.
                date.year > today.year && date.minusYears(1) <= today -> date.minusYears(1)
                else -> date
            }
            return Question.Day(d, part, pastTense = past)
        }

        range(w, today)?.let { return it }
        if (part != null) return Question.Day(today, part) // "מה יש לי בערב"
        if (w.any { it in NEXT_WORDS }) return Question.Next
        if ((has("יש") && has("לי")) || has("משהו") || past) return Question.Day(today, pastTense = past) // "מה יש לי?"
        return Question.Unknown
    }

    private val DELETE_VERBS = setOf(
        "תמחק", "תמחקי", "למחוק", "מחק", "מחקי", "תבטל", "תבטלי", "לבטל", "בטל", "בטלי",
        "תוריד", "תורידי", "להוריד", "תסיר", "תסירי", "להסיר",
    )
    private val MOVE_VERBS = setOf(
        "תזיז", "תזיזי", "להזיז", "הזז", "תעביר", "תעבירי", "להעביר", "העבר",
        "תשנה", "תשני", "לשנות", "תדחה", "תדחי", "לדחות", // not "שנה": it also means "year"
    )

    /** Words that say *which* reminder but aren't part of its title. */
    private val TARGET_STOPWORDS = FIND_STOPWORDS + setOf(
        "את", "על", "אותה", "אותו", "התזכורת", "תזכורת", "התזכורות", "תזכורות", "מהיומן", "מהתזכורות",
        "היום", "מחר", "מחרתיים", "יום", "ביום", "שבת", "בשבת", "ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי",
        "הערב", "בערב", "בבוקר", "בוקר", "בצהריים", "הצהריים", "אחרי", "אחר", "בלילה", "הלילה", "יותר", "תזכיר", "תזכירי", "אל",
    )

    /** "תמחק / תבטל / אל תזכיר לי על ..." and "תזיז / תעביר / תשנה ... [לזמן חדש]". */
    private fun edit(w: List<String>, today: LocalDate): Question.Edit? {
        val dontRemind = w.indices.firstOrNull { w[it] == "אל" && w.getOrNull(it + 1) in setOf("תזכיר", "תזכירי") }
        val verbIdx = dontRemind ?: w.indexOfFirst { it in DELETE_VERBS || it in MOVE_VERBS }.takeIf { it >= 0 } ?: return null
        val action = if (dontRemind == null && w[verbIdx] in MOVE_VERBS) EditAction.MOVE else EditAction.DELETE
        var target = w.drop(verbIdx + 1)
        var newTime: String? = null

        if (action == EditAction.MOVE) {
            // The new time is the tail that parses as a time: "...בדיקת הדם | למחר בשמונה".
            // Take the leftmost such tail that still leaves words to identify the reminder.
            for (k in target.indices) {
                val tok = target[k]
                if (!(tok.length > 1 && tok[0] in "לב") && tok != "בעוד" && tok != "עוד") continue
                val before = target.take(k)
                if (keywordsOf(before).isEmpty() && HebrewTimeParser.dateIn(before.joinToString(" "), today) == null) continue
                val tail = (listOf(destination(tok)) + target.drop(k + 1)).joinToString(" ")
                val probe = HebrewTimeParser.parse(tail, today.atTime(12, 0))
                if (probe !is HebrewTimeParser.Result.NotUnderstood) {
                    newTime = tail
                    target = before
                    break
                }
            }
        }
        val targetText = target.joinToString(" ")
        return Question.Edit(
            action = action,
            keywords = keywordsOf(target),
            date = HebrewTimeParser.dateIn(targetText, today),
            part = partOfDay(target),
            newTimeText = newTime,
        )
    }

    private fun keywordsOf(words: List<String>) =
        words.filter { it !in TARGET_STOPWORDS && it.length >= 2 && it.toIntOrNull() == null && !it.contains('/') }

    /** "למחר" → "מחר", "ליום" → "ביום", "לשמונה" → "בשמונה". */
    private fun destination(tok: String): String {
        if (!tok.startsWith("ל")) return tok
        val rest = tok.drop(1)
        return if (rest in setOf("מחר", "מחרתיים", "היום")) rest else "ב$rest"
    }

    private fun range(w: List<String>, today: LocalDate): Question.Range? {
        fun followedByNext(i: Int) = w.getOrNull(i + 1) in setOf("הבא", "הבאה")
        val weekIdx = w.indexOfFirst { it in setOf("השבוע", "בשבוע", "שבוע") }
        val monthIdx = w.indexOfFirst { it in setOf("החודש", "בחודש", "חודש") }
        val saturday = today.plusDays(((DayOfWeek.SATURDAY.value % 7) - (today.dayOfWeek.value % 7)).toLong().let { if (it < 0) it + 7 else it })

        return when {
            (w.any { it in setOf("סוף", "בסוף", "לסוף") } && weekIdx >= 0) || w.any { it in setOf("סופש", "בסופש", "הסופש") } -> {
                val friday = if (today.dayOfWeek == DayOfWeek.SATURDAY) today else saturday.minusDays(1)
                Question.Range(maxOf(friday, today), saturday, "בסוף השבוע")
            }
            weekIdx >= 0 && followedByNext(weekIdx) ->
                Question.Range(saturday.plusDays(1), saturday.plusDays(7), "בשבוע הבא")
            weekIdx >= 0 && w[weekIdx] != "שבוע" -> Question.Range(today, saturday, "השבוע")
            monthIdx >= 0 && followedByNext(monthIdx) -> {
                val first = today.plusMonths(1).withDayOfMonth(1)
                Question.Range(first, first.plusMonths(1).minusDays(1), "בחודש הבא")
            }
            monthIdx >= 0 && w[monthIdx] != "חודש" ->
                Question.Range(today, today.withDayOfMonth(today.lengthOfMonth()), "החודש")
            w.any { it in setOf("הקרובים", "הקרובות") } -> Question.Range(today, today.plusDays(6), "בימים הקרובים")
            else -> null
        }
    }

    private fun partOfDay(w: List<String>): DayPart? {
        w.forEachIndexed { i, word ->
            val prev = w.getOrNull(i - 1)
            when (word) {
                "בבוקר", "בוקר" -> return DayPart.MORNING
                "הצהריים", "הצהרים" -> return if (prev == "אחר" || prev == "אחרי") DayPart.AFTERNOON else DayPart.NOON
                "בצהריים", "בצהרים", "צהריים" -> return DayPart.NOON
                "אחהצ" -> return DayPart.AFTERNOON
                "הערב", "בערב", "ערב" -> return DayPart.EVENING
                "הלילה", "בלילה", "לילה" -> return DayPart.NIGHT
            }
        }
        return null
    }
}
