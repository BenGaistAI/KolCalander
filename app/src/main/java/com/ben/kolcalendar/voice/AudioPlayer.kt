package com.ben.kolcalendar.voice

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

/** Plays a recorded voice memo on the ALARM stream and suspends until it ends. */
object AudioPlayer {

    private const val TAG = "AudioPlayer"

    /** @return false if the file is missing or couldn't be played. */
    suspend fun playOnAlarmStream(path: String, maxMillis: Long = 60_000L): Boolean {
        if (!File(path).exists()) return false
        return withTimeoutOrNull(maxMillis) { play(path) } ?: false
    }

    private suspend fun play(path: String): Boolean = suspendCancellableCoroutine { cont ->
        val player = MediaPlayer()
        fun done(ok: Boolean) {
            player.release()
            if (cont.isActive) cont.resume(ok)
        }
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(path)
            player.setOnCompletionListener { done(true) }
            player.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "playback error $what/$extra")
                done(false)
                true
            }
            player.prepare()
            player.start()
        } catch (e: Exception) {
            Log.w(TAG, "can't play $path", e)
            done(false)
        }
        cont.invokeOnCancellation { runCatching { player.stop() }; player.release() }
    }
}
