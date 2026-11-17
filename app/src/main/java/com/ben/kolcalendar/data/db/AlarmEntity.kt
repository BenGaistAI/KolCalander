package com.ben.kolcalendar.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ben.kolcalendar.reminders.AlarmDiff
import com.ben.kolcalendar.reminders.AlarmKind
import com.ben.kolcalendar.reminders.AlarmStatus

/**
 * One alarm known to AlarmManager. This table is the source of truth for rescheduling after
 * a reboot, and for what to say when an alarm fires (even if the app process was dead).
 * The row [id] doubles as the PendingIntent request code.
 */
@Entity(tableName = "alarms", indices = [Index(value = ["key"], unique = true)])
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val key: String,
    val kind: AlarmKind,
    /** Next time AlarmManager will fire this alarm (first ring, or the next repeat). */
    val triggerAtMillis: Long,
    val spokenText: String,
    val audioPath: String? = null,
    /** Calendar event id or memo id, depending on [kind]. */
    val sourceId: Long? = null,
    /** How many times it has rung so far. */
    val rings: Int = 0,
    val status: AlarmStatus = AlarmStatus.SCHEDULED,
    val createdAtMillis: Long,
) {
    fun toDiffEntry() = AlarmDiff.Stored(id, key, status, triggerAtMillis, spokenText)

    /** The morning summary (real or the settings test): its text is built when it rings. */
    val isMorningSummary: Boolean
        get() = kind == AlarmKind.MORNING || key.startsWith(MORNING_TEST_KEY_PREFIX)

    companion object {
        const val MORNING_TEST_KEY_PREFIX = "test-morning:"
    }
}
