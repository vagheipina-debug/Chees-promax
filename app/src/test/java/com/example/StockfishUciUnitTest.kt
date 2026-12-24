package com.example

import com.example.chess.uci.DeviceEngineDefaults
import com.example.chess.uci.NnueIntegrityVerifier
import com.example.chess.uci.StockfishEngineSettings
import com.example.chess.uci.StockfishUciClient
import com.example.chess.uci.UciCommandBuilder
import com.example.chess.uci.UciMessage
import com.example.chess.uci.UciOutputParser
import com.example.chess.uci.UciTransport
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceColor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.LinkedBlockingQueue

class StockfishUciUnitTest {

    private class LoopbackUciTransport(
        private val responder: (String, LinkedBlockingQueue<String>) -> Unit,
        private var alive: Boolean = true
    ) : UciTransport {
        val sentCommands = mutableListOf<String>()
        private val outQueue = LinkedBlockingQueue<String>()

        override fun sendLine(command: String) {
            sentCommands += command
            if (!alive) return
            responder(command, outQueue)
        }

        override fun readLine(): String? = if (!alive && outQueue.isEmpty()) null else outQueue.poll()

        override fun isAlive(): Boolean = alive

        override fun destroy() {
            alive = false
            outQueue.clear()
        }

        fun simulateCrash() {
            alive = false
        }
    }

