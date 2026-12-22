package com.example.chess.uci

import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceColor

/**
 * Pure-Kotlin UCI protocol command builder and safe asynchronous response parser.
 */
object UciOutputParser {

    fun parseLine(rawLine: String): UciMessage {
        val line = rawLine.trim()
        if (line.isEmpty()) return UciMessage.Unknown("")

        return when {
            line == "uciok" -> UciMessage.UciOk
            line == "readyok" -> UciMessage.ReadyOk
            line.startsWith("id name ") -> UciMessage.Id("name", line.removePrefix("id name ").trim())
            line.startsWith("id author ") -> UciMessage.Id("author", line.removePrefix("id author ").trim())
            line.startsWith("option name ") -> {
                val after = line.removePrefix("option name ")
                val typeIdx = after.indexOf(" type ")
                val optName = if (typeIdx >= 0) after.substring(0, typeIdx).trim() else after.trim()
                UciMessage.OptionDef(optName, line)
            }
            line.startsWith("bestmove ") -> parseBestMove(line)
            line.startsWith("info string ") -> UciMessage.InfoString(line.removePrefix("info string ").trim())
            line.startsWith("info ") -> parseInfo(line)
            else -> UciMessage.Unknown(line)
        }
    }

    private fun parseBestMove(line: String): UciMessage {
        val tokens = line.split(Regex("\\s+"))
        val best = tokens.getOrNull(1) ?: return UciMessage.Unknown(line)
        val ponderIdx = tokens.indexOf("ponder")
        val ponder = if (ponderIdx >= 0) tokens.getOrNull(ponderIdx + 1) else null
        return UciMessage.BestMove(best, ponder)
    }

    private fun parseInfo(line: String): UciMessage {
        val tokens = line.split(Regex("\\s+"))
        var depth = 0
        var selDepth = 0
        var multiPv = 1
        var scoreCp: Int? = null
        var mateIn: Int? = null
        var lower = false
        var upper = false
        var nodes = 0L
        var nps = 0L
        var hashFull = 0
        var timeMs = 0L
        var pv = emptyList<String>()

        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> {
                    depth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: depth
                    i += 2
                }
                "seldepth" -> {
                    selDepth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: selDepth
                    i += 2
                }
                "multipv" -> {
                    multiPv = (tokens.getOrNull(i + 1)?.toIntOrNull() ?: 1).coerceAtLeast(1)
                    i += 2
                }
                "score" -> {
                    val kind = tokens.getOrNull(i + 1)
                    val value = tokens.getOrNull(i + 2)?.toIntOrNull()
                    if (kind == "cp" && value != null) {
                        scoreCp = value
                        mateIn = null
                    } else if (kind == "mate" && value != null) {
                        mateIn = value
                        scoreCp = if (value >= 0) 30_000 - value * 100 else -30_000 - value * 100
                    }
                    i += 3
                    when (tokens.getOrNull(i)) {
                        "lowerbound" -> { lower = true; i++ }
                        "upperbound" -> { upper = true; i++ }
                    }
                }
                "nodes" -> {
                    nodes = tokens.getOrNull(i + 1)?.toLongOrNull() ?: nodes
                    i += 2
                }
                "nps" -> {
                    nps = tokens.getOrNull(i + 1)?.toLongOrNull() ?: nps
                    i += 2
                }
                "hashfull" -> {
                    hashFull = tokens.getOrNull(i + 1)?.toIntOrNull() ?: hashFull
                    i += 2
                }
                "time" -> {
                    timeMs = tokens.getOrNull(i + 1)?.toLongOrNull() ?: timeMs
                    i += 2
                }
                "pv" -> {
                    pv = tokens.subList(i + 1, tokens.size).filter { it.matches(Regex("[a-h][1-8][a-h][1-8][qrbn]?")) }
                    i = tokens.size
                }
                else -> i++
            }
        }

        // Ignore noisy info lines without depth or PV
        if (depth == 0 && pv.isEmpty() && nodes == 0L) return UciMessage.Unknown(line)

        return UciMessage.Info(
            UciInfoUpdate(
                depth = depth,
                selDepth = selDepth,
                multiPvIndex = multiPv,
                scoreSideCp = scoreCp,
                mateSideIn = mateIn,
                isLowerBound = lower,
                isUpperBound = upper,
                nodes = nodes,
                nps = nps,
                hashFullPermille = hashFull,
                timeMs = timeMs,
                pvUci = pv,
                rawLine = line
            )
        )
    }

    /**
     * Converts a UCI PV move sequence to Standard Algebraic Notation (SAN) using the offline FIDE engine.
     */
    fun convertPvUciToSan(fen: String, pvUci: List<String>, maxPlies: Int = 8): List<String> {
        if (pvUci.isEmpty()) return emptyList()
        var pos = try {
            ChessRules.fromFen(fen)
        } catch (_: Throwable) {
            return pvUci.take(maxPlies)
        }
        val out = ArrayList<String>(pvUci.size.coerceAtMost(maxPlies))
        for (uci in pvUci.take(maxPlies)) {
            val legal = ChessRules.generateLegalMoves(pos)
            val mv = legal.firstOrNull { it.toUci() == uci } ?: break
            out += ChessRules.toSan(pos, mv, legal)
            pos = ChessRules.makeMove(pos, mv)
        }
        return out
    }

    /**
     * Normalizes side-to-move UCI score into White-perspective centipawns / mate-in-N.
     */
    fun toWhitePerspectiveCp(sideCp: Int, sideToMove: PieceColor): Int =
        if (sideToMove == PieceColor.WHITE) sideCp else -sideCp

    fun toWhitePerspectiveMate(sideMate: Int?, sideToMove: PieceColor): Int? =
        sideMate?.let { if (sideToMove == PieceColor.WHITE) it else -it }
}

/**
 * Generates exact, validated UCI command strings.
 */
object UciCommandBuilder {
    const val CMD_UCI = "uci"
    const val CMD_IS_READY = "isready"
    const val CMD_NEW_GAME = "ucinewgame"
    const val CMD_STOP = "stop"
    const val CMD_QUIT = "quit"

    fun setOption(name: String, value: Any): String = "setoption name $name value $value"

    fun positionFen(fen: String, movesUci: List<String> = emptyList()): String {
        val cleanFen = fen.trim()
        return if (movesUci.isEmpty()) {
            "position fen $cleanFen"
        } else {
            "position fen $cleanFen moves ${movesUci.joinToString(" ")}"
        }
    }

    fun goCommand(settings: StockfishEngineSettings): String = when {
        settings.infiniteAnalysis -> "go infinite"
        settings.thinkingTimeMs > 0L -> "go depth ${settings.analysisDepth.coerceIn(1, 24)} movetime ${settings.thinkingTimeMs.coerceIn(100L, 15_000L)}"
        else -> "go depth ${settings.analysisDepth.coerceIn(1, 24)}"
    }
}
