package com.example.chess.uci

import com.example.chess.ai.PvLine

/**
 * Selects whether analysis prefers native Stockfish 19 (via UCI), requires Stockfish strictly,
 * or explicitly uses the app's built-in offline Kotlin engine.
 */
enum class EngineBackendMode(val label: String) {
    AUTO_PREFER_STOCKFISH("Auto (Stockfish 19)"),
    STOCKFISH_ONLY("Stockfish 19 Only"),
    BUILTIN_OFFLINE("Built-in Kotlin")
}

enum class EngineRuntimeStatus(val label: String, val isHealthy: Boolean) {
    IDLE("IDLE", true),
    INITIALIZING("INITIALIZING", true),
    READY("READY", true),
    ANALYZING("ANALYZING", true),
    STOPPED("STOPPED", true),
    DISABLED("OFF", false),
    UNAVAILABLE_MISSING_BINARY("STOCKFISH BINARY MISSING", false),
    UNAVAILABLE_MISSING_NNUE("NNUE FILE MISSING", false),
    UNAVAILABLE_NNUE_CORRUPT("NNUE CHECKSUM INVALID", false),
    UNAVAILABLE_ARCH_UNSUPPORTED("CPU ABI UNSUPPORTED", false),
    CRASHED("ENGINE CRASHED", false),
    ERROR("ENGINE ERROR", false)
}

data class StockfishEngineSettings(
    val engineEnabled: Boolean = true,
    val backendMode: EngineBackendMode = EngineBackendMode.AUTO_PREFER_STOCKFISH,
    val analysisDepth: Int = 12,
    val thinkingTimeMs: Long = 1500L,
    val cpuThreads: Int = 2,
    val hashMb: Int = 32,
    val multiPvCount: Int = 3,
    val infiniteAnalysis: Boolean = false,
    val skillLevel: Int = 20,
    val showWdl: Boolean = false
)

data class DeviceEngineProfile(
    val primaryAbi: String,
    val supportedAbis: List<String>,
    val isArm64Supported: Boolean,
    val cpuCores: Int,
    val totalRamMb: Long,
    val recommendedThreads: Int,
    val maxSafeThreads: Int,
    val recommendedHashMb: Int,
    val maxSafeHashMb: Int
)

object DeviceEngineDefaults {
    const val TARGET_STOCKFISH_VERSION = "Stockfish (master aa293168)"
    const val SOURCE_COMMIT_SHA = "aa2931684e53f1d165726dcdf1a70c9f2a26c351"
    const val RECOMMENDED_NDK_VERSION = "30.0.16248370"
    const val DEFAULT_BINARY_NAME = "libstockfish.so"
    const val CUSTOM_DIR_NAME = "stockfish_custom"
    const val DEFAULT_NNUE_FILENAME = "nn-c4ea7c94357a.nnue"
    const val DEFAULT_NNUE_SHA256_PREFIX = "c4ea7c94357a"

    /**
     * Pure helper for computing conservative thermal/battery-aware defaults.
     * Directly unit-testable without Android Context.
     */
    fun computeSafeDefaults(
        cpuCores: Int,
        totalRamMb: Long,
        supportedAbis: List<String>
    ): DeviceEngineProfile {
        val safeCores = cpuCores.coerceAtLeast(1)
        val isArm64 = supportedAbis.any { it == "arm64-v8a" }
        // Leave headroom for UI, MediaProjection, and thermal stability
        val maxThreads = (safeCores - 1).coerceIn(1, 6)
        val recThreads = when {
            safeCores >= 8 -> 3
            safeCores >= 4 -> 2
            else -> 1
        }.coerceAtMost(maxThreads)

        val maxHash = when {
            totalRamMb >= 8192 -> 256
            totalRamMb >= 4096 -> 128
            totalRamMb >= 2048 -> 64
            else -> 32
        }
        val recHash = when {
            totalRamMb >= 6144 -> 64
            totalRamMb >= 3072 -> 32
            else -> 16
        }.coerceAtMost(maxHash)

        return DeviceEngineProfile(
            primaryAbi = supportedAbis.firstOrNull() ?: "unknown",
            supportedAbis = supportedAbis,
            isArm64Supported = isArm64,
            cpuCores = safeCores,
            totalRamMb = totalRamMb.coerceAtLeast(512L),
            recommendedThreads = recThreads,
            maxSafeThreads = maxThreads,
            recommendedHashMb = recHash,
            maxSafeHashMb = maxHash
        )
    }

