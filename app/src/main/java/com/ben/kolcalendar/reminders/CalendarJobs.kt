package com.ben.kolcalendar.reminders

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.CalendarContract
import android.util.Log
import com.ben.kolcalendar.KolApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * System-managed calendar watching, so changes are picked up even when the app process is
 * not running:
 *  - [JOB_CHANGE]: runs shortly after anything in the Calendar provider changes.
 *  - [JOB_PERIODIC]: hourly safety net; also rolls the planning window forward.
 */
object CalendarJobs {
    private const val TAG = "CalendarJobs"
    const val JOB_CHANGE = 1001
    const val JOB_PERIODIC = 1002

    /** Schedules both jobs unless they're already scheduled (re-scheduling would restart a running job). */
    fun ensureScheduled(context: Context) {
        val js = context.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(JOB_CHANGE) == null) scheduleChangeJob(context)
        if (js.getPendingJob(JOB_PERIODIC) == null) {
            val job = JobInfo.Builder(JOB_PERIODIC, component(context))
                .setPeriodic(60 * 60_000L, 15 * 60_000L)
                .setPersisted(true)
                .build()
            runCatching { js.schedule(job) }.onFailure { Log.w(TAG, "periodic job not scheduled", it) }
        }
    }

    /** Content-trigger jobs fire once, so this is called again after each run. */
    fun scheduleChangeJob(context: Context) {
        val job = JobInfo.Builder(JOB_CHANGE, component(context))
            .addTriggerContentUri(
                JobInfo.TriggerContentUri(CalendarContract.CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS)
            )
            .setTriggerContentUpdateDelay(2_000L)
            .setTriggerContentMaxDelay(30_000L)
            .build()
        runCatching { context.getSystemService(JobScheduler::class.java).schedule(job) }
            .onFailure { Log.w(TAG, "change job not scheduled", it) }
    }

    private fun component(context: Context) = ComponentName(context, CalendarSyncJobService::class.java)
}

class CalendarSyncJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val container = (application as KolApp).container
        work = scope.launch {
            runCatching { container.calendarSync.sync() }
                .onFailure { Log.e("CalendarSyncJob", "sync failed", it) }
            jobFinished(params, false)
            if (params.jobId == CalendarJobs.JOB_CHANGE) CalendarJobs.scheduleChangeJob(this@CalendarSyncJobService)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        if (params.jobId == CalendarJobs.JOB_CHANGE) CalendarJobs.scheduleChangeJob(this)
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
