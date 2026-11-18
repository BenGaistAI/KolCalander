package com.ben.kolcalendar.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.ben.kolcalendar.KolApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.media.AudioAttributes
import com.ben.kolcalendar.voice.AudioPlayer
import com.ben.kolcalendar.voice.QuestionParser
import com.ben.kolcalendar.voice.Question
import com.ben.kolcalendar.reminders.ReminderEdits
import java.time.LocalDate

/**
 * DEBUG BUILDS ONLY (src/debug). Exercises speech recognition from adb without touching the
 * phone; the app must be in the foreground (microphone rule).
 *
 *   adb shell am broadcast -n com.ben.kolcalendar/.debug.DebugListenReceiver [--el max 10000] [--ei times 2]
 *   adb shell am broadcast -n com.ben.kolcalendar/.debug.DebugListenReceiver --es ask "מה יש לי מחר"
 *
 * Results are logged under the tag "DebugListen".
 */
class DebugListenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as KolApp).container
        val listener = container.listener
        val max = intent.getLongExtra("max", 10_000L)
        val times = intent.getIntExtra("times", 1)
        val question = intent.getStringExtra("ask")
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                if (question != null) {
                    // Typed question → same parsing and answering as the "שאל" button.
                    val q = QuestionParser.parse(question, LocalDate.now())
                    if (q is Question.Edit) {
                        // Dry run: which reminders would be offered. Nothing is changed.
                        val now = System.currentTimeMillis()
                        val zone = java.time.ZoneId.systemDefault()
                        val offered = ReminderEdits.candidates(container.agenda.editableItems(), q.keywords, q.date, q.part, now, zone)
                        Log.i("DebugListen", "edit '$question' -> $q -> offers ${offered.map { ReminderEdits.describe(it, now, zone) + if (it.isMemoItem) " [memo]" else " [calendar]" }}")
                        return@launch
                    }
                    val parts = container.agenda.answer(q)
                    Log.i("DebugListen", "ask '$question' -> $q -> $parts")
                    AudioPlayer.playSequence(parts, container.speaker, AudioAttributes.USAGE_ASSISTANT)
                    return@launch
                }
                repeat(times) { i ->
                    val start = System.currentTimeMillis()
                    val result = listener.listen(max)
                    Log.i("DebugListen", "#${i + 1} after ${System.currentTimeMillis() - start} ms -> $result")
                }
            } finally {
                pending.finish()
            }
        }
    }
}
