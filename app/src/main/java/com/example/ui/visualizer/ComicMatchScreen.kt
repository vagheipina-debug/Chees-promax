package com.example.ui.visualizer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.ui.theme.BangersFontFamily
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.delay

/**
 * Full 9:16 Comic-Book / Arcade Esports Match Replay & Visualizer screen
 * synced with ComicAudioEngine (dynamic music + SFX + chimes + countdown ticks + victory sting)
 * and extra micro-animations (speed trails, starbursts, ripples, screen shake, reply walkthrough).
 */
@Composable
fun ComicMatchScreen(
    match: ComicMatchData,
    audioEngine: ComicAudioEngine,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onBackToSplash: () -> Unit,
    onOpenArena: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentPly by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var speedMs by remember { mutableIntStateOf(1650) }
    var animNonce by remember { mutableIntStateOf(0) }
    var activeCallout by remember { mutableStateOf<ComicCallout?>(null) }
    var calloutVisible by remember { mutableStateOf(false) }

    // Puzzle pause state ("FIND MATE IN 2!")
    var activePuzzle by remember { mutableStateOf<ComicPuzzlePrompt?>(null) }
    var puzzleRemainingSec by remember { mutableFloatStateOf(0f) }
    var puzzleHintShown by remember { mutableStateOf(false) }
    var puzzleShownOnce by remember { mutableStateOf(false) }

    // Animated Legal-Reply Walkthrough state
    var walkthroughIndex by remember { mutableIntStateOf(-1) }

    val tickerListState = rememberLazyListState()

    val currentRecord = if (currentPly > 0) match.plies.getOrNull(currentPly - 1) else null
    val displayedPosition = currentRecord?.positionAfter ?: match.initialPosition
    val whiteBarFraction = match.whiteBarFractionForPly(currentPly)
    val isVictory = currentPly >= match.plies.size
    val chapterTitle = currentRecord?.chapterTitle ?: "THE OPENING"
    val whiteAccuracy = currentRecord?.whiteAccuracy ?: 100.0
    val blackAccuracy = currentRecord?.blackAccuracy ?: 100.0
    val legalReplies = currentRecord?.legalRepliesAfter ?: emptyList()
    val activeWalkthroughReply = if (walkthroughIndex in legalReplies.indices) legalReplies[walkthroughIndex] else null

    fun playFeedbackForRecord(rec: ComicComputedPly) {
        when {
            rec.isCheckmate -> audioEngine.playVictorySting()
            rec.isInCheck -> {
                audioEngine.playCaptureHit()
                audioEngine.playCheckSting()
            }
            rec.isCapture -> audioEngine.playCaptureHit()
            else -> audioEngine.playWoodMove()
        }
        if (rec.callout != null && !rec.isCheckmate) {
            audioEngine.playBannerWhoosh()
        }
    }

    fun jumpToPly(target: Int, fromUser: Boolean = false) {
        val clamped = target.coerceIn(0, match.plies.size)
        if (fromUser) {
            activePuzzle = null
            puzzleHintShown = false
        }
        currentPly = clamped
        animNonce++
        walkthroughIndex = -1
        val rec = if (clamped > 0) match.plies.getOrNull(clamped - 1) else null
        if (rec != null) {
            playFeedbackForRecord(rec)
        }
        if (rec?.callout != null) {
            activeCallout = rec.callout
            calloutVisible = true
        } else {
            calloutVisible = false
        }
    }

    // Dynamic Background Music mood transitions synced to match phase
    LaunchedEffect(currentPly, activePuzzle, isVictory) {
        val nextMood = when {
            isVictory -> ComicMusicMood.FINALE_SWELL
            activePuzzle != null -> ComicMusicMood.PUZZLE_TENSION
            currentPly >= 19 -> ComicMusicMood.SACRIFICE_DRAMA // 10. Nxb5! onward
            else -> ComicMusicMood.OPENING_MIDGAME
        }
        audioEngine.setMood(nextMood)
    }

    // Auto-scroll move ticker to keep active move visible
    LaunchedEffect(currentPly) {
        if (currentPly > 0) {
            tickerListState.animateScrollToItem((currentPly - 1).coerceAtLeast(0))
        }
    }

    // Auto-hide comic callout banners cleanly after brief slam showcase
    LaunchedEffect(calloutVisible, currentPly) {
        if (calloutVisible && !isVictory) {
            delay(1350L)
            calloutVisible = false
        }
    }

    // Animated Legal-Reply Walkthrough sequencer with soft melodic chimes
    LaunchedEffect(currentPly, legalReplies) {
        if (legalReplies.isEmpty()) {
            walkthroughIndex = -1
            return@LaunchedEffect
        }
        delay(260L)
        for (i in legalReplies.indices) {
            walkthroughIndex = i
            audioEngine.playReplyChime(i)
            delay(620L)
        }
    }

    // Puzzle countdown loop with rhythmic high-pitched ticks on final 3..2..1 seconds
    LaunchedEffect(activePuzzle) {
        val puzzle = activePuzzle ?: return@LaunchedEffect
        puzzleRemainingSec = puzzle.countdownSeconds.toFloat()
        puzzleHintShown = false
        var lastTickSecond = -1
        while (puzzleRemainingSec > 0f && activePuzzle != null) {
            val secCeil = kotlin.math.ceil(puzzleRemainingSec.toDouble()).toInt()
            if (secCeil in 1..3 && secCeil != lastTickSecond) {
                lastTickSecond = secCeil
                audioEngine.playCountdownTick(highPitch = secCeil == 1)
            }
            delay(100L)
            puzzleRemainingSec -= 0.1f
        }
        if (activePuzzle != null) {
            activePuzzle = null
            puzzleShownOnce = true
            jumpToPly(currentPly + 1)
            isPlaying = true
        }
    }

    // Auto playback loop (extra breathing room on checks so legal-reply walkthrough plays cleanly)
    LaunchedEffect(isPlaying, currentPly, speedMs, activePuzzle) {
        if (!isPlaying || activePuzzle != null) return@LaunchedEffect
        if (currentPly >= match.plies.size) {
            isPlaying = false
            return@LaunchedEffect
        }
        val holdMs = when {
            currentPly == 0 -> 650L
            legalReplies.isNotEmpty() -> maxOf(speedMs.toLong(), 950L + legalReplies.size * 620L)
            else -> speedMs.toLong()
        }
        delay(holdMs)
        val nextPly = match.plies.getOrNull(currentPly)
        if (nextPly?.puzzleBeforeMove != null && !puzzleShownOnce) {
            isPlaying = false
            activePuzzle = nextPly.puzzleBeforeMove
        } else {
            jumpToPly(currentPly + 1)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. TOP HEADER: Dynamic phase title + mute toggle + brand badge + Arena switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AnimatedContent(
                    targetState = chapterTitle,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.9f)) togetherWith fadeOut(tween(140))
                    },
                    label = "chapter_title_anim",
                    modifier = Modifier.weight(1f)
                ) { title ->
                    val titleColor = if (isVictory || title.contains("MATE") || title.contains("SACRIFICE")) {
                        ComicColors.ElectricYellow
                    } else {
                        ComicColors.ElectricCyan
                    }
                    Box {
                        Text(
                            text = title,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            fontSize = 25.sp,
                            letterSpacing = 0.8.sp,
                            color = ComicColors.InkOutline,
                            modifier = Modifier.offset(x = 2.dp, y = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = title,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            fontSize = 25.sp,
                            letterSpacing = 0.8.sp,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ComicColors.ElectricYellow)
                            .border(2.dp, ComicColors.InkOutline, RoundedCornerShape(6.dp))
                            .clickable(onClick = onBackToSplash)
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                            .testTag("comic_brand_badge")
                    ) {
                        Text(
                            text = "CHESS REEL",
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            fontSize = 10.5.sp,
                            color = ComicColors.TextInk
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(ComicColors.PanelSurface)
                            .border(
                                1.5.dp,
                                if (!isMuted) ComicColors.ElectricYellow else ComicColors.SoftBorder,
                                RoundedCornerShape(7.dp)
                            )
                            .clickable(onClick = onToggleMute)
                            .testTag("comic_mute_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute audio" else "Mute audio",
                            tint = if (isMuted) ComicColors.TextMuted else ComicColors.ElectricYellow,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(ComicColors.PanelSurface)
                            .border(1.5.dp, ComicColors.SoftBorder, RoundedCornerShape(7.dp))
                            .clickable(onClick = onOpenArena)
                            .testTag("visualizer_open_arena"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SportsEsports,
                            contentDescription = "Open full Chess Bot Arena",
                            tint = ComicColors.ElectricCyan,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // 2. TOP PLAYER BAR (BLACK)
            ComicPlayerBar(
                name = match.blackName,
                sideLabel = "BLACK • DUKE & COUNT",
                pieceCode = PieceCode.B_KING,
                accuracyPct = blackAccuracy,
                accentColor = ComicColors.CoralRed,
                isActiveTurn = !isVictory && displayedPosition.sideToMove == PieceColor.BLACK
            )

            // 3. BOARD + VERTICAL EVAL BAR + EXTRA MICRO-ANIMATIONS
            ComicBoardWithEvalBar(
                position = displayedPosition,
                whiteBarFraction = whiteBarFraction,
                lastMoveFrom = currentRecord?.move?.from,
                lastMoveTo = currentRecord?.move?.to,
                isCapture = currentRecord?.isCapture == true,
                isKnightMove = currentRecord?.isKnightMove == true,
                isHeavyImpact = currentRecord?.isHeavyImpact == true,
                checkedKingSquare = currentRecord?.checkedKingSquare,
                isCheckmate = currentRecord?.isCheckmate == true,
                arrows = currentRecord?.arrows ?: emptyList(),
                walkthroughReply = activeWalkthroughReply,
                animationNonce = animNonce,
                evalLabel = currentRecord?.evalLabel ?: "0.00"
            )

            // 4. BOTTOM PLAYER BAR (WHITE)
            ComicPlayerBar(
                name = match.whiteName,
                sideLabel = "WHITE • OPERA MASTER",
                pieceCode = PieceCode.W_KING,
                accuracyPct = whiteAccuracy,
                accentColor = ComicColors.ElectricCyan,
                isActiveTurn = !isVictory && displayedPosition.sideToMove == PieceColor.WHITE
            )

            // 5. MOVE EVALUATION BAR  (or bright yellow VICTORY STATE banner!)
            if (isVictory) {
                ComicVictoryBanner(
                    resultText = match.finalResultText,
                    movesCount = match.totalMoves,
                    sequenceText = match.winningSequenceText
                )
            } else {
                ComicMoveEvalBar(record = currentRecord)
            }

            // 6. COMMENTARY, REPLY TREE (during forced checks), MOVE TICKER & SPARKLINE
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ComicColors.PanelSurface)
                    .border(2.dp, ComicColors.InkOutline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (legalReplies.isNotEmpty()) {
                    LegalReplyTreeBar(
                        replies = legalReplies,
                        activeIndex = walkthroughIndex,
                        onSelectReply = { idx ->
                            walkthroughIndex = idx
                            audioEngine.playReplyChime(idx)
                        }
                    )
                } else {
                    Text(
                        text = currentRecord?.commentary
                            ?: "Hit Play to replay Paul Morphy's immortal 1858 Opera Game!",
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        color = ComicColors.TextBright,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Horizontal scrolling move ticker
                LazyRow(
                    state = tickerListState,
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(match.plies) { idx, ply ->
                        val isActive = (idx + 1) == currentPly
                        val prefix = if (ply.moverColor == PieceColor.WHITE) "${ply.moveNumber}." else ""
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isActive) ComicColors.ElectricYellow else Color(0xFF100F28))
                                .border(
                                    width = if (isActive) 2.dp else 1.dp,
                                    color = if (isActive) ComicColors.InkOutline else ComicColors.SoftBorder,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    isPlaying = false
                                    jumpToPly(idx + 1, fromUser = true)
                                }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "$prefix${ply.san}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.5.sp,
                                color = if (isActive) ComicColors.TextInk else ComicColors.TextMuted
                            )
                        }
                    }
                }

                ComicEvalSparkline(
                    match = match,
                    currentPly = currentPly,
                    onJumpToPly = { p ->
                        isPlaying = false
                        jumpToPly(p, fromUser = true)
                    }
                )
            }

            // 7. PLAYBACK CONTROLS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ComicColors.PanelElevated)
                    .border(2.dp, ComicColors.InkOutline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(ComicColors.AppCanvas)
                        .border(1.5.dp, ComicColors.SoftBorder, RoundedCornerShape(7.dp))
                        .clickable {
                            speedMs = when (speedMs) {
                                1650 -> 1000
                                1000 -> 620
                                else -> 1650
                            }
                        }
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                        .testTag("comic_speed_toggle")
                ) {
                    Text(
                        text = when (speedMs) {
                            1000 -> "1.5×"
                            620 -> "2.5×"
                            else -> "1×"
                        },
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = ComicColors.ElectricCyan
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            isPlaying = false
                            puzzleShownOnce = false
                            activePuzzle = null
                            jumpToPly(0, fromUser = true)
                        },
                        modifier = Modifier.size(48.dp).testTag("comic_replay_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Replay,
                            contentDescription = "Replay from start",
                            tint = ComicColors.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            isPlaying = false
                            jumpToPly(currentPly - 1, fromUser = true)
                        },
                        modifier = Modifier.size(48.dp).testTag("comic_prev_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous move",
                            tint = ComicColors.TextBright,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ComicColors.ElectricYellow)
                            .border(2.5.dp, ComicColors.InkOutline, CircleShape)
                            .clickable {
                                if (currentPly >= match.plies.size) {
                                    puzzleShownOnce = false
                                    jumpToPly(0, fromUser = true)
                                    isPlaying = true
                                } else {
                                    activePuzzle = null
                                    isPlaying = !isPlaying
                                }
                            }
                            .testTag("comic_play_pause_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = ComicColors.TextInk,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            isPlaying = false
                            jumpToPly(currentPly + 1, fromUser = true)
                        },
                        modifier = Modifier.size(48.dp).testTag("comic_next_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next move",
                            tint = ComicColors.TextBright,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Text(
                    text = "${currentRecord?.moveNumber ?: 0}/${match.totalMoves}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    color = ComicColors.ElectricYellow,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }

        // Comic Callout Pop-up Slam Banner floating tilted over footer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 178.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            ComicCalloutBanner(
                callout = activeCallout,
                visible = calloutVisible && activePuzzle == null
            )
        }

        // Puzzle Pause State Overlay ("FIND MATE IN 2!")
        if (activePuzzle != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 86.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                ComicPuzzlePauseOverlay(
                    puzzle = activePuzzle!!,
                    remainingSeconds = puzzleRemainingSec,
                    showHint = puzzleHintShown,
                    onRevealHint = {
                        puzzleHintShown = true
                        audioEngine.playReplyChime(2)
                    },
                    onPlaySolution = {
                        activePuzzle = null
                        puzzleShownOnce = true
                        jumpToPly(currentPly + 1)
                        isPlaying = true
                    }
                )
            }
        }
    }
}

@Composable
private fun ComicPlayerBar(
    name: String,
    sideLabel: String,
    pieceCode: Int,
    accuracyPct: Double,
    accentColor: Color,
    isActiveTurn: Boolean
) {
    val animatedAcc by animateFloatAsState(
        targetValue = accuracyPct.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "accuracy_anim"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ComicColors.PanelSurface)
            .border(
                width = if (isActiveTurn) 2.2.dp else 1.5.dp,
                color = if (isActiveTurn) ComicColors.ElectricYellow else ComicColors.SoftBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.22f))
                    .border(1.5.dp, accentColor, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                ComicPieceIcon(pieceCode = pieceCode, size = 26.dp)
            }
            Column {
                Text(
                    text = name,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontSize = 16.sp,
                    color = ComicColors.TextBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = sideLabel,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 9.5.sp,
                    color = ComicColors.TextMuted
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF0C0B20))
                .border(1.5.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = "ACC",
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = ComicColors.TextMuted
            )
            Text(
                text = "${String.format("%.1f", animatedAcc)}%",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = accentColor
            )
        }
    }
}

