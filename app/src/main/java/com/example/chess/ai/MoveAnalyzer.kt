package com.example.chess.ai

import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.GamePhase
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

enum class MoveClassification(
    val label: String,
    val symbol: String,
    val colorHex: Long
) {
    BRILLIANT("Brilliant", "!!", 0xFF22D3EE),
    GREAT("Great", "!", 0xFF3B82F6),
    BEST("Best", "★", 0xFF22E584),
    BOOK("Book", "📖", 0xFFD4A373),
    GOOD("Good", "✓", 0xFF86EFAC),
    INACCURACY("Inaccuracy", "?!", 0xFFFACC15),
    MISTAKE("Mistake", "?", 0xFFFB923C),
    BLUNDER("Blunder", "??", 0xFFEF4444)
}

data class ClassificationThresholds(
    val bestMaxCpl: Int = 15,
    val goodMaxCpl: Int = 55,
    val inaccuracyMaxCpl: Int = 115,
    val mistakeMaxCpl: Int = 230,
    val greatUniqueGapCp: Int = 110,
    val brilliantMinSacrificeCp: Int = 200
)

data class ClassificationResult(
    val classification: MoveClassification,
    val centipawnLoss: Int,
    val evalBeforeWhiteCp: Int,
    val evalAfterWhiteCp: Int,
    val commentary: String
)

object MoveAnalyzer {

    /**
     * Custom evaluation-based accuracy estimate derived from Average Centipawn Loss (ACPL).
     * Clearly displayed alongside raw ACPL for statistical transparency.
     */
    fun estimateAccuracyFromAcpl(acpl: Double): Double {
        if (acpl <= 0.0) return 100.0
        val raw = 103.1668 * exp(-0.04354 * acpl) - 3.1669
        return raw.coerceIn(0.0, 100.0)
    }

    fun formatEval(scoreWhiteCp: Int, mateInMovesWhite: Int?): String {
        if (mateInMovesWhite != null) {
            return if (mateInMovesWhite >= 0) "M${max(1, mateInMovesWhite)}" else "-M${max(1, abs(mateInMovesWhite))}"
        }
        val pawns = scoreWhiteCp / 100.0
        return if (pawns >= 0.0) String.format("+%.1f", pawns) else String.format("%.1f", pawns)
    }

    /**
     * Normalized evaluation from the moving player's perspective (+ is better for mover).
     */
    fun classifyMove(
        posBefore: ChessPosition,
        move: ChessMove,
        posAfter: ChessPosition,
        san: String,
        preAnalysis: MultiPvAnalysis,
        postAnalysis: MultiPvAnalysis,
        isBookMove: Boolean,
        openingInfo: OpeningInfo?,
        ply: Int,
        thresholds: ClassificationThresholds = ClassificationThresholds()
    ): ClassificationResult {
        val mover = posBefore.sideToMove
        val sign = if (mover == PieceColor.WHITE) 1 else -1

        val evalBeforeWhite = preAnalysis.bestScoreWhiteCp
        val evalAfterWhite = postAnalysis.bestScoreWhiteCp

        // Clamp mate values for stable centipawn-loss calculation
        val bestBeforeMover = (evalBeforeWhite * sign).coerceIn(-1200, 1200)
        val afterMover = (evalAfterWhite * sign).coerceIn(-1200, 1200)
        val cpl = max(0, bestBeforeMover - afterMover)

        val topLine = preAnalysis.lines.getOrNull(0)
        val secondLine = preAnalysis.lines.getOrNull(1)
        val isEngineTopMove = topLine != null && topLine.firstMove.from == move.from &&
            topLine.firstMove.to == move.to && topLine.firstMove.promotion == move.promotion

        // Check genuine material sacrifice for Brilliant eligibility:
        // Moving piece lands on a square attacked by enemy where enemy can capture profitably,
        // yet the position holds/improves strongly and the move is top-tier.
        val movingPieceVal = PieceCode.valueCp(posBefore.board[move.from])
        val capturedVal = PieceCode.valueCp(move.capturedPiece)
        val squareAttackedByEnemy = ChessRules.isSquareAttacked(
            posAfter.board,
            move.to,
            byWhite = mover == PieceColor.BLACK
        )
        val netImmediateLoss = movingPieceVal - capturedVal
        val isJustifiedSacrifice = !isBookMove &&
            squareAttackedByEnemy &&
            movingPieceVal >= 300 &&
            netImmediateLoss >= thresholds.brilliantMinSacrificeCp &&
            cpl <= 35 &&
            afterMover >= -40 &&
            (isEngineTopMove || (secondLine != null && afterMover >= (secondLine.scoreSideToMoveCp + 40)))

        val secondGap = if (topLine != null && secondLine != null) {
            topLine.scoreSideToMoveCp - secondLine.scoreSideToMoveCp
        } else {
            0
        }
        val isUniquelyGreat = !isBookMove &&
            cpl <= 18 &&
            secondGap >= thresholds.greatUniqueGapCp &&
            afterMover >= -80

        val missedMate = (preAnalysis.bestMateInMoves != null && preAnalysis.bestMateInMoves * sign > 0) &&
            (postAnalysis.bestMateInMoves == null || postAnalysis.bestMateInMoves * sign <= 0) &&
            cpl > 120
        val allowedMate = (postAnalysis.bestMateInMoves != null && postAnalysis.bestMateInMoves * sign < 0) &&
            (preAnalysis.bestMateInMoves == null || preAnalysis.bestMateInMoves * sign >= 0)

        val classification = when {
            isBookMove -> MoveClassification.BOOK
            isJustifiedSacrifice -> MoveClassification.BRILLIANT
            isUniquelyGreat -> MoveClassification.GREAT
            missedMate || allowedMate || cpl > thresholds.mistakeMaxCpl -> MoveClassification.BLUNDER
            isEngineTopMove || cpl <= thresholds.bestMaxCpl -> MoveClassification.BEST
            cpl <= thresholds.goodMaxCpl -> MoveClassification.GOOD
            cpl <= thresholds.inaccuracyMaxCpl -> MoveClassification.INACCURACY
            else -> MoveClassification.MISTAKE
        }

        val commentary = buildCommentary(
            mover = mover,
            san = san,
            move = move,
            posBefore = posBefore,
            posAfter = posAfter,
            classification = classification,
            cpl = cpl,
            evalAfterWhite = evalAfterWhite,
            mateAfterWhite = postAnalysis.bestMateInMoves,
            openingInfo = openingInfo,
            ply = ply
        )

        return ClassificationResult(
            classification = classification,
            centipawnLoss = if (isBookMove) 0 else cpl,
            evalBeforeWhiteCp = evalBeforeWhite,
            evalAfterWhiteCp = evalAfterWhite,
            commentary = commentary
        )
    }

