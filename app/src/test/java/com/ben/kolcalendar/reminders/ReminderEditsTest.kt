package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.voice.DayPart
import com.ben.kolcalendar.voice.EditAction
import com.ben.kolcalendar.voice.Question
import com.ben.kolcalendar.voice.QuestionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ReminderEditsTest {

    private val zone = ZoneId.of("Asia/Jerusalem")
    private val day = LocalDate.of(2026, 11, 18) // Wednesday

    private fun at(h: Int, m: Int = 0, date: LocalDate = day) =
        LocalDateTime.of(date, LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()

    private fun memo(title: String, h: Int, date: LocalDate = day, id: Long = 1) =
        AgendaItem(title, at(h, 0, date), at(h, 0, date) + 1, isMemoItem = true, memoId = id)

    private fun event(title: String, h: Int, date: LocalDate = day, id: Long = 100) =
        AgendaItem(title, at(h, 0, date), at(h, 0, date) + 3_600_000, eventId = id)

    private fun q(text: String) = QuestionParser.parse(text, day)

    // --- understanding the request ---

    @Test
    fun deleteRequests() {
        assertEquals(Question.Edit(EditAction.DELETE, listOf("בדיקת", "הדם"), null, null), q("תמחק את בדיקת הדם"))
        assertEquals(Question.Edit(EditAction.DELETE, emptyList(), day.plusDays(1), null), q("תבטל את התזכורת של מחר"))
        assertEquals(Question.Edit(EditAction.DELETE, emptyList(), day.plusDays(1), DayPart.MORNING), q("תמחק את התזכורת של מחר בבוקר"))
        assertEquals(Question.Edit(EditAction.DELETE, listOf("התור", "לרופא"), null, null), q("אל תזכיר לי על התור לרופא"))
        assertEquals(Question.Edit(EditAction.DELETE, emptyList(), null, null), q("תמחק את התזכורת"))
    }

    @Test
    fun moveRequests() {
        assertEquals(
            Question.Edit(EditAction.MOVE, listOf("בדיקת", "הדם"), null, null, "מחר בשמונה"),
            q("תזיז את בדיקת הדם למחר בשמונה"),
        )
        assertEquals(
            Question.Edit(EditAction.MOVE, listOf("לקנות", "לחם"), null, null, "ביום שישי"),
            q("תעביר את לקנות לחם ליום שישי"),
        )
        assertEquals(
            Question.Edit(EditAction.MOVE, emptyList(), day.plusDays(1), null, "ביום ראשון"),
            q("תזיז את התזכורת של מחר ליום ראשון"),
        )
        // No new time said: the app will ask "למתי להעביר?".
        assertEquals(Question.Edit(EditAction.MOVE, listOf("התור", "לרופא"), null, null, null), q("תזיז את התור לרופא"))
        assertEquals(
            Question.Edit(EditAction.MOVE, listOf("בדיקת", "הדם"), null, null, "בעוד שעה"),
            q("תדחה את בדיקת הדם בעוד שעה"),
        )
    }

    @Test
    fun yearIsNotAnEdit() {
        assertTrue(q("מה יש לי השנה") !is Question.Edit)
    }

    // --- choosing candidates ---

    private val items = listOf(
        memo("בדיקת דם", 10, day.plusDays(1), id = 1),
        memo("לקנות לחם", 17, day.plusDays(1), id = 2),
        memo("להתקשר לבן", 9, day.plusDays(3), id = 3),
        event("תור לרופא", 11, day.plusDays(2)),
        memo("עבר כבר", 8, day, id = 4), // in the past at 9:00
    )

    @Test
    fun byWords() {
        val c = ReminderEdits.candidates(items, listOf("בדיקה", "הדם"), null, null, at(9), zone)
        assertEquals(listOf(1L), c.map { it.memoId })
        val e = ReminderEdits.candidates(items, listOf("התור", "לרופא"), null, null, at(9), zone)
        assertEquals(listOf(100L), e.map { it.eventId })
    }

    @Test
    fun byDayOfferedInOrder() {
        val c = ReminderEdits.candidates(items, emptyList(), day.plusDays(1), null, at(9), zone)
        assertEquals(listOf("בדיקת דם", "לקנות לחם"), c.map { it.title })
        val evening = ReminderEdits.candidates(items, emptyList(), day.plusDays(1), DayPart.EVENING, at(9), zone)
        assertEquals(listOf("לקנות לחם"), evening.map { it.title })
    }

    @Test
    fun noWordsNoDayMeansHisReminders() {
        val c = ReminderEdits.candidates(items, emptyList(), null, null, at(9), zone)
        assertEquals(listOf(1L, 2L, 3L), c.map { it.memoId }) // not the calendar event, not the past one
    }

    @Test
    fun nothingMatches() {
        assertTrue(ReminderEdits.candidates(items, listOf("ניתוח"), null, null, at(9), zone).isEmpty())
    }

    // --- describing ---

    @Test
    fun describe() {
        assertEquals("בדיקת דם, מחר בעשר בבוקר", ReminderEdits.describe(items[0], at(9), zone))
        assertEquals("להתקשר לבן, בשבת, עשרים ואחד בנובמבר, בתשע בבוקר", ReminderEdits.describe(items[2], at(9), zone))
    }

    @Test
    fun parsedTimeIsOptional() {
        assertNull((q("תזיז את התור לרופא") as Question.Edit).newTimeText)
    }
}
