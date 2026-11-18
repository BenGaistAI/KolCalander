package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.reminders.SpokenPart.Play
import com.ben.kolcalendar.reminders.SpokenPart.Say
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class AnswersTest {

    private val zone = ZoneId.of("Asia/Jerusalem")
    private val day = LocalDate.of(2026, 11, 18) // Wednesday

    private fun at(h: Int, m: Int = 0, date: LocalDate = day) =
        LocalDateTime.of(date, LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()

    private fun event(title: String, h: Int, m: Int = 0, date: LocalDate = day) =
        AgendaItem(title, at(h, m, date), at(h, m, date) + 3_600_000)

    private fun memo(h: Int, path: String, date: LocalDate = day) =
        AgendaItem(DaySummary.MEMO_TITLE, at(h, 0, date), at(h, 0, date) + 1, audioPath = path)

    @Test
    fun todayListsWhatsLeft() {
        val items = listOf(event("ארוחת בוקר", 7), event("תור לרופא", 10), event("ביקור של בן", 15))
        assertEquals(
            listOf(Say("היום יש לך: בעשר תור לרופא, בשלוש ביקור של בן.")),
            Answers.today(items, at(9), zone),
        )
    }

    @Test
    fun todayWhenEverythingIsOver() {
        assertEquals(
            listOf(Say("היום לא נשאר לך שום דבר נוסף מתוכנן.")),
            Answers.today(listOf(event("תור לרופא", 10)), at(20), zone),
        )
    }

    @Test
    fun todayWithNothingAtAll() {
        assertEquals(listOf(Say("היום אין לך שום דבר מתוכנן.")), Answers.today(emptyList(), at(9), zone))
    }

    @Test
    fun memosAreNamedThenPlayed() {
        val items = listOf(event("תור לרופא", 10), memo(15, "/m1.m4a"))
        assertEquals(
            listOf(
                Say("היום יש לך: בעשר תור לרופא, בשלוש תזכורת שהקלטת."),
                Say("ההקלטה שלך:"),
                Play("/m1.m4a"),
            ),
            Answers.today(items, at(9), zone),
        )
    }

    @Test
    fun textMemosAreSpokenByName() {
        val items = listOf(event("תור לרופא", 10), AgendaItem("בדיקת דם", at(15), at(15) + 1))
        assertEquals(
            listOf(Say("היום יש לך: בעשר תור לרופא, בשלוש בדיקת דם.")), // nothing to play
            Answers.today(items, at(9), zone),
        )
    }

    @Test
    fun severalMemosGetTheirTimes() {
        val parts = Answers.day("מחר", listOf(memo(10, "/a"), memo(15, "/b")), zone)
        assertEquals(
            listOf(
                Say("מחר יש לך: בעשר תזכורת שהקלטת, בשלוש תזכורת שהקלטת."),
                Say("ההקלטות שלך:"), Say("בעשר:"), Play("/a"), Say("בשלוש:"), Play("/b"),
            ),
            parts,
        )
    }

    @Test
    fun nextSoonSaysHowLong() {
        assertEquals(
            listOf(Say("הדבר הבא שלך: היום בעשר בבוקר, תור לרופא. כלומר בעוד חצי שעה.")),
            Answers.next(listOf(event("תור לרופא", 10), event("ביקור", 15)), at(9, 30), zone),
        )
    }

    @Test
    fun nextLaterNamesTheDay() {
        assertEquals(
            listOf(Say("הדבר הבא שלך: מחר בשש בערב, קונצרט.")),
            Answers.next(listOf(event("קונצרט", 18, date = day.plusDays(1))), at(9), zone),
        )
    }

    @Test
    fun nextSkipsPastAndAllDay() {
        val allDay = AgendaItem("חג", at(0), at(0, date = day.plusDays(1)), allDay = true)
        assertEquals(
            listOf(Say("אין לך שום דבר מתוכנן בשבוע הקרוב.")),
            Answers.next(listOf(event("עבר", 8), allDay), at(9), zone),
        )
    }

    @Test
    fun morningIncludesRecordings() {
        val parts = Answers.morning(listOf(memo(11, "/x")), at(8), zone)
        assertEquals(
            listOf(Say("בוקר טוב. היום יש לך: באחת עשרה תזכורת שהקלטת."), Say("ההקלטה שלך:"), Play("/x")),
            parts,
        )
    }

    @Test
    fun timeAndDate() {
        assertEquals(listOf(Say("השעה עכשיו עשר ועשרים בבוקר.")), Answers.time(LocalDateTime.of(day, LocalTime.of(10, 20))))
        assertEquals(listOf(Say("היום יום רביעי, 18 בנובמבר.")), Answers.date(day))
        assertEquals(listOf(Say("היום שבת, 21 בנובמבר.")), Answers.date(day.plusDays(3)))
    }

    @Test
    fun textOnlyJoinsSpeech() {
        assertEquals("א ב", listOf(Say("א"), Play("/p"), Say("ב")).textOnly())
    }
}
