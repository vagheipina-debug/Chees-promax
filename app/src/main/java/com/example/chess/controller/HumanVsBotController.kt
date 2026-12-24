package com.example.chess.controller

import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow
import com.example.chess.ai.BotCatalog
import com.example.chess.ai.BotId
import com.example.chess.ai.BotProfile
import com.example.chess.ai.ChessSearchEngine
import com.example.chess.ai.MoveAnalyzer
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
import com.example.viewmodel.SideMatchStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.random.Random

enum class DifficultyPreset(
    val label: String,
    val subtitle: String,
    val botId: BotId,
    val thinkingBudgetMs: Long
) {
    BEGINNER("Beginner", "Rookie Bot • ~800 Est.", BotId.ROOKIE, 110L),
    EASY("Easy", "Tactician • ~1300 Est.", BotId.TACTICIAN, 200L),
    MEDIUM("Medium", "Positional Fortress • ~1500 Est.", BotId.FORTRESS, 280L),
    HARD("Hard", "Speed Demon • ~1700 Est.", BotId.SPEED_DEMON, 360L),
    EXPERT("Expert", "Grandmaster Engine • ~2000+ Target", BotId.GRANDMASTER, 520L),
    DIPANSHU("Dipanshu", "The Dipanshu • 3000+ Elo", BotId.THE_DIPANSHU, 850L);

    companion object {
        fun forBot(botId: BotId): DifficultyPreset =
            entries.firstOrNull { it.botId == botId } ?: MEDIUM
    }
}

enum class ColorPreference(val label: String) {
    WHITE("White"),
    BLACK("Black"),
    RANDOM("Random")
}

data class LearningAssistanceSettings(
    val showLegalMoves: Boolean = true,
    val showEngineEval: Boolean = true,
    val showBestMoveHint: Boolean = true,
    val showMoveClassification: Boolean = true,
    val showCoachCommentary: Boolean = true
)

data class PendingPromotion(
    val from: Int,
    val to: Int,
    val color: PieceColor
)

data class HumanVsBotUiState(
    val isSetupPhase: Boolean = true,
    val selectedBot: BotProfile = BotCatalog.FORTRESS,
    val selectedDifficulty: DifficultyPreset = DifficultyPreset.MEDIUM,
    val colorPreference: ColorPreference = ColorPreference.WHITE,
    val humanColor: PieceColor = PieceColor.WHITE,
    val assistance: LearningAssistanceSettings = LearningAssistanceSettings(),
    val position: ChessPosition = ChessRules.initialPosition(),
    val moveRecords: List<MoveRecord> = emptyList(),
    val reviewPly: Int? = null,
    val selectedSquare: Int? = null,
    val legalTargetsForSelected: Set<Int> = emptySet(),
    val pendingPromotion: PendingPromotion? = null,
    val hintArrow: BoardArrow? = null,
    val hintText: String? = null,
    val isAiThinking: Boolean = false,
    val isAnalyzingGame: Boolean = false,
    val outcome: GameOutcome = GameOutcome.Ongoing,
    val evalWhiteCp: Int = 0,
    val mateWhite: Int? = null,
    val opening: OpeningInfo? = null,
    val commentary: String = "Choose your AI opponent and difficulty, then tap Start New Game.",
    val humanStats: SideMatchStats = SideMatchStats(),
    val botStats: SideMatchStats = SideMatchStats(),
    val animationNonce: Int = 0,
    val matchStartMs: Long = 0L,
    val matchDurationMs: Long = 0L,
    val showEndModal: Boolean = false,
    val boardFlipped: Boolean = false
) {
    val activePly: Int get() = reviewPly ?: moveRecords.size
    val isInReviewMode: Boolean get() = reviewPly != null
    val displayedRecord: MoveRecord?
        get() = when {
            activePly <= 0 -> null
            activePly <= moveRecords.size -> moveRecords[activePly - 1]
            else -> moveRecords.lastOrNull()
        }
    val displayedPosition: ChessPosition get() = displayedRecord?.positionAfter ?: ChessRules.initialPosition()
    val displayedEvalWhiteCp: Int get() = displayedRecord?.evalAfterWhiteCp ?: if (activePly == 0) 0 else evalWhiteCp
    val displayedMateWhite: Int? get() = displayedRecord?.mateInMovesWhite ?: if (activePly == 0) null else mateWhite
    val displayedCommentary: String get() = displayedRecord?.commentary ?: commentary
    val isHumanTurn: Boolean get() = !isSetupPhase && !outcome.isTerminal && !isInReviewMode && position.sideToMove == humanColor
    val hasActiveMatch: Boolean get() = !isSetupPhase && !outcome.isTerminal && moveRecords.isNotEmpty()
    val whiteName: String get() = if (humanColor == PieceColor.WHITE) "You" else selectedBot.name
    val blackName: String get() = if (humanColor == PieceColor.BLACK) "You" else selectedBot.name
}

