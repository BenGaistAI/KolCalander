package com.ben.kolcalendar.reminders

import android.util.Log
import com.ben.kolcalendar.data.db.AlarmDao
import com.ben.kolcalendar.data.db.AlarmEntity
import com.ben.kolcalendar.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one place that changes alarms. Keeps the Room table and AlarmManager in step.
 * All operations are serialized with a mutex, so a calendar resync can't race a ringing alarm.
 */
class ReminderRepository(
    private val dao: AlarmDao,
    private val scheduler: AlarmScheduler,
    private val settings: SettingsRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    /** Result of an alarm firing: what to say, and whether this is the final ring. */
    data class Ring(val alarm: AlarmEntity, val isLastRing: Boolean)

    fun observeRinging(): Flow<List<AlarmEntity>> = dao.observeRinging()

    /** Creates (or replaces, by key) a single alarm, e.g. a voice memo or the test reminder. */
    suspend fun scheduleOne(plan: PlannedAlarm): Long = mutex.withLock { upsertLocked(plan) }

    /**
     * Makes the stored alarms of [kind] match [desired] (used by the calendar sync in phase 3).
     * Alarms that are ringing or finished are never touched.
     */
    suspend fun sync(kind: AlarmKind, desired: List<PlannedAlarm>) = mutex.withLock {
        val stored = dao.getByKind(kind)
        val diff = AlarmDiff.compute(stored.map { it.toDiffEntry() }, desired)
        diff.toCancel.forEach { id ->
            scheduler.cancel(id)
            dao.delete(id)
        }
        diff.toUpsert.forEach { upsertLocked(it) }
    }

    /**
     * Called when AlarmManager fires. Counts the ring and, before anything is spoken, schedules
     * the next repeat, so a repeat still happens even if the process dies mid-reminder.
     * @return null if the alarm no longer exists or was already confirmed.
     */
    suspend fun onAlarmFired(alarmId: Long): Ring? = mutex.withLock {
        val alarm = dao.getById(alarmId) ?: return@withLock null
        if (alarm.status == AlarmStatus.DONE || alarm.status == AlarmStatus.MISSED) return@withLock null

        val s = settings.current()
        val now = clock()
        val ringNumber = alarm.rings + 1
        val next = RepeatPolicy.nextRingAt(ringNumber, now, s.repeatIntervalMinutes, s.maxRings)
        val updated = alarm.copy(
            rings = ringNumber,
            status = AlarmStatus.RINGING,
            triggerAtMillis = next ?: alarm.triggerAtMillis,
        )
        dao.update(updated)
        if (next != null) scheduler.schedule(alarm.id, next)
        Ring(updated, isLastRing = next == null)
    }

    /** He confirmed: stop every ringing alarm (one tap answers everything he just heard). */
    suspend fun confirmAllRinging(): List<AlarmEntity> = mutex.withLock {
        val ringing = dao.getRinging()
        ringing.forEach { alarm ->
            scheduler.cancel(alarm.id)
            dao.setStatus(alarm.id, AlarmStatus.DONE)
        }
        ringing
    }

    suspend fun markMissed(alarmId: Long) = mutex.withLock {
        scheduler.cancel(alarmId)
        dao.setStatus(alarmId, AlarmStatus.MISSED)
    }

    suspend fun hasRinging(): Boolean = dao.getRinging().isNotEmpty()

    suspend fun storedOfKind(kind: AlarmKind): List<AlarmDiff.Stored> = dao.getByKind(kind).map { it.toDiffEntry() }

    /** Ends ringing alarms that no longer apply (their event was deleted or moved): no more repeats. */
    suspend fun stopRinging(alarmIds: List<Long>) = mutex.withLock {
        alarmIds.forEach { id ->
            scheduler.cancel(id)
            dao.setStatus(id, AlarmStatus.DONE)
        }
    }

    /** Removes one alarm entirely, e.g. when the family deletes a voice memo. */
    suspend fun cancelByKey(key: String) = mutex.withLock {
        val alarm = dao.getByKey(key) ?: return@withLock
        scheduler.cancel(alarm.id)
        dao.delete(alarm.id)
    }

    /** For texts built at ring time (morning summary), so the alarm screen shows them too. */
    suspend fun setSpokenText(alarmId: Long, text: String) = dao.setSpokenText(alarmId, text)

    /**
     * Re-registers every pending alarm with AlarmManager. AlarmManager forgets everything on
     * reboot (and on app update), so this runs from [BootReceiver] and on app start.
     */
    suspend fun rescheduleAll() = mutex.withLock {
        val now = clock()
        dao.deleteFinishedBefore(now - KEEP_FINISHED_MILLIS)
        for (alarm in dao.getActive()) {
            when (val d = ReschedulePolicy.decide(alarm.triggerAtMillis, now)) {
                is ReschedulePolicy.Decision.RingAt -> {
                    if (d.millis != alarm.triggerAtMillis) dao.update(alarm.copy(triggerAtMillis = d.millis))
                    scheduler.schedule(alarm.id, d.millis)
                }
                ReschedulePolicy.Decision.Missed -> {
                    Log.i(TAG, "alarm ${alarm.key} was missed while the phone was off")
                    scheduler.cancel(alarm.id)
                    dao.setStatus(alarm.id, AlarmStatus.MISSED)
                }
            }
        }
    }

    private suspend fun upsertLocked(plan: PlannedAlarm): Long {
        val existing = dao.getByKey(plan.key)
        val id = if (existing == null) {
            dao.insert(
                AlarmEntity(
                    key = plan.key,
                    kind = plan.kind,
                    triggerAtMillis = plan.triggerAtMillis,
                    spokenText = plan.spokenText,
                    audioPath = plan.audioPath,
                    sourceId = plan.sourceId,
                    createdAtMillis = clock(),
                )
            )
        } else {
            dao.update(
                existing.copy(
                    triggerAtMillis = plan.triggerAtMillis,
                    spokenText = plan.spokenText,
                    audioPath = plan.audioPath,
                    sourceId = plan.sourceId,
                    rings = 0,
                    status = AlarmStatus.SCHEDULED,
                )
            )
            existing.id
        }
        scheduler.schedule(id, plan.triggerAtMillis)
        return id
    }

    private companion object {
        const val TAG = "ReminderRepository"
        const val KEEP_FINISHED_MILLIS = 7L * 24 * 60 * 60_000L
    }
}
