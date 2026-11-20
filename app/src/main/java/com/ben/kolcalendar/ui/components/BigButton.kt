package com.ben.kolcalendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ben.kolcalendar.ui.feedback.LocalHaptics
import com.ben.kolcalendar.ui.theme.KolColors

/**
 * The only kind of button the grandfather sees: a huge solid block with a big icon and a
 * big Hebrew label (never color alone). Give it `Modifier.weight(1f)` inside a Column so
 * it takes a large share of the screen. Every press vibrates strongly; the caller speaks.
 *
 * @param description what TalkBack reads (Hebrew); defaults to the label.
 */
@Composable
fun BigButton(
    label: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = label,
    containerColor: Color = KolColors.Yellow,
    contentColor: Color = KolColors.Black,
) {
    val haptics = LocalHaptics.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(containerColor)
            .clickable(role = Role.Button, onClickLabel = label) {
                haptics?.strongTap()
                onClick()
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // The label is laid out first and the icon takes whatever height is left, so on a
        // small screen (or with a large system font size) the icon shrinks, not the words.
        val labelMaxHeight = maxHeight * 0.6f
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .clearAndSetSemantics { }, // children are described by the parent
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .sizeIn(maxWidth = 180.dp, maxHeight = 180.dp)
                    .aspectRatio(1f, matchHeightConstraintsFirst = true),
            )
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = label,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = labelMaxHeight),
                maxLines = 2,
                style = TextStyle(
                    color = contentColor,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                // As big as fits (up to 64sp); shrinks only when the label can't fit otherwise,
                // so the whole word is always visible even on small phones.
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 64.sp),
            )
        }
    }
}
