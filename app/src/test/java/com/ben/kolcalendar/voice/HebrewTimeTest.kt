package com.ben.kolcalendar.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class HebrewTimeTest {

    @Test
    fun numbers() {
        assertEquals("אחת", HebrewTime.number(1))
        assertEquals("עשר", HebrewTime.number(10))
        assertEquals("שתים עשרה", HebrewTime.number(12))
        assertEquals("עשרים", HebrewTime.number(20))
        assertEquals("עשרים וחמש", HebrewTime.number(25))
        assertEquals("חמישים ותשע", HebrewTime.number(59))
    }

    @Test
    fun wholeAndHalfHours() {
        assertEquals("בעשר", HebrewTime.at(10, 0))
        assertEquals("בשלוש", HebrewTime.at(15, 0))
        assertEquals("בעשר וחצי", HebrewTime.at(10, 30))
        assertEquals("בשמונה ורבע", HebrewTime.at(8, 15))
        assertEquals("בשתים עשרה", HebrewTime.at(12, 0))
    }

    @Test
    fun quarterTo() {
        assertEquals("ברבע לשש", HebrewTime.at(17, 45))
        assertEquals("ברבע לשתים עשרה", HebrewTime.at(11, 45))
    }

    @Test
    fun otherMinutes() {
        assertEquals("בעשר ועשרים", HebrewTime.at(10, 20))
        assertEquals("בעשר ועשרים וחמש", HebrewTime.at(10, 25))
        assertEquals("בעשר ושלוש דקות", HebrewTime.at(10, 3))
    }

    @Test
    fun ambiguousHoursGetPartOfDay() {
        assertEquals("בשבע בבוקר", HebrewTime.at(7, 0))
        assertEquals("בשבע בערב", HebrewTime.at(19, 0))
        assertEquals("בשתים עשרה בלילה", HebrewTime.at(0, 0))
        assertEquals("בעשר בבוקר", HebrewTime.at(10, 0, alwaysPartOfDay = true))
        assertEquals("בחמש אחר הצהריים", HebrewTime.at(17, 0, alwaysPartOfDay = true))
        assertEquals("בשש בערב", HebrewTime.at(18, 0, alwaysPartOfDay = true))
    }
}