    fun clampSettings(
        settings: StockfishEngineSettings,
        profile: DeviceEngineProfile
    ): StockfishEngineSettings = settings.copy(
        analysisDepth = settings.analysisDepth.coerceIn(1, 24),
        thinkingTimeMs = settings.thinkingTimeMs.coerceIn(100L, 15_000L),
        cpuThreads = settings.cpuThreads.coerceIn(1, profile.maxSafeThreads),
        hashMb = settings.hashMb.coerceIn(8, profile.maxSafeHashMb),
        multiPvCount = settings.multiPvCount.coerceIn(1, 5),
        skillLevel = settings.skillLevel.coerceIn(0, 20)
    )
}

data class NnueVerificationResult(
    val isValid: Boolean,
    val expectedPrefix: String,
    val actualSha256Hex: String?,
    val fileSizeBytes: Long,
    val message: String
)

data class StockfishProbeReport(
    val binaryFound: Boolean,
    val binaryExecutable: Boolean,
    val binaryPath: String?,
    val nnueFound: Boolean,
    val nnueVerification: NnueVerificationResult?,
    val abiSupported: Boolean,
    val status: EngineRuntimeStatus,
    val detailMessage: String
)

data class UciEngineInfo(
    val idName: String = "",
    val idAuthor: String = "",
    val optionsSeen: Set<String> = emptySet(),
    val nnueLoadedConfirmed: Boolean = false
)

data class UciInfoUpdate(
    val depth: Int = 0,
    val selDepth: Int = 0,
    val multiPvIndex: Int = 1,
    val scoreSideCp: Int? = null,
    val mateSideIn: Int? = null,
    val isLowerBound: Boolean = false,
    val isUpperBound: Boolean = false,
    val nodes: Long = 0L,
    val nps: Long = 0L,
    val hashFullPermille: Int = 0,
    val timeMs: Long = 0L,
    val pvUci: List<String> = emptyList(),
    val rawLine: String = ""
)

sealed class UciMessage {
    data class Id(val key: String, val value: String) : UciMessage()
    data class OptionDef(val name: String, val raw: String) : UciMessage()
    data object UciOk : UciMessage()
    data object ReadyOk : UciMessage()
    data class Info(val update: UciInfoUpdate) : UciMessage()
    data class InfoString(val text: String) : UciMessage()
    data class BestMove(val moveUci: String, val ponderUci: String?) : UciMessage()
    data class Unknown(val raw: String) : UciMessage()
}

data class EngineTelemetrySnapshot(
    val activeBackendName: String = "Checking...",
    val isStockfishActive: Boolean = false,
    val status: EngineRuntimeStatus = EngineRuntimeStatus.IDLE,
    val statusDetail: String = "Engine initializing...",
    val bestMoveUci: String? = null,
    val bestMoveSan: String? = null,
    val evalWhiteCp: Int = 0,
    val mateInMovesWhite: Int? = null,
    val depthReached: Int = 0,
    val selDepth: Int = 0,
    val nodesSearched: Long = 0L,
    val nps: Long = 0L,
    val hashFullPermille: Int = 0,
    val elapsedMs: Long = 0L,
    val nnueStatus: String = "Not loaded",
    val restartCount: Int = 0,
    val candidateLines: List<PvLine> = emptyList()
)

/**
 * Abstraction over a UCI stdin/stdout process so native ProcessBuilder execution
 * and pure-JVM loopback unit tests share the exact same protocol engine.
 */
interface UciTransport {
    fun sendLine(command: String)
    fun readLine(): String?
    fun isAlive(): Boolean
    fun destroy()
}
