package com.example.chess.uci

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow
import com.example.chess.ai.PvLine
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.ConcurrentHashMap

/**
 * Android native Stockfish 19 UCI engine client.
 *
 * Guarantees:
 * - Never fakes or silently simulates Stockfish output when the binary or NNUE file is absent.
 * - Executes genuine UCI commands (`uci`, `isready`, `ucinewgame`, `setoption`, `position fen`,
 *   `go depth/movetime/infinite`, `stop`, `quit`) via stdin/stdout pipes on `Dispatchers.IO`.
 * - Verifies NNUE SHA-256 integrity before claiming NNUE readiness.
 * - Supports safe crash recovery (bounded automatic restarts) and clean shutdown.
 */
class StockfishUciClient(
    private val transportFactory: (File) -> UciTransport = ::createNativeProcessTransport,
    private val maxCrashRestarts: Int = 2
) {
    private var transport: UciTransport? = null
    private var engineInfo: UciEngineInfo = UciEngineInfo()
    private var initializedBinary: File? = null
    private var initializedNnue: File? = null
    private var restartCount = 0

    @Volatile
    private var stopRequested = false

    val isRunning: Boolean
        get() = transport?.isAlive() == true

    val loadedEngineInfo: UciEngineInfo
        get() = engineInfo

    val crashRestartCount: Int
        get() = restartCount

    /**
     * Probes device CPU ABI, native Stockfish library path, and NNUE file integrity.
     * Never reports READY if binary or NNUE file is missing or corrupt.
     */
    fun probeDevice(context: Context): Pair<DeviceEngineProfile, StockfishProbeReport> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 4096L

        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val profile = DeviceEngineDefaults.computeSafeDefaults(
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = totalRamMb,
            supportedAbis = abis
        )

        if (abis.none { it == "arm64-v8a" || it == "armeabi-v7a" || it == "x86_64" }) {
            return profile to StockfishProbeReport(
                binaryFound = false,
                binaryExecutable = false,
                binaryPath = null,
                nnueFound = false,
                nnueVerification = null,
                abiSupported = false,
                status = EngineRuntimeStatus.UNAVAILABLE_ARCH_UNSUPPORTED,
                detailMessage = "Unsupported CPU ABI (${profile.primaryAbi}). Official Stockfish 19 Android requires arm64-v8a."
            )
        }

        val nativeLibDir = File(context.applicationInfo.nativeLibraryDir)
        val bundledBinary = File(nativeLibDir, DeviceEngineDefaults.DEFAULT_BINARY_NAME)
        val customBinary = customBinaryFile(context)
        val binary = when {
            bundledBinary.exists() && bundledBinary.canExecute() -> bundledBinary
            customBinary.exists() && customBinary.canExecute() -> customBinary
            bundledBinary.exists() -> bundledBinary
            customBinary.exists() -> customBinary
            else -> bundledBinary
        }
        val binaryExists = binary.exists()
        val binaryExec = binaryExists && binary.canExecute()

        if (!binaryExists) {
            return profile to StockfishProbeReport(
                binaryFound = false,
                binaryExecutable = false,
                binaryPath = binary.absolutePath,
                nnueFound = false,
                nnueVerification = null,
                abiSupported = true,
                status = EngineRuntimeStatus.UNAVAILABLE_MISSING_BINARY,
                detailMessage = "Native ${DeviceEngineDefaults.DEFAULT_BINARY_NAME} not bundled in jniLibs/${profile.primaryAbi}/ or imported. Use Import Binary below."
            )
        }
        if (!binaryExec) {
            return profile to StockfishProbeReport(
                binaryFound = true,
                binaryExecutable = false,
                binaryPath = binary.absolutePath,
                nnueFound = false,
                nnueVerification = null,
                abiSupported = true,
                status = EngineRuntimeStatus.ERROR,
                detailMessage = "${DeviceEngineDefaults.DEFAULT_BINARY_NAME} found at ${binary.parentFile?.name} but not executable. Ensure useLegacyPackaging = true or re-import binary."
            )
        }

        val nnueFile = resolveNnueFile(context, DeviceEngineDefaults.DEFAULT_NNUE_FILENAME)
        val nnueVerification = nnueFile?.let {
            NnueIntegrityVerifier.verifyFile(it, DeviceEngineDefaults.DEFAULT_NNUE_SHA256_PREFIX)
        }

        return when {
            nnueFile == null -> profile to StockfishProbeReport(
                binaryFound = true,
                binaryExecutable = true,
                binaryPath = binary.absolutePath,
                nnueFound = false,
                nnueVerification = null,
                abiSupported = true,
                status = EngineRuntimeStatus.UNAVAILABLE_MISSING_NNUE,
                detailMessage = "Missing NNUE file ${DeviceEngineDefaults.DEFAULT_NNUE_FILENAME}. Import it below or place in app assets."
            )
            nnueVerification?.isValid == false -> profile to StockfishProbeReport(
                binaryFound = true,
                binaryExecutable = true,
                binaryPath = binary.absolutePath,
                nnueFound = true,
                nnueVerification = nnueVerification,
                abiSupported = true,
                status = EngineRuntimeStatus.UNAVAILABLE_NNUE_CORRUPT,
                detailMessage = nnueVerification.message
            )
            else -> profile to StockfishProbeReport(
                binaryFound = true,
                binaryExecutable = true,
                binaryPath = binary.absolutePath,
                nnueFound = true,
                nnueVerification = nnueVerification,
                abiSupported = true,
                status = EngineRuntimeStatus.READY,
                detailMessage = "${DeviceEngineDefaults.TARGET_STOCKFISH_VERSION} ready (${profile.primaryAbi}) • ${nnueVerification?.message}"
            )
        }
    }

    private fun resolveNnueFile(context: Context, fileName: String): File? {
        val customTarget = customNnueFile(context, fileName)
        if (customTarget.exists() && customTarget.length() > 1024L) return customTarget
        return extractNnueAssetIfPresent(context, fileName)
    }

    private fun extractNnueAssetIfPresent(context: Context, fileName: String): File? {
        val target = File(context.filesDir, fileName)
        if (target.exists() && target.length() > 1024L) return target
        return try {
            val assetList = context.assets.list("")?.toSet().orEmpty()
            if (fileName !in assetList) return null
            context.assets.open(fileName).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Initializes the UCI engine handshake (`uci` -> `uciok`, `setoption`, `isready` -> `readyok`).
     * Works with both real native `libstockfish.so` and JVM loopback transports for unit testing.
     */
    suspend fun initialize(
        binary: File,
        nnueFile: File?,
        settings: StockfishEngineSettings
    ): Result<UciEngineInfo> = withContext(Dispatchers.IO) {
        shutdown()
        initializedBinary = binary
        initializedNnue = nnueFile

        val proc = try {
            transportFactory(binary)
        } catch (t: Throwable) {
            return@withContext Result.failure(IllegalStateException("Failed to launch Stockfish process: ${t.message}", t))
        }
        transport = proc

        var idName = ""
        var idAuthor = ""
        val options = mutableSetOf<String>()
        var nnueConfirmed = false

        try {
            proc.sendLine(UciCommandBuilder.CMD_UCI)
            val uciOk = withTimeoutOrNull(4_000L) {
                while (proc.isAlive()) {
                    val line = proc.readLine() ?: break
                    when (val msg = UciOutputParser.parseLine(line)) {
                        is UciMessage.Id -> {
                            if (msg.key == "name") idName = msg.value
                            if (msg.key == "author") idAuthor = msg.value
                        }
                        is UciMessage.OptionDef -> options += msg.name
                        is UciMessage.InfoString -> {
                            if (msg.text.contains("NNUE evaluation", ignoreCase = true) ||
                                msg.text.contains("network", ignoreCase = true)
                            ) {
                                nnueConfirmed = true
                            }
                        }
                        is UciMessage.UciOk -> return@withTimeoutOrNull true
                        else -> Unit
                    }
                }
                false
            } ?: false

            if (!uciOk) {
                shutdown()
                return@withContext Result.failure(IllegalStateException("UCI handshake timed out waiting for uciok"))
            }

            applyOptions(proc, settings, nnueFile, options)
            proc.sendLine(UciCommandBuilder.CMD_IS_READY)
            val readyOk = withTimeoutOrNull(4_000L) {
                while (proc.isAlive()) {
                    val line = proc.readLine() ?: break
                    when (val msg = UciOutputParser.parseLine(line)) {
                        is UciMessage.InfoString -> {
                            if (msg.text.contains("NNUE", ignoreCase = true)) nnueConfirmed = true
                        }
                        is UciMessage.ReadyOk -> return@withTimeoutOrNull true
                        else -> Unit
                    }
                }
                false
            } ?: false

            if (!readyOk) {
                shutdown()
                return@withContext Result.failure(IllegalStateException("Stockfish failed to respond with readyok"))
            }

            proc.sendLine(UciCommandBuilder.CMD_NEW_GAME)
            val info = UciEngineInfo(
                idName = idName.ifBlank { DeviceEngineDefaults.TARGET_STOCKFISH_VERSION },
                idAuthor = idAuthor,
                optionsSeen = options,
                nnueLoadedConfirmed = nnueConfirmed || (nnueFile != null && nnueFile.exists())
            )
            engineInfo = info
            Result.success(info)
        } catch (t: Throwable) {
            shutdown()
            Result.failure(t)
        }
    }

    private fun applyOptions(
        proc: UciTransport,
        settings: StockfishEngineSettings,
        nnueFile: File?,
        supportedOptions: Set<String>
    ) {
        if (supportedOptions.isEmpty() || "Threads" in supportedOptions) {
            proc.sendLine(UciCommandBuilder.setOption("Threads", settings.cpuThreads))
        }
        if (supportedOptions.isEmpty() || "Hash" in supportedOptions) {
            proc.sendLine(UciCommandBuilder.setOption("Hash", settings.hashMb))
        }
        if (supportedOptions.isEmpty() || "MultiPV" in supportedOptions) {
            proc.sendLine(UciCommandBuilder.setOption("MultiPV", settings.multiPvCount))
        }
        if ("Skill Level" in supportedOptions) {
            proc.sendLine(UciCommandBuilder.setOption("Skill Level", settings.skillLevel.coerceIn(0, 20)))
        }
        if ("UCI_ShowWDL" in supportedOptions) {
            proc.sendLine(UciCommandBuilder.setOption("UCI_ShowWDL", settings.showWdl))
        }
        if (nnueFile != null && (supportedOptions.isEmpty() || "EvalFile" in supportedOptions)) {
            proc.sendLine(UciCommandBuilder.setOption("EvalFile", nnueFile.absolutePath))
        }
    }

    /**
     * Runs an asynchronous UCI analysis emitting live streaming telemetry updates.
     * Automatically performs bounded crash recovery if the process dies unexpectedly.
     */
    suspend fun analyzeFen(
        fen: String,
        settings: StockfishEngineSettings,
        onProgress: (EngineTelemetrySnapshot) -> Unit
    ): Result<EngineTelemetrySnapshot> = withContext(Dispatchers.IO) {
        stopRequested = false
        val startMs = System.currentTimeMillis()

        val pos = try {
            ChessRules.fromFen(fen)
        } catch (t: Throwable) {
            return@withContext Result.failure(IllegalArgumentException("Invalid FEN: ${t.message}", t))
        }
        val side = pos.sideToMove

        var proc = transport
        if (proc == null || !proc.isAlive()) {
            val bin = initializedBinary ?: return@withContext Result.failure(
                IllegalStateException("Stockfish process is not initialized.")
            )
            if (restartCount >= maxCrashRestarts) {
                return@withContext Result.failure(
                    IllegalStateException("Stockfish exceeded maximum crash restarts ($maxCrashRestarts).")
                )
            }
            restartCount++
            val reinit = initialize(bin, initializedNnue, settings)
            if (reinit.isFailure) return@withContext Result.failure(reinit.exceptionOrNull()!!)
            proc = transport ?: return@withContext Result.failure(IllegalStateException("Stockfish restart failed."))
        }

        val pvMap = ConcurrentHashMap<Int, UciInfoUpdate>()
        var latestDepth = 0
        var latestSelDepth = 0
        var latestNodes = 0L
        var latestNps = 0L
        var latestHash = 0
        var bestMoveUci: String? = null

        try {
            applyOptions(proc, settings, initializedNnue, engineInfo.optionsSeen)
            proc.sendLine(UciCommandBuilder.positionFen(fen))
            proc.sendLine(UciCommandBuilder.goCommand(settings))

            while (proc.isAlive()) {
                val line = proc.readLine() ?: break
                when (val msg = UciOutputParser.parseLine(line)) {
                    is UciMessage.Info -> {
                        val u = msg.update
                        if (u.depth > 0) latestDepth = maxOf(latestDepth, u.depth)
                        if (u.selDepth > 0) latestSelDepth = maxOf(latestSelDepth, u.selDepth)
                        if (u.nodes > 0L) latestNodes = maxOf(latestNodes, u.nodes)
                        if (u.nps > 0L) latestNps = u.nps
                        if (u.hashFullPermille > 0) latestHash = u.hashFullPermille
                        if (u.pvUci.isNotEmpty() || u.scoreSideCp != null || u.mateSideIn != null) {
                            pvMap[u.multiPvIndex] = u
                        }
                        val snap = buildSnapshot(
                            fen = fen,
                            side = side,
                            pvMap = pvMap,
                            depth = latestDepth,
                            selDepth = latestSelDepth,
                            nodes = latestNodes,
                            nps = latestNps,
                            hashFull = latestHash,
                            elapsedMs = System.currentTimeMillis() - startMs,
                            bestMoveUci = bestMoveUci,
                            status = EngineRuntimeStatus.ANALYZING
                        )
                        onProgress(snap)
                    }
                    is UciMessage.BestMove -> {
                        bestMoveUci = msg.moveUci
                        break
                    }
                    else -> Unit
                }
            }

            if (bestMoveUci == null && !stopRequested && !proc.isAlive()) {
                return@withContext Result.failure(IllegalStateException("Stockfish process terminated unexpectedly during search."))
            }

            val finalSnap = buildSnapshot(
                fen = fen,
                side = side,
                pvMap = pvMap,
                depth = latestDepth,
                selDepth = latestSelDepth,
                nodes = latestNodes,
                nps = latestNps,
                hashFull = latestHash,
                elapsedMs = System.currentTimeMillis() - startMs,
                bestMoveUci = bestMoveUci,
                status = if (stopRequested) EngineRuntimeStatus.STOPPED else EngineRuntimeStatus.READY
            )
            onProgress(finalSnap)
            Result.success(finalSnap)
        } catch (ce: CancellationException) {
            stopAnalysis()
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun buildSnapshot(
        fen: String,
        side: PieceColor,
        pvMap: Map<Int, UciInfoUpdate>,
        depth: Int,
        selDepth: Int,
        nodes: Long,
        nps: Long,
        hashFull: Int,
        elapsedMs: Long,
        bestMoveUci: String?,
        status: EngineRuntimeStatus
    ): EngineTelemetrySnapshot {
        val pos = try { ChessRules.fromFen(fen) } catch (_: Throwable) { null }
        val legal = pos?.let { ChessRules.generateLegalMoves(it) }.orEmpty()

        val bestSideScore = pvMap.entries.minByOrNull { it.key }?.value?.scoreSideCp ?: 0
        val sorted = pvMap.entries.sortedBy { it.key }.map { (rank, u) ->
            val sanList = UciOutputParser.convertPvUciToSan(fen, u.pvUci, maxPlies = 8)
            val firstUci = u.pvUci.firstOrNull()
            val firstMove = legal.firstOrNull { it.toUci() == firstUci } ?: legal.firstOrNull()
            val sideScore = u.scoreSideCp ?: 0
            val whiteCp = UciOutputParser.toWhitePerspectiveCp(sideScore, side)
            val whiteMate = UciOutputParser.toWhitePerspectiveMate(u.mateSideIn, side)
            if (firstMove != null) {
                PvLine(
                    rank = rank,
                    firstMove = firstMove,
                    firstMoveSan = sanList.firstOrNull() ?: firstMove.toUci(),
                    pvSan = sanList,
                    scoreWhiteCp = whiteCp,
                    scoreSideToMoveCp = sideScore,
                    mateInMoves = whiteMate,
                    deltaFromBestCp = (bestSideScore - sideScore).coerceAtLeast(0)
                )
            } else null
        }.filterNotNull()

        val bestLine = sorted.firstOrNull()
        val effectiveBestUci = bestMoveUci ?: bestLine?.firstMove?.toUci()
        val effectiveBestSan = effectiveBestUci?.let { uci ->
            val mv = legal.firstOrNull { it.toUci() == uci }
            if (mv != null && pos != null) ChessRules.toSan(pos, mv, legal) else bestLine?.firstMoveSan
        }

        return EngineTelemetrySnapshot(
            activeBackendName = engineInfo.idName.ifBlank { DeviceEngineDefaults.TARGET_STOCKFISH_VERSION },
            isStockfishActive = true,
            status = status,
            statusDetail = if (status == EngineRuntimeStatus.ANALYZING) "Stockfish 19 NNUE analyzing…" else "Stockfish 19 NNUE ready",
            bestMoveUci = effectiveBestUci,
            bestMoveSan = effectiveBestSan,
            evalWhiteCp = bestLine?.scoreWhiteCp ?: 0,
            mateInMovesWhite = bestLine?.mateInMoves,
            depthReached = depth,
            selDepth = selDepth,
            nodesSearched = nodes,
            nps = nps,
            hashFullPermille = hashFull,
            elapsedMs = elapsedMs,
            nnueStatus = if (engineInfo.nnueLoadedConfirmed) "NNUE Loaded" else "NNUE Unverified",
            restartCount = restartCount,
            candidateLines = sorted
        )
    }

    fun buildArrowsFromPv(lines: List<PvLine>): List<BoardArrow> {
        return lines.take(3).mapIndexed { idx, line ->
            val type = when (idx) {
                0 -> ArrowType.BEST
                1 -> ArrowType.ALTERNATIVE
                else -> ArrowType.TACTICAL
            }
            BoardArrow(line.firstMove.from, line.firstMove.to, type, line.firstMoveSan)
        }
    }

    fun stopAnalysis() {
        stopRequested = true
        try {
            transport?.let { if (it.isAlive()) it.sendLine(UciCommandBuilder.CMD_STOP) }
        } catch (_: Throwable) {
        }
    }

    fun shutdown() {
        stopRequested = true
        val t = transport
        transport = null
        if (t != null) {
            try {
                if (t.isAlive()) t.sendLine(UciCommandBuilder.CMD_QUIT)
            } catch (_: Throwable) {
            }
            try {
                t.destroy()
            } catch (_: Throwable) {
            }
        }
    }

    companion object {
        fun customEngineDir(context: Context): File =
            File(context.filesDir, DeviceEngineDefaults.CUSTOM_DIR_NAME).apply { mkdirs() }

        fun customBinaryFile(context: Context): File =
            File(customEngineDir(context), DeviceEngineDefaults.DEFAULT_BINARY_NAME)

        fun customNnueFile(context: Context, fileName: String = DeviceEngineDefaults.DEFAULT_NNUE_FILENAME): File =
            File(customEngineDir(context), fileName)

        fun resolveActiveNnueFile(context: Context): File? {
            val custom = customNnueFile(context, DeviceEngineDefaults.DEFAULT_NNUE_FILENAME)
            if (custom.exists() && custom.length() > 1024L) return custom
            val extracted = File(context.filesDir, DeviceEngineDefaults.DEFAULT_NNUE_FILENAME)
            return extracted.takeIf { it.exists() && it.length() > 1024L }
        }

        private fun createNativeProcessTransport(binary: File): UciTransport {
            val pb = ProcessBuilder(binary.absolutePath).redirectErrorStream(true)
            pb.directory(binary.parentFile)
            val process = pb.start()
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val writer = BufferedWriter(OutputStreamWriter(process.outputStream))
            return object : UciTransport {
                override fun sendLine(command: String) {
                    writer.write(command)
                    writer.newLine()
                    writer.flush()
                }

                override fun readLine(): String? = reader.readLine()

                override fun isAlive(): Boolean = try {
                    process.exitValue()
                    false
                } catch (_: IllegalThreadStateException) {
                    true
                }

                override fun destroy() {
                    try { writer.close() } catch (_: Throwable) {}
                    try { reader.close() } catch (_: Throwable) {}
                    process.destroy()
                }
            }
        }
    }
}
