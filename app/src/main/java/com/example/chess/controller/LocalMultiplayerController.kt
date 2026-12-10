package com.example.chess.controller

import com.example.chess.ai.MoveClassification
import com.example.chess.ai.OpeningBook
import com.example.chess.ai.OpeningInfo
import com.example.chess.ai.SearchTelemetry
import com.example.chess.audio.ChessSoundSynthesizer
import com.example.chess.audio.ChessSoundType
import com.example.chess.data.ArenaRepository
import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.chess.engine.PieceType
import com.example.viewmodel.MoveRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LocalMultiplayerUiState(
    val isSetupPhase: Boolean = true,
    val player1Name: String = "Player 1",
    val player2Name: String = "Player 2",
    val player1Color: PieceColor = PieceColor.WHITE,
    val autoFlipBoard: Boolean = true,
    val privacyScreenEnabled: Boolean = false,
    val undoEnabled: Boolean = true,
    val showLegalMoves: Boolean = true,
    val awaitingPrivacyReveal: Boolean = false,
    val pendingDrawOfferBy: PieceColor? = null,
    val position: ChessPosition = ChessRules.initialPosition(),
    val moveRecords: List<MoveRecord> = emptyList(),
    val reviewPly: Int? = null,
    val selectedSquare: Int? = null,
    val legalTargetsForSelected: Set<Int> = emptySet(),
    val pendingPromotion: PendingPromotion? = null,
    val outcome: GameOutcome = GameOutcome.Ongoing,
    val opening: OpeningInfo? = null,
    val manualFlip: Boolean = false,
    val animationNonce: Int = 0,
    val showEndModal: Boolean = false
) {
    val whitePlayerName: String
        get() = (if (player1Color == PieceColor.WHITE) player1Name else player2Name).ifBlank { "White" }

    val blackPlayerName: String
        get() = (if (player1Color == PieceColor.BLACK) player1Name else player2Name).ifBlank { "Black" }

    val activePlayerName: String
        get() = if (position.sideToMove == PieceColor.WHITE) whitePlayerName else blackPlayerName

    val isBoardFlipped: Boolean
        get() = if (autoFlipBoard) {
            position.sideToMove == PieceColor.BLACK
        } else {
            manualFlip
        }

    val activePly: Int get() = reviewPly ?: moveRecords.size
    val isInReviewMode: Boolean get() = reviewPly != null
    val displayedRecord: MoveRecord?
        get() = when {
            activePly <= 0 -> null
            activePly <= moveRecords.size -> moveRecords[activePly - 1]
            else -> moveRecords.lastOrNull()
        }
    val displayedPosition: ChessPosition get() = displayedRecord?.positionAfter ?: ChessRules.initialPosition()
    val hasActiveMatch: Boolean get() = !isSetupPhase && !outcome.isTerminal && moveRecords.isNotEmpty()

    val whiteCapturedPieces: List<Int>
        get() = moveRecords.filter { it.moverColor == PieceColor.WHITE && it.capturedPiece != PieceCode.EMPTY }
            .map { it.capturedPiece }

    val blackCapturedPieces: List<Int>
        get() = moveRecords.filter { it.moverColor == PieceColor.BLACK && it.capturedPiece != PieceCode.EMPTY }
            .map { it.capturedPiece }
}

/**
 * Dedicated controller for Mode 3: Friends Multiplayer (100% Offline Pass-and-Play).
 * Uses ONLY the shared ChessRules engine — NEVER invokes the AI bot engine and has NO chess clock.
 */
