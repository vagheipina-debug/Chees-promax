package com.example.chess.engine

import kotlin.math.abs

object ChessRules {
    const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    private val KNIGHT_OFFSETS = arrayOf(
        intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, -2), intArrayOf(-1, 2),
        intArrayOf(1, -2), intArrayOf(1, 2), intArrayOf(2, -1), intArrayOf(2, 1)
    )
    private val KING_OFFSETS = arrayOf(
        intArrayOf(-1, -1), intArrayOf(-1, 0), intArrayOf(-1, 1),
        intArrayOf(0, -1), intArrayOf(0, 1),
        intArrayOf(1, -1), intArrayOf(1, 0), intArrayOf(1, 1)
    )
    private val BISHOP_DIRS = arrayOf(
        intArrayOf(-1, -1), intArrayOf(-1, 1), intArrayOf(1, -1), intArrayOf(1, 1)
    )
    private val ROOK_DIRS = arrayOf(
        intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, -1), intArrayOf(0, 1)
    )

    fun initialPosition(): ChessPosition = fromFen(INITIAL_FEN)

    fun fromFen(fen: String): ChessPosition {
        val parts = fen.trim().split(Regex("\\s+"))
        require(parts.size >= 4) { "Invalid FEN: $fen" }
        val board = IntArray(64)
        val ranks = parts[0].split("/")
        require(ranks.size == 8) { "Invalid FEN board layout" }

        var wKing = -1
        var bKing = -1
        for (fenRank in 0 until 8) {
            val rank = 7 - fenRank
            var file = 0
            for (ch in ranks[fenRank]) {
                if (ch.isDigit()) {
                    file += ch - '0'
                } else {
                    val piece = PieceCode.fromFenChar(ch)
                    val sq = (rank shl 3) or file
                    board[sq] = piece
                    if (piece == PieceCode.W_KING) wKing = sq
                    if (piece == PieceCode.B_KING) bKing = sq
                    file++
                }
            }
        }
        val side = if (parts[1] == "b") PieceColor.BLACK else PieceColor.WHITE
        var castling = 0
        if (parts[2].contains('K')) castling = castling or CastlingMask.WHITE_KING
        if (parts[2].contains('Q')) castling = castling or CastlingMask.WHITE_QUEEN
        if (parts[2].contains('k')) castling = castling or CastlingMask.BLACK_KING
        if (parts[2].contains('q')) castling = castling or CastlingMask.BLACK_QUEEN

        val epSq = if (parts[3] == "-") -1 else ChessMove.parseSquare(parts[3])
        val halfMove = parts.getOrNull(4)?.toIntOrNull() ?: 0
        val fullMove = parts.getOrNull(5)?.toIntOrNull() ?: 1
        val key = Zobrist.computeKey(board, side, castling, epSq)
        return ChessPosition(board, side, castling, epSq, halfMove, fullMove, wKing, bKing, key)
    }

    fun toFen(pos: ChessPosition): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0 until 8) {
                val p = pos.board[(rank shl 3) or file]
                if (p == PieceCode.EMPTY) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(PieceCode.toFenChar(p))
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(if (pos.sideToMove == PieceColor.WHITE) " w " else " b ")
        val castlingSb = StringBuilder()
        if ((pos.castlingRights and CastlingMask.WHITE_KING) != 0) castlingSb.append('K')
        if ((pos.castlingRights and CastlingMask.WHITE_QUEEN) != 0) castlingSb.append('Q')
        if ((pos.castlingRights and CastlingMask.BLACK_KING) != 0) castlingSb.append('k')
        if ((pos.castlingRights and CastlingMask.BLACK_QUEEN) != 0) castlingSb.append('q')
        sb.append(if (castlingSb.isEmpty()) "-" else castlingSb.toString())
        sb.append(' ')
        sb.append(if (pos.enPassantSquare in 0..63) ChessMove.squareName(pos.enPassantSquare) else "-")
        sb.append(' ').append(pos.halfMoveClock).append(' ').append(pos.fullMoveNumber)
        return sb.toString()
    }

    fun isSquareAttacked(board: IntArray, sq: Int, byWhite: Boolean): Boolean {
        val r = sq ushr 3
        val f = sq and 7

        // Pawn attacks
        val enemyPawn = if (byWhite) PieceCode.W_PAWN else PieceCode.B_PAWN
        val pawnSourceRank = if (byWhite) r - 1 else r + 1
        if (pawnSourceRank in 0..7) {
            if (f > 0 && board[(pawnSourceRank shl 3) or (f - 1)] == enemyPawn) return true
            if (f < 7 && board[(pawnSourceRank shl 3) or (f + 1)] == enemyPawn) return true
        }

        // Knight attacks
        val enemyKnight = if (byWhite) PieceCode.W_KNIGHT else PieceCode.B_KNIGHT
        for (o in KNIGHT_OFFSETS) {
            val nr = r + o[0]
            val nf = f + o[1]
            if (nr in 0..7 && nf in 0..7 && board[(nr shl 3) or nf] == enemyKnight) return true
        }

        // King attacks
        val enemyKing = if (byWhite) PieceCode.W_KING else PieceCode.B_KING
        for (o in KING_OFFSETS) {
            val nr = r + o[0]
            val nf = f + o[1]
            if (nr in 0..7 && nf in 0..7 && board[(nr shl 3) or nf] == enemyKing) return true
        }

        // Diagonal sliders (Bishop / Queen)
        val enemyBishop = if (byWhite) PieceCode.W_BISHOP else PieceCode.B_BISHOP
        val enemyQueen = if (byWhite) PieceCode.W_QUEEN else PieceCode.B_QUEEN
        for (d in BISHOP_DIRS) {
            var nr = r + d[0]
            var nf = f + d[1]
            while (nr in 0..7 && nf in 0..7) {
                val p = board[(nr shl 3) or nf]
                if (p != PieceCode.EMPTY) {
                    if (p == enemyBishop || p == enemyQueen) return true
                    break
                }
                nr += d[0]
                nf += d[1]
            }
        }

        // Orthogonal sliders (Rook / Queen)
        val enemyRook = if (byWhite) PieceCode.W_ROOK else PieceCode.B_ROOK
        for (d in ROOK_DIRS) {
            var nr = r + d[0]
            var nf = f + d[1]
            while (nr in 0..7 && nf in 0..7) {
                val p = board[(nr shl 3) or nf]
                if (p != PieceCode.EMPTY) {
                    if (p == enemyRook || p == enemyQueen) return true
                    break
                }
                nr += d[0]
                nf += d[1]
            }
        }
        return false
    }

    fun isInCheck(pos: ChessPosition, color: PieceColor = pos.sideToMove): Boolean {
        val kingSq = if (color == PieceColor.WHITE) pos.whiteKingSq else pos.blackKingSq
        if (kingSq !in 0..63) return false
        return isSquareAttacked(pos.board, kingSq, byWhite = color == PieceColor.BLACK)
    }

    fun generateLegalMoves(pos: ChessPosition): List<ChessMove> =
        generateMoves(pos, capturesOnly = false)

    fun generateCaptureMoves(pos: ChessPosition): List<ChessMove> =
        generateMoves(pos, capturesOnly = true)

    private fun generateMoves(pos: ChessPosition, capturesOnly: Boolean): List<ChessMove> {
        val pseudo = ArrayList<ChessMove>(40)
        val isWhite = pos.sideToMove == PieceColor.WHITE
        val board = pos.board

        for (sq in 0 until 64) {
            val piece = board[sq]
            if (piece == PieceCode.EMPTY) continue
            if (isWhite && piece < 0) continue
            if (!isWhite && piece > 0) continue

            val r = sq ushr 3
            val f = sq and 7
            when (abs(piece)) {
                1 -> generatePawnMoves(pos, sq, r, f, isWhite, capturesOnly, pseudo)
                2 -> generateStepMoves(board, sq, r, f, isWhite, KNIGHT_OFFSETS, capturesOnly, pseudo)
                3 -> generateSlideMoves(board, sq, r, f, isWhite, BISHOP_DIRS, capturesOnly, pseudo)
                4 -> generateSlideMoves(board, sq, r, f, isWhite, ROOK_DIRS, capturesOnly, pseudo)
                5 -> {
                    generateSlideMoves(board, sq, r, f, isWhite, BISHOP_DIRS, capturesOnly, pseudo)
                    generateSlideMoves(board, sq, r, f, isWhite, ROOK_DIRS, capturesOnly, pseudo)
                }
                6 -> {
                    generateStepMoves(board, sq, r, f, isWhite, KING_OFFSETS, capturesOnly, pseudo)
                    if (!capturesOnly) {
                        generateCastlingMoves(pos, isWhite, pseudo)
                    }
                }
            }
        }

        // Strict legality filter: verify own king is NOT in check after applying the move
        val legal = ArrayList<ChessMove>(pseudo.size)
        val scratchBoard = board.copyOf()
        for (move in pseudo) {
            if (isMoveLegalOnScratch(pos, move, scratchBoard, isWhite)) {
                legal.add(move)
            }
        }
        return legal
    }

    private fun isMoveLegalOnScratch(
        pos: ChessPosition,
        move: ChessMove,
        scratch: IntArray,
        isWhite: Boolean
    ): Boolean {
        val movingPiece = scratch[move.from]
        val capturedOnTo = scratch[move.to]
        var epCapSq = -1
        var epCapPiece = PieceCode.EMPTY

        scratch[move.from] = PieceCode.EMPTY
        scratch[move.to] = if (move.promotion != 0) {
            if (isWhite) move.promotion else -move.promotion
        } else {
            movingPiece
        }

        if (move.isEnPassant) {
            epCapSq = if (isWhite) move.to - 8 else move.to + 8
            epCapPiece = scratch[epCapSq]
            scratch[epCapSq] = PieceCode.EMPTY
        }

        // Castling transit/start checks already validated during castling generation,
        // and king destination is checked right below.
        val kingSq = if (abs(movingPiece) == 6) {
            move.to
        } else {
            if (isWhite) pos.whiteKingSq else pos.blackKingSq
        }

        val kingSafe = !isSquareAttacked(scratch, kingSq, byWhite = !isWhite)

        // Restore scratch board
        scratch[move.from] = movingPiece
        scratch[move.to] = capturedOnTo
        if (epCapSq != -1) {
            scratch[epCapSq] = epCapPiece
        }
        return kingSafe
    }

    private fun generatePawnMoves(
        pos: ChessPosition,
        sq: Int,
        r: Int,
        f: Int,
        isWhite: Boolean,
        capturesOnly: Boolean,
        out: MutableList<ChessMove>
    ) {
        val board = pos.board
        val dir = if (isWhite) 1 else -1
        val startRank = if (isWhite) 1 else 6
        val promoRank = if (isWhite) 7 else 0
        val nr = r + dir
        if (nr !in 0..7) return

        // Forward pushes
        val fwdSq = (nr shl 3) or f
        if (board[fwdSq] == PieceCode.EMPTY) {
            if (nr == promoRank) {
                addPromotions(sq, fwdSq, PieceCode.EMPTY, MoveFlag.PROMOTION, out)
            } else if (!capturesOnly) {
                out.add(ChessMove(sq, fwdSq))
                if (r == startRank) {
                    val dblSq = ((r + 2 * dir) shl 3) or f
                    if (board[dblSq] == PieceCode.EMPTY) {
                        out.add(ChessMove(sq, dblSq, flags = MoveFlag.DOUBLE_PAWN_PUSH))
                    }
                }
            }
        }

        // Captures & En Passant
        for (df in intArrayOf(-1, 1)) {
            val nf = f + df
            if (nf !in 0..7) continue
            val capSq = (nr shl 3) or nf
            val target = board[capSq]
            val isEnemy = if (isWhite) target < 0 else target > 0
            if (isEnemy) {
                if (nr == promoRank) {
                    addPromotions(sq, capSq, target, MoveFlag.CAPTURE or MoveFlag.PROMOTION, out)
                } else {
                    out.add(ChessMove(sq, capSq, flags = MoveFlag.CAPTURE, capturedPiece = target))
                }
            } else if (capSq == pos.enPassantSquare) {
                val epCaptured = if (isWhite) PieceCode.B_PAWN else PieceCode.W_PAWN
                out.add(ChessMove(sq, capSq, flags = MoveFlag.EN_PASSANT or MoveFlag.CAPTURE, capturedPiece = epCaptured))
            }
        }
    }

    private fun addPromotions(from: Int, to: Int, captured: Int, flags: Int, out: MutableList<ChessMove>) {
        // Order Queen first for better default search ordering, include all underpromotions
        out.add(ChessMove(from, to, promotion = PieceType.QUEEN.code, flags = flags, capturedPiece = captured))
        out.add(ChessMove(from, to, promotion = PieceType.KNIGHT.code, flags = flags, capturedPiece = captured))
        out.add(ChessMove(from, to, promotion = PieceType.ROOK.code, flags = flags, capturedPiece = captured))
        out.add(ChessMove(from, to, promotion = PieceType.BISHOP.code, flags = flags, capturedPiece = captured))
    }

    private fun generateStepMoves(
        board: IntArray,
        sq: Int,
        r: Int,
        f: Int,
        isWhite: Boolean,
        offsets: Array<IntArray>,
        capturesOnly: Boolean,
        out: MutableList<ChessMove>
    ) {
        for (o in offsets) {
            val nr = r + o[0]
            val nf = f + o[1]
            if (nr !in 0..7 || nf !in 0..7) continue
            val toSq = (nr shl 3) or nf
            val target = board[toSq]
            if (target == PieceCode.EMPTY) {
                if (!capturesOnly) out.add(ChessMove(sq, toSq))
            } else if ((isWhite && target < 0) || (!isWhite && target > 0)) {
                out.add(ChessMove(sq, toSq, flags = MoveFlag.CAPTURE, capturedPiece = target))
            }
        }
    }

    private fun generateSlideMoves(
        board: IntArray,
        sq: Int,
        r: Int,
        f: Int,
        isWhite: Boolean,
        dirs: Array<IntArray>,
        capturesOnly: Boolean,
        out: MutableList<ChessMove>
    ) {
        for (d in dirs) {
            var nr = r + d[0]
            var nf = f + d[1]
            while (nr in 0..7 && nf in 0..7) {
                val toSq = (nr shl 3) or nf
                val target = board[toSq]
                if (target == PieceCode.EMPTY) {
                    if (!capturesOnly) out.add(ChessMove(sq, toSq))
                } else {
                    if ((isWhite && target < 0) || (!isWhite && target > 0)) {
                        out.add(ChessMove(sq, toSq, flags = MoveFlag.CAPTURE, capturedPiece = target))
                    }
                    break
                }
                nr += d[0]
                nf += d[1]
            }
        }
    }

    private fun generateCastlingMoves(pos: ChessPosition, isWhite: Boolean, out: MutableList<ChessMove>) {
        val board = pos.board
        if (isWhite) {
            if (pos.whiteKingSq != 4) return
            if (isSquareAttacked(board, 4, byWhite = false)) return
            // King-side: e1->g1 (squares f1=5, g1=6 empty & not attacked; h1=7 has white rook)
            if ((pos.castlingRights and CastlingMask.WHITE_KING) != 0 &&
                board[7] == PieceCode.W_ROOK &&
                board[5] == PieceCode.EMPTY && board[6] == PieceCode.EMPTY &&
                !isSquareAttacked(board, 5, byWhite = false) &&
                !isSquareAttacked(board, 6, byWhite = false)
            ) {
                out.add(ChessMove(4, 6, flags = MoveFlag.CASTLE_KING))
            }
            // Queen-side: e1->c1 (b1=1, c1=2, d1=3 empty; d1 & c1 not attacked; a1=0 has white rook)
            if ((pos.castlingRights and CastlingMask.WHITE_QUEEN) != 0 &&
                board[0] == PieceCode.W_ROOK &&
                board[1] == PieceCode.EMPTY && board[2] == PieceCode.EMPTY && board[3] == PieceCode.EMPTY &&
                !isSquareAttacked(board, 3, byWhite = false) &&
                !isSquareAttacked(board, 2, byWhite = false)
            ) {
                out.add(ChessMove(4, 2, flags = MoveFlag.CASTLE_QUEEN))
            }
        } else {
            if (pos.blackKingSq != 60) return
            if (isSquareAttacked(board, 60, byWhite = true)) return
            // King-side: e8->g8 (f8=61, g8=62)
            if ((pos.castlingRights and CastlingMask.BLACK_KING) != 0 &&
                board[63] == PieceCode.B_ROOK &&
                board[61] == PieceCode.EMPTY && board[62] == PieceCode.EMPTY &&
                !isSquareAttacked(board, 61, byWhite = true) &&
                !isSquareAttacked(board, 62, byWhite = true)
            ) {
                out.add(ChessMove(60, 62, flags = MoveFlag.CASTLE_KING))
            }
            // Queen-side: e8->c8 (b8=57, c8=58, d8=59)
            if ((pos.castlingRights and CastlingMask.BLACK_QUEEN) != 0 &&
                board[56] == PieceCode.B_ROOK &&
                board[57] == PieceCode.EMPTY && board[58] == PieceCode.EMPTY && board[59] == PieceCode.EMPTY &&
                !isSquareAttacked(board, 59, byWhite = true) &&
                !isSquareAttacked(board, 58, byWhite = true)
            ) {
                out.add(ChessMove(60, 58, flags = MoveFlag.CASTLE_QUEEN))
            }
        }
    }

    fun makeMove(pos: ChessPosition, move: ChessMove): ChessPosition {
        val newBoard = pos.board.copyOf()
        val isWhite = pos.sideToMove == PieceColor.WHITE
        val movingPiece = newBoard[move.from]
        val capturedPiece = newBoard[move.to]

        newBoard[move.from] = PieceCode.EMPTY
        newBoard[move.to] = if (move.promotion != 0) {
            if (isWhite) move.promotion else -move.promotion
        } else {
            movingPiece
        }

        if (move.isEnPassant) {
            val epCapSq = if (isWhite) move.to - 8 else move.to + 8
            newBoard[epCapSq] = PieceCode.EMPTY
        } else if ((move.flags and MoveFlag.CASTLE_KING) != 0) {
            if (isWhite) {
                newBoard[7] = PieceCode.EMPTY
                newBoard[5] = PieceCode.W_ROOK
            } else {
                newBoard[63] = PieceCode.EMPTY
                newBoard[61] = PieceCode.B_ROOK
            }
        } else if ((move.flags and MoveFlag.CASTLE_QUEEN) != 0) {
            if (isWhite) {
                newBoard[0] = PieceCode.EMPTY
                newBoard[3] = PieceCode.W_ROOK
            } else {
                newBoard[56] = PieceCode.EMPTY
                newBoard[59] = PieceCode.B_ROOK
            }
        }

        // Update castling rights whenever king or corner rook moves or is captured
        var newCastling = pos.castlingRights
        if (move.from == 4 || move.to == 4) {
            newCastling = newCastling and (CastlingMask.WHITE_KING or CastlingMask.WHITE_QUEEN).inv()
        }
        if (move.from == 60 || move.to == 60) {
            newCastling = newCastling and (CastlingMask.BLACK_KING or CastlingMask.BLACK_QUEEN).inv()
        }
        if (move.from == 7 || move.to == 7) newCastling = newCastling and CastlingMask.WHITE_KING.inv()
        if (move.from == 0 || move.to == 0) newCastling = newCastling and CastlingMask.WHITE_QUEEN.inv()
        if (move.from == 63 || move.to == 63) newCastling = newCastling and CastlingMask.BLACK_KING.inv()
        if (move.from == 56 || move.to == 56) newCastling = newCastling and CastlingMask.BLACK_QUEEN.inv()

        val newEp = if ((move.flags and MoveFlag.DOUBLE_PAWN_PUSH) != 0) {
            if (isWhite) move.from + 8 else move.from - 8
        } else {
            -1
        }

        val isPawnMove = abs(movingPiece) == 1
        val isCap = capturedPiece != PieceCode.EMPTY || move.isEnPassant
        val newHalfMove = if (isPawnMove || isCap) 0 else pos.halfMoveClock + 1
        val newFullMove = if (isWhite) pos.fullMoveNumber else pos.fullMoveNumber + 1
        val newWKing = if (movingPiece == PieceCode.W_KING) move.to else pos.whiteKingSq
        val newBKing = if (movingPiece == PieceCode.B_KING) move.to else pos.blackKingSq
        val nextSide = pos.sideToMove.opposite()
        val newKey = Zobrist.computeKey(newBoard, nextSide, newCastling, newEp)

        return ChessPosition(
            board = newBoard,
            sideToMove = nextSide,
            castlingRights = newCastling,
            enPassantSquare = newEp,
            halfMoveClock = newHalfMove,
            fullMoveNumber = newFullMove,
            whiteKingSq = newWKing,
            blackKingSq = newBKing,
            zobristKey = newKey
        )
    }

    fun findMoveByUci(pos: ChessPosition, uci: String): ChessMove? =
        generateLegalMoves(pos).firstOrNull { it.toUci() == uci }

    fun toSan(pos: ChessPosition, move: ChessMove, legalMoves: List<ChessMove> = generateLegalMoves(pos)): String {
        val nextPos = makeMove(pos, move)
        val nextMoves = generateLegalMoves(nextPos)
        val oppInCheck = isInCheck(nextPos, nextPos.sideToMove)
        val suffix = when {
            oppInCheck && nextMoves.isEmpty() -> "#"
            oppInCheck -> "+"
            else -> ""
        }

        if ((move.flags and MoveFlag.CASTLE_KING) != 0) return "O-O$suffix"
        if ((move.flags and MoveFlag.CASTLE_QUEEN) != 0) return "O-O-O$suffix"

        val piece = pos.board[move.from]
        val type = PieceCode.typeOf(piece) ?: return move.toUci()
        val sb = StringBuilder()

        if (type == PieceType.PAWN) {
            if (move.isCapture) {
                sb.append('a' + (move.from and 7)).append('x')
            }
            sb.append(ChessMove.squareName(move.to))
            if (move.promotion != 0) {
                val promoType = PieceType.fromCode(move.promotion)
                if (promoType != null) sb.append('=').append(promoType.sanChar)
            }
        } else {
            sb.append(type.sanChar)
            val ambiguous = legalMoves.filter {
                it != move && it.to == move.to && pos.board[it.from] == piece
            }
            if (ambiguous.isNotEmpty()) {
                val fromFile = move.from and 7
                val fromRank = move.from ushr 3
                val sameFile = ambiguous.any { (it.from and 7) == fromFile }
                val sameRank = ambiguous.any { (it.from ushr 3) == fromRank }
                when {
                    !sameFile -> sb.append('a' + fromFile)
                    !sameRank -> sb.append('1' + fromRank)
                    else -> sb.append('a' + fromFile).append('1' + fromRank)
                }
            }
            if (move.isCapture) sb.append('x')
            sb.append(ChessMove.squareName(move.to))
        }
        sb.append(suffix)
        return sb.toString()
    }

    fun isInsufficientMaterial(pos: ChessPosition): Boolean {
        var whiteMinors = 0
        var blackMinors = 0
        var whiteBishopSqColor = -1
        var blackBishopSqColor = -1

        for (sq in 0 until 64) {
            val p = pos.board[sq]
            if (p == PieceCode.EMPTY) continue
            when (abs(p)) {
                1, 4, 5 -> return false // Any pawn, rook, or queen can force mate
                2 -> {
                    if (p > 0) whiteMinors++ else blackMinors++
                }
                3 -> {
                    val sqColor = ((sq ushr 3) + (sq and 7)) and 1
                    if (p > 0) {
                        whiteMinors++
                        whiteBishopSqColor = sqColor
                    } else {
                        blackMinors++
                        blackBishopSqColor = sqColor
                    }
                }
            }
        }
        val totalMinors = whiteMinors + blackMinors
        // K vs K, K+B vs K, K+N vs K
        if (totalMinors <= 1) return true
        // K+B vs K+B on same-colored squares
        if (whiteMinors == 1 && blackMinors == 1 &&
            whiteBishopSqColor != -1 && blackBishopSqColor != -1 &&
            whiteBishopSqColor == blackBishopSqColor
        ) {
            return true
        }
        return false
    }

    fun evaluateOutcome(
        pos: ChessPosition,
        positionCounts: Map<Long, Int>,
        claimThreefoldAndFifty: Boolean = true
    ): GameOutcome {
        val legalMoves = generateLegalMoves(pos)
        if (legalMoves.isEmpty()) {
            return if (isInCheck(pos, pos.sideToMove)) {
                if (pos.sideToMove == PieceColor.WHITE) GameOutcome.BlackWinsCheckmate else GameOutcome.WhiteWinsCheckmate
            } else {
                GameOutcome.DrawStalemate
            }
        }

        // Automatic FIDE draws take precedence
        val repCount = positionCounts[pos.zobristKey] ?: 1
        if (repCount >= 5) return GameOutcome.DrawFivefoldRepetition
        if (pos.halfMoveClock >= 150) return GameOutcome.DrawSeventyFiveMoveRule
        if (isInsufficientMaterial(pos)) return GameOutcome.DrawInsufficientMaterial

        // Claimable FIDE draws
        if (claimThreefoldAndFifty) {
            if (repCount >= 3) return GameOutcome.DrawThreefoldRepetition
            if (pos.halfMoveClock >= 100) return GameOutcome.DrawFiftyMoveRule
        }
        return GameOutcome.Ongoing
    }

    fun detectGamePhase(pos: ChessPosition, ply: Int): GamePhase {
        var nonPawnMaterial = 0
        var queens = 0
        for (p in pos.board) {
            when (abs(p)) {
                2 -> nonPawnMaterial += 320
                3 -> nonPawnMaterial += 330
                4 -> nonPawnMaterial += 500
                5 -> {
                    nonPawnMaterial += 900
                    queens++
                }
            }
        }
        return when {
            nonPawnMaterial <= 2600 || (queens == 0 && nonPawnMaterial <= 3400) -> GamePhase.ENDGAME
            ply < 18 -> GamePhase.OPENING
            else -> GamePhase.MIDDLEGAME
        }
    }

    fun materialBalanceWhiteCp(pos: ChessPosition): Int {
        var score = 0
        for (p in pos.board) {
            when (p) {
                PieceCode.W_PAWN -> score += 100
                PieceCode.W_KNIGHT -> score += 300
                PieceCode.W_BISHOP -> score += 300
                PieceCode.W_ROOK -> score += 500
                PieceCode.W_QUEEN -> score += 900
                PieceCode.B_PAWN -> score -= 100
                PieceCode.B_KNIGHT -> score -= 300
                PieceCode.B_BISHOP -> score -= 300
                PieceCode.B_ROOK -> score -= 500
                PieceCode.B_QUEEN -> score -= 900
            }
        }
        return score
    }

    fun exportPgn(
        whiteName: String,
        blackName: String,
        whiteElo: String,
        blackElo: String,
        movesSan: List<String>,
        outcome: GameOutcome,
        eventName: String = "Chess Bot Battle Arena",
        ecoCode: String? = null,
        openingName: String? = null
    ): String {
        val sb = StringBuilder()
        sb.appendLine("[Event \"$eventName\"]")
        sb.appendLine("[Site \"Offline Android Arena\"]")
        sb.appendLine("[White \"$whiteName\"]")
        sb.appendLine("[Black \"$blackName\"]")
        sb.appendLine("[WhiteElo \"$whiteElo\"]")
        sb.appendLine("[BlackElo \"$blackElo\"]")
        if (!ecoCode.isNullOrBlank()) sb.appendLine("[ECO \"$ecoCode\"]")
        if (!openingName.isNullOrBlank()) sb.appendLine("[Opening \"$openingName\"]")
        sb.appendLine("[Result \"${outcome.pgnResult}\"]")
        sb.appendLine()
        for (i in movesSan.indices step 2) {
            val moveNum = (i / 2) + 1
            sb.append("$moveNum. ${movesSan[i]}")
            if (i + 1 < movesSan.size) {
                sb.append(" ${movesSan[i + 1]}")
            }
            sb.append(' ')
        }
        sb.append(outcome.pgnResult)
        return sb.toString().trim()
    }
}
