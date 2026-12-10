package com.example.chess.ai

import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

private const val MATE_SCORE = 30000
private const val MATE_THRESHOLD = 28000
private const val INF = 32000

private const val TT_EXACT = 0
private const val TT_LOWER = 1
private const val TT_UPPER = 2

data class SearchTelemetry(
    val depthReached: Int,
    val nodesSearched: Long,
    val elapsedMs: Long,
    val nodesPerSecond: Long
)

data class BotSearchResult(
    val move: ChessMove,
    val scoreWhiteCp: Int,
    val mateInPlies: Int?,
    val wasBookMove: Boolean,
    val telemetry: SearchTelemetry
)

data class PvLine(
    val rank: Int,
    val firstMove: ChessMove,
    val firstMoveSan: String,
    val pvSan: List<String>,
    val scoreWhiteCp: Int,
    val scoreSideToMoveCp: Int,
    val mateInMoves: Int?,
    val deltaFromBestCp: Int
)

enum class ArrowType {
    BEST,           // Green: Best engine move
    TACTICAL,       // Yellow: Tactical opportunity (capture/check/fork/sacrifice)
    THREAT,         // Red: Opponent threat if side passes
    ALTERNATIVE     // Blue: Strong alternative candidate
}

data class BoardArrow(
    val from: Int,
    val to: Int,
    val type: ArrowType,
    val label: String = ""
)

data class MultiPvAnalysis(
    val lines: List<PvLine>,
    val bestScoreWhiteCp: Int,
    val bestMateInMoves: Int?,
    val arrows: List<BoardArrow>,
    val telemetry: SearchTelemetry
)

class ChessSearchEngine {
    private val ttSize = 1 shl 15 // 32768 entries (fast, Android-memory friendly)
    private val ttMask = ttSize - 1
    private val ttKeys = LongArray(ttSize)
    private val ttDepth = IntArray(ttSize) { -1 }
    private val ttScore = IntArray(ttSize)
    private val ttFlag = IntArray(ttSize)
    private val ttMoveFrom = IntArray(ttSize) { -1 }
    private val ttMoveTo = IntArray(ttSize) { -1 }

    private val killerFrom = Array(32) { IntArray(2) { -1 } }
    private val killerTo = Array(32) { IntArray(2) { -1 } }
    private val historyTable = Array(2) { Array(64) { IntArray(64) } }

    private var nodes: Long = 0
    private var deadlineNanos: Long = Long.MAX_VALUE
    private var timedOut: Boolean = false

    fun clearTables() {
        ttDepth.fill(-1)
        for (i in killerFrom.indices) {
            killerFrom[i].fill(-1)
            killerTo[i].fill(-1)
        }
        for (c in 0..1) {
            for (f in 0..63) historyTable[c][f].fill(0)
        }
    }

    private fun decayHistory() {
        for (c in 0..1) {
            for (f in 0..63) {
                for (t in 0..63) {
                    historyTable[c][f][t] = historyTable[c][f][t] shr 1
                }
            }
        }
    }

