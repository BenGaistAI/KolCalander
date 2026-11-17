package com.ben.kolcalendar.ui.alarm

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ben.kolcalendar.R
import com.ben.kolcalendar.ui.theme.KolColors
import com.ben.kolcalendar.ui.theme.KolTheme

/**
 * Full-screen reminder, shown over the lock screen. The whole screen is one target:
 * a tap anywhere confirms. Saying "אישרתי" / "בסדר" also confirms.
 */
class AlarmActivity : ComponentActivity() {

    private val viewModel: AlarmViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val black = android.graphics.Color.BLACK
        enableEdgeToEdge(SystemBarStyle.dark(black), SystemBarStyle.dark(black))
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        // Back must not silently dismiss a reminder he hasn't acknowledged.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })

        setContent {
            KolTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val listening by viewModel.listening.collectAsStateWithLifecycle()
                    LaunchedEffect(state) {
                        if (state is AlarmViewModel.UiState.Finished) finish()
                    }
                    AlarmScreen(state, listening, onConfirm = viewModel::confirm)
                }
            }
        }
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }
}

@Composable
private fun AlarmScreen(state: AlarmViewModel.UiState, listening: Boolean, onConfirm: () -> Unit) {
    val texts = (state as? AlarmViewModel.UiState.Ringing)?.texts.orEmpty()
    val reminderText = texts.joinToString("\n")
    val tapToConfirm = stringResource(R.string.alarm_tap_anywhere)
    val description = stringResource(R.string.alarm_screen_description, reminderText)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KolColors.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = tapToConfirm,
                onClick = onConfirm,
            )
            .semantics { contentDescription = description }
            .safeDrawingPadding()
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics { },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.alarm_title),
                color = KolColors.Yellow,
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
            )
            BasicText(
                text = reminderText,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 16.dp),
                style = TextStyle(
                    color = KolColors.White,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 64.sp),
            )
            // Solid yellow "confirm" block: big icon + label, but the whole screen is the target.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.8f)
                    .background(KolColors.Yellow, androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = KolColors.Black,
                    modifier = Modifier.size(120.dp),
                )
                Text(
                    tapToConfirm,
                    color = KolColors.Black,
                    fontSize = 40.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(if (listening) R.string.alarm_listening else R.string.alarm_say_confirm),
                color = KolColors.Yellow,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}
