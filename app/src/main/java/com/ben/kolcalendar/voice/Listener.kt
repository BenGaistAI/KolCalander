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
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * One-shot Hebrew speech recognition with Android's built-in recognizer (no API keys).
 *
 * Notes from testing on a Samsung with "Speech Services by Google":
 *  - There is no offline Hebrew model. Do NOT set EXTRA_PREFER_OFFLINE: it turns that into
 *    LANGUAGE_NOT_SUPPORTED. Without it the service tries on-device first and silently falls
 *    back to its online server, so recognition needs an internet connection.
 *  - Creating a recognizer right after destroying one can fail at once with
 *    SERVER_DISCONNECTED while the old service connection is torn down; retry after a pause.
 *  - The recognizer's own end-of-speech detection waits for real silence, so with background
 *    noise (TV, street, fan) it kept recording until the time limit. We therefore also watch
 *    the partial results ourselves: once words were heard and no new words arrive for
 *    [PAUSE_AFTER_WORDS_MS], we ask it to finish. Noise produces no words, so it can't keep
 *    the recording open.
 */
class Listener(private val context: Context) {

    sealed interface Result {
        /** Recognised text: the most likely alternative first. */
        data class Heard(val alternatives: List<String>) : Result
        data object NothingHeard : Result
        data object NoPermission : Result
        data object NotAvailable : Result
        /** A real network failure (recognition needs the internet for Hebrew). */
        data object NoInternet : Result
        data class Failed(val errorCode: Int) : Result
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    /**
     * Listens once. Must be called on the main thread (SpeechRecognizer requirement).
     * After [maxMillis] it asks the recognizer to finish and returns whatever was heard so far,
     * so a long sentence is never thrown away.
     */
    @MainThread
    suspend fun listen(maxMillis: Long = 10_000L): Result {
        if (!hasPermission()) return Result.NoPermission
        if (!isAvailable()) return Result.NotAvailable
        var result = listenOnce(maxMillis)
        if (result is Result.Failed && result.errorCode in RETRYABLE_ERRORS) {
            Log.i(TAG, "retrying after ${errorName(result.errorCode)}")
            delay(RETRY_DELAY_MS)
            result = listenOnce(maxMillis)
        }
        return result
    }

    private suspend fun listenOnce(maxMillis: Long): Result =
        withTimeoutOrNull(maxMillis + RESULT_GRACE_MS) { recognize(maxMillis) } ?: Result.NothingHeard

    private suspend fun recognize(maxMillis: Long): Result = suspendCancellableCoroutine { cont ->
        val main = Handler(Looper.getMainLooper())
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        var finished = false
        val stopAtLimit = Runnable { if (!finished) recognizer.stopListening() }
        var lastPartial = ""
        val stopAfterPause = Runnable {
            if (!finished) {
                Log.d(TAG, "no new words for ${PAUSE_AFTER_WORDS_MS}ms, finishing")
                recognizer.stopListening()
            }
        }

        fun finish(result: Result) {
            if (finished) return
            finished = true
            main.removeCallbacks(stopAtLimit)
            main.removeCallbacks(stopAfterPause)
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
                Log.w(TAG, "recognizer error $error (${errorName(error)})")
                finish(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Result.NothingHeard
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Result.NoPermission
                        in NETWORK_ERRORS -> Result.NoInternet
                        else -> Result.Failed(error)
                    }
                )
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                // Each new word restarts the pause timer; noise alone never does.
                if (text.isNotEmpty() && text != lastPartial) {
                    lastPartial = text
                    main.removeCallbacks(stopAfterPause)
                    main.postDelayed(stopAfterPause, PAUSE_AFTER_WORDS_MS)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANGUAGE)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true) // needed for the pause detection
        }
        recognizer.startListening(intent)
        main.postDelayed(stopAtLimit, maxMillis)

        cont.invokeOnCancellation {
            main.post {
                if (!finished) {
                    finished = true
                    main.removeCallbacks(stopAtLimit)
                    main.removeCallbacks(stopAfterPause)
                    recognizer.cancel()
                    recognizer.destroy()
                }
            }
        }
    }

    private companion object {
        const val TAG = "Listener"
        const val LANGUAGE = "he-IL"
        const val RETRY_DELAY_MS = 600L
        /** Time allowed for results to arrive after we ask the recognizer to stop. */
        const val RESULT_GRACE_MS = 5_000L
        /**
         * After words were heard, this long without a new word means he finished talking.
         * Generous because an elderly speaker may pause mid-sentence.
         */
        const val PAUSE_AFTER_WORDS_MS = 2_000L

        // SpeechRecognizer error codes (literal values; some constants are newer than minSdk).
        const val ERROR_NETWORK_TIMEOUT = 1
        const val ERROR_NETWORK = 2
        const val ERROR_SERVER = 4
        const val ERROR_CLIENT = 5
        const val ERROR_RECOGNIZER_BUSY = 8
        const val ERROR_SERVER_DISCONNECTED = 11

        val NETWORK_ERRORS = setOf(ERROR_NETWORK_TIMEOUT, ERROR_NETWORK, ERROR_SERVER)
        /** Usually the "previous recognizer still closing" race, not a real failure. */
        val RETRYABLE_ERRORS = setOf(ERROR_CLIENT, ERROR_RECOGNIZER_BUSY, ERROR_SERVER_DISCONNECTED)

        fun errorName(code: Int) = when (code) {
            1 -> "NETWORK_TIMEOUT"
            2 -> "NETWORK"
            3 -> "AUDIO"
            4 -> "SERVER"
            5 -> "CLIENT"
            6 -> "SPEECH_TIMEOUT"
            7 -> "NO_MATCH"
            8 -> "RECOGNIZER_BUSY"
            9 -> "INSUFFICIENT_PERMISSIONS"
            10 -> "TOO_MANY_REQUESTS"
            11 -> "SERVER_DISCONNECTED"
            12 -> "LANGUAGE_NOT_SUPPORTED"
            13 -> "LANGUAGE_UNAVAILABLE"
            else -> "UNKNOWN"
        }
    }
}
