package com.example.viewmodel

import com.example.chess.ai.BoardArrow
import com.example.chess.ai.BotCatalog
import com.example.chess.ai.BotProfile
import com.example.chess.ai.MoveClassification
import com.example.chess.ai.OpeningInfo
import com.example.chess.ai.PvLine
import com.example.chess.ai.SearchTelemetry
import com.example.chess.data.ArenaSettings
import com.example.chess.data.BotStatsEntity
import com.example.chess.data.HeadToHeadEntity
import com.example.chess.data.MatchHistoryEntity
import com.example.chess.data.TournamentEntity
import com.example.chess.data.TournamentFixtureEntity
import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.GamePhase
import com.example.chess.engine.PieceColor
import com.example.chess.engine.SelfTestCaseResult
import com.example.ui.board.EvalGraphPoint

enum class ArenaTab(val label: String) {
    HOME("Home"),
    BOT_VS_BOT("Bot vs Bot"),
    HUMAN_VS_BOT("vs Bot"),
    FRIENDS_MULTIPLAYER("Friends"),
    TOURNAMENT("Cup"),
    SCREEN_ANALYZER("Analyzer"),
    GEMINI_COACH("AI Coach"),
    HISTORY("History"),
    SETTINGS("Settings")
}

enum class ArenaAnalysisTab(val label: String) {
    MOVES("Moves"),
    ANALYSIS("Multi-PV"),
    GRAPH("Graph"),
    STATS("Stats")
}

enum class MatchPlaybackStatus(val label: String) {
    READY("READY"),
    RUNNING("LIVE"),
    PAUSED("PAUSED"),
    REVIEWING("REVIEW"),
    FINISHED("FINISHED")
}

data class MoveRecord(
    val ply: Int,
    val moveNumber: Int,
    val moverColor: PieceColor,
    val move: ChessMove,
    val san: String,
    val uci: String,
    val fenAfter: String,
    val positionAfter: ChessPosition,
    val evalBeforeWhiteCp: Int,
    val evalAfterWhiteCp: Int,
    val mateInMovesWhite: Int?,
    val centipawnLoss: Int,
    val classification: MoveClassification,
    val commentary: String,
    val pvLines: List<PvLine>,
    val arrows: List<BoardArrow>,
    val openingInfo: OpeningInfo?,
    val telemetry: SearchTelemetry,
    val capturedPiece: Int
)

data class SideMatchStats(
    val accuracyPct: Double = 100.0,
    val acpl: Double = 0.0,
    val totalMoves: Int = 0,
    val brilliants: Int = 0,
    val greats: Int = 0,
    val bests: Int = 0,
    val books: Int = 0,
    val goods: Int = 0,
    val inaccuracies: Int = 0,
    val mistakes: Int = 0,
    val blunders: Int = 0,
    val capturedPieces: List<Int> = emptyList()
)

data class TournamentStandingRow(
    val bot: BotProfile,
    val played: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val points: Double
)

