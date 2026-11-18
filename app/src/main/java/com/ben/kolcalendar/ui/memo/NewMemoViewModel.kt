package com.ben.kolcalendar.ui.memo

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R
import com.ben.kolcalendar.voice.Beep
import com.ben.kolcalendar.voice.HebrewAnswers
import com.ben.kolcalendar.voice.HebrewTimeParser
import com.ben.kolcalendar.voice.Listener
import com.ben.kolcalendar.voice.MemoRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The spoken "new reminder" conversation:
 *   1. "אחרי הצפצוף, אמור מה להזכיר לך" → record his memo
 *   2. "מתי להזכיר לך?" → listen → [HebrewTimeParser]
 *   3. "אזכיר לך מחר בעשר בבוקר. נכון?" → כן / לא by voice or the big buttons
 *   4. save + schedule the alarm
 *
 * Nothing ever times out on him: after a few unheard attempts it stops listening and simply
 * waits for him to press a big button.
 */
class NewMemoViewModel(app: Application) : AndroidViewModel(app) {

    sealed interface Step {
        /** Speaking the instructions, before the beep. */
        data object Preparing : Step
        data object Recording : Step
        /** Nothing usable was recorded; waiting (as long as he needs) for the "הקלט" button. */
        data object ReadyToRecord : Step
        data class AskingWhen(val listening: Boolean) : Step
        data class Confirming(val spokenWhen: String, val listening: Boolean) : Step
        data object Saving : Step
        /** Leave the screen. */
        data object Finished : Step
    }

    private val container = (app as KolApp).container
    private val speaker = container.speaker
    private val listener = container.listener
    private val recorder = MemoRecorder(app)

    private val _step = MutableStateFlow<Step>(Step.Preparing)
    val step: StateFlow<Step> = _step.asStateFlow()

    private var started = false
    private var job: Job? = null
    private var recording: File? = null
    private var saved = false

    private fun text(@StringRes id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)

    init {
        // A reminder starting now would be recorded or misheard as his answer. It takes priority:
        // drop this unfinished memo quietly and let the alarm screen take over.
        viewModelScope.launch {
            // "speaking", not "ringing": an alarm stays ringing quietly between its repeats.
            container.ringingState.speaking.collect { alarmSpeaking ->
                val step = _step.value
                if (alarmSpeaking && step != Step.Finished && step != Step.Saving && started) {
                    job?.cancel()
                    recorder.stopAndDiscard()
                    finishCancelled()
                    speaker.stop()
                    finish()
                }
            }
        }
    }

    /** Called once when the screen opens. */
    fun start() {
        if (started) return
        started = true
        run { beginRecording() }
    }

    // ------------------------------------------------------------ 1. record

    private suspend fun beginRecording() {
        if (!listener.hasPermission()) {
            say(R.string.say_no_mic_permission)
            finish()
            return
        }
        _step.value = Step.Preparing
        say(R.string.say_memo_prompt)
        withContext(Dispatchers.IO) { Beep.play() }

        val file = container.memos.newRecordingFile()
        if (!recorder.start(file)) {
            say(R.string.say_record_failed)
            finish()
            return
        }
        _step.value = Step.Recording
        watchForSilence()
    }

    /** Stops by itself a moment after he stops talking, so he doesn't have to find a button. */
    private suspend fun watchForSilence() {
        var elapsed = 0L
        var heardSpeech = false
        var quietFor = 0L
        while (recorder.isRecording) {
            delay(POLL_MS)
            elapsed += POLL_MS
            val amp = recorder.amplitude()
            if (amp > SPEECH_LEVEL) {
                heardSpeech = true
                quietFor = 0
            } else if (amp < SILENCE_LEVEL) {
                quietFor += POLL_MS
            }
            when {
                heardSpeech && quietFor >= END_SILENCE_MS -> return finishRecording()
                !heardSpeech && elapsed >= NOTHING_SAID_MS -> {
                    // Don't give up on him: stop the microphone and wait for the big button.
                    recorder.stopAndDiscard()
                    _step.value = Step.ReadyToRecord
                    say(R.string.say_memo_nothing_heard)
                    return
                }
                elapsed >= MAX_RECORDING_MS -> return finishRecording()
            }
        }
    }

    /** The big "סיימתי" button. */
    fun onDoneRecordingPressed() = run { finishRecording() }

    /** The big "הקלט" button, after a recording that didn't work out. */
    fun onRecordAgainPressed() = run { beginRecording() }

    private suspend fun finishRecording() {
        val file = recorder.stop()
        if (file == null) {
            _step.value = Step.ReadyToRecord
            say(R.string.say_memo_too_short)
            return
        }
        recording = file
        say(R.string.say_memo_recorded)
        askWhen(text(R.string.say_ask_when))
    }

