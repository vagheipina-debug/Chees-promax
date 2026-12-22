package com.example.chess.analyzer

import com.example.chess.ai.ChessSearchEngine
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.MoveClassification
import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceColor
import kotlin.math.abs

/**
 * Offline PGN parser, engine game reviewer, and curated Practice Mode puzzle library.
 */
object PgnReviewEngine {

    const val SAMPLE_OPERA_PGN = """
[Event "Paris Opera House"]
[White "Paul Morphy"]
[Black "Duke Karl & Count Isouard"]
[Result "1-0"]

1. e4 e5 2. Nf3 d6 3. d4 Bg4 4. dxe5 Bxf3 5. Qxf3 dxe5 6. Bc4 Nf6 7. Qb3 Qe7 8. Nc3 c6 9. Bg5 b5 10. Nxb5 cxb5 11. Bxb5+ Nbd7 12. O-O-O Rd8 13. Rxd7 Rxd7 14. Rd1 Qe6 15. Bxd7+ Nxd7 16. Qb8+ Nxb8 17. Rd8# 1-0
"""

    private val operaMateIn2Fen: String by lazy {
        val moves = parsePgnMoves(SAMPLE_OPERA_PGN)
        var pos = ChessRules.initialPosition()
        for (mv in moves.take(30)) {
            pos = ChessRules.makeMove(pos, mv)
        }
        ChessRules.toFen(pos)
    }

    val practicePuzzles: List<PracticePuzzle> by lazy {
        listOf(
            PracticePuzzle(
                id = "opera_mate_in_2",
                title = "Opera House Deflection",
                difficulty = "Tactical • Mate in 2",
                fen = operaMateIn2Fen,
                sideToMove = PieceColor.WHITE,
                prompt = "White to move — deflect the d7 defender for forced checkmate.",
                bestMoveUci = "b3b8",
                bestMoveSan = "Qb8+",
                strongReason = "Check! Sacrificing the Queen forces 16... Nxb8, removing the only guard of d8 so 17. Rd8# is checkmate.",
                hint = "Look at the undefended back rank on d8 and ask which piece blocks the Rook."
            ),
        PracticePuzzle(
            id = "scholars_refute",
            title = "Back-Rank Fork Strike",
            difficulty = "Intermediate",
            fen = "6k1/5ppp/8/8/8/1Q6/5PPP/4R1K1 w - - 0 1",
            sideToMove = PieceColor.WHITE,
            prompt = "White to move — spot the decisive back-rank invasion.",
            bestMoveUci = "e1e8",
            bestMoveSan = "Re8#",
            strongReason = "The Black King is boxed behind its own f7/g7/h7 pawns with zero escape squares — instant checkmate.",
            hint = "Check the e-file and the 8th rank."
        ),
        PracticePuzzle(
            id = "royal_fork",
            title = "Knight Fork Alert",
            difficulty = "Beginner",
            fen = "r1bqk2r/pppp1ppp/2n2n2/2b1p2N/2B1P3/8/PPPP1PPP/RNBQK2R w KQkq - 4 5",
            sideToMove = PieceColor.WHITE,
            prompt = "White to move — strike the weak g7 square immediately.",
            bestMoveUci = "h5g7",
            bestMoveSan = "Nxg7+",
            strongReason = "Captures a pawn with check, stripping castling rights and exposing Black's King.",
            hint = "Inspect which squares around the Black King your Knight on h5 attacks."
        ),
        PracticePuzzle(
            id = "pin_win",
            title = "Absolute File Pin",
            difficulty = "Intermediate",
            fen = "4k3/4r3/8/8/8/8/4Q3/4R1K1 w - - 0 1",
            sideToMove = PieceColor.WHITE,
            prompt = "White to move — exploit the pin along the e-file.",
            bestMoveUci = "e2e7",
            bestMoveSan = "Qxe7#",
            strongReason = "With the Rook backing the Queen on e1, taking the pinned Rook delivers immediate checkmate.",
            hint = "Count attackers and defenders along the e-file."
        )
    )
    }

    /**
     * Parses SAN tokens from a PGN string using the offline ChessRules engine.
     * Supports comments ({...}), variations ((...)), headers ([...]), NAGs ($1), move numbers, and castling.
     */
    fun parsePgnMoves(pgnText: String): List<ChessMove> {
        val cleaned = pgnText
            .replace(Regex("\\[[^\\]]*\\]"), " ")
            .replace(Regex("\\{[^}]*\\}"), " ")
            .replace(Regex(";[^\\n]*"), " ")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\$\\d+"), " ")
            .replace("0-0-0", "O-O-O")
            .replace("0-0", "O-O")

        val tokens = cleaned
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { token ->
                token.isNotEmpty() &&
                    !token.matches(Regex("\\d+\\.+")) &&
                    token !in setOf("1-0", "0-1", "1/2-1/2", "*")
            }

        var pos = ChessRules.initialPosition()
        val parsed = ArrayList<ChessMove>(tokens.size)
        for (rawToken in tokens) {
            // Strip leading move number if attached (e.g. "1.e4")
            val token = rawToken.replace(Regex("^\\d+\\.+"), "").trimEnd('!', '?')
            if (token.isEmpty()) continue
            val legal = ChessRules.generateLegalMoves(pos)
            val normToken = token.replace("+", "").replace("#", "")
            val match = legal.firstOrNull { mv ->
                val san = ChessRules.toSan(pos, mv, legal)
                san == token || san.replace("+", "").replace("#", "") == normToken
            } ?: break
            parsed += match
            pos = ChessRules.makeMove(pos, match)
        }
        return parsed
    }

