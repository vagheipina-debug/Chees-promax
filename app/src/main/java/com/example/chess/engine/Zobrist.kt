package com.example.chess.engine

object Zobrist {
    private val pieceKeys = Array(12) { LongArray(64) }
    private val castlingKeys = LongArray(16)
    private val enPassantFileKeys = LongArray(8)
    val sideToMoveKey: Long

    init {
        var seed = 0x9E3779B97F4A7C15UL.toLong()
        fun nextLong(): Long {
            seed += 0x9E3779B97F4A7C15UL.toLong()
            var z = seed
            z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
            z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
            return z xor (z ushr 31)
        }
        for (p in 0 until 12) {
            for (sq in 0 until 64) {
                pieceKeys[p][sq] = nextLong()
            }
        }
        for (c in 0 until 16) {
            castlingKeys[c] = nextLong()
        }
        for (f in 0 until 8) {
            enPassantFileKeys[f] = nextLong()
        }
        sideToMoveKey = nextLong()
    }

    fun computeKey(
        board: IntArray,
        sideToMove: PieceColor,
        castlingRights: Int,
        enPassantSquare: Int
    ): Long {
        var h = 0L
        for (sq in 0 until 64) {
            val piece = board[sq]
            if (piece != PieceCode.EMPTY) {
                h = h xor pieceKeys[PieceCode.toZobristIndex(piece)][sq]
            }
        }
        if (sideToMove == PieceColor.BLACK) {
            h = h xor sideToMoveKey
        }
        h = h xor castlingKeys[castlingRights and 15]
        if (enPassantSquare in 0..63) {
            h = h xor enPassantFileKeys[enPassantSquare and 7]
        }
        return h
    }
}
