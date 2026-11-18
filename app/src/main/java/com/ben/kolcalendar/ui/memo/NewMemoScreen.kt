package com.ben.kolcalendar.ui.memo

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ben.kolcalendar.R
import com.ben.kolcalendar.ui.components.BigButton
import com.ben.kolcalendar.ui.memo.NewMemoViewModel.Step
import com.ben.kolcalendar.ui.theme.KolColors

/** "תזכורת חדשה": record, say when, confirm. At most 2 huge buttons at any moment. */
@Composable
fun NewMemoScreen(onDone: () -> Unit) {
    val viewModel = rememberFreshMemoViewModel()
    val step by viewModel.step.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.start() }
    LaunchedEffect(step) { if (step == Step.Finished) onDone() }
    BackHandler { viewModel.onCancelPressed() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KolColors.Black)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val (title, subtitle) = when (val s = step) {
            Step.Preparing -> stringResource(R.string.memo_title_preparing) to ""
            Step.ReadyToRecord -> stringResource(R.string.memo_title_ready) to stringResource(R.string.memo_sub_ready)
            Step.Recording -> stringResource(R.string.memo_title_recording) to stringResource(R.string.memo_sub_recording)
            is Step.AskingWhen -> stringResource(R.string.memo_title_when) to
                if (s.listening) stringResource(R.string.alarm_listening) else ""
            is Step.Confirming -> "${s.spokenWhen}?" to
                if (s.listening) stringResource(R.string.alarm_listening) else stringResource(R.string.memo_sub_confirm)
            Step.Saving, Step.Finished -> stringResource(R.string.memo_title_saving) to ""
        }
        StatusText(title, subtitle, Modifier.weight(0.8f))

        when (val s = step) {
            Step.Preparing -> {
                // Nothing to stop yet; only cancel is offered while the instructions play.
                Spacer(Modifier.weight(1.2f))
                Spacer(Modifier.height(16.dp))
                CancelButton(viewModel)
            }
            Step.ReadyToRecord -> {
                BigButton(
                    label = stringResource(R.string.btn_record),
                    description = stringResource(R.string.btn_record_description),
                    icon = painterResource(R.drawable.ic_mic),
                    onClick = viewModel::onRecordAgainPressed,
                    modifier = Modifier.weight(1.2f),
                )
                Spacer(Modifier.height(16.dp))
                CancelButton(viewModel)
            }
            Step.Recording -> {
                BigButton(
                    label = stringResource(R.string.btn_done_recording),
                    icon = painterResource(R.drawable.ic_check),
                    onClick = viewModel::onDoneRecordingPressed,
                    modifier = Modifier.weight(1.2f),
                )
                Spacer(Modifier.height(16.dp))
                CancelButton(viewModel)
            }
            is Step.AskingWhen -> {
                BigButton(
                    label = stringResource(R.string.btn_say_when),
                    description = stringResource(R.string.btn_say_when_description),
                    icon = painterResource(R.drawable.ic_mic),
                    onClick = viewModel::onSayWhenPressed,
                    modifier = Modifier.weight(1.2f),
                )
                Spacer(Modifier.height(16.dp))
                CancelButton(viewModel)
            }
            is Step.Confirming -> {
                BigButton(
                    label = stringResource(R.string.btn_yes),
                    description = stringResource(R.string.btn_yes_description, s.spokenWhen),
                    icon = painterResource(R.drawable.ic_check),
                    onClick = viewModel::onYesPressed,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.height(16.dp))
                BigButton(
                    label = stringResource(R.string.btn_no),
                    description = stringResource(R.string.btn_no_description),
                    icon = painterResource(R.drawable.ic_close),
                    onClick = viewModel::onNoPressed,
                    modifier = Modifier.weight(1f),
                    containerColor = KolColors.White,
                )
            }
            Step.Saving, Step.Finished -> Spacer(Modifier.weight(2f))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CancelButton(viewModel: NewMemoViewModel) {
    BigButton(
        label = stringResource(R.string.btn_cancel),
        icon = painterResource(R.drawable.ic_close),
        onClick = viewModel::onCancelPressed,
        modifier = Modifier.weight(0.8f),
        containerColor = KolColors.White,
    )
}

/** Big status line; announced by TalkBack whenever it changes. */
@Composable
private fun StatusText(title: String, subtitle: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
            style = TextStyle(
                color = KolColors.Yellow,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 52.sp),
        )
        if (subtitle.isNotEmpty()) {
            BasicText(
                text = subtitle,
                style = TextStyle(
                    color = KolColors.White,
                    fontSize = 32.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

/**
 * A new conversation every time the screen opens: the ViewModel lives exactly as long as this
 * screen, and leaving the screen cleans up the recorder and microphone.
 */
@Composable
private fun rememberFreshMemoViewModel(): NewMemoViewModel {
    val app = LocalContext.current.applicationContext as Application
    val owner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    return viewModel(
        viewModelStoreOwner = owner,
        factory = viewModelFactory { initializer { NewMemoViewModel(app) } },
    )
}
