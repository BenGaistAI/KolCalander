package com.ben.kolcalendar.ui.memo

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R
import com.ben.kolcalendar.voice.HebrewAnswers
import com.ben.kolcalendar.voice.HebrewTimeParser
import com.ben.kolcalendar.voice.Listener
import com.ben.kolcalendar.voice.MemoText
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The spoken "new reminder" conversation:
 *   1. "מה להזכיר לך?" → listen → "בדיקת דם" ([MemoText] cleans it up)
 *   2. "שמעתי: בדיקת דם. מתי להזכיר לך?" → listen → [HebrewTimeParser]
 *   3. "אזכיר לך מחר בעשר בבוקר: בדיקת דם. נכון?" → כן / לא / a corrected time
 *   4. save + schedule; when it fires the alarm says "תזכורת: בדיקת דם"
 *
 * Nothing ever times out on him: after a few unheard attempts it stops listening and simply
 * waits for him to press a big button.
 */
class NewMemoViewModel(app: Application) : AndroidViewModel(app) {

    sealed interface Step {
        data class AskingWhat(val listening: Boolean) : Step
        data class AskingWhen(val what: String, val listening: Boolean) : Step
        data class Confirming(val what: String, val spokenWhen: String, val listening: Boolean) : Step
        data object Saving : Step
        /** Leave the screen. */
        data object Finished : Step
    }

    private val container = (app as KolApp).container
    private val speaker = container.speaker
    private val listener = container.listener

    private val _step = MutableStateFlow<Step>(Step.AskingWhat(listening = false))
    val step: StateFlow<Step> = _step.asStateFlow()

    private var started = false
    private var job: Job? = null
    private var what: String? = null
    private var pendingTime: HebrewTimeParser.Result.Ok? = null

    private fun text(@StringRes id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)

