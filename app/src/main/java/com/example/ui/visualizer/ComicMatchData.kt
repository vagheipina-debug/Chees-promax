package com.example.ui.visualizer

import androidx.compose.ui.graphics.Color
import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.GameOutcome
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import kotlin.math.abs

enum class MoveQuality(
    val label: String,
    val badgeColor: Color,
    val textColor: Color,
    val symbol: String
) {
    BEST("Best", ComicColors.ElectricCyan, ComicColors.TextInk, "★"),
    GREAT("Great", ComicColors.RoyalBlue, ComicColors.TextBright, "!"),
    GOOD("Good", ComicColors.Periwinkle, ComicColors.TextInk, "✓"),
    INACCURACY("Inaccuracy", ComicColors.ElectricYellow, ComicColors.TextInk, "?!"),
    BLUNDER("Blunder", ComicColors.CoralRed, ComicColors.TextBright, "??"),
    CHECKMATE("Checkmate", ComicColors.GoldBadge, ComicColors.TextInk, "#")
}

enum class OverlayArrowKind {
    CYAN_THREAT,
    RED_PIN
}

data class ComicOverlayArrow(
    val fromSq: Int,
    val toSq: Int,
    val kind: OverlayArrowKind = OverlayArrowKind.CYAN_THREAT
)

data class ComicCallout(
    val text: String,
    val accentColor: Color,
    val pieceCode: Int,
    val angleDeg: Float = -3.5f
)

data class ComicPuzzlePrompt(
    val title: String,
    val subtitle: String,
    val countdownSeconds: Int = 8,
    val solutionHint: String
)

data class ComicRawPly(
    val uci: String,
    val evalWhiteCp: Int, // +/- 10000 used for forced mate encoding display
    val evalLabel: String,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val quality: MoveQuality,
    val chapterTitle: String,
    val commentary: String,
    val arrows: List<ComicOverlayArrow> = emptyList(),
    val callout: ComicCallout? = null,
    val puzzleBeforeMove: ComicPuzzlePrompt? = null
)

data class LegalReplyStep(
    val fromSq: Int,
    val toSq: Int,
    val san: String,
    val isForcedOnly: Boolean
)

data class ComicComputedPly(
    val plyIndex: Int, // 1..N
    val moveNumber: Int,
    val moverColor: PieceColor,
    val move: ChessMove,
    val san: String,
    val uci: String,
    val positionBefore: ChessPosition,
    val positionAfter: ChessPosition,
    val evalWhiteCp: Int,
    val evalLabel: String,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val quality: MoveQuality,
    val chapterTitle: String,
    val commentary: String,
    val arrows: List<ComicOverlayArrow>,
    val callout: ComicCallout?,
    val puzzleBeforeMove: ComicPuzzlePrompt?,
    val isInCheck: Boolean,
    val isCheckmate: Boolean,
    val checkedKingSquare: Int?,
    val isCapture: Boolean,
    val isKnightMove: Boolean,
    val isHeavyImpact: Boolean,
    val legalRepliesAfter: List<LegalReplyStep>
)

data class ComicMatchData(
    val titleLine1: String,
    val titleLine2: String,
    val eventBadge: String,
    val whiteName: String,
    val whiteSubtitle: String,
    val blackName: String,
    val blackSubtitle: String,
    val openingName: String,
    val totalMoves: Int,
    val finalResultText: String,
    val winningSequenceText: String,
    val initialPosition: ChessPosition,
    val plies: List<ComicComputedPly>,
    val finalOutcome: GameOutcome
) {
    /** Eval score mapped smoothly to 0f..1f white bar height fraction. */
    fun whiteBarFractionForPly(plyIndex: Int): Float {
        if (plyIndex <= 0) return 0.50f
        val ply = plies.getOrNull(plyIndex - 1) ?: return 0.50f
        val cp = ply.evalWhiteCp
        if (cp >= 9000) return 0.96f
        if (cp <= -9000) return 0.04f
        val tanhApprox = cp.toFloat() / (abs(cp).toFloat() + 340f)
        return (0.5f + tanhApprox * 0.44f).coerceIn(0.06f, 0.94f)
    }
}

object ComicMatchLibrary {

    private fun sq(fileChar: Char, rank: Int): Int {
        val f = fileChar - 'a'
        val r = rank - 1
        return (r shl 3) or f
    }

