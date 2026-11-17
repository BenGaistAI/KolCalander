package com.ben.kolcalendar.data.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinValidationTest {

    @Test
    fun acceptsFourToEightDigits() {
        assertTrue(SettingsRepository.isValidPin("1234"))
        assertTrue(SettingsRepository.isValidPin("12345678"))
    }

    @Test
    fun rejectsWrongLengthOrNonDigits() {
        assertFalse(SettingsRepository.isValidPin("123"))
        assertFalse(SettingsRepository.isValidPin("123456789"))
        assertFalse(SettingsRepository.isValidPin("12a4"))
        assertFalse(SettingsRepository.isValidPin(""))
        assertFalse(SettingsRepository.isValidPin("١٢٣٤")) // Arabic-Indic digits
    }
}
