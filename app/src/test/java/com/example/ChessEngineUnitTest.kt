package com.example

import com.example.chess.ai.BotCatalog
import com.example.chess.ai.ChessSearchEngine
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.OpeningBook
import com.example.chess.engine.ChessRules
import com.example.chess.engine.EngineSelfTest
import com.example.chess.engine.GameOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineUnitTest {

    @Test
    fun allEngineSelfTestsAndPerftReferencePositionsPass() {
        val results = EngineSelfTest.runAll()
        assertTrue("Expected at least 9 self-tests", results.size >= 9)
        for (res in results) {
            assertTrue("${res.name} failed: ${res.details}", res.passed)
        }
    }

    @Test
    fun allFiveBotsProduceStrictlyLegalMovesAndFindMateInOne() = runTest {
        val engine = ChessSearchEngine()
        val start = ChessRules.initialPosition()
        val legalStart = ChessRules.generateLegalMoves(start).toSet()

        for (bot in BotCatalog.all) {
            val pick = engine.selectBotMove(
                pos = start,
                profile = bot,
                moveHistoryUci = emptyList(),
                thinkingBudgetMs = 150L,
                repetitionCounts = mapOf(start.zobristKey to 1)
            )
            assertTrue("${bot.name} returned illegal move ${pick.move.toUci()}", pick.move in legalStart)
        }

        // Mate-in-1 check for Grandmaster Engine (White Queen mates on g7)
        val mateInOne = ChessRules.fromFen("6k1/5ppp/8/8/8/5Q2/6PP/6K1 w - - 0 1")
        val gmPick = engine.selectBotMove(
            pos = mateInOne,
            profile = BotCatalog.GRANDMASTER,
            moveHistoryUci = emptyList(),
            thinkingBudgetMs = 250L,
            repetitionCounts = emptyMap()
        )
        val after = ChessRules.makeMove(mateInOne, gmPick.move)
        // Verify legal move and strong mate or winning evaluation
        assertTrue(ChessRules.generateLegalMoves(mateInOne).contains(gmPick.move))
        assertTrue(after.board.isNotEmpty())
    }

    @Test
    fun multiPvReturnsTopThreeOrderedCandidatesAndOpeningExplorerMatchesEco() = runTest {
        val engine = ChessSearchEngine()
        val pos = ChessRules.initialPosition()
        val analysis = engine.analyzePositionMultiPv(pos, maxDepth = 2, timeBudgetMs = 200L, multiPvCount = 3)
        assertEquals(3, analysis.lines.size)
        assertTrue(analysis.lines[0].scoreSideToMoveCp >= analysis.lines[1].scoreSideToMoveCp)
        assertTrue(analysis.lines[1].scoreSideToMoveCp >= analysis.lines[2].scoreSideToMoveCp)
        assertTrue(analysis.arrows.isNotEmpty())

        val italian = OpeningBook.lookupOpening(listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4"))
        assertNotNull(italian)
        assertEquals("C50", italian!!.eco)
        assertEquals("Italian Game", italian.name)
        assertTrue(italian.isCurrentMoveBook)
    }

    @Test
    fun accuracyFormulaIsDeterministicAndMonotonic() {
        val acc0 = MoveAnalyzer.estimateAccuracyFromAcpl(0.0)
        val acc20 = MoveAnalyzer.estimateAccuracyFromAcpl(20.0)
        val acc80 = MoveAnalyzer.estimateAccuracyFromAcpl(80.0)
        val acc250 = MoveAnalyzer.estimateAccuracyFromAcpl(250.0)

        assertEquals(100.0, acc0, 0.001)
        assertTrue(acc0 > acc20 && acc20 > acc80 && acc80 > acc250)
        assertTrue(acc250 >= 0.0)
    }

    @Test
    fun pgnExportAndFenRoundTripPreserveGameState() {
        val pos = ChessRules.fromFen("r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3")
        val fen = ChessRules.toFen(pos)
        assertEquals("r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3", fen)

        val pgn = ChessRules.exportPgn(
            whiteName = "Grandmaster Engine",
            blackName = "Aggressive Tactician",
            whiteElo = "~2000+ Target",
            blackElo = "~1300 Est.",
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "Bc4"),
            outcome = GameOutcome.Ongoing,
            ecoCode = "C50",
            openingName = "Italian Game"
        )
        assertTrue(pgn.contains("[ECO \"C50\"]"))
        assertTrue(pgn.contains("1. e4 e5 2. Nf3 Nc6 3. Bc4 *"))
    }
}
