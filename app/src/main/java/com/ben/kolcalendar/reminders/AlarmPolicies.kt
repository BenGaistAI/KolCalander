package com.ben.kolcalendar.reminders

/** Pure scheduling rules, kept separate from Android so they can be unit-tested. */

object RepeatPolicy {
    /**
     * Called each time an alarm rings.
     *
     * @param ringNumber which ring this is, starting at 1.
     * @param maxRings total number of times to speak the reminder (default 5).
     * @return when to ring again if he hasn't confirmed, or null if this was the last ring.
     */
    fun nextRingAt(ringNumber: Int, firedAtMillis: Long, intervalMinutes: Int, maxRings: Int): Long? =
        if (ringNumber >= maxRings) null
        else firedAtMillis + intervalMinutes.coerceAtLeast(1) * 60_000L
}

object ReschedulePolicy {

    sealed interface Decision {
        data class RingAt(val millis: Long) : Decision
        data object Missed : Decision
    }

    /** An alarm that was due up to this long ago (e.g. phone was off) still rings, right away. */
    const val LATE_GRACE_MILLIS = 60 * 60_000L

    /** Small delay so the phone finishes booting before a late alarm rings. */
    const val LATE_DELAY_MILLIS = 15_000L

    /** Used after a reboot, app update or clock change, for every alarm still waiting to ring. */
    fun decide(triggerAtMillis: Long, now: Long): Decision = when {
        triggerAtMillis > now -> Decision.RingAt(triggerAtMillis)
        now - triggerAtMillis <= LATE_GRACE_MILLIS -> Decision.RingAt(now + LATE_DELAY_MILLIS)
        else -> Decision.Missed
    }
}

/**
 * Compares stored alarms of one kind with the alarms that should exist now
 * (e.g. after the calendar changed).
 */
object AlarmDiff {

    data class Stored(val id: Long, val key: String, val status: AlarmStatus, val triggerAtMillis: Long, val spokenText: String)

    data class Result(
        /** Stored alarms (ids) that no longer should exist and haven't rung yet: cancel them. */
        val toCancel: List<Long>,
        /** Alarms to create, or to update in place if the key exists but time/text changed. */
        val toUpsert: List<PlannedAlarm>,
    )

    fun compute(stored: List<Stored>, desired: List<PlannedAlarm>): Result {
        val desiredByKey = desired.associateBy { it.key }
        val storedByKey = stored.associateBy { it.key }

        // Only untouched alarms are cancelled. One that's ringing (or done) is left alone, so an
        // event edit can never cut off a reminder he is in the middle of hearing.
        val toCancel = stored
            .filter { it.status == AlarmStatus.SCHEDULED && it.key !in desiredByKey }
            .map { it.id }

        val toUpsert = desired.filter { plan ->
            val existing = storedByKey[plan.key]
            existing == null ||
                (existing.status == AlarmStatus.SCHEDULED &&
                    (existing.triggerAtMillis != plan.triggerAtMillis || existing.spokenText != plan.spokenText))
        }
        return Result(toCancel, toUpsert)
    }

    /**
     * Ringing event alarms whose event no longer exists at that time (deleted or moved in the
     * calendar while the reminder was repeating). Their repeats should stop.
     *
     * Ringing alarms can't simply be compared with the planned list, because an alarm that
     * already rang is in the past and therefore never planned again.
     *
     * @param present (eventId, beginMillis) of every event occurrence just read.
     * @param readFrom start of the window that was read; older events aren't judged.
     */
    fun orphanedRinging(stored: List<Stored>, present: Set<Pair<Long, Long>>, readFrom: Long): List<Long> =
        stored.filter { it.status == AlarmStatus.RINGING }.mapNotNull { alarm ->
            val (eventId, begin) = parseEventKey(alarm.key) ?: return@mapNotNull null
            if (begin >= readFrom && (eventId to begin) !in present) alarm.id else null
        }

    /** "event:<eventId>:<beginMillis>:<offset>" → (eventId, beginMillis). */
    fun parseEventKey(key: String): Pair<Long, Long>? {
        val parts = key.split(':')
        if (parts.size != 4 || parts[0] != "event") return null
        val id = parts[1].toLongOrNull() ?: return null
        val begin = parts[2].toLongOrNull() ?: return null
        return id to begin
    }
}
