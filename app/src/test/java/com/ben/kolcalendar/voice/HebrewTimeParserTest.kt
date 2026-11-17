package com.ben.kolcalendar.voice

import com.ben.kolcalendar.voice.HebrewTimeParser.Result
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class HebrewTimeParserTest {

    /** Wednesday 18 Nov 2026, 10:00. */
    private val now = LocalDateTime.of(2026, 11, 18, 10, 0)

    private fun ok(text: String, at: LocalDateTime, spoken: String, base: LocalDateTime = now) {
        assertEquals(text, Result.Ok(at, spoken), HebrewTimeParser.parse(text, base))
    }

    private fun day(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 11, d, h, m)

    // --- the phrases from the spec ---

    @Test fun inAnHour() = ok("בעוד שעה", day(18, 11), "בעוד שעה")
    @Test fun inHalfAnHour() = ok("בעוד חצי שעה", day(18, 10, 30), "בעוד חצי שעה")
    @Test fun todayAtSix() = ok("היום בשש", day(18, 18), "היום בשש בערב")
    @Test fun tomorrowAtTenMorning() = ok("מחר בעשר בבוקר", day(19, 10), "מחר בעשר בבוקר")
    @Test fun tomorrowEvening() = ok("מחר בערב", day(19, 19), "מחר בשבע בערב")

    // --- relative ---

    @Test
    fun relativeDurations() {
        ok("בעוד רבע שעה", day(18, 10, 15), "בעוד רבע שעה")
        ok("בעוד שעתיים", day(18, 12), "בעוד שעתיים")
        ok("בעוד שעה וחצי", day(18, 11, 30), "בעוד שעה וחצי")
        ok("בעוד 20 דקות", day(18, 10, 20), "בעוד 20 דקות")
        ok("בעוד עשר דקות", day(18, 10, 10), "בעוד 10 דקות")
        ok("בעוד שלוש שעות", day(18, 13), "בעוד 3 שעות")
        ok("בעוד עשרים וחמש דקות", day(18, 10, 25), "בעוד 25 דקות")
        ok("בעוד שעה ועשר דקות", day(18, 11, 10), "בעוד שעה ו-10 דקות")
        ok("תזכיר לי בעוד חמש דקות בבקשה", day(18, 10, 5), "בעוד 5 דקות")
        ok("עוד שעה", day(18, 11), "בעוד שעה")
    }

    @Test
    fun relativeDropsSeconds() {
        ok("בעוד שעה", day(18, 11), "בעוד שעה", base = now.withSecond(42))
    }

    // --- hours and minutes ---

    @Test
    fun minutesAfterTheHour() {
        ok("היום בשש וחצי", day(18, 18, 30), "היום בשש וחצי בערב")
        ok("בשמונה ורבע בערב", day(18, 20, 15), "היום בשמונה ורבע בערב")
        ok("ברבע לשש", day(18, 17, 45), "היום ברבע לשש אחר הצהריים")
        ok("היום בעשר ועשרים", day(18, 10, 20), "היום בעשר ועשרים בבוקר")
        ok("באחת עשרה", day(18, 11), "היום באחת עשרה בבוקר")
    }

    @Test
    fun digitsFromTheRecognizer() {
        ok("מחר ב-8", day(19, 8), "מחר בשמונה בבוקר")
        ok("מחר ב8 וחצי", day(19, 8, 30), "מחר בשמונה וחצי בבוקר")
        ok("18:30", day(18, 18, 30), "היום בשש וחצי בערב")
        ok("מחר 07:00", day(19, 7), "מחר בשבע בבוקר")
        ok("בשעה 5 אחרי הצהריים", day(18, 17), "היום בחמש אחר הצהריים")
        ok("מחר 10", day(19, 10), "מחר בעשר בבוקר")
    }

    @Test
    fun partOfDayDecidesAmPm() {
        ok("בשתיים בצהריים", day(18, 14), "היום בשתיים בצהריים")
        ok("מחר בשבע בבוקר", day(19, 7), "מחר בשבע בבוקר")
        ok("הלילה בעשר", day(18, 22), "היום בעשר בערב")
        ok("הערב", day(18, 19), "היום בשבע בערב")
    }

    @Test
    fun ambiguousHourPrefersSensibleDaytime() {
        ok("מחר בשש", day(19, 18), "מחר בשש בערב")     // 6:00 is too early, 18:00 it is
        ok("מחר בשבע", day(19, 7), "מחר בשבע בבוקר")           // both fit: the earlier one
        ok("ב-10", day(18, 22), "היום בעשר בערב")              // 10:00 is now, so 22:00
    }

    @Test
    fun timeAlreadyPassedTodayMovesToTomorrowWhenNoDaySaid() {
        ok("בשבע בבוקר", day(19, 7), "מחר בשבע בבוקר")
    }

    @Test
    fun timeAlreadyPassedTodayIsReportedWhenTodaySaid() {
        assertEquals(Result.InThePast, HebrewTimeParser.parse("היום בתשע בבוקר", now))
    }

    // --- days ---

    @Test
    fun weekdays() {
        ok("ביום שישי בעשר", day(20, 10), "מחרתיים בעשר בבוקר") // Friday is 2 days away
        ok("ביום ראשון בעשר", day(22, 10), "ביום ראשון בעשר בבוקר")
        ok("בשבת בערב", day(21, 19), "בשבת בשבע בערב")
        ok("ביום רביעי", day(25, 9), "ביום רביעי הבא בתשע בבוקר") // today is Wednesday
        ok("מחרתיים בצהריים", day(20, 12), "מחרתיים בשתים עשרה בצהריים")
        ok("מחר", day(19, 9), "מחר בתשע בבוקר")
    }

    // --- robustness ---

    @Test
    fun niqqudAndPunctuation() {
        ok("מָחָר, בְּעֶשֶׂר!", day(19, 10), "מחר בעשר בבוקר")
    }

    @Test
    fun notUnderstood() {
        assertEquals(Result.NotUnderstood, HebrewTimeParser.parse("לקנות לחם", now))
        assertEquals(Result.NotUnderstood, HebrewTimeParser.parse("", now))
        assertEquals(Result.NotUnderstood, HebrewTimeParser.parse("בעוד מעט", now))
    }

    @Test
    fun firstAlternativeThatParsesWins() {
        assertEquals(
            Result.Ok(day(19, 10), "מחר בעשר בבוקר"),
            HebrewTimeParser.parse(listOf("מחרבה שר", "מחר בעשר"), now),
        )
        assertEquals(Result.InThePast, HebrewTimeParser.parse(listOf("שלום", "היום בשמונה בבוקר"), now))
    }
}
