package com.ben.kolcalendar.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R
import com.ben.kolcalendar.data.calendar.CalendarEvent
import com.ben.kolcalendar.data.calendar.CalendarInfo
import com.ben.kolcalendar.data.db.MemoEntity
import com.ben.kolcalendar.data.db.SilencedEventEntity
import com.ben.kolcalendar.voice.AudioPlayer
import android.media.AudioAttributes
import com.ben.kolcalendar.data.settings.AppSettings
import com.ben.kolcalendar.data.settings.SettingsRepository
import com.ben.kolcalendar.voice.Speaker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as KolApp).container
    private val repo = container.settings
    private val speaker = container.speaker

    val settings: StateFlow<AppSettings?> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val ttsStatus: StateFlow<Speaker.Status> = speaker.status

    // --- Shared calendar ---

    private val _calendars = MutableStateFlow<List<CalendarInfo>>(emptyList())
    val calendars: StateFlow<List<CalendarInfo>> = _calendars.asStateFlow()

    /** Next events from the chosen calendar, so the family can see the sync works. null = not loaded. */
    private val _upcoming = MutableStateFlow<List<CalendarEvent>?>(null)
    val upcoming: StateFlow<List<CalendarEvent>?> = _upcoming.asStateFlow()

    private val _hasCalendarPermission = MutableStateFlow(false)
    val hasCalendarPermission: StateFlow<Boolean> = _hasCalendarPermission.asStateFlow()

    fun refreshCalendar() {
        viewModelScope.launch {
            val cal = container.calendarRepository
            _hasCalendarPermission.value = cal.hasPermission()
            _calendars.value = cal.listCalendars()
            val id = repo.current().calendarId
            _upcoming.value = if (id == null || !cal.hasPermission()) emptyList() else {
                val now = System.currentTimeMillis()
                runCatching { cal.instances(id, now, now + UPCOMING_WINDOW_MILLIS) }.getOrDefault(emptyList())
                    .filter { it.endMillis > now }
                    .take(UPCOMING_COUNT)
            }
        }
    }

    fun selectCalendar(id: Long) {
        viewModelScope.launch {
            repo.setCalendarId(id)
            container.calendarSync.requestSync()
            refreshCalendar()
        }
    }

    fun setOffsetEnabled(minutes: Int, enabled: Boolean) {
        viewModelScope.launch {
            val current = repo.current().eventOffsetsMinutes
            repo.setEventOffsets(if (enabled) current + minutes else current - minutes)
            container.calendarSync.requestSync()
        }
    }

    fun setMorningEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setMorningSummaryEnabled(enabled)
            container.calendarSync.requestSync()
        }
    }

    fun setMorningMinute(minute: Int) {
        viewModelScope.launch {
            repo.setMorningSummaryMinuteOfDay(minute)
            container.calendarSync.requestSync()
        }
    }

    fun testMorningSummary() {
        viewModelScope.launch { container.scheduleTestMorningSummary(TEST_REMINDER_DELAY_MILLIS) }
    }

    // --- His recorded memos ---

    val memos: StateFlow<List<MemoEntity>> =
        container.memos.observeUpcoming().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playMemo(memo: MemoEntity) {
        val audio = memo.audioPath
        if (audio != null) viewModelScope.launch { AudioPlayer.play(audio, AudioAttributes.USAGE_ASSISTANT) }
        else memo.text?.let { speaker.speak(it) }
    }

    fun deleteMemo(memo: MemoEntity) {
        viewModelScope.launch { container.memos.delete(memo.id) }
    }

    // --- Calendar events he silenced by voice ---

    val silenced: StateFlow<List<SilencedEventEntity>> = container.database.silencedEventDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Family undo: remind him about this event again. */
    fun unsilence(event: SilencedEventEntity) {
        viewModelScope.launch {
            container.database.silencedEventDao().delete(event.eventId, event.beginMillis)
            container.calendarSync.requestSync()
        }
    }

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
        private const val UPCOMING_WINDOW_MILLIS = 7L * 24 * 60 * 60_000L
        private const val UPCOMING_COUNT = 8
    }
}
