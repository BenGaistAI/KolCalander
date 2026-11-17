package com.ben.kolcalendar.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R
import com.ben.kolcalendar.data.settings.AppSettings
import com.ben.kolcalendar.data.settings.SettingsRepository
import com.ben.kolcalendar.voice.Speaker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as KolApp).container
    private val repo = container.settings
    private val speaker = container.speaker

    val settings: StateFlow<AppSettings?> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val ttsStatus: StateFlow<Speaker.Status> = speaker.status

    fun testVoice() = speaker.speak(getApplication<Application>().getString(R.string.say_voice_test))

    /** @return false if the PIN is not 4–8 digits. */
    fun savePin(pin: String): Boolean {
        if (!SettingsRepository.isValidPin(pin)) return false
        viewModelScope.launch { repo.setSettingsPin(pin) }
        return true
    }

    fun removePin() {
        viewModelScope.launch { repo.setSettingsPin(null) }
    }

    fun setRepeatInterval(minutes: Int) {
        viewModelScope.launch { repo.setRepeatIntervalMinutes(minutes) }
    }

    fun setMaxRings(count: Int) {
        viewModelScope.launch { repo.setMaxRings(count) }
    }

    fun scheduleTestReminder() {
        viewModelScope.launch { container.scheduleTestReminder(TEST_REMINDER_DELAY_MILLIS) }
    }

    fun markSetupCompleted() {
        viewModelScope.launch { repo.setSetupCompleted(true) }
    }

    suspend fun isSetupCompleted(): Boolean = repo.current().setupCompleted

    suspend fun isPinRequired(): Boolean = repo.current().settingsPin != null

    suspend fun checkPin(entered: String): Boolean = repo.current().settingsPin == entered

    companion object {
        /** Enough time to press the power button and put the phone down. */
        const val TEST_REMINDER_DELAY_MILLIS = 15_000L
    }
}
