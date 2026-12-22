package com.example.chess.analyzer

/**
 * Confirms that a detected chessboard position remains stable across consecutive
 * frames before committing an update to the chess engine.
 * Prevents false move detection while pieces are sliding/animating on screen.
 */
class BoardStabilityTracker(
    private val requiredStableFrames: Int = 2
) {
    private var lastConfirmedFingerprint: Long? = null
    private var pendingFingerprint: Long? = null
    private var pendingCount: Int = 0

    data class StabilityDecision(
        val shouldCommit: Boolean,
        val isStable: Boolean,
        val pendingFrames: Int,
        val confirmedFingerprint: Long?
    )

    fun observe(fingerprint: Long): StabilityDecision {
        if (fingerprint == 0L) {
            return StabilityDecision(
                shouldCommit = false,
                isStable = lastConfirmedFingerprint != null,
                pendingFrames = pendingCount,
                confirmedFingerprint = lastConfirmedFingerprint
            )
        }

        // First frame ever seen: commit immediately so the user sees instant feedback
        if (lastConfirmedFingerprint == null) {
            lastConfirmedFingerprint = fingerprint
            pendingFingerprint = null
            pendingCount = 0
            return StabilityDecision(
                shouldCommit = true,
                isStable = true,
                pendingFrames = 0,
                confirmedFingerprint = fingerprint
            )
        }

        // Matches the already confirmed board — nothing changed
        if (fingerprint == lastConfirmedFingerprint) {
            pendingFingerprint = null
            pendingCount = 0
            return StabilityDecision(
                shouldCommit = false,
                isStable = true,
                pendingFrames = 0,
                confirmedFingerprint = lastConfirmedFingerprint
            )
        }

        // Candidate new board state: wait until it repeats requiredStableFrames times
        if (fingerprint == pendingFingerprint) {
            pendingCount++
        } else {
            pendingFingerprint = fingerprint
            pendingCount = 1
        }

        return if (pendingCount >= requiredStableFrames.coerceAtLeast(1)) {
            lastConfirmedFingerprint = fingerprint
            pendingFingerprint = null
            pendingCount = 0
            StabilityDecision(
                shouldCommit = true,
                isStable = true,
                pendingFrames = 0,
                confirmedFingerprint = fingerprint
            )
        } else {
            StabilityDecision(
                shouldCommit = false,
                isStable = false,
                pendingFrames = pendingCount,
                confirmedFingerprint = lastConfirmedFingerprint
            )
        }
    }

    fun reset() {
        lastConfirmedFingerprint = null
        pendingFingerprint = null
        pendingCount = 0
    }
}
