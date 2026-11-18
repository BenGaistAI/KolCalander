package com.ben.kolcalendar.data.memo

import android.content.Context
import com.ben.kolcalendar.data.db.MemoDao
import com.ben.kolcalendar.data.db.MemoEntity
import com.ben.kolcalendar.reminders.AlarmKind
import com.ben.kolcalendar.reminders.PlannedAlarm
import com.ben.kolcalendar.reminders.ReminderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reminders he creates himself by voice. New ones are text (spoken by TTS); older ones may be
 * recordings, whose audio lives in internal storage.
 */
class MemoRepository(
    private val context: Context,
    private val dao: MemoDao,
    private val reminders: ReminderRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dir: File get() = File(context.filesDir, "memos").apply { mkdirs() }

    /**
     * Saves a spoken-text memo and schedules its alarm.
     * @param text what to remind him about ("בדיקת דם").
     * @param alarmText what the alarm says ("תזכורת: בדיקת דם").
     */
    suspend fun save(text: String, triggerAtMillis: Long, spokenWhen: String, alarmText: String): Long {
        val id = dao.insert(
            MemoEntity(
                text = text,
                triggerAtMillis = triggerAtMillis,
                spokenWhen = spokenWhen,
                createdAtMillis = clock(),
            )
        )
        reminders.scheduleOne(
            PlannedAlarm(
                key = "memo:$id",
                kind = AlarmKind.MEMO,
                triggerAtMillis = triggerAtMillis,
                spokenText = alarmText,
                sourceId = id,
            )
        )
        return id
    }

    suspend fun markDone(id: Long) = dao.markDone(id)

    /** He moved a reminder to a new time: update it and its alarm (same key, so it's replaced). */
    suspend fun reschedule(id: Long, triggerAtMillis: Long, spokenWhen: String, alarmText: String) {
        val memo = dao.getById(id) ?: return
        dao.reschedule(id, triggerAtMillis, spokenWhen)
        reminders.scheduleOne(
            PlannedAlarm(
                key = "memo:$id",
                kind = AlarmKind.MEMO,
                triggerAtMillis = triggerAtMillis,
                spokenText = alarmText,
                audioPath = memo.audioPath,
                sourceId = id,
            )
        )
    }

    /** Upcoming memos for the family's list in settings. */
    fun observeUpcoming(): Flow<List<MemoEntity>> = dao.observeAll().map { all -> all.filter { !it.done } }

    /** Family deleted a memo: cancel its alarm and remove any recording. */
    suspend fun delete(id: Long) {
        reminders.cancelByKey("memo:$id")
        dao.getById(id)?.audioPath?.let { File(it).delete() }
        dao.delete(id)
    }

    /** Memos still to come (for voice questions and the morning summary). */
    suspend fun pending(): List<MemoEntity> = dao.getPending()

    /** Every memo still stored (finished ones are kept a week), for "מה היה לי אתמול". */
    suspend fun all(): List<MemoEntity> = dao.getAll()

    /** Deletes memos (and any audio) a week after their time, plus orphaned audio files. */
    suspend fun cleanup() = withContext(Dispatchers.IO) {
        val cutoff = clock() - KEEP_MILLIS
        val all = dao.getAll()
        all.filter { it.triggerAtMillis < cutoff }.forEach { memo ->
            memo.audioPath?.let { File(it).delete() }
            dao.delete(memo.id)
        }
        val kept = all.filter { it.triggerAtMillis >= cutoff }.mapNotNull { it.audioPath?.let(::File)?.name }.toSet()
        dir.listFiles()?.filter { it.name !in kept && it.lastModified() < clock() - ORPHAN_MILLIS }?.forEach { it.delete() }
    }

    private companion object {
        const val KEEP_MILLIS = 7L * 24 * 60 * 60_000L
        const val ORPHAN_MILLIS = 24L * 60 * 60_000L
    }
}
