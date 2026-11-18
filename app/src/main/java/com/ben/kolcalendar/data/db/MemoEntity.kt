package com.ben.kolcalendar.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A reminder the grandfather created himself by voice.
 *
 * New memos store what he said as [text] ("בדיקת דם") and are spoken by TTS. Memos from
 * before that change are voice recordings: [audioPath] set, [text] null.
 */
@Entity(tableName = "memos")
data class MemoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Absolute path of a recording in internal storage (older memos only). */
    val audioPath: String? = null,
    /** When the reminder should fire, epoch millis. */
    val triggerAtMillis: Long,
    /** The confirmed time as it was read back to him, e.g. "מחר בעשר בבוקר". */
    val spokenWhen: String,
    val createdAtMillis: Long,
    /** True once he confirmed the reminder when it fired (or it was missed). */
    val done: Boolean = false,
    /** What to remind him about, as recognised from his speech. */
    val text: String? = null,
)
