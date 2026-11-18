package com.ben.kolcalendar.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ben.kolcalendar.R
import com.ben.kolcalendar.ui.theme.KolColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Family view of the memos he recorded: listen to one, or delete a mistaken one. */
@Composable
fun MemosSettingsSection(viewModel: SettingsViewModel) {
    val memos by viewModel.memos.collectAsStateWithLifecycle()
    // Two-step delete instead of a dialog: first tap arms, second tap deletes.
    var armedId by remember { mutableStateOf<Long?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.memos_title))
        if (memos.isEmpty()) Text(stringResource(R.string.memos_none))
        memos.forEach { memo ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(2.dp, KolColors.Yellow, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val time = Instant.ofEpochMilli(memo.triggerAtMillis).atZone(ZoneId.systemDefault()).format(memoFormat)
                Text("$time — ${memo.text ?: stringResource(R.string.memos_recording)}")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { viewModel.playMemo(memo) }) { Text(stringResource(R.string.memos_play)) }
                    OutlinedButton(onClick = {
                        if (armedId == memo.id) {
                            viewModel.deleteMemo(memo)
                            armedId = null
                        } else {
                            armedId = memo.id
                        }
                    }) {
                        Text(stringResource(if (armedId == memo.id) R.string.memos_delete_confirm else R.string.memos_delete))
                    }
                }
            }
        }

        // Calendar events he asked not to be reminded about ("אל תזכיר לי על ...").
        val silenced by viewModel.silenced.collectAsStateWithLifecycle()
        if (silenced.isNotEmpty()) {
            SectionTitle(stringResource(R.string.silenced_title))
            Text(stringResource(R.string.silenced_explain))
            silenced.forEach { event ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, KolColors.Yellow, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val time = Instant.ofEpochMilli(event.beginMillis).atZone(ZoneId.systemDefault()).format(memoFormat)
                    Text("$time — ${event.title}")
                    OutlinedButton(onClick = { viewModel.unsilence(event) }) { Text(stringResource(R.string.silenced_restore)) }
                }
            }
        }
    }
}

private val memoFormat = DateTimeFormatter.ofPattern("EEEE d/M HH:mm", Locale.forLanguageTag("he"))
