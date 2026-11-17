package com.ben.kolcalendar.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ben.kolcalendar.R
import com.ben.kolcalendar.data.calendar.CalendarEvent
import com.ben.kolcalendar.data.settings.AppSettings
import com.ben.kolcalendar.ui.theme.KolColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Family settings for the shared Google Calendar, event reminder timing and the morning summary. */
@Composable
fun CalendarSettingsSection(settings: AppSettings, viewModel: SettingsViewModel) {
    val hasPermission by viewModel.hasCalendarPermission.collectAsStateWithLifecycle()
    val calendars by viewModel.calendars.collectAsStateWithLifecycle()
    val upcoming by viewModel.upcoming.collectAsStateWithLifecycle()

    // Re-read when coming back from system settings (permission, calendar sync toggles).
    LifecycleResumeEffect(settings.calendarId) {
        viewModel.refreshCalendar()
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshCalendar() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.settings_section_calendar))

        if (!hasPermission) {
            Text(stringResource(R.string.calendar_need_permission))
            Button(onClick = { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) }) {
                Text(stringResource(R.string.calendar_grant))
            }
        } else {
            Text(stringResource(R.string.calendar_choose))
            if (calendars.isEmpty()) Text(stringResource(R.string.calendar_none_found), color = KolColors.Yellow)
            calendars.forEach { cal ->
                val selected = cal.id == settings.calendarId
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected, role = Role.RadioButton) { viewModel.selectCalendar(cal.id) }
                        .padding(vertical = 4.dp),
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(cal.name)
                        Text(cal.account, color = KolColors.Yellow)
                        if (!cal.syncing) Text(stringResource(R.string.calendar_not_syncing), color = KolColors.Yellow)
                    }
                }
            }

            if (settings.calendarId != null) {
                Text(stringResource(R.string.calendar_upcoming), color = KolColors.Yellow)
                when {
                    upcoming == null -> Text(stringResource(R.string.tts_status_initializing))
                    upcoming!!.isEmpty() -> Text(stringResource(R.string.calendar_upcoming_none))
                    else -> upcoming!!.forEach { Text("• ${it.familyLabel()}") }
                }
                OutlinedButton(onClick = viewModel::refreshCalendar) { Text(stringResource(R.string.calendar_refresh)) }
            }
        }

        // --- When to remind before each event ---
        Text(stringResource(R.string.offsets_title), color = KolColors.Yellow)
        AppSettings.OFFSET_CHOICES.forEach { minutes ->
            val checked = minutes in settings.eventOffsetsMinutes
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(checked, role = Role.Checkbox) { viewModel.setOffsetEnabled(minutes, it) },
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Text(offsetLabel(minutes), modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (settings.eventOffsetsMinutes.isEmpty()) {
            Text(stringResource(R.string.offsets_none_warning), color = KolColors.Yellow)
        }

        // --- Morning summary ---
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(settings.morningSummaryEnabled, role = Role.Switch) { viewModel.setMorningEnabled(it) },
        ) {
            Text(stringResource(R.string.morning_enabled), modifier = Modifier.weight(1f))
            Switch(checked = settings.morningSummaryEnabled, onCheckedChange = null)
        }
        if (settings.morningSummaryEnabled) {
            val m = settings.morningSummaryMinuteOfDay
            Stepper(
                label = stringResource(R.string.morning_time, "%02d:%02d".format(m / 60, m % 60)),
                value = m,
                range = 0..(24 * 60 - 15),
                onChange = viewModel::setMorningMinute,
                step = 15,
            )
        }
        var morningTestScheduled by rememberSaveable { mutableStateOf(false) }
        OutlinedButton(onClick = {
            viewModel.testMorningSummary()
            morningTestScheduled = true
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.morning_test)) }
        if (morningTestScheduled) Text(stringResource(R.string.settings_test_reminder_scheduled), color = KolColors.Yellow)
    }
}

@Composable
private fun offsetLabel(minutes: Int): String = when (minutes) {
    0 -> stringResource(R.string.offset_at_time)
    15 -> stringResource(R.string.offset_15)
    30 -> stringResource(R.string.offset_30)
    60 -> stringResource(R.string.offset_60)
    120 -> stringResource(R.string.offset_120)
    else -> stringResource(R.string.offset_hours, minutes / 60)
}

private val familyFormat = DateTimeFormatter.ofPattern("EEEE d/M HH:mm", Locale.forLanguageTag("he"))
private val familyDayFormat = DateTimeFormatter.ofPattern("EEEE d/M", Locale.forLanguageTag("he"))

/** "יום רביעי 18/11 10:00 — תור לרופא". All-day dates are stored in UTC. */
private fun CalendarEvent.familyLabel(): String {
    val title = title.ifBlank { "(ללא כותרת)" }
    return if (allDay) {
        "${Instant.ofEpochMilli(beginMillis).atZone(java.time.ZoneOffset.UTC).format(familyDayFormat)} (כל היום) — $title"
    } else {
        "${Instant.ofEpochMilli(beginMillis).atZone(ZoneId.systemDefault()).format(familyFormat)} — $title"
    }
}