    suspend fun selectBotMove(
        pos: ChessPosition,
        profile: BotProfile,
        moveHistoryUci: List<String>,
        thinkingBudgetMs: Long,
        repetitionCounts: Map<Long, Int>
    ): BotSearchResult {
        val startNanos = System.nanoTime()
        val legalMoves = ChessRules.generateLegalMoves(pos)
        require(legalMoves.isNotEmpty()) { "No legal moves available" }

        // 1. Opening book check
        if (profile.useOpeningBook) {
            val bookUci = OpeningBook.pickBookMoveUci(moveHistoryUci, profile.openingBookMaxPly)
            if (bookUci != null) {
                val bookMove = legalMoves.firstOrNull { it.toUci() == bookUci }
                if (bookMove != null) {
                    val evalW = PositionEvaluator.evaluateWhiteCp(ChessRules.makeMove(pos, bookMove))
                    return BotSearchResult(
                        move = bookMove,
                        scoreWhiteCp = evalW,
                        mateInPlies = null,
                        wasBookMove = true,
                        telemetry = SearchTelemetry(0, 1, 1, 1000)
                    )
                }
            }
        }

        if (legalMoves.size == 1) {
            val evalW = PositionEvaluator.evaluateWhiteCp(ChessRules.makeMove(pos, legalMoves[0]), profile.weights)
            return BotSearchResult(
                move = legalMoves[0],
                scoreWhiteCp = evalW,
                mateInPlies = null,
                wasBookMove = false,
                telemetry = SearchTelemetry(1, 1, 1, 1000)
            )
        }

        decayHistory()
        nodes = 0L
        timedOut = false
        val budget = max(60L, thinkingBudgetMs)
        deadlineNanos = startNanos + budget * 1_000_000L

        var bestMove = legalMoves[0]
        var bestScoreSide = -INF
        var completedDepth = 0
        val rootScores = HashMap<ChessMove, Int>(legalMoves.size)

        // Iterative deepening with cooperative coroutine cancellation
        for (depth in 1..profile.maxDepth) {
            currentCoroutineContext().ensureActive()
            val ordered = orderMoves(pos, legalMoves, ply = 0, ttMove = bestMove, weights = profile.weights)
            var alpha = -INF
            val beta = INF
            var iterBestMove = ordered[0]
            var iterBestScore = -INF
            val iterScores = HashMap<ChessMove, Int>(ordered.size)

            for (move in ordered) {
                currentCoroutineContext().ensureActive()
                val next = ChessRules.makeMove(pos, move)
                val nextRep = (repetitionCounts[next.zobristKey] ?: 0) + 1
                val score = if (nextRep >= 3) {
                    0 // Discourage repetition when winning, welcome when losing
                } else {
                    -negamax(
                        pos = next,
                        depth = depth - 1,
                        ply = 1,
                        alpha = -beta,
                        beta = -alpha,
                        weights = profile.weights,
                        useQuiescence = profile.useQuiescence
                    )
                }

                if (timedOut && depth > profile.minDepth) break

                // Rookie greedy capture bonus at root
                val adjustedScore = if (move.isCapture && profile.weights.captureGreed > 0f) {
                    score + (profile.weights.captureGreed * (PieceCode.valueCp(move.capturedPiece) / 100f)).toInt()
                } else {
                    score
                }

                iterScores[move] = adjustedScore
                if (adjustedScore > iterBestScore) {
                    iterBestScore = adjustedScore
                    iterBestMove = move
                }
                if (adjustedScore > alpha) alpha = adjustedScore
            }

            if (timedOut && depth > profile.minDepth) break
            bestMove = iterBestMove
            bestScoreSide = iterBestScore
            completedDepth = depth
            rootScores.clear()
            rootScores.putAll(iterScores)

            if (abs(bestScoreSide) >= MATE_THRESHOLD) break
            if (System.nanoTime() >= deadlineNanos && depth >= profile.minDepth) break
        }

        // Apply controlled personality noise / blunder chance (e.g., Rookie & slight Tactician flair)
        var finalMove = bestMove
        var finalScoreSide = bestScoreSide
        if (rootScores.size > 1 && abs(bestScoreSide) < MATE_THRESHOLD) {
            if (profile.blunderChance > 0.0 && Random.nextDouble() < profile.blunderChance) {
                val sorted = rootScores.entries.sortedByDescending { it.value }
                val poolEnd = minOf(sorted.size, maxOf(2, sorted.size / 2 + 1))
                val picked = sorted[Random.nextInt(1, poolEnd)]
                finalMove = picked.key
                finalScoreSide = picked.value
            } else if (profile.noiseCp > 0) {
                val noisyBest = rootScores.entries.maxByOrNull {
                    it.value + Random.nextInt(-profile.noiseCp, profile.noiseCp + 1)
                }
                if (noisyBest != null) {
                    finalMove = noisyBest.key
                    finalScoreSide = noisyBest.value
                }
            }
        }

        val elapsedMs = max(1L, (System.nanoTime() - startNanos) / 1_000_000L)
        val nps = (nodes * 1000L) / elapsedMs
        val scoreWhite = if (pos.sideToMove == PieceColor.WHITE) finalScoreSide else -finalScoreSide
        val matePlies = extractMatePlies(finalScoreSide)

        return BotSearchResult(
            move = finalMove,
            scoreWhiteCp = scoreWhite,
            mateInPlies = matePlies,
            wasBookMove = false,
            telemetry = SearchTelemetry(completedDepth, nodes, elapsedMs, nps)
        )
    }

