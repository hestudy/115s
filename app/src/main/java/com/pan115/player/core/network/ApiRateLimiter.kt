package com.pan115.player.core.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Simple pacing rate limiter so we never burst 115 API endpoints and trigger anti-abuse checks.
 */
class ApiRateLimiter(
    private val minIntervalMs: Long = 500L,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    private val mutex = Mutex()
    private var lastCallMs: Long = 0L

    suspend fun <T> withPermit(block: suspend () -> T): T {
        mutex.withLock {
            val now = nowMs()
            val elapsed = now - lastCallMs
            if (lastCallMs > 0L && elapsed < minIntervalMs) {
                delay(minIntervalMs - elapsed)
            }
            lastCallMs = nowMs()
        }
        return block()
    }
}
