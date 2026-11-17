package com.ben.kolcalendar.reminders

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R
import com.ben.kolcalendar.voice.AudioPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.ceil

/**
 * Rings a reminder: shows the full-screen alarm, turns up the alarm volume, vibrates, plays
 * his recording (memos) and speaks the text in Hebrew on the ALARM stream.
 *
 * Runs as a foreground service so it works even when the phone is in use or the app
 * process was dead. It stays up between repeats and stops once nothing is ringing.
 */
class AlarmService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ringMutex = Mutex()
    private val container get() = (application as KolApp).container

    private var savedAlarmVolume: Int? = null
    private var focusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> {
                // Must enter the foreground right away; the text is filled in once loaded.
                enterForeground(getString(R.string.alarm_title))
                val id = intent.getLongExtra(EXTRA_ALARM_ID, -1)
                scope.launch { ringMutex.withLock { ring(id) } }
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private suspend fun ring(alarmId: Long) {
        val reminders = container.reminders
        val ring = reminders.onAlarmFired(alarmId)
        if (ring == null) {
            if (!reminders.hasRinging()) stopEverything()
            return
        }
        var alarm = ring.alarm
        if (alarm.isMorningSummary) {
            // Built now, not when scheduled, so it reflects the calendar as it is this morning.
            val text = container.calendarSync.morningSummaryText()
            reminders.setSpokenText(alarm.id, text)
            alarm = alarm.copy(spokenText = text)
            // Schedule tomorrow's summary.
            container.calendarSync.requestSync()
        }
        Log.i(TAG, "ringing ${alarm.key} (ring ${alarm.rings}, last=${ring.isLastRing})")
        enterForeground(alarm.spokenText)
        acquireWakeLock()
        boostAlarmVolume()
        requestAudioFocus()

        container.ringingState.setSpeaking(true)
        try {
            container.haptics.alarmBuzz()
            alarm.audioPath?.let { AudioPlayer.playOnAlarmStream(it) }
            container.alarmSpeaker.speakAndWait("${alarm.spokenText}. ${getString(R.string.say_alarm_how_to_confirm)}")
        } finally {
            container.ringingState.setSpeaking(false)
        }

        if (ring.isLastRing) {
            reminders.markMissed(alarm.id)
            ReminderNotifications.showMissed(this, alarm.id, alarm.spokenText)
            if (!reminders.hasRinging()) stopEverything()
        }
    }

    private fun enterForeground(text: String) {
        ServiceCompat.startForeground(
            this,
            ReminderNotifications.RINGING_NOTIFICATION_ID,
            ReminderNotifications.ringing(this, text),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    /** The alarm stream is separate from the ringer; make sure it's loud for the reminder. */
    private fun boostAlarmVolume() {
        if (savedAlarmVolume != null) return
        val am = getSystemService(AudioManager::class.java)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val current = am.getStreamVolume(AudioManager.STREAM_ALARM)
        val target = ceil(max * MIN_ALARM_VOLUME_FRACTION).toInt()
        savedAlarmVolume = current
        if (current < target) runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0) }
    }

    private fun restoreAlarmVolume() {
        val saved = savedAlarmVolume ?: return
        savedAlarmVolume = null
        runCatching { getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, saved, 0) }
    }

    /** Pauses music/videos while the reminder speaks. */
    private fun requestAudioFocus() {
        if (focusRequest != null) return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            .build()
        getSystemService(AudioManager::class.java).requestAudioFocus(req)
        focusRequest = req
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yoman:ringing")
            .apply { acquire(WAKE_LOCK_TIMEOUT_MS) }
    }

    private fun stopEverything() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        container.alarmSpeaker.stop()
        restoreAlarmVolume()
        focusRequest?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focusRequest = null
        wakeLock?.takeIf { it.isHeld }?.release()
        container.ringingState.setSpeaking(false)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmService"
        private const val ACTION_RING = "com.ben.kolcalendar.action.RING"
        private const val EXTRA_ALARM_ID = "alarm_id"
        private const val MIN_ALARM_VOLUME_FRACTION = 0.85
        private const val WAKE_LOCK_TIMEOUT_MS = 20 * 60_000L

        fun ringIntent(context: Context, alarmId: Long) =
            Intent(context, AlarmService::class.java).setAction(ACTION_RING).putExtra(EXTRA_ALARM_ID, alarmId)

        /** stopService is allowed from the background, unlike starting one. */
        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
        }
    }
}
