package com.example.chess.uci

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Verifies official Stockfish NNUE evaluation files using SHA-256 prefix matching.
 * Official Stockfish filenames follow the format: `nn-<first-12-sha256-hex-chars>.nnue`.
 * For Stockfish-master (commit aa293168), the default file is `nn-c4ea7c94357a.nnue`.
 */
object NnueIntegrityVerifier {

    private val filenameRegex = Regex("^nn-([0-9a-fA-F]{12})\\.nnue$")

    fun extractExpectedHashPrefix(fileName: String): String? =
        filenameRegex.matchEntire(fileName)?.groupValues?.getOrNull(1)?.lowercase()

    fun verifyFile(
        file: File,
        expectedPrefixOverride: String? = null
    ): NnueVerificationResult {
        val expected = (expectedPrefixOverride ?: extractExpectedHashPrefix(file.name) ?: "").lowercase()
        if (!file.exists()) {
            return NnueVerificationResult(
                isValid = false,
                expectedPrefix = expected,
                actualSha256Hex = null,
                fileSizeBytes = 0L,
                message = "NNUE file missing: ${file.name}"
            )
        }
        val size = file.length()
        if (size < 1024L) {
            return NnueVerificationResult(
                isValid = false,
                expectedPrefix = expected,
                actualSha256Hex = null,
                fileSizeBytes = size,
                message = "NNUE file too small ($size bytes) — likely truncated or invalid"
            )
        }

        val shaHex = try {
            computeSha256Hex(file)
        } catch (t: Throwable) {
            return NnueVerificationResult(
                isValid = false,
                expectedPrefix = expected,
                actualSha256Hex = null,
                fileSizeBytes = size,
                message = "Failed to read NNUE checksum: ${t.message}"
            )
        }

        if (expected.isNotEmpty() && !shaHex.startsWith(expected)) {
            return NnueVerificationResult(
                isValid = false,
                expectedPrefix = expected,
                actualSha256Hex = shaHex,
                fileSizeBytes = size,
                message = "NNUE SHA-256 mismatch: expected prefix $expected, got ${shaHex.take(12)}"
            )
        }

        return NnueVerificationResult(
            isValid = true,
            expectedPrefix = expected,
            actualSha256Hex = shaHex,
            fileSizeBytes = size,
            message = "Verified NNUE (${file.name}, SHA-256 ${shaHex.take(12)}…, ${size / 1024} KB)"
        )
    }

    fun computeSha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
