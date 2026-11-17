package com.ben.kolcalendar.reminders

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process signal between [AlarmService] (which speaks) and the alarm screen (which
 * listens for "אישרתי"). The screen only opens the microphone while nothing is being spoken.
 */
class RingingState {
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    fun setSpeaking(value: Boolean) {
        _speaking.value = value
    }
}
