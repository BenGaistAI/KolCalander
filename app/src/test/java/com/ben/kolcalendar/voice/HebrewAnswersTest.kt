package com.ben.kolcalendar.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HebrewAnswersTest {

    @Test
    fun confirmWords() {
        assertTrue(HebrewAnswers.isConfirm(listOf("אישרתי")))
        assertTrue(HebrewAnswers.isConfirm(listOf("בסדר")))
        assertTrue(HebrewAnswers.isConfirm(listOf("טוב בסדר תודה")))
        assertTrue(HebrewAnswers.isConfirm(listOf("משהו אחר", "אישרתי"))) // second alternative
        assertTrue(HebrewAnswers.isConfirm(listOf("בסדר.")))
        assertTrue(HebrewAnswers.isConfirm(listOf("OK")))
    }

    @Test
    fun nonConfirm() {
        assertFalse(HebrewAnswers.isConfirm(listOf("מה השעה")))
        assertFalse(HebrewAnswers.isConfirm(emptyList()))
        assertFalse(HebrewAnswers.isConfirm(listOf("לא שמעתי")))
        // Whole-word matching: "טובה" (a favor) must not match "טוב".
        assertFalse(HebrewAnswers.isConfirm(listOf("טובה")))
    }

    @Test
    fun yesAndNo() {
        assertTrue(HebrewAnswers.isYes(listOf("כן")))
        assertTrue(HebrewAnswers.isYes(listOf("נכון")))
        assertTrue(HebrewAnswers.isNo(listOf("לא")))
        assertTrue(HebrewAnswers.isNo(listOf("לא נכון")))
        assertFalse(HebrewAnswers.isYes(listOf("לא נכון")))
        assertFalse(HebrewAnswers.isYes(listOf("אולי")))
        assertFalse(HebrewAnswers.isNo(listOf("אולי")))
    }

    @Test
    fun niqqudAndPunctuationAreIgnored() {
        assertEquals(listOf("כן", "בסדר"), HebrewAnswers.words("כֵּן, בְּסֵדֶר!"))
    }
}
