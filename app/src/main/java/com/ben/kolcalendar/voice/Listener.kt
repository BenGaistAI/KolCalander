package com.ben.kolcalendar.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * One-shot Hebrew speech recognition with Android's built-in recognizer (no cloud API keys).
 * It works offline when the Hebrew offline speech pack is installed on the phone.
 */
class Listener(private val context: Context) {

    sealed interface Result {
        /** Recognised text: the most likely alternative first. */
        data class Heard(val alternatives: List<String>) : Result
        data object NothingHeard : Result
        data object NoPermission : Result
        data object NotAvailable : Result
        data class Failed(val errorCode: Int) : Result
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    /**
     * Listens once. Must be called on the main thread (SpeechRecognizer requirement).
     * Gives up after [maxMillis] if the recognizer doesn't finish by itself.
     */
    @MainThread
    suspend fun listen(maxMillis: Long = 10_000L): Result {
        if (!hasPermission()) return Result.NoPermission
        if (!isAvailable()) return Result.NotAvailable
        return withTimeoutOrNull(maxMillis) { listenOnce() } ?: Result.NothingHeard
    }

    private suspend fun listenOnce(): Result = suspendCancellableCoroutine { cont ->
        val main = Handler(Looper.getMainLooper())
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        var finished = false

        fun finish(result: Result) {
            if (finished) return
            finished = true
            recognizer.destroy()
            if (cont.isActive) cont.resume(result)
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val list = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                    .filter { it.isNotBlank() }
                Log.d(TAG, "heard: $list")
                finish(if (list.isEmpty()) Result.NothingHeard else Result.Heard(list))
            }

            override fun onError(error: Int) {
                Log.d(TAG, "recognizer error $error")
                finish(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Result.NothingHeard
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Result.NoPermission
                        else -> Result.Failed(error)
                    }
                )
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANGUAGE)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        recognizer.startListening(intent)

        cont.invokeOnCancellation {
            main.post {
                if (!finished) {
                    finished = true
                    recognizer.cancel()
                    recognizer.destroy()
                }
            }
        }
    }

    private companion object {
        const val TAG = "Listener"
        const val LANGUAGE = "he-IL"
    }
}