class LocalMultiplayerController(
    private val scope: CoroutineScope,
    private val repository: ArenaRepository?,
    private val soundSynth: ChessSoundSynthesizer?,
    private val isSoundEnabled: () -> Boolean,
    private val isClaimDrawsEnabled: () -> Boolean,
    private val onMessage: (String) -> Unit
) {
    private val moveMutex = Mutex()
    private val positionCounts = HashMap<Long, Int>()
    private val uciHistory = mutableListOf<String>()

    private val _state = MutableStateFlow(LocalMultiplayerUiState())
    val state: StateFlow<LocalMultiplayerUiState> = _state.asStateFlow()

    fun updateSetup(
        player1Name: String = _state.value.player1Name,
        player2Name: String = _state.value.player2Name,
        player1Color: PieceColor = _state.value.player1Color,
        autoFlipBoard: Boolean = _state.value.autoFlipBoard,
        privacyScreenEnabled: Boolean = _state.value.privacyScreenEnabled,
        undoEnabled: Boolean = _state.value.undoEnabled,
        showLegalMoves: Boolean = _state.value.showLegalMoves
    ) {
        _state.update {
            it.copy(
                player1Name = player1Name,
                player2Name = player2Name,
                player1Color = player1Color,
                autoFlipBoard = autoFlipBoard,
                privacyScreenEnabled = privacyScreenEnabled,
                undoEnabled = undoEnabled,
                showLegalMoves = showLegalMoves
            )
        }
    }

    fun openSetup() {
        _state.update { it.copy(isSetupPhase = true, showEndModal = false, awaitingPrivacyReveal = false) }
    }

    fun startLocalMatch(swapColors: Boolean = false) {
        val cur = _state.value
        val nextP1Color = if (swapColors) cur.player1Color.opposite() else cur.player1Color
        val initPos = ChessRules.initialPosition()
        positionCounts.clear()
        positionCounts[initPos.zobristKey] = 1
        uciHistory.clear()

        _state.update {
            it.copy(
                isSetupPhase = false,
                player1Color = nextP1Color,
                awaitingPrivacyReveal = false,
                pendingDrawOfferBy = null,
                position = initPos,
                moveRecords = emptyList(),
                reviewPly = null,
                selectedSquare = null,
                legalTargetsForSelected = emptySet(),
                pendingPromotion = null,
                outcome = GameOutcome.Ongoing,
                opening = null,
                manualFlip = false,
                animationNonce = it.animationNonce + 1,
                showEndModal = false
            )
        }
    }

    fun revealNextPlayerTurn() {
        _state.update { it.copy(awaitingPrivacyReveal = false) }
    }

    fun toggleAutoFlip(enabled: Boolean) {
        _state.update { it.copy(autoFlipBoard = enabled) }
    }

    fun togglePrivacyScreen(enabled: Boolean) {
        _state.update {
            it.copy(
                privacyScreenEnabled = enabled,
                awaitingPrivacyReveal = if (!enabled) false else it.awaitingPrivacyReveal
            )
        }
    }

    fun toggleManualFlip() {
        _state.update { it.copy(manualFlip = !it.manualFlip, autoFlipBoard = false) }
    }

    fun dismissEndModal() {
        _state.update { it.copy(showEndModal = false) }
    }

    fun onSquareTapped(sq: Int) {
        val cur = _state.value
        if (cur.isSetupPhase || cur.outcome.isTerminal || cur.isInReviewMode ||
            cur.awaitingPrivacyReveal || cur.pendingPromotion != null
        ) return

        val pos = cur.position
        val selected = cur.selectedSquare
        val tappedPiece = pos.board[sq]
        val tappedColor = PieceCode.colorOf(tappedPiece)

        if (selected != null) {
            if (sq == selected) {
                _state.update { it.copy(selectedSquare = null, legalTargetsForSelected = emptySet()) }
                return
            }
            if (sq in cur.legalTargetsForSelected) {
                attemptMove(selected, sq)
                return
            }
        }

        if (tappedColor == pos.sideToMove) {
            val targets = ChessRules.generateLegalMoves(pos)
                .filter { it.from == sq }
                .map { it.to }
                .toSet()
            _state.update { it.copy(selectedSquare = sq, legalTargetsForSelected = targets) }
        } else {
            _state.update { it.copy(selectedSquare = null, legalTargetsForSelected = emptySet()) }
        }
    }

    fun onDragMoveAttempt(from: Int, to: Int) {
        val cur = _state.value
        if (cur.isSetupPhase || cur.outcome.isTerminal || cur.isInReviewMode ||
            cur.awaitingPrivacyReveal || cur.pendingPromotion != null
        ) return
        attemptMove(from, to)
    }

    private fun attemptMove(from: Int, to: Int) {
        val cur = _state.value
        val matching = ChessRules.generateLegalMoves(cur.position)
            .filter { it.from == from && it.to == to }

        if (matching.isEmpty()) {
            _state.update { it.copy(selectedSquare = null, legalTargetsForSelected = emptySet()) }
            return
        }

        if (matching.any { it.isPromotion }) {
            _state.update {
                it.copy(
                    pendingPromotion = PendingPromotion(from, to, cur.position.sideToMove),
                    selectedSquare = null,
                    legalTargetsForSelected = emptySet()
                )
            }
            return
        }

        commitHumanMove(matching.first())
    }

    fun confirmPromotion(pieceType: PieceType) {
        val cur = _state.value
        val pending = cur.pendingPromotion ?: return
        val move = ChessRules.generateLegalMoves(cur.position)
            .firstOrNull { it.from == pending.from && it.to == pending.to && it.promotion == pieceType.code }
            ?: return
        _state.update { it.copy(pendingPromotion = null) }
        commitHumanMove(move)
    }

    fun cancelPromotion() {
        _state.update { it.copy(pendingPromotion = null) }
    }

    private fun commitHumanMove(move: ChessMove) {
        scope.launch {
            moveMutex.withLock {
                val cur = _state.value
                if (cur.isSetupPhase || cur.outcome.isTerminal || cur.awaitingPrivacyReveal) return@withLock
                val posBefore = cur.position
                val legal = ChessRules.generateLegalMoves(posBefore)
                if (move !in legal) return@withLock

                val san = ChessRules.toSan(posBefore, move, legal)
                val uci = move.toUci()
                val posAfter = ChessRules.makeMove(posBefore, move)

                uciHistory.add(uci)
                positionCounts[posAfter.zobristKey] = (positionCounts[posAfter.zobristKey] ?: 0) + 1

                val outcome = ChessRules.evaluateOutcome(
                    pos = posAfter,
                    positionCounts = positionCounts,
                    claimThreefoldAndFifty = isClaimDrawsEnabled()
                )
                val opening = OpeningBook.lookupOpening(uciHistory)
                val ply = cur.moveRecords.size + 1
                val moverName = if (posBefore.sideToMove == PieceColor.WHITE) cur.whitePlayerName else cur.blackPlayerName

                val record = MoveRecord(
                    ply = ply,
                    moveNumber = (ply + 1) / 2,
                    moverColor = posBefore.sideToMove,
                    move = move,
                    san = san,
                    uci = uci,
                    fenAfter = ChessRules.toFen(posAfter),
                    positionAfter = posAfter,
                    evalBeforeWhiteCp = 0,
                    evalAfterWhiteCp = 0,
                    mateInMovesWhite = null,
                    centipawnLoss = 0,
                    classification = if (opening?.isCurrentMoveBook == true) MoveClassification.BOOK else MoveClassification.GOOD,
                    commentary = "$moverName played $san",
                    pvLines = emptyList(),
                    arrows = emptyList(),
                    openingInfo = opening,
                    telemetry = SearchTelemetry(0, 0, 0, 0),
                    capturedPiece = move.capturedPiece
                )

                val soundType = when {
                    outcome.isTerminal -> ChessSoundType.GAME_END
                    ChessRules.isInCheck(posAfter) -> ChessSoundType.CHECK
                    move.isPromotion -> ChessSoundType.PROMOTION
                    move.isCastle -> ChessSoundType.CASTLE
                    move.isCapture -> ChessSoundType.CAPTURE
                    else -> ChessSoundType.MOVE
                }
                soundSynth?.play(soundType, isSoundEnabled())

                val showPrivacy = cur.privacyScreenEnabled && !outcome.isTerminal

                _state.update {
                    it.copy(
                        position = posAfter,
                        moveRecords = it.moveRecords + record,
                        selectedSquare = null,
                        legalTargetsForSelected = emptySet(),
                        pendingPromotion = null,
                        pendingDrawOfferBy = null,
                        outcome = outcome,
                        opening = opening ?: it.opening,
                        awaitingPrivacyReveal = showPrivacy,
                        animationNonce = it.animationNonce + 1,
                        showEndModal = outcome.isTerminal
                    )
                }

                if (outcome.isTerminal) {
                    persistLocalMatch(outcome)
                }
            }
        }
    }

    fun undoMove() {
        val cur = _state.value
        if (!cur.undoEnabled) {
            onMessage("Undo is disabled for this local match.")
            return
        }
        if (cur.moveRecords.isEmpty() || cur.isSetupPhase) return
        val remaining = cur.moveRecords.dropLast(1)
        positionCounts.clear()
        val initPos = ChessRules.initialPosition()
        positionCounts[initPos.zobristKey] = 1
        uciHistory.clear()
        for (r in remaining) {
            uciHistory.add(r.uci)
            positionCounts[r.positionAfter.zobristKey] = (positionCounts[r.positionAfter.zobristKey] ?: 0) + 1
        }
        val latest = remaining.lastOrNull()
        _state.update {
            it.copy(
                position = latest?.positionAfter ?: initPos,
                moveRecords = remaining,
                reviewPly = null,
                selectedSquare = null,
                legalTargetsForSelected = emptySet(),
                pendingPromotion = null,
                pendingDrawOfferBy = null,
                awaitingPrivacyReveal = false,
                outcome = GameOutcome.Ongoing,
                opening = latest?.openingInfo,
                animationNonce = it.animationNonce + 1,
                showEndModal = false
            )
        }
        onMessage("Last move undone")
    }

    fun resignActivePlayer() {
        val cur = _state.value
        if (cur.isSetupPhase || cur.outcome.isTerminal || cur.awaitingPrivacyReveal) return
        val outcome = if (cur.position.sideToMove == PieceColor.WHITE) {
            GameOutcome.BlackWinsResignation
        } else {
            GameOutcome.WhiteWinsResignation
        }
        soundSynth?.play(ChessSoundType.GAME_END, isSoundEnabled())
        _state.update {
            it.copy(
                outcome = outcome,
                selectedSquare = null,
                legalTargetsForSelected = emptySet(),
                pendingDrawOfferBy = null,
                showEndModal = true
            )
        }
        persistLocalMatch(outcome)
    }

    fun requestDrawOffer() {
        val cur = _state.value
        if (cur.isSetupPhase || cur.outcome.isTerminal || cur.awaitingPrivacyReveal) return
        _state.update { it.copy(pendingDrawOfferBy = cur.position.sideToMove) }
    }

    fun respondToDrawOffer(accept: Boolean) {
        val cur = _state.value
        if (cur.pendingDrawOfferBy == null) return
        if (accept) {
            soundSynth?.play(ChessSoundType.GAME_END, isSoundEnabled())
            _state.update {
                it.copy(
                    outcome = GameOutcome.DrawByAgreement,
                    pendingDrawOfferBy = null,
                    selectedSquare = null,
                    legalTargetsForSelected = emptySet(),
                    showEndModal = true
                )
            }
            persistLocalMatch(GameOutcome.DrawByAgreement)
        } else {
            _state.update { it.copy(pendingDrawOfferBy = null) }
            onMessage("Draw offer declined — play continues.")
        }
    }

    fun jumpToReviewPly(ply: Int) {
        val maxPly = _state.value.moveRecords.size
        val clamped = ply.coerceIn(0, maxPly)
        _state.update {
            it.copy(
                reviewPly = if (clamped == maxPly) null else clamped,
                selectedSquare = null,
                legalTargetsForSelected = emptySet()
            )
        }
    }

    fun stepReviewPrev() = jumpToReviewPly((_state.value.activePly - 1).coerceAtLeast(0))
    fun stepReviewNext() = jumpToReviewPly((_state.value.activePly + 1).coerceAtMost(_state.value.moveRecords.size))
    fun returnToLive() = _state.update { it.copy(reviewPly = null) }

    fun buildPgn(): String {
        val s = _state.value
        return ChessRules.exportPgn(
            whiteName = s.whitePlayerName,
            blackName = s.blackPlayerName,
            whiteElo = "Local",
            blackElo = "Local",
            movesSan = s.moveRecords.map { it.san },
            outcome = s.outcome,
            eventName = "Chess Bot Arena — Friends Local Match",
            ecoCode = s.opening?.eco,
            openingName = s.opening?.name
        )
    }

    fun currentFen(): String = ChessRules.toFen(_state.value.displayedPosition)

    private fun persistLocalMatch(outcome: GameOutcome) {
        val s = _state.value
        val pgn = buildPgn()
        val repo = repository ?: return
        scope.launch(Dispatchers.IO) {
            repo.recordCustomModeMatch(
                gameMode = "FRIENDS_LOCAL",
                whiteName = s.whitePlayerName,
                blackName = s.blackPlayerName,
                whiteBotId = "FRIEND_WHITE",
                blackBotId = "FRIEND_BLACK",
                outcome = outcome,
                totalMoves = s.moveRecords.size,
                durationMs = 0L, // No chess clock / untimed local play
                whiteAccuracy = 0.0,
                blackAccuracy = 0.0,
                whiteAcpl = 0.0,
                blackAcpl = 0.0,
                ecoCode = s.opening?.eco,
                openingName = s.opening?.name,
                pgn = pgn,
                movesUci = s.moveRecords.map { it.uci }
            )
        }
    }
}
