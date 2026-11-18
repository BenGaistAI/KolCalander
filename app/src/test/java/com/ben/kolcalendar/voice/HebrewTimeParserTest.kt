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
        ok("ביום ראשון בעשר", day(22, 10), "ביום ראשון, עשרים ושניים בנובמבר, בעשר בבוקר")
        ok("בשבת בערב", day(21, 19), "בשבת, עשרים ואחד בנובמבר, בשבע בערב")
        ok("ביום רביעי", day(25, 9), "ביום רביעי, עשרים וחמישה בנובמבר, בתשע בבוקר") // today is Wednesday
        ok("מחרתיים בצהריים", day(20, 12), "מחרתיים בשתים עשרה בצהריים")
        ok("מחר", day(19, 9), "מחר בתשע בבוקר")
    }

    // --- relative days ---

    private fun date(y: Int, mo: Int, d: Int, h: Int, m: Int = 0) = LocalDateTime.of(y, mo, d, h, m)

    @Test
    fun relativeDays() {
        ok("בעוד יומיים", day(20, 9), "מחרתיים בתשע בבוקר")
        ok("בעוד יומיים בעשר", day(20, 10), "מחרתיים בעשר בבוקר")
        ok("בעוד יום", day(19, 9), "מחר בתשע בבוקר")
        ok("בעוד שלושה ימים", day(21, 9), "בשבת, עשרים ואחד בנובמבר, בתשע בבוקר")
        ok("בעוד 3 ימים בשש בערב", day(21, 18), "בשבת, עשרים ואחד בנובמבר, בשש בערב")
        ok("בעוד עשרה ימים", day(28, 9), "בשבת, עשרים ושמונה בנובמבר, בתשע בבוקר")
    }

    @Test
    fun relativeWeeksAndMonths() {
        ok("בעוד שבוע", day(25, 9), "ביום רביעי, עשרים וחמישה בנובמבר, בתשע בבוקר")
        ok("בעוד שבועיים", date(2026, 12, 2, 9), "ביום רביעי, שניים בדצמבר, בתשע בבוקר")
        ok("בעוד שלושה שבועות בשמונה", date(2026, 12, 9, 8), "ביום רביעי, תשעה בדצמבר, בשמונה בבוקר")
        ok("בעוד חודש", date(2026, 12, 18, 9), "ביום שישי, שמונה עשר בדצמבר, בתשע בבוקר")
        ok("בעוד חודשיים", date(2027, 1, 18, 9), "ביום שני, שמונה עשר בינואר 2027, בתשע בבוקר")
    }

    @Test
    fun nextWeek() {
        ok("בשבוע הבא", day(25, 9), "ביום רביעי, עשרים וחמישה בנובמבר, בתשע בבוקר")
        // "ביום שישי" alone is this Friday; "בשבוע הבא" moves it to next week's Friday.
        ok("ביום שישי בשבוע הבא בעשר", day(27, 10), "ביום שישי, עשרים ושבעה בנובמבר, בעשר בבוקר")
        ok("בשבוע הבא ביום ראשון", day(22, 9), "ביום ראשון, עשרים ושניים בנובמבר, בתשע בבוקר")
    }

    // --- explicit dates ---

    @Test
    fun numericDates() {
        ok("ב-21/11", day(21, 9), "בשבת, עשרים ואחד בנובמבר, בתשע בבוקר")
        ok("21.11 בעשר", day(21, 10), "בשבת, עשרים ואחד בנובמבר, בעשר בבוקר")
        ok("ב21/11 בשבע", day(21, 7), "בשבת, עשרים ואחד בנובמבר, בשבע בבוקר")
        ok("ב-5/12 בשש בערב", date(2026, 12, 5, 18), "בשבת, חמישה בדצמבר, בשש בערב")
        ok("21/11/2027", date(2027, 11, 21, 9), "ביום ראשון, עשרים ואחד בנובמבר 2027, בתשע בבוקר")
        ok("1/1/27 בצהריים", date(2027, 1, 1, 12), "ביום שישי, אחד בינואר 2027, בשתים עשרה בצהריים")
    }

    @Test
    fun realRecognizerOutputFromThePhone() {
        // Copied from the phone's log (Samsung, Speech Services by Google, 18 Nov 2026).
        assertEquals(
            Result.Ok(day(21, 9), "בשבת, עשרים ואחד בנובמבר, בתשע בבוקר"),
            HebrewTimeParser.parse(listOf("ב-21 ל-11", "ב-21.11", "ב-21", "ב-21 ל 11", "ב-211"), now),
        )
        assertEquals(
            Result.Ok(day(21, 8), "בשבת, עשרים ואחד בנובמבר, בשמונה בבוקר"),
            HebrewTimeParser.parse(listOf("ב-21 ל-11 בשעה 8:00", "ב-21 ל-11 בשעה 8", "ב-21.11 בשעה 8:00"), now),
        )
        assertEquals(
            Result.Ok(LocalDateTime.of(2026, 11, 30, 9, 0), "ביום שני, שלושים בנובמבר, בתשע בבוקר"),
            HebrewTimeParser.parse(listOf("ב-30 ל-11", "ב-30 ל 11", "ב 30 ל-11"), now),
        )
    }

    @Test
    fun saidDateIsRepeatedEvenWhenNear() {
        // He said a date, so he hears it back, not only "tomorrow".
        ok("ב-19/11", day(19, 9), "מחר, תשעה עשר בנובמבר, בתשע בבוקר")
        ok("בעשרים לאחת עשרה בעשר", day(20, 10), "מחרתיים, עשרים בנובמבר, בעשר בבוקר")
        // A named day stays short.
        ok("מחר בעשר", day(19, 10), "מחר בעשר בבוקר")
    }

    @Test
    fun dateThatAlreadyPassedMeansNextYear() {
        ok("ב-1/11", date(2027, 11, 1, 9), "ביום שני, אחד בנובמבר 2027, בתשע בבוקר")
    }

    @Test
    fun monthNames() {
        ok("ב-21 בנובמבר", day(21, 9), "בשבת, עשרים ואחד בנובמבר, בתשע בבוקר")
        ok("בעשרים ואחד בנובמבר בשש בערב", day(21, 18), "בשבת, עשרים ואחד בנובמבר, בשש בערב")
        ok("ה-5 לדצמבר", date(2026, 12, 5, 9), "בשבת, חמישה בדצמבר, בתשע בבוקר")
        ok("הראשון בדצמבר", date(2026, 12, 1, 9), "ביום שלישי, אחד בדצמבר, בתשע בבוקר")
        ok("ב-3 בינואר 2027 בעשר", date(2027, 1, 3, 10), "ביום ראשון, שלושה בינואר 2027, בעשר בבוקר")
        ok("שלושים בדצמבר", date(2026, 12, 30, 9), "ביום רביעי, שלושים בדצמבר, בתשע בבוקר")
    }

    @Test
    fun monthSaidAsNumber() {
        // Exactly as reported: phonetic spelling (א for ע) and the month as a number.
        ok("באשרים ואחת לאחת אשרה", day(21, 9), "בשבת, עשרים ואחד בנובמבר, בתשע בבוקר")
        ok("בעשרים ואחת לאחת עשרה", day(21, 9), "בשבת, עשרים ואחד בנובמבר, בתשע בבוקר")
        ok("בעשרים ואחד לאחד עשר בעשר", day(21, 10), "בשבת, עשרים ואחד בנובמבר, בעשר בבוקר")
        ok("ב-21 ל-11", day(21, 9), "בשבת, עשרים ואחד בנובמבר, בתשע בבוקר")
        ok("21 ל11 בשש בערב", day(21, 18), "בשבת, עשרים ואחד בנובמבר, בשש בערב")
        ok("בחמישה לשתים עשרה", date(2026, 12, 5, 9), "בשבת, חמישה בדצמבר, בתשע בבוקר")
        ok("בשלושה לאחת 2027", date(2027, 1, 3, 9), "ביום ראשון, שלושה בינואר 2027, בתשע בבוקר")
    }

    @Test
    fun quarterToIsStillATime() {
        // "לשש" after "רבע" is an hour, not a month.
        ok("מחר ברבע לשש", day(19, 17, 45), "מחר ברבע לשש אחר הצהריים")
    }

    @Test
    fun phoneticSpellings() {
        ok("בעוד שאה", day(18, 11), "בעוד שעה")
        ok("באוד חצי שאה", day(18, 10, 30), "בעוד חצי שעה")
        ok("מחר בארבא", day(19, 16), "מחר בארבע אחר הצהריים")
        ok("מחר בשבא בארב", day(19, 19), "מחר בשבע בערב")
        ok("בעשר ואשרים", day(18, 10, 20), "היום בעשר ועשרים בבוקר")
    }

    @Test
    fun dayOfMonth() {
        ok("ב-25 לחודש", day(25, 9), "ביום רביעי, עשרים וחמישה בנובמבר, בתשע בבוקר")
        ok("ב-10 לחודש", date(2026, 12, 10, 9), "ביום חמישי, עשרה בדצמבר, בתשע בבוקר") // 10 Nov passed
        ok("ב-5 בחודש הבא", date(2026, 12, 5, 9), "בשבת, חמישה בדצמבר, בתשע בבוקר")
    }

    @Test
    fun dottedTimeIsNotADate() {
        ok("ב-10.30", day(18, 10, 30), "היום בעשר וחצי בבוקר")
    }

    @Test
    fun impossibleDatesAreNotUnderstood() {
        assertEquals(Result.NotUnderstood, HebrewTimeParser.parse("31/11", now))
        assertEquals(Result.NotUnderstood, HebrewTimeParser.parse("שלושים ואחד בנובמבר", now))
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