    @Test
    fun uciParserParsesHandshakeMultiPvMateNpsAndBestMove() {
        val id = UciOutputParser.parseLine("id name Stockfish 19") as UciMessage.Id
        assertEquals("name", id.key)
        assertEquals("Stockfish 19", id.value)

        assertTrue(UciOutputParser.parseLine("uciok") is UciMessage.UciOk)
        assertTrue(UciOutputParser.parseLine("readyok") is UciMessage.ReadyOk)

        val opt = UciOutputParser.parseLine("option name Threads type spin default 1 min 1 max 1024") as UciMessage.OptionDef
        assertEquals("Threads", opt.name)

        val infoCp = UciOutputParser.parseLine(
            "info depth 14 seldepth 22 multipv 1 score cp 42 nodes 254100 nps 1270500 hashfull 180 time 200 pv e2e4 e7e5 g1f3"
        ) as UciMessage.Info
        assertEquals(14, infoCp.update.depth)
        assertEquals(22, infoCp.update.selDepth)
        assertEquals(1, infoCp.update.multiPvIndex)
        assertEquals(42, infoCp.update.scoreSideCp)
        assertNull(infoCp.update.mateSideIn)
        assertEquals(254100L, infoCp.update.nodes)
        assertEquals(1270500L, infoCp.update.nps)
        assertEquals(180, infoCp.update.hashFullPermille)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), infoCp.update.pvUci)

        val infoMate = UciOutputParser.parseLine(
            "info depth 8 multipv 2 score mate -3 nodes 5000 pv a7a6 e1e8"
        ) as UciMessage.Info
        assertEquals(-3, infoMate.update.mateSideIn)
        assertTrue((infoMate.update.scoreSideCp ?: 0) < -20_000)

        val best = UciOutputParser.parseLine("bestmove e2e4 ponder e7e5") as UciMessage.BestMove
        assertEquals("e2e4", best.moveUci)
        assertEquals("e7e5", best.ponderUci)

        // Malformed lines handled safely without throwing
        assertTrue(UciOutputParser.parseLine("   ") is UciMessage.Unknown)
        assertTrue(UciOutputParser.parseLine("info currmove e2e4") is UciMessage.Unknown)
    }

    @Test
    fun uciSanConversionAndPerspectiveNormalizationWork() {
        val san = UciOutputParser.convertPvUciToSan(
            fen = ChessRules.INITIAL_FEN,
            pvUci = listOf("e2e4", "e7e5", "g1f3", "b8c6")
        )
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6"), san)

        assertEquals(120, UciOutputParser.toWhitePerspectiveCp(120, PieceColor.WHITE))
        assertEquals(-120, UciOutputParser.toWhitePerspectiveCp(120, PieceColor.BLACK))
        assertEquals(2, UciOutputParser.toWhitePerspectiveMate(2, PieceColor.WHITE))
        assertEquals(-2, UciOutputParser.toWhitePerspectiveMate(2, PieceColor.BLACK))
    }

    @Test
    fun commandBuilderGeneratesExactUciCommands() {
        val finite = StockfishEngineSettings(analysisDepth = 16, thinkingTimeMs = 2000L, infiniteAnalysis = false)
        assertEquals("go depth 16 movetime 2000", UciCommandBuilder.goCommand(finite))

        val inf = finite.copy(infiniteAnalysis = true)
        assertEquals("go infinite", UciCommandBuilder.goCommand(inf))

        val depthOnly = finite.copy(thinkingTimeMs = 0L, analysisDepth = 10)
        assertEquals("go depth 10", UciCommandBuilder.goCommand(depthOnly))

        assertEquals("setoption name MultiPV value 3", UciCommandBuilder.setOption("MultiPV", 3))
        assertEquals("position fen ${ChessRules.INITIAL_FEN}", UciCommandBuilder.positionFen(ChessRules.INITIAL_FEN))
    }

    @Test
    fun nnueVerifierAcceptsMatchingSha256AndRejectsMissingOrCorrupt() {
        val tmpDir = java.nio.file.Files.createTempDirectory("nnue_test_").toFile()
        try {
            val missing = File(tmpDir, "nn-c4ea7c94357a.nnue")
            assertFalse(NnueIntegrityVerifier.verifyFile(missing).isValid)

            val tiny = File(tmpDir, "nn-c4ea7c94357a.nnue").apply { writeBytes(ByteArray(32)) }
            assertFalse(NnueIntegrityVerifier.verifyFile(tiny).isValid)

            val payload = ByteArray(4096) { (it % 251).toByte() }
            val validTemp = File(tmpDir, "temp.nnue").apply { writeBytes(payload) }
            val realSha = NnueIntegrityVerifier.computeSha256Hex(validTemp)
            val prefix = realSha.take(12)

            val properlyNamed = File(tmpDir, "nn-$prefix.nnue").apply { writeBytes(payload) }
            val okRes = NnueIntegrityVerifier.verifyFile(properlyNamed)
            assertTrue("Expected valid NNUE match: ${okRes.message}", okRes.isValid)
            assertEquals(prefix, okRes.expectedPrefix)

            val wrongPrefix = File(tmpDir, "nn-deadbeef0000.nnue").apply { writeBytes(payload) }
            val badRes = NnueIntegrityVerifier.verifyFile(wrongPrefix)
            assertFalse("Expected hash mismatch failure", badRes.isValid)
            assertTrue(badRes.message.contains("mismatch", ignoreCase = true))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun deviceDefaultsStayConservativeForLowAndHighRamDevices() {
        val low = DeviceEngineDefaults.computeSafeDefaults(cpuCores = 2, totalRamMb = 1536L, supportedAbis = listOf("armeabi-v7a"))
        assertFalse(low.isArm64Supported)
        assertEquals(1, low.recommendedThreads)
        assertEquals(16, low.recommendedHashMb)
        assertEquals(32, low.maxSafeHashMb)

        val flagship = DeviceEngineDefaults.computeSafeDefaults(cpuCores = 8, totalRamMb = 12288L, supportedAbis = listOf("arm64-v8a", "armeabi-v7a"))
        assertTrue(flagship.isArm64Supported)
        assertEquals(3, flagship.recommendedThreads)
        assertEquals(6, flagship.maxSafeThreads)
        assertEquals(64, flagship.recommendedHashMb)
        assertEquals(256, flagship.maxSafeHashMb)
    }

    @Test
    fun stockfishClientHandshakeMultiPvStopAndCrashRecoveryWork() = runBlocking {
        var launches = 0
        var activeTransport: LoopbackUciTransport? = null

        val client = StockfishUciClient(
            transportFactory = {
                launches++
                LoopbackUciTransport(
                    responder = { cmd, out ->
                        when {
                            cmd == "uci" -> {
                                out.add("id name Stockfish dev-aa293168")
                                out.add("id author the Stockfish developers")
                                out.add("option name Threads type spin default 1 min 1 max 1024")
                                out.add("option name Hash type spin default 16 min 1 max 33554432")
                                out.add("option name MultiPV type spin default 1 min 1 max 500")
                                out.add("option name Skill Level type spin default 20 min 0 max 20")
                                out.add("option name UCI_ShowWDL type check default false")
                                out.add("option name EvalFile type string default nn-c4ea7c94357a.nnue")
                                out.add("uciok")
                            }
                            cmd == "isready" -> {
                                out.add("info string NNUE evaluation using nn-c4ea7c94357a.nnue enabled")
                                out.add("readyok")
                            }
                            cmd.startsWith("go ") -> {
                                out.add("info depth 12 seldepth 18 multipv 1 score cp 35 nodes 120000 nps 900000 hashfull 42 pv e2e4 e7e5 g1f3")
                                out.add("info depth 12 seldepth 16 multipv 2 score cp 28 nodes 120000 nps 900000 hashfull 42 pv d2d4 d7d5 c2c4")
                                out.add("bestmove e2e4 ponder e7e5")
                            }
                        }
                    }
                ).also { activeTransport = it }
            },
            maxCrashRestarts = 2
        )

        val dummyBin = File.createTempFile("libstockfish", ".so")
        try {
            val settings = StockfishEngineSettings(analysisDepth = 12, cpuThreads = 2, hashMb = 32, multiPvCount = 2)
            val init = client.initialize(dummyBin, null, settings)
            assertTrue("Expected UCI handshake success", init.isSuccess)
            assertEquals("Stockfish dev-aa293168", init.getOrThrow().idName)
            assertTrue(init.getOrThrow().nnueLoadedConfirmed)
            assertTrue(activeTransport!!.sentCommands.contains("setoption name Skill Level value 20"))
            assertTrue(activeTransport!!.sentCommands.contains("setoption name UCI_ShowWDL value false"))

            val res1 = client.analyzeFen(ChessRules.INITIAL_FEN, settings) {}
            assertTrue(res1.isSuccess)
            val snap1 = res1.getOrThrow()
            assertEquals("e2e4", snap1.bestMoveUci)
            assertEquals("e4", snap1.bestMoveSan)
            assertEquals(2, snap1.candidateLines.size)
            assertEquals(900000L, snap1.nps)
            assertEquals(35, snap1.evalWhiteCp)
            assertTrue(client.buildArrowsFromPv(snap1.candidateLines).size == 2)

            // Simulate unexpected native crash and verify automatic restart recovery
            activeTransport?.simulateCrash()
            assertFalse(client.isRunning)

            val res2 = client.analyzeFen(ChessRules.INITIAL_FEN, settings) {}
            assertTrue("Expected automatic crash recovery to succeed", res2.isSuccess)
            assertEquals(2, launches)
            assertEquals(1, client.crashRestartCount)

            client.shutdown()
            assertFalse(client.isRunning)
        } finally {
            dummyBin.delete()
        }
    }

    @Test
    fun theDipanshuBotProfileConfiguredForApex3000PlusAndStockfish() {
        val dipanshu = com.example.chess.ai.BotCatalog.THE_DIPANSHU
        assertEquals("The Dipanshu", dipanshu.name)
        assertTrue(dipanshu.estimatedElo >= 3000)
        assertTrue(dipanshu.useExternalStockfish)
        assertEquals(0.0, dipanshu.blunderChance, 0.0)
        assertTrue(com.example.chess.ai.BotCatalog.all.contains(dipanshu))
        assertEquals(dipanshu, com.example.chess.ai.BotCatalog.byId(com.example.chess.ai.BotId.THE_DIPANSHU))
        assertEquals("nn-c4ea7c94357a.nnue", DeviceEngineDefaults.DEFAULT_NNUE_FILENAME)
        assertEquals("c4ea7c94357a", DeviceEngineDefaults.DEFAULT_NNUE_SHA256_PREFIX)
    }
}
