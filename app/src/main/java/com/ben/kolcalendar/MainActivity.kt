package com.ben.kolcalendar

import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import com.ben.kolcalendar.ui.memo.NewMemoScreen
import com.ben.kolcalendar.ui.setup.SetupScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ben.kolcalendar.ui.feedback.LocalHaptics
import com.ben.kolcalendar.ui.main.MainScreen
import com.ben.kolcalendar.ui.settings.PinScreen
import com.ben.kolcalendar.ui.settings.SettingsScreen
import com.ben.kolcalendar.ui.settings.SettingsViewModel
import com.ben.kolcalendar.ui.theme.KolColors
import com.ben.kolcalendar.ui.theme.KolTheme
import kotlinx.coroutines.launch

/** The screens of the app's main window. Kept as a simple enum: no nav library needed. */
private enum class Screen { MAIN, NEW_MEMO, PIN, SETTINGS, SETUP }

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val black = android.graphics.Color.BLACK
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(black),
            navigationBarStyle = SystemBarStyle.dark(black),
        )
        // Hebrew only: force RTL even if the phone's language is set to something else.
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val container = (application as KolApp).container
        setContent {
            KolTheme {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalHaptics provides container.haptics,
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(KolColors.Black)
                            .safeDrawingPadding()
                    ) {
                        AppNavigation()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Cheap and coalesced; also picks up a calendar permission granted a moment ago.
        (application as KolApp).container.calendarSync.requestSync()
    }
}

@Composable
private fun AppNavigation() {
    var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
    val settingsViewModel: SettingsViewModel = viewModel()
    val scope = rememberCoroutineScope()

    // The family installs the app, so its very first launch opens the permissions setup.
    LaunchedEffect(Unit) {
        if (!settingsViewModel.isSetupCompleted()) screen = Screen.SETUP
    }

    BackHandler(enabled = screen != Screen.MAIN) { screen = Screen.MAIN }

    when (screen) {
        Screen.MAIN -> MainScreen(
            onOpenSettings = {
                scope.launch {
                    screen = if (settingsViewModel.isPinRequired()) Screen.PIN else Screen.SETTINGS
                }
            },
            onNewReminder = { screen = Screen.NEW_MEMO },
        )
        Screen.NEW_MEMO -> NewMemoScreen(onDone = { screen = Screen.MAIN })
        Screen.PIN -> PinScreen(
            onUnlocked = { screen = Screen.SETTINGS },
            onBack = { screen = Screen.MAIN },
            viewModel = settingsViewModel,
        )
        Screen.SETTINGS -> SettingsScreen(
            onBack = { screen = Screen.MAIN },
            onOpenSetup = { screen = Screen.SETUP },
            viewModel = settingsViewModel,
        )
        Screen.SETUP -> SetupScreen(
            onDone = {
                settingsViewModel.markSetupCompleted()
                screen = Screen.MAIN
            },
        )
    }
}
