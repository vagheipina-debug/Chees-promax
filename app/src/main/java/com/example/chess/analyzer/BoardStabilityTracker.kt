package com.example.chess.analyzer

/**
 * Confirms that a detected chessboard position remains stable across consecutive
 * frames before committing an update to the chess engine.
 * Prevents false move detection during piece animations AND avoids hanging
 * forever on Confirming Change (1/2) via an explicit confirmation timeout.
 */
class BoardStabilityTracker(
    private val requiredStableFrames: Int = 2,
    private val confirmationTimeoutMs: Long = 3_500L
) {
    private var lastConfirmedFingerprint: Long? = null
    private var pendingFingerprint: Long? = null
    private var pendingCount: Int = 0
    private var pendingSinceMs: Long = 0L

    data class StabilityDecision(
        val shouldCommit: Boolean,
        val isStable: Boolean,
        val pendingFrames: Int,
        val timedOut: Boolean,
        val trackingStatus: TrackingStatus,
        val confirmedFingerprint: Long?
    )

    fun observe(
        fingerprint: Long,
        nowMs: Long = System.currentTimeMillis()
    ): StabilityDecision {
        if (fingerprint == 0L) {
            return StabilityDecision(
                shouldCommit = false,
                isStable = lastConfirmedFingerprint != null,
                pendingFrames = pendingCount,
                timedOut = false,
                trackingStatus = if (lastConfirmedFingerprint != null) TrackingStatus.ACTIVE else TrackingStatus.RESYNC_REQUIRED,
                confirmedFingerprint = lastConfirmedFingerprint
            )
        }

        // First frame ever seen: commit immediately so the user gets immediate feedback
        if (lastConfirmedFingerprint == null) {
            lastConfirmedFingerprint = fingerprint
            pendingFingerprint = null
            pendingCount = 0
            pendingSinceMs = 0L
            return StabilityDecision(
                shouldCommit = true,
                isStable = true,
                pendingFrames = 0,
                timedOut = false,
                trackingStatus = TrackingStatus.CONFIRMED,
                confirmedFingerprint = fingerprint
            )
        }

        // Matches already confirmed board — nothing changed
        if (fingerprint == lastConfirmedFingerprint) {
            pendingFingerprint = null
            pendingCount = 0
            pendingSinceMs = 0L
            return StabilityDecision(
                shouldCommit = false,
                isStable = true,
                pendingFrames = 0,
                timedOut = false,
                trackingStatus = TrackingStatus.CONFIRMED,
                confirmedFingerprint = lastConfirmedFingerprint
            )
        }

        // Candidate new board state: wait until repeated OR timeout expires
        if (fingerprint == pendingFingerprint) {
            pendingCount++
            val timedOut = confirmationTimeoutMs > 0L && (nowMs - pendingSinceMs) >= confirmationTimeoutMs
            if (pendingCount >= requiredStableFrames.coerceAtLeast(1) || timedOut) {
                lastConfirmedFingerprint = fingerprint
                pendingFingerprint = null
                pendingCount = 0
                pendingSinceMs = 0L
                return StabilityDecision(
                    shouldCommit = true,
                    isStable = true,
                    pendingFrames = 0,
                    timedOut = timedOut,
                    trackingStatus = TrackingStatus.CONFIRMED,
                    confirmedFingerprint = fingerprint
                )
            }
        } else {
            pendingFingerprint = fingerprint
            pendingCount = 1
            pendingSinceMs = nowMs
        }

        return StabilityDecision(
            shouldCommit = false,
            isStable = false,
            pendingFrames = pendingCount,
            timedOut = false,
            trackingStatus = TrackingStatus.WAITING_STABLE,
            confirmedFingerprint = lastConfirmedFingerprint
        )
    }

    /**
     * Call periodically (e.g., on resync or UI tick) to prevent hanging forever on 1/2
     * when Android 14+ single-app sharing pauses frame delivery in the background.
     */
    fun checkTimeout(nowMs: Long = System.currentTimeMillis()): StabilityDecision? {
        val pending = pendingFingerprint ?: return null
        if (confirmationTimeoutMs <= 0L) return null
        if ((nowMs - pendingSinceMs) >= confirmationTimeoutMs) {
            lastConfirmedFingerprint = pending
            pendingFingerprint = null
            pendingCount = 0
            pendingSinceMs = 0L
            return StabilityDecision(
                shouldCommit = true,
                isStable = true,
                pendingFrames = 0,
                timedOut = true,
                trackingStatus = TrackingStatus.RESYNC_REQUIRED,
                confirmedFingerprint = pending
            )
        }
        return null
    }

    fun reset() {
        lastConfirmedFingerprint = null
        pendingFingerprint = null
        pendingCount = 0
        pendingSinceMs = 0L
    }
}
