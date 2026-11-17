package com.ben.kolcalendar.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A voice-memo reminder the grandfather recorded himself (used from phase 4).
 * The audio file lives in internal storage; only its path is stored here.
 */
@Entity(tableName = "memos")
data class MemoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Absolute path of the recording in internal storage. */
    val audioPath: String,
    /** When the reminder should fire, epoch millis. */
    val triggerAtMillis: Long,
    /** The confirmed time as it was read back to him, e.g. "מחר בעשר בבוקר". */
    val spokenWhen: String,
    val createdAtMillis: Long,
    /** True once he confirmed the reminder when it fired. */
    val done: Boolean = false,
)