    init {
        // A reminder that starts speaking now would be misheard as his answer. It takes
        // priority: drop this unfinished one quietly and let the alarm screen take over.
        viewModelScope.launch {
            container.ringingState.speaking.collect { alarmSpeaking ->
                val step = _step.value
                if (alarmSpeaking && started && step != Step.Finished && step != Step.Saving) {
                    job?.cancel()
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
        run { askWhat(text(R.string.say_memo_prompt)) }
    }

    // ------------------------------------------------------------ 1. what?

    /** The big "אמור מה" button (after he stopped answering, or to try again). */
    fun onSayWhatPressed() = run { askWhat(text(R.string.say_memo_prompt)) }

    private suspend fun askWhat(firstPrompt: String) {
        if (!listener.hasPermission()) {
            say(R.string.say_no_mic_permission)
            return finish()
        }
        var prompt = firstPrompt
        repeat(MAX_LISTEN_ATTEMPTS) {
            _step.value = Step.AskingWhat(listening = false)
            speaker.speakAndWait(prompt)
            _step.value = Step.AskingWhat(listening = true)
            val result = listener.listen(WHAT_LISTEN_MS)
            _step.value = Step.AskingWhat(listening = false)

            prompt = when (result) {
                is Listener.Result.Heard -> {
                    val heard = MemoText.clean(result.alternatives)
                    if (heard != null) {
                        what = heard
                        say(R.string.say_memo_heard, heard)
                        return askWhen(text(R.string.say_ask_when))
                    }
                    text(R.string.say_what_not_heard)
                }
                Listener.Result.NothingHeard -> text(R.string.say_what_not_heard)
                Listener.Result.NoInternet -> return say(R.string.say_no_internet)
                Listener.Result.NoPermission -> {
                    say(R.string.say_no_mic_permission)
                    return finish()
                }
                Listener.Result.NotAvailable -> return say(R.string.say_recognition_unavailable)
                is Listener.Result.Failed -> text(R.string.say_recognition_error_what)
            }
        }
        // Stop asking; the big "אמור מה" button stays on screen. No rush.
        say(R.string.say_what_press_button)
    }

    // ------------------------------------------------------------ 2. when?

    /** The big "אמור מתי" button (after he stopped answering, or to try again). */
    fun onSayWhenPressed() = run { askWhen(text(R.string.say_ask_when)) }

    private suspend fun askWhen(firstPrompt: String) {
        val what = what ?: return askWhat(text(R.string.say_memo_prompt))
        var prompt = firstPrompt
        repeat(MAX_LISTEN_ATTEMPTS) {
            _step.value = Step.AskingWhen(what, listening = false)
            speaker.speakAndWait(prompt)
            _step.value = Step.AskingWhen(what, listening = true)
            val result = listener.listen(LISTEN_MS)
            _step.value = Step.AskingWhen(what, listening = false)

            prompt = when (result) {
                is Listener.Result.Heard -> when (val parsed = HebrewTimeParser.parse(result.alternatives, LocalDateTime.now())) {
                    is HebrewTimeParser.Result.Ok -> return confirm(parsed)
                    HebrewTimeParser.Result.InThePast -> text(R.string.say_when_in_past)
                    HebrewTimeParser.Result.NotUnderstood -> text(R.string.say_when_not_understood)
                }
                Listener.Result.NothingHeard -> text(R.string.say_when_not_heard)
                Listener.Result.NoInternet -> return say(R.string.say_no_internet)
                Listener.Result.NoPermission -> {
                    say(R.string.say_no_mic_permission)
                    return finish()
                }
                Listener.Result.NotAvailable -> return say(R.string.say_recognition_unavailable)
                is Listener.Result.Failed -> text(R.string.say_recognition_error)
            }
        }
        say(R.string.say_when_press_button)
    }

    // ------------------------------------------------------------ 3. confirm

    private suspend fun confirm(parsed: HebrewTimeParser.Result.Ok) {
        val what = what ?: return askWhat(text(R.string.say_memo_prompt))
        pendingTime = parsed
        var prompt = text(R.string.say_confirm_when, parsed.spoken, what)
        repeat(MAX_CONFIRM_ATTEMPTS) {
            _step.value = Step.Confirming(what, parsed.spoken, listening = false)
            speaker.speakAndWait(prompt)
            _step.value = Step.Confirming(what, parsed.spoken, listening = true)
            val result = listener.listen(LISTEN_MS)
            _step.value = Step.Confirming(what, parsed.spoken, listening = false)
            if (result is Listener.Result.Heard) {
                // He may answer with a (corrected) time instead of כן/לא: "לא, ב-21 ל-11 בשמונה".
                val corrected = HebrewTimeParser.parse(result.alternatives, LocalDateTime.now())
                if (corrected is HebrewTimeParser.Result.Ok) {
                    return if (corrected.at == parsed.at) answerYes() else confirm(corrected)
                }
                if (HebrewAnswers.isNo(result.alternatives)) return answerNo()
                if (HebrewAnswers.isYes(result.alternatives)) return answerYes()
            }
            prompt = text(R.string.say_confirm_not_understood)
        }
        say(R.string.say_confirm_press_button)
    }

    fun onYesPressed() = run { answerYes() }
    fun onNoPressed() = run { answerNo() }

    private suspend fun answerYes() {
        val time = pendingTime ?: return
        val what = what ?: return
        _step.value = Step.Saving
        val triggerAt = time.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        withContext(NonCancellable) {
            container.memos.save(what, triggerAt, time.spoken, text(R.string.say_memo_alarm, what))
        }
        say(R.string.say_memo_saved, time.spoken, what)
        finish()
    }

    /** Something was wrong (the words or the time): start over from "מה להזכיר לך?". */
    private suspend fun answerNo() {
        pendingTime = null
        what = null
        askWhat(text(R.string.say_memo_start_over))
    }

    // ------------------------------------------------------------ cancel / finish

    /** The big "ביטול" button, or the back button. */
    fun onCancelPressed() = run {
        say(R.string.say_memo_cancelled)
        finish()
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

    private companion object {
        /** Saying what to remember can take a moment longer than saying when. */
        const val WHAT_LISTEN_MS = 15_000L
        const val LISTEN_MS = 10_000L
        const val MAX_LISTEN_ATTEMPTS = 3
        const val MAX_CONFIRM_ATTEMPTS = 3
    }
}
