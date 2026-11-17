package com.ben.kolcalendar.reminders

/** What kind of thing an alarm reminds about. Stored by name in Room. */
enum class AlarmKind { EVENT, MEMO, TEST, MORNING }

/** Lifecycle of a stored alarm. Stored by name in Room. */
enum class AlarmStatus {
    /** Waiting to ring for the first time. */
    SCHEDULED,

    /** Has rung at least once and is waiting for him to confirm (a repeat may be pending). */
    RINGING,

    /** He confirmed it. */
    DONE,

    /** Rang the maximum number of times without being confirmed, or was missed while the phone was off. */
    MISSED,
}

/**
 * An alarm that *should* exist, as computed by pure planning code. The repository turns
 * these into stored rows and AlarmManager entries.
 *
 * @param key stable identity: if an event's time changes, its key changes too, so the old
 *            alarm is cancelled and a new one created.
 */
data class PlannedAlarm(
    val key: String,
    val kind: AlarmKind,
    val triggerAtMillis: Long,
    val spokenText: String,
    val audioPath: String? = null,
    val sourceId: Long? = null,
)
