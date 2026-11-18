package com.ben.kolcalendar.voice

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class QuestionParserTest {

    /** Wednesday. */
    private val today = LocalDate.of(2026, 11, 18)

    private fun q(text: String) = QuestionParser.parse(text, today)

    @Test
    fun specQuestions() {
        assertEquals(Question.Day(today), q("מה יש לי היום?"))
        assertEquals(Question.Day(today.plusDays(1)), q("מה יש לי מחר?"))
        assertEquals(Question.Next, q("מה הדבר הבא?"))
    }

    @Test
    fun variations() {
        assertEquals(Question.Day(today), q("מה יש לי"))
        assertEquals(Question.Day(today), q("מה מתוכנן היום"))
        assertEquals(Question.Day(today.plusDays(2)), q("מה יש לי מחרתיים"))
        assertEquals(Question.Next, q("מה התור הבא שלי"))
        assertEquals(Question.Next, q("מה יש לי עכשיו"))
        assertEquals(Question.Next, q("מה בהמשך"))
    }

    @Test
    fun weekdays() {
        assertEquals(Question.Day(LocalDate.of(2026, 11, 20)), q("מה יש לי ביום שישי"))
        assertEquals(Question.Day(LocalDate.of(2026, 11, 21)), q("מה יש לי בשבת"))
        assertEquals(Question.Day(today), q("מה יש לי ביום רביעי")) // today is Wednesday
    }

    @Test
    fun datesLikeTheReminderParser() {
        assertEquals(Question.Day(LocalDate.of(2026, 11, 20)), q("מה יש לי בעוד יומיים"))
        assertEquals(Question.Day(LocalDate.of(2026, 11, 21)), q("מה יש לי ב-21/11"))
        assertEquals(Question.Day(LocalDate.of(2026, 12, 5)), q("מה יש לי בחמישה בדצמבר"))
        assertEquals(Question.Day(LocalDate.of(2026, 11, 25)), q("מה יש לי בעוד שבוע"))
        // "הבא" here belongs to the day, not to "the next thing".
        assertEquals(Question.Day(LocalDate.of(2026, 11, 27)), q("מה יש לי ביום שישי בשבוע הבא"))
    }

    @Test
    fun timeAndDate() {
        assertEquals(Question.Time, q("מה השעה"))
        assertEquals(Question.Time, q("כמה השעה עכשיו"))   // "עכשיו" must not make it "next"
        assertEquals(Question.Date, q("איזה יום היום"))     // "היום" must not make it a day plan
        assertEquals(Question.Date, q("מה התאריך היום"))
    }

    @Test
    fun unknown() {
        assertEquals(Question.Unknown, q("שלום"))
        assertEquals(Question.Unknown, q(""))
    }

    @Test
    fun firstUnderstoodAlternativeWins() {
        assertEquals(Question.Next, QuestionParser.parse(listOf("שלום", "מה הדבר הבא"), today))
    }
}
