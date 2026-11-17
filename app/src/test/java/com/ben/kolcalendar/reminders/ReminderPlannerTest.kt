package com.ben.kolcalendar.reminders

import com.ben.kolcalendar.data.calendar.CalendarEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPlannerTest {

    private val minute = 60_000L
    private val now = 1_800_000_000_000L

    private fun event(id: Long = 1, title: String = "תור לרופא", inMinutes: Long, allDay: Boolean = false) =
        CalendarEvent(id, title, now + inMinutes * minute, now + (inMinutes + 30) * minute, allDay)

    @Test
    fun defaultOffsetsGiveHourBeforeAndAtTime() {
        val plans = ReminderPlanner.planEventAlarms(
            listOf(event(inMinutes = 180)), ReminderPlanner.DEFAULT_OFFSETS_MINUTES, now,
        )
        assertEquals(2, plans.size)
        assertEquals(now + 120 * minute, plans[0].triggerAtMillis)
        assertEquals("בעוד שעה יש לך תור לרופא", plans[0].spokenText)
        assertEquals(now + 180 * minute, plans[1].triggerAtMillis)
        assertEquals("עכשיו יש לך תור לרופא", plans[1].spokenText)
        assertTrue(plans.all { it.kind == AlarmKind.EVENT && it.sourceId == 1L })
    }

    @Test
    fun remindersAlreadyInThePastAreSkipped() {
        // Event in 30 minutes: the "1 hour before" reminder is already past.
        val plans = ReminderPlanner.planEventAlarms(listOf(event(inMinutes = 30)), listOf(60, 0), now)
        assertEquals(1, plans.size)
        assertEquals("עכשיו יש לך תור לרופא", plans.single().spokenText)
    }

    @Test
    fun eventThatAlreadyStartedGetsNothing() {
        assertTrue(ReminderPlanner.planEventAlarms(listOf(event(inMinutes = -5)), listOf(60, 0), now).isEmpty())
        assertTrue(ReminderPlanner.planEventAlarms(listOf(event(inMinutes = 0)), listOf(0), now).isEmpty())
    }

    @Test
    fun allDayEventsGetNoTimedAlarms() {
        assertTrue(ReminderPlanner.planEventAlarms(listOf(event(inMinutes = 600, allDay = true)), listOf(60, 0), now).isEmpty())
    }

    @Test
    fun duplicateAndNegativeOffsetsAreIgnored() {
        val plans = ReminderPlanner.planEventAlarms(listOf(event(inMinutes = 600)), listOf(60, 60, -10, 0), now)
        assertEquals(2, plans.size)
    }

    @Test
    fun resultIsSortedAcrossEvents() {
        val plans = ReminderPlanner.planEventAlarms(
            listOf(event(id = 1, inMinutes = 300), event(id = 2, title = "ביקור של בן", inMinutes = 100)),
            listOf(60, 0), now,
        )
        assertEquals(plans.sortedBy { it.triggerAtMillis }, plans)
        assertEquals("בעוד שעה יש לך ביקור של בן", plans.first().spokenText)
    }

    @Test
    fun keyChangesWhenEventMoves() {
        val a = event(inMinutes = 100)
        val moved = a.copy(beginMillis = a.beginMillis + 30 * minute)
        assertNotEquals(ReminderPlanner.eventKey(a, 60), ReminderPlanner.eventKey(moved, 60))
        assertEquals(ReminderPlanner.eventKey(a, 60), ReminderPlanner.eventKey(a.copy(title = "x"), 60))
    }

    @Test
    fun blankTitleFallsBack() {
        assertEquals("בעוד שעה יש לך אירוע", ReminderPlanner.eventPhrase("  ", 60))
    }

    @Test
    fun durationPhrases() {
        assertEquals("עכשיו", HebrewDurations.untilPhrase(0))
        assertEquals("בעוד חצי שעה", HebrewDurations.untilPhrase(30))
        assertEquals("בעוד רבע שעה", HebrewDurations.untilPhrase(15))
        assertEquals("בעוד שעתיים", HebrewDurations.untilPhrase(120))
        assertEquals("בעוד שעה וחצי", HebrewDurations.untilPhrase(90))
        assertEquals("בעוד 3 שעות", HebrewDurations.untilPhrase(180))
        assertEquals("בעוד 45 דקות", HebrewDurations.untilPhrase(45))
        assertEquals("בעוד דקה", HebrewDurations.untilPhrase(1))
        assertEquals("בעוד שעתיים ורבע", HebrewDurations.untilPhrase(135))
        assertEquals("בעוד שעה ו-10 דקות", HebrewDurations.untilPhrase(70))
    }
}
