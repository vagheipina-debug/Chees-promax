package com.example.ui.visualizer

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.engine.PieceCode
import com.example.ui.theme.BangersFontFamily
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily

/**
 * Intro Splash Screen for the 9:16 Comic-Book / Arcade Esports Chess Match Visualizer.
 */
@Composable
fun ComicIntroSplash(
    match: ComicMatchData,
    onPlayMatch: () -> Unit,
    onOpenArena: () -> Unit,
    modifier: Modifier = Modifier
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    val cardScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.88f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 240f),
        label = "vs_card_scale"
    )
    val headlineShift by animateFloatAsState(
        targetValue = if (appeared) 0f else -28f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 260f),
        label = "headline_shift"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top mini bar: broadcast badge + Arena switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ComicColors.ElectricCyan)
                    .border(2.dp, ComicColors.InkOutline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = match.eventBadge,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontSize = 12.sp,
                    color = ComicColors.TextInk,
                    letterSpacing = 0.8.sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ComicColors.PanelSurface)
                    .border(1.5.dp, ComicColors.SoftBorder, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenArena)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("splash_open_arena")
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsEsports,
                    contentDescription = "Open full Chess Bot Arena",
                    tint = ComicColors.ElectricCyan,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "FULL ARENA",
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ComicColors.TextBright
                )
            }
        }

        // Bold tilted two-line comic headline (White & Yellow)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationY = headlineShift }
                .rotate(-2.5f)
        ) {
            Box {
                Text(
                    text = match.titleLine1,
                    fontFamily = BangersFontFamily,
                    fontSize = 46.sp,
                    letterSpacing = 2.sp,
                    color = ComicColors.InkOutline,
                    modifier = Modifier.offset(x = 4.dp, y = 4.dp)
                )
                Text(
                    text = match.titleLine1,
                    fontFamily = BangersFontFamily,
                    fontSize = 46.sp,
                    letterSpacing = 2.sp,
                    color = ComicColors.TextBright
                )
            }
            Box(modifier = Modifier.offset(y = (-6).dp)) {
                Text(
                    text = match.titleLine2,
                    fontFamily = BangersFontFamily,
                    fontSize = 54.sp,
                    letterSpacing = 2.5.sp,
                    color = ComicColors.InkOutline,
                    modifier = Modifier.offset(x = 4.dp, y = 4.dp)
                )
                Text(
                    text = match.titleLine2,
                    fontFamily = BangersFontFamily,
                    fontSize = 54.sp,
                    letterSpacing = 2.5.sp,
                    color = ComicColors.ElectricYellow
                )
            }
        }

        // Split-Panel Comic VS Card with Jagged Yellow Lightning Bolt Divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(272.dp)
                .scale(cardScale)
                .rotate(-1.2f)
        ) {
            // Hard offset ink drop shadow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = 6.dp, y = 7.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ComicColors.InkOutline)
            )
            // Main split panel container
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .border(4.dp, ComicColors.InkOutline, RoundedCornerShape(18.dp))
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left panel: Teal halftone + White King
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                Brush.verticalGradient(
                                    listOf(ComicColors.TealPanel, ComicColors.TealPanelDark)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawHalftoneDots(
                                color = Color.Black.copy(alpha = 0.14f),
                                spacing = 16f,
                                maxRadius = 3.2f
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(end = 14.dp)
                        ) {
                            ComicPieceIcon(
                                pieceCode = PieceCode.W_KING,
                                size = 120.dp
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(ComicColors.InkOutline)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "WHITE",
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = ComicColors.ElectricCyan,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }

                    // Right panel: Coral-red halftone + Black King
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                Brush.verticalGradient(
                                    listOf(ComicColors.CoralPanel, ComicColors.CoralPanelDark)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawHalftoneDots(
                                color = Color.Black.copy(alpha = 0.18f),
                                spacing = 16f,
                                maxRadius = 3.2f
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(start = 14.dp)
                        ) {
                            ComicPieceIcon(
                                pieceCode = PieceCode.B_KING,
                                size = 120.dp
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(ComicColors.InkOutline)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "BLACK",
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = ComicColors.CoralRed,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }
                }

                // Jagged yellow lightning bolt + central starburst "VS" badge
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawLightningDivider(
                        height = size.height,
                        centerX = size.width / 2f,
                        boltWidth = 28f
                    )
                    drawStarburst(
                        center = Offset(size.width / 2f, size.height / 2f),
                        outerRadius = 56f,
                        innerRadius = 36f,
                        points = 12,
                        fill = ComicColors.ElectricYellow,
                        outline = ComicColors.InkOutline,
                        outlineWidth = 7f
                    )
                }

                // Crisp "VS" label centered inside the starburst
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "VS",
                        fontFamily = BangersFontFamily,
                        fontSize = 36.sp,
                        color = ComicColors.TextInk,
                        modifier = Modifier.rotate(-5f)
                    )
                }
            }
        }

        // Player names & match metadata
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(
                        text = match.whiteName.uppercase(),
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        fontSize = 20.sp,
                        color = ComicColors.TextBright
                    )
                    Text(
                        text = match.whiteSubtitle,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = ComicColors.ElectricCyan
                    )
                }
                Text(
                    text = "•",
                    fontSize = 20.sp,
                    color = ComicColors.ElectricYellow,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        text = match.blackName.uppercase(),
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        fontSize = 20.sp,
                        color = ComicColors.TextBright,
                        textAlign = TextAlign.End
                    )
                    Text(
                        text = match.blackSubtitle,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = ComicColors.CoralRed,
                        textAlign = TextAlign.End
                    )
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(ComicColors.PanelSurface)
                    .border(1.5.dp, ComicColors.SoftBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = match.openingName.uppercase(),
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ComicColors.ElectricYellow
                )
                Text("•", color = ComicColors.TextMuted, fontSize = 11.sp)
                Text(
                    text = "${match.totalMoves} MOVES",
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ComicColors.TextBright
                )
                Text("•", color = ComicColors.TextMuted, fontSize = 11.sp)
                Text(
                    text = "MATE IN 2 PUZZLE",
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ComicColors.ElectricCyan
                )
            }
        }

        // Comic-styled "PLAY MATCH" CTA button with hard offset shadow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .height(62.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = 5.dp, y = 5.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ComicColors.InkOutline)
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(ComicColors.ElectricYellow, Color(0xFFFFCF1A))
                        )
                    )
                    .border(3.5.dp, ComicColors.InkOutline, RoundedCornerShape(14.dp))
                    .clickable(onClick = onPlayMatch)
                    .testTag("comic_play_match_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play Match",
                    tint = ComicColors.TextInk,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "PLAY MATCH",
                    fontFamily = BangersFontFamily,
                    fontSize = 30.sp,
                    letterSpacing = 2.sp,
                    color = ComicColors.TextInk
                )
            }
        }
    }
}