    // ------------------------------------------------------------ 2. when?

    /** The big "אמור מתי" button (after he stopped answering, or to try again). */
    fun onSayWhenPressed() = run { askWhen(text(R.string.say_ask_when_short)) }

    private suspend fun askWhen(firstPrompt: String) {
        var prompt = firstPrompt
        repeat(MAX_LISTEN_ATTEMPTS) {
            _step.value = Step.AskingWhen(listening = false)
            speaker.speakAndWait(prompt)
            _step.value = Step.AskingWhen(listening = true)
            val result = listener.listen(LISTEN_MS)
            _step.value = Step.AskingWhen(listening = false)

            prompt = when (result) {
                is Listener.Result.Heard -> when (val parsed = HebrewTimeParser.parse(result.alternatives, LocalDateTime.now())) {
                    is HebrewTimeParser.Result.Ok -> return confirm(parsed)
                    HebrewTimeParser.Result.InThePast -> text(R.string.say_when_in_past)
                    HebrewTimeParser.Result.NotUnderstood -> text(R.string.say_when_not_understood)
                }
                Listener.Result.NothingHeard -> text(R.string.say_when_not_heard)
                Listener.Result.NoPermission -> {
                    say(R.string.say_no_mic_permission)
                    finishCancelled()
                    finish()
                    return
                }
                Listener.Result.NotAvailable -> return say(R.string.say_recognition_unavailable)
                // Asking again won't help without internet; the "אמור מתי" button stays for later.
                Listener.Result.NoInternet -> return say(R.string.say_no_internet)
                is Listener.Result.Failed -> text(R.string.say_recognition_error)
            }
        }
        // Stop asking; the big "אמור מתי" button stays on screen. No rush.
        say(R.string.say_when_press_button)
    }

    // ------------------------------------------------------------ 3. confirm

    private suspend fun confirm(parsed: HebrewTimeParser.Result.Ok) {
        pendingTime = parsed
        var prompt = text(R.string.say_confirm_when, parsed.spoken)
        repeat(MAX_CONFIRM_ATTEMPTS) {
            _step.value = Step.Confirming(parsed.spoken, listening = false)
            speaker.speakAndWait(prompt)
            _step.value = Step.Confirming(parsed.spoken, listening = true)
            val result = listener.listen(LISTEN_MS)
            _step.value = Step.Confirming(parsed.spoken, listening = false)
            if (result is Listener.Result.Heard) {
                if (HebrewAnswers.isNo(result.alternatives)) return answerNo()
                if (HebrewAnswers.isYes(result.alternatives)) return answerYes()
            }
            prompt = text(R.string.say_confirm_not_understood)
        }
        say(R.string.say_confirm_press_button)
    }

    private var pendingTime: HebrewTimeParser.Result.Ok? = null

    fun onYesPressed() = run { answerYes() }
    fun onNoPressed() = run { answerNo() }

    private suspend fun answerYes() {
        val time = pendingTime ?: return
        val file = recording ?: return
        _step.value = Step.Saving
        val triggerAt = time.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        withContext(NonCancellable) {
            container.memos.save(file, triggerAt, time.spoken, text(R.string.say_memo_alarm))
            saved = true
        }
        say(R.string.say_memo_saved, time.spoken)
        finish()
    }

    private suspend fun answerNo() {
        pendingTime = null
        askWhen(text(R.string.say_when_again))
    }

    // ------------------------------------------------------------ cancel / finish

    /** The big "ביטול" button, or the back button. */
    fun onCancelPressed() = run {
        recorder.stopAndDiscard()
        finishCancelled()
        say(R.string.say_memo_cancelled)
        finish()
    }

    private fun finishCancelled() {
        if (!saved) recording?.delete()
        recording = null
    }

    private fun finish() {
        _step.value = Step.Finished
    }

    private suspend fun say(@StringRes id: Int, vararg args: Any) = speaker.speakAndWait(text(id, *args))

    /** Each button starts a new step and cancels whatever was going on (e.g. listening). */
    private fun run(block: suspend () -> Unit) {
        job?.cancel()
        job = viewModelScope.launch { block() }
    }

    override fun onCleared() {
        recorder.stopAndDiscard()
        finishCancelled()
        super.onCleared()
    }

    private companion object {
        const val POLL_MS = 200L
        const val SPEECH_LEVEL = 2_500
        const val SILENCE_LEVEL = 1_500
        const val END_SILENCE_MS = 2_500L
        const val NOTHING_SAID_MS = 20_000L
        const val MAX_RECORDING_MS = 60_000L
        const val LISTEN_MS = 10_000L
        const val MAX_LISTEN_ATTEMPTS = 3
        const val MAX_CONFIRM_ATTEMPTS = 3
    }
}
