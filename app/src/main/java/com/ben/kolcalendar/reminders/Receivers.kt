package com.ben.kolcalendar.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.ben.kolcalendar.KolApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** AlarmManager fires here; the actual ringing happens in [AlarmService]. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val id = intent.getLongExtra(EXTRA_ALARM_ID, -1)
        if (id < 0) return
        // Exact alarms are allowed to start a foreground service from the background.
        ContextCompat.startForegroundService(context, AlarmService.ringIntent(context, id))
    }

    companion object {
        const val ACTION_FIRE = "com.ben.kolcalendar.action.FIRE_ALARM"
        const val EXTRA_ALARM_ID = "alarm_id"
    }
}

/** The "אישרתי" button on the reminder notification. */
class ConfirmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as KolApp).container
        goAsyncLaunch { container.confirmRinging(context) }
    }
}

/**
 * AlarmManager forgets all alarms on reboot and when the app is updated. Also re-checks after
 * the clock or time zone changes (e.g. daylight saving time).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i("BootReceiver", "rescheduling after ${intent.action}")
        val container = (context.applicationContext as KolApp).container
        CalendarJobs.ensureScheduled(context)
        goAsyncLaunch {
            container.reminders.rescheduleAll()
            container.calendarSync.sync()
        }
    }
}

/** Runs suspend work from a receiver, keeping the process alive until it's finished. */
private fun BroadcastReceiver.goAsyncLaunch(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}
