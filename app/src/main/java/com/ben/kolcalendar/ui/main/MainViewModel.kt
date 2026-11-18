package com.ben.kolcalendar.ui.main

import android.app.Application
import android.media.AudioAttributes
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R
import com.ben.kolcalendar.reminders.AgendaItem
import com.ben.kolcalendar.reminders.ReminderEdits
import com.ben.kolcalendar.voice.AudioPlayer
import com.ben.kolcalendar.voice.EditAction
import com.ben.kolcalendar.voice.HebrewAnswers
import com.ben.kolcalendar.voice.HebrewTimeParser
import com.ben.kolcalendar.voice.Listener
import com.ben.kolcalendar.voice.Question
import com.ben.kolcalendar.voice.QuestionParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MainViewModel(app: Application) : AndroidViewModel(app) {

    enum class AskState { IDLE, LISTENING, ANSWERING }

    private val container = (app as KolApp).container
    private val speaker = container.speaker
    private val listener = container.listener

    private val _askState = MutableStateFlow(AskState.IDLE)
    val askState: StateFlow<AskState> = _askState.asStateFlow()

    /**
     * Set while a yes/no question is open ("למחוק את: בדיקת דם, מחר בעשר בבוקר?"). The main
     * screen then shows two huge buttons כן / לא instead of שאל / תזכורת חדשה.
     */
    private val _confirmPrompt = MutableStateFlow<String?>(null)
    val confirmPrompt: StateFlow<String?> = _confirmPrompt.asStateFlow()
    private var pendingAnswer: CompletableDeferred<Boolean>? = null

    private var welcomed = false
    private var askJob: Job? = null

    private fun text(@StringRes id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)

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

    fun onYesPressed() {
        pendingAnswer?.complete(true)
    }

    fun onNoPressed() {
        pendingAnswer?.complete(false)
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
                    if (question is Question.Edit) return edit(question)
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

    // ------------------------------------------------------------ delete / move by voice

    /**
     * "תמחק את בדיקת הדם" / "תזיז את בדיקת הדם למחר בשמונה". Offers the matching reminders
     * one at a time and changes nothing without a "כן" (spoken or tapped).
     * Calendar events belong to the family: they can only be silenced on his phone.
     */
    private suspend fun edit(q: Question.Edit) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val items = try {
            container.agenda.editableItems()
        } catch (e: Exception) {
            Log.e(TAG, "couldn't load reminders", e)
            return say(R.string.say_calendar_error)
        }
        val found = ReminderEdits.candidates(items, q.keywords, q.date, q.part, now, zone)
        if (found.isEmpty()) return say(R.string.say_edit_not_found)

        var newTime: HebrewTimeParser.Result.Ok? = null
        if (q.action == EditAction.MOVE && q.newTimeText != null) {
            when (val p = HebrewTimeParser.parse(q.newTimeText, LocalDateTime.now())) {
                is HebrewTimeParser.Result.Ok -> newTime = p
                HebrewTimeParser.Result.InThePast -> say(R.string.say_when_in_past_short)
                HebrewTimeParser.Result.NotUnderstood -> Unit // ask for it after he picks
            }
        }

        if (found.size > 1) speaker.speakAndWait(text(R.string.say_edit_found_several, found.size))
        for (item in found) {
            val desc = ReminderEdits.describe(item, now, zone)
            if (item.isMemoItem) {
                val prompt = when {
                    q.action == EditAction.DELETE -> text(R.string.say_edit_delete_q, desc)
                    newTime != null -> text(R.string.say_edit_move_to_q, desc, newTime.spoken)
                    else -> text(R.string.say_edit_move_q, desc)
                }
                if (!askYesNo(prompt)) continue
                return when (q.action) {
                    EditAction.DELETE -> {
                        item.memoId?.let { container.memos.delete(it) }
                        say(R.string.say_edit_deleted)
                    }
                    EditAction.MOVE -> moveMemo(item, newTime, zone)
                }
            } else {
                when (q.action) {
                    EditAction.DELETE -> if (askYesNo(text(R.string.say_edit_silence_q, desc))) {
                        container.agenda.silence(item)
                        return say(R.string.say_edit_silenced)
                    }
                    EditAction.MOVE -> {
                        speaker.speakAndWait(text(R.string.say_edit_cannot_move, desc))
                        if (found.size == 1) return
                    }
                }
            }
        }
        say(R.string.say_edit_nothing_changed)
    }

    private suspend fun moveMemo(item: AgendaItem, saidTime: HebrewTimeParser.Result.Ok?, zone: ZoneId) {
        val memoId = item.memoId ?: return
        val time = saidTime ?: run {
            val asked = askNewTime() ?: return say(R.string.say_edit_nothing_changed)
            if (!askYesNo(text(R.string.say_edit_new_time_q, asked.spoken))) return say(R.string.say_edit_nothing_changed)
            asked
        }
        val trigger = time.at.atZone(zone).toInstant().toEpochMilli()
        val alarmText = if (item.audioPath != null) text(R.string.say_memo_alarm_recording) else text(R.string.say_memo_alarm, item.title)
        container.memos.reschedule(memoId, trigger, time.spoken, alarmText)
        say(R.string.say_edit_moved, time.spoken, item.title)
    }

    /** "למתי להעביר?" → a new time, or null if he never gave one he meant. */
    private suspend fun askNewTime(): HebrewTimeParser.Result.Ok? {
        var prompt = text(R.string.say_edit_ask_new_time)
        repeat(ASK_ATTEMPTS + 1) {
            _askState.value = AskState.ANSWERING
            speaker.speakAndWait(prompt)
            _askState.value = AskState.LISTENING
            val result = listener.listen()
            _askState.value = AskState.ANSWERING
            prompt = when (result) {
                is Listener.Result.Heard -> when (val p = HebrewTimeParser.parse(result.alternatives, LocalDateTime.now())) {
                    is HebrewTimeParser.Result.Ok -> return p
                    HebrewTimeParser.Result.InThePast -> text(R.string.say_when_in_past)
                    HebrewTimeParser.Result.NotUnderstood -> text(R.string.say_when_not_understood)
                }
                Listener.Result.NothingHeard -> text(R.string.say_when_not_heard)
                Listener.Result.NoInternet -> {
                    say(R.string.say_no_internet_short)
                    return null
                }
                else -> text(R.string.say_recognition_error)
            }
        }
        return null
    }

    /**
     * Asks a yes/no question. He can answer by voice or by tapping the big כן / לא buttons.
     * After a few unclear answers it stops listening and simply waits for a tap: no rush.
     */
    private suspend fun askYesNo(prompt: String): Boolean = coroutineScope {
        val answer = CompletableDeferred<Boolean>()
        pendingAnswer = answer
        _confirmPrompt.value = prompt
        val voice = launch {
            var say = prompt
            repeat(MAX_CONFIRM_ATTEMPTS) {
                _askState.value = AskState.ANSWERING
                speaker.speakAndWait(say)
                _askState.value = AskState.LISTENING
                val result = listener.listen()
                _askState.value = AskState.ANSWERING
                if (result is Listener.Result.Heard) {
                    if (HebrewAnswers.isNo(result.alternatives)) {
                        answer.complete(false)
                        return@launch
                    }
                    if (HebrewAnswers.isYes(result.alternatives)) {
                        answer.complete(true)
                        return@launch
                    }
                }
                say = text(R.string.say_confirm_not_understood)
            }
            speaker.speakAndWait(text(R.string.say_confirm_press_button))
        }
        try {
            answer.await()
        } finally {
            voice.cancel()
            pendingAnswer = null
            _confirmPrompt.value = null
        }
    }

    private suspend fun say(@StringRes id: Int, vararg args: Any) = speaker.speakAndWait(text(id, *args))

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
        const val MAX_CONFIRM_ATTEMPTS = 3
    }
}
