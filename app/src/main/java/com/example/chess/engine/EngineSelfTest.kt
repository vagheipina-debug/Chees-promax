package com.example.chess.engine

data class SelfTestCaseResult(
    val name: String,
    val passed: Boolean,
    val details: String
)

object EngineSelfTest {

    fun perft(pos: ChessPosition, depth: Int): Long {
        if (depth == 0) return 1L
        val moves = ChessRules.generateLegalMoves(pos)
        if (depth == 1) return moves.size.toLong()
        var nodes = 0L
        for (m in moves) {
            nodes += perft(ChessRules.makeMove(pos, m), depth - 1)
        }
        return nodes
    }

    fun runAll(): List<SelfTestCaseResult> {
        val results = mutableListOf<SelfTestCaseResult>()

        // 1. Perft Initial Position (depths 1, 2, 3)
        run {
            val start = ChessRules.initialPosition()
            val d1 = perft(start, 1)
            val d2 = perft(start, 2)
            val d3 = perft(start, 3)
            val ok = d1 == 20L && d2 == 400L && d3 == 8902L
            results += SelfTestCaseResult(
                name = "Perft: Initial Position (d1–d3)",
                passed = ok,
                details = "Nodes: d1=$d1 (20), d2=$d2 (400), d3=$d3 (8902)"
            )
        }

        // 2. Perft Kiwipete (complex castling, pins, captures, EP)
        run {
            val kiwipete = ChessRules.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
            val d1 = perft(kiwipete, 1)
            val d2 = perft(kiwipete, 2)
            val ok = d1 == 48L && d2 == 2039L
            results += SelfTestCaseResult(
                name = "Perft: Kiwipete Reference (d1–d2)",
                passed = ok,
                details = "Nodes: d1=$d1 (48), d2=$d2 (2039)"
            )
        }

        // 3. Perft Endgame Pin & EP Position 3
        run {
            val pos3 = ChessRules.fromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1")
            val d1 = perft(pos3, 1)
            val d2 = perft(pos3, 2)
            val d3 = perft(pos3, 3)
            val ok = d1 == 14L && d2 == 191L && d3 == 2812L
            results += SelfTestCaseResult(
                name = "Perft: Endgame Pins & EP (d1–d3)",
                passed = ok,
                details = "Nodes: d1=$d1 (14), d2=$d2 (191), d3=$d3 (2812)"
            )
        }

        // 4. Castling through attacked squares blocked, valid b1-attacked Q-side allowed
        run {
            // f1 attacked by black rook on f8 -> O-O must be illegal; O-O-O is legal even if b1 attacked by rook on b8
            val pos = ChessRules.fromFen("1r2kr2/8/8/8/8/8/8/R3K2R w KQ - 0 1")
            val ucis = ChessRules.generateLegalMoves(pos).map { it.toUci() }.toSet()
            val ok = "e1g1" !in ucis && "e1c1" in ucis
            results += SelfTestCaseResult(
                name = "Castling Through Attacked Squares",
                passed = ok,
                details = "O-O blocked=${"e1g1" !in ucis}, O-O-O allowed=${"e1c1" in ucis}"
            )
        }

        // 5. En Passant exposing own king to horizontal check
        run {
            val pos = ChessRules.fromFen("8/8/8/8/k2pP2R/8/8/4K3 b - e3 0 1")
            val ucis = ChessRules.generateLegalMoves(pos).map { it.toUci() }.toSet()
            val ok = "d4e3" !in ucis
            results += SelfTestCaseResult(
                name = "En Passant Discovered Check Block",
                passed = ok,
                details = "Illegal horizontal EP d4e3 rejected=$ok"
            )
        }

        // 6. Pinned Piece Legality
        run {
            val pos = ChessRules.fromFen("4r3/8/8/8/8/8/4R3/4K3 w - - 0 1")
            val rookMoves = ChessRules.generateLegalMoves(pos).filter { it.from == ChessMove.parseSquare("e2") }
            val allOnEFile = rookMoves.isNotEmpty() && rookMoves.all { (it.to and 7) == 4 }
            results += SelfTestCaseResult(
                name = "Pinned Piece Ray Restriction",
                passed = allOnEFile,
                details = "Pinned rook constrained to e-file (${rookMoves.size} legal moves)"
            )
        }

        // 7. Pawn Promotion & Tactical Underpromotion
        run {
            val pos = ChessRules.fromFen("6bk/5P2/6K1/8/8/8/8/8 w - - 0 1")
            val promoMoves = ChessRules.generateLegalMoves(pos).filter { it.from == ChessMove.parseSquare("f7") }
            val hasAllFour = promoMoves.any { it.promotion == PieceType.QUEEN.code } &&
                promoMoves.any { it.promotion == PieceType.ROOK.code } &&
                promoMoves.any { it.promotion == PieceType.BISHOP.code } &&
                promoMoves.any { it.promotion == PieceType.KNIGHT.code }
            results += SelfTestCaseResult(
                name = "Promotion & Underpromotion (Q/R/B/N)",
                passed = hasAllFour,
                details = "Generated ${promoMoves.size} promotion variants"
            )
        }

        // 8. Checkmate & Stalemate Detection
        run {
            val foolMate = ChessRules.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3")
            val stalemate = ChessRules.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
            val mateOutcome = ChessRules.evaluateOutcome(foolMate, emptyMap())
            val staleOutcome = ChessRules.evaluateOutcome(stalemate, emptyMap())
            val ok = mateOutcome == GameOutcome.BlackWinsCheckmate && staleOutcome == GameOutcome.DrawStalemate
            results += SelfTestCaseResult(
                name = "Checkmate & Stalemate Detection",
                passed = ok,
                details = "Mate=${mateOutcome.detail}, Stalemate=${staleOutcome.detail}"
            )
        }

        // 9. Complete FIDE Draw Rules (3x, 5x, 50-move, 75-move, Insufficient Material)
        run {
            val mid = ChessRules.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 100 60")
            val auto75 = ChessRules.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 150 90")
            val insuff = ChessRules.fromFen("4k3/8/8/8/2b5/8/4B3/4K3 w - - 0 1") // Same-color bishops (c4 light, e2 light)
            val o50Claim = ChessRules.evaluateOutcome(mid, emptyMap(), claimThreefoldAndFifty = true)
            val o50NoClaim = ChessRules.evaluateOutcome(mid, emptyMap(), claimThreefoldAndFifty = false)
            val o75Auto = ChessRules.evaluateOutcome(auto75, emptyMap(), claimThreefoldAndFifty = false)
            val o3xClaim = ChessRules.evaluateOutcome(mid, mapOf(mid.zobristKey to 3), claimThreefoldAndFifty = true)
            val o5xAuto = ChessRules.evaluateOutcome(mid, mapOf(mid.zobristKey to 5), claimThreefoldAndFifty = false)
            val oInsuff = ChessRules.evaluateOutcome(insuff, emptyMap())

            val ok = o50Claim == GameOutcome.DrawFiftyMoveRule &&
                o50NoClaim == GameOutcome.Ongoing &&
                o75Auto == GameOutcome.DrawSeventyFiveMoveRule &&
                o3xClaim == GameOutcome.DrawThreefoldRepetition &&
                o5xAuto == GameOutcome.DrawFivefoldRepetition &&
                oInsuff == GameOutcome.DrawInsufficientMaterial
            results += SelfTestCaseResult(
                name = "FIDE Draws (3x/5x Rep, 50/75, Insuff)",
                passed = ok,
                details = "50m/75m & 3x/5x & same-color bishops verified=$ok"
            )
        }

        return results
    }
}