    /**
     * Consistent baseline Multi-PV analyzer (Top 3 candidate moves + Tactical Board Arrows).
     */
    suspend fun analyzePositionMultiPv(
        pos: ChessPosition,
        maxDepth: Int = 3,
        timeBudgetMs: Long = 200L,
        multiPvCount: Int = 3
    ): MultiPvAnalysis {
        val startNanos = System.nanoTime()
        val legalMoves = ChessRules.generateLegalMoves(pos)
        if (legalMoves.isEmpty()) {
            val inCheck = ChessRules.isInCheck(pos)
            val mateScoreW = if (!inCheck) 0 else if (pos.sideToMove == PieceColor.WHITE) -MATE_SCORE else MATE_SCORE
            return MultiPvAnalysis(
                lines = emptyList(),
                bestScoreWhiteCp = mateScoreW,
                bestMateInMoves = if (inCheck) 0 else null,
                arrows = emptyList(),
                telemetry = SearchTelemetry(0, 1, 1, 1000)
            )
        }

        nodes = 0L
        timedOut = false
        deadlineNanos = startNanos + max(70L, timeBudgetMs) * 1_000_000L

        val moveScores = HashMap<ChessMove, Int>(legalMoves.size)
        var completedDepth = 0

        for (depth in 1..maxDepth) {
            currentCoroutineContext().ensureActive()
            val ordered = if (depth == 1) {
                orderMoves(pos, legalMoves, 0, null, PositionEvaluator.BASELINE_WEIGHTS)
            } else {
                legalMoves.sortedByDescending { moveScores[it] ?: -INF }
            }
            val iterScores = HashMap<ChessMove, Int>(ordered.size)
            for (move in ordered) {
                currentCoroutineContext().ensureActive()
                val next = ChessRules.makeMove(pos, move)
                val score = -negamax(
                    pos = next,
                    depth = depth - 1,
                    ply = 1,
                    alpha = -INF,
                    beta = INF,
                    weights = PositionEvaluator.BASELINE_WEIGHTS,
                    useQuiescence = true
                )
                if (timedOut && depth > 1) break
                iterScores[move] = score
            }
            if (timedOut && depth > 1) break
            moveScores.clear()
            moveScores.putAll(iterScores)
            completedDepth = depth
            if (System.nanoTime() >= deadlineNanos) break
        }

        val ranked = moveScores.entries.sortedByDescending { it.value }.take(multiPvCount)
        val bestSideScore = ranked.firstOrNull()?.value ?: PositionEvaluator.evaluateSideToMoveCp(pos)
        val isWhite = pos.sideToMove == PieceColor.WHITE

        val pvLines = ranked.mapIndexed { idx, (move, scoreSide) ->
            val firstSan = ChessRules.toSan(pos, move, legalMoves)
            val pvSans = extractPvLine(pos, move, maxPlies = 4)
            val scoreWhite = if (isWhite) scoreSide else -scoreSide
            val mateMovesWhite = extractMatePlies(scoreSide)?.let { plies ->
                val m = (abs(plies) + 1) / 2
                val whiteWinning = if (isWhite) plies > 0 else plies < 0
                if (whiteWinning) m else -m
            }
            PvLine(
                rank = idx + 1,
                firstMove = move,
                firstMoveSan = firstSan,
                pvSan = pvSans,
                scoreWhiteCp = scoreWhite,
                scoreSideToMoveCp = scoreSide,
                mateInMoves = mateMovesWhite,
                deltaFromBestCp = scoreSide - bestSideScore
            )
        }

        val arrows = buildTacticalArrows(pos, pvLines)
        val elapsedMs = max(1L, (System.nanoTime() - startNanos) / 1_000_000L)
        val nps = (nodes * 1000L) / elapsedMs
        val bestWhite = if (isWhite) bestSideScore else -bestSideScore
        val bestMateMovesWhite = extractMatePlies(bestSideScore)?.let { plies ->
            val m = (abs(plies) + 1) / 2
            val whiteWinning = if (isWhite) plies > 0 else plies < 0
            if (whiteWinning) m else -m
        }

        return MultiPvAnalysis(
            lines = pvLines,
            bestScoreWhiteCp = bestWhite,
            bestMateInMoves = bestMateMovesWhite,
            arrows = arrows,
            telemetry = SearchTelemetry(completedDepth, nodes, elapsedMs, nps)
        )
    }

