package com.ben.kolcalendar.data.memo

import android.content.Context
import com.ben.kolcalendar.data.db.MemoDao
import com.ben.kolcalendar.data.db.MemoEntity
import com.ben.kolcalendar.reminders.AlarmKind
import com.ben.kolcalendar.reminders.PlannedAlarm
import com.ben.kolcalendar.reminders.ReminderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Voice memos he records himself. Audio lives in internal storage; Room keeps the rest. */
class MemoRepository(
    private val context: Context,
    private val dao: MemoDao,
    private val reminders: ReminderRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dir: File get() = File(context.filesDir, "memos").apply { mkdirs() }

    fun newRecordingFile(): File = File(dir, "memo_${clock()}.m4a")

    /**
     * Saves the memo and schedules its alarm.
     * @param alarmText TTS line spoken after his recording plays.
     */
    suspend fun save(audio: File, triggerAtMillis: Long, spokenWhen: String, alarmText: String): Long {
        val id = dao.insert(
            MemoEntity(
                audioPath = audio.absolutePath,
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
                audioPath = audio.absolutePath,
                sourceId = id,
            )
        )
        return id
    }

    suspend fun markDone(id: Long) = dao.markDone(id)

    /** Memos still to come (used by voice questions in phase 5). */
    suspend fun pending(): List<MemoEntity> = dao.getPending()

    /** Deletes memos (and their audio) a week after their time, plus any orphaned audio files. */
    suspend fun cleanup() = withContext(Dispatchers.IO) {
        val cutoff = clock() - KEEP_MILLIS
        val all = dao.getAll()
        all.filter { it.triggerAtMillis < cutoff }.forEach { memo ->
            File(memo.audioPath).delete()
            dao.delete(memo.id)
        }
        val kept = all.filter { it.triggerAtMillis >= cutoff }.map { File(it.audioPath).name }.toSet()
        // Recordings left behind by an interrupted "new reminder" flow.
        dir.listFiles()?.filter { it.name !in kept && it.lastModified() < clock() - ORPHAN_MILLIS }?.forEach { it.delete() }
    }

    private companion object {
        const val KEEP_MILLIS = 7L * 24 * 60 * 60_000L
        const val ORPHAN_MILLIS = 24L * 60 * 60_000L
    }
}
