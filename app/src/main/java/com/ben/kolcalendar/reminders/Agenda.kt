package com.ben.kolcalendar.reminders

import android.util.Log
import com.ben.kolcalendar.data.db.SilencedEventDao
import com.ben.kolcalendar.data.db.SilencedEventEntity
import com.ben.kolcalendar.data.memo.MemoRepository
import com.ben.kolcalendar.voice.HebrewTimeParser
import com.ben.kolcalendar.voice.Question
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * His schedule = shared-calendar events + his own pending voice memos. Answers voice questions
 * and builds the morning summary from both.
 */
class Agenda(
    private val calendarSync: CalendarSync,
    private val memos: MemoRepository,
    private val silenced: SilencedEventDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val zone: ZoneId get() = ZoneId.systemDefault()

    suspend fun answer(question: Question): List<SpokenPart> {
        val now = clock()
        val zone = zone
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (question) {
            is Question.Day -> {
                val d = question.date
                when {
                    question.pastTense || d.isBefore(today) ->
                        Answers.pastDay(d, itemsForDay(d, includeFinishedMemos = true), now, zone)
                    question.part != null -> Answers.dayPart(d, question.part, itemsForDay(d), now, zone)
                    d == today -> Answers.today(itemsForDay(today), now, zone)
                    else -> Answers.day(HebrewTimeParser.dayPhrase(d, today), DaySummary.itemsOn(itemsForDay(d), d, zone), zone)
                }
            }
            is Question.Range -> Answers.range(
                question.label, question.from, question.to,
                itemsBetween(startOf(question.from.minusDays(1)), startOf(question.to.plusDays(2))),
                now, zone,
            )
            is Question.Find -> Answers.find(question.keywords, itemsBetween(now - DAY_MILLIS, now + FIND_HORIZON_MILLIS), now, zone)
            Question.Reminders -> Answers.reminders(
                itemsBetween(now, now + REMINDERS_HORIZON_MILLIS).filter { it.isMemoItem },
                now, zone,
            )
            Question.Next -> Answers.next(itemsBetween(now, now + NEXT_HORIZON_MILLIS), now, zone)
            Question.Time -> Answers.time(LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone))
            Question.Date -> Answers.date(today)
            // Edits are a conversation (which one? yes/no), handled by MainViewModel.
            is Question.Edit, Question.Unknown -> emptyList()
        }
    }

    /**
     * What he may delete or move: his memos (up to a year ahead) and calendar events in the
     * next two months (which can only be silenced).
     */
    suspend fun editableItems(): List<AgendaItem> {
        val now = clock()
        val events = itemsBetween(now - DAY_MILLIS, now + FIND_HORIZON_MILLIS).filter { !it.isMemoItem }
        val memoItems = itemsBetween(now, now + REMINDERS_HORIZON_MILLIS).filter { it.isMemoItem }
        return events + memoItems
    }

    /** "לא להזכיר לי יותר" on a calendar event: only his phone ignores it; the calendar is untouched. */
    suspend fun silence(item: AgendaItem) {
        val eventId = item.eventId ?: return
        silenced.insert(SilencedEventEntity(eventId, item.beginMillis, item.title, clock()))
        calendarSync.requestSync() // cancels its alarms
    }

    /** Built at the moment the summary rings, so last-minute changes are included. */
    suspend fun morningSummary(): List<SpokenPart> {
        val now = clock()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return Answers.morning(itemsForDay(today), now, zone)
    }

    private suspend fun itemsForDay(day: LocalDate, includeFinishedMemos: Boolean = false): List<AgendaItem> =
        // Widen by a day each side: all-day calendar instances are stored in UTC.
        itemsBetween(startOf(day.minusDays(1)), startOf(day.plusDays(2)), includeFinishedMemos)

    private fun startOf(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()

    /**
     * @param includeFinishedMemos also memos that already rang (for "מה היה לי אתמול");
     *   otherwise only those still to come.
     */
    private suspend fun itemsBetween(from: Long, to: Long, includeFinishedMemos: Boolean = false): List<AgendaItem> {
        val events = calendarSync.eventsBetween(from, to)?.let { calendarSync.withoutSilenced(it) }
        if (events == null) Log.w(TAG, "calendar unreadable; answering from memos only")
        val memoItems = (if (includeFinishedMemos) memos.all() else memos.pending())
            .filter { it.triggerAtMillis in from until to }
            .map {
                AgendaItem(
                    it.text ?: DaySummary.MEMO_TITLE, it.triggerAtMillis, it.triggerAtMillis + 1,
                    audioPath = it.audioPath, isMemoItem = true, memoId = it.id,
                )
            }
        return events.orEmpty().map { it.toAgendaItem() } + memoItems
    }

    private companion object {
        const val TAG = "Agenda"
        const val DAY_MILLIS = 24L * 60 * 60_000L
        const val NEXT_HORIZON_MILLIS = 8 * DAY_MILLIS
        const val FIND_HORIZON_MILLIS = 62 * DAY_MILLIS
        const val REMINDERS_HORIZON_MILLIS = 400 * DAY_MILLIS
    }
}
