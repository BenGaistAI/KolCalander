package com.ben.kolcalendar.voice

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Hebrew text-to-speech.
 *
 * TTS initialises asynchronously; anything spoken before it is ready is queued and played
 * once the engine comes up, so callers never need to wait.
 *
 * @param usage AudioAttributes usage. The app has two instances: a normal one
 *   ([AudioAttributes.USAGE_ASSISTANT]) for button feedback and answers, and one on the
 *   ALARM stream for reminders, so they are loud even when the ringer/media volume is low.
 */
class Speaker(
    context: Context,
    private val usage: Int = AudioAttributes.USAGE_ASSISTANT,
) : TextToSpeech.OnInitListener {

    enum class Status { INITIALIZING, READY, NO_HEBREW, FAILED }

    private val _status = MutableStateFlow(Status.INITIALIZING)
    val status: StateFlow<Status> = _status.asStateFlow()

    private data class Pending(val text: String, val id: String)

    private val lock = Any()
    private val pending = mutableListOf<Pending>()
    private val waiters = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val tts = TextToSpeech(context.applicationContext, this)

    override fun onInit(result: Int) {
        if (result != TextToSpeech.SUCCESS) {
            Log.e(TAG, "TTS init failed: $result")
            _status.value = Status.FAILED
            synchronized(lock) { pending.clear() }
            finishAll()
            return
        }
        val langResult = tts.setLanguage(HEBREW)
        tts.setSpeechRate(SPEECH_RATE)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) {}
            override fun onDone(utteranceId: String) = finish(utteranceId)
            override fun onStop(utteranceId: String, interrupted: Boolean) = finish(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) = finish(utteranceId)
            override fun onError(utteranceId: String, errorCode: Int) = finish(utteranceId)
        })
        val hebrewOk = langResult != TextToSpeech.LANG_MISSING_DATA &&
            langResult != TextToSpeech.LANG_NOT_SUPPORTED

        val queued = synchronized(lock) {
            _status.value = if (hebrewOk) Status.READY else Status.NO_HEBREW
            pending.toList().also { pending.clear() }
        }
        queued.forEachIndexed { i, p -> speakNow(p.text, p.id, flush = i == 0) }
    }

    /**
     * Speaks [text] in Hebrew and returns immediately. By default it interrupts whatever is
     * being said, so the newest feedback always wins.
     */
    fun speak(text: String, flush: Boolean = true) {
        enqueue(text, UUID.randomUUID().toString(), flush)
    }

    /** Speaks [text] and suspends until it has finished (or was interrupted). */
    suspend fun speakAndWait(text: String, flush: Boolean = true) {
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        waiters[id] = done
        enqueue(text, id, flush)
        // Safety net in case the engine never reports back: generous estimate of speaking time.
        withTimeoutOrNull(15_000L + text.length * 200L) { done.await() }
        waiters.remove(id)
    }

    fun stop() {
        synchronized(lock) { pending.clear() }
        tts.stop()
        finishAll()
    }

    fun shutdown() {
        stop()
        tts.shutdown()
    }

    private fun enqueue(text: String, id: String, flush: Boolean) {
        val readyNow = synchronized(lock) {
            if (_status.value == Status.INITIALIZING) {
                if (flush) {
                    pending.forEach { finish(it.id) }
                    pending.clear()
                }
                pending += Pending(text, id)
                false
            } else {
                true
            }
        }
        if (readyNow) speakNow(text, id, flush)
    }

    private fun speakNow(text: String, id: String, flush: Boolean) {
        if (_status.value == Status.FAILED) {
            finish(id)
            return
        }
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        if (tts.speak(text, mode, null, id) != TextToSpeech.SUCCESS) finish(id)
    }

    private fun finish(id: String) {
        waiters.remove(id)?.complete(Unit)
    }

    private fun finishAll() {
        waiters.values.forEach { it.complete(Unit) }
        waiters.clear()
    }

    companion object {
        private const val TAG = "Speaker"
        val HEBREW: Locale = Locale.forLanguageTag("he-IL")

        /** Slightly slower than normal, easier to follow for an elderly listener. */
        private const val SPEECH_RATE = 0.85f
    }
}