    private fun buildTacticalArrows(pos: ChessPosition, pvLines: List<PvLine>): List<BoardArrow> {
        val arrows = mutableListOf<BoardArrow>()
        val best = pvLines.getOrNull(0)
        if (best != null) {
            arrows += BoardArrow(best.firstMove.from, best.firstMove.to, ArrowType.BEST, best.firstMoveSan)
        }
        // Alternative candidate (Blue) or tactical opportunity (Yellow)
        val alt = pvLines.getOrNull(1)
        if (alt != null && abs(alt.deltaFromBestCp) <= 180) {
            val nextAlt = ChessRules.makeMove(pos, alt.firstMove)
            val isTactical = alt.firstMove.isCapture || alt.firstMove.isPromotion || ChessRules.isInCheck(nextAlt)
            arrows += BoardArrow(
                from = alt.firstMove.from,
                to = alt.firstMove.to,
                type = if (isTactical) ArrowType.TACTICAL else ArrowType.ALTERNATIVE,
                label = alt.firstMoveSan
            )
        }
        // Threat indicator (Red): find strongest immediate enemy capture/check threat if turn were skipped
        val nullPos = ChessPosition(
            board = pos.board,
            sideToMove = pos.sideToMove.opposite(),
            castlingRights = pos.castlingRights,
            enPassantSquare = -1,
            halfMoveClock = pos.halfMoveClock,
            fullMoveNumber = pos.fullMoveNumber,
            whiteKingSq = pos.whiteKingSq,
            blackKingSq = pos.blackKingSq,
            zobristKey = pos.zobristKey xor com.example.chess.engine.Zobrist.sideToMoveKey
        )
        if (!ChessRules.isInCheck(pos)) {
            val enemyCaptures = ChessRules.generateCaptureMoves(nullPos)
            val biggestThreat = enemyCaptures.maxByOrNull { move ->
                val victim = PieceCode.valueCp(move.capturedPiece)
                val attacker = PieceCode.valueCp(nullPos.board[move.from])
                val defended = ChessRules.isSquareAttacked(pos.board, move.to, byWhite = pos.sideToMove == PieceColor.WHITE)
                if (!defended) victim * 2 else victim - attacker
            }
            if (biggestThreat != null) {
                val victimVal = PieceCode.valueCp(biggestThreat.capturedPiece)
                val attackerVal = PieceCode.valueCp(nullPos.board[biggestThreat.from])
                val defended = ChessRules.isSquareAttacked(pos.board, biggestThreat.to, byWhite = pos.sideToMove == PieceColor.WHITE)
                if (!defended && victimVal >= 300 || victimVal - attackerVal >= 150) {
                    arrows += BoardArrow(biggestThreat.from, biggestThreat.to, ArrowType.THREAT, "Threat")
                }
            }
        }
        return arrows
    }

    private fun extractPvLine(rootPos: ChessPosition, firstMove: ChessMove, maxPlies: Int): List<String> {
        val result = mutableListOf<String>()
        var cur = rootPos
        var move: ChessMove? = firstMove
        for (i in 0 until maxPlies) {
            val m = move ?: break
            val legal = ChessRules.generateLegalMoves(cur)
            if (m !in legal) break
            result += ChessRules.toSan(cur, m, legal)
            cur = ChessRules.makeMove(cur, m)
            val idx = (cur.zobristKey and ttMask.toLong()).toInt()
            if (ttKeys[idx] == cur.zobristKey && ttMoveFrom[idx] != -1) {
                val from = ttMoveFrom[idx]
                val to = ttMoveTo[idx]
                move = ChessRules.generateLegalMoves(cur).firstOrNull { it.from == from && it.to == to }
            } else {
                move = null
            }
        }
        return result
    }

    private suspend fun negamax(
        pos: ChessPosition,
        depth: Int,
        ply: Int,
        alpha: Int,
        beta: Int,
        weights: EvalWeights,
        useQuiescence: Boolean
    ): Int {
        nodes++
        if ((nodes and 511L) == 0L) {
            currentCoroutineContext().ensureActive()
            if (System.nanoTime() >= deadlineNanos) {
                timedOut = true
                return 0
            }
        }

        if (ChessRules.isInsufficientMaterial(pos) || pos.halfMoveClock >= 100) return 0

        val origAlpha = alpha
        var a = alpha
        val ttIdx = (pos.zobristKey and ttMask.toLong()).toInt()
        var ttMove: ChessMove? = null
        if (ttKeys[ttIdx] == pos.zobristKey && ttDepth[ttIdx] >= depth) {
            val storedScore = ttScore[ttIdx]
            when (ttFlag[ttIdx]) {
                TT_EXACT -> return storedScore
                TT_LOWER -> if (storedScore > a) a = storedScore
                TT_UPPER -> if (storedScore < beta) {
                    if (a >= storedScore) return storedScore
                }
            }
            if (a >= beta) return storedScore
        }
        if (ttKeys[ttIdx] == pos.zobristKey && ttMoveFrom[ttIdx] != -1) {
            ttMove = ChessMove(ttMoveFrom[ttIdx], ttMoveTo[ttIdx])
        }

        val legalMoves = ChessRules.generateLegalMoves(pos)
        if (legalMoves.isEmpty()) {
            return if (ChessRules.isInCheck(pos)) {
                -(MATE_SCORE - ply)
            } else {
                0 // Stalemate
            }
        }

        if (depth <= 0) {
            return if (useQuiescence) {
                quiescence(pos, a, beta, weights, qDepth = 4)
            } else {
                PositionEvaluator.evaluateSideToMoveCp(pos, weights)
            }
        }

        val ordered = orderMoves(pos, legalMoves, ply, ttMove, weights)
        var bestScore = -INF
        var bestMove: ChessMove = ordered[0]
        val colorIdx = if (pos.sideToMove == PieceColor.WHITE) 0 else 1

        for (move in ordered) {
            val next = ChessRules.makeMove(pos, move)
            val score = -negamax(next, depth - 1, ply + 1, -beta, -a, weights, useQuiescence)
            if (timedOut) return 0

            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
            if (score > a) {
                a = score
            }
            if (a >= beta) {
                if (!move.isCapture && ply < 32) {
                    if (killerFrom[ply][0] != move.from || killerTo[ply][0] != move.to) {
                        killerFrom[ply][1] = killerFrom[ply][0]
                        killerTo[ply][1] = killerTo[ply][0]
                        killerFrom[ply][0] = move.from
                        killerTo[ply][0] = move.to
                    }
                    historyTable[colorIdx][move.from][move.to] += depth * depth
                }
                break
            }
        }

        val flag = when {
            bestScore <= origAlpha -> TT_UPPER
            bestScore >= beta -> TT_LOWER
            else -> TT_EXACT
        }
        ttKeys[ttIdx] = pos.zobristKey
        ttDepth[ttIdx] = depth
        ttScore[ttIdx] = bestScore
        ttFlag[ttIdx] = flag
        ttMoveFrom[ttIdx] = bestMove.from
        ttMoveTo[ttIdx] = bestMove.to

        return bestScore
    }

