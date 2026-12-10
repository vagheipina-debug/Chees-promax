package com.example.chess.ai

import kotlin.random.Random

data class OpeningEntry(
    val eco: String,
    val name: String,
    val uciMoves: List<String>,
    val sanPreview: String
)

data class OpeningInfo(
    val eco: String,
    val name: String,
    val sanLine: String,
    val isCurrentMoveBook: Boolean
)

object OpeningBook {
    val entries: List<OpeningEntry> = listOf(
        OpeningEntry("C50", "Italian Game", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4"), "1. e4 e5 2. Nf3 Nc6 3. Bc4"),
        OpeningEntry("C54", "Giuoco Piano", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5", "c2c3", "g8f6", "d2d4"), "1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. c3 Nf6 5. d4"),
        OpeningEntry("C55", "Two Knights Defense", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3", "f8c5"), "1. e4 e5 2. Nf3 Nc6 3. Bc4 Nf6 4. d3 Bc5"),
        OpeningEntry("C60", "Ruy Lopez", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5"), "1. e4 e5 2. Nf3 Nc6 3. Bb5"),
        OpeningEntry("C78", "Ruy Lopez: Morphy Defense", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "g8f6", "e1g1", "f8e7"), "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O Be7"),
        OpeningEntry("C65", "Ruy Lopez: Berlin Defense", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "g8f6", "e1g1", "f6e4"), "1. e4 e5 2. Nf3 Nc6 3. Bb5 Nf6 4. O-O Nxe4"),
        OpeningEntry("C45", "Scotch Game", listOf("e2e4", "e7e5", "g1f3", "b8c6", "d2d4", "e5d4", "f3d4", "g8f6"), "1. e4 e5 2. Nf3 Nc6 3. d4 exd4 4. Nxd4 Nf6"),
        OpeningEntry("C42", "Petrov's Defense", listOf("e2e4", "e7e5", "g1f3", "g8f6", "f3e5", "d7d6", "e5f3", "f6e4"), "1. e4 e5 2. Nf3 Nf6 3. Nxe5 d6 4. Nf3 Nxe4"),
        OpeningEntry("C47", "Four Knights Game", listOf("e2e4", "e7e5", "g1f3", "b8c6", "b1c3", "g8f6", "f1b5", "f8b4"), "1. e4 e5 2. Nf3 Nc6 3. Nc3 Nf6 4. Bb5 Bb4"),
        OpeningEntry("C41", "Philidor Defense", listOf("e2e4", "e7e5", "g1f3", "d7d6", "d2d4", "g8f6", "b1c3"), "1. e4 e5 2. Nf3 d6 3. d4 Nf6 4. Nc3"),
        OpeningEntry("C25", "Vienna Game", listOf("e2e4", "e7e5", "b1c3", "g8f6", "f2f4", "d7d5"), "1. e4 e5 2. Nc3 Nf6 3. f4 d5"),
        OpeningEntry("C30", "King's Gambit", listOf("e2e4", "e7e5", "f2f4", "e5f4", "g1f3", "g7g5"), "1. e4 e5 2. f4 exf4 3. Nf3 g5"),
        OpeningEntry("B20", "Sicilian Defense", listOf("e2e4", "c7c5"), "1. e4 c5"),
        OpeningEntry("B90", "Sicilian Najdorf", listOf("e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "a7a6"), "1. e4 c5 2. Nf3 d6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3 a6"),
        OpeningEntry("B70", "Sicilian Dragon", listOf("e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "g7g6"), "1. e4 c5 2. Nf3 d6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3 g6"),
        OpeningEntry("B32", "Sicilian Sveshnikov", listOf("e2e4", "c7c5", "g1f3", "b8c6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "e7e5"), "1. e4 c5 2. Nf3 Nc6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3 e5"),
        OpeningEntry("B23", "Sicilian Closed", listOf("e2e4", "c7c5", "b1c3", "b8c6", "g2g3", "g7g6", "f1g2", "f8g7"), "1. e4 c5 2. Nc3 Nc6 3. g3 g6 4. Bg2 Bg7"),
        OpeningEntry("C00", "French Defense", listOf("e2e4", "e7e6", "d2d4", "d7d5"), "1. e4 e6 2. d4 d5"),
        OpeningEntry("C02", "French Advance", listOf("e2e4", "e7e6", "d2d4", "d7d5", "e4e5", "c7c5", "c2c3", "b8c6"), "1. e4 e6 2. d4 d5 3. e5 c5 4. c3 Nc6"),
        OpeningEntry("C11", "French Classical", listOf("e2e4", "e7e6", "d2d4", "d7d5", "b1c3", "g8f6", "c1g5", "f8e7"), "1. e4 e6 2. d4 d5 3. Nc3 Nf6 4. Bg5 Be7"),
        OpeningEntry("B10", "Caro-Kann Defense", listOf("e2e4", "c7c6", "d2d4", "d7d5"), "1. e4 c6 2. d4 d5"),
        OpeningEntry("B12", "Caro-Kann Advance", listOf("e2e4", "c7c6", "d2d4", "d7d5", "e4e5", "c8f5", "g1f3", "e7e6"), "1. e4 c6 2. d4 d5 3. e5 Bf5 4. Nf3 e6"),
        OpeningEntry("B01", "Scandinavian Defense", listOf("e2e4", "d7d5", "e4d5", "d8d5", "b1c3", "d5a5"), "1. e4 d5 2. exd5 Qxd5 3. Nc3 Qa5"),
        OpeningEntry("B07", "Pirc Defense", listOf("e2e4", "d7d6", "d2d4", "g8f6", "b1c3", "g7g6"), "1. e4 d6 2. d4 Nf6 3. Nc3 g6"),
        OpeningEntry("D06", "Queen's Gambit", listOf("d2d4", "d7d5", "c2c4"), "1. d4 d5 2. c4"),
        OpeningEntry("D30", "Queen's Gambit Declined", listOf("d2d4", "d7d5", "c2c4", "e7e6", "b1c3", "g8f6", "c1g5", "f8e7"), "1. d4 d5 2. c4 e6 3. Nc3 Nf6 4. Bg5 Be7"),
        OpeningEntry("D10", "Slav Defense", listOf("d2d4", "d7d5", "c2c4", "c7c6", "g1f3", "g8f6", "b1c3", "d5c4"), "1. d4 d5 2. c4 c6 3. Nf3 Nf6 4. Nc3 dxc4"),
        OpeningEntry("D20", "Queen's Gambit Accepted", listOf("d2d4", "d7d5", "c2c4", "d5c4", "g1f3", "g8f6", "e2e3"), "1. d4 d5 2. c4 dxc4 3. Nf3 Nf6 4. e3"),
        OpeningEntry("D02", "London System", listOf("d2d4", "d7d5", "c1f4", "g8f6", "e2e3", "e7e6", "g1f3", "f8d6"), "1. d4 d5 2. Bf4 Nf6 3. e3 e6 4. Nf3 Bd6"),
        OpeningEntry("E60", "King's Indian Defense", listOf("d2d4", "g8f6", "c2c4", "g7g6", "b1c3", "f8g7", "e2e4", "d7d6"), "1. d4 Nf6 2. c4 g6 3. Nc3 Bg7 4. e4 d6"),
        OpeningEntry("E20", "Nimzo-Indian Defense", listOf("d2d4", "g8f6", "c2c4", "e7e6", "b1c3", "f8b4", "e2e3", "e8g8"), "1. d4 Nf6 2. c4 e6 3. Nc3 Bb4 4. e3 O-O"),
        OpeningEntry("D80", "Grünfeld Defense", listOf("d2d4", "g8f6", "c2c4", "g7g6", "b1c3", "d7d5", "c4d5", "f6d5"), "1. d4 Nf6 2. c4 g6 3. Nc3 d5 4. cxd5 Nxd5"),
        OpeningEntry("A56", "Benoni Defense", listOf("d2d4", "g8f6", "c2c4", "c7c5", "d4d5", "e7e6", "b1c3"), "1. d4 Nf6 2. c4 c5 3. d5 e6 4. Nc3"),
        OpeningEntry("A80", "Dutch Defense", listOf("d2d4", "f7f5", "g2g3", "g8f6", "f1g2", "e7e6"), "1. d4 f5 2. g3 Nf6 3. Bg2 e6"),
        OpeningEntry("A10", "English Opening", listOf("c2c4", "e7e5", "b1c3", "g8f6", "g1f3", "b8c6"), "1. c4 e5 2. Nc3 Nf6 3. Nf3 Nc6"),
        OpeningEntry("A20", "English: Symmetrical", listOf("c2c4", "c7c5", "b1c3", "b8c6", "g2g3", "g7g6"), "1. c4 c5 2. Nc3 Nc6 3. g3 g6"),
        OpeningEntry("A04", "Réti Opening", listOf("g1f3", "d7d5", "c2c4", "d5c4", "e2e3", "g8f6"), "1. Nf3 d5 2. c4 dxc4 3. e3 Nf6"),
        OpeningEntry("C20", "King's Pawn Game", listOf("e2e4", "e7e5"), "1. e4 e5"),
        OpeningEntry("D00", "Queen's Pawn Game", listOf("d2d4", "d7d5"), "1. d4 d5"),
        OpeningEntry("B00", "King's Pawn Opening", listOf("e2e4"), "1. e4"),
        OpeningEntry("A40", "Queen's Pawn Opening", listOf("d2d4"), "1. d4")
    )

    fun lookupOpening(uciHistory: List<String>): OpeningInfo? {
        if (uciHistory.isEmpty()) return null
        var bestMatch: OpeningEntry? = null
        var bestLen = 0
        var isExactOrPrefix = false

        for (entry in entries) {
            val line = entry.uciMoves
            // Exact prefix of the played history (played history extends or matches entry)
            if (uciHistory.size >= line.size && line.indices.all { uciHistory[it] == line[it] }) {
                if (line.size > bestLen) {
                    bestLen = line.size
                    bestMatch = entry
                    isExactOrPrefix = (uciHistory.size == line.size)
                }
            }
            // Still inside an opening book line
            if (uciHistory.size < line.size && uciHistory.indices.all { uciHistory[it] == line[it] }) {
                isExactOrPrefix = true
                if (bestMatch == null || uciHistory.size > bestLen) {
                    bestMatch = entry
                    bestLen = uciHistory.size
                }
            }
        }

        val m = bestMatch ?: return null
        return OpeningInfo(
            eco = m.eco,
            name = m.name,
            sanLine = m.sanPreview,
            isCurrentMoveBook = isExactOrPrefix
        )
    }

    fun isMoveInBook(uciHistoryBefore: List<String>, moveUci: String): Boolean {
        val next = uciHistoryBefore + moveUci
        return entries.any { entry ->
            entry.uciMoves.size >= next.size && next.indices.all { entry.uciMoves[it] == next[it] }
        }
    }

    fun pickBookMoveUci(uciHistory: List<String>, maxPly: Int, random: Random = Random.Default): String? {
        if (uciHistory.size >= maxPly) return null
        val candidates = entries.mapNotNull { entry ->
            if (entry.uciMoves.size > uciHistory.size &&
                uciHistory.indices.all { entry.uciMoves[it] == uciHistory[it] }
            ) {
                entry.uciMoves[uciHistory.size]
            } else {
                null
            }
        }
        if (candidates.isEmpty()) return null
        return candidates[random.nextInt(candidates.size)]
    }
}