    /**
     * Runs genuine offline Multi-PV engine analysis across every ply of an imported PGN.
     */
    suspend fun reviewPgnGame(
        pgnText: String,
        analysisDepth: Int,
        onProgressPct: (Int) -> Unit
    ): List<PgnReviewPly> {
        val moves = parsePgnMoves(pgnText)
        if (moves.isEmpty()) return emptyList()

        val engine = ChessSearchEngine()
        val results = ArrayList<PgnReviewPly>(moves.size)
        var pos = ChessRules.initialPosition()
        val depth = analysisDepth.coerceIn(1, 3)

        for ((idx, mv) in moves.withIndex()) {
            val legal = ChessRules.generateLegalMoves(pos)
            val san = ChessRules.toSan(pos, mv, legal)
            val nextPos = ChessRules.makeMove(pos, mv)

            val pre = engine.analyzePositionMultiPv(pos, maxDepth = depth, timeBudgetMs = 90L, multiPvCount = 3)
            val post = engine.analyzePositionMultiPv(nextPos, maxDepth = depth, timeBudgetMs = 70L, multiPvCount = 2)

            val sign = if (pos.sideToMove == PieceColor.WHITE) 1 else -1
            val playedScoreSide = post.bestScoreWhiteCp * sign
            val bestScoreSide = pre.lines.firstOrNull()?.scoreSideToMoveCp ?: (pre.bestScoreWhiteCp * sign)
            val cpl = (bestScoreSide - playedScoreSide).coerceAtLeast(0)
            val bestLine = pre.lines.firstOrNull()
            val playedIsBest = bestLine?.firstMove?.toUci() == mv.toUci()

            val classification = when {
                playedIsBest || cpl <= 15 -> MoveClassification.BEST
                cpl <= 45 -> MoveClassification.GOOD
                cpl <= 110 -> MoveClassification.INACCURACY
                cpl <= 240 -> MoveClassification.MISTAKE
                else -> MoveClassification.BLUNDER
            }

            val explanation = when (classification) {
                MoveClassification.BEST -> "Top engine choice — maintains optimal coordination."
                MoveClassification.GOOD -> "Solid move (${cpl}cp loss). Best line: ${bestLine?.firstMoveSan ?: san}."
                MoveClassification.INACCURACY -> "Small slip (${cpl}cp loss). Missed ${bestLine?.firstMoveSan ?: "a sharper option"}."
                MoveClassification.MISTAKE -> "Tactical mistake (${cpl}cp loss)! Prefer ${bestLine?.firstMoveSan ?: "best defense"}."
                MoveClassification.BLUNDER -> "Major blunder (${cpl}cp loss)! ${bestLine?.firstMoveSan ?: "Critical move"} was much stronger."
                else -> "Evaluated at ${MoveAnalyzer.formatEval(post.bestScoreWhiteCp, post.bestMateInMoves)}."
            }

            results += PgnReviewPly(
                plyIndex = idx + 1,
                moveNumber = (idx / 2) + 1,
                moverColor = pos.sideToMove,
                san = san,
                uci = mv.toUci(),
                move = mv,
                positionBefore = pos,
                positionAfter = nextPos,
                evalBeforeWhiteCp = pre.bestScoreWhiteCp,
                evalAfterWhiteCp = post.bestScoreWhiteCp,
                bestMoveSan = bestLine?.firstMoveSan,
                bestMovePv = bestLine?.pvSan ?: emptyList(),
                centipawnLoss = cpl,
                classification = classification,
                explanation = explanation,
                arrows = pre.arrows
            )

            pos = nextPos
            onProgressPct((((idx + 1).toFloat() / moves.size) * 100f).toInt())
        }
        return results
    }

    /**
     * Generates a human-readable explanation for why a Practice Mode move is strong or weak.
     */
    fun explainPracticeAttempt(
        puzzle: PracticePuzzle,
        playedSan: String,
        playedUci: String,
        evalDeltaCp: Int
    ): PracticeFeedback {
        return if (playedUci == puzzle.bestMoveUci) {
            PracticeFeedback(
                playedSan = playedSan,
                isBest = true,
                message = "Best Move! ${puzzle.strongReason}",
                evalDeltaCp = 0
            )
        } else {
            val loss = abs(evalDeltaCp)
            val severity = when {
                loss >= 250 -> "misses the decisive tactic"
                loss >= 100 -> "gives Black counterplay"
                else -> "is playable, but not the sharpest continuation"
            }
            PracticeFeedback(
                playedSan = playedSan,
                isBest = false,
                message = "$playedSan $severity (~${loss}cp worse). Try again or reveal the hint!",
                evalDeltaCp = evalDeltaCp
            )
        }
    }
}
