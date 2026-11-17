package com.ben.kolcalendar.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.ben.kolcalendar.MainActivity

/**
 * Thin wrapper over AlarmManager. One PendingIntent per stored alarm row (request code = row id).
 *
 * Uses [AlarmManager.setAlarmClock]: exact, fires in Doze, and unlike
 * setExactAndAllowWhileIdle it is not throttled to roughly one alarm per 9 minutes in Doze,
 * which would break the 2-minute repeats. It needs the same exact-alarm permission.
 */
class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun schedule(alarmId: Long, triggerAtMillis: Long) {
        val operation = firePendingIntent(alarmId, create = true)!!
        if (canScheduleExact()) {
            val showIntent = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), operation)
        } else {
            // Shouldn't happen (USE_EXACT_ALARM / SCHEDULE_EXACT_ALARM are declared), but never crash.
            Log.w(TAG, "exact alarms not allowed; falling back to inexact alarm")
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    fun cancel(alarmId: Long) {
        firePendingIntent(alarmId, create = false)?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    private fun firePendingIntent(alarmId: Long, create: Boolean): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_FIRE)
            .putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
        val flags = PendingIntent.FLAG_IMMUTABLE or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, alarmId.toInt(), intent, flags)
    }

    private companion object {
        const val TAG = "AlarmScheduler"
    }
}
