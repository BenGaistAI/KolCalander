package com.ben.kolcalendar

import android.app.Application
import com.ben.kolcalendar.reminders.CalendarJobs
import com.ben.kolcalendar.reminders.ReminderNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KolApp : Application() {

    lateinit var container: AppContainer
        private set

    /** For work that should outlive any one screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotifications.createChannels(this)
        // Belt and braces: re-register alarms whenever the process starts, in case the boot
        // broadcast was missed (some phones delay or drop it for "sleeping" apps).
        appScope.launch {
            container.reminders.rescheduleAll()
            container.memos.cleanup()
        }
        CalendarJobs.ensureScheduled(this)
        container.calendarSync.requestSync()
    }
}
