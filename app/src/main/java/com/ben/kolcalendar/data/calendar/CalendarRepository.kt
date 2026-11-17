package com.ben.kolcalendar.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A calendar on the phone, for the family's picker in settings. */
data class CalendarInfo(
    val id: Long,
    val name: String,
    val account: String,
    /** False if the phone isn't syncing this calendar: new events from family won't arrive. */
    val syncing: Boolean,
)

/**
 * Reads the Google Calendar that is already synced to the phone (CalendarContract).
 * No network or backend of our own: Google syncs the calendar, we only read it.
 */
class CalendarRepository(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun listCalendars(): List<CalendarInfo> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.SYNC_EVENTS,
        )
        val result = mutableListOf<CalendarInfo>()
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI, projection, null, null,
            "${CalendarContract.Calendars.ACCOUNT_NAME}, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME}",
        )?.use { c ->
            while (c.moveToNext()) {
                result += CalendarInfo(
                    id = c.getLong(0),
                    name = c.getString(1).orEmpty(),
                    account = c.getString(2).orEmpty(),
                    syncing = c.getInt(3) == 1,
                )
            }
        }
        result
    }

    /**
     * Event occurrences (recurring events expanded) in [fromMillis, toMillis) for one calendar.
     * Cancelled occurrences are skipped.
     * @throws SecurityException if the calendar permission was revoked.
     */
    suspend fun instances(calendarId: Long, fromMillis: Long, toMillis: Long): List<CalendarEvent> =
        withContext(Dispatchers.IO) {
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
                ContentUris.appendId(it, fromMillis)
                ContentUris.appendId(it, toMillis)
            }.build()
            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
            )
            val selection = "${CalendarContract.Instances.CALENDAR_ID} = ? AND " +
                "(${CalendarContract.Instances.STATUS} IS NULL OR ${CalendarContract.Instances.STATUS} != ?)"
            val args = arrayOf(calendarId.toString(), CalendarContract.Instances.STATUS_CANCELED.toString())

            val result = mutableListOf<CalendarEvent>()
            context.contentResolver.query(uri, projection, selection, args, "${CalendarContract.Instances.BEGIN} ASC")
                ?.use { c ->
                    while (c.moveToNext()) {
                        result += CalendarEvent(
                            eventId = c.getLong(0),
                            title = c.getString(1).orEmpty(),
                            beginMillis = c.getLong(2),
                            endMillis = c.getLong(3),
                            allDay = c.getInt(4) == 1,
                        )
                    }
                }
            Log.d(TAG, "read ${result.size} instances for calendar $calendarId")
            result
        }

    private companion object {
        const val TAG = "CalendarRepository"
    }
}
