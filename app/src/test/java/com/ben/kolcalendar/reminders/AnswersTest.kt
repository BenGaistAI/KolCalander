package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.reminders.SpokenPart.Play
import com.ben.kolcalendar.reminders.SpokenPart.Say
import com.ben.kolcalendar.voice.DayPart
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

    // --- periods ---

    @Test
    fun weekIsGroupedByDay() {
        val items = listOf(
            event("ארוחת בוקר", 7),                              // already over at 9:00
            event("קונצרט", 18),
            event("תור לרופא", 10, date = day.plusDays(2)),      // Friday
            event("ביקור של בן", 15, date = day.plusDays(2)),
        )
        assertEquals(
            listOf(Say("השבוע יש לך: היום: בשש קונצרט. ביום שישי: בעשר תור לרופא, בשלוש ביקור של בן.")),
            Answers.range("השבוע", day, day.plusDays(3), items, at(9), zone),
        )
    }

    @Test
    fun emptyPeriod() {
        assertEquals(
            listOf(Say("בחודש הבא אין לך שום דבר מתוכנן.")),
            Answers.range("בחודש הבא", day.plusDays(13), day.plusDays(43), emptyList(), at(9), zone),
        )
    }

    @Test
    fun longPeriodIsCut() {
        val items = (0 until 12).map { event("פגישה $it", 10, date = day.plusDays(it.toLong() + 1)) }
        val text = (Answers.range("החודש", day, day.plusDays(20), items, at(9), zone).single() as Say).text
        assertEquals(true, text.endsWith(" ועוד 2 דברים."))
    }

    // --- part of day, past, find, reminders ---

    @Test
    fun eveningOnly() {
        val items = listOf(event("תור לרופא", 10), event("קונצרט", 19))
        assertEquals(listOf(Say("הערב יש לך: בשבע בערב קונצרט.")), Answers.dayPart(day, DayPart.EVENING, items, at(9), zone))
        assertEquals(
            listOf(Say("מחר בבוקר אין לך שום דבר מתוכנן.")),
            Answers.dayPart(day.plusDays(1), DayPart.MORNING, items, at(9), zone),
        )
    }

    @Test
    fun yesterday() {
        val items = listOf(event("תור לרופא", 10, date = day.minusDays(1)))
        assertEquals(listOf(Say("אתמול היה לך: בעשר תור לרופא.")), Answers.pastDay(day.minusDays(1), items, at(9), zone))
        assertEquals(listOf(Say("שלשום לא היה לך שום דבר מתוכנן.")), Answers.pastDay(day.minusDays(2), items, at(9), zone))
    }

    @Test
    fun findsByForgivingMatch() {
        val items = listOf(
            event("ביקור של בן", 11),
            event("תור לרופא", 10, date = day.plusDays(6)),
            AgendaItem("בדיקת דם", at(8, date = day.plusDays(1)), at(8, date = day.plusDays(1)) + 1, isMemoItem = true),
        )
        assertEquals(
            listOf(Say("תור לרופא: ביום שלישי, עשרים וארבעה בנובמבר, בעשר בבוקר.")),
            Answers.find(listOf("התור", "לרופא"), items, at(9), zone),
        )
        assertEquals(
            listOf(Say("בדיקת דם: מחר, תשעה עשר בנובמבר, בשמונה בבוקר.")),
            Answers.find(listOf("בדיקה", "הדם"), items, at(9), zone),
        )
        assertEquals(
            listOf(Say("ביקור של בן: היום, שמונה עשר בנובמבר, באחת עשרה בבוקר. כלומר בעוד שעתיים.")),
            Answers.find(listOf("הביקור"), items, at(9), zone),
        )
        assertEquals(
            listOf(Say("לא מצאתי ביומן משהו כזה בחודשיים הקרובים.")),
            Answers.find(listOf("ניתוח"), items, at(9), zone),
        )
    }

    @Test
    fun hisRemindersListed() {
        val memos = listOf(
            AgendaItem("לקנות לחם", at(17, date = day.plusDays(2)), at(17, date = day.plusDays(2)) + 1, isMemoItem = true),
            AgendaItem("בדיקת דם", at(8, date = day.plusDays(1)), at(8, date = day.plusDays(1)) + 1, isMemoItem = true),
        )
        assertEquals(
            listOf(Say("התזכורות שלך: מחר בשמונה בדיקת דם, ביום שישי בחמש לקנות לחם.")),
            Answers.reminders(memos, at(9), zone),
        )
        assertEquals(listOf(Say("אין לך תזכורות שהוספת.")), Answers.reminders(emptyList(), at(9), zone))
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
