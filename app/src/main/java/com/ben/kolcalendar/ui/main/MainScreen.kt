package com.ben.kolcalendar.ui.main

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ben.kolcalendar.R
import com.ben.kolcalendar.ui.components.BigButton
import com.ben.kolcalendar.ui.theme.KolColors

/** The grandfather's home screen: exactly two huge buttons. */
@Composable
fun MainScreen(
    onOpenSettings: () -> Unit,
    onNewReminder: () -> Unit,
    viewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        val talkBackOn = context.getSystemService<AccessibilityManager>()?.isTouchExplorationEnabled == true
        viewModel.onScreenShown(talkBackOn)
        onPauseOrDispose { }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KolColors.Black)
            .padding(16.dp),
    ) {
        // The ask button comes first so TalkBack's focus order is: ask, new reminder, settings.
        val askState by viewModel.askState.collectAsStateWithLifecycle()
        val listening = askState == MainViewModel.AskState.LISTENING
        BigButton(
            label = stringResource(if (listening) R.string.alarm_listening else R.string.btn_ask),
            description = stringResource(if (listening) R.string.alarm_listening else R.string.btn_ask_description),
            icon = painterResource(R.drawable.ic_mic),
            onClick = viewModel::onAskPressed,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.height(20.dp))
        BigButton(
            label = stringResource(R.string.btn_new_reminder),
            description = stringResource(R.string.btn_new_reminder_description),
            icon = painterResource(R.drawable.ic_alarm_add),
            onClick = {
                viewModel.onLeavingForNewReminder()
                onNewReminder()
            },
            modifier = Modifier.weight(1f),
            containerColor = KolColors.White,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.Start,
        ) {
            SettingsCorner(
                onTriggered = {
                    viewModel.onLeavingForSettings()
                    onOpenSettings()
                },
            )
        }
    }
}
