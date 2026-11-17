package com.ben.kolcalendar.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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
    /** True once the family finished the permissions setup screen at least once. */
    val setupCompleted: Boolean = false,
    /** Minutes between repeats of an unconfirmed reminder. */
    val repeatIntervalMinutes: Int = DEFAULT_REPEAT_INTERVAL,
    /** Total number of times an unconfirmed reminder is spoken. */
    val maxRings: Int = DEFAULT_MAX_RINGS,
) {
    companion object {
        const val DEFAULT_REPEAT_INTERVAL = 2
        const val DEFAULT_MAX_RINGS = 5
        val REPEAT_INTERVAL_RANGE = 1..15
        val MAX_RINGS_RANGE = 1..10
    }
}

class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            settingsPin = prefs[KEY_PIN],
            setupCompleted = prefs[KEY_SETUP_DONE] ?: false,
            repeatIntervalMinutes = prefs[KEY_REPEAT_INTERVAL] ?: AppSettings.DEFAULT_REPEAT_INTERVAL,
            maxRings = prefs[KEY_MAX_RINGS] ?: AppSettings.DEFAULT_MAX_RINGS,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setSettingsPin(pin: String?) {
        context.dataStore.edit { prefs ->
            if (pin == null) prefs.remove(KEY_PIN) else prefs[KEY_PIN] = pin
        }
    }

    suspend fun setSetupCompleted(done: Boolean) {
        context.dataStore.edit { it[KEY_SETUP_DONE] = done }
    }

    suspend fun setRepeatIntervalMinutes(minutes: Int) {
        context.dataStore.edit { it[KEY_REPEAT_INTERVAL] = minutes.coerceIn(AppSettings.REPEAT_INTERVAL_RANGE) }
    }

    suspend fun setMaxRings(count: Int) {
        context.dataStore.edit { it[KEY_MAX_RINGS] = count.coerceIn(AppSettings.MAX_RINGS_RANGE) }
    }

    companion object {
        private val KEY_PIN = stringPreferencesKey("settings_pin")
        private val KEY_SETUP_DONE = booleanPreferencesKey("setup_completed")
        private val KEY_REPEAT_INTERVAL = intPreferencesKey("repeat_interval_minutes")
        private val KEY_MAX_RINGS = intPreferencesKey("max_rings")

        fun isValidPin(pin: String): Boolean = pin.length in 4..8 && pin.all { it in '0'..'9' }
    }
}
