package com.ben.kolcalendar.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MemoTextTest {

    @Test
    fun plainTextIsKept() {
        assertEquals("בדיקת דם", MemoText.clean("בדיקת דם"))
        assertEquals("לקנות לחם", MemoText.clean("לקנות לחם."))
    }

    @Test
    fun remindMeOpeningsAreRemoved() {
        assertEquals("בדיקת דם", MemoText.clean("תזכיר לי בדיקת דם"))
        assertEquals("לקחת כדור", MemoText.clean("תזכירי לי לקחת כדור"))
        assertEquals("אני צריך להתקשר לבן", MemoText.clean("תזכיר לי שאני צריך להתקשר לבן"))
        assertEquals("להתקשר לרופא", MemoText.clean("תזכורת: להתקשר לרופא"))
        assertEquals("לבדיקת דם", MemoText.clean("תזכורת לבדיקת דם"))
        assertEquals("שמן זית", MemoText.clean("תזכיר לי שמן זית")) // "ש" is part of the word here
    }

    @Test
    fun politeEndingsAreRemoved() {
        assertEquals("לקנות חלב", MemoText.clean("תזכיר לי לקנות חלב בבקשה"))
    }

    @Test
    fun nothingLeftMeansNothingHeard() {
        assertNull(MemoText.clean("תזכיר לי"))
        assertNull(MemoText.clean("  ...  "))
        assertNull(MemoText.clean(""))
    }

    @Test
    fun firstUsableAlternativeWins() {
        assertEquals("בדיקת דם", MemoText.clean(listOf("תזכיר לי", "בדיקת דם")))
    }
}
