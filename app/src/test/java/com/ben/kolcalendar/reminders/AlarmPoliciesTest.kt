package com.ben.kolcalendar.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmPoliciesTest {

    private val minute = 60_000L
    private val now = 1_800_000_000_000L

    // --- RepeatPolicy ---

    @Test
    fun repeatsEveryIntervalUntilMaxRings() {
        assertEquals(now + 2 * minute, RepeatPolicy.nextRingAt(1, now, intervalMinutes = 2, maxRings = 5))
        assertEquals(now + 2 * minute, RepeatPolicy.nextRingAt(4, now, 2, 5))
        assertNull(RepeatPolicy.nextRingAt(5, now, 2, 5))
        assertNull(RepeatPolicy.nextRingAt(6, now, 2, 5))
    }

    @Test
    fun maxRingsOfOneMeansNoRepeat() {
        assertNull(RepeatPolicy.nextRingAt(1, now, 2, 1))
    }

    @Test
    fun intervalIsAtLeastOneMinute() {
        assertEquals(now + minute, RepeatPolicy.nextRingAt(1, now, 0, 5))
    }

    @Test
    fun fiveRingsSpanEightMinutes() {
        var t = now
        var ring = 1
        val times = mutableListOf(t)
        while (true) {
            t = RepeatPolicy.nextRingAt(ring, t, 2, 5) ?: break
            times += t
            ring++
        }
        assertEquals(5, times.size)
        assertEquals(now + 8 * minute, times.last())
    }

    // --- ReschedulePolicy ---

    @Test
    fun futureAlarmKeepsItsTime() {
        assertEquals(ReschedulePolicy.Decision.RingAt(now + minute), ReschedulePolicy.decide(now + minute, now))
    }

    @Test
    fun recentlyMissedAlarmRingsSoon() {
        val d = ReschedulePolicy.decide(now - 20 * minute, now)
        assertEquals(ReschedulePolicy.Decision.RingAt(now + ReschedulePolicy.LATE_DELAY_MILLIS), d)
    }

    @Test
    fun oldMissedAlarmIsMarkedMissed() {
        assertEquals(ReschedulePolicy.Decision.Missed, ReschedulePolicy.decide(now - 61 * minute, now))
    }

    // --- AlarmDiff ---

    private fun stored(id: Long, key: String, status: AlarmStatus = AlarmStatus.SCHEDULED, at: Long = now, text: String = "t") =
        AlarmDiff.Stored(id, key, status, at, text)

    private fun plan(key: String, at: Long = now, text: String = "t") =
        PlannedAlarm(key, AlarmKind.EVENT, at, text)

    @Test
    fun newAlarmsAreAddedAndRemovedOnesCancelled() {
        val r = AlarmDiff.compute(
            stored = listOf(stored(1, "a"), stored(2, "b")),
            desired = listOf(plan("b"), plan("c")),
        )
        assertEquals(listOf(1L), r.toCancel)
        assertEquals(listOf("c"), r.toUpsert.map { it.key })
    }

    @Test
    fun unchangedAlarmsAreLeftAlone() {
        val r = AlarmDiff.compute(listOf(stored(1, "a")), listOf(plan("a")))
        assertTrue(r.toCancel.isEmpty())
        assertTrue(r.toUpsert.isEmpty())
    }

    @Test
    fun changedTextOrTimeIsUpdated() {
        val r = AlarmDiff.compute(
            listOf(stored(1, "a"), stored(2, "b")),
            listOf(plan("a", text = "renamed"), plan("b", at = now + minute)),
        )
        assertEquals(listOf("a", "b"), r.toUpsert.map { it.key })
        assertTrue(r.toCancel.isEmpty())
    }

    @Test
    fun ringingAlarmOfDeletedOrMovedEventIsOrphaned() {
        val begin = now + 60 * minute
        val stored = listOf(
            stored(1, "event:7:$begin:0", AlarmStatus.RINGING),          // event 7 deleted
            stored(2, "event:8:$begin:60", AlarmStatus.RINGING),         // event 8 still there
            stored(3, "event:9:$begin:0", AlarmStatus.SCHEDULED),        // not ringing: diff's job
            stored(4, "event:10:${now - 5 * 24 * 60 * minute}:0", AlarmStatus.RINGING), // outside read window
            stored(5, "memo:3", AlarmStatus.RINGING),                    // not an event
        )
        val present = setOf(8L to begin)
        assertEquals(listOf(1L), AlarmDiff.orphanedRinging(stored, present, readFrom = now - 24 * 60 * minute))
    }

    @Test
    fun eventKeysParse() {
        assertEquals(12L to 34L, AlarmDiff.parseEventKey("event:12:34:60"))
        assertEquals(null, AlarmDiff.parseEventKey("memo:1"))
        assertEquals(null, AlarmDiff.parseEventKey("event:x:34:0"))
    }

    @Test
    fun ringingOrFinishedAlarmsAreNeverCancelledOrReplaced() {
        val r = AlarmDiff.compute(
            stored = listOf(
                stored(1, "ringing", AlarmStatus.RINGING),
                stored(2, "done", AlarmStatus.DONE),
                stored(3, "missed", AlarmStatus.MISSED),
            ),
            desired = listOf(plan("done", text = "changed")),
        )
        assertTrue(r.toCancel.isEmpty())
        assertTrue(r.toUpsert.isEmpty())
    }
}
