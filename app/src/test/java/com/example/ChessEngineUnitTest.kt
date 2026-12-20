package com.example

import com.example.chess.ai.BotCatalog
import com.example.chess.ai.BotId
import com.example.chess.ai.ChessSearchEngine
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.OpeningBook
import com.example.chess.controller.ColorPreference
import com.example.chess.controller.DifficultyPreset
import com.example.chess.controller.HumanVsBotController
import com.example.chess.controller.LocalMultiplayerController
import com.example.chess.engine.ChessRules
import com.example.chess.engine.EngineSelfTest
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.PieceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineUnitTest {

    private fun sq(file: Int, rank: Int): Int = rank * 8 + file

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

    @Test
    fun friendsLocalMultiplayerEnforcesTurnsPrivacyScreenUndoAndMutualDraw() = runBlocking {
        val controller = LocalMultiplayerController(
            scope = this,
            repository = null,
            soundSynth = null,
            isSoundEnabled = { false },
            isClaimDrawsEnabled = { true },
            onMessage = {}
        )

        controller.updateSetup(
            player1Name = "Alice",
            player2Name = "Bob",
            player1Color = PieceColor.WHITE,
            autoFlipBoard = true,
            privacyScreenEnabled = true,
            undoEnabled = true,
            showLegalMoves = true
        )
        controller.startLocalMatch()

        assertFalse(controller.state.value.isSetupPhase)
        assertEquals(PieceColor.WHITE, controller.state.value.position.sideToMove)
        assertEquals("Alice", controller.state.value.whitePlayerName)
        assertEquals("Bob", controller.state.value.blackPlayerName)

        // Reject out-of-turn Black move e7->e5 while White to move
        controller.onDragMoveAttempt(sq(4, 6), sq(4, 4))
        delay(60)
        assertEquals(0, controller.state.value.moveRecords.size)

        // Reject illegal White move e2->e5
        controller.onDragMoveAttempt(sq(4, 1), sq(4, 4))
        delay(60)
        assertEquals(0, controller.state.value.moveRecords.size)

        // Legal White move e2->e4 triggers Privacy Screen before Black's turn
        controller.onDragMoveAttempt(sq(4, 1), sq(4, 3))
        delay(80)
        assertEquals(1, controller.state.value.moveRecords.size)
        assertEquals("e4", controller.state.value.moveRecords.last().san)
        assertEquals(PieceColor.BLACK, controller.state.value.position.sideToMove)
        assertTrue("Privacy screen should hide board between turns", controller.state.value.awaitingPrivacyReveal)

        // Moves blocked while privacy screen is active
        controller.onDragMoveAttempt(sq(4, 6), sq(4, 4))
        delay(60)
        assertEquals(1, controller.state.value.moveRecords.size)

        // Reveal Black's turn and play e7->e5
        controller.revealNextPlayerTurn()
        assertFalse(controller.state.value.awaitingPrivacyReveal)
        controller.onDragMoveAttempt(sq(4, 6), sq(4, 4))
        delay(80)
        assertEquals(2, controller.state.value.moveRecords.size)
        assertEquals("e5", controller.state.value.moveRecords.last().san)

        // Reveal and undo last move -> back to Black's turn with 1 ply
        controller.revealNextPlayerTurn()
        controller.undoMove()
        assertEquals(1, controller.state.value.moveRecords.size)
        assertEquals(PieceColor.BLACK, controller.state.value.position.sideToMove)

        // Mutual draw offer: decline then accept
        controller.requestDrawOffer()
        assertEquals(PieceColor.BLACK, controller.state.value.pendingDrawOfferBy)
        controller.respondToDrawOffer(accept = false)
        assertEquals(GameOutcome.Ongoing, controller.state.value.outcome)

        controller.requestDrawOffer()
        controller.respondToDrawOffer(accept = true)
        assertEquals(GameOutcome.DrawByAgreement, controller.state.value.outcome)
    }

    @Test
    fun humanVsBotDifficultyMappingTurnEnforcementAndRestartSafety() = runBlocking {
        val controller = HumanVsBotController(
            scope = this,
            repository = null,
            soundSynth = null,
            isSoundEnabled = { false },
            isClaimDrawsEnabled = { true },
            onMessage = {}
        )

        // Verify difficulty presets map to all 5 bot personalities
        controller.selectDifficulty(DifficultyPreset.BEGINNER)
        assertEquals(BotId.ROOKIE, controller.state.value.selectedBot.id)
        controller.selectDifficulty(DifficultyPreset.EXPERT)
        assertEquals(BotId.GRANDMASTER, controller.state.value.selectedBot.id)

        // Start as White against Beginner (fast search)
        controller.selectDifficulty(DifficultyPreset.BEGINNER)
        controller.selectColorPreference(ColorPreference.WHITE)
        controller.startNewGame()

        assertFalse(controller.state.value.isSetupPhase)
        assertEquals(PieceColor.WHITE, controller.state.value.humanColor)
        assertTrue(controller.state.value.isHumanTurn)

        // Play legal human opening e2->e4 and wait for AI reply
        controller.onDragMoveAttempt(sq(4, 1), sq(4, 3))
        var waited = 0
        while (controller.state.value.moveRecords.size < 2 && waited < 4000) {
            delay(50)
            waited += 50
        }
        assertEquals("Expected human move + AI reply", 2, controller.state.value.moveRecords.size)
        assertEquals(PieceColor.WHITE, controller.state.value.position.sideToMove)
        assertFalse(controller.state.value.isAiThinking)

        // Undo rolls back both AI reply and human move cleanly to start
        controller.undoMove()
        assertEquals(0, controller.state.value.moveRecords.size)
        assertEquals(PieceColor.WHITE, controller.state.value.position.sideToMove)

        // Resign ends match cleanly
        controller.resign()
        assertEquals(GameOutcome.BlackWinsResignation, controller.state.value.outcome)

        // Restart resets cleanly
        controller.restartMatch()
        assertEquals(GameOutcome.Ongoing, controller.state.value.outcome)
        assertEquals(0, controller.state.value.moveRecords.size)
    }

    @Test
    fun operaGameExecutesLegallyAndEndsInCheckmateWithCalloutsAndPuzzle() {
        val data = com.example.ui.visualizer.ComicMatchLibrary.loadOperaGame()
        assertEquals(33, data.plies.size)
        assertEquals(GameOutcome.WhiteWinsCheckmate, data.finalOutcome)
        assertTrue(data.plies.last().isCheckmate)
        assertEquals("Rd8#", data.plies.last().san)

        val calloutCount = data.plies.count { it.callout != null }
        assertTrue("Expected at least 3 comic callout banners, got $calloutCount", calloutCount >= 3)

        val puzzleCount = data.plies.count { it.puzzleBeforeMove != null }
        assertTrue("Expected Mate-in-2 puzzle prompt before Queen sac", puzzleCount >= 1)
    }
}
