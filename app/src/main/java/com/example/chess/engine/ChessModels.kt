package com.example.chess.engine

import kotlin.math.abs

enum class PieceColor {
    WHITE, BLACK;

    fun opposite(): PieceColor = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(val code: Int, val valueCp: Int, val sanChar: String, val unicodeWhite: String, val unicodeBlack: String) {
    PAWN(1, 100, "", "♙", "♟"),
    KNIGHT(2, 320, "N", "♘", "♞"),
    BISHOP(3, 330, "B", "♗", "♝"),
    ROOK(4, 500, "R", "♖", "♜"),
    QUEEN(5, 900, "Q", "♕", "♛"),
    KING(6, 20000, "K", "♔", "♚");

    companion object {
        fun fromCode(absCode: Int): PieceType? = when (absCode) {
            1 -> PAWN
            2 -> KNIGHT
            3 -> BISHOP
            4 -> ROOK
            5 -> QUEEN
            6 -> KING
            else -> null
        }
    }
}

object PieceCode {
    const val EMPTY = 0
    const val W_PAWN = 1
    const val W_KNIGHT = 2
    const val W_BISHOP = 3
    const val W_ROOK = 4
    const val W_QUEEN = 5
    const val W_KING = 6
    const val B_PAWN = -1
    const val B_KNIGHT = -2
    const val B_BISHOP = -3
    const val B_ROOK = -4
    const val B_QUEEN = -5
    const val B_KING = -6

    fun of(color: PieceColor, type: PieceType): Int =
        if (color == PieceColor.WHITE) type.code else -type.code

    fun isWhite(piece: Int): Boolean = piece > 0
    fun isBlack(piece: Int): Boolean = piece < 0
    fun colorOf(piece: Int): PieceColor? = when {
        piece > 0 -> PieceColor.WHITE
        piece < 0 -> PieceColor.BLACK
        else -> null
    }

    fun typeOf(piece: Int): PieceType? = PieceType.fromCode(abs(piece))

    fun valueCp(piece: Int): Int = when (abs(piece)) {
        1 -> 100
        2 -> 320
        3 -> 330
        4 -> 500
        5 -> 900
        6 -> 20000
        else -> 0
    }

    fun toZobristIndex(piece: Int): Int = when {
        piece > 0 -> piece - 1
        piece < 0 -> 6 + (-piece - 1)
        else -> -1
    }

    fun toFenChar(piece: Int): Char = when (piece) {
        W_PAWN -> 'P'
        W_KNIGHT -> 'N'
        W_BISHOP -> 'B'
        W_ROOK -> 'R'
        W_QUEEN -> 'Q'
        W_KING -> 'K'
        B_PAWN -> 'p'
        B_KNIGHT -> 'n'
        B_BISHOP -> 'b'
        B_ROOK -> 'r'
        B_QUEEN -> 'q'
        B_KING -> 'k'
        else -> ' '
    }

