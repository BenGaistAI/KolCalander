package com.ben.kolcalendar.reminders

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.util.Log
import com.ben.kolcalendar.data.calendar.CalendarEvent
import com.ben.kolcalendar.data.calendar.CalendarRepository
import com.ben.kolcalendar.data.db.SilencedEventDao
import com.ben.kolcalendar.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Keeps calendar-event alarms and the morning summary in step with the shared calendar.
 *
 * Triggers: a ContentObserver while the app process is alive, a JobScheduler content trigger
 * that also works when the process is dead ([CalendarJobs]), an hourly periodic job, app
 * start, reboot, and any settings change.
 */
class CalendarSync(
    private val context: Context,
    private val calendar: CalendarRepository,
    private val settings: SettingsRepository,
    private val reminders: ReminderRepository,
    private val silenced: SilencedEventDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private var observerRegistered = false

    init {
        // Requests are coalesced: a burst of calendar changes causes a single sync.
        scope.launch {
            for (r in requests) {
                delay(DEBOUNCE_MILLIS)
                runCatching { sync() }.onFailure { Log.e(TAG, "sync failed", it) }
            }
        }
    }

    fun requestSync() {
        requests.trySend(Unit)
    }

    /** Re-plans all calendar alarms and the next morning summary. */
    suspend fun sync() {
        val s = settings.current()
        val now = clock()
        val zone = ZoneId.systemDefault()

        if (calendar.hasPermission()) {
            registerObserver()
            silenced.deleteBefore(now - 2 * DAY_MILLIS)
            // Events he asked not to be reminded about are left out, so their alarms are cancelled.
            val events = s.calendarId?.let { readEvents(it, now - DAY_MILLIS, now + PLAN_AHEAD_MILLIS) }?.let { withoutSilenced(it) }
            // null = the read failed: keep the existing alarms rather than wiping them.
            if (events != null || s.calendarId == null) {
                val plans = ReminderPlanner.planEventAlarms(events.orEmpty(), s.eventOffsetsMinutes, now)
                reminders.sync(AlarmKind.EVENT, plans)
                Log.i(TAG, "planned ${plans.size} event alarms from ${events?.size ?: 0} events")
                stopRemindersOfRemovedEvents(events.orEmpty(), readFrom = now - DAY_MILLIS)
            }
        }
        // Without permission we leave existing event alarms alone; the setup screen flags it.

        val morning = if (s.morningSummaryEnabled) {
            val next = MorningSchedule.next(now, s.morningSummaryMinuteOfDay, zone)
            listOf(PlannedAlarm(next.key, AlarmKind.MORNING, next.triggerAtMillis, DaySummary.MORNING_PLACEHOLDER))
        } else {
            emptyList()
        }
        reminders.sync(AlarmKind.MORNING, morning)
    }

    /** Drops occurrences he silenced ("לא להזכיר לי יותר"). */
    suspend fun withoutSilenced(events: List<CalendarEvent>): List<CalendarEvent> {
        val muted = silenced.getAll().map { it.eventId to it.beginMillis }.toSet()
        return if (muted.isEmpty()) events else events.filter { (it.eventId to it.beginMillis) !in muted }
    }

    /**
     * Calendar events in [from, to) from the chosen calendar, for the morning summary and voice
     * questions. Empty if no calendar is chosen; null if it couldn't be read.
     */
    suspend fun eventsBetween(from: Long, to: Long): List<CalendarEvent>? {
        val calendarId = settings.current().calendarId ?: return emptyList()
        if (!calendar.hasPermission()) return null
        return readEvents(calendarId, from, to)
    }

    /** An appointment deleted or moved while its reminder is repeating: stop nagging about it. */
    private suspend fun stopRemindersOfRemovedEvents(events: List<CalendarEvent>, readFrom: Long) {
        val present = events.map { it.eventId to it.beginMillis }.toSet()
        val orphans = AlarmDiff.orphanedRinging(reminders.storedOfKind(AlarmKind.EVENT), present, readFrom)
        if (orphans.isEmpty()) return
        Log.i(TAG, "stopping ${orphans.size} ringing reminder(s) of removed/moved events")
        reminders.stopRinging(orphans)
        if (!reminders.hasRinging()) AlarmService.stop(context)
    }

    private suspend fun readEvents(calendarId: Long, from: Long, to: Long): List<CalendarEvent>? =
        try {
            calendar.instances(calendarId, from, to)
        } catch (e: Exception) {
            Log.e(TAG, "can't read calendar $calendarId", e)
            null
        }

    private fun registerObserver() {
        if (observerRegistered) return
        try {
            context.contentResolver.registerContentObserver(
                CalendarContract.CONTENT_URI, true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = requestSync()
                },
            )
            observerRegistered = true
        } catch (e: SecurityException) {
            Log.w(TAG, "can't observe calendar yet", e)
        }
    }

    private companion object {
        const val TAG = "CalendarSync"
        const val DEBOUNCE_MILLIS = 2_000L
        const val DAY_MILLIS = 24 * 60 * 60_000L
        /** How far ahead alarms are planned; the hourly job keeps rolling this window forward. */
        const val PLAN_AHEAD_MILLIS = 8 * DAY_MILLIS
    }
}
