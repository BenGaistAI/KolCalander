package com.ben.kolcalendar.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Family-configurable settings. New settings are added here in later phases. */
data class AppSettings(
    /** PIN that guards the settings screen, or null when only the 3-second press is required. */
    val settingsPin: String? = null,
)

class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(settingsPin = prefs[KEY_PIN])
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setSettingsPin(pin: String?) {
        context.dataStore.edit { prefs ->
            if (pin == null) prefs.remove(KEY_PIN) else prefs[KEY_PIN] = pin
        }
    }

    companion object {
        private val KEY_PIN = stringPreferencesKey("settings_pin")

        fun isValidPin(pin: String): Boolean = pin.length in 4..8 && pin.all { it in '0'..'9' }
    }
}
