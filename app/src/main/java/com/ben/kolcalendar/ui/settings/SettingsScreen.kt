package com.ben.kolcalendar.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import com.ben.kolcalendar.data.settings.AppSettings
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ben.kolcalendar.R
import com.ben.kolcalendar.ui.theme.KolColors
import com.ben.kolcalendar.voice.Speaker

/**
 * Family settings. Normal-sized UI is fine here (the grandfather never comes here),
 * but it keeps the same black/yellow/white palette. Later phases add sections.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenSetup: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ttsStatus by viewModel.ttsStatus.collectAsStateWithLifecycle()
    var newPin by rememberSaveable { mutableStateOf("") }
    var pinMessage by rememberSaveable { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KolColors.Black)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )

        // --- Shared calendar + morning summary ---
        settings?.let { CalendarSettingsSection(it, viewModel) }

        HorizontalDivider(thickness = 2.dp, color = KolColors.Yellow)

        // --- His recorded memos ---
        MemosSettingsSection(viewModel)

        HorizontalDivider(thickness = 2.dp, color = KolColors.Yellow)

        // --- Reminders ---
        SectionTitle(stringResource(R.string.settings_section_reminders))
        var testScheduled by rememberSaveable { mutableStateOf(false) }
        Button(onClick = {
            viewModel.scheduleTestReminder()
            testScheduled = true
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_test_reminder)) }
        if (testScheduled) Text(stringResource(R.string.settings_test_reminder_scheduled), color = KolColors.Yellow)
        OutlinedButton(onClick = onOpenSetup, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_open_setup))
        }
        settings?.let { s ->
            Stepper(
                label = stringResource(R.string.settings_repeat_interval, s.repeatIntervalMinutes),
                value = s.repeatIntervalMinutes,
                range = AppSettings.REPEAT_INTERVAL_RANGE,
                onChange = viewModel::setRepeatInterval,
            )
            Stepper(
                label = stringResource(R.string.settings_max_rings, s.maxRings),
                value = s.maxRings,
                range = AppSettings.MAX_RINGS_RANGE,
                onChange = viewModel::setMaxRings,
            )
        }

        HorizontalDivider(thickness = 2.dp, color = KolColors.Yellow)

        // --- Voice ---
        SectionTitle(stringResource(R.string.settings_section_voice))
        val statusText = stringResource(
            when (ttsStatus) {
                Speaker.Status.INITIALIZING -> R.string.tts_status_initializing
                Speaker.Status.READY -> R.string.tts_status_ready
                Speaker.Status.NO_HEBREW -> R.string.tts_status_no_hebrew
                Speaker.Status.FAILED -> R.string.tts_status_failed
            }
        )
        Text(stringResource(R.string.settings_tts_status, statusText))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = viewModel::testVoice) { Text(stringResource(R.string.settings_test_voice)) }
            OutlinedButton(onClick = {
                try {
                    context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                } catch (_: ActivityNotFoundException) {
                    // Some OEM builds lack this screen; nothing else to open.
                }
            }) { Text(stringResource(R.string.settings_open_tts_settings)) }
        }

        HorizontalDivider(thickness = 2.dp, color = KolColors.Yellow)

        // --- PIN ---
        SectionTitle(stringResource(R.string.settings_section_pin))
        Text(
            stringResource(
                if (settings?.settingsPin != null) R.string.settings_pin_current_set
                else R.string.settings_pin_current_none
            )
        )
        OutlinedTextField(
            value = newPin,
            onValueChange = { newPin = it.filter(Char::isDigit).take(8); pinMessage = null },
            label = { Text(stringResource(R.string.settings_pin_new)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                pinMessage = if (viewModel.savePin(newPin)) {
                    newPin = ""
                    R.string.settings_pin_saved
                } else {
                    R.string.settings_pin_invalid
                }
            }) { Text(stringResource(R.string.settings_pin_save)) }
            if (settings?.settingsPin != null) {
                OutlinedButton(onClick = {
                    viewModel.removePin()
                    pinMessage = R.string.settings_pin_removed
                }) { Text(stringResource(R.string.settings_pin_remove)) }
            }
        }
        pinMessage?.let { Text(stringResource(it), color = KolColors.Yellow) }

        HorizontalDivider(thickness = 2.dp, color = KolColors.Yellow)

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.back))
        }
    }
}

/** "−  label  +" row; the label states the current value in words for TalkBack. */
@Composable
internal fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit, step: Int = 1) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedButton(onClick = { onChange(value - step) }, enabled = value - step >= range.first) {
            Text("−", modifier = Modifier.semantics { contentDescription = "הפחת" })
        }
        Text(label, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = { onChange(value + step) }, enabled = value + step <= range.last) {
            Text("+", modifier = Modifier.semantics { contentDescription = "הוסף" })
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = KolColors.Yellow,
        modifier = Modifier.semantics { heading() },
    )
}
