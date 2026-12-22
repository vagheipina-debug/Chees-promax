package com.example

import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow
import com.example.chess.ai.ChessSearchEngine
import com.example.chess.analyzer.AnalyzerUiState
import com.example.chess.analyzer.BoardStabilityTracker
import com.example.chess.analyzer.ChessboardVisionDetector
import com.example.chess.analyzer.PgnReviewEngine
import com.example.chess.analyzer.TrackingStatus
import com.example.chess.engine.ChessRules
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.chess.engine.PieceType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenAnalyzerUnitTest {

    /**
     * Renders realistic 2D chess pieces WITH black ink outlines (matching Lichess Cburnett style!)
     * inside a full mobile portrait frame with header/footer bars and optional yellow last-move highlights.
     */
    private fun renderMobileBoardFrame(
        fen: String,
        lightRgb: Int,
        darkRgb: Int,
        whiteOnBottom: Boolean,
        highlightedSquares: Set<Int> = emptySet(),
        highlightLightRgb: Int = 0xFFCDD26A.toInt(),
        highlightDarkRgb: Int = 0xFFAAA23A.toInt(),
        boardSize: Int = 360,
        topChromePx: Int = 110,
        bottomChromePx: Int = 130,
        sideMarginPx: Int = 0
    ): Triple<IntArray, Int, Int> {
        val w = boardSize + sideMarginPx * 2
        val h = boardSize + topChromePx + bottomChromePx
        val pixels = IntArray(w * h) { 0xFF161512.toInt() }
        // Draw fake Chrome URL bar & Lichess header bars to stress boundary detection
        for (y in 12 until 44) {
            for (x in 16 until w - 16) pixels[y * w + x] = 0xFF2B2D31.toInt()
        }
        for (y in (topChromePx + boardSize + 18) until (topChromePx + boardSize + 52)) {
            for (x in 12 until w - 12) pixels[y * w + x] = 0xFF262421.toInt()
        }

        val cell = boardSize / 8
        val pos = ChessRules.fromFen(fen)

        for (displayRow in 0 until 8) {
            for (displayCol in 0 until 8) {
                val rank = if (whiteOnBottom) 7 - displayRow else displayRow
                val file = if (whiteOnBottom) displayCol else 7 - displayCol
                val sq = (rank shl 3) or file
                val isLight = (rank + file) % 2 == 1
                val bg = if (sq in highlightedSquares) {
                    if (isLight) highlightLightRgb else highlightDarkRgb
                } else {
                    if (isLight) lightRgb else darkRgb
                }

                val x0 = sideMarginPx + displayCol * cell
                val y0 = topChromePx + displayRow * cell
                for (py in y0 until (y0 + cell)) {
                    for (px in x0 until (x0 + cell)) {
                        pixels[py * w + px] = bg
                    }
                }

                val piece = pos.board[sq]
                if (piece != PieceCode.EMPTY) {
                    drawOutlinedPiece(pixels, w, x0, y0, cell, piece)
                }
            }
        }
        return Triple(pixels, w, h)
    }

    private fun drawOutlinedPiece(
        pixels: IntArray,
        imgW: Int,
        x0: Int,
        y0: Int,
        cell: Int,
        piece: Int
    ) {
        val isWhite = PieceCode.colorOf(piece) == PieceColor.WHITE
        val type = PieceCode.typeOf(piece) ?: return
        val fill = if (isWhite) 0xFFFBFBFB.toInt() else 0xFF1F1F1F.toInt()
        val outline = if (isWhite) 0xFF111111.toInt() else 0xFF0A0A0A.toInt()

        val cx = x0 + cell / 2
        val padBottom = (cell * 0.14f).toInt()
        val bottomY = y0 + cell - padBottom
        val pieceH = when (type) {
            PieceType.PAWN -> (cell * 0.44f).toInt()
            PieceType.ROOK -> (cell * 0.56f).toInt()
            PieceType.KNIGHT -> (cell * 0.62f).toInt()
            PieceType.BISHOP -> (cell * 0.66f).toInt()
            PieceType.QUEEN -> (cell * 0.72f).toInt()
            PieceType.KING -> (cell * 0.76f).toInt()
        }
        val topY = (bottomY - pieceH).coerceAtLeast(y0 + 3)

        for (py in topY..bottomY) {
            val rel = (py - topY).toFloat() / (bottomY - topY).coerceAtLeast(1)
            val halfW = when (type) {
                PieceType.PAWN -> {
                    val base = if (rel > 0.65f) 0.24f else if (rel > 0.30f) 0.13f else 0.16f
                    (cell * base).toInt()
                }
                PieceType.ROOK -> (cell * 0.26f).toInt()
                PieceType.KNIGHT -> (cell * (0.18f + 0.12f * rel)).toInt()
                PieceType.BISHOP -> (cell * (0.09f + 0.20f * rel)).toInt()
                PieceType.QUEEN -> (cell * (0.31f - 0.08f * kotlin.math.abs(rel - 0.5f))).toInt()
                PieceType.KING -> (cell * (0.20f + 0.08f * kotlin.math.sin(rel * Math.PI).toFloat())).toInt()
            }
            val shiftX = if (type == PieceType.KNIGHT && rel < 0.55f) -(cell * 0.11f).toInt() else 0
            val left = (cx + shiftX - halfW).coerceAtLeast(x0 + 2)
            val right = (cx + shiftX + halfW).coerceAtMost(x0 + cell - 2)
            for (px in left..right) {
                val isBorder = px <= left + 1 || px >= right - 1 || py <= topY + 1 || py >= bottomY - 1
                pixels[py * imgW + px] = if (isBorder) outline else fill
            }
        }
    }

    @Test
    fun testA_standardStartPositionZeroPhantomRooksAndCorrectEmptySquares() {
        val (pixels, w, h) = renderMobileBoardFrame(
            fen = ChessRules.INITIAL_FEN,
            lightRgb = 0xFFF0D9B5.toInt(),
            darkRgb = 0xFFB58863.toInt(),
            whiteOnBottom = true
        )
        val res = ChessboardVisionDetector.analyzePixels(pixels, w, h)
        assertTrue("Board must be detected: ${res.statusMessage}", res.detected)
        assertTrue("White should be on bottom", res.whiteOnBottom)
        assertEquals(64, res.squareConfidences.size)

        // CRITICAL REGRESSION TEST: Ranks 3..6 (squares 16..47) MUST ALL BE EMPTY — ZERO phantom white rooks!
        for (sq in 16..47) {
            assertEquals(
                "Square $sq (rank ${(sq ushr 3) + 1}) must be EMPTY, got ${PieceCode.toFenChar(res.boardArray[sq])}",
                PieceCode.EMPTY,
                res.boardArray[sq]
            )
        }

        // Verify all 16 White pieces are on ranks 1..2 and all 16 Black pieces are on ranks 7..8
        var whiteCount = 0
        var blackCount = 0
        for (sq in 0..15) if (PieceCode.isWhite(res.boardArray[sq])) whiteCount++
        for (sq in 48..63) if (PieceCode.isBlack(res.boardArray[sq])) blackCount++
        assertEquals("Expected 16 White pieces on ranks 1–2", 16, whiteCount)
        assertEquals("Expected 16 Black pieces on ranks 7–8", 16, blackCount)
    }

    @Test
    fun testB_afterE4WithLichessYellowHighlightsNoPhantomRooks() {
        val fenAfterE4 = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        val e2 = 12 // rank 1, file 4
        val e4 = 28 // rank 3, file 4
        val (pixels, w, h) = renderMobileBoardFrame(
            fen = fenAfterE4,
            lightRgb = 0xFFF0D9B5.toInt(),
            darkRgb = 0xFFB58863.toInt(),
            whiteOnBottom = true,
            highlightedSquares = setOf(e2, e4)
        )
        val res = ChessboardVisionDetector.analyzePixels(pixels, w, h)
        assertTrue(res.detected)
        assertEquals("Highlighted empty square e2 must stay EMPTY", PieceCode.EMPTY, res.boardArray[e2])
        assertTrue("Highlighted square e4 must contain a White piece", PieceCode.isWhite(res.boardArray[e4]))

        // All other 31 middle squares must remain EMPTY
        for (sq in 16..47) {
            if (sq == e4) continue
            assertEquals("Square $sq must be EMPTY (no phantom rooks)", PieceCode.EMPTY, res.boardArray[sq])
        }
    }

    @Test
    fun testC_and_testD_multipleLichessThemesAndBothOrientations() {
        val themes = listOf(
            "Lichess Brown" to (0xFFF0D9B5.toInt() to 0xFFB58863.toInt()),
            "Classic Green" to (0xFFEBECD0.toInt() to 0xFF739552.toInt()),
            "Periwinkle Blue" to (0xFFF0F0F8.toInt() to 0xFF7B7EB8.toInt()),
            "Slate" to (0xFFDDE2E6.toInt() to 0xFF6B7785.toInt())
        )
        for ((name, colors) in themes) {
            for (whiteBottom in listOf(true, false)) {
                val (pixels, w, h) = renderMobileBoardFrame(
                    fen = ChessRules.INITIAL_FEN,
                    lightRgb = colors.first,
                    darkRgb = colors.second,
                    whiteOnBottom = whiteBottom
                )
                val res = ChessboardVisionDetector.analyzePixels(pixels, w, h)
                assertTrue("$name (whiteBottom=$whiteBottom) should detect board", res.detected)
                assertEquals("$name orientation", whiteBottom, res.whiteOnBottom)
                // Zero phantom pieces on ranks 3..6
                val middleOccupied = (16..47).count { res.boardArray[it] != PieceCode.EMPTY }
                assertEquals("$name (whiteBottom=$whiteBottom) must have 0 pieces on ranks 3–6", 0, middleOccupied)
                assertTrue("$name should have high boundary confidence", res.confidenceBreakdown.boundaryConfidence >= 0.7f)

                // Fingerprint cache hit check
                val cached = ChessboardVisionDetector.analyzePixels(pixels, w, h, lastFingerprint = res.positionFingerprint)
                assertTrue(cached.isCacheHit)
                assertEquals("", cached.fen)
            }
        }
    }

    @Test
    fun testG_floatingPanelMaskOverRank8StillDetectsBoardAndIgnoresPanelText() {
        val fen = "r1bqkbnr/pppp1ppp/2n5/4p1N1/4P3/8/PPPP1PPP/RNBQKB1R b KQkq - 3 3"
        val (pixels, w, h) = renderMobileBoardFrame(
            fen = fen,
            lightRgb = 0xFFF0D9B5.toInt(),
            darkRgb = 0xFFB58863.toInt(),
            whiteOnBottom = true,
            highlightedSquares = setOf((5 shl 3) or 6, (4 shl 3) or 6)
        )

        // Simulate our dark floating controller panel overlapping rank 8 (a8..f8) with bright button text
        val mask = com.example.chess.analyzer.BoardBounds(left = 8, top = 70, right = 268, bottom = 152)
        for (y in mask.top..mask.bottom) {
            for (x in mask.left..mask.right) {
                pixels[y * w + x] = 0xFF0E1624.toInt()
            }
        }
        // Bright text/buttons inside the floating panel
        for (bx in listOf(30, 80, 130, 180, 230)) {
            for (y in 115..140) {
                for (x in bx..(bx + 24)) pixels[y * w + x] = 0xFFF5F5F5.toInt()
            }
        }

        val res = ChessboardVisionDetector.analyzePixels(pixels, w, h, maskedRect = mask)
        assertTrue("Board must STILL be detected when floating panel masks part of rank 8: ${res.statusMessage}", res.detected)
        assertTrue("Boundary confidence should remain strong", res.confidenceBreakdown.boundaryConfidence >= 0.6f)
        // Masked rank 8 squares (a8..f8 = 56..61) must NOT hallucinate white kings/pieces
        for (sq in 56..61) {
            assertEquals("Masked square $sq must stay EMPTY, got ${PieceCode.toFenChar(res.boardArray[sq])}", PieceCode.EMPTY, res.boardArray[sq])
        }
    }

    @Test
    fun validationRejectsImpossibleBoardsWithPhantomRooksAndMissingKings() {
        val bogusBoard = IntArray(64) { PieceCode.EMPTY }
        // Fill alternating squares with 16 White Rooks and zero Kings
        for (sq in 16..47 step 2) bogusBoard[sq] = PieceCode.W_ROOK
        val valRes = ChessboardVisionDetector.validatePosition(bogusBoard)
        assertFalse("Impossible board with 16 white rooks and 0 kings must be INVALID", valRes.isValid)
        assertTrue(valRes.issues.any { it.contains("White king", ignoreCase = true) })
        assertTrue(valRes.issues.any { it.contains("Black king", ignoreCase = true) })
        assertTrue(valRes.issues.any { it.contains("Unrealistic", ignoreCase = true) || it.contains("Too many", ignoreCase = true) })

        // Pawn on rank 1 must be rejected
        val pawnRank1 = IntArray(64) { PieceCode.EMPTY }
        pawnRank1[4] = PieceCode.W_KING
        pawnRank1[60] = PieceCode.B_KING
        pawnRank1[0] = PieceCode.W_PAWN
        assertFalse(ChessboardVisionDetector.validatePosition(pawnRank1).isValid)

        // Valid midgame position MUST be accepted
        val validMid = ChessRules.fromFen("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4")
        assertTrue(ChessboardVisionDetector.validatePosition(validMid.board).isValid)
    }

    @Test
    fun stabilityTrackerDebouncesAndTimesOutNeverStuck() {
        val tracker = BoardStabilityTracker(requiredStableFrames = 2, confirmationTimeoutMs = 3_000L)

        val d1 = tracker.observe(1001L, nowMs = 0L)
        assertTrue(d1.shouldCommit)
        assertEquals(TrackingStatus.CONFIRMED, d1.trackingStatus)

        val wait = tracker.observe(2002L, nowMs = 500L)
        assertFalse(wait.shouldCommit)
        assertEquals(1, wait.pendingFrames)
        assertEquals(TrackingStatus.WAITING_STABLE, wait.trackingStatus)

        // Simulate single-app pause where no second frame arrives for 4 seconds
        val timedOut = tracker.checkTimeout(nowMs = 4_500L)
        assertNotNull("Timeout must resolve stalled pending frame", timedOut)
        assertTrue(timedOut!!.timedOut)
        assertEquals(TrackingStatus.RESYNC_REQUIRED, timedOut.trackingStatus)
    }

    @Test
    fun testF_fairPlayGuardHidesEffectiveArrows() {
        val arrow = BoardArrow(12, 28, ArrowType.BEST, "e4")
        val stateOff = AnalyzerUiState(
            arrows = listOf(arrow),
            showArrows = true,
            fairPlayDisableRecommendations = false
        )
        assertEquals(1, stateOff.effectiveArrows.size)

        val stateOn = stateOff.copy(fairPlayDisableRecommendations = true)
        assertTrue("Fair-Play Guard must suppress all arrows", stateOn.effectiveArrows.isEmpty())
    }

    @Test
    fun operaGamePgnParsesAll33PliesAndPracticePuzzlesAreValid() {
        val moves = PgnReviewEngine.parsePgnMoves(PgnReviewEngine.SAMPLE_OPERA_PGN)
        assertEquals(33, moves.size)
        var pos = ChessRules.initialPosition()
        for (mv in moves) {
            val legal = ChessRules.generateLegalMoves(pos)
            assertTrue(legal.any { it.toUci() == mv.toUci() })
            pos = ChessRules.makeMove(pos, mv)
        }
        assertEquals(GameOutcome.WhiteWinsCheckmate, ChessRules.evaluateOutcome(pos, mapOf(pos.zobristKey to 1), false))

        for (puzzle in PgnReviewEngine.practicePuzzles) {
            val pPos = ChessRules.fromFen(puzzle.fen)
            val legal = ChessRules.generateLegalMoves(pPos)
            assertNotNull("Puzzle ${puzzle.id} solution must be legal", legal.firstOrNull { it.toUci() == puzzle.bestMoveUci })
        }
    }

    @Test
    fun searchEngineFindsMateInOneAndDetectsStalemate() = runBlocking {
        val engine = ChessSearchEngine()
        val matePos = ChessRules.fromFen("6k1/5ppp/8/8/8/1Q6/5PPP/4R1K1 w - - 0 1")
        val analysis = engine.analyzePositionMultiPv(matePos, maxDepth = 2, timeBudgetMs = 250L, multiPvCount = 2)
        assertEquals("e1e8", analysis.lines.first().firstMove.toUci())
        assertTrue(analysis.lines.first().firstMoveSan.endsWith("#"))

        val stalematePos = ChessRules.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertEquals(GameOutcome.DrawStalemate, ChessRules.evaluateOutcome(stalematePos, mapOf(stalematePos.zobristKey to 1), false))
    }
}
