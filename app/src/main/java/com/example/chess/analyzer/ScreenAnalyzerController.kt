package com.example.chess.analyzer

import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings
import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow
import com.example.chess.ai.BotSearchResult
import com.example.chess.ai.ChessSearchEngine
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.SearchTelemetry
import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.chess.uci.DeviceEngineDefaults
import com.example.chess.uci.EngineBackendMode
import com.example.chess.uci.EngineRuntimeStatus
import com.example.chess.uci.EngineTelemetrySnapshot
import com.example.chess.uci.StockfishEngineSettings
import com.example.chess.uci.StockfishUciClient
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MVVM controller for the Screen Chess Analyzer.
 * Connects:
 * - ScreenCaptureBridge (live MediaProjection snapshots)
 * - ChessboardVisionDetector (screenshot/photo detection + FEN validation)
 * - Offline ChessSearchEngine (Multi-PV, arrows, eval, checkmate/draw detection)
 * - Optional OverlayArrowService (explicit user authorization only)
 * - Practice Mode & PGN Game Review workflows
 */
class ScreenAnalyzerController(
    private val scope: CoroutineScope,
    private val context: Context
) {
    private val engine = ChessSearchEngine()
    private val stockfishClient = StockfishUciClient()
    private var analysisJob: Job? = null
    private var reviewJob: Job? = null
    private var bridgeJob: Job? = null
    private var overlayCmdJob: Job? = null

    private val _state = MutableStateFlow(
        AnalyzerUiState(
            pgnInput = PgnReviewEngine.SAMPLE_OPERA_PGN.trim(),
            overlayPermissionGranted = Settings.canDrawOverlays(context)
        )
    )
    val state: StateFlow<AnalyzerUiState> = _state.asStateFlow()

    init {
        observeCaptureBridge()
        observeOverlayCommands()
        probeAndRestartEngine(autoAnalyzeAfter = true)
    }

    fun probeAndRestartEngine(autoAnalyzeAfter: Boolean = true) {
        analysisJob?.cancel()
        stockfishClient.shutdown()
        scope.launch {
            _state.update {
                it.copy(
                    engineTelemetry = it.engineTelemetry.copy(
                        status = EngineRuntimeStatus.INITIALIZING,
                        statusDetail = "Probing CPU ABI, libstockfish.so & NNUE integrity…"
                    )
                )
            }
            val (profile, probe) = withContext(Dispatchers.IO) {
                stockfishClient.probeDevice(context)
            }
            val clampedSettings = DeviceEngineDefaults.clampSettings(
                _state.value.stockfishSettings.copy(
                    cpuThreads = if (_state.value.stockfishProbe == null) profile.recommendedThreads else _state.value.stockfishSettings.cpuThreads,
                    hashMb = if (_state.value.stockfishProbe == null) profile.recommendedHashMb else _state.value.stockfishSettings.hashMb
                ),
                profile
            )

            var initOk = false
            var initError: String? = null
            if (probe.status == EngineRuntimeStatus.READY && probe.binaryPath != null) {
                val nnueFile = StockfishUciClient.resolveActiveNnueFile(context)
                val res = stockfishClient.initialize(File(probe.binaryPath), nnueFile, clampedSettings)
                if (res.isSuccess) {
                    initOk = true
                } else {
                    initError = res.exceptionOrNull()?.message ?: "Stockfish handshake failed."
                }
            }

            _state.update { cur ->
                val effectiveStatus = when {
                    !clampedSettings.engineEnabled -> EngineRuntimeStatus.DISABLED
                    initOk -> EngineRuntimeStatus.READY
                    initError != null -> EngineRuntimeStatus.ERROR
                    else -> probe.status
                }
                val backendName = when {
                    initOk -> stockfishClient.loadedEngineInfo.idName
                    clampedSettings.backendMode == EngineBackendMode.STOCKFISH_ONLY -> "Stockfish 19 (Unavailable)"
                    else -> "Built-in Kotlin Engine"
                }
                cur.copy(
                    deviceProfile = profile,
                    stockfishSettings = clampedSettings,
                    stockfishProbe = probe,
                    engineTelemetry = EngineTelemetrySnapshot(
                        activeBackendName = backendName,
                        isStockfishActive = initOk,
                        status = effectiveStatus,
                        statusDetail = initError ?: probe.detailMessage,
                        nnueStatus = if (initOk && stockfishClient.loadedEngineInfo.nnueLoadedConfirmed) {
                            "NNUE Verified"
                        } else {
                            probe.nnueVerification?.message ?: "NNUE Not Loaded"
                        },
                        restartCount = stockfishClient.crashRestartCount
                    ),
                    engineStatus = initError ?: probe.detailMessage
                )
            }
            if (autoAnalyzeAfter && clampedSettings.engineEnabled) {
                analyzeCurrentPosition()
            }
        }
    }

    fun updateStockfishSettings(newSettings: StockfishEngineSettings) {
        val clamped = DeviceEngineDefaults.clampSettings(newSettings, _state.value.deviceProfile)
        val prev = _state.value.stockfishSettings
        _state.update { it.copy(stockfishSettings = clamped) }
        if (!clamped.engineEnabled) {
            stopAnalysis()
            _state.update {
                it.copy(
                    arrows = emptyList(),
                    engineStatus = "Engine turned OFF by user.",
                    engineTelemetry = it.engineTelemetry.copy(
                        status = EngineRuntimeStatus.DISABLED,
                        statusDetail = "Engine turned OFF by user."
                    )
                )
            }
            return
        }
        if (clamped.backendMode != prev.backendMode || (!prev.engineEnabled && clamped.engineEnabled)) {
            probeAndRestartEngine(autoAnalyzeAfter = true)
        } else {
            analyzeCurrentPosition()
        }
    }

    fun stopAnalysis() {
        analysisJob?.cancel()
        analysisJob = null
        stockfishClient.stopAnalysis()
        _state.update {
            it.copy(
                isAnalyzing = false,
                engineStatus = "Analysis stopped.",
                engineTelemetry = it.engineTelemetry.copy(
                    status = if (it.stockfishSettings.engineEnabled) EngineRuntimeStatus.STOPPED else EngineRuntimeStatus.DISABLED,
                    statusDetail = "Analysis stopped."
                )
            )
        }
    }

    fun clearAnalysis() {
        analysisJob?.cancel()
        analysisJob = null
        stockfishClient.stopAnalysis()
        _state.update {
            it.copy(
                isAnalyzing = false,
                evalWhiteCp = 0,
                mateInMovesWhite = null,
                candidateLines = emptyList(),
                arrows = emptyList(),
                engineStatus = "Analysis cleared.",
                engineTelemetry = it.engineTelemetry.copy(
                    status = if (it.stockfishSettings.engineEnabled) EngineRuntimeStatus.READY else EngineRuntimeStatus.DISABLED,
                    bestMoveUci = null,
                    bestMoveSan = null,
                    evalWhiteCp = 0,
                    mateInMovesWhite = null,
                    depthReached = 0,
                    selDepth = 0,
                    nodesSearched = 0L,
                    nps = 0L,
                    hashFullPermille = 0,
                    candidateLines = emptyList(),
                    statusDetail = "Analysis cleared."
                )
            )
        }
    }

    fun setShowGplLicenseDialog(show: Boolean) {
        _state.update { it.copy(showGplLicenseDialog = show) }
    }

    fun loadGplNoticeText(): String = try {
        context.assets.open("STOCKFISH_GPL3_NOTICE.txt").bufferedReader().use { it.readText() }
    } catch (_: Throwable) {
        "Stockfish (master aa293168) is licensed under the GNU General Public License v3.0 (GPL-3.0). See https://www.gnu.org/licenses/gpl-3.0.txt and https://github.com/official-stockfish/Stockfish"
    }

    fun importStockfishBinary(uri: android.net.Uri) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = StockfishUciClient.customBinaryFile(context)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Could not open selected binary file.")
                    if (dest.length() < 64 * 1024L) {
                        dest.delete()
                        error("Selected file is too small to be a valid Stockfish binary.")
                    }
                    dest.setExecutable(true, true)
                    dest
                }
            }
            result.onSuccess { dest ->
                _state.update {
                    it.copy(
                        engineStatus = "Imported ${dest.name} (${dest.length() / 1024} KB). Re-probing…"
                    )
                }
                probeAndRestartEngine(autoAnalyzeAfter = true)
            }.onFailure { err ->
                showMessage("Binary import failed: ${err.message}")
            }
        }
    }

    fun importNnueFile(uri: android.net.Uri) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = StockfishUciClient.customNnueFile(context, DeviceEngineDefaults.DEFAULT_NNUE_FILENAME)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Could not open selected NNUE file.")
                    val check = com.example.chess.uci.NnueIntegrityVerifier.verifyFile(
                        dest,
                        DeviceEngineDefaults.DEFAULT_NNUE_SHA256_PREFIX
                    )
                    if (!check.isValid) {
                        dest.delete()
                        error(check.message)
                    }
                    check
                }
            }
            result.onSuccess { check ->
                _state.update {
                    it.copy(engineStatus = check.message)
                }
                probeAndRestartEngine(autoAnalyzeAfter = true)
            }.onFailure { err ->
                showMessage("NNUE import failed: ${err.message}")
            }
        }
    }

    private fun observeCaptureBridge() {
        bridgeJob?.cancel()
        bridgeJob = scope.launch {
            ScreenCaptureBridge.snapshot.collect { snap ->
                val det = snap.lastDetection
                val prevFen = _state.value.fenInput
                val validation = det?.validation
                val breakdown = det?.confidenceBreakdown
                _state.update { cur ->
                    val uncertain = det?.squareConfidences
                        ?.filter { it.confidence < 0.62f && it.pieceCode != PieceCode.EMPTY }
                        ?.map { it.square }
                        ?.toSet()
                        ?: emptySet()

                    cur.copy(
                        captureStatus = snap.status,
                        trackingStatus = snap.trackingStatus,
                        capturedFrames = snap.frameCount,
                        detectionStatus = snap.errorMessage ?: det?.statusMessage ?: cur.detectionStatus,
                        detectionConfidence = if (det != null && !det.isCacheHit) det.overallConfidence else cur.detectionConfidence,
                        boundaryConfidence = if (det != null && !det.isCacheHit) (breakdown?.boundaryConfidence ?: 0f) else cur.boundaryConfidence,
                        squareConfidence = if (det != null && !det.isCacheHit) (breakdown?.squareConfidence ?: 0f) else cur.squareConfidence,
                        pieceConfidence = if (det != null && !det.isCacheHit) (breakdown?.pieceConfidence ?: 0f) else cur.pieceConfidence,
                        emptySquareCount = validation?.emptySquares ?: cur.emptySquareCount,
                        pieceCount = validation?.totalPieces ?: cur.pieceCount,
                        positionValid = validation?.isValid ?: cur.positionValid,
                        validationIssues = validation?.issues ?: if (det != null && !det.isCacheHit) emptyList() else cur.validationIssues,
                        boardThemeHint = det?.boardThemeHint ?: cur.boardThemeHint,
                        whiteOnBottom = det?.whiteOnBottom ?: cur.whiteOnBottom,
                        stablePositionConfirmed = snap.isStable,
                        pendingChangeFrames = snap.pendingChangeFrames,
                        uncertainSquares = if (det != null && !det.isCacheHit) uncertain else cur.uncertainSquares
                    )
                }

                // Auto-load newly detected FEN ONLY when stability is confirmed AND position is strictly valid!
                if (_state.value.mode == AnalyzerMode.LIVE_RECOGNITION &&
                    snap.isStable && det != null && det.detected &&
                    !det.isCacheHit && det.validation?.isValid == true &&
                    det.fen.isNotBlank() && det.fen != prevFen
                ) {
                    applyDetectedFen(det.fen, autoAnalyze = true)
                }

                // Always keep the floating overlay panel & click-through arrows synced with latest capture state
                syncOverlayWithLatest()
            }
        }
    }

    private fun observeOverlayCommands() {
        overlayCmdJob?.cancel()
        overlayCmdJob = scope.launch {
            var lastSeenSeq = OverlayBridge.commandEvent.value.first
            OverlayBridge.commandEvent.collect { (seq, cmd) ->
                if (seq == lastSeenSeq || cmd == null) return@collect
                lastSeenSeq = seq
                when (cmd) {
                    OverlayActionCommand.TOGGLE_ARROW -> toggleOverlayArrow()
                    OverlayActionCommand.TOGGLE_BOX -> toggleOverlayBoardBox()
                    OverlayActionCommand.STOP_ALL -> {
                        _state.update { it.copy(overlayActive = false) }
                        OverlayBridge.updatePayload { it.copy(visible = false, arrows = emptyList()) }
                    }
                }
            }
        }
    }

    fun resyncLiveTracking() {
        ScreenCaptureService.sendAction(context, ScreenCaptureService.ACTION_RESYNC)
        showMessage("Resyncing live chessboard tracking...")
    }

    fun refreshOverlayPermission() {
        val granted = Settings.canDrawOverlays(context)
        _state.update { it.copy(overlayPermissionGranted = granted) }
        if (!granted && _state.value.overlayActive) {
            OverlayArrowService.hide(context)
            _state.update { it.copy(overlayActive = false) }
        }
    }

    fun toggleOverlayDisplay() {
        val granted = Settings.canDrawOverlays(context)
        if (!granted) {
            _state.update {
                it.copy(
                    overlayPermissionGranted = false,
                    snackbarMessage = "Grant 'Display over other apps' first — analysis stays in-app otherwise."
                )
            }
            return
        }
        val nextActive = !_state.value.overlayActive
        _state.update { it.copy(overlayActive = nextActive) }
        if (nextActive) {
            syncOverlayWithLatest()
            val s = _state.value
            val best = if (s.fairPlayDisableRecommendations) "HIDDEN" else (s.bestMoveLine?.firstMoveSan ?: "--")
            val eval = if (s.fairPlayDisableRecommendations) "GUARD" else MoveAnalyzer.formatEval(s.evalWhiteCp, s.mateInMovesWhite)
            OverlayArrowService.showOrUpdate(context, best, eval)
        } else {
            OverlayBridge.updatePayload { it.copy(visible = false, arrows = emptyList()) }
            OverlayArrowService.hide(context)
        }
    }

    fun toggleOverlayArrow() {
        _state.update { it.copy(overlayArrowEnabled = !it.overlayArrowEnabled) }
        syncOverlayWithLatest()
    }

    fun toggleOverlayBoardBox() {
        _state.update { it.copy(overlayShowBoardBox = !it.overlayShowBoardBox) }
        syncOverlayWithLatest()
    }

    fun setOverlayOpacity(opacity: Float) {
        _state.update { it.copy(overlayOpacity = opacity.coerceIn(0.35f, 1.0f)) }
        syncOverlayWithLatest()
    }

    fun setMode(mode: AnalyzerMode) {
        _state.update { cur ->
            val next = cur.copy(mode = mode, manualEditMode = false, practiceSelectedSq = null, practiceLegalTargets = emptySet())
            if (mode == AnalyzerMode.PRACTICE) {
                val puz = PgnReviewEngine.practicePuzzles[cur.practiceIndex]
                val pos = ChessRules.fromFen(puz.fen)
                next.copy(
                    position = pos,
                    fenInput = puz.fen,
                    outcome = ChessRules.evaluateOutcome(pos, mapOf(pos.zobristKey to 1), false),
                    practiceShowHint = false,
                    practiceFeedback = null,
                    arrows = emptyList()
                )
            } else {
                next
            }
        }
        if (mode == AnalyzerMode.POSITION_ANALYSIS || mode == AnalyzerMode.LIVE_RECOGNITION) {
            analyzeCurrentPosition()
        }
    }

    fun setDepthPreset(preset: EngineDepthPreset) {
        _state.update { it.copy(depthPreset = preset, customDepth = preset.maxDepth) }
        analyzeCurrentPosition()
    }

    fun setCustomDepth(depth: Int) {
        val clamped = depth.coerceIn(1, 5)
        _state.update { it.copy(customDepth = clamped) }
        analyzeCurrentPosition()
    }

    fun toggleShowArrows() {
        _state.update { it.copy(showArrows = !it.showArrows, arrowAnimNonce = it.arrowAnimNonce + 1) }
    }

    fun toggleFlipBoard() {
        _state.update { it.copy(boardFlipped = !it.boardFlipped) }
    }

    fun toggleFairPlayGuard(enabled: Boolean) {
        if (enabled) {
            analysisJob?.cancel()
            analysisJob = null
            stockfishClient.stopAnalysis()
            OverlayBridge.updatePayload { it.copy(fairPlayActive = true, arrows = emptyList()) }
        } else {
            OverlayBridge.updatePayload { it.copy(fairPlayActive = false) }
        }
        _state.update {
            it.copy(
                fairPlayDisableRecommendations = enabled,
                isAnalyzing = if (enabled) false else it.isAnalyzing,
                arrows = if (enabled) emptyList() else it.arrows,
                candidateLines = if (enabled) emptyList() else it.candidateLines,
                evalWhiteCp = if (enabled) 0 else it.evalWhiteCp,
                mateInMovesWhite = if (enabled) null else it.mateInMovesWhite,
                engineStatus = if (enabled) "Paused — Fair-Play Guard Active" else it.engineStatus,
                engineTelemetry = if (enabled) {
                    it.engineTelemetry.copy(
                        status = EngineRuntimeStatus.STOPPED,
                        bestMoveUci = null,
                        bestMoveSan = null,
                        evalWhiteCp = 0,
                        mateInMovesWhite = null,
                        depthReached = 0,
                        selDepth = 0,
                        nodesSearched = 0L,
                        nps = 0L,
                        hashFullPermille = 0,
                        candidateLines = emptyList(),
                        statusDetail = "Live recommendations hidden while Fair-Play Guard is active."
                    )
                } else it.engineTelemetry,
                snackbarMessage = if (enabled) {
                    "Fair-play guard ON: all live recommendations, arrows & eval hidden."
                } else {
                    "Fair-play guard OFF: permitted analysis & practice restored."
                }
            )
        }
        if (!enabled) {
            analyzeCurrentPosition()
        }
    }

    fun clearSnackbar() {
        _state.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _state.update { it.copy(snackbarMessage = msg) }
    }

    // --- Live Screen / Photo Detection ---

    fun scanPickedBitmap(bitmap: Bitmap) {
        scope.launch {
            _state.update { it.copy(detectionStatus = "Scanning selected image locally...") }
            val result = withContext(Dispatchers.Default) {
                ChessboardVisionDetector.analyzeBitmap(
                    bitmap = bitmap,
                    activeSideHint = _state.value.position.sideToMove
                )
            }
            if (!result.detected) {
                _state.update {
                    it.copy(
                        detectionStatus = result.statusMessage,
                        detectionConfidence = 0f,
                        snackbarMessage = result.statusMessage
                    )
                }
                return@launch
            }
            val uncertain = result.squareConfidences
                .filter { it.confidence < 0.62f && it.pieceCode != PieceCode.EMPTY }
                .map { it.square }
                .toSet()
            val v = result.validation
            val bd = result.confidenceBreakdown

            _state.update {
                it.copy(
                    detectionStatus = result.statusMessage,
                    detectionConfidence = result.overallConfidence,
                    boundaryConfidence = bd.boundaryConfidence,
                    squareConfidence = bd.squareConfidence,
                    pieceConfidence = bd.pieceConfidence,
                    emptySquareCount = v?.emptySquares ?: 0,
                    pieceCount = v?.totalPieces ?: 0,
                    positionValid = v?.isValid ?: false,
                    validationIssues = v?.issues ?: emptyList(),
                    boardThemeHint = result.boardThemeHint,
                    whiteOnBottom = result.whiteOnBottom,
                    boardFlipped = !result.whiteOnBottom,
                    uncertainSquares = uncertain,
                    trackingStatus = if (v?.isValid == true) TrackingStatus.CONFIRMED else TrackingStatus.RESYNC_REQUIRED
                )
            }
            if (v?.isValid == true && result.fen.isNotBlank()) {
                applyDetectedFen(result.fen, autoAnalyze = true)
                showMessage("Valid board detected (${(result.overallConfidence * 100).toInt()}% confidence).")
            } else {
                showMessage("Position rejected as uncertain/invalid — tap Edit to correct squares.")
            }
        }
    }

    fun onPermissionCancelled() {
        ScreenCaptureBridge.update {
            it.copy(
                status = CaptureServiceStatus.IDLE,
                errorMessage = "Screen sharing permission was cancelled."
            )
        }
        showMessage("Screen sharing cancelled. You can also import a board screenshot.")
    }

    // --- Position Import & Manual Board Correction ---

    fun updateFenDraft(text: String) {
        _state.update { it.copy(fenInput = text) }
    }

    fun importFen(fenText: String = _state.value.fenInput) {
        applyDetectedFen(fenText.trim(), autoAnalyze = true)
    }

    private fun applyDetectedFen(fen: String, autoAnalyze: Boolean) {
        val parsed = try {
            ChessRules.fromFen(fen)
        } catch (t: Throwable) {
            showMessage("Invalid FEN: ${t.message ?: "check format"}")
            return
        }
        val outcome = ChessRules.evaluateOutcome(parsed, mapOf(parsed.zobristKey to 1), claimThreefoldAndFifty = false)
        _state.update {
            it.copy(
                position = parsed,
                fenInput = ChessRules.toFen(parsed),
                outcome = outcome,
                arrowAnimNonce = it.arrowAnimNonce + 1
            )
        }
        if (autoAnalyze) analyzeCurrentPosition()
    }

    fun toggleManualEditMode() {
        _state.update { it.copy(manualEditMode = !it.manualEditMode) }
    }

    fun selectBrushPiece(pieceCode: Int) {
        _state.update { it.copy(selectedBrushPiece = pieceCode) }
    }

    fun onEditSquareTap(sq: Int) {
        val cur = _state.value
        if (!cur.manualEditMode) return
        val newBoard = cur.position.board.copyOf()
        newBoard[sq] = cur.selectedBrushPiece
        val updatedPos = rebuildPositionWithBoard(newBoard, cur.position.sideToMove)
        val fen = ChessRules.toFen(updatedPos)
        _state.update {
            it.copy(
                position = updatedPos,
                fenInput = fen,
                uncertainSquares = it.uncertainSquares - sq,
                outcome = ChessRules.evaluateOutcome(updatedPos, mapOf(updatedPos.zobristKey to 1), false)
            )
        }
        analyzeCurrentPosition()
    }

    fun toggleSideToMove() {
        val cur = _state.value
        val nextSide = cur.position.sideToMove.opposite()
        val updated = rebuildPositionWithBoard(cur.position.board.copyOf(), nextSide)
        _state.update {
            it.copy(
                position = updated,
                fenInput = ChessRules.toFen(updated),
                outcome = ChessRules.evaluateOutcome(updated, mapOf(updated.zobristKey to 1), false)
            )
        }
        analyzeCurrentPosition()
    }

    private fun rebuildPositionWithBoard(board: IntArray, side: PieceColor): ChessPosition {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0 until 8) {
                val p = board[(rank shl 3) or file]
                if (p == PieceCode.EMPTY) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(PieceCode.toFenChar(p))
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(if (side == PieceColor.WHITE) " w - - 0 1" else " b - - 0 1")
        return ChessRules.fromFen(sb.toString())
    }

    // --- Offline Multi-PV Chess Engine Analysis ---

    fun analyzeCurrentPosition() {
        val cur = _state.value
        val cfg = cur.stockfishSettings
        if (!cfg.engineEnabled) {
            _state.update {
                it.copy(
                    isAnalyzing = false,
                    arrows = emptyList(),
                    engineStatus = "Engine OFF",
                    engineTelemetry = it.engineTelemetry.copy(status = EngineRuntimeStatus.DISABLED, statusDetail = "Engine turned OFF")
                )
            }
            return
        }
        if (cur.fairPlayDisableRecommendations) {
            _state.update {
                it.copy(
                    isAnalyzing = false,
                    engineStatus = "Paused (Rated / Competitive Fair-Play Guard)"
                )
            }
            return
        }

        analysisJob?.cancel()
        val pos = cur.position
        val fen = ChessRules.toFen(pos)
        val outcome = ChessRules.evaluateOutcome(pos, mapOf(pos.zobristKey to 1), false)
        if (outcome.isTerminal) {
            _state.update {
                it.copy(
                    isAnalyzing = false,
                    outcome = outcome,
                    engineStatus = "${outcome.title} — ${outcome.detail}",
                    candidateLines = emptyList(),
                    arrows = emptyList()
                )
            }
            return
        }

        val useStockfish = cfg.backendMode != EngineBackendMode.BUILTIN_OFFLINE && stockfishClient.isRunning
        if (cfg.backendMode == EngineBackendMode.STOCKFISH_ONLY && !useStockfish) {
            val detail = cur.stockfishProbe?.detailMessage ?: "Native Stockfish 19 binary or NNUE missing."
            _state.update {
                it.copy(
                    isAnalyzing = false,
                    arrows = emptyList(),
                    candidateLines = emptyList(),
                    engineStatus = "Stockfish 19 unavailable — $detail",
                    engineTelemetry = it.engineTelemetry.copy(
                        isStockfishActive = false,
                        activeBackendName = "Stockfish 19 (Unavailable)",
                        status = cur.stockfishProbe?.status ?: EngineRuntimeStatus.UNAVAILABLE_MISSING_BINARY,
                        statusDetail = detail
                    )
                )
            }
            return
        }

        if (useStockfish) {
            _state.update {
                it.copy(
                    isAnalyzing = true,
                    engineStatus = "Stockfish 19 NNUE analyzing (D${cfg.analysisDepth}, ${cfg.cpuThreads}T, ${cfg.hashMb}MB)…"
                )
            }
            analysisJob = scope.launch {
                val result = stockfishClient.analyzeFen(fen, cfg) { liveSnap ->
                    val liveArrows = stockfishClient.buildArrowsFromPv(liveSnap.candidateLines)
                    _state.update { stateNow ->
                        stateNow.copy(
                            isAnalyzing = liveSnap.status == EngineRuntimeStatus.ANALYZING,
                            outcome = outcome,
                            evalWhiteCp = liveSnap.evalWhiteCp,
                            mateInMovesWhite = liveSnap.mateInMovesWhite,
                            candidateLines = liveSnap.candidateLines,
                            arrows = liveArrows,
                            arrowAnimNonce = stateNow.arrowAnimNonce + 1,
                            engineTelemetry = liveSnap,
                            engineStatus = "${liveSnap.activeBackendName} • D${liveSnap.depthReached} • ${liveSnap.nps} nps"
                        )
                    }
                }
                if (result.isFailure) {
                    val err = result.exceptionOrNull()?.message ?: "Stockfish search failed."
                    _state.update {
                        it.copy(
                            isAnalyzing = false,
                            engineStatus = "Stockfish error: $err",
                            engineTelemetry = it.engineTelemetry.copy(
                                status = EngineRuntimeStatus.CRASHED,
                                statusDetail = err,
                                restartCount = stockfishClient.crashRestartCount
                            )
                        )
                    }
                } else {
                    syncOverlayWithLatest()
                }
            }
            return
        }

        // Built-in offline Kotlin fallback (clearly labeled as Built-in Kotlin Engine, never as Stockfish)
        val depth = cur.customDepth.coerceIn(1, 5)
        val budget = if (cfg.infiniteAnalysis) {
            3_000L
        } else {
            minOf(cfg.thinkingTimeMs, (cur.depthPreset.timeBudgetMs * (depth / cur.depthPreset.maxDepth.toFloat())).toLong().coerceIn(140L, 2_500L))
        }

        _state.update {
            it.copy(
                isAnalyzing = true,
                engineStatus = "Built-in Kotlin Engine analyzing depth $depth…"
            )
        }

        analysisJob = scope.launch {
            try {
                val analysis = withContext(Dispatchers.Default) {
                    engine.analyzePositionMultiPv(
                        pos = pos,
                        maxDepth = depth,
                        timeBudgetMs = budget,
                        multiPvCount = cfg.multiPvCount.coerceIn(1, 5)
                    )
                }
                val nps = if (analysis.telemetry.elapsedMs > 0L) {
                    (analysis.telemetry.nodesSearched * 1000L) / analysis.telemetry.elapsedMs
                } else 0L
                _state.update { stateNow ->
                    stateNow.copy(
                        isAnalyzing = false,
                        outcome = outcome,
                        evalWhiteCp = analysis.bestScoreWhiteCp,
                        mateInMovesWhite = analysis.bestMateInMoves,
                        candidateLines = analysis.lines,
                        arrows = analysis.arrows,
                        arrowAnimNonce = stateNow.arrowAnimNonce + 1,
                        engineTelemetry = stateNow.engineTelemetry.copy(
                            activeBackendName = "Built-in Kotlin Engine",
                            isStockfishActive = false,
                            status = EngineRuntimeStatus.READY,
                            bestMoveUci = analysis.lines.firstOrNull()?.firstMove?.toUci(),
                            bestMoveSan = analysis.lines.firstOrNull()?.firstMoveSan,
                            evalWhiteCp = analysis.bestScoreWhiteCp,
                            mateInMovesWhite = analysis.bestMateInMoves,
                            depthReached = analysis.telemetry.depthReached,
                            selDepth = analysis.telemetry.depthReached,
                            nodesSearched = analysis.telemetry.nodesSearched,
                            nps = nps,
                            elapsedMs = analysis.telemetry.elapsedMs,
                            candidateLines = analysis.lines
                        ),
                        engineStatus = "Built-in Kotlin • D${analysis.telemetry.depthReached} • ${analysis.telemetry.nodesSearched} nodes • ${analysis.telemetry.elapsedMs}ms"
                    )
                }
                syncOverlayWithLatest()
            } catch (_: CancellationException) {
                // Normal replacement
            }
        }
    }

    private fun syncOverlayWithLatest() {
        val s = _state.value
        val snap = ScreenCaptureBridge.snapshot.value
        val det = snap.lastDetection
        val valid = det?.detected == true && (det.validation?.isValid == true)
        val best = if (s.fairPlayDisableRecommendations) "HIDDEN" else (s.bestMoveLine?.firstMoveSan ?: "--")
        val eval = if (s.fairPlayDisableRecommendations) "GUARD" else MoveAnalyzer.formatEval(s.evalWhiteCp, s.mateInMovesWhite)
        val statusText = when {
            s.fairPlayDisableRecommendations -> "Fair-Play Guard ON"
            snap.status == CaptureServiceStatus.PAUSED -> "Paused"
            snap.status != CaptureServiceStatus.CAPTURING -> "Start screen share for live arrow"
            !valid -> det?.statusMessage ?: "Waiting for valid 8×8 board"
            !s.stablePositionConfirmed -> "Confirming change (${s.pendingChangeFrames}/2)…"
            else -> "${s.pieceCount} pcs • ${s.trackingStatus.label}"
        }
        val activeArrows = if (!s.fairPlayDisableRecommendations && s.overlayArrowEnabled && snap.status == CaptureServiceStatus.CAPTURING && valid && s.stablePositionConfirmed && s.stockfishSettings.engineEnabled) {
            s.arrows
        } else {
            emptyList()
        }

        OverlayBridge.updatePayload {
            it.copy(
                visible = s.overlayActive && s.overlayPermissionGranted,
                bestMoveSan = best,
                evalText = eval,
                statusLine = statusText,
                isCapturing = snap.status == CaptureServiceStatus.CAPTURING,
                isPaused = snap.status == CaptureServiceStatus.PAUSED,
                fairPlayActive = s.fairPlayDisableRecommendations,
                arrowEnabled = s.overlayArrowEnabled,
                showBoardBox = s.overlayShowBoardBox,
                arrowOpacity = s.overlayOpacity,
                positionValid = valid,
                whiteOnBottom = det?.whiteOnBottom ?: s.whiteOnBottom,
                boardBounds = det?.bounds,
                frameWidth = det?.frameWidth ?: 0,
                frameHeight = det?.frameHeight ?: 0,
                arrows = activeArrows,
                activeBackendLabel = s.engineTelemetry.activeBackendName
            )
        }
    }

    // --- Practice Mode ---

    fun selectPracticePuzzle(index: Int) {
        val clamped = index.coerceIn(0, PgnReviewEngine.practicePuzzles.lastIndex)
        val puz = PgnReviewEngine.practicePuzzles[clamped]
        val pos = ChessRules.fromFen(puz.fen)
        _state.update {
            it.copy(
                practiceIndex = clamped,
                position = pos,
                fenInput = puz.fen,
                outcome = ChessRules.evaluateOutcome(pos, mapOf(pos.zobristKey to 1), false),
                practiceSelectedSq = null,
                practiceLegalTargets = emptySet(),
                practiceShowHint = false,
                practiceFeedback = null,
                arrows = emptyList()
            )
        }
    }

    fun revealPracticeHint() {
        val puz = PgnReviewEngine.practicePuzzles[_state.value.practiceIndex]
        val pos = _state.value.position
        val mv = ChessRules.generateLegalMoves(pos).firstOrNull { it.toUci() == puz.bestMoveUci }
        val hintArrows = if (mv != null && !_state.value.fairPlayDisableRecommendations) {
            listOf(BoardArrow(mv.from, mv.to, ArrowType.BEST, puz.bestMoveSan))
        } else {
            emptyList()
        }
        _state.update {
            it.copy(
                practiceShowHint = true,
                arrows = hintArrows,
                arrowAnimNonce = it.arrowAnimNonce + 1
            )
        }
    }

    fun onPracticeSquareTap(sq: Int) {
        val cur = _state.value
        if (cur.mode != AnalyzerMode.PRACTICE) return
        val pos = cur.position
        val selected = cur.practiceSelectedSq
        val legal = ChessRules.generateLegalMoves(pos)

        if (selected != null && sq in cur.practiceLegalTargets) {
            val mv = legal.firstOrNull { it.from == selected && it.to == sq } ?: return
            evaluatePracticeMove(mv, legal)
            return
        }

        val piece = pos.board[sq]
        if (PieceCode.colorOf(piece) == pos.sideToMove) {
            val targets = legal.filter { it.from == sq }.map { it.to }.toSet()
            _state.update { it.copy(practiceSelectedSq = sq, practiceLegalTargets = targets) }
        } else {
            _state.update { it.copy(practiceSelectedSq = null, practiceLegalTargets = emptySet()) }
        }
    }

    private fun evaluatePracticeMove(move: ChessMove, legal: List<ChessMove>) {
        val cur = _state.value
        val puz = PgnReviewEngine.practicePuzzles[cur.practiceIndex]
        val san = ChessRules.toSan(cur.position, move, legal)
        val next = ChessRules.makeMove(cur.position, move)

        scope.launch {
            val pre = withContext(Dispatchers.Default) {
                engine.analyzePositionMultiPv(cur.position, maxDepth = 2, timeBudgetMs = 120L, multiPvCount = 2)
            }
            val post = withContext(Dispatchers.Default) {
                engine.analyzePositionMultiPv(next, maxDepth = 2, timeBudgetMs = 100L, multiPvCount = 1)
            }
            val sign = if (cur.position.sideToMove == PieceColor.WHITE) 1 else -1
            val delta = (post.bestScoreWhiteCp * sign) - (pre.bestScoreWhiteCp * sign)
            val fb = PgnReviewEngine.explainPracticeAttempt(puz, san, move.toUci(), delta)

            _state.update {
                it.copy(
                    practiceSelectedSq = null,
                    practiceLegalTargets = emptySet(),
                    practiceFeedback = fb,
                    practiceSolvedCount = if (fb.isBest) it.practiceSolvedCount + 1 else it.practiceSolvedCount,
                    arrows = if (fb.isBest) listOf(BoardArrow(move.from, move.to, ArrowType.BEST, san)) else emptyList(),
                    arrowAnimNonce = it.arrowAnimNonce + 1
                )
            }
        }
    }

    // --- PGN Game Review ---

    fun updatePgnInput(text: String) {
        _state.update { it.copy(pgnInput = text) }
    }

    fun runPgnReview() {
        val text = _state.value.pgnInput.trim()
        if (text.isEmpty()) {
            showMessage("Paste a PGN game first.")
            return
        }
        reviewJob?.cancel()
        _state.update {
            it.copy(isReviewingPgn = true, reviewProgressPct = 0, pgnSummaryMessage = "Parsing and analyzing game offline...")
        }
        reviewJob = scope.launch {
            val plies = withContext(Dispatchers.Default) {
                PgnReviewEngine.reviewPgnGame(
                    pgnText = text,
                    analysisDepth = _state.value.customDepth.coerceIn(1, 3),
                    onProgressPct = { pct -> _state.update { it.copy(reviewProgressPct = pct) } }
                )
            }
            if (plies.isEmpty()) {
                _state.update {
                    it.copy(
                        isReviewingPgn = false,
                        pgnSummaryMessage = "Could not parse valid moves from PGN."
                    )
                }
                return@launch
            }
            val mistakes = plies.count { it.classification.name == "MISTAKE" }
            val blunders = plies.count { it.classification.name == "BLUNDER" }
            val firstPly = plies.first()
            _state.update {
                it.copy(
                    isReviewingPgn = false,
                    reviewProgressPct = 100,
                    pgnReviewPlies = plies,
                    pgnReviewActivePly = 1,
                    position = firstPly.positionAfter,
                    fenInput = ChessRules.toFen(firstPly.positionAfter),
                    evalWhiteCp = firstPly.evalAfterWhiteCp,
                    arrows = firstPly.arrows,
                    arrowAnimNonce = it.arrowAnimNonce + 1,
                    pgnSummaryMessage = "Analyzed ${plies.size} plies • $mistakes mistakes • $blunders blunders"
                )
            }
        }
    }

    fun jumpToReviewPly(plyOneBased: Int) {
        val plies = _state.value.pgnReviewPlies
        if (plies.isEmpty()) return
        val clamped = plyOneBased.coerceIn(1, plies.size)
        val rec = plies[clamped - 1]
        _state.update {
            it.copy(
                pgnReviewActivePly = clamped,
                position = rec.positionAfter,
                fenInput = ChessRules.toFen(rec.positionAfter),
                evalWhiteCp = rec.evalAfterWhiteCp,
                arrows = rec.arrows,
                arrowAnimNonce = it.arrowAnimNonce + 1
            )
        }
    }

    /**
     * Allows apex bots (e.g. The Dipanshu 3000+ Elo) to query the native Stockfish
     * binary when installed and the Screen Analyzer isn't actively running.
     */
    suspend fun requestBestMove(
        position: ChessPosition,
        budgetMs: Long
    ): BotSearchResult? {
        if (!stockfishClient.isRunning || analysisJob?.isActive == true) return null
        val cur = _state.value
        val cfg = cur.stockfishSettings
        if (!cfg.engineEnabled || cfg.backendMode == EngineBackendMode.BUILTIN_OFFLINE) return null

        val legalMoves = ChessRules.generateLegalMoves(position)
        if (legalMoves.isEmpty()) return null

        val fen = ChessRules.toFen(position)
        val searchCfg = cfg.copy(
            infiniteAnalysis = false,
            thinkingTimeMs = budgetMs.coerceIn(100L, 5000L),
            skillLevel = 20,
            multiPvCount = 1
        )
        val result = stockfishClient.analyzeFen(fen, searchCfg) {}
        val snap = result.getOrNull() ?: return null
        val bestUci = snap.bestMoveUci ?: return null
        val move = legalMoves.firstOrNull { it.toUci() == bestUci } ?: return null
        return BotSearchResult(
            move = move,
            scoreWhiteCp = snap.evalWhiteCp,
            mateInPlies = snap.mateInMovesWhite?.let { it * 2 },
            wasBookMove = false,
            telemetry = SearchTelemetry(
                depthReached = snap.depthReached,
                nodesSearched = snap.nodesSearched,
                elapsedMs = snap.elapsedMs,
                nodesPerSecond = snap.nps
            )
        )
    }

    fun cleanup() {
        analysisJob?.cancel()
        reviewJob?.cancel()
        bridgeJob?.cancel()
        overlayCmdJob?.cancel()
        stockfishClient.shutdown()
        OverlayBridge.reset()
        OverlayArrowService.hide(context)
    }
}
