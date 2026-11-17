package com.ben.kolcalendar.ui.main

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ben.kolcalendar.ui.feedback.LocalHaptics
import com.ben.kolcalendar.ui.theme.KolColors

private const val HOLD_MILLIS = 3_000L

/**
 * Small, deliberately hard-to-trigger entry to the family settings: it opens only after
 * holding it for 3 seconds. A normal tap does nothing, so the grandfather can't wander in.
 * TalkBack users (family) get it through the standard long-press action.
 */
@Composable
fun SettingsCorner(onTriggered: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    var holding by remember { mutableStateOf(false) }
    val actionLabel = stringResource(com.ben.kolcalendar.R.string.settings_corner_action)
    val description = stringResource(com.ben.kolcalendar.R.string.settings_corner_description)

    Text(
        text = stringResource(
            if (holding) com.ben.kolcalendar.R.string.settings_corner_hint
            else com.ben.kolcalendar.R.string.settings_corner
        ),
        color = KolColors.Yellow,
        fontSize = 18.sp,
        modifier = modifier
            .border(2.dp, KolColors.Yellow, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics {
                contentDescription = description
                onLongClick(label = actionLabel) { onTriggered(); true }
            }
            .pointerInput(onTriggered) {
                awaitEachGesture {
                    awaitFirstDown()
                    holding = true
                    // Non-null = finger lifted (or gesture cancelled) before 3 seconds passed.
                    val releasedEarly = withTimeoutOrNull(HOLD_MILLIS) {
                        waitForUpOrCancellation()
                        true
                    }
                    holding = false
                    if (releasedEarly == null) {
                        haptics?.strongTap()
                        onTriggered()
                        waitForUpOrCancellation()
                    }
                }
            },
    )
}