/**
 * Dedicated controller for Mode 2: Human vs Bot.
 * Validates human input, enforces turn order, runs AI response off the main thread,
 * and uses a generation token + mutex to prevent duplicate or stale AI moves.
 */
class HumanVsBotController(
    private val scope: CoroutineScope,
    private val repository: ArenaRepository?,
    private val soundSynth: ChessSoundSynthesizer?,
    private val isSoundEnabled: () -> Boolean,
    private val isClaimDrawsEnabled: () -> Boolean,
    private val onMessage: (String) -> Unit,
    private val externalMoveProvider: (suspend (ChessPosition, Long) -> com.example.chess.ai.BotSearchResult?)? = null
) {
    private val botEngine = ChessSearchEngine()
    private val analysisEngine = ChessSearchEngine()
    private val moveMutex = Mutex()
    private val matchGeneration = AtomicLong(0L)
    private var aiJob: Job? = null
    private var pausedInBackground = false

    private val positionCounts = HashMap<Long, Int>()
    private val uciHistory = mutableListOf<String>()

    private val _state = MutableStateFlow(HumanVsBotUiState())
    val state: StateFlow<HumanVsBotUiState> = _state.asStateFlow()

    fun selectDifficulty(preset: DifficultyPreset) {
        _state.update {
            it.copy(
                selectedDifficulty = preset,
                selectedBot = BotCatalog.byId(preset.botId)
            )
        }
    }

    fun selectBotOpponent(botId: BotId) {
        _state.update {
            it.copy(
                selectedBot = BotCatalog.byId(botId),
                selectedDifficulty = DifficultyPreset.forBot(botId)
            )
        }
    }

    fun selectColorPreference(pref: ColorPreference) {
        _state.update { it.copy(colorPreference = pref) }
    }

    fun updateAssistance(transform: (LearningAssistanceSettings) -> LearningAssistanceSettings) {
        _state.update {
            val next = transform(it.assistance)
            it.copy(
                assistance = next,
                hintArrow = if (next.showBestMoveHint) it.hintArrow else null,
                hintText = if (next.showBestMoveHint) it.hintText else null
            )
        }
    }

    fun openSetup() {
        cancelAiWork()
        _state.update { it.copy(isSetupPhase = true, showEndModal = false) }
    }

    fun startNewGame() {
        cancelAiWork()
        val gen = matchGeneration.incrementAndGet()
        botEngine.clearTables()
        analysisEngine.clearTables()

        val cur = _state.value
        val resolvedHumanColor = when (cur.colorPreference) {
            ColorPreference.WHITE -> PieceColor.WHITE
            ColorPreference.BLACK -> PieceColor.BLACK
            ColorPreference.RANDOM -> if (Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        }

        val initPos = ChessRules.initialPosition()
        positionCounts.clear()
        positionCounts[initPos.zobristKey] = 1
        uciHistory.clear()

        _state.update {
            it.copy(
                isSetupPhase = false,
                humanColor = resolvedHumanColor,
                position = initPos,
                moveRecords = emptyList(),
                reviewPly = null,
                selectedSquare = null,
                legalTargetsForSelected = emptySet(),
                pendingPromotion = null,
                hintArrow = null,
                hintText = null,
                isAiThinking = false,
                isAnalyzingGame = false,
                outcome = GameOutcome.Ongoing,
                evalWhiteCp = 0,
                mateWhite = null,
                opening = null,
                commentary = if (resolvedHumanColor == PieceColor.WHITE) {
                    "You play White against ${cur.selectedBot.name}. Tap or drag a piece to open."
                } else {
                    "You play Black. ${cur.selectedBot.name} is making the opening move..."
                },
                humanStats = SideMatchStats(),
                botStats = SideMatchStats(),
                animationNonce = it.animationNonce + 1,
                matchStartMs = System.currentTimeMillis(),
                matchDurationMs = 0L,
                showEndModal = false,
                boardFlipped = resolvedHumanColor == PieceColor.BLACK
            )
        }

        // If human chose Black, AI immediately plays White's opening move
        if (resolvedHumanColor == PieceColor.BLACK) {
            triggerAiTurn(gen)
        }
    }

    fun restartMatch() = startNewGame()

    fun flipBoard() {
        _state.update { it.copy(boardFlipped = !it.boardFlipped) }
    }

    fun dismissEndModal() {
        _state.update { it.copy(showEndModal = false) }
    }

    fun onSquareTapped(sq: Int) {
        val cur = _state.value
        if (!cur.isHumanTurn || cur.isAiThinking || cur.pendingPromotion != null) return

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
                attemptHumanMove(selected, sq)
                return
            }
        }

        if (tappedColor == cur.humanColor) {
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
        if (!cur.isHumanTurn || cur.isAiThinking || cur.pendingPromotion != null) return
        attemptHumanMove(from, to)
    }

    private fun attemptHumanMove(from: Int, to: Int) {
        val cur = _state.value
        if (!cur.isHumanTurn) return
        val matching = ChessRules.generateLegalMoves(cur.position)
            .filter { it.from == from && it.to == to }

        if (matching.isEmpty()) {
            _state.update { it.copy(selectedSquare = null, legalTargetsForSelected = emptySet()) }
            return
        }

        if (matching.any { it.isPromotion }) {
            _state.update {
                it.copy(
                    pendingPromotion = PendingPromotion(from, to, cur.humanColor),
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
        val gen = matchGeneration.get()
        scope.launch {
            moveMutex.withLock {
                if (matchGeneration.get() != gen) return@withLock
                val cur = _state.value
                if (!cur.isHumanTurn) return@withLock
                val posBefore = cur.position
                val legal = ChessRules.generateLegalMoves(posBefore)
                if (move !in legal) return@withLock

                val histBefore = uciHistory.toList()
                val san = ChessRules.toSan(posBefore, move, legal)
                val uci = move.toUci()
                val posAfter = ChessRules.makeMove(posBefore, move)

                val (classification, postAnalysis, opening) = withContext(Dispatchers.Default) {
                    val pre = analysisEngine.analyzePositionMultiPv(posBefore, maxDepth = 2, timeBudgetMs = 80L, multiPvCount = 3)
                    val post = analysisEngine.analyzePositionMultiPv(posAfter, maxDepth = 2, timeBudgetMs = 85L, multiPvCount = 3)
                    val inBook = OpeningBook.isMoveInBook(histBefore, uci)
                    val op = OpeningBook.lookupOpening(histBefore + uci)
                    val cls = MoveAnalyzer.classifyMove(
                        posBefore = posBefore,
                        move = move,
                        posAfter = posAfter,
                        san = san,
                        preAnalysis = pre,
                        postAnalysis = post,
                        isBookMove = inBook,
                        openingInfo = op,
                        ply = cur.moveRecords.size + 1
                    )
                    Triple(cls, post, op)
                }

                if (matchGeneration.get() != gen) return@withLock

                applyCommittedMove(
                    posBefore = posBefore,
                    move = move,
                    san = san,
                    uci = uci,
                    posAfter = posAfter,
                    classification = classification,
                    postAnalysis = postAnalysis,
                    opening = opening,
                    telemetry = SearchTelemetry(0, 0, 0, 0)
                )
            }

            // Trigger AI response if game continues and it is now AI's turn
            val afterState = _state.value
            if (matchGeneration.get() == gen && !afterState.outcome.isTerminal &&
                afterState.position.sideToMove != afterState.humanColor
            ) {
                triggerAiTurn(gen)
            }
        }
    }

    private fun triggerAiTurn(gen: Long) {
        aiJob?.cancel()
        aiJob = scope.launch {
            _state.update { it.copy(isAiThinking = true, hintArrow = null, hintText = null) }
            try {
                delay(240L) // Natural visual pacing before bot responds
                moveMutex.withLock {
                    if (matchGeneration.get() != gen) return@withLock
                    val cur = _state.value
                    if (cur.isSetupPhase || cur.outcome.isTerminal || cur.position.sideToMove == cur.humanColor) {
                        return@withLock
                    }

                    val posBefore = cur.position
                    val histBefore = uciHistory.toList()
                    val repSnap = HashMap(positionCounts)
                    val bot = cur.selectedBot
                    val budget = cur.selectedDifficulty.thinkingBudgetMs

                    val bundle = withContext(Dispatchers.Default) {
                        val pre = analysisEngine.analyzePositionMultiPv(posBefore, maxDepth = 2, timeBudgetMs = 75L, multiPvCount = 3)
                        val externalPick = if (bot.useExternalStockfish && externalMoveProvider != null) {
                            runCatching { externalMoveProvider.invoke(posBefore, budget) }.getOrNull()
                        } else {
                            null
                        }
                        val pick = externalPick ?: botEngine.selectBotMove(
                            pos = posBefore,
                            profile = bot,
                            moveHistoryUci = histBefore,
                            thinkingBudgetMs = budget,
                            repetitionCounts = repSnap
                        )
                        val legal = ChessRules.generateLegalMoves(posBefore)
                        val san = ChessRules.toSan(posBefore, pick.move, legal)
                        val uci = pick.move.toUci()
                        val posAfter = ChessRules.makeMove(posBefore, pick.move)
                        val post = analysisEngine.analyzePositionMultiPv(posAfter, maxDepth = 2, timeBudgetMs = 80L, multiPvCount = 3)
                        val inBook = pick.wasBookMove || OpeningBook.isMoveInBook(histBefore, uci)
                        val op = OpeningBook.lookupOpening(histBefore + uci)
                        val cls = MoveAnalyzer.classifyMove(
                            posBefore = posBefore,
                            move = pick.move,
                            posAfter = posAfter,
                            san = san,
                            preAnalysis = pre,
                            postAnalysis = post,
                            isBookMove = inBook,
                            openingInfo = op,
                            ply = cur.moveRecords.size + 1
                        )
                        AiTurnBundle(pick.move, san, uci, posAfter, cls, post, op, pick.telemetry)
                    }

                    if (matchGeneration.get() != gen) return@withLock

                    applyCommittedMove(
                        posBefore = posBefore,
                        move = bundle.move,
                        san = bundle.san,
                        uci = bundle.uci,
                        posAfter = bundle.posAfter,
                        classification = bundle.cls,
                        postAnalysis = bundle.postAnalysis,
                        opening = bundle.opening,
                        telemetry = bundle.telemetry
                    )
                }
            } catch (_: CancellationException) {
                // Safely cancelled on undo/restart/background
            } finally {
                _state.update { it.copy(isAiThinking = false) }
            }
        }
    }

    private fun applyCommittedMove(
        posBefore: ChessPosition,
        move: ChessMove,
        san: String,
        uci: String,
        posAfter: ChessPosition,
        classification: com.example.chess.ai.ClassificationResult,
        postAnalysis: com.example.chess.ai.MultiPvAnalysis,
        opening: OpeningInfo?,
        telemetry: SearchTelemetry
    ) {
        val cur = _state.value
        uciHistory.add(uci)
        positionCounts[posAfter.zobristKey] = (positionCounts[posAfter.zobristKey] ?: 0) + 1

        val outcome = ChessRules.evaluateOutcome(
            pos = posAfter,
            positionCounts = positionCounts,
            claimThreefoldAndFifty = isClaimDrawsEnabled()
        )

        val ply = cur.moveRecords.size + 1
        val record = MoveRecord(
            ply = ply,
            moveNumber = (ply + 1) / 2,
            moverColor = posBefore.sideToMove,
            move = move,
            san = san,
            uci = uci,
            fenAfter = ChessRules.toFen(posAfter),
            positionAfter = posAfter,
            evalBeforeWhiteCp = classification.evalBeforeWhiteCp,
            evalAfterWhiteCp = classification.evalAfterWhiteCp,
            mateInMovesWhite = postAnalysis.bestMateInMoves,
            centipawnLoss = classification.centipawnLoss,
            classification = classification.classification,
            commentary = classification.commentary,
            pvLines = postAnalysis.lines,
            arrows = postAnalysis.arrows,
            openingInfo = opening,
            telemetry = telemetry,
            capturedPiece = move.capturedPiece
        )

        val updatedRecords = cur.moveRecords + record
        val humanStats = computeStats(updatedRecords, cur.humanColor)
        val botStats = computeStats(updatedRecords, cur.humanColor.opposite())
        val duration = if (cur.matchStartMs > 0L) System.currentTimeMillis() - cur.matchStartMs else 0L

        playMoveSound(move, posAfter, outcome)

        _state.update {
            it.copy(
                position = posAfter,
                moveRecords = updatedRecords,
                selectedSquare = null,
                legalTargetsForSelected = emptySet(),
                pendingPromotion = null,
                hintArrow = null,
                hintText = null,
                isAiThinking = false,
                outcome = outcome,
                evalWhiteCp = classification.evalAfterWhiteCp,
                mateWhite = postAnalysis.bestMateInMoves,
                opening = opening ?: it.opening,
                commentary = if (outcome.isTerminal) "${outcome.title}: ${outcome.detail}" else classification.commentary,
                humanStats = humanStats,
                botStats = botStats,
                animationNonce = it.animationNonce + 1,
                matchDurationMs = duration,
                showEndModal = outcome.isTerminal
            )
        }

        if (outcome.isTerminal) {
            persistMatch(outcome)
        }
    }

    fun requestHint() {
        val cur = _state.value
        if (!cur.assistance.showBestMoveHint) {
            onMessage("Enable Best Move Hint in Learning Assistance first.")
            return
        }
        if (!cur.isHumanTurn || cur.isAiThinking) return
        val gen = matchGeneration.get()
        scope.launch {
            val analysis = withContext(Dispatchers.Default) {
                analysisEngine.analyzePositionMultiPv(cur.position, maxDepth = 3, timeBudgetMs = 200L, multiPvCount = 1)
            }
            if (matchGeneration.get() != gen) return@launch
            val best = analysis.lines.firstOrNull() ?: return@launch
            val evalStr = MoveAnalyzer.formatEval(best.scoreWhiteCp, best.mateInMoves)
            _state.update {
                it.copy(
                    hintArrow = BoardArrow(best.firstMove.from, best.firstMove.to, ArrowType.BEST, best.firstMoveSan),
                    hintText = "Suggested best move: ${best.firstMoveSan} (Eval $evalStr)"
                )
            }
        }
    }

    fun undoMove() {
        val cur = _state.value
        if (cur.moveRecords.isEmpty() || cur.isSetupPhase) return
        cancelAiWork()
        matchGeneration.incrementAndGet()

        // Pop back to human's turn cleanly
        val pliesToPop = when {
            cur.outcome.isTerminal -> if (cur.moveRecords.last().moverColor == cur.humanColor) 1 else 2
            cur.position.sideToMove == cur.humanColor -> 2 // Undo bot reply + human move
            else -> 1 // Undo human move while bot was thinking
        }.coerceAtMost(cur.moveRecords.size)

        val remaining = cur.moveRecords.dropLast(pliesToPop)
        rebuildStateFromRecords(remaining)
        onMessage("Move undone")
    }

    private fun rebuildStateFromRecords(records: List<MoveRecord>) {
        positionCounts.clear()
        val initPos = ChessRules.initialPosition()
        positionCounts[initPos.zobristKey] = 1
        uciHistory.clear()
        for (r in records) {
            uciHistory.add(r.uci)
            positionCounts[r.positionAfter.zobristKey] = (positionCounts[r.positionAfter.zobristKey] ?: 0) + 1
        }
        val latest = records.lastOrNull()
        val cur = _state.value
        _state.update {
            it.copy(
                position = latest?.positionAfter ?: initPos,
                moveRecords = records,
                reviewPly = null,
                selectedSquare = null,
                legalTargetsForSelected = emptySet(),
                pendingPromotion = null,
                hintArrow = null,
                hintText = null,
                isAiThinking = false,
                outcome = GameOutcome.Ongoing,
                evalWhiteCp = latest?.evalAfterWhiteCp ?: 0,
                mateWhite = latest?.mateInMovesWhite,
                opening = latest?.openingInfo,
                commentary = latest?.commentary ?: "Back to your move.",
                humanStats = computeStats(records, cur.humanColor),
                botStats = computeStats(records, cur.humanColor.opposite()),
                animationNonce = it.animationNonce + 1,
                showEndModal = false
            )
        }
    }

    fun resign() {
        val cur = _state.value
        if (cur.isSetupPhase || cur.outcome.isTerminal) return
        cancelAiWork()
        matchGeneration.incrementAndGet()
        val outcome = if (cur.humanColor == PieceColor.WHITE) {
            GameOutcome.BlackWinsResignation
        } else {
            GameOutcome.WhiteWinsResignation
        }
        val duration = if (cur.matchStartMs > 0L) System.currentTimeMillis() - cur.matchStartMs else 0L
        soundSynth?.play(ChessSoundType.GAME_END, isSoundEnabled())
        _state.update {
            it.copy(
                outcome = outcome,
                isAiThinking = false,
                selectedSquare = null,
                legalTargetsForSelected = emptySet(),
                commentary = "You resigned. ${it.selectedBot.name} wins.",
                matchDurationMs = duration,
                showEndModal = true
            )
        }
        persistMatch(outcome)
    }

    fun offerDraw() {
        val cur = _state.value
        if (cur.isSetupPhase || cur.outcome.isTerminal || cur.isAiThinking) return
        // Bot evaluates from its own perspective: accepts draw if equal/worse and >= 12 plies played
        val botSign = if (cur.humanColor == PieceColor.WHITE) -1 else 1
        val botAdvantageCp = cur.evalWhiteCp * botSign
        val accept = cur.moveRecords.size >= 12 && botAdvantageCp <= 35
        if (accept) {
            cancelAiWork()
            matchGeneration.incrementAndGet()
            val duration = if (cur.matchStartMs > 0L) System.currentTimeMillis() - cur.matchStartMs else 0L
            soundSynth?.play(ChessSoundType.GAME_END, isSoundEnabled())
            _state.update {
                it.copy(
                    outcome = GameOutcome.DrawByAgreement,
                    selectedSquare = null,
                    legalTargetsForSelected = emptySet(),
                    commentary = "${it.selectedBot.name} accepted your draw offer.",
                    matchDurationMs = duration,
                    showEndModal = true
                )
            }
            persistMatch(GameOutcome.DrawByAgreement)
        } else {
            onMessage("${cur.selectedBot.name} declined the draw offer.")
        }
    }

    fun analyzeCompletedGame() {
        val cur = _state.value
        if (cur.moveRecords.isEmpty()) return
        _state.update { it.copy(showEndModal = false, reviewPly = 0) }
        onMessage("Post-game analysis ready. Step through moves to inspect evaluations & badges.")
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
            whiteName = s.whiteName,
            blackName = s.blackName,
            whiteElo = if (s.humanColor == PieceColor.WHITE) "Human" else s.selectedBot.estimatedEloLabel,
            blackElo = if (s.humanColor == PieceColor.BLACK) "Human" else s.selectedBot.estimatedEloLabel,
            movesSan = s.moveRecords.map { it.san },
            outcome = s.outcome,
            eventName = "Chess Bot Arena — Human vs Bot",
            ecoCode = s.opening?.eco,
            openingName = s.opening?.name
        )
    }

    fun currentFen(): String = ChessRules.toFen(_state.value.displayedPosition)

    fun onAppPaused() {
        val cur = _state.value
        if (cur.isAiThinking) {
            pausedInBackground = true
            cancelAiWork()
        }
    }

    fun onAppResumed() {
        if (pausedInBackground) {
            pausedInBackground = false
            val cur = _state.value
            if (!cur.isSetupPhase && !cur.outcome.isTerminal && cur.position.sideToMove != cur.humanColor) {
                triggerAiTurn(matchGeneration.get())
            }
        }
    }

    private fun cancelAiWork() {
        aiJob?.cancel()
        aiJob = null
        _state.update { it.copy(isAiThinking = false) }
    }

    private fun persistMatch(outcome: GameOutcome) {
        val s = _state.value
        val pgn = buildPgn()
        val wStats = if (s.humanColor == PieceColor.WHITE) s.humanStats else s.botStats
        val bStats = if (s.humanColor == PieceColor.BLACK) s.humanStats else s.botStats
        val repo = repository ?: return
        scope.launch(Dispatchers.IO) {
            repo.recordCustomModeMatch(
                gameMode = "HUMAN_VS_BOT",
                whiteName = s.whiteName,
                blackName = s.blackName,
                whiteBotId = if (s.humanColor == PieceColor.WHITE) "HUMAN" else s.selectedBot.id.name,
                blackBotId = if (s.humanColor == PieceColor.BLACK) "HUMAN" else s.selectedBot.id.name,
                outcome = outcome,
                totalMoves = s.moveRecords.size,
                durationMs = s.matchDurationMs,
                whiteAccuracy = wStats.accuracyPct,
                blackAccuracy = bStats.accuracyPct,
                whiteAcpl = wStats.acpl,
                blackAcpl = bStats.acpl,
                ecoCode = s.opening?.eco,
                openingName = s.opening?.name,
                pgn = pgn,
                movesUci = s.moveRecords.map { it.uci }
            )
        }
    }

    private fun playMoveSound(move: ChessMove, posAfter: ChessPosition, outcome: GameOutcome) {
        val soundType = when {
            outcome.isTerminal -> ChessSoundType.GAME_END
            ChessRules.isInCheck(posAfter) -> ChessSoundType.CHECK
            move.isPromotion -> ChessSoundType.PROMOTION
            move.isCastle -> ChessSoundType.CASTLE
            move.isCapture -> ChessSoundType.CAPTURE
            else -> ChessSoundType.MOVE
        }
        soundSynth?.play(soundType, isSoundEnabled())
    }

    private fun computeStats(records: List<MoveRecord>, color: PieceColor): SideMatchStats {
        val sideMoves = records.filter { it.moverColor == color }
        if (sideMoves.isEmpty()) return SideMatchStats()
        val acpl = sideMoves.sumOf { it.centipawnLoss }.toDouble() / sideMoves.size
        return SideMatchStats(
            accuracyPct = MoveAnalyzer.estimateAccuracyFromAcpl(acpl),
            acpl = acpl,
            totalMoves = sideMoves.size,
            brilliants = sideMoves.count { it.classification == MoveClassification.BRILLIANT },
            greats = sideMoves.count { it.classification == MoveClassification.GREAT },
            bests = sideMoves.count { it.classification == MoveClassification.BEST },
            books = sideMoves.count { it.classification == MoveClassification.BOOK },
            goods = sideMoves.count { it.classification == MoveClassification.GOOD },
            inaccuracies = sideMoves.count { it.classification == MoveClassification.INACCURACY },
            mistakes = sideMoves.count { it.classification == MoveClassification.MISTAKE },
            blunders = sideMoves.count { it.classification == MoveClassification.BLUNDER },
            capturedPieces = sideMoves.mapNotNull { r -> if (r.capturedPiece != PieceCode.EMPTY) r.capturedPiece else null }
        )
    }

    private data class AiTurnBundle(
        val move: ChessMove,
        val san: String,
        val uci: String,
        val posAfter: ChessPosition,
        val cls: com.example.chess.ai.ClassificationResult,
        val postAnalysis: com.example.chess.ai.MultiPvAnalysis,
        val opening: OpeningInfo?,
        val telemetry: SearchTelemetry
    )
}
