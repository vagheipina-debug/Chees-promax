package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.chess.controller.LocalMultiplayerUiState
import com.example.chess.data.ArenaSettings
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.chess.engine.PieceType
import com.example.ui.board.PromotionPickerDialog
import com.example.ui.board.SharedChessboard
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.ComicSectionHeader
import com.example.ui.theme.comicPanel
import com.example.ui.visualizer.ComicArenaBackdrop

@Composable
fun FriendsMultiplayerScreen(
    state: LocalMultiplayerUiState,
    arenaSettings: ArenaSettings,
    onUpdateSetup: (
        p1Name: String,
        p2Name: String,
        p1Color: PieceColor,
        autoFlip: Boolean,
        privacy: Boolean,
        undo: Boolean,
        legal: Boolean
    ) -> Unit,
    onStartLocalMatch: (swapColors: Boolean) -> Unit,
    onOpenSetup: () -> Unit,
    onRevealTurn: () -> Unit,
    onSquareTapped: (Int) -> Unit,
    onDragMove: (Int, Int) -> Unit,
    onConfirmPromotion: (PieceType) -> Unit,
    onCancelPromotion: () -> Unit,
    onUndo: () -> Unit,
    onToggleAutoFlip: (Boolean) -> Unit,
    onTogglePrivacy: (Boolean) -> Unit,
    onManualFlip: () -> Unit,
    onResignActive: () -> Unit,
    onRequestDrawOffer: () -> Unit,
    onRespondDrawOffer: (Boolean) -> Unit,
    onDismissEndModal: () -> Unit,
    onJumpReviewPly: (Int) -> Unit,
    onReviewPrev: () -> Unit,
    onReviewNext: () -> Unit,
    onReturnLive: () -> Unit,
    onCopyPgn: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.isSetupPhase) {
        FriendsSetupView(
            state = state,
            onUpdateSetup = onUpdateSetup,
            onStartLocalMatch = { onStartLocalMatch(false) },
            modifier = modifier
        )
        return
    }

    // Pass-and-Play Privacy Transition Screen: completely hides board & previous move details!
    if (state.awaitingPrivacyReveal) {
        PrivacyTransitionOverlay(
            nextPlayerName = state.activePlayerName,
            nextColor = state.position.sideToMove,
            onContinue = onRevealTurn,
            modifier = modifier
        )
        return
    }

    var showResignConfirm by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 760.dp

        if (isExpanded) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1.08f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FriendsBoardSection(
                        state = state,
                        arenaSettings = arenaSettings,
                        onSquareTapped = onSquareTapped,
                        onDragMove = onDragMove
                    )
                }
                Column(
                    modifier = Modifier.weight(0.92f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FriendsSideControls(
                        state = state,
                        onUndo = onUndo,
                        onManualFlip = onManualFlip,
                        onToggleAutoFlip = onToggleAutoFlip,
                        onTogglePrivacy = onTogglePrivacy,
                        onRestart = { onStartLocalMatch(false) },
                        onResignRequest = { showResignConfirm = true },
                        onOfferDraw = onRequestDrawOffer,
                        onCopyPgn = onCopyPgn,
                        onOpenSetup = onOpenSetup,
                        onJumpReviewPly = onJumpReviewPly,
                        onReviewPrev = onReviewPrev,
                        onReviewNext = onReviewNext,
                        onReturnLive = onReturnLive
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FriendsBoardSection(
                    state = state,
                    arenaSettings = arenaSettings,
                    onSquareTapped = onSquareTapped,
                    onDragMove = onDragMove
                )
                FriendsSideControls(
                    state = state,
                    onUndo = onUndo,
                    onManualFlip = onManualFlip,
                    onToggleAutoFlip = onToggleAutoFlip,
                    onTogglePrivacy = onTogglePrivacy,
                    onRestart = { onStartLocalMatch(false) },
                    onResignRequest = { showResignConfirm = true },
                    onOfferDraw = onRequestDrawOffer,
                    onCopyPgn = onCopyPgn,
                    onOpenSetup = onOpenSetup,
                    onJumpReviewPly = onJumpReviewPly,
                    onReviewPrev = onReviewPrev,
                    onReviewNext = onReviewNext,
                    onReturnLive = onReturnLive
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    val promo = state.pendingPromotion
    if (promo != null) {
        PromotionPickerDialog(
            color = promo.color,
            onSelectPiece = onConfirmPromotion,
            onDismiss = onCancelPromotion
        )
    }

    // Mutual Draw Offer Confirmation Dialog
    val offerBy = state.pendingDrawOfferBy
    if (offerBy != null) {
        val proposer = if (offerBy == PieceColor.WHITE) state.whitePlayerName else state.blackPlayerName
        val responder = if (offerBy == PieceColor.WHITE) state.blackPlayerName else state.whitePlayerName
        AlertDialog(
            onDismissRequest = { onRespondDrawOffer(false) },
            containerColor = ArenaColors.SurfaceDark,
            title = { Text("Draw Offered", color = ArenaColors.TextPrimary) },
            text = {
                Text(
                    "$proposer offers a draw. $responder, do you accept?",
                    color = ArenaColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { onRespondDrawOffer(true) }) {
                    Text("ACCEPT DRAW", color = ArenaColors.ElectricGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { onRespondDrawOffer(false) }) {
                    Text("DECLINE", color = ArenaColors.TextSecondary)
                }
            }
        )
    }

    if (showResignConfirm) {
        AlertDialog(
            onDismissRequest = { showResignConfirm = false },
            containerColor = ArenaColors.SurfaceDark,
            title = { Text("Resign Match?", color = ArenaColors.TextPrimary) },
            text = {
                Text(
                    "${state.activePlayerName} (${state.position.sideToMove.name}) will resign the match.",
                    color = ArenaColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResignConfirm = false
                    onResignActive()
                }) { Text("RESIGN", color = ArenaColors.DangerRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResignConfirm = false }) { Text("CANCEL", color = ArenaColors.TextSecondary) }
            }
        )
    }

    if (state.showEndModal && state.outcome.isTerminal) {
        val winnerText = when (state.outcome.winner) {
            PieceColor.WHITE -> "${state.whitePlayerName} (White) Wins!"
            PieceColor.BLACK -> "${state.blackPlayerName} (Black) Wins!"
            null -> "Draw — ${state.outcome.detail}"
        }
        Dialog(onDismissRequest = onDismissEndModal) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .comicPanel(
                        background = ArenaColors.SurfaceDark,
                        borderColor = ArenaColors.InkOutline,
                        cornerRadius = 18.dp,
                        borderWidth = 3.dp,
                        shadowOffset = 5.dp
                    )
                    .padding(16.dp)
                    .testTag("friends_end_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = ArenaColors.ElectricGreen, modifier = Modifier.size(28.dp))
                    Column {
                        Text(winnerText, style = MaterialTheme.typography.titleLarge, color = ArenaColors.ElectricGreen)
                        Text("${state.outcome.detail} • ${state.moveRecords.size} ply • ${state.outcome.pgnResult}", style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onStartLocalMatch(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) { Text("REMATCH (SWAP)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { onStartLocalMatch(false) },
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) { Text("REMATCH", style = MaterialTheme.typography.labelSmall) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onDismissEndModal()
                            onJumpReviewPly(0)
                        },
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) { Text("REVIEW GAME", style = MaterialTheme.typography.labelSmall) }
                    OutlinedButton(
                        onClick = onCopyPgn,
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) { Text("COPY PGN", style = MaterialTheme.typography.labelSmall) }
                }
                TextButton(onClick = onOpenSetup, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Change Players / Setup", color = ArenaColors.TacticalCyan)
                }
            }
        }
    }
}

@Composable
private fun FriendsSetupView(
    state: LocalMultiplayerUiState,
    onUpdateSetup: (String, String, PieceColor, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onStartLocalMatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Groups, contentDescription = null, tint = ArenaColors.TacticalBlue, modifier = Modifier.size(26.dp))
            Column {
                Text("FRIENDS MULTIPLAYER", style = MaterialTheme.typography.titleLarge, color = ArenaColors.TextPrimary)
                Text("Local Offline Pass-and-Play • No Chess Clock • Unlimited Time", style = MaterialTheme.typography.bodySmall, color = ArenaColors.TacticalCyan)
            }
        }

        // Player Names & Color Selection
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .comicPanel(
                    background = ArenaColors.SurfaceDark,
                    borderColor = ArenaColors.InkOutline,
                    cornerRadius = 14.dp,
                    borderWidth = 2.5.dp,
                    shadowOffset = 3.5.dp
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ComicSectionHeader(title = "PLAYERS", accent = ArenaColors.TacticalCyan)

            OutlinedTextField(
                value = state.player1Name,
                onValueChange = {
                    onUpdateSetup(it, state.player2Name, state.player1Color, state.autoFlipBoard, state.privacyScreenEnabled, state.undoEnabled, state.showLegalMoves)
                },
                label = { Text("Player 1 Name (${state.player1Color.name})") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ArenaColors.ElectricGreen,
                    unfocusedBorderColor = ArenaColors.BorderHairline,
                    focusedTextColor = ArenaColors.TextPrimary,
                    unfocusedTextColor = ArenaColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("friends_p1_name_input")
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(PieceColor.WHITE, PieceColor.BLACK).forEach { color ->
                    val selected = state.player1Color == color
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) ArenaColors.ElectricGreen.copy(alpha = 0.2f) else ArenaColors.BgDeepNavy)
                            .border(1.dp, if (selected) ArenaColors.ElectricGreen else ArenaColors.BorderHairline, RoundedCornerShape(9.dp))
                            .clickable {
                                onUpdateSetup(state.player1Name, state.player2Name, color, state.autoFlipBoard, state.privacyScreenEnabled, state.undoEnabled, state.showLegalMoves)
                            }
                            .testTag("friends_p1_color_${color.name.lowercase()}")
                    ) {
                        Text(
                            "P1 Plays ${color.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) ArenaColors.ElectricGreen else ArenaColors.TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.player2Name,
                onValueChange = {
                    onUpdateSetup(state.player1Name, it, state.player1Color, state.autoFlipBoard, state.privacyScreenEnabled, state.undoEnabled, state.showLegalMoves)
                },
                label = { Text("Player 2 Name (${state.player1Color.opposite().name})") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ArenaColors.TacticalCyan,
                    unfocusedBorderColor = ArenaColors.BorderHairline,
                    focusedTextColor = ArenaColors.TextPrimary,
                    unfocusedTextColor = ArenaColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("friends_p2_name_input")
            )
        }

        // Local Match Options
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .comicPanel(
                    background = ArenaColors.SurfaceDark,
                    borderColor = ArenaColors.InkOutline,
                    cornerRadius = 14.dp,
                    borderWidth = 2.5.dp,
                    shadowOffset = 3.5.dp
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ComicSectionHeader(title = "PASS-AND-PLAY OPTIONS", accent = ArenaColors.TacticalCyan)
            FriendsOptionToggle(
                title = "Pass-and-Play Privacy Screen",
                subtitle = "Hide the board and last move between turns until the next player taps Continue",
                checked = state.privacyScreenEnabled
            ) { v ->
                onUpdateSetup(state.player1Name, state.player2Name, state.player1Color, state.autoFlipBoard, v, state.undoEnabled, state.showLegalMoves)
            }
            FriendsOptionToggle(
                title = "Auto-Flip Board Each Turn",
                subtitle = "Automatically orient board to the active player",
                checked = state.autoFlipBoard
            ) { v ->
                onUpdateSetup(state.player1Name, state.player2Name, state.player1Color, v, state.privacyScreenEnabled, state.undoEnabled, state.showLegalMoves)
            }
            FriendsOptionToggle(
                title = "Allow Undo Move",
                subtitle = "Let players take back their last move",
                checked = state.undoEnabled
            ) { v ->
                onUpdateSetup(state.player1Name, state.player2Name, state.player1Color, state.autoFlipBoard, state.privacyScreenEnabled, v, state.showLegalMoves)
            }
            FriendsOptionToggle(
                title = "Show Legal Move Highlights",
                subtitle = "Display valid target squares when a piece is selected",
                checked = state.showLegalMoves
            ) { v ->
                onUpdateSetup(state.player1Name, state.player2Name, state.player1Color, state.autoFlipBoard, state.privacyScreenEnabled, state.undoEnabled, v)
            }
        }

        Button(
            onClick = onStartLocalMatch,
            colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("friends_start_match_button")
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("START LOCAL MATCH", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun FriendsOptionToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextPrimary, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextMuted, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = ArenaColors.TextOnAccent, checkedTrackColor = ArenaColors.ElectricGreen)
        )
    }
}

/**
 * Pass-and-Play Privacy Screen: completely shields the chessboard and last move details
 * so the handing-off player's move and position remain hidden until the next player taps Continue.
 */
@Composable
private fun PrivacyTransitionOverlay(
    nextPlayerName: String,
    nextColor: PieceColor,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    ComicArenaBackdrop(
        modifier = modifier
            .fillMaxSize()
            .testTag("friends_privacy_screen")
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .comicPanel(
                        background = ArenaColors.SurfaceDark,
                        borderColor = ArenaColors.InkOutline,
                        cornerRadius = 20.dp,
                        borderWidth = 3.dp,
                        shadowOffset = 5.dp
                    )
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(ArenaColors.TacticalCyan.copy(alpha = 0.2f))
                        .border(2.5.dp, ArenaColors.InkOutline, CircleShape)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = "Privacy Screen", tint = ArenaColors.TacticalCyan, modifier = Modifier.size(32.dp))
                }

                Text("PASS DEVICE", style = MaterialTheme.typography.labelMedium, color = ArenaColors.TacticalCyan, fontWeight = FontWeight.Bold)
                Text(
                    text = "$nextPlayerName's Turn",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ArenaColors.TextPrimary,
                    textAlign = TextAlign.Center
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ArenaColors.BgDeepNavy)
                        .border(1.5.dp, ArenaColors.InkOutline, RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (nextColor == PieceColor.WHITE) Color(0xFFF2FBFF) else Color(0xFF242D4C))
                            .border(1.5.dp, ArenaColors.InkOutline, CircleShape)
                    )
                    Text(
                        text = if (nextColor == PieceColor.WHITE) "WHITE TO MOVE" else "BLACK TO MOVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "Board and previous move details are hidden for privacy. Tap Continue when ready.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextSecondary,
                    textAlign = TextAlign.Center
                )

                Button(
                    onClick = onContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("friends_privacy_continue_button")
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("CONTINUE — REVEAL BOARD", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FriendsBoardSection(
    state: LocalMultiplayerUiState,
    arenaSettings: ArenaSettings,
    onSquareTapped: (Int) -> Unit,
    onDragMove: (Int, Int) -> Unit
) {
    val flipped = state.isBoardFlipped
    val topColor = if (flipped) PieceColor.WHITE else PieceColor.BLACK
    val bottomColor = if (flipped) PieceColor.BLACK else PieceColor.WHITE
    val matWhite = ChessRules.materialBalanceWhiteCp(state.displayedPosition)

    FriendPlayerStrip(
        name = if (topColor == PieceColor.WHITE) state.whitePlayerName else state.blackPlayerName,
        color = topColor,
        capturedPieces = if (topColor == PieceColor.WHITE) state.whiteCapturedPieces else state.blackCapturedPieces,
        matAdvCp = if (topColor == PieceColor.WHITE) matWhite else -matWhite,
        isActiveTurn = !state.outcome.isTerminal && state.displayedPosition.sideToMove == topColor
    )

    val scale = arenaSettings.boardSizeScale.coerceIn(0.82f, 1.0f)
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        SharedChessboard(
            position = state.displayedPosition,
            lastMoveFrom = state.displayedRecord?.move?.from,
            lastMoveTo = state.displayedRecord?.move?.to,
            lastMoveClassification = null,
            arrows = emptyList(),
            boardTheme = arenaSettings.boardTheme,
            flipped = flipped,
            showCoordinates = arenaSettings.showCoordinates,
            showTacticalArrows = false,
            animationsEnabled = arenaSettings.animationsEnabled,
            animationNonce = state.animationNonce,
            interactive = !state.outcome.isTerminal && !state.isInReviewMode,
            allowedMoveColor = state.position.sideToMove,
            selectedSquare = state.selectedSquare,
            legalTargetsForSelected = state.legalTargetsForSelected,
            showLegalMoveDots = state.showLegalMoves,
            onSquareTapped = onSquareTapped,
            onDragMoveAttempt = onDragMove,
            modifier = Modifier.fillMaxWidth(scale).aspectRatio(1f)
        )
    }

    FriendPlayerStrip(
        name = if (bottomColor == PieceColor.WHITE) state.whitePlayerName else state.blackPlayerName,
        color = bottomColor,
        capturedPieces = if (bottomColor == PieceColor.WHITE) state.whiteCapturedPieces else state.blackCapturedPieces,
        matAdvCp = if (bottomColor == PieceColor.WHITE) matWhite else -matWhite,
        isActiveTurn = !state.outcome.isTerminal && state.displayedPosition.sideToMove == bottomColor
    )
}

@Composable
private fun FriendPlayerStrip(
    name: String,
    color: PieceColor,
    capturedPieces: List<Int>,
    matAdvCp: Int,
    isActiveTurn: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = if (isActiveTurn) ArenaColors.SurfaceElevated else ArenaColors.SurfaceDark,
                borderColor = if (isActiveTurn) ArenaColors.ElectricGreen else ArenaColors.InkOutline,
                cornerRadius = 12.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (color == PieceColor.WHITE) Color(0xFFF2FBFF) else Color(0xFF242D4C))
                    .border(1.5.dp, ArenaColors.InkOutline, CircleShape)
            )
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, style = MaterialTheme.typography.titleSmall, color = ArenaColors.TextPrimary)
                    Text(color.name, style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
                }
                if (capturedPieces.isNotEmpty() || matAdvCp >= 100) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val glyphs = capturedPieces.takeLast(8).joinToString("") { p ->
                            val t = PieceCode.typeOf(p)
                            if (t == null) "" else if (p > 0) t.unicodeWhite else t.unicodeBlack
                        }
                        if (glyphs.isNotEmpty()) Text(glyphs, fontSize = 11.sp, color = ArenaColors.TextSecondary)
                        if (matAdvCp >= 100) Text("+${matAdvCp / 100}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (isActiveTurn) ArenaColors.ElectricGreen.copy(alpha = 0.2f) else ArenaColors.BgDeepNavy)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Text(
                text = if (isActiveTurn) "TO MOVE" else "WAITING",
                style = MaterialTheme.typography.labelSmall,
                color = if (isActiveTurn) ArenaColors.ElectricGreen else ArenaColors.TextMuted,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun FriendsSideControls(
    state: LocalMultiplayerUiState,
    onUndo: () -> Unit,
    onManualFlip: () -> Unit,
    onToggleAutoFlip: (Boolean) -> Unit,
    onTogglePrivacy: (Boolean) -> Unit,
    onRestart: () -> Unit,
    onResignRequest: () -> Unit,
    onOfferDraw: () -> Unit,
    onCopyPgn: () -> Unit,
    onOpenSetup: () -> Unit,
    onJumpReviewPly: (Int) -> Unit,
    onReviewPrev: () -> Unit,
    onReviewNext: () -> Unit,
    onReturnLive: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 14.dp,
                borderWidth = 2.5.dp,
                shadowOffset = 3.5.dp
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "UNLIMITED TIME • NO CLOCK",
                style = MaterialTheme.typography.labelSmall,
                color = ArenaColors.TacticalCyan,
                fontWeight = FontWeight.Bold
            )
            state.opening?.let {
                Text("${it.eco} • ${it.name}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.GoldAccent)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.undoEnabled) {
                OutlinedButton(
                    onClick = onUndo,
                    enabled = state.moveRecords.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(46.dp).testTag("friends_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("UNDO", style = MaterialTheme.typography.labelSmall)
                }
            }
            OutlinedButton(
                onClick = onOfferDraw,
                enabled = !state.outcome.isTerminal,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(46.dp).testTag("friends_offer_draw_button")
            ) {
                Icon(Icons.Filled.Handshake, contentDescription = "Offer Draw", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("DRAW", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onResignRequest,
                enabled = !state.outcome.isTerminal,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(46.dp).testTag("friends_resign_button")
            ) {
                Icon(Icons.Filled.Flag, contentDescription = "Resign", tint = ArenaColors.DangerRed, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("RESIGN", style = MaterialTheme.typography.labelSmall, color = ArenaColors.DangerRed)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactChipButton(Icons.Filled.SwapVert, "Flip", "friends_flip_button", onManualFlip)
            CompactChipButton(
                Icons.Filled.SwapVert,
                if (state.autoFlipBoard) "Auto-Flip: ON" else "Auto-Flip: OFF",
                "friends_autoflip_chip",
                { onToggleAutoFlip(!state.autoFlipBoard) },
                tint = if (state.autoFlipBoard) ArenaColors.ElectricGreen else ArenaColors.TextMuted
            )
            CompactChipButton(
                Icons.Filled.Shield,
                if (state.privacyScreenEnabled) "Privacy: ON" else "Privacy: OFF",
                "friends_privacy_chip",
                { onTogglePrivacy(!state.privacyScreenEnabled) },
                tint = if (state.privacyScreenEnabled) ArenaColors.ElectricGreen else ArenaColors.TextMuted
            )
            CompactChipButton(Icons.Filled.Refresh, "Restart", "friends_restart_button", onRestart)
            CompactChipButton(Icons.Filled.ContentCopy, "PGN", "friends_pgn_button", onCopyPgn)
            CompactChipButton(Icons.Filled.Groups, "Setup", "friends_setup_button", onOpenSetup)
        }
    }

    CompactMoveReviewCard(
        moves = state.moveRecords,
        activePly = state.activePly,
        isReviewMode = state.isInReviewMode,
        showClassification = false,
        onJumpPly = onJumpReviewPly,
        onPrev = onReviewPrev,
        onNext = onReviewNext,
        onReturnLive = onReturnLive
    )
}