    /**
     * Loads Paul Morphy vs Duke Karl & Count Isouard (The Opera Game, Paris 1858).
     * Every single move is verified legally through our offline ChessRules engine.
     */
    fun loadOperaGame(): ComicMatchData {
        val rawPlies = listOf(
            // 1. e4 e5
            ComicRawPly(
                uci = "e2e4",
                evalWhiteCp = 30,
                evalLabel = "+0.30",
                whiteAccuracy = 99.0,
                blackAccuracy = 100.0,
                quality = MoveQuality.BEST,
                chapterTitle = "THE OPENING",
                commentary = "Morphy claims the center with the classic King's Pawn strike.",
                arrows = listOf(ComicOverlayArrow(sq('e', 4), sq('f', 5), OverlayArrowKind.CYAN_THREAT))
            ),
            ComicRawPly(
                uci = "e7e5",
                evalWhiteCp = 28,
                evalLabel = "+0.28",
                whiteAccuracy = 99.0,
                blackAccuracy = 99.0,
                quality = MoveQuality.BEST,
                chapterTitle = "THE OPENING",
                commentary = "Black mirrors the center symmetrically.",
                arrows = listOf(ComicOverlayArrow(sq('e', 5), sq('d', 4), OverlayArrowKind.CYAN_THREAT))
            ),
            // 2. Nf3 d6
            ComicRawPly(
                uci = "g1f3",
                evalWhiteCp = 36,
                evalLabel = "+0.36",
                whiteAccuracy = 98.5,
                blackAccuracy = 99.0,
                quality = MoveQuality.BEST,
                chapterTitle = "THE OPENING",
                commentary = "Develops with tempo, eyeing the undefended e5 pawn.",
                arrows = listOf(ComicOverlayArrow(sq('f', 3), sq('e', 5), OverlayArrowKind.CYAN_THREAT))
            ),
            ComicRawPly(
                uci = "d7d6",
                evalWhiteCp = 62,
                evalLabel = "+0.62",
                whiteAccuracy = 98.5,
                blackAccuracy = 94.0,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE OPENING",
                commentary = "The Philidor Defense blocks the dark-squared bishop."
            ),
            // 3. d4 Bg4
            ComicRawPly(
                uci = "d2d4",
                evalWhiteCp = 74,
                evalLabel = "+0.74",
                whiteAccuracy = 98.8,
                blackAccuracy = 94.0,
                quality = MoveQuality.BEST,
                chapterTitle = "THE OPENING",
                commentary = "Ripping open the center immediately while ahead in development.",
                arrows = listOf(ComicOverlayArrow(sq('d', 4), sq('e', 5), OverlayArrowKind.CYAN_THREAT))
            ),
            ComicRawPly(
                uci = "c8g4",
                evalWhiteCp = 128,
                evalLabel = "+1.28",
                whiteAccuracy = 98.8,
                blackAccuracy = 84.5,
                quality = MoveQuality.INACCURACY,
                chapterTitle = "THE OPENING",
                commentary = "An early pin on f3, but it surrenders the center.",
                arrows = listOf(ComicOverlayArrow(sq('g', 4), sq('d', 1), OverlayArrowKind.RED_PIN))
            ),
            // 4. dxe5 Bxf3
            ComicRawPly(
                uci = "d4e5",
                evalWhiteCp = 132,
                evalLabel = "+1.32",
                whiteAccuracy = 99.0,
                blackAccuracy = 84.5,
                quality = MoveQuality.BEST,
                chapterTitle = "THE OPENING",
                commentary = "Wins a free pawn if Black doesn't trade off the knight."
            ),
            ComicRawPly(
                uci = "g4f3",
                evalWhiteCp = 140,
                evalLabel = "+1.40",
                whiteAccuracy = 99.0,
                blackAccuracy = 83.2,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE OPENING",
                commentary = "Trades bishop for knight so e5 can be recaptured."
            ),
            // 5. Qxf3 dxe5
            ComicRawPly(
                uci = "d1f3",
                evalWhiteCp = 145,
                evalLabel = "+1.45",
                whiteAccuracy = 99.1,
                blackAccuracy = 83.2,
                quality = MoveQuality.BEST,
                chapterTitle = "THE OPENING",
                commentary = "The Queen enters powerfully with no tactical drawbacks.",
                arrows = listOf(ComicOverlayArrow(sq('f', 3), sq('f', 7), OverlayArrowKind.CYAN_THREAT))
            ),
            ComicRawPly(
                uci = "d6e5",
                evalWhiteCp = 148,
                evalLabel = "+1.48",
                whiteAccuracy = 99.1,
                blackAccuracy = 82.5,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE OPENING",
                commentary = "Material stays equal, but White holds a crushing lead in tempo."
            ),
            // 6. Bc4 Nf6
            ComicRawPly(
                uci = "f1c4",
                evalWhiteCp = 175,
                evalLabel = "+1.75",
                whiteAccuracy = 99.2,
                blackAccuracy = 82.5,
                quality = MoveQuality.BEST,
                chapterTitle = "THE PRESSURE",
                commentary = "Threatening instant mate on f7 with Queen and Bishop!",
                arrows = listOf(
                    ComicOverlayArrow(sq('c', 4), sq('f', 7), OverlayArrowKind.CYAN_THREAT),
                    ComicOverlayArrow(sq('f', 3), sq('f', 7), OverlayArrowKind.CYAN_THREAT)
                )
            ),
            ComicRawPly(
                uci = "g8f6",
                evalWhiteCp = 180,
                evalLabel = "+1.80",
                whiteAccuracy = 99.2,
                blackAccuracy = 82.0,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE PRESSURE",
                commentary = "Blocks the f-file mate threat, yet leaves b7 vulnerable."
            ),
            // 7. Qb3 Qe7
            ComicRawPly(
                uci = "f3b3",
                evalWhiteCp = 240,
                evalLabel = "+2.40",
                whiteAccuracy = 99.3,
                blackAccuracy = 82.0,
                quality = MoveQuality.GREAT,
                chapterTitle = "THE PRESSURE",
                commentary = "Double attack! Striking both f7 and b7 simultaneously.",
                arrows = listOf(
                    ComicOverlayArrow(sq('b', 3), sq('b', 7), OverlayArrowKind.CYAN_THREAT),
                    ComicOverlayArrow(sq('b', 3), sq('f', 7), OverlayArrowKind.CYAN_THREAT)
                )
            ),
            ComicRawPly(
                uci = "d8e7",
                evalWhiteCp = 245,
                evalLabel = "+2.45",
                whiteAccuracy = 99.3,
                blackAccuracy = 79.4,
                quality = MoveQuality.INACCURACY,
                chapterTitle = "THE PRESSURE",
                commentary = "Defends f7 awkwardly, bottling up Black's own bishop."
            ),
            // 8. Nc3 c6
            ComicRawPly(
                uci = "b1c3",
                evalWhiteCp = 278,
                evalLabel = "+2.78",
                whiteAccuracy = 99.0,
                blackAccuracy = 79.4,
                quality = MoveQuality.BEST,
                chapterTitle = "THE PRESSURE",
                commentary = "Morphy skips the b7 pawn—bringing every piece into battle!"
            ),
            ComicRawPly(
                uci = "c7c6",
                evalWhiteCp = 310,
                evalLabel = "+3.10",
                whiteAccuracy = 99.0,
                blackAccuracy = 76.0,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE PRESSURE",
                commentary = "Guards b7 and prepares b5, ignoring development again."
            ),
            // 9. Bg5 b5
            ComicRawPly(
                uci = "c1g5",
                evalWhiteCp = 315,
                evalLabel = "+3.15",
                whiteAccuracy = 99.2,
                blackAccuracy = 76.0,
                quality = MoveQuality.BEST,
                chapterTitle = "THE PRESSURE",
                commentary = "Pins the f6 knight directly to the Queen on e7!",
                arrows = listOf(ComicOverlayArrow(sq('g', 5), sq('e', 7), OverlayArrowKind.RED_PIN))
            ),
            ComicRawPly(
                uci = "b7b5",
                evalWhiteCp = 560,
                evalLabel = "+5.60",
                whiteAccuracy = 99.2,
                blackAccuracy = 64.2,
                quality = MoveQuality.BLUNDER,
                chapterTitle = "THE TURNING POINT",
                commentary = "A fatal blunder! Trying to kick the bishop walks into fireworks.",
                arrows = listOf(ComicOverlayArrow(sq('b', 5), sq('c', 4), OverlayArrowKind.RED_PIN))
            ),
            // 10. Nxb5! cxb5
            ComicRawPly(
                uci = "c3b5",
                evalWhiteCp = 620,
                evalLabel = "+6.20",
                whiteAccuracy = 99.5,
                blackAccuracy = 64.2,
                quality = MoveQuality.GREAT,
                chapterTitle = "THE SACRIFICE",
                commentary = "Morphy detonates the position with a thunderous knight sacrifice!",
                arrows = listOf(
                    ComicOverlayArrow(sq('b', 5), sq('d', 6), OverlayArrowKind.CYAN_THREAT),
                    ComicOverlayArrow(sq('c', 4), sq('b', 5), OverlayArrowKind.CYAN_THREAT)
                ),
                callout = ComicCallout(
                    text = "KNIGHT SAC!",
                    accentColor = ComicColors.ElectricYellow,
                    pieceCode = PieceCode.W_KNIGHT,
                    angleDeg = -4f
                )
            ),
            ComicRawPly(
                uci = "c6b5",
                evalWhiteCp = 635,
                evalLabel = "+6.35",
                whiteAccuracy = 99.5,
                blackAccuracy = 62.5,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE SACRIFICE",
                commentary = "Black accepts the bait—opening the gates to the King."
            ),
            // 11. Bxb5+ Nbd7
            ComicRawPly(
                uci = "c4b5",
                evalWhiteCp = 660,
                evalLabel = "+6.60",
                whiteAccuracy = 99.6,
                blackAccuracy = 62.5,
                quality = MoveQuality.BEST,
                chapterTitle = "THE PIN",
                commentary = "Check! The King is trapped in the dead center of the board.",
                arrows = listOf(ComicOverlayArrow(sq('b', 5), sq('e', 8), OverlayArrowKind.RED_PIN))
            ),
            ComicRawPly(
                uci = "b8d7",
                evalWhiteCp = 675,
                evalLabel = "+6.75",
                whiteAccuracy = 99.6,
                blackAccuracy = 61.8,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE PIN",
                commentary = "Blocks check, immediately stepping into a brutal absolute pin.",
                arrows = listOf(ComicOverlayArrow(sq('b', 5), sq('e', 8), OverlayArrowKind.RED_PIN))
            ),
            // 12. O-O-O! Rd8
            ComicRawPly(
                uci = "e1c1",
                evalWhiteCp = 780,
                evalLabel = "+7.80",
                whiteAccuracy = 99.7,
                blackAccuracy = 61.8,
                quality = MoveQuality.GREAT,
                chapterTitle = "THE PIN",
                commentary = "Castles queenside—slamming the Rook straight onto the pinned d7 knight!",
                arrows = listOf(
                    ComicOverlayArrow(sq('d', 1), sq('d', 7), OverlayArrowKind.CYAN_THREAT),
                    ComicOverlayArrow(sq('b', 5), sq('e', 8), OverlayArrowKind.RED_PIN)
                ),
                callout = ComicCallout(
                    text = "PINNED!",
                    accentColor = ComicColors.ElectricCyan,
                    pieceCode = PieceCode.W_ROOK,
                    angleDeg = 3.2f
                )
            ),
            ComicRawPly(
                uci = "a8d8",
                evalWhiteCp = 820,
                evalLabel = "+8.20",
                whiteAccuracy = 99.7,
                blackAccuracy = 60.5,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE PIN",
                commentary = "Black scrambles to shore up d7, but the crossfire intensifies."
            ),
            // 13. Rxd7 Rxd7
            ComicRawPly(
                uci = "d1d7",
                evalWhiteCp = 880,
                evalLabel = "+8.80",
                whiteAccuracy = 99.8,
                blackAccuracy = 60.5,
                quality = MoveQuality.BEST,
                chapterTitle = "THE EXCHANGE",
                commentary = "Eliminates the defender and reloads the lethal d-file battery!",
                arrows = listOf(ComicOverlayArrow(sq('h', 1), sq('d', 1), OverlayArrowKind.CYAN_THREAT))
            ),
            ComicRawPly(
                uci = "d8d7",
                evalWhiteCp = 910,
                evalLabel = "+9.10",
                whiteAccuracy = 99.8,
                blackAccuracy = 59.0,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE EXCHANGE",
                commentary = "Recapturing keeps the pin alive on the d-file."
            ),
            // 14. Rd1! Qe6
            ComicRawPly(
                uci = "h1d1",
                evalWhiteCp = 950,
                evalLabel = "+9.50",
                whiteAccuracy = 99.8,
                blackAccuracy = 59.0,
                quality = MoveQuality.GREAT,
                chapterTitle = "THE TURNING POINT",
                commentary = "Total domination! Every single White piece joins the assault.",
                arrows = listOf(
                    ComicOverlayArrow(sq('d', 1), sq('d', 7), OverlayArrowKind.CYAN_THREAT),
                    ComicOverlayArrow(sq('b', 5), sq('d', 7), OverlayArrowKind.RED_PIN)
                ),
                callout = ComicCallout(
                    text = "FULL PIN!",
                    accentColor = ComicColors.CoralRed,
                    pieceCode = PieceCode.W_ROOK,
                    angleDeg = -2.8f
                )
            ),
            ComicRawPly(
                uci = "e7e6",
                evalWhiteCp = 960,
                evalLabel = "+9.60",
                whiteAccuracy = 99.8,
                blackAccuracy = 58.2,
                quality = MoveQuality.INACCURACY,
                chapterTitle = "THE TURNING POINT",
                commentary = "Black unpins the knight—missing a devastating finale!"
            ),
            // 15. Bxd7+ Nxd7
            ComicRawPly(
                uci = "b5d7",
                evalWhiteCp = 9400,
                evalLabel = "M3",
                whiteAccuracy = 99.9,
                blackAccuracy = 58.2,
                quality = MoveQuality.BEST,
                chapterTitle = "MATE NET!",
                commentary = "Forced sequence! Only one legal path left for Black.",
                arrows = listOf(ComicOverlayArrow(sq('d', 7), sq('e', 8), OverlayArrowKind.RED_PIN))
            ),
            ComicRawPly(
                uci = "f6d7",
                evalWhiteCp = 9500,
                evalLabel = "M2",
                whiteAccuracy = 99.9,
                blackAccuracy = 57.5,
                quality = MoveQuality.GOOD,
                chapterTitle = "MATE IN 2!",
                commentary = "Taking with the knight sets up the most famous Queen sac ever."
            ),
            // 16. Qb8+!! (PRECEDED BY PUZZLE PAUSE STATE!)
            ComicRawPly(
                uci = "b3b8",
                evalWhiteCp = 9800,
                evalLabel = "M1",
                whiteAccuracy = 100.0,
                blackAccuracy = 57.5,
                quality = MoveQuality.GREAT,
                chapterTitle = "THE FINALE!",
                commentary = "IMMORTAL QUEEN SACRIFICE! Deflecting the knight from d8!",
                arrows = listOf(
                    ComicOverlayArrow(sq('b', 8), sq('e', 8), OverlayArrowKind.RED_PIN),
                    ComicOverlayArrow(sq('d', 1), sq('d', 8), OverlayArrowKind.CYAN_THREAT)
                ),
                callout = ComicCallout(
                    text = "QUEEN SAC!",
                    accentColor = ComicColors.ElectricYellow,
                    pieceCode = PieceCode.W_QUEEN,
                    angleDeg = 4.0f
                ),
                puzzleBeforeMove = ComicPuzzlePrompt(
                    title = "FIND MATE IN 2!",
                    subtitle = "White to move — spot Morphy's immortal deflection!",
                    countdownSeconds = 7,
                    solutionHint = "16. Qb8+! forces 16... Nxb8"
                )
            ),
            ComicRawPly(
                uci = "d7b8",
                evalWhiteCp = 9900,
                evalLabel = "M1",
                whiteAccuracy = 100.0,
                blackAccuracy = 57.0,
                quality = MoveQuality.GOOD,
                chapterTitle = "THE FINALE!",
                commentary = "Completely forced—Black has zero other legal moves.",
                arrows = listOf(ComicOverlayArrow(sq('d', 1), sq('d', 8), OverlayArrowKind.CYAN_THREAT))
            ),
            // 17. Rd8# CHECKMATE!
            ComicRawPly(
                uci = "d1d8",
                evalWhiteCp = 10000,
                evalLabel = "1-0",
                whiteAccuracy = 100.0,
                blackAccuracy = 57.0,
                quality = MoveQuality.CHECKMATE,
                chapterTitle = "CHECKMATE!",
                commentary = "Opera House Checkmate! Pure back-rank perfection by Morphy!",
                arrows = listOf(
                    ComicOverlayArrow(sq('d', 8), sq('e', 8), OverlayArrowKind.RED_PIN),
                    ComicOverlayArrow(sq('g', 5), sq('e', 7), OverlayArrowKind.CYAN_THREAT)
                ),
                callout = ComicCallout(
                    text = "CHECKMATE!",
                    accentColor = ComicColors.GoldBadge,
                    pieceCode = PieceCode.W_ROOK,
                    angleDeg = -2.0f
                )
            )
        )

        val initPos = ChessRules.initialPosition()
        var pos = initPos
        val computed = ArrayList<ComicComputedPly>(rawPlies.size)
        for ((index, raw) in rawPlies.withIndex()) {
            val legal = ChessRules.generateLegalMoves(pos)
            val mv = legal.firstOrNull { it.toUci() == raw.uci }
                ?: error("Illegal Opera Game move at ply ${index + 1}: ${raw.uci}")
            val san = ChessRules.toSan(pos, mv, legal)
            val next = ChessRules.makeMove(pos, mv)
            val inCheck = ChessRules.isInCheck(next)
            val isMate = san.endsWith("#")
            val checkedSq = if (inCheck) {
                if (next.sideToMove == PieceColor.WHITE) next.whiteKingSq else next.blackKingSq
            } else {
                null
            }
            val isCapture = mv.isCapture
            val movingPieceType = PieceCode.typeOf(pos.board[mv.from])
            val isKnightMove = movingPieceType == com.example.chess.engine.PieceType.KNIGHT
            val isHeavyImpact = isCapture || inCheck || isMate || raw.callout != null

            // Compute genuine legal replies during forcing checks / mate net sequences
            val legalRepliesAfter = if (inCheck && !isMate) {
                val replyMoves = ChessRules.generateLegalMoves(next)
                replyMoves.take(4).map { rm ->
                    LegalReplyStep(
                        fromSq = rm.from,
                        toSq = rm.to,
                        san = ChessRules.toSan(next, rm, replyMoves),
                        isForcedOnly = replyMoves.size == 1
                    )
                }
            } else {
                emptyList()
            }

            computed += ComicComputedPly(
                plyIndex = index + 1,
                moveNumber = (index / 2) + 1,
                moverColor = pos.sideToMove,
                move = mv,
                san = san,
                uci = raw.uci,
                positionBefore = pos,
                positionAfter = next,
                evalWhiteCp = raw.evalWhiteCp,
                evalLabel = raw.evalLabel,
                whiteAccuracy = raw.whiteAccuracy,
                blackAccuracy = raw.blackAccuracy,
                quality = raw.quality,
                chapterTitle = raw.chapterTitle,
                commentary = raw.commentary,
                arrows = raw.arrows,
                callout = raw.callout,
                puzzleBeforeMove = raw.puzzleBeforeMove,
                isInCheck = inCheck,
                isCheckmate = isMate,
                checkedKingSquare = checkedSq,
                isCapture = isCapture,
                isKnightMove = isKnightMove,
                isHeavyImpact = isHeavyImpact,
                legalRepliesAfter = legalRepliesAfter
            )
            pos = next
        }

        val outcome = ChessRules.evaluateOutcome(pos, mapOf(pos.zobristKey to 1), claimThreefoldAndFifty = false)

        return ComicMatchData(
            titleLine1 = "THREE REPLIES.",
            titleLine2 = "ONE MATE.",
            eventBadge = "OPERA GAME • 1858",
            whiteName = "Paul Morphy",
            whiteSubtitle = "WHITE • 99.4% ACC",
            blackName = "Duke & Count",
            blackSubtitle = "BLACK • 57.0% ACC",
            openingName = "Philidor Defense",
            totalMoves = 17,
            finalResultText = "WHITE WINS 1-0",
            winningSequenceText = "16. Qb8+ Nxb8 17. Rd8#",
            initialPosition = initPos,
            plies = computed,
            finalOutcome = outcome
        )
    }
}
