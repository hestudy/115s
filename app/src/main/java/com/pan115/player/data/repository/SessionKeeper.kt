package com.pan115.player.data.repository

import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.SessionMaintenanceMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface SessionKeeperStore {
    fun currentCredential(): Pan115Credential
    suspend fun loadMaintenanceMeta(): SessionMaintenanceMeta
    suspend fun updateMaintenanceMeta(transform: (SessionMaintenanceMeta) -> SessionMaintenanceMeta)
    suspend fun saveRenewedCredential(credential: Pan115Credential, issuedAtMs: Long)
}

interface SessionKeeperApi {
    suspend fun checkSessionValid(): Boolean
    suspend fun selfRenewCredential(currentCred: Pan115Credential): Pan115Credential
}

/**
 * Ultra-low-frequency session maintenance coordinator:
 * - At most once per [keepAliveIntervalMs] (default 24h), touches 115's lightweight status endpoint
 *   to keep the session active without disturbing other devices.
 * - At most once per [selfRenewIntervalMs] (default 7d), silently self-renews credentials on the
 *   same terminal slot while the current session is still valid.
 * - Never invalidates or overwrites the existing credential if keep-alive or self-renewal fails,
 *   and enforces a [renewFailureCooldownMs] (default 24h) backoff after any renewal error.
 */
class SessionKeeper(
    private val store: SessionKeeperStore,
    private val api: SessionKeeperApi,
    private val nowProvider: () -> Long = System::currentTimeMillis,
    private val keepAliveIntervalMs: Long = DEFAULT_KEEP_ALIVE_INTERVAL_MS,
    private val selfRenewIntervalMs: Long = DEFAULT_SELF_RENEW_INTERVAL_MS,
    private val renewFailureCooldownMs: Long = DEFAULT_RENEW_FAILURE_COOLDOWN_MS,
    private val networkRetryBackoffMs: Long = DEFAULT_NETWORK_RETRY_BACKOFF_MS
) {

    enum class MaintenanceOutcome {
        SKIPPED_NOT_LOGGED_IN,
        SKIPPED_RECENT,
        KEEP_ALIVE_OK,
        KEEP_ALIVE_UNHEALTHY,
        KEEP_ALIVE_NETWORK_ERROR,
        RENEWED,
        RENEW_FAILED_BACKOFF
    }

    private val mutex = Mutex()
    private var lastKeepAliveNetworkErrorAtMs: Long = 0L

    suspend fun maintainIfDue(): MaintenanceOutcome = mutex.withLock {
        val currentCred = store.currentCredential()
        if (!currentCred.isValid()) return@withLock MaintenanceOutcome.SKIPPED_NOT_LOGGED_IN

        val now = nowProvider()
        var meta = store.loadMaintenanceMeta()

        // Seed existing upgraded sessions (whose issuedAt was not recorded yet) so they don't
        // burst self-renewal on upgrade launch, but still qualify after ~24h.
        if (meta.credentialIssuedAtMs <= 0L) {
            val seededIssuedAt = (now - (selfRenewIntervalMs - keepAliveIntervalMs).coerceAtLeast(0L)).coerceAtLeast(1L)
            store.updateMaintenanceMeta { it.copy(credentialIssuedAtMs = seededIssuedAt) }
            meta = meta.copy(credentialIssuedAtMs = seededIssuedAt)
        }

        val sessionAgeMs = (now - meta.credentialIssuedAtMs).coerceAtLeast(0L)
        val renewCooldownElapsed =
            meta.lastRenewAttemptAtMs <= 0L || (now - meta.lastRenewAttemptAtMs) >= renewFailureCooldownMs

        if (sessionAgeMs >= selfRenewIntervalMs && renewCooldownElapsed) {
            store.updateMaintenanceMeta { it.copy(lastRenewAttemptAtMs = now) }
            return@withLock try {
                val renewed = api.selfRenewCredential(currentCred)
                // Guard against concurrent logout or account switch while renewal was in flight
                val latestCred = store.currentCredential()
                if (!latestCred.isValid() || latestCred.uid != currentCred.uid) {
                    MaintenanceOutcome.SKIPPED_NOT_LOGGED_IN
                } else {
                    store.saveRenewedCredential(renewed, issuedAtMs = now)
                    lastKeepAliveNetworkErrorAtMs = 0L
                    MaintenanceOutcome.RENEWED
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing credential completely untouched; 24h cooldown is already recorded.
                MaintenanceOutcome.RENEW_FAILED_BACKOFF
            }
        }

        val keepAliveDue =
            meta.lastKeepAliveAtMs <= 0L || (now - meta.lastKeepAliveAtMs) >= keepAliveIntervalMs
        if (!keepAliveDue) {
            return@withLock MaintenanceOutcome.SKIPPED_RECENT
        }

        if (lastKeepAliveNetworkErrorAtMs > 0L && (now - lastKeepAliveNetworkErrorAtMs) < networkRetryBackoffMs) {
            return@withLock MaintenanceOutcome.SKIPPED_RECENT
        }

        val alive = try {
            api.checkSessionValid()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            lastKeepAliveNetworkErrorAtMs = now
            return@withLock MaintenanceOutcome.KEEP_ALIVE_NETWORK_ERROR
        }

        lastKeepAliveNetworkErrorAtMs = 0L
        store.updateMaintenanceMeta { it.copy(lastKeepAliveAtMs = now) }
        if (alive) MaintenanceOutcome.KEEP_ALIVE_OK else MaintenanceOutcome.KEEP_ALIVE_UNHEALTHY
    }

    companion object {
        const val DEFAULT_KEEP_ALIVE_INTERVAL_MS = 24L * 60L * 60L * 1000L
        const val DEFAULT_SELF_RENEW_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L
        const val DEFAULT_RENEW_FAILURE_COOLDOWN_MS = 24L * 60L * 60L * 1000L
        const val DEFAULT_NETWORK_RETRY_BACKOFF_MS = 5L * 60L * 1000L
    }
}
