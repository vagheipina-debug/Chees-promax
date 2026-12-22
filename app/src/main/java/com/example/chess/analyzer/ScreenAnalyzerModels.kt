package com.example.chess.analyzer

import com.example.chess.ai.BoardArrow
import com.example.chess.ai.MoveClassification
import com.example.chess.ai.PvLine
import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.PieceColor
import com.example.chess.uci.DeviceEngineDefaults
import com.example.chess.uci.DeviceEngineProfile
import com.example.chess.uci.EngineRuntimeStatus
import com.example.chess.uci.EngineTelemetrySnapshot
import com.example.chess.uci.StockfishEngineSettings
import com.example.chess.uci.StockfishProbeReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AnalyzerMode(val label: String, val subtitle: String) {
    LIVE_RECOGNITION("Live Screen", "MediaProjection & photo scan"),
    POSITION_ANALYSIS("Position", "FEN import, edit & deep eval"),
    PRACTICE("Practice", "Solve tactics with hints"),
    GAME_REVIEW("Game Review", "PGN import & blunder finder")
}

enum class CaptureServiceStatus(val label: String) {
    IDLE("IDLE"),
    REQUESTING("AWAITING CONSENT"),
    CAPTURING("SHARING LIVE"),
    PAUSED("PAUSED"),
    INTERRUPTED("INTERRUPTED"),
    ERROR("ERROR")
}

enum class TrackingStatus(val label: String) {
    IDLE("Tracking Idle"),
    ACTIVE("Tracking Active"),
    WAITING_STABLE("Waiting for Stable Frame"),
    CONFIRMED("Position Confirmed"),
    RESYNC_REQUIRED("Resync Required")
}

enum class EngineDepthPreset(
    val label: String,
    val maxDepth: Int,
    val timeBudgetMs: Long,
    val description: String
) {
    FAST("Fast (D2)", 2, 180L, "Instant scan & battery friendly"),
    BALANCED("Balanced (D3)", 3, 420L, "Recommended tactical depth"),
    STRONG("Strong (D4)", 4, 900L, "Deep candidate line calculation"),
    DEEP("Deep (D5)", 5, 1600L, "Maximum offline analysis strength")
}

data class SquareDetectionConfidence(
    val square: Int,
    val pieceCode: Int,
    val confidence: Float // 0f..1f
)

data class BoardBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left + 1).coerceAtLeast(0)
    val height: Int get() = (bottom - top + 1).coerceAtLeast(0)
}

data class PositionValidationResult(
    val isValid: Boolean,
    val whiteKings: Int,
    val blackKings: Int,
    val whitePieces: Int,
    val blackPieces: Int,
    val emptySquares: Int,
    val issues: List<String> = emptyList()
) {
    val totalPieces: Int get() = whitePieces + blackPieces
    val summary: String
        get() = if (isValid) "Valid ($totalPieces pieces)" else issues.firstOrNull() ?: "Invalid position"
}

data class BoardConfidenceBreakdown(
    val boundaryConfidence: Float = 0f,
    val squareConfidence: Float = 0f,
    val pieceConfidence: Float = 0f,
    val positionValid: Boolean = false
)

