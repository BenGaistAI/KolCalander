package com.ben.kolcalendar.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class OffsetsParsingTest {

    @Test
    fun parsesStoredOffsets() {
        assertEquals(listOf(60, 0), SettingsRepository.parseOffsets("60,0"))
        assertEquals(listOf(120, 30), SettingsRepository.parseOffsets(" 120 , 30 "))
    }

    @Test
    fun emptyMeansNoEventReminders() {
        assertEquals(emptyList<Int>(), SettingsRepository.parseOffsets(""))
    }

    @Test
    fun junkAndNegativeValuesAreDropped() {
        assertEquals(listOf(15), SettingsRepository.parseOffsets("abc,-5,15"))
    }
}