    private fun buildCommentary(
        mover: PieceColor,
        san: String,
        move: ChessMove,
        posBefore: ChessPosition,
        posAfter: ChessPosition,
        classification: MoveClassification,
        cpl: Int,
        evalAfterWhite: Int,
        mateAfterWhite: Int?,
        openingInfo: OpeningInfo?,
        ply: Int
    ): String {
        val side = if (mover == PieceColor.WHITE) "White" else "Black"
        val opp = if (mover == PieceColor.WHITE) "Black" else "White"
        val phase = ChessRules.detectGamePhase(posAfter, ply)
        val inCheck = ChessRules.isInCheck(posAfter)
        val variant = abs((ply * 31 + move.to * 7) % 3)

        if (san.endsWith("#")) {
            return "$side delivers checkmate with $san! Decisive finish in the ${phase.label.lowercase()}."
        }
        if (mateAfterWhite != null && abs(mateAfterWhite) in 1..6) {
            val winner = if (mateAfterWhite > 0) "White" else "Black"
            return "$san leads toward a forced mate in ${abs(mateAfterWhite)} for $winner."
        }

        return when (classification) {
            MoveClassification.BOOK -> {
                val opLabel = openingInfo?.let { "${it.name} (${it.eco})" } ?: "established opening theory"
                when (variant) {
                    0 -> "$side follows $opLabel with $san, developing cleanly."
                    1 -> "Standard theory: $san keeps $side firmly inside the $opLabel."
                    else -> "$san continues book preparation in the $opLabel."
                }
            }
            MoveClassification.BRILLIANT -> {
                "$side unleashes a brilliant tactical sacrifice with $san! Concrete calculation justifies the material investment."
            }
            MoveClassification.GREAT -> {
                if (inCheck) "$side finds the sole strong check $san, keeping relentless pressure on the $opp king."
                else "$side spots the uniquely strong resource $san, preserving a crucial edge."
            }
            MoveClassification.BLUNDER -> {
                val lossPawns = String.format("%.1f", cpl / 100.0)
                when (variant) {
                    0 -> "$side blunders with $san (-$lossPawns), opening a major tactical opportunity for $opp."
                    1 -> "Critical slip! $san drops roughly $lossPawns pawns of evaluation and swings the initiative to $opp."
                    else -> "$san is a serious tactical collapse by $side; $opp can now seize a decisive advantage."
                }
            }
            MoveClassification.MISTAKE -> {
                val lossPawns = String.format("%.1f", cpl / 100.0)
                when (variant) {
                    0 -> "$side makes a mistake with $san (-$lossPawns), loosening coordination in the ${phase.label.lowercase()}."
                    1 -> "$san concedes meaningful ground (-$lossPawns); $opp gains counterplay."
                    else -> "Tactical inaccuracy turns costly: $san gives $opp a clear target."
                }
            }
            MoveClassification.INACCURACY -> {
                when (variant) {
                    0 -> "$san is slightly imprecise by $side; a more active continuation was available."
                    1 -> "$side lets a bit of the edge slip with $san, inviting $opp back into the fight."
                    else -> "Minor slip with $san—$opp now has easier defensive resources."
                }
            }
            MoveClassification.BEST, MoveClassification.GOOD -> {
                when {
                    move.isCastle -> "$side safeguards the king by castling ($san) and connects the rooks."
                    move.isPromotion -> "$side promotes with $san, transforming pawn power into winning material!"
                    inCheck -> "$side forces the $opp king to react with an accurate check ($san)."
                    move.isCapture -> {
                        val capName = PieceCode.typeOf(move.capturedPiece)?.name?.lowercase() ?: "piece"
                        "$side wins the $capName cleanly with $san, maintaining crisp board control."
                    }
                    abs(evalAfterWhite) <= 45 -> when (variant) {
                        0 -> "$side plays a solid $san; the ${phase.label.lowercase()} remains finely balanced."
                        1 -> "Accurate $san by $side—both engines hold an approximately equal position."
                        else -> "$side keeps harmony with $san as both sides fight for central control."
                    }
                    else -> {
                        val leader = if (evalAfterWhite > 0) "White" else "Black"
                        val leadStr = String.format("%.1f", abs(evalAfterWhite) / 100.0)
                        "$side plays a strong $san in the ${phase.label.lowercase()}; $leader holds a +$leadStr advantage."
                    }
                }
            }
        }
    }
}