@Composable
private fun ComicMoveEvalBar(record: ComicComputedPly?) {
    val quality = record?.quality ?: MoveQuality.GOOD
    val moveText = if (record != null) {
        if (record.moverColor == PieceColor.WHITE) {
            "${record.moveNumber}. ${record.san}"
        } else {
            "${record.moveNumber}... ${record.san}"
        }
    } else {
        "START"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(ComicColors.PanelElevated)
            .border(2.5.dp, ComicColors.InkOutline, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = moveText,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                fontSize = 25.sp,
                color = ComicColors.TextBright
            )
            if (record != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(quality.badgeColor)
                        .border(2.dp, ComicColors.InkOutline, RoundedCornerShape(7.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = quality.symbol,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = quality.textColor
                    )
                    Text(
                        text = quality.label.uppercase(),
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        fontSize = 13.sp,
                        color = quality.textColor
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF0C0B20))
                .border(1.5.dp, ComicColors.ElectricCyan, RoundedCornerShape(7.dp))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = record?.evalLabel ?: "0.00",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = ComicColors.ElectricCyan
            )
        }
    }
}

@Composable
private fun ComicVictoryBanner(
    resultText: String,
    movesCount: Int,
    sequenceText: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = 3.dp, y = 3.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(ComicColors.InkOutline)
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(11.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(ComicColors.ElectricYellow, Color(0xFFFFC928))
                    )
                )
                .border(3.dp, ComicColors.InkOutline, RoundedCornerShape(11.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = resultText,
                    fontFamily = BangersFontFamily,
                    fontSize = 23.sp,
                    letterSpacing = 1.4.sp,
                    color = ComicColors.TextInk
                )
                Text(
                    text = sequenceText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = ComicColors.TextInk.copy(alpha = 0.85f)
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(ComicColors.InkOutline)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$movesCount MOVES",
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontSize = 13.sp,
                    color = ComicColors.ElectricYellow
                )
            }
        }
    }
}