    fun fromFenChar(c: Char): Int = when (c) {
        'P' -> W_PAWN
        'N' -> W_KNIGHT
        'B' -> W_BISHOP
        'R' -> W_ROOK
        'Q' -> W_QUEEN
        'K' -> W_KING
        'p' -> B_PAWN
        'n' -> B_KNIGHT
        'b' -> B_BISHOP
        'r' -> B_ROOK
        'q' -> B_QUEEN
        'k' -> B_KING
        else -> EMPTY
    }
}

object CastlingMask {
    const val WHITE_KING = 1
    const val WHITE_QUEEN = 2
    const val BLACK_KING = 4
    const val BLACK_QUEEN = 8
    const val ALL = 15
}

object MoveFlag {
    const val NORMAL = 0
    const val CAPTURE = 1
    const val DOUBLE_PAWN_PUSH = 2
    const val EN_PASSANT = 4
    const val CASTLE_KING = 8
    const val CASTLE_QUEEN = 16
    const val PROMOTION = 32
}

data class ChessMove(
    val from: Int,
    val to: Int,
    val promotion: Int = 0, // Positive PieceType.code (2..5)
    val flags: Int = MoveFlag.NORMAL,
    val capturedPiece: Int = PieceCode.EMPTY
) {
    val isCapture: Boolean get() = (flags and MoveFlag.CAPTURE) != 0 || (flags and MoveFlag.EN_PASSANT) != 0
    val isEnPassant: Boolean get() = (flags and MoveFlag.EN_PASSANT) != 0
    val isCastle: Boolean get() = (flags and (MoveFlag.CASTLE_KING or MoveFlag.CASTLE_QUEEN)) != 0
    val isPromotion: Boolean get() = promotion != 0

    fun toUci(): String {
        val f = squareName(from)
        val t = squareName(to)
        val p = when (promotion) {
            2 -> "n"
            3 -> "b"
            4 -> "r"
            5 -> "q"
            else -> ""
        }
        return "$f$t$p"
    }

    companion object {
        fun squareName(sq: Int): String {
            val file = sq and 7
            val rank = sq ushr 3
            return "${'a' + file}${'1' + rank}"
        }

        fun parseSquare(name: String): Int {
            if (name.length != 2) return -1
            val file = name[0] - 'a'
            val rank = name[1] - '1'
            if (file !in 0..7 || rank !in 0..7) return -1
            return (rank shl 3) or file
        }
    }
}

class ChessPosition(
    val board: IntArray,
    val sideToMove: PieceColor,
    val castlingRights: Int,
    val enPassantSquare: Int,
    val halfMoveClock: Int,
    val fullMoveNumber: Int,
    val whiteKingSq: Int,
    val blackKingSq: Int,
    val zobristKey: Long
) {
    fun pieceAt(sq: Int): Int = board[sq]
    fun pieceAt(file: Int, rank: Int): Int = board[(rank shl 3) or file]

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChessPosition) return false
        return zobristKey == other.zobristKey &&
            sideToMove == other.sideToMove &&
            castlingRights == other.castlingRights &&
            enPassantSquare == other.enPassantSquare &&
            board.contentEquals(other.board)
    }

    override fun hashCode(): Int = zobristKey.hashCode()
}

enum class GamePhase(val label: String) {
    OPENING("Opening"),
    MIDDLEGAME("Middlegame"),
    ENDGAME("Endgame")
}

sealed class GameOutcome(
    val isTerminal: Boolean,
    val pgnResult: String,
    val title: String,
    val detail: String,
    val winner: PieceColor?
) {
    data object Ongoing : GameOutcome(false, "*", "In Progress", "Battle underway", null)
    data object WhiteWinsCheckmate : GameOutcome(true, "1-0", "White Wins", "Checkmate", PieceColor.WHITE)
    data object BlackWinsCheckmate : GameOutcome(true, "0-1", "Black Wins", "Checkmate", PieceColor.BLACK)
    data object DrawStalemate : GameOutcome(true, "1/2-1/2", "Draw", "Stalemate", null)
    data object DrawThreefoldRepetition : GameOutcome(true, "1/2-1/2", "Draw", "Threefold Repetition (Claimed)", null)
    data object DrawFivefoldRepetition : GameOutcome(true, "1/2-1/2", "Draw", "Fivefold Repetition (Automatic FIDE)", null)
    data object DrawFiftyMoveRule : GameOutcome(true, "1/2-1/2", "Draw", "50-Move Rule (Claimed)", null)
    data object DrawSeventyFiveMoveRule : GameOutcome(true, "1/2-1/2", "Draw", "75-Move Rule (Automatic FIDE)", null)
    data object DrawInsufficientMaterial : GameOutcome(true, "1/2-1/2", "Draw", "Insufficient Material", null)
    data object DrawByAgreement : GameOutcome(true, "1/2-1/2", "Draw", "Mutual Agreement", null)
    data object WhiteWinsResignation : GameOutcome(true, "1-0", "White Wins", "Black Resigned", PieceColor.WHITE)
    data object BlackWinsResignation : GameOutcome(true, "0-1", "Black Wins", "White Resigned", PieceColor.BLACK)
}
