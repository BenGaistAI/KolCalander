package com.ben.kolcalendar.voice

import android.content.Context
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import java.io.File

/** Records a short voice memo to a file (AAC in .m4a). */
class MemoRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var file: File? = null

    val isRecording: Boolean get() = recorder != null

    /** @return false if the microphone couldn't be started. */
    fun start(output: File): Boolean {
        stopAndDiscard()
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(output.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            file = output
            true
        } catch (e: Exception) {
            Log.e(TAG, "can't start recording", e)
            r.release()
            output.delete()
            false
        }
    }

    /** Loudness since the last call (0..32767), used to notice when he stops talking. */
    fun amplitude(): Int = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)

    /** @return the recording, or null if it failed or was too short to be valid. */
    fun stop(): File? {
        val r = recorder ?: return null
        val f = file
        recorder = null
        file = null
        return try {
            r.stop()
            f
        } catch (e: RuntimeException) {
            // stop() throws when almost nothing was recorded.
            Log.w(TAG, "recording too short", e)
            f?.delete()
            null
        } finally {
            r.release()
        }
    }

    fun stopAndDiscard() {
        stop()?.delete()
    }

    private companion object {
        const val TAG = "MemoRecorder"
    }
}

/** Short beep so he knows when to start talking. */
object Beep {
    fun play() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 250)
            Thread.sleep(300)
            tone.release()
        }
    }
}
