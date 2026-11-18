package com.ben.kolcalendar

import android.content.Context
import android.media.AudioAttributes
import com.ben.kolcalendar.data.calendar.CalendarRepository
import com.ben.kolcalendar.data.db.AlarmEntity
import com.ben.kolcalendar.data.db.AppDatabase
import com.ben.kolcalendar.data.memo.MemoRepository
import com.ben.kolcalendar.reminders.CalendarSync
import com.ben.kolcalendar.reminders.DaySummary
import com.ben.kolcalendar.data.settings.SettingsRepository
import com.ben.kolcalendar.reminders.Agenda
import com.ben.kolcalendar.reminders.AlarmKind
import com.ben.kolcalendar.reminders.AlarmScheduler
import com.ben.kolcalendar.reminders.AlarmService
import com.ben.kolcalendar.reminders.PlannedAlarm
import com.ben.kolcalendar.reminders.ReminderRepository
import com.ben.kolcalendar.reminders.RingingState
import com.ben.kolcalendar.ui.feedback.Haptics
import com.ben.kolcalendar.voice.Listener
import com.ben.kolcalendar.voice.Speaker

/**
 * Manual dependency container: the single place where app-wide objects are created.
 * Any class that needs one of these gets it from here (via [KolApp.container]).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings = SettingsRepository(appContext)
    val haptics = Haptics(appContext)
    val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    /** Button feedback and answers. */
    val speaker: Speaker by lazy { Speaker(appContext) }

    /** Reminders: plays on the ALARM stream so it's loud even when the ringer is low. */
    val alarmSpeaker: Speaker by lazy { Speaker(appContext, AudioAttributes.USAGE_ALARM) }

    val listener: Listener by lazy { Listener(appContext) }

    val alarmScheduler: AlarmScheduler by lazy { AlarmScheduler(appContext) }
    val reminders: ReminderRepository by lazy {
        ReminderRepository(database.alarmDao(), alarmScheduler, settings)
    }
    val ringingState = RingingState()

    val calendarRepository = CalendarRepository(appContext)
    val calendarSync: CalendarSync by lazy {
        CalendarSync(appContext, calendarRepository, settings, reminders, database.silencedEventDao())
    }

    val memos: MemoRepository by lazy {
        MemoRepository(appContext, database.memoDao(), reminders)
    }

    /** Calendar events + his memos: answers questions and builds the morning summary. */
    val agenda: Agenda by lazy { Agenda(calendarSync, memos, database.silencedEventDao()) }

    /** He confirmed (tap, voice, or notification button): silence everything that's ringing. */
    suspend fun confirmRinging(context: Context) {
        val confirmed = reminders.confirmAllRinging()
        AlarmService.stop(context)
        if (confirmed.isNotEmpty()) speaker.speak(appContext.getString(R.string.say_alarm_confirmed))
        confirmed.filter { it.kind == AlarmKind.MEMO }.forEach { alarm -> alarm.sourceId?.let { memos.markDone(it) } }
    }

    /** Settings → "test reminder": rings in a few seconds so the family can lock the phone first. */
    suspend fun scheduleTestReminder(delayMillis: Long): Long {
        val now = System.currentTimeMillis()
        return reminders.scheduleOne(
            PlannedAlarm(
                key = "test:$now",
                kind = AlarmKind.TEST,
                triggerAtMillis = now + delayMillis,
                spokenText = appContext.getString(R.string.say_test_reminder),
            )
        )
    }

    /** Settings → "play morning summary now": rings like the real one, with today's events. */
    suspend fun scheduleTestMorningSummary(delayMillis: Long): Long {
        val now = System.currentTimeMillis()
        return reminders.scheduleOne(
            PlannedAlarm(
                key = "${AlarmEntity.MORNING_TEST_KEY_PREFIX}$now",
                kind = AlarmKind.TEST,
                triggerAtMillis = now + delayMillis,
                spokenText = DaySummary.MORNING_PLACEHOLDER,
            )
        )
    }
}
