package com.ben.kolcalendar.ui.alarm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.voice.HebrewAnswers
import com.ben.kolcalendar.voice.Listener
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlarmViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as KolApp).container

    sealed interface UiState {
        /** Opened before the service marked the alarm as ringing (normal for a second or two). */
        data object Loading : UiState
        data class Ringing(val texts: List<String>) : UiState
        /** Confirmed, or nothing left ringing: the screen should close. */
        data object Finished : UiState
    }

    private var sawRinging = false
    private val _confirmed = MutableStateFlow(false)
    /** Closes the screen if it was opened but nothing ever rings (e.g. confirmed from the notification). */
    private val _gaveUpWaiting = MutableStateFlow(false)
    private var listenJob: Job? = null

    val state: StateFlow<UiState> = combine(
        container.reminders.observeRinging(), _confirmed, _gaveUpWaiting,
    ) { ringing, confirmed, gaveUp ->
        when {
            confirmed -> UiState.Finished
            ringing.isNotEmpty() -> {
                sawRinging = true
                UiState.Ringing(ringing.map { it.spokenText })
            }
            sawRinging || gaveUp -> UiState.Finished
            else -> UiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState.Loading)

    val listening: StateFlow<Boolean> get() = _listening.asStateFlow()
    private val _listening = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            delay(LOADING_TIMEOUT_MILLIS)
            _gaveUpWaiting.value = true
        }
        // After each spoken reminder, open the microphone for a few seconds for "אישרתי"/"בסדר".
        viewModelScope.launch {
            container.ringingState.speaking.collect { speaking ->
                listenJob?.cancel()
                if (!speaking) listenJob = launch { listenForConfirm() }
            }
        }
    }

    private suspend fun listenForConfirm() {
        if (_confirmed.value || !container.listener.hasPermission()) return
        _listening.value = true
        try {
            val result = container.listener.listen(maxMillis = LISTEN_WINDOW_MILLIS)
            if (result is Listener.Result.Heard && HebrewAnswers.isConfirm(result.alternatives)) {
                confirm()
            }
        } finally {
            _listening.value = false
        }
    }

    /** A tap anywhere on the screen, or a recognised spoken confirmation. */
    fun confirm() {
        if (_confirmed.value) return
        _confirmed.value = true
        listenJob?.cancel()
        container.haptics.strongTap()
        viewModelScope.launch { container.confirmRinging(getApplication()) }
    }

    private companion object {
        const val LISTEN_WINDOW_MILLIS = 8_000L
        const val LOADING_TIMEOUT_MILLIS = 15_000L
    }
}
