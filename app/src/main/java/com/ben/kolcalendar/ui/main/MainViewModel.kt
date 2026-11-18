package com.ben.kolcalendar.ui.main

import android.app.Application
import android.media.AudioAttributes
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R
import com.ben.kolcalendar.voice.AudioPlayer
import com.ben.kolcalendar.voice.Listener
import com.ben.kolcalendar.voice.Question
import com.ben.kolcalendar.voice.QuestionParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainViewModel(app: Application) : AndroidViewModel(app) {

    enum class AskState { IDLE, LISTENING, ANSWERING }

    private val container = (app as KolApp).container
    private val speaker = container.speaker
    private val listener = container.listener

    private val _askState = MutableStateFlow(AskState.IDLE)
    val askState: StateFlow<AskState> = _askState.asStateFlow()

    private var welcomed = false
    private var askJob: Job? = null

    private fun text(@StringRes id: Int) = getApplication<Application>().getString(id)

    init {
        // A reminder takes priority: stop listening/answering so the two don't talk over each other.
        viewModelScope.launch {
            container.ringingState.speaking.collect { alarmSpeaking ->
                if (alarmSpeaking && askJob?.isActive == true) stopTalking()
            }
        }
    }

    /**
     * Says how to use the screen once per app launch. Skipped under TalkBack, which
     * already reads the buttons and would otherwise talk over us.
     */
    fun onScreenShown(talkBackOn: Boolean) {
        if (welcomed || talkBackOn) return
        welcomed = true
        speaker.speak(text(R.string.say_welcome))
    }

    /** "שאל": ask what he wants to know, listen, answer out loud. Pressing again starts over. */
    fun onAskPressed() {
        askJob?.cancel()
        askJob = viewModelScope.launch {
            try {
                ask()
            } finally {
                _askState.value = AskState.IDLE
            }
        }
    }

    private suspend fun ask() {
        if (!listener.hasPermission()) return say(R.string.say_no_mic_permission)

        var prompt = text(R.string.say_ask_prompt)
        repeat(ASK_ATTEMPTS) { attempt ->
            _askState.value = AskState.ANSWERING
            speaker.speakAndWait(prompt)
            _askState.value = AskState.LISTENING
            val result = listener.listen()
            _askState.value = AskState.ANSWERING

            val retry: String = when (result) {
                is Listener.Result.Heard -> {
                    val question = QuestionParser.parse(result.alternatives, LocalDate.now())
                    if (question != Question.Unknown) return answer(question)
                    text(R.string.say_ask_not_understood)
                }
                Listener.Result.NothingHeard -> text(R.string.say_ask_not_heard)
                Listener.Result.NoInternet -> return say(R.string.say_no_internet_short)
                Listener.Result.NoPermission -> return say(R.string.say_no_mic_permission)
                Listener.Result.NotAvailable -> return say(R.string.say_recognition_unavailable)
                is Listener.Result.Failed -> text(R.string.say_ask_error)
            }
            if (attempt == ASK_ATTEMPTS - 1) return say(R.string.say_ask_give_up)
            prompt = retry
        }
    }

    private suspend fun answer(question: Question) {
        val parts = try {
            container.agenda.answer(question)
        } catch (e: Exception) {
            Log.e(TAG, "couldn't build answer", e)
            return say(R.string.say_calendar_error)
        }
        AudioPlayer.playSequence(parts, speaker, AudioAttributes.USAGE_ASSISTANT)
    }

    private suspend fun say(@StringRes id: Int) = speaker.speakAndWait(text(id))

    /** Settings entry is for family; stop talking so it doesn't follow them in. */
    fun onLeavingForSettings() = stopTalking()

    /** The new-reminder screen speaks its own instructions right away. */
    fun onLeavingForNewReminder() = stopTalking()

    private fun stopTalking() {
        askJob?.cancel()
        speaker.stop()
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val ASK_ATTEMPTS = 2
    }
}
