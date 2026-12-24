package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.ai.BotCatalog
import com.example.chess.ai.BotId
import com.example.chess.ai.BotProfile
import com.example.chess.ai.ChessSearchEngine
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.MoveClassification
import com.example.chess.ai.OpeningBook
import com.example.chess.ai.SearchTelemetry
import com.example.chess.analyzer.ScreenAnalyzerController
import com.example.chess.audio.ChessSoundSynthesizer
import com.example.chess.audio.ChessSoundType
import com.example.chess.controller.HumanVsBotController
import com.example.chess.controller.LocalMultiplayerController
import com.example.chess.data.ArenaPreferences
import com.example.chess.data.ArenaRepository
import com.example.chess.data.BoardTheme
import com.example.chess.data.ChessArenaDatabase
import com.example.chess.data.MatchHistoryEntity
import com.example.chess.data.SpeedPreset
import com.example.chess.data.TournamentEntity
import com.example.chess.data.TournamentFixtureEntity
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.EngineSelfTest
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.random.Random

class ArenaViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ArenaRepository(ChessArenaDatabase.getInstance(application))
    private val preferences = ArenaPreferences(application)
    private val soundSynth = ChessSoundSynthesizer()
    private val botSearchEngine = ChessSearchEngine()
    private val analysisEngine = ChessSearchEngine()

    private val _uiState = MutableStateFlow(ArenaUiState())
    val uiState: StateFlow<ArenaUiState> = _uiState.asStateFlow()

    private val moveMutex = Mutex()
    private val botVsBotGeneration = AtomicLong(0L)
    private var playbackJob: Job? = null
    private var autoTournamentJob: Job? = null
    private var fixturesObserveJob: Job? = null
    private var resumeBotBattleAfterLifecycle = false

    private val positionCounts = HashMap<Long, Int>()
    private val uciHistory = mutableListOf<String>()

    val screenAnalyzerController = ScreenAnalyzerController(
        scope = viewModelScope,
        context = application.applicationContext
    )

    val humanVsBotController = HumanVsBotController(
        scope = viewModelScope,
        repository = repository,
        soundSynth = soundSynth,
        isSoundEnabled = { _uiState.value.settings.soundEnabled },
        isClaimDrawsEnabled = { _uiState.value.settings.claimThreefoldAndFifty },
        onMessage = ::showMessage,
        externalMoveProvider = screenAnalyzerController::requestBestMove
    )

    val localMultiplayerController = LocalMultiplayerController(
        scope = viewModelScope,
        repository = repository,
        soundSynth = soundSynth,
        isSoundEnabled = { _uiState.value.settings.soundEnabled },
        isClaimDrawsEnabled = { _uiState.value.settings.claimThreefoldAndFifty },
        onMessage = ::showMessage
    )

    init {
        val initPos = ChessRules.initialPosition()
        positionCounts[initPos.zobristKey] = 1
        observeDataSources()
    }

    private fun observeDataSources() {
        viewModelScope.launch {
            preferences.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            repository.matchHistory.collect { history ->
                _uiState.update { it.copy(savedHistory = history) }
            }
        }
        viewModelScope.launch {
            repository.botStats.collect { stats ->
                _uiState.update { it.copy(careerBotStats = stats.associateBy { s -> s.botId }) }
            }
        }
        viewModelScope.launch {
            repository.headToHead.collect { h2h ->
                _uiState.update { it.copy(headToHeadStats = h2h) }
            }
        }
        viewModelScope.launch {
            repository.tournaments.collect { list ->
                val curActive = _uiState.value.activeTournamentId
                val nextActive = if (curActive != null && list.any { it.id == curActive }) {
                    curActive
                } else {
                    list.firstOrNull()?.id
                }
                _uiState.update { it.copy(tournaments = list, activeTournamentId = nextActive) }
                if (nextActive != null && nextActive != curActive) {
                    observeFixtures(nextActive)
                }
            }
        }
    }

    private fun observeFixtures(tournamentId: Long) {
        fixturesObserveJob?.cancel()
        fixturesObserveJob = viewModelScope.launch {
            repository.observeTournamentFixtures(tournamentId).collectLatest { fixtures ->
                _uiState.update { it.copy(activeTournamentFixtures = fixtures) }
            }
        }
    }

    fun selectTab(tab: ArenaTab) {
        if (tab != ArenaTab.BOT_VS_BOT && _uiState.value.playbackStatus == MatchPlaybackStatus.RUNNING) {
            pauseBattle()
        }
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onAppPaused() {
        if (_uiState.value.playbackStatus == MatchPlaybackStatus.RUNNING) {
            resumeBotBattleAfterLifecycle = true
            pauseBattle()
        } else {
            resumeBotBattleAfterLifecycle = false
        }
        humanVsBotController.onAppPaused()
    }

    fun onAppResumed() {
        if (resumeBotBattleAfterLifecycle && _uiState.value.selectedTab == ArenaTab.BOT_VS_BOT) {
            resumeBotBattleAfterLifecycle = false
            startOrResumeBattle()
        }
        humanVsBotController.onAppResumed()
    }

    fun selectAnalysisTab(tab: ArenaAnalysisTab) {
        _uiState.update { it.copy(selectedAnalysisTab = tab) }
    }

    fun toggleMatchupSheet(show: Boolean) {
        _uiState.update { it.copy(showMatchupSheet = show) }
    }

    fun dismissEndModal() {
        _uiState.update { it.copy(showEndModal = false) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun flipBoard() {
        _uiState.update { it.copy(boardFlipped = !it.boardFlipped) }
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    fun setSpeedPreset(preset: SpeedPreset) {
        viewModelScope.launch {
            preferences.update { it.copy(speedPreset = preset) }
        }
    }

    fun toggleSound() {
        viewModelScope.launch {
            preferences.update { it.copy(soundEnabled = !it.soundEnabled) }
        }
    }

    fun updateSettings(transform: (com.example.chess.data.ArenaSettings) -> com.example.chess.data.ArenaSettings) {
        viewModelScope.launch { preferences.update(transform) }
    }

    fun startOrResumeBattle() {
        val state = _uiState.value
        if (state.outcome.isTerminal) {
            restartMatch(autoStart = true)
            return
        }
        if (state.playbackStatus == MatchPlaybackStatus.RUNNING && playbackJob?.isActive == true) return

        // Exit review mode when resuming live play
        val startMs = if (state.matchStartTimeMs == 0L) System.currentTimeMillis() else state.matchStartTimeMs
        _uiState.update {
            it.copy(
                reviewPly = null,
                playbackStatus = MatchPlaybackStatus.RUNNING,
                matchStartTimeMs = startMs,
                showEndModal = false
            )
        }

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            try {
                while (isActive && !_uiState.value.outcome.isTerminal &&
                    _uiState.value.playbackStatus == MatchPlaybackStatus.RUNNING
                ) {
                    val executed = executeSingleMoveInternal()
                    if (!executed) break
                    if (_uiState.value.outcome.isTerminal) break

                    val s = _uiState.value.settings
                    val delayMs = max(30L, (s.baseMoveDelayMs * s.speedPreset.delayFactor).toLong())
                    delay(delayMs)
                }
            } catch (_: CancellationException) {
                // Clean cancellation on pause/restart/matchup switch
            } finally {
                _uiState.update { cur ->
                    if (cur.playbackStatus == MatchPlaybackStatus.RUNNING && !cur.outcome.isTerminal) {
                        cur.copy(isEngineThinking = false, playbackStatus = MatchPlaybackStatus.PAUSED)
                    } else {
                        cur.copy(isEngineThinking = false)
                    }
                }
            }
        }
    }

    fun pauseBattle() {
        playbackJob?.cancel()
        playbackJob = null
        _uiState.update { cur ->
            val nextStatus = when {
                cur.outcome.isTerminal -> MatchPlaybackStatus.FINISHED
                cur.isInReviewMode -> MatchPlaybackStatus.REVIEWING
                cur.moveRecords.isEmpty() -> MatchPlaybackStatus.READY
                else -> MatchPlaybackStatus.PAUSED
            }
            cur.copy(playbackStatus = nextStatus, isEngineThinking = false)
        }
    }

    /**
     * Executes strictly ONE bot move when paused/ready. Debounced via single-flight mutex.
     */
    fun stepOneMove() {
        val cur = _uiState.value
        if (cur.outcome.isTerminal || cur.isEngineThinking) return

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            if (_uiState.value.matchStartTimeMs == 0L) {
                _uiState.update { it.copy(matchStartTimeMs = System.currentTimeMillis()) }
            }
            _uiState.update { it.copy(reviewPly = null, playbackStatus = MatchPlaybackStatus.PAUSED) }
            try {
                executeSingleMoveInternal()
            } catch (_: CancellationException) {
                // Clean cancel
            } finally {
                _uiState.update { s ->
                    s.copy(
                        isEngineThinking = false,
                        playbackStatus = if (s.outcome.isTerminal) MatchPlaybackStatus.FINISHED else MatchPlaybackStatus.PAUSED
                    )
                }
            }
        }
    }

    fun restartMatch(autoStart: Boolean = false, keepTournamentFixture: Boolean = false) {
        botVsBotGeneration.incrementAndGet()
        playbackJob?.cancel()
        playbackJob = null
        botSearchEngine.clearTables()
        analysisEngine.clearTables()

        val initPos = ChessRules.initialPosition()
        positionCounts.clear()
        positionCounts[initPos.zobristKey] = 1
        uciHistory.clear()

        _uiState.update { cur ->
            cur.copy(
                playbackStatus = MatchPlaybackStatus.READY,
                outcome = GameOutcome.Ongoing,
                livePosition = initPos,
                moveRecords = emptyList(),
                reviewPly = null,
                classificationFilter = null,
                isEngineThinking = false,
                animationNonce = cur.animationNonce + 1,
                matchStartTimeMs = 0L,
                matchDurationMs = 0L,
                whiteStats = SideMatchStats(),
                blackStats = SideMatchStats(),
                liveTelemetry = SearchTelemetry(0, 0, 0, 0),
                livePvLines = emptyList(),
                liveArrows = emptyList(),
                liveOpening = null,
                liveEvalWhiteCp = 0,
                liveMateWhite = null,
                liveCommentary = "${cur.whiteBot.name} (White) vs ${cur.blackBot.name} (Black) ready. Press Start or Step to begin.",
                showEndModal = false,
                activeFixtureInArena = if (keepTournamentFixture) cur.activeFixtureInArena else null
            )
        }
        if (autoStart) startOrResumeBattle()
    }

    fun selectMatchup(whiteId: BotId, blackId: BotId, autoStart: Boolean = false) {
        val white = BotCatalog.byId(whiteId)
        val black = BotCatalog.byId(blackId)
        _uiState.update {
            it.copy(
                whiteBot = white,
                blackBot = black,
                showMatchupSheet = false,
                activeFixtureInArena = null
            )
        }
        restartMatch(autoStart = autoStart)
    }

    fun randomMatch(autoStart: Boolean = true) {
        val bots = BotCatalog.all
        val w = bots[Random.nextInt(bots.size)]
        val b = bots[Random.nextInt(bots.size)]
        selectMatchup(w.id, b.id, autoStart = autoStart)
    }

    // --- Review Mode Controls (Strictly Read-Only, No Manual Moves) ---

    fun jumpToReviewPly(ply: Int) {
        val cur = _uiState.value
        val clamped = ply.coerceIn(0, cur.moveRecords.size)
        if (cur.playbackStatus == MatchPlaybackStatus.RUNNING) {
            pauseBattle()
        }
        _uiState.update { s ->
            val atLive = clamped == s.moveRecords.size
            s.copy(
                reviewPly = if (atLive) null else clamped,
                playbackStatus = when {
                    !atLive -> MatchPlaybackStatus.REVIEWING
                    s.outcome.isTerminal -> MatchPlaybackStatus.FINISHED
                    s.moveRecords.isEmpty() -> MatchPlaybackStatus.READY
                    else -> MatchPlaybackStatus.PAUSED
                }
            )
        }
    }

    fun stepReviewPrev() {
        val cur = _uiState.value
        val target = (cur.activePly - 1).coerceAtLeast(0)
        jumpToReviewPly(target)
    }

    fun stepReviewNext() {
        val cur = _uiState.value
        val target = (cur.activePly + 1).coerceAtMost(cur.moveRecords.size)
        jumpToReviewPly(target)
    }

    fun stepReviewFirst() = jumpToReviewPly(0)

    fun returnToLive() {
        val cur = _uiState.value
        _uiState.update { s ->
            s.copy(
                reviewPly = null,
                playbackStatus = when {
                    s.outcome.isTerminal -> MatchPlaybackStatus.FINISHED
                    s.moveRecords.isEmpty() -> MatchPlaybackStatus.READY
                    else -> MatchPlaybackStatus.PAUSED
                }
            )
        }
    }

    fun setClassificationFilter(filter: MoveClassification?) {
        _uiState.update { it.copy(classificationFilter = filter) }
    }

    fun loadSavedMatchForReview(match: MatchHistoryEntity) {
        pauseBattle()
        stopAutoTournament()
        val ucis = match.movesUciCsv.split(",").filter { it.isNotBlank() }
        if (ucis.isEmpty()) {
            showMessage("No move sequence recorded for this match.")
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            var pos = ChessRules.initialPosition()
            val records = mutableListOf<MoveRecord>()
            val hist = mutableListOf<String>()
            val rep = HashMap<Long, Int>()
            rep[pos.zobristKey] = 1

            for ((idx, uci) in ucis.withIndex()) {
                val legal = ChessRules.generateLegalMoves(pos)
                val mv = legal.firstOrNull { it.toUci() == uci } ?: break
                val san = ChessRules.toSan(pos, mv, legal)
                val nextPos = ChessRules.makeMove(pos, mv)
                hist += uci
                rep[nextPos.zobristKey] = (rep[nextPos.zobristKey] ?: 0) + 1
                val evalW = com.example.chess.ai.PositionEvaluator.evaluateWhiteCp(nextPos)
                val opening = OpeningBook.lookupOpening(hist)
                records += MoveRecord(
                    ply = idx + 1,
                    moveNumber = (idx / 2) + 1,
                    moverColor = pos.sideToMove,
                    move = mv,
                    san = san,
                    uci = uci,
                    fenAfter = ChessRules.toFen(nextPos),
                    positionAfter = nextPos,
                    evalBeforeWhiteCp = com.example.chess.ai.PositionEvaluator.evaluateWhiteCp(pos),
                    evalAfterWhiteCp = evalW,
                    mateInMovesWhite = null,
                    centipawnLoss = 0,
                    classification = if (opening?.isCurrentMoveBook == true) MoveClassification.BOOK else MoveClassification.GOOD,
                    commentary = "Archived match replay: ${if (pos.sideToMove == PieceColor.WHITE) "White" else "Black"} played $san.",
                    pvLines = emptyList(),
                    arrows = emptyList(),
                    openingInfo = opening,
                    telemetry = SearchTelemetry(0, 0, 0, 0),
                    capturedPiece = mv.capturedPiece
                )
                pos = nextPos
            }

            withContext(Dispatchers.Main) {
                positionCounts.clear()
                positionCounts.putAll(rep)
                uciHistory.clear()
                uciHistory.addAll(hist)
                _uiState.update { cur ->
                    cur.copy(
                        selectedTab = ArenaTab.BOT_VS_BOT,
                        whiteBot = BotCatalog.byNameOrDefault(match.whiteBotId),
                        blackBot = BotCatalog.byNameOrDefault(match.blackBotId),
                        livePosition = pos,
                        moveRecords = records,
                        reviewPly = 0,
                        playbackStatus = MatchPlaybackStatus.REVIEWING,
                        outcome = GameOutcome.Ongoing,
                        liveEvalWhiteCp = records.lastOrNull()?.evalAfterWhiteCp ?: 0,
                        liveOpening = records.lastOrNull()?.openingInfo,
                        liveCommentary = "Loaded archived game (${match.resultCode}). Use arrows or tap moves to review.",
                        whiteStats = SideMatchStats(
                            accuracyPct = match.whiteAccuracy,
                            acpl = match.whiteAcpl,
                            totalMoves = (records.size + 1) / 2,
                            brilliants = match.whiteBrilliants,
                            blunders = match.whiteBlunders
                        ),
                        blackStats = SideMatchStats(
                            accuracyPct = match.blackAccuracy,
                            acpl = match.blackAcpl,
                            totalMoves = records.size / 2,
                            brilliants = match.blackBrilliants,
                            blunders = match.blackBlunders
                        ),
                        showEndModal = false
                    )
                }
            }
        }
    }

    // --- Core Single-Move Execution ---

    private suspend fun executeSingleMoveInternal(): Boolean = moveMutex.withLock {
        val gen = botVsBotGeneration.get()
        val state = _uiState.value
        if (state.outcome.isTerminal) return false

        val posBefore = state.livePosition
        val activeBot = if (posBefore.sideToMove == PieceColor.WHITE) state.whiteBot else state.blackBot
        val settings = state.settings
        val effectiveBudget = max(
            80L,
            minOf(settings.thinkingBudgetMs, activeBot.defaultTimeBudgetMs + (settings.thinkingBudgetMs - 320L).coerceAtLeast(0L))
        )

        _uiState.update { it.copy(isEngineThinking = true) }

        val historyBefore = uciHistory.toList()
        val repSnapshot = HashMap(positionCounts)

        val result = withContext(Dispatchers.Default) {
            // 1. Consistent baseline pre-move Multi-PV analysis (for fair normalized move classification)
            val preAnalysis = analysisEngine.analyzePositionMultiPv(
                pos = posBefore,
                maxDepth = 2,
                timeBudgetMs = 95L,
                multiPvCount = 3
            )

            // 2. Active bot chooses its move (The Dipanshu uses native Stockfish when available)
            val externalPick = if (activeBot.useExternalStockfish) {
                runCatching { screenAnalyzerController.requestBestMove(posBefore, effectiveBudget) }.getOrNull()
            } else {
                null
            }
            val botResult = externalPick ?: botSearchEngine.selectBotMove(
                pos = posBefore,
                profile = activeBot,
                moveHistoryUci = historyBefore,
                thinkingBudgetMs = effectiveBudget,
                repetitionCounts = repSnapshot
            )

            val legalMoves = ChessRules.generateLegalMoves(posBefore)
            val chosenMove = botResult.move
            val san = ChessRules.toSan(posBefore, chosenMove, legalMoves)
            val uci = chosenMove.toUci()
            val posAfter = ChessRules.makeMove(posBefore, chosenMove)
            val nextHistory = historyBefore + uci
            val inBook = botResult.wasBookMove || OpeningBook.isMoveInBook(historyBefore, uci)
            val openingInfo = OpeningBook.lookupOpening(nextHistory)

            // 3. Consistent baseline post-move Multi-PV analysis (gives top-3 lines & tactical arrows for next turn)
            val postAnalysis = analysisEngine.analyzePositionMultiPv(
                pos = posAfter,
                maxDepth = 2,
                timeBudgetMs = 105L,
                multiPvCount = 3
            )

            val ply = state.moveRecords.size + 1
            val classification = MoveAnalyzer.classifyMove(
                posBefore = posBefore,
                move = chosenMove,
                posAfter = posAfter,
                san = san,
                preAnalysis = preAnalysis,
                postAnalysis = postAnalysis,
                isBookMove = inBook,
                openingInfo = openingInfo,
                ply = ply
            )

            MoveComputationBundle(
                move = chosenMove,
                san = san,
                uci = uci,
                posAfter = posAfter,
                openingInfo = openingInfo,
                classification = classification,
                postAnalysis = postAnalysis,
                botTelemetry = botResult.telemetry
            )
        }

        // Discard stale AI computation if match was restarted or switched mid-calculation
        if (botVsBotGeneration.get() != gen) return false

        // Apply state atomically on Main
        uciHistory.add(result.uci)
        positionCounts[result.posAfter.zobristKey] = (positionCounts[result.posAfter.zobristKey] ?: 0) + 1

        val outcome = ChessRules.evaluateOutcome(
            pos = result.posAfter,
            positionCounts = positionCounts,
            claimThreefoldAndFifty = settings.claimThreefoldAndFifty
        )

        val ply = state.moveRecords.size + 1
        val newRecord = MoveRecord(
            ply = ply,
            moveNumber = (ply + 1) / 2,
            moverColor = posBefore.sideToMove,
            move = result.move,
            san = result.san,
            uci = result.uci,
            fenAfter = ChessRules.toFen(result.posAfter),
            positionAfter = result.posAfter,
            evalBeforeWhiteCp = result.classification.evalBeforeWhiteCp,
            evalAfterWhiteCp = result.classification.evalAfterWhiteCp,
            mateInMovesWhite = result.postAnalysis.bestMateInMoves,
            centipawnLoss = result.classification.centipawnLoss,
            classification = result.classification.classification,
            commentary = result.classification.commentary,
            pvLines = result.postAnalysis.lines,
            arrows = result.postAnalysis.arrows,
            openingInfo = result.openingInfo,
            telemetry = result.botTelemetry,
            capturedPiece = result.move.capturedPiece
        )

        val updatedRecords = state.moveRecords + newRecord
        val newWhiteStats = computeSideStats(updatedRecords, PieceColor.WHITE)
        val newBlackStats = computeSideStats(updatedRecords, PieceColor.BLACK)
        val durationMs = if (state.matchStartTimeMs > 0L) System.currentTimeMillis() - state.matchStartTimeMs else 0L

        // Play synthesized offline audio feedback
        val soundType = when {
            outcome.isTerminal -> ChessSoundType.GAME_END
            ChessRules.isInCheck(result.posAfter) -> ChessSoundType.CHECK
            result.move.isPromotion -> ChessSoundType.PROMOTION
            result.move.isCastle -> ChessSoundType.CASTLE
            result.move.isCapture -> ChessSoundType.CAPTURE
            else -> ChessSoundType.MOVE
        }
        soundSynth.play(soundType, settings.soundEnabled)

        _uiState.update { cur ->
            cur.copy(
                livePosition = result.posAfter,
                moveRecords = updatedRecords,
                outcome = outcome,
                playbackStatus = if (outcome.isTerminal) MatchPlaybackStatus.FINISHED else cur.playbackStatus,
                isEngineThinking = false,
                animationNonce = cur.animationNonce + 1,
                matchDurationMs = durationMs,
                whiteStats = newWhiteStats,
                blackStats = newBlackStats,
                liveTelemetry = result.botTelemetry,
                livePvLines = result.postAnalysis.lines,
                liveArrows = result.postAnalysis.arrows,
                liveOpening = result.openingInfo ?: cur.liveOpening,
                liveEvalWhiteCp = result.classification.evalAfterWhiteCp,
                liveMateWhite = result.postAnalysis.bestMateInMoves,
                liveCommentary = if (outcome.isTerminal) {
                    "${outcome.title}: ${outcome.detail} after ${updatedRecords.size} plies."
                } else {
                    result.classification.commentary
                },
                showEndModal = outcome.isTerminal
            )
        }

        if (outcome.isTerminal) {
            persistCompletedMatch(
                outcome = outcome,
                records = updatedRecords,
                whiteStats = newWhiteStats,
                blackStats = newBlackStats,
                durationMs = durationMs
            )
        }
        return true
    }

    private fun computeSideStats(records: List<MoveRecord>, color: PieceColor): SideMatchStats {
        val sideMoves = records.filter { it.moverColor == color }
        if (sideMoves.isEmpty()) return SideMatchStats()
        val totalCpl = sideMoves.sumOf { it.centipawnLoss }
        val acpl = totalCpl.toDouble() / sideMoves.size
        val accuracy = MoveAnalyzer.estimateAccuracyFromAcpl(acpl)
        val captures = sideMoves.mapNotNull { r -> if (r.capturedPiece != PieceCode.EMPTY) r.capturedPiece else null }
        return SideMatchStats(
            accuracyPct = accuracy,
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
            capturedPieces = captures
        )
    }

    private fun persistCompletedMatch(
        outcome: GameOutcome,
        records: List<MoveRecord>,
        whiteStats: SideMatchStats,
        blackStats: SideMatchStats,
        durationMs: Long
    ) {
        val s = _uiState.value
        val pgn = buildCurrentPgn()
        val fixture = s.activeFixtureInArena
        val tournament = s.tournaments.firstOrNull { it.id == fixture?.tournamentId }

        viewModelScope.launch(Dispatchers.IO) {
            repository.recordCompletedMatch(
                whiteBot = s.whiteBot.id,
                blackBot = s.blackBot.id,
                outcome = outcome,
                totalMoves = records.size,
                durationMs = durationMs,
                whiteAccuracy = whiteStats.accuracyPct,
                blackAccuracy = blackStats.accuracyPct,
                whiteAcpl = whiteStats.acpl,
                blackAcpl = blackStats.acpl,
                whiteBrilliants = whiteStats.brilliants,
                blackBrilliants = blackStats.brilliants,
                whiteBlunders = whiteStats.blunders,
                blackBlunders = blackStats.blunders,
                ecoCode = s.liveOpening?.eco,
                openingName = s.liveOpening?.name,
                pgn = pgn,
                movesUci = records.map { it.uci },
                tournamentId = fixture?.tournamentId
            )
            if (fixture != null && tournament != null) {
                repository.completeTournamentFixture(
                    tournament = tournament,
                    fixture = fixture,
                    outcome = outcome,
                    totalMoves = records.size,
                    pgn = pgn
                )
            }
        }
    }

    fun buildCurrentPgn(): String {
        val s = _uiState.value
        return ChessRules.exportPgn(
            whiteName = s.whiteBot.name,
            blackName = s.blackBot.name,
            whiteElo = s.whiteBot.estimatedEloLabel,
            blackElo = s.blackBot.estimatedEloLabel,
            movesSan = s.moveRecords.map { it.san },
            outcome = s.outcome,
            ecoCode = s.liveOpening?.eco,
            openingName = s.liveOpening?.name
        )
    }

    fun currentFen(): String = ChessRules.toFen(_uiState.value.displayedPosition)

    // --- Round-Robin Tournament Engine ---

    fun createTournament(doubleRoundRobin: Boolean) {
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                repository.createRoundRobinTournament(doubleRoundRobin)
            }
            if (id != null) {
                _uiState.update { it.copy(activeTournamentId = id) }
                observeFixtures(id)
                showMessage(if (doubleRoundRobin) "Double Round-Robin created (20 matches)" else "Round-Robin Cup created (10 matches)")
            }
        }
    }

    fun selectTournament(tournamentId: Long) {
        _uiState.update { it.copy(activeTournamentId = tournamentId) }
        observeFixtures(tournamentId)
    }

    fun watchTournamentFixtureLive(fixture: TournamentFixtureEntity) {
        stopAutoTournament()
        viewModelScope.launch(Dispatchers.IO) {
            repository.markFixtureRunning(fixture)
        }
        val w = BotCatalog.byNameOrDefault(fixture.whiteBotId)
        val b = BotCatalog.byNameOrDefault(fixture.blackBotId)
        _uiState.update {
            it.copy(
                selectedTab = ArenaTab.BOT_VS_BOT,
                whiteBot = w,
                blackBot = b,
                activeFixtureInArena = fixture
            )
        }
        restartMatch(autoStart = true, keepTournamentFixture = true)
    }

    fun startAutoTournament() {
        val state = _uiState.value
        val tournament = state.tournaments.firstOrNull { it.id == state.activeTournamentId } ?: return
        if (tournament.isCompleted || state.isAutoTournamentRunning) return

        pauseBattle()
        autoTournamentJob?.cancel()
        _uiState.update { it.copy(isAutoTournamentRunning = true) }

        autoTournamentJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val simEngine = ChessSearchEngine()
                while (isActive) {
                    val fixtures = _uiState.value.activeTournamentFixtures
                    val nextFixture = fixtures.firstOrNull { it.status != "COMPLETED" } ?: break
                    repository.markFixtureRunning(nextFixture)

                    val whiteBot = BotCatalog.byNameOrDefault(nextFixture.whiteBotId)
                    val blackBot = BotCatalog.byNameOrDefault(nextFixture.blackBotId)

                    val simResult = simulateFastTournamentGame(simEngine, whiteBot, blackBot)
                    val freshTournament = _uiState.value.tournaments.firstOrNull { it.id == tournament.id } ?: tournament
                    repository.recordCompletedMatch(
                        whiteBot = whiteBot.id,
                        blackBot = blackBot.id,
                        outcome = simResult.outcome,
                        totalMoves = simResult.movesSan.size,
                        durationMs = simResult.durationMs,
                        whiteAccuracy = simResult.whiteAcc,
                        blackAccuracy = simResult.blackAcc,
                        whiteAcpl = simResult.whiteAcpl,
                        blackAcpl = simResult.blackAcpl,
                        whiteBrilliants = 0,
                        blackBrilliants = 0,
                        whiteBlunders = 0,
                        blackBlunders = 0,
                        ecoCode = simResult.opening?.eco,
                        openingName = simResult.opening?.name,
                        pgn = simResult.pgn,
                        movesUci = simResult.movesUci,
                        tournamentId = tournament.id
                    )
                    repository.completeTournamentFixture(
                        tournament = freshTournament,
                        fixture = nextFixture,
                        outcome = simResult.outcome,
                        totalMoves = simResult.movesSan.size,
                        pgn = simResult.pgn
                    )
                    delay(120L)
                }
            } catch (_: CancellationException) {
                // Clean cancel
            } finally {
                _uiState.update { it.copy(isAutoTournamentRunning = false) }
            }
        }
    }

    fun stopAutoTournament() {
        autoTournamentJob?.cancel()
        autoTournamentJob = null
        _uiState.update { it.copy(isAutoTournamentRunning = false) }
    }

    private suspend fun simulateFastTournamentGame(
        engine: ChessSearchEngine,
        whiteBot: BotProfile,
        blackBot: BotProfile
    ): FastSimResult {
        val start = System.currentTimeMillis()
        engine.clearTables()
        var pos = ChessRules.initialPosition()
        val reps = HashMap<Long, Int>()
        reps[pos.zobristKey] = 1
        val sans = mutableListOf<String>()
        val ucis = mutableListOf<String>()
        var outcome: GameOutcome = GameOutcome.Ongoing
        var wCplSum = 0.0
        var bCplSum = 0.0
        var wCount = 0
        var bCount = 0

        while (!outcome.isTerminal && sans.size < 220) {
            val activeBot = if (pos.sideToMove == PieceColor.WHITE) whiteBot else blackBot
            val evalBefore = com.example.chess.ai.PositionEvaluator.evaluateWhiteCp(pos)
            val pick = engine.selectBotMove(
                pos = pos,
                profile = activeBot,
                moveHistoryUci = ucis,
                thinkingBudgetMs = 75L,
                repetitionCounts = reps
            )
            val legal = ChessRules.generateLegalMoves(pos)
            val san = ChessRules.toSan(pos, pick.move, legal)
            val next = ChessRules.makeMove(pos, pick.move)
            val evalAfter = com.example.chess.ai.PositionEvaluator.evaluateWhiteCp(next)
            val sign = if (pos.sideToMove == PieceColor.WHITE) 1 else -1
            val approxCpl = max(0, (evalBefore * sign) - (evalAfter * sign)).coerceAtMost(400)
            if (pos.sideToMove == PieceColor.WHITE) {
                wCplSum += approxCpl
                wCount++
            } else {
                bCplSum += approxCpl
                bCount++
            }
            sans += san
            ucis += pick.move.toUci()
            reps[next.zobristKey] = (reps[next.zobristKey] ?: 0) + 1
            pos = next
            outcome = ChessRules.evaluateOutcome(pos, reps, claimThreefoldAndFifty = true)
        }
        if (!outcome.isTerminal) outcome = GameOutcome.DrawFiftyMoveRule
        val opening = OpeningBook.lookupOpening(ucis)
        val pgn = ChessRules.exportPgn(
            whiteName = whiteBot.name,
            blackName = blackBot.name,
            whiteElo = whiteBot.estimatedEloLabel,
            blackElo = blackBot.estimatedEloLabel,
            movesSan = sans,
            outcome = outcome,
            eventName = "Chess Bot Arena Round-Robin",
            ecoCode = opening?.eco,
            openingName = opening?.name
        )
        val wAcpl = if (wCount == 0) 0.0 else wCplSum / wCount
        val bAcpl = if (bCount == 0) 0.0 else bCplSum / bCount
        return FastSimResult(
            outcome = outcome,
            movesSan = sans,
            movesUci = ucis,
            opening = opening,
            pgn = pgn,
            durationMs = System.currentTimeMillis() - start,
            whiteAcpl = wAcpl,
            blackAcpl = bAcpl,
            whiteAcc = MoveAnalyzer.estimateAccuracyFromAcpl(wAcpl),
            blackAcc = MoveAnalyzer.estimateAccuracyFromAcpl(bAcpl)
        )
    }

    fun computeStandings(fixtures: List<TournamentFixtureEntity>): List<TournamentStandingRow> {
        val map = BotCatalog.all.associate { it.id.name to TournamentStandingRow(it, 0, 0, 0, 0, 0.0) }.toMutableMap()
        for (f in fixtures) {
            if (f.status != "COMPLETED") continue
            val w = map[f.whiteBotId] ?: continue
            val b = map[f.blackBotId] ?: continue
            when (f.resultCode) {
                "1-0" -> {
                    map[f.whiteBotId] = w.copy(played = w.played + 1, wins = w.wins + 1, points = w.points + 1.0)
                    map[f.blackBotId] = b.copy(played = b.played + 1, losses = b.losses + 1)
                }
                "0-1" -> {
                    map[f.whiteBotId] = w.copy(played = w.played + 1, losses = w.losses + 1)
                    map[f.blackBotId] = b.copy(played = b.played + 1, wins = b.wins + 1, points = b.points + 1.0)
                }
                "1/2-1/2" -> {
                    map[f.whiteBotId] = w.copy(played = w.played + 1, draws = w.draws + 1, points = w.points + 0.5)
                    map[f.blackBotId] = b.copy(played = b.played + 1, draws = b.draws + 1, points = b.points + 0.5)
                }
            }
        }
        return map.values.sortedWith(
            compareByDescending<TournamentStandingRow> { it.points }
                .thenByDescending { it.wins }
                .thenBy { it.losses }
        )
    }

    // --- Engine Self-Tests & Stats Reset ---

    fun runEngineSelfTests() {
        if (_uiState.value.isRunningSelfTests) return
        _uiState.update { it.copy(isRunningSelfTests = true) }
        viewModelScope.launch {
            val results = withContext(Dispatchers.Default) { EngineSelfTest.runAll() }
            val passedCount = results.count { it.passed }
            _uiState.update {
                it.copy(
                    selfTestResults = results,
                    isRunningSelfTests = false,
                    snackbarMessage = "Engine Self-Tests: $passedCount / ${results.size} passed"
                )
            }
        }
    }

    fun resetAllStatistics() {
        stopAutoTournament()
        viewModelScope.launch(Dispatchers.IO) {
            repository.resetAllStatsAndHistory()
        }
        showMessage("All local match history, leaderboard, and tournament data cleared.")
    }

    override fun onCleared() {
        playbackJob?.cancel()
        autoTournamentJob?.cancel()
        screenAnalyzerController.cleanup()
        super.onCleared()
    }

    private data class MoveComputationBundle(
        val move: com.example.chess.engine.ChessMove,
        val san: String,
        val uci: String,
        val posAfter: ChessPosition,
        val openingInfo: com.example.chess.ai.OpeningInfo?,
        val classification: com.example.chess.ai.ClassificationResult,
        val postAnalysis: com.example.chess.ai.MultiPvAnalysis,
        val botTelemetry: SearchTelemetry
    )

    private data class FastSimResult(
        val outcome: GameOutcome,
        val movesSan: List<String>,
        val movesUci: List<String>,
        val opening: com.example.chess.ai.OpeningInfo?,
        val pgn: String,
        val durationMs: Long,
        val whiteAcpl: Double,
        val blackAcpl: Double,
        val whiteAcc: Double,
        val blackAcc: Double
    )
}
