package com.ben.kolcalendar.ui.setup

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ben.kolcalendar.KolApp
import com.ben.kolcalendar.R
import com.ben.kolcalendar.ui.theme.KolColors

/**
 * Family-only setup: walks through every permission/setting that could stop reminders.
 * Statuses refresh whenever you come back from a system settings screen.
 */
@Composable
fun SetupScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as KolApp).container }
    val checks = remember { SetupChecks(context, container.speaker) }
    // Bumped on every resume / permission result so statuses are re-read.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    // Recompose when TTS finishes loading.
    val ttsStatus by container.speaker.status.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refresh++ }
    var askedOnce by remember { mutableIntStateOf(0) } // bitmask of steps already asked in-app

    val steps = remember { checks.applicableSteps() }
    val statuses = remember(refresh, ttsStatus) { steps.associateWith { checks.isOk(it) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KolColors.Black)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.setup_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.setup_intro))

        steps.forEach { step ->
            val ok = statuses[step]
            StepCard(
                title = stringResource(step.titleRes()),
                explanation = step.explanation(context, checks.manufacturer),
                ok = ok,
                onFix = {
                    val bit = 1 shl step.ordinal
                    val permission = checks.runtimePermission(step)
                    if (permission != null && askedOnce and bit == 0) {
                        // First try the normal in-app permission dialog...
                        askedOnce = askedOnce or bit
                        permissionLauncher.launch(permission)
                    } else {
                        // ...after that (or for special permissions), open the system screen.
                        context.startSafely(checks.settingsIntent(step), checks.appDetails())
                    }
                },
            )
        }

        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.setup_done))
        }
    }
}

@Composable
private fun StepCard(title: String, explanation: String, ok: Boolean?, onFix: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, if (ok == true) KolColors.White else KolColors.Yellow, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Status is spelled out in words (and a symbol), never by color alone.
        val status = when (ok) {
            true -> stringResource(R.string.setup_status_ok)
            false -> stringResource(R.string.setup_status_missing)
            null -> stringResource(R.string.setup_status_manual)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = KolColors.Yellow)
        Text(status, style = MaterialTheme.typography.titleMedium)
        Text(explanation, style = MaterialTheme.typography.bodyMedium)
        if (ok != true) {
            OutlinedButton(onClick = onFix) { Text(stringResource(R.string.setup_fix)) }
        }
    }
}

private fun SetupStep.titleRes(): Int = when (this) {
    SetupStep.CALENDAR -> R.string.setup_calendar_title
    SetupStep.NOTIFICATIONS -> R.string.setup_notifications_title
    SetupStep.FULL_SCREEN -> R.string.setup_fullscreen_title
    SetupStep.EXACT_ALARMS -> R.string.setup_exact_title
    SetupStep.BATTERY -> R.string.setup_battery_title
    SetupStep.MICROPHONE -> R.string.setup_mic_title
    SetupStep.SPEECH_RECOGNITION -> R.string.setup_recognition_title
    SetupStep.HEBREW_VOICE -> R.string.setup_tts_title
    SetupStep.MANUFACTURER -> R.string.setup_oem_title
}

private fun SetupStep.explanation(context: Context, manufacturer: String): String = context.getString(
    when (this) {
        SetupStep.CALENDAR -> R.string.setup_calendar_text
        SetupStep.NOTIFICATIONS -> R.string.setup_notifications_text
        SetupStep.FULL_SCREEN -> R.string.setup_fullscreen_text
        SetupStep.EXACT_ALARMS -> R.string.setup_exact_text
        SetupStep.BATTERY -> R.string.setup_battery_text
        SetupStep.MICROPHONE -> R.string.setup_mic_text
        SetupStep.SPEECH_RECOGNITION -> R.string.setup_recognition_text
        SetupStep.HEBREW_VOICE -> R.string.setup_tts_text
        SetupStep.MANUFACTURER -> when {
            "samsung" in manufacturer -> R.string.setup_oem_samsung
            "xiaomi" in manufacturer || "redmi" in manufacturer || "poco" in manufacturer -> R.string.setup_oem_xiaomi
            "huawei" in manufacturer || "honor" in manufacturer -> R.string.setup_oem_huawei
            else -> R.string.setup_oem_generic
        }
    }
)

private fun Context.startSafely(intent: Intent, fallback: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        runCatching { startActivity(fallback) }
    } catch (_: SecurityException) {
        runCatching { startActivity(fallback) }
    }
}
