package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Applies the signature Comic Match Visualizer & Replay card treatment:
 * sharp dark-ink offset drop shadow + thick ink outline + rounded panel surface.
 */
fun Modifier.comicPanel(
    background: Color = ArenaColors.SurfaceDark,
    borderColor: Color = ArenaColors.InkOutline,
    cornerRadius: Dp = 14.dp,
    borderWidth: Dp = 2.5.dp,
    shadowOffset: Dp = 3.5.dp,
    shadowColor: Color = ArenaColors.InkOutline
): Modifier = this
    .drawBehind {
        val offsetPx = shadowOffset.toPx()
        val radiusPx = cornerRadius.toPx()
        drawRoundRect(
            color = shadowColor,
            topLeft = Offset(offsetPx, offsetPx),
            size = size,
            cornerRadius = CornerRadius(radiusPx, radiusPx)
        )
    }
    .clip(RoundedCornerShape(cornerRadius))
    .background(background)
    .border(borderWidth, borderColor, RoundedCornerShape(cornerRadius))

/**
 * Compact comic ribbon/badge with crisp dark ink outline and offset shadow.
 */
@Composable
fun ComicBadgePill(
    text: String,
    background: Color,
    textColor: Color = ArenaColors.TextOnAccent,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .drawBehind {
                val off = 2.dp.toPx()
                drawRoundRect(
                    color = ArenaColors.InkOutline,
                    topLeft = Offset(off, off),
                    size = size,
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .border(1.5.dp, ArenaColors.InkOutline, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            fontSize = 11.sp,
            letterSpacing = 0.6.sp,
            color = textColor,
            maxLines = 1
        )
    }
}

/**
 * Bold angled-feel comic section header ribbon with a bright vertical accent tab.
 */
@Composable
fun ComicSectionHeader(
    title: String,
    accent: Color = ArenaColors.TacticalCyan,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
                .border(1.dp, ArenaColors.InkOutline, RoundedCornerShape(2.dp))
        )
        Text(
            text = title,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            fontSize = 15.sp,
            letterSpacing = 1.0.sp,
            color = accent,
            style = MaterialTheme.typography.labelLarge
        )
    }
}