    private fun quiescence(
        pos: ChessPosition,
        alpha: Int,
        beta: Int,
        weights: EvalWeights,
        qDepth: Int
    ): Int {
        nodes++
        if ((nodes and 511L) == 0L && System.nanoTime() >= deadlineNanos) {
            timedOut = true
            return 0
        }

        val standPat = PositionEvaluator.evaluateSideToMoveCp(pos, weights)
        if (qDepth <= 0) return standPat
        var a = alpha
        if (standPat >= beta) return beta
        if (standPat > a) a = standPat

        val captures = ChessRules.generateCaptureMoves(pos)
        if (captures.isEmpty()) return a

        val ordered = captures.sortedByDescending { m ->
            val victim = PieceCode.valueCp(m.capturedPiece)
            val attacker = PieceCode.valueCp(pos.board[m.from])
            victim * 10 - attacker + (if (m.isPromotion) 800 else 0)
        }

        for (move in ordered) {
            val next = ChessRules.makeMove(pos, move)
            val score = -quiescence(next, -beta, -a, weights, qDepth - 1)
            if (timedOut) return 0
            if (score >= beta) return beta
            if (score > a) a = score
        }
        return a
    }

    private fun orderMoves(
        pos: ChessPosition,
        moves: List<ChessMove>,
        ply: Int,
        ttMove: ChessMove?,
        weights: EvalWeights
    ): List<ChessMove> {
        val colorIdx = if (pos.sideToMove == PieceColor.WHITE) 0 else 1
        val k0f = if (ply < 32) killerFrom[ply][0] else -1
        val k0t = if (ply < 32) killerTo[ply][0] else -1
        val k1f = if (ply < 32) killerFrom[ply][1] else -1
        val k1t = if (ply < 32) killerTo[ply][1] else -1

        return moves.sortedByDescending { m ->
            when {
                ttMove != null && m.from == ttMove.from && m.to == ttMove.to -> 1_000_000
                m.isPromotion -> 800_000 + m.promotion * 1000
                m.isCapture -> {
                    val victim = PieceCode.valueCp(m.capturedPiece)
                    val attacker = PieceCode.valueCp(pos.board[m.from])
                    500_000 + victim * 16 - attacker
                }
                m.from == k0f && m.to == k0t -> 300_000
                m.from == k1f && m.to == k1t -> 250_000
                m.isCastle -> 150_000
                else -> historyTable[colorIdx][m.from][m.to] +
                    (if (weights.kingAttack > 1.5f) centerBonus(m.to) else 0)
            }
        }
    }

    private fun centerBonus(sq: Int): Int {
        val f = sq and 7
        val r = sq ushr 3
        return if (f in 2..5 && r in 2..5) 12 else 0
    }

    private fun extractMatePlies(scoreSideCp: Int): Int? {
        if (abs(scoreSideCp) < MATE_THRESHOLD) return null
        val plies = MATE_SCORE - abs(scoreSideCp)
        return if (scoreSideCp > 0) plies else -plies
    }
}
