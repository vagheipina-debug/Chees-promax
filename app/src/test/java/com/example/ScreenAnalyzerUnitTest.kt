package com.example

import com.example.chess.ai.ChessSearchEngine
import com.example.chess.analyzer.BoardStabilityTracker
import com.example.chess.analyzer.ChessboardVisionDetector
import com.example.chess.analyzer.PgnReviewEngine
import com.example.chess.engine.ChessRules
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenAnalyzerUnitTest {

    private fun renderSyntheticBoard(
        lightRgb: Int,
        darkRgb: Int,
        whiteOnBottom: Boolean,
        boardSize: Int = 320,
        margin: Int = 32
    ): Triple<IntArray, Int, Int> {
        val w = boardSize + margin * 2
        val h = boardSize + margin * 2
        val pixels = IntArray(w * h) { 0xFF10131A.toInt() }
        val cell = boardSize / 8
        val pos = ChessRules.initialPosition()

        for (displayRow in 0 until 8) {
            for (displayCol in 0 until 8) {
                val rank = if (whiteOnBottom) 7 - displayRow else displayRow
                val file = if (whiteOnBottom) displayCol else 7 - displayCol
                val isLight = (rank + file) % 2 == 1
                val bg = if (isLight) lightRgb else darkRgb
                val sq = rank * 8 + file
                val piece = pos.board[sq]

                val x0 = margin + displayCol * cell
                val y0 = margin + displayRow * cell
                for (py in y0 until (y0 + cell)) {
                    for (px in x0 until (x0 + cell)) {
                        pixels[py * w + px] = bg
                    }
                }

                if (piece != PieceCode.EMPTY) {
                    val isWhite = PieceCode.colorOf(piece) == PieceColor.WHITE
                    val fg = if (isWhite) 0xFFF8FAFC.toInt() else 0xFF181C24.toInt()
                    val cx = x0 + cell / 2
                    val cy = y0 + cell / 2
                    val r = (cell * 0.28f).toInt().coerceAtLeast(4)
                    val topY = when {
                        PieceCode.typeOf(piece)?.name == "KING" || PieceCode.typeOf(piece)?.name == "QUEEN" -> cy - (r * 1.25f).toInt()
                        else -> cy - r
                    }
                    val botY = cy + r
                    for (py in topY.coerceAtLeast(y0 + 2)..botY.coerceAtMost(y0 + cell - 2)) {
                        val frac = (py - topY).toFloat() / (botY - topY).coerceAtLeast(1)
                        val halfW = (r * (0.45f + 0.5f * frac)).toInt()
                        for (px in (cx - halfW).coerceAtLeast(x0 + 2)..(cx + halfW).coerceAtMost(x0 + cell - 2)) {
                            pixels[py * w + px] = fg
                        }
                    }
                }
            }
        }
        return Triple(pixels, w, h)
    }

    @Test
    fun stabilityTrackerDebouncesAnimationsAndSupportsResync() {
        val tracker = BoardStabilityTracker(requiredStableFrames = 2)

        val d1 = tracker.observe(1001L)
        assertTrue("First frame should commit immediately", d1.shouldCommit)
        assertTrue(d1.isStable)

        val same = tracker.observe(1001L)
        assertFalse("Unchanged frame should not re-commit", same.shouldCommit)
        assertTrue(same.isStable)

        // Mid-animation transient frame
        val anim1 = tracker.observe(2002L)
        assertFalse("Single transient frame should wait for confirmation", anim1.shouldCommit)
        assertFalse(anim1.isStable)
        assertEquals(1, anim1.pendingFrames)

        // Different transient frame resets counter
        val anim2 = tracker.observe(3003L)
        assertFalse(anim2.shouldCommit)
        assertEquals(1, anim2.pendingFrames)

        // Repeated stable frame confirms new board
        val stable2 = tracker.observe(3003L)
        assertTrue("Second matching frame should confirm position", stable2.shouldCommit)
        assertTrue(stable2.isStable)
        assertEquals(3003L, stable2.confirmedFingerprint)

        // Manual resync resets state
        tracker.reset()
        val afterReset = tracker.observe(3003L)
        assertTrue("After reset, next frame should commit", afterReset.shouldCommit)
    }

    @Test
    fun visionDetectorHandlesMultipleThemesAndBothOrientations() {
        val themes = listOf(
            "Classic Green" to (0xFFEBECD0.toInt() to 0xFF739552.toInt()),
            "Tournament Wood" to (0xFFF0D9B5.toInt() to 0xFFB58863.toInt()),
            "Periwinkle Blue" to (0xFFF0F0F8.toInt() to 0xFF7B7EB8.toInt())
        )

        for ((name, colors) in themes) {
            for (whiteOnBottom in listOf(true, false)) {
                val (pixels, w, h) = renderSyntheticBoard(
                    lightRgb = colors.first,
                    darkRgb = colors.second,
                    whiteOnBottom = whiteOnBottom
                )
                val res = ChessboardVisionDetector.analyzePixels(pixels, w, h)
                assertTrue("$name (whiteBottom=$whiteOnBottom) should detect 8x8 board", res.detected)
                assertEquals("$name should return 64 square confidences", 64, res.squareConfidences.size)
                assertEquals("$name orientation detection", whiteOnBottom, res.whiteOnBottom)
                assertTrue("$name FEN must be non-empty", res.fen.isNotBlank())
                val parsed = ChessRules.fromFen(res.fen)
                assertNotNull("$name FEN must parse cleanly via ChessRules.fromFen", parsed)

                // Verify fingerprint caching skips unchanged frame
                val cached = ChessboardVisionDetector.analyzePixels(
                    pixels, w, h,
                    lastFingerprint = res.positionFingerprint
                )
                assertTrue(cached.detected)
                assertEquals("Unchanged fingerprint should return blank FEN cache hit", "", cached.fen)
            }
        }
    }

    @Test
    fun operaGamePgnParsesAll33PliesAndEndsInCheckmate() {
        val moves = PgnReviewEngine.parsePgnMoves(PgnReviewEngine.SAMPLE_OPERA_PGN)
        assertEquals("Opera Game should parse all 33 plies", 33, moves.size)

        var pos = ChessRules.initialPosition()
        for (mv in moves) {
            val legal = ChessRules.generateLegalMoves(pos)
            assertTrue("Parsed move ${mv.toUci()} must be legal", legal.any { it.toUci() == mv.toUci() })
            pos = ChessRules.makeMove(pos, mv)
        }
        val outcome = ChessRules.evaluateOutcome(pos, mapOf(pos.zobristKey to 1), false)
        assertTrue("Final position must be checkmate (17. Rd8#)", outcome == GameOutcome.WhiteWinsCheckmate)
    }

    @Test
    fun allPracticePuzzlesHaveValidFenAndLegalSolutions() {
        assertTrue("Should have curated practice puzzles", PgnReviewEngine.practicePuzzles.size >= 4)
        for (puzzle in PgnReviewEngine.practicePuzzles) {
            val pos = ChessRules.fromFen(puzzle.fen)
            val legal = ChessRules.generateLegalMoves(pos)
            val match = legal.firstOrNull { it.toUci() == puzzle.bestMoveUci }
            assertNotNull("Puzzle '${puzzle.id}' bestMoveUci ${puzzle.bestMoveUci} must be legal in ${puzzle.fen}", match)

            val bestFeedback = PgnReviewEngine.explainPracticeAttempt(puzzle, puzzle.bestMoveSan, puzzle.bestMoveUci, 0)
            assertTrue(bestFeedback.isBest)
            assertTrue(bestFeedback.message.isNotBlank())

            val weakFeedback = PgnReviewEngine.explainPracticeAttempt(puzzle, "a3", "a2a3", -320)
            assertFalse(weakFeedback.isBest)
            assertTrue(weakFeedback.message.contains("a3"))
        }
    }

    @Test
    fun pgnReviewEngineClassifiesPliesAndReturnsArrows() = runBlocking {
        val shortPgn = "1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7#"
        val reviewed = PgnReviewEngine.reviewPgnGame(
            pgnText = shortPgn,
            analysisDepth = 1,
            onProgressPct = {}
        )
        assertEquals(7, reviewed.size)
        assertTrue(reviewed.all { it.explanation.isNotBlank() })
        assertTrue(reviewed.first().arrows.isNotEmpty())
        assertEquals("Qxf7#", reviewed.last().san)
    }

    @Test
    fun searchEngineFindsMateInOneAndDetectsStalemate() = runBlocking {
        val engine = ChessSearchEngine()
        // Back-rank mate in 1: Re8#
        val matePos = ChessRules.fromFen("6k1/5ppp/8/8/8/1Q6/5PPP/4R1K1 w - - 0 1")
        val analysis = engine.analyzePositionMultiPv(matePos, maxDepth = 2, timeBudgetMs = 250L, multiPvCount = 2)
        assertTrue(analysis.lines.isNotEmpty())
        val best = analysis.lines.first()
        assertEquals("e1e8", best.firstMove.toUci())
        assertTrue(best.firstMoveSan.endsWith("#"))

        // Classic stalemate
        val stalematePos = ChessRules.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        val outcome = ChessRules.evaluateOutcome(stalematePos, mapOf(stalematePos.zobristKey to 1), false)
        assertTrue("Expected stalemate outcome", outcome == GameOutcome.DrawStalemate)
    }
}
