package com.ben.kolcalendar.ui.setup

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ben.kolcalendar.reminders.AlarmScheduler
import com.ben.kolcalendar.reminders.ReminderNotifications
import com.ben.kolcalendar.voice.Speaker

/** Everything the phone must allow so reminders are never silently blocked. */
enum class SetupStep {
    CALENDAR, NOTIFICATIONS, FULL_SCREEN, EXACT_ALARMS, BATTERY, MICROPHONE,
    SPEECH_RECOGNITION, HEBREW_VOICE, MANUFACTURER,
}

/** Status checks and the system screens that fix each step. */
class SetupChecks(private val context: Context, private val speaker: Speaker) {

    private val pkgUri: Uri get() = Uri.parse("package:${context.packageName}")

    val manufacturer: String = Build.MANUFACTURER.lowercase()

    /** @return true = OK, false = needs fixing, null = can't be checked automatically. */
    fun isOk(step: SetupStep): Boolean? = when (step) {
        SetupStep.CALENDAR -> granted(Manifest.permission.READ_CALENDAR)
        SetupStep.NOTIFICATIONS -> NotificationManagerCompat.from(context).areNotificationsEnabled()
        SetupStep.FULL_SCREEN -> ReminderNotifications.canUseFullScreen(context)
        SetupStep.EXACT_ALARMS -> AlarmScheduler(context).canScheduleExact()
        SetupStep.BATTERY -> context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)
        SetupStep.MICROPHONE -> granted(Manifest.permission.RECORD_AUDIO)
        SetupStep.SPEECH_RECOGNITION -> android.speech.SpeechRecognizer.isRecognitionAvailable(context)
        SetupStep.HEBREW_VOICE -> when (speaker.status.value) {
            Speaker.Status.READY -> true
            Speaker.Status.INITIALIZING -> null
            else -> false
        }
        SetupStep.MANUFACTURER -> null
    }

    /** Steps that only make sense on this Android version / phone. */
    fun applicableSteps(): List<SetupStep> = SetupStep.entries.filter { step ->
        when (step) {
            SetupStep.FULL_SCREEN -> Build.VERSION.SDK_INT >= 34
            SetupStep.EXACT_ALARMS -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            else -> true
        }
    }

    /** Runtime permission to request in-app, if this step has one and it can still be asked. */
    fun runtimePermission(step: SetupStep): String? = when (step) {
        SetupStep.CALENDAR -> Manifest.permission.READ_CALENDAR
        SetupStep.NOTIFICATIONS ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null
        SetupStep.MICROPHONE -> Manifest.permission.RECORD_AUDIO
        else -> null
    }

    /** The system screen that fixes this step. */
    @SuppressLint("BatteryLife") // Exemption is the point: reminders must never be killed.
    fun settingsIntent(step: SetupStep): Intent = when (step) {
        SetupStep.CALENDAR -> appDetails()
        SetupStep.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        SetupStep.FULL_SCREEN ->
            if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri)
            else appDetails()
        SetupStep.EXACT_ALARMS ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri)
            else appDetails()
        SetupStep.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri)
        SetupStep.MICROPHONE -> appDetails()
        SetupStep.SPEECH_RECOGNITION -> Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
        SetupStep.HEBREW_VOICE -> Intent("com.android.settings.TTS_SETTINGS")
        SetupStep.MANUFACTURER -> appDetails()
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appDetails(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
