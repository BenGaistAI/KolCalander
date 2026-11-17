package com.ben.kolcalendar.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ben.kolcalendar.reminders.ReminderPlanner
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
    /** The shared Google Calendar to read (CalendarContract calendar id), or null if not chosen yet. */
    val calendarId: Long? = null,
    /** Minutes before each calendar event to remind; 0 = at the event time. */
    val eventOffsetsMinutes: List<Int> = ReminderPlanner.DEFAULT_OFFSETS_MINUTES,
    val morningSummaryEnabled: Boolean = true,
    /** Minutes after midnight; default 8:00. */
    val morningSummaryMinuteOfDay: Int = DEFAULT_MORNING_MINUTE,
) {
    companion object {
        const val DEFAULT_REPEAT_INTERVAL = 2
        const val DEFAULT_MAX_RINGS = 5
        const val DEFAULT_MORNING_MINUTE = 8 * 60
        val REPEAT_INTERVAL_RANGE = 1..15
        val MAX_RINGS_RANGE = 1..10

        /** Choices offered in settings for "remind me N minutes before". */
        val OFFSET_CHOICES = listOf(180, 120, 60, 30, 15, 0)
    }
}

class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            settingsPin = prefs[KEY_PIN],
            setupCompleted = prefs[KEY_SETUP_DONE] ?: false,
            repeatIntervalMinutes = prefs[KEY_REPEAT_INTERVAL] ?: AppSettings.DEFAULT_REPEAT_INTERVAL,
            maxRings = prefs[KEY_MAX_RINGS] ?: AppSettings.DEFAULT_MAX_RINGS,
            calendarId = prefs[KEY_CALENDAR_ID],
            eventOffsetsMinutes = prefs[KEY_OFFSETS]?.let(::parseOffsets) ?: ReminderPlanner.DEFAULT_OFFSETS_MINUTES,
            morningSummaryEnabled = prefs[KEY_MORNING_ON] ?: true,
            morningSummaryMinuteOfDay = prefs[KEY_MORNING_MINUTE] ?: AppSettings.DEFAULT_MORNING_MINUTE,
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

    suspend fun setCalendarId(id: Long?) {
        context.dataStore.edit { prefs ->
            if (id == null) prefs.remove(KEY_CALENDAR_ID) else prefs[KEY_CALENDAR_ID] = id
        }
    }

    suspend fun setEventOffsets(offsets: List<Int>) {
        context.dataStore.edit { it[KEY_OFFSETS] = offsets.distinct().sortedDescending().joinToString(",") }
    }

    suspend fun setMorningSummaryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_MORNING_ON] = enabled }
    }

    suspend fun setMorningSummaryMinuteOfDay(minute: Int) {
        context.dataStore.edit { it[KEY_MORNING_MINUTE] = minute.mod(24 * 60) }
    }

    companion object {
        private val KEY_PIN = stringPreferencesKey("settings_pin")
        private val KEY_SETUP_DONE = booleanPreferencesKey("setup_completed")
        private val KEY_REPEAT_INTERVAL = intPreferencesKey("repeat_interval_minutes")
        private val KEY_MAX_RINGS = intPreferencesKey("max_rings")
        private val KEY_CALENDAR_ID = longPreferencesKey("calendar_id")
        private val KEY_OFFSETS = stringPreferencesKey("event_offsets_minutes")
        private val KEY_MORNING_ON = booleanPreferencesKey("morning_summary_enabled")
        private val KEY_MORNING_MINUTE = intPreferencesKey("morning_summary_minute")

        fun isValidPin(pin: String): Boolean = pin.length in 4..8 && pin.all { it in '0'..'9' }

        /** "60,0" → [60, 0]. An empty string means the family turned off event reminders. */
        fun parseOffsets(raw: String): List<Int> =
            raw.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it >= 0 }
    }
}
