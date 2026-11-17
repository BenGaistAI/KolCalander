package com.ben.kolcalendar.voice

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * App-wide Hebrew text-to-speech.
 *
 * TTS initialises asynchronously; anything spoken before it is ready is queued and
 * played once the engine comes up, so callers never need to wait.
 */
class Speaker(context: Context) : TextToSpeech.OnInitListener {

    enum class Status { INITIALIZING, READY, NO_HEBREW, FAILED }

    private val _status = MutableStateFlow(Status.INITIALIZING)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val lock = Any()
    private val pending = mutableListOf<String>()
    private val tts = TextToSpeech(context.applicationContext, this)

    override fun onInit(result: Int) {
        if (result != TextToSpeech.SUCCESS) {
            Log.e(TAG, "TTS init failed: $result")
            _status.value = Status.FAILED
            return
        }
        val langResult = tts.setLanguage(HEBREW)
        tts.setSpeechRate(SPEECH_RATE)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        val hebrewOk = langResult != TextToSpeech.LANG_MISSING_DATA &&
            langResult != TextToSpeech.LANG_NOT_SUPPORTED
        _status.value = if (hebrewOk) Status.READY else Status.NO_HEBREW

        val queued = synchronized(lock) { pending.toList().also { pending.clear() } }
        queued.forEachIndexed { i, text -> speakNow(text, flush = i == 0) }
    }

    /**
     * Speaks [text] in Hebrew. By default it interrupts whatever is being said, so the
     * newest feedback always wins (e.g. pressing a second button cuts off the first).
     */
    fun speak(text: String, flush: Boolean = true) {
        val ready = synchronized(lock) {
            if (_status.value == Status.INITIALIZING) {
                if (flush) pending.clear()
                pending += text
                false
            } else {
                true
            }
        }
        if (ready) speakNow(text, flush)
    }

    fun stop() {
        synchronized(lock) { pending.clear() }
        tts.stop()
    }

    private fun speakNow(text: String, flush: Boolean) {
        if (_status.value == Status.FAILED) return
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts.speak(text, mode, null, UUID.randomUUID().toString())
    }

    companion object {
        private const val TAG = "Speaker"
        val HEBREW: Locale = Locale.forLanguageTag("he-IL")

        /** Slightly slower than normal, easier to follow for an elderly listener. */
        private const val SPEECH_RATE = 0.85f
    }
}
