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
    fun exactlyAsReported() {
        assertEquals(Question.Day(LocalDate.of(2026, 11, 21)), q("מה יש לי ב אשרים ואחת לאחת אשרה"))
    }

    @Test
    fun periods() {
        val sat = LocalDate.of(2026, 11, 21)
        assertEquals(Question.Range(today, sat, "השבוע"), q("מה יש לי השבוע"))
        assertEquals(Question.Range(LocalDate.of(2026, 11, 22), LocalDate.of(2026, 11, 28), "בשבוע הבא"), q("מה יש לי בשבוע הבא"))
        assertEquals(Question.Range(LocalDate.of(2026, 11, 20), sat, "בסוף השבוע"), q("מה יש לי בסוף השבוע"))
        assertEquals(Question.Range(today, LocalDate.of(2026, 11, 30), "החודש"), q("מה יש לי החודש"))
        assertEquals(Question.Range(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "בחודש הבא"), q("מה יש לי בחודש הבא"))
        assertEquals(Question.Range(today, LocalDate.of(2026, 11, 24), "בימים הקרובים"), q("מה יש לי בימים הקרובים"))
        // A specific day in those periods is still a day.
        assertEquals(Question.Day(LocalDate.of(2026, 12, 5)), q("מה יש לי ב-5 בחודש הבא"))
    }

    @Test
    fun partsOfTheDay() {
        assertEquals(Question.Day(today, DayPart.EVENING), q("מה יש לי הערב"))
        assertEquals(Question.Day(today.plusDays(1), DayPart.MORNING), q("מה יש לי מחר בבוקר"))
        assertEquals(Question.Day(today, DayPart.AFTERNOON), q("מה יש לי אחרי הצהריים"))
        assertEquals(Question.Day(LocalDate.of(2026, 11, 21), DayPart.EVENING), q("מה יש לי ב-21/11 בערב"))
    }

    @Test
    fun whenIsSomething() {
        assertEquals(Question.Find(listOf("התור", "לרופא")), q("מתי התור לרופא"))
        assertEquals(Question.Find(listOf("בדיקת", "הדם")), q("מתי יש לי בדיקת הדם"))
        assertEquals(Question.Next, q("מתי הדבר הבא"))
    }

    @Test
    fun past() {
        assertEquals(Question.Day(today.minusDays(1), pastTense = true), q("מה היה לי אתמול"))
        assertEquals(Question.Day(today.minusDays(2), pastTense = true), q("מה היה לי שלשום"))
        assertEquals(Question.Day(today, pastTense = true), q("מה היה לי היום"))
        assertEquals(Question.Day(LocalDate.of(2026, 11, 16), pastTense = true), q("מה היה לי ביום שני")) // last Monday
        assertEquals(Question.Day(LocalDate.of(2026, 11, 15), pastTense = true), q("מה היה לי ב-15/11"))
    }

    @Test
    fun hisReminders() {
        assertEquals(Question.Reminders, q("מה התזכורות שלי"))
        assertEquals(Question.Reminders, q("איזה תזכורות יש לי"))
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