data class DetectedBoardResult(
    val detected: Boolean,
    val boardArray: IntArray, // 64 squares indexed rank*8+file (white bottom normalized)
    val fen: String,
    val bounds: BoardBounds?,
    val whiteOnBottom: Boolean,
    val overallConfidence: Float,
    val squareConfidences: List<SquareDetectionConfidence>,
    val boardThemeHint: String,
    val positionFingerprint: Long,
    val statusMessage: String,
    val confidenceBreakdown: BoardConfidenceBreakdown = BoardConfidenceBreakdown(),
    val validation: PositionValidationResult? = null,
    val isCacheHit: Boolean = false,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ScreenCaptureSnapshot(
    val status: CaptureServiceStatus = CaptureServiceStatus.IDLE,
    val frameCount: Long = 0L,
    val lastDetection: DetectedBoardResult? = null,
    val isStable: Boolean = true,
    val pendingChangeFrames: Int = 0,
    val trackingStatus: TrackingStatus = TrackingStatus.IDLE,
    val errorMessage: String? = null,
    val lastUpdatedMs: Long = 0L
)

/**
 * In-process bridge between MediaProjection ScreenCaptureService and Compose UI.
 * Never persists screenshots or transmits frame data off-device.
 */
object ScreenCaptureBridge {
    private val _snapshot = MutableStateFlow(ScreenCaptureSnapshot())
    val snapshot: StateFlow<ScreenCaptureSnapshot> = _snapshot.asStateFlow()

    /**
     * Tracks when Chess Bot Arena itself is visible so MediaProjection doesn't overwrite
     * a live external-app capture by scanning our own preview board and arrows.
     */
    @Volatile
    var isSelfAppForeground: Boolean = false

    fun update(transform: (ScreenCaptureSnapshot) -> ScreenCaptureSnapshot) {
        _snapshot.value = transform(_snapshot.value)
    }

    fun reset() {
        _snapshot.value = ScreenCaptureSnapshot()
    }
}

data class PracticePuzzle(
    val id: String,
    val title: String,
    val difficulty: String,
    val fen: String,
    val sideToMove: PieceColor,
    val prompt: String,
    val bestMoveUci: String,
    val bestMoveSan: String,
    val strongReason: String,
    val hint: String
)

data class PracticeFeedback(
    val playedSan: String,
    val isBest: Boolean,
    val message: String,
    val evalDeltaCp: Int
)

data class PgnReviewPly(
    val plyIndex: Int,
    val moveNumber: Int,
    val moverColor: PieceColor,
    val san: String,
    val uci: String,
    val move: ChessMove,
    val positionBefore: ChessPosition,
    val positionAfter: ChessPosition,
    val evalBeforeWhiteCp: Int,
    val evalAfterWhiteCp: Int,
    val bestMoveSan: String?,
    val bestMovePv: List<String>,
    val centipawnLoss: Int,
    val classification: MoveClassification,
    val explanation: String,
    val arrows: List<BoardArrow>
)

data class AnalyzerUiState(
    val mode: AnalyzerMode = AnalyzerMode.LIVE_RECOGNITION,
    val captureStatus: CaptureServiceStatus = CaptureServiceStatus.IDLE,
    val trackingStatus: TrackingStatus = TrackingStatus.IDLE,
    val capturedFrames: Long = 0L,
    val detectionStatus: String = "Ready — share screen or pick a board photo",
    val detectionConfidence: Float = 0f,
    val boundaryConfidence: Float = 0f,
    val squareConfidence: Float = 0f,
    val pieceConfidence: Float = 0f,
    val emptySquareCount: Int = 32,
    val pieceCount: Int = 32,
    val positionValid: Boolean = true,
    val validationIssues: List<String> = emptyList(),
    val boardThemeHint: String = "Not scanned",
    val whiteOnBottom: Boolean = true,
    val stablePositionConfirmed: Boolean = true,
    val pendingChangeFrames: Int = 0,
    val uncertainSquares: Set<Int> = emptySet(),
    val position: ChessPosition = ChessRules.initialPosition(),
    val fenInput: String = ChessRules.INITIAL_FEN,
    val outcome: GameOutcome = GameOutcome.Ongoing,
    val depthPreset: EngineDepthPreset = EngineDepthPreset.BALANCED,
    val customDepth: Int = 3,
    val isAnalyzing: Boolean = false,
    val engineStatus: String = "Initializing engine…",
    val evalWhiteCp: Int = 0,
    val mateInMovesWhite: Int? = null,
    val candidateLines: List<PvLine> = emptyList(),
    val arrows: List<BoardArrow> = emptyList(),
    val showArrows: Boolean = true,
    val arrowAnimNonce: Int = 0,
    val fairPlayDisableRecommendations: Boolean = false,
    val overlayPermissionGranted: Boolean = false,
    val overlayActive: Boolean = false,
    val overlayArrowEnabled: Boolean = true,
    val overlayShowBoardBox: Boolean = false,
    val overlayOpacity: Float = 0.90f,
    val boardFlipped: Boolean = false,
    // Manual board correction state
    val manualEditMode: Boolean = false,
    val selectedBrushPiece: Int = 0,
    // Practice Mode state
    val practiceIndex: Int = 0,
    val practiceSelectedSq: Int? = null,
    val practiceLegalTargets: Set<Int> = emptySet(),
    val practiceShowHint: Boolean = false,
    val practiceFeedback: PracticeFeedback? = null,
    val practiceSolvedCount: Int = 0,
    // PGN Game Review state
    val pgnInput: String = "",
    val isReviewingPgn: Boolean = false,
    val reviewProgressPct: Int = 0,
    val pgnReviewPlies: List<PgnReviewPly> = emptyList(),
    val pgnReviewActivePly: Int = 0,
    val pgnSummaryMessage: String? = null,
    // Stockfish 19 UCI engine integration state
    val stockfishSettings: StockfishEngineSettings = StockfishEngineSettings(),
    val deviceProfile: DeviceEngineProfile = DeviceEngineDefaults.computeSafeDefaults(4, 4096L, listOf("arm64-v8a")),
    val stockfishProbe: StockfishProbeReport? = null,
    val engineTelemetry: EngineTelemetrySnapshot = EngineTelemetrySnapshot(
        activeBackendName = "Probing…",
        isStockfishActive = false,
        status = EngineRuntimeStatus.IDLE,
        statusDetail = "Checking native Stockfish 19 & NNUE…"
    ),
    val showGplLicenseDialog: Boolean = false,
    val snackbarMessage: String? = null
) {
    val bestMoveLine: PvLine? get() = candidateLines.firstOrNull()
    val effectiveArrows: List<BoardArrow>
        get() = if (showArrows && !fairPlayDisableRecommendations && stockfishSettings.engineEnabled) arrows else emptyList()
}

data class OverlayPayload(
    val visible: Boolean = false,
    val bestMoveSan: String = "--",
    val evalText: String = "0.00",
    val statusLine: String = "Ready",
    val isCapturing: Boolean = false,
    val isPaused: Boolean = false,
    val fairPlayActive: Boolean = false,
    val arrowEnabled: Boolean = true,
    val showBoardBox: Boolean = false,
    val arrowOpacity: Float = 0.90f,
    val positionValid: Boolean = false,
    val whiteOnBottom: Boolean = true,
    val boardBounds: BoardBounds? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val arrows: List<BoardArrow> = emptyList(),
    val activeBackendLabel: String = "Engine"
)

enum class OverlayActionCommand {
    TOGGLE_ARROW,
    TOGGLE_BOX,
    STOP_ALL
}

object OverlayBridge {
    private val _payload = MutableStateFlow(OverlayPayload())
    val payload: StateFlow<OverlayPayload> = _payload.asStateFlow()

    /**
     * Real screen-pixel rectangle currently occupied by the floating controller panel.
     * Used to mask out our own panel pixels during chessboard detection so the panel
     * never breaks border checks or gets mistaken for chess pieces.
     */
    @Volatile
    var panelScreenRect: OverlayBoardRect? = null

    private val _commandCounter = MutableStateFlow(0L to (null as OverlayActionCommand?))
    val commandEvent: StateFlow<Pair<Long, OverlayActionCommand?>> = _commandCounter.asStateFlow()

    fun updatePayload(transform: (OverlayPayload) -> OverlayPayload) {
        _payload.value = transform(_payload.value)
    }

    fun emitCommand(cmd: OverlayActionCommand) {
        _commandCounter.value = (_commandCounter.value.first + 1L) to cmd
    }

    fun reset() {
        panelScreenRect = null
        _payload.value = OverlayPayload()
    }
}
