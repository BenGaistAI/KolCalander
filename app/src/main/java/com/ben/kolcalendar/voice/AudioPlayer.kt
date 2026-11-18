package com.ben.kolcalendar.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.util.Log
import com.ben.kolcalendar.reminders.SpokenPart
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

/** Plays his recorded voice memos and suspends until they end. */
object AudioPlayer {

    private const val TAG = "AudioPlayer"

    /** @return false if the file is missing or couldn't be played. */
    suspend fun play(path: String, usage: Int = AudioAttributes.USAGE_ALARM, maxMillis: Long = 60_000L): Boolean {
        if (!File(path).exists()) return false
        return withTimeoutOrNull(maxMillis) { playNow(usage) { it.setDataSource(path) } } ?: false
    }

    /**
     * The phone's own alarm sound, for when Hebrew speech isn't available: a reminder must
     * never be silent. Plays for at most [maxMillis].
     */
    suspend fun playAlarmTone(context: Context, maxMillis: Long = 8_000L) {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        withTimeoutOrNull(maxMillis) { playNow(AudioAttributes.USAGE_ALARM) { it.setDataSource(context, uri) } }
    }

    /** Says and plays [parts] in order, e.g. an answer that mentions a memo and then plays it. */
    suspend fun playSequence(parts: List<SpokenPart>, speaker: Speaker, usage: Int) {
        parts.forEachIndexed { i, part ->
            when (part) {
                is SpokenPart.Say -> speaker.speakAndWait(part.text, flush = i == 0)
                is SpokenPart.Play -> play(part.audioPath, usage)
            }
        }
    }

    private suspend fun playNow(usage: Int, setSource: (MediaPlayer) -> Unit): Boolean = suspendCancellableCoroutine { cont ->
        val player = MediaPlayer()
        fun done(ok: Boolean) {
            player.release()
            if (cont.isActive) cont.resume(ok)
        }
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setSource(player)
            player.setOnCompletionListener { done(true) }
            player.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "playback error $what/$extra")
                done(false)
                true
            }
            player.prepare()
            player.start()
        } catch (e: Exception) {
            Log.w(TAG, "can't play audio", e)
            done(false)
        }
        cont.invokeOnCancellation { runCatching { player.stop() }; player.release() }
    }
}
