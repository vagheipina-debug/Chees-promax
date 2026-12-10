package com.example.chess.ai

import com.example.chess.engine.ChessPosition
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object PositionEvaluator {

    // Piece-Square Tables indexed from White's perspective: rank 0 (a1..h1) to rank 7 (a8..h8)
    private val PAWN_MG = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        5, 10, 10, -20, -20, 10, 10, 5,
        5, -5, -10, 0, 0, -10, -5, 5,
        0, 0, 0, 22, 22, 0, 0, 0,
        5, 5, 10, 27, 27, 10, 5, 5,
        10, 10, 20, 32, 32, 20, 10, 10,
        50, 50, 50, 55, 55, 50, 50, 50,
        0, 0, 0, 0, 0, 0, 0, 0
    )

    private val PAWN_EG = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        10, 10, 10, 10, 10, 10, 10, 10,
        15, 15, 15, 15, 15, 15, 15, 15,
        25, 25, 25, 28, 28, 25, 25, 25,
        40, 40, 40, 42, 42, 40, 40, 40,
        65, 65, 65, 68, 68, 65, 65, 65,
        95, 95, 95, 100, 100, 95, 95, 95,
        0, 0, 0, 0, 0, 0, 0, 0
    )

    private val KNIGHT_PST = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20, 0, 5, 5, 0, -20, -40,
        -30, 5, 12, 16, 16, 12, 5, -30,
        -30, 0, 16, 22, 22, 16, 0, -30,
        -30, 5, 16, 22, 22, 16, 5, -30,
        -30, 0, 12, 16, 16, 12, 0, -30,
        -40, -20, 0, 0, 0, 0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50
    )

    private val BISHOP_PST = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10, 5, 0, 0, 0, 0, 5, -10,
        -10, 10, 10, 12, 12, 10, 10, -10,
        -10, 0, 12, 14, 14, 12, 0, -10,
        -10, 5, 8, 14, 14, 8, 5, -10,
        -10, 0, 8, 10, 10, 8, 0, -10,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -20, -10, -10, -10, -10, -10, -10, -20
    )

    private val ROOK_PST = intArrayOf(
        0, 0, 4, 8, 8, 4, 0, 0,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        8, 14, 14, 14, 14, 14, 14, 8,
        0, 0, 2, 5, 5, 2, 0, 0
    )

    private val QUEEN_PST = intArrayOf(
        -20, -10, -10, -5, -5, -10, -10, -20,
        -10, 0, 5, 0, 0, 0, 0, -10,
        -10, 5, 5, 5, 5, 5, 0, -10,
        0, 0, 5, 6, 6, 5, 0, -5,
        -5, 0, 5, 6, 6, 5, 0, -5,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -20, -10, -10, -5, -5, -10, -10, -20
    )

    private val KING_MG = intArrayOf(
        20, 32, 12, 0, 0, 12, 32, 20,
        15, 18, 0, -5, -5, 0, 18, 15,
        -10, -20, -20, -20, -20, -20, -20, -10,
        -20, -30, -30, -40, -40, -30, -30, -20,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30
    )

    private val KING_EG = intArrayOf(
        -40, -25, -20, -15, -15, -20, -25, -40,
        -25, -10, 0, 5, 5, 0, -10, -25,
        -20, 0, 16, 22, 22, 16, 0, -20,
        -15, 5, 22, 30, 30, 22, 5, -15,
        -15, 5, 22, 30, 30, 22, 5, -15,
        -20, 0, 16, 22, 22, 16, 0, -20,
        -25, -10, 0, 5, 5, 0, -10, -25,
        -40, -25, -20, -15, -15, -20, -25, -40
    )

    val BASELINE_WEIGHTS = EvalWeights(
        materialScale = 1.0f,
        pstScale = 1.15f,
        centerControl = 1.25f,
        kingSafety = 1.25f,
        kingAttack = 1.2f,
        pawnStructure = 1.25f,
        bishopPair = 1.3f,
        mobility = 1.2f,
        endgameKingActivity = 1.4f
    )

    /**
     * Evaluates the position from WHITE's perspective in centipawns (+ means White advantage).
     */
    fun evaluateWhiteCp(pos: ChessPosition, weights: EvalWeights = BASELINE_WEIGHTS): Int {
        val board = pos.board
        var material = 0
        var pstMg = 0
        var pstEg = 0
        var center = 0
        var kingAttackScore = 0
        var phasePoints = 0

        var whiteBishops = 0
        var blackBishops = 0
        val whitePawnFiles = IntArray(8)
        val blackPawnFiles = IntArray(8)
        val whitePawnMaxRank = IntArray(8) { -1 }
        val blackPawnMinRank = IntArray(8) { 8 }

        val bKingR = pos.blackKingSq ushr 3
        val bKingF = pos.blackKingSq and 7
        val wKingR = pos.whiteKingSq ushr 3
        val wKingF = pos.whiteKingSq and 7

        for (sq in 0 until 64) {
            val p = board[sq]
            if (p == PieceCode.EMPTY) continue
            val isWhite = p > 0
            val absP = abs(p)
            val r = sq ushr 3
            val f = sq and 7
            val pstSq = if (isWhite) sq else ((7 - r) shl 3) or f
            val sign = if (isWhite) 1 else -1

            when (absP) {
                1 -> {
                    material += sign * 100
                    pstMg += sign * PAWN_MG[pstSq]
                    pstEg += sign * PAWN_EG[pstSq]
                    if (isWhite) {
                        whitePawnFiles[f]++
                        if (r > whitePawnMaxRank[f]) whitePawnMaxRank[f] = r
                        // Pawn storm toward black king
                        if (abs(f - bKingF) <= 1 && r >= 4) kingAttackScore += (r - 3) * 8
                    } else {
                        blackPawnFiles[f]++
                        if (r < blackPawnMinRank[f]) blackPawnMinRank[f] = r
                        if (abs(f - wKingF) <= 1 && r <= 3) kingAttackScore -= (4 - r) * 8
                    }
                    if (f in 3..4 && r in 3..4) center += sign * 18
                }
                2 -> {
                    material += sign * 320
                    phasePoints += 1
                    pstMg += sign * KNIGHT_PST[pstSq]
                    pstEg += sign * KNIGHT_PST[pstSq]
                    if (f in 2..5 && r in 2..5) center += sign * 12
                    val distEnemyKing = max(abs(r - (if (isWhite) bKingR else wKingR)), abs(f - (if (isWhite) bKingF else wKingF)))
                    if (distEnemyKing <= 3) kingAttackScore += sign * (4 - distEnemyKing) * 7
                }
                3 -> {
                    material += sign * 330
                    phasePoints += 1
                    if (isWhite) whiteBishops++ else blackBishops++
                    pstMg += sign * BISHOP_PST[pstSq]
                    pstEg += sign * BISHOP_PST[pstSq]
                    if (f in 2..5 && r in 2..5) center += sign * 10
                }
                4 -> {
                    material += sign * 500
                    phasePoints += 2
                    pstMg += sign * ROOK_PST[pstSq]
                    pstEg += sign * ROOK_PST[pstSq]
                    val distEnemyFile = abs(f - (if (isWhite) bKingF else wKingF))
                    if (distEnemyFile <= 1) kingAttackScore += sign * 9
                }
                5 -> {
                    material += sign * 900
                    phasePoints += 4
                    pstMg += sign * QUEEN_PST[pstSq]
                    pstEg += sign * QUEEN_PST[pstSq]
                    val distEnemyKing = max(abs(r - (if (isWhite) bKingR else wKingR)), abs(f - (if (isWhite) bKingF else wKingF)))
                    if (distEnemyKing <= 3) kingAttackScore += sign * (4 - distEnemyKing) * 11
                }
                6 -> {
                    pstMg += sign * KING_MG[pstSq]
                    pstEg += sign * (KING_EG[pstSq] * weights.endgameKingActivity).toInt()
                }
            }
        }

        val clampedPhase = min(24, phasePoints)
        val egWeight = 24 - clampedPhase
        val blendedPst = (pstMg * clampedPhase + pstEg * egWeight) / 24

        // Bishop pair bonus
        var bishopPair = 0
        if (whiteBishops >= 2) bishopPair += 34
        if (blackBishops >= 2) bishopPair -= 34

        // Pawn structure: doubled, isolated, passed pawns, plus open-file rook bonus
        var pawnStruct = 0
        for (f in 0 until 8) {
            if (whitePawnFiles[f] > 1) pawnStruct -= (whitePawnFiles[f] - 1) * 16
            if (blackPawnFiles[f] > 1) pawnStruct += (blackPawnFiles[f] - 1) * 16

            val wLeft = if (f > 0) whitePawnFiles[f - 1] else 0
            val wRight = if (f < 7) whitePawnFiles[f + 1] else 0
            if (whitePawnFiles[f] > 0 && wLeft == 0 && wRight == 0) pawnStruct -= 14

            val bLeft = if (f > 0) blackPawnFiles[f - 1] else 0
            val bRight = if (f < 7) blackPawnFiles[f + 1] else 0
            if (blackPawnFiles[f] > 0 && bLeft == 0 && bRight == 0) pawnStruct += 14

            // Passed pawns
            if (whitePawnMaxRank[f] >= 3) {
                val r = whitePawnMaxRank[f]
                val blocked = (max(0, f - 1)..min(7, f + 1)).any { af -> blackPawnMinRank[af] > r && blackPawnMinRank[af] < 8 }
                if (!blocked) pawnStruct += 15 + (r - 2) * 12
            }
            if (blackPawnMinRank[f] <= 4) {
                val r = blackPawnMinRank[f]
                val blocked = (max(0, f - 1)..min(7, f + 1)).any { af -> whitePawnMaxRank[af] < r && whitePawnMaxRank[af] >= 0 }
                if (!blocked) pawnStruct -= 15 + (5 - r) * 12
            }
        }

        // King pawn shield safety (middlegame weighted)
        var kingSafety = 0
        if (clampedPhase >= 8) {
            kingSafety += evaluateKingShield(board, wKingR, wKingF, isWhite = true)
            kingSafety -= evaluateKingShield(board, bKingR, bKingF, isWhite = false)
            kingSafety = (kingSafety * clampedPhase) / 24
        }

        // Tempo bonus for side to move
        val tempo = if (pos.sideToMove == PieceColor.WHITE) 8 else -8

        val total = (material * weights.materialScale) +
            (blendedPst * weights.pstScale) +
            (center * weights.centerControl) +
            (kingSafety * weights.kingSafety) +
            (kingAttackScore * weights.kingAttack) +
            (pawnStruct * weights.pawnStructure) +
            (bishopPair * weights.bishopPair) +
            tempo

        return total.toInt()
    }

    private fun evaluateKingShield(board: IntArray, kingR: Int, kingF: Int, isWhite: Boolean): Int {
        var score = 0
        val pawn = if (isWhite) PieceCode.W_PAWN else PieceCode.B_PAWN
        val shieldR1 = if (isWhite) kingR + 1 else kingR - 1
        val shieldR2 = if (isWhite) kingR + 2 else kingR - 2
        if ((isWhite && kingR == 0 && (kingF >= 5 || kingF <= 2)) ||
            (!isWhite && kingR == 7 && (kingF >= 5 || kingF <= 2))
        ) {
            score += 18
            for (df in -1..1) {
                val f = kingF + df
                if (f !in 0..7) continue
                when {
                    shieldR1 in 0..7 && board[(shieldR1 shl 3) or f] == pawn -> score += 12
                    shieldR2 in 0..7 && board[(shieldR2 shl 3) or f] == pawn -> score += 6
                    else -> score -= 10
                }
            }
        } else if (kingF in 3..4) {
            score -= 12
        }
        return score
    }

    fun evaluateSideToMoveCp(pos: ChessPosition, weights: EvalWeights = BASELINE_WEIGHTS): Int {
        val whiteScore = evaluateWhiteCp(pos, weights)
        return if (pos.sideToMove == PieceColor.WHITE) whiteScore else -whiteScore
    }
}
