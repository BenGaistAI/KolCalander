package com.ben.kolcalendar.reminders

import android.util.Log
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
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val zone: ZoneId get() = ZoneId.systemDefault()

    suspend fun answer(question: Question): List<SpokenPart> {
        val now = clock()
        val zone = zone
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (question) {
            is Question.Day ->
                if (question.date == today) Answers.today(itemsForDay(today), now, zone)
                else Answers.day(
                    HebrewTimeParser.dayPhrase(question.date, today),
                    DaySummary.itemsOn(itemsForDay(question.date), question.date, zone),
                    zone,
                )
            Question.Next -> Answers.next(itemsBetween(now, now + NEXT_HORIZON_MILLIS), now, zone)
            Question.Time -> Answers.time(LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone))
            Question.Date -> Answers.date(today)
            Question.Unknown -> emptyList()
        }
    }

    /** Built at the moment the summary rings, so last-minute changes are included. */
    suspend fun morningSummary(): List<SpokenPart> {
        val now = clock()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return Answers.morning(itemsForDay(today), now, zone)
    }

    private suspend fun itemsForDay(day: LocalDate): List<AgendaItem> {
        // Widen by a day each side: all-day calendar instances are stored in UTC.
        val from = day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = day.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        return itemsBetween(from, to)
    }

    private suspend fun itemsBetween(from: Long, to: Long): List<AgendaItem> {
        val events = calendarSync.eventsBetween(from, to)
        if (events == null) Log.w(TAG, "calendar unreadable; answering from memos only")
        val memoItems = memos.pending()
            .filter { it.triggerAtMillis in from until to }
            .map { AgendaItem(it.text ?: DaySummary.MEMO_TITLE, it.triggerAtMillis, it.triggerAtMillis + 1, audioPath = it.audioPath) }
        return events.orEmpty().map { it.toAgendaItem() } + memoItems
    }

    private companion object {
        const val TAG = "Agenda"
        const val NEXT_HORIZON_MILLIS = 8L * 24 * 60 * 60_000L
    }
}