data class ArenaUiState(
    val selectedTab: ArenaTab = ArenaTab.HOME,
    val selectedAnalysisTab: ArenaAnalysisTab = ArenaAnalysisTab.MOVES,
    val whiteBot: BotProfile = BotCatalog.GRANDMASTER,
    val blackBot: BotProfile = BotCatalog.TACTICIAN,
    val playbackStatus: MatchPlaybackStatus = MatchPlaybackStatus.READY,
    val outcome: GameOutcome = GameOutcome.Ongoing,
    val livePosition: ChessPosition = ChessRules.initialPosition(),
    val moveRecords: List<MoveRecord> = emptyList(),
    val reviewPly: Int? = null, // null = live ply; 0 = initial board; 1..N = moveRecords[ply-1]
    val classificationFilter: MoveClassification? = null,
    val boardFlipped: Boolean = false,
    val isFullscreen: Boolean = false,
    val isEngineThinking: Boolean = false,
    val animationNonce: Int = 0,
    val matchStartTimeMs: Long = 0L,
    val matchDurationMs: Long = 0L,
    val whiteStats: SideMatchStats = SideMatchStats(),
    val blackStats: SideMatchStats = SideMatchStats(),
    val liveTelemetry: SearchTelemetry = SearchTelemetry(0, 0, 0, 0),
    val livePvLines: List<PvLine> = emptyList(),
    val liveArrows: List<BoardArrow> = emptyList(),
    val liveOpening: OpeningInfo? = null,
    val liveEvalWhiteCp: Int = 0,
    val liveMateWhite: Int? = null,
    val liveCommentary: String = "Featured battle ready: Grandmaster Engine vs Aggressive Tactician. Press Start or Step to spectate.",
    val settings: ArenaSettings = ArenaSettings(),
    val showMatchupSheet: Boolean = false,
    val showEndModal: Boolean = false,
    val savedHistory: List<MatchHistoryEntity> = emptyList(),
    val careerBotStats: Map<String, BotStatsEntity> = emptyMap(),
    val headToHeadStats: List<HeadToHeadEntity> = emptyList(),
    val tournaments: List<TournamentEntity> = emptyList(),
    val activeTournamentId: Long? = null,
    val activeTournamentFixtures: List<TournamentFixtureEntity> = emptyList(),
    val activeFixtureInArena: TournamentFixtureEntity? = null,
    val isAutoTournamentRunning: Boolean = false,
    val selfTestResults: List<SelfTestCaseResult> = emptyList(),
    val isRunningSelfTests: Boolean = false,
    val snackbarMessage: String? = null
) {
    val isInReviewMode: Boolean get() = reviewPly != null
    val activePly: Int get() = reviewPly ?: moveRecords.size
    val hasActiveBotVsBot: Boolean get() = !outcome.isTerminal && moveRecords.isNotEmpty()

    val displayedMoveRecord: MoveRecord?
        get() = when {
            activePly <= 0 -> null
            activePly <= moveRecords.size -> moveRecords[activePly - 1]
            else -> moveRecords.lastOrNull()
        }

    val displayedPosition: ChessPosition
        get() = displayedMoveRecord?.positionAfter ?: ChessRules.initialPosition()

    val displayedEvalWhiteCp: Int
        get() = displayedMoveRecord?.evalAfterWhiteCp ?: if (activePly == 0) 0 else liveEvalWhiteCp

    val displayedMateWhite: Int?
        get() = displayedMoveRecord?.mateInMovesWhite ?: if (activePly == 0) null else liveMateWhite

    val displayedPvLines: List<PvLine>
        get() = displayedMoveRecord?.pvLines ?: livePvLines

    val displayedArrows: List<BoardArrow>
        get() = displayedMoveRecord?.arrows ?: liveArrows

    val displayedOpening: OpeningInfo?
        get() = displayedMoveRecord?.openingInfo ?: liveOpening

    val displayedCommentary: String
        get() = displayedMoveRecord?.commentary ?: liveCommentary

    val displayedTelemetry: SearchTelemetry
        get() = displayedMoveRecord?.telemetry ?: liveTelemetry

    val currentGamePhase: GamePhase
        get() = ChessRules.detectGamePhase(displayedPosition, activePly)

    val materialBalanceWhiteCp: Int
        get() = ChessRules.materialBalanceWhiteCp(displayedPosition)

    val evalGraphPoints: List<EvalGraphPoint>
        get() {
            val pts = ArrayList<EvalGraphPoint>(moveRecords.size + 1)
            pts.add(EvalGraphPoint(0, 0, null, false))
            for (r in moveRecords) {
                pts.add(
                    EvalGraphPoint(
                        ply = r.ply,
                        scoreWhiteCp = r.evalAfterWhiteCp,
                        classification = r.classification,
                        isCheckmate = r.san.endsWith("#")
                    )
                )
            }
            return pts
        }
}
