package com.ben.kolcalendar.voice

/**
 * Spoken Hebrew clock times, the way people say them: "בעשר", "בעשר וחצי", "ברבע לשש",
 * "בשבע בערב". Written out in words so TTS never reads digits awkwardly.
 */
object HebrewTime {

    /** Feminine numbers, used for hours ("בשלוש") and minutes ("ועשרים וחמש"). */
    private val UNITS = listOf("", "אחת", "שתיים", "שלוש", "ארבע", "חמש", "שש", "שבע", "שמונה", "תשע")
    private val TEENS = listOf(
        "עשר", "אחת עשרה", "שתים עשרה", "שלוש עשרה", "ארבע עשרה",
        "חמש עשרה", "שש עשרה", "שבע עשרה", "שמונה עשרה", "תשע עשרה",
    )
    private val TENS = listOf("", "", "עשרים", "שלושים", "ארבעים", "חמישים")

    val MONTHS = listOf(
        "ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני",
        "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר",
    )

    private val UNITS_M = listOf("", "אחד", "שניים", "שלושה", "ארבעה", "חמישה", "שישה", "שבעה", "שמונה", "תשעה")
    private val TEENS_M = listOf(
        "עשרה", "אחד עשר", "שנים עשר", "שלושה עשר", "ארבעה עשר",
        "חמישה עשר", "שישה עשר", "שבעה עשר", "שמונה עשר", "תשעה עשר",
    )

    /** 1..31 in masculine words, as days of the month are said: "עשרים ואחד בנובמבר". */
    fun masculineNumber(n: Int): String {
        require(n in 1..31) { "only 1..31 supported: $n" }
        return when {
            n < 10 -> UNITS_M[n]
            n < 20 -> TEENS_M[n - 10]
            n % 10 == 0 -> TENS[n / 10]
            else -> "${TENS[n / 10]} ו${UNITS_M[n % 10]}"
        }
    }

    /** 1..59 in feminine Hebrew words. */
    fun number(n: Int): String {
        require(n in 1..59) { "only 1..59 supported: $n" }
        return when {
            n < 10 -> UNITS[n]
            n < 20 -> TEENS[n - 10]
            n % 10 == 0 -> TENS[n / 10]
            else -> "${TENS[n / 10]} ו${UNITS[n % 10]}"
        }
    }

    /** Hour on a 12-hour clock in words: 0/12 → "שתים עשרה", 15 → "שלוש". */
    fun hourWord(hour24: Int): String {
        val h = hour24.mod(12)
        return if (h == 0) "שתים עשרה" else number(h)
    }

    /** The clock reading without "ב": "עשר", "עשר ורבע", "רבע לשש", "עשר ושלוש דקות". */
    fun clock(hour24: Int, minute: Int): String {
        val hour = hourWord(hour24)
        return when {
            minute == 0 -> hour
            minute == 15 -> "$hour ורבע"
            minute == 30 -> "$hour וחצי"
            minute == 45 -> "רבע ל${hourWord(hour24 + 1)}"
            minute % 5 == 0 -> "$hour ו${number(minute)}"
            else -> "$hour ו${number(minute)} דקות"
        }
    }

    fun partOfDay(hour24: Int): String = when (hour24) {
        in 4..11 -> "בבוקר"
        in 12..15 -> "בצהריים"
        in 16..17 -> "אחר הצהריים"
        in 18..22 -> "בערב" // "בשש בערב" is how people say 18:00
        else -> "בלילה"
    }

    /**
     * "בעשר", "בשלוש וחצי", "בשבע בערב". The part of the day is added when the hour is
     * ambiguous (before 8:00 or from 19:00), or always when [alwaysPartOfDay] is set.
     */
    fun at(hour24: Int, minute: Int, alwaysPartOfDay: Boolean = false): String {
        val needsPart = alwaysPartOfDay || hour24 < 8 || hour24 >= 19
        val base = "ב${clock(hour24, minute)}"
        return if (needsPart) "$base ${partOfDay(hour24)}" else base
    }
}
