package com.kei.pulse.data

/**
 * Spaces out retries of a hardware probe that failed. A probe can fail only because root was not answering yet (early
 * boot, a restarting root daemon), so a failure must never be cached for good — but it must not be repeated on every
 * one-second tick either.
 */
class RetryGate(
    private val waitMs: Long,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private var failedAtMs: Long? = null

    /** True on the first try, and again once [waitMs] has passed since the last [failed]. */
    fun due(): Boolean = failedAtMs?.let { nowMs() - it >= waitMs } ?: true

    fun failed() {
        failedAtMs = nowMs()
    }

    companion object {
        const val PROBE_RETRY_MS = 30_000L
    }
}
