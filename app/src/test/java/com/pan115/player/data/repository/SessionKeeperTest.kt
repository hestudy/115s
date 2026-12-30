package com.pan115.player.data.repository

import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.SessionMaintenanceMeta
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionKeeperTest {

    private class FakeStore(
        var credential: Pan115Credential = Pan115Credential(
            uid = "1001_R2_1700000000",
            cid = "cid_1",
            seid = "seid_1",
            kid = "kid_1",
            loginApp = LoginApp.ALIPAY_MINI.apiValue,
            userName = "CinemaVIP",
            isVip = true
        ),
        var meta: SessionMaintenanceMeta = SessionMaintenanceMeta()
    ) : SessionKeeperStore {
        var saveRenewedCount = 0

        override fun currentCredential(): Pan115Credential = credential

        override suspend fun loadMaintenanceMeta(): SessionMaintenanceMeta = meta

        override suspend fun updateMaintenanceMeta(transform: (SessionMaintenanceMeta) -> SessionMaintenanceMeta) {
            meta = transform(meta)
        }

        override suspend fun saveRenewedCredential(credential: Pan115Credential, issuedAtMs: Long) {
            saveRenewedCount++
            this.credential = credential
            meta = SessionMaintenanceMeta(
                credentialIssuedAtMs = issuedAtMs,
                lastKeepAliveAtMs = issuedAtMs,
                lastRenewAttemptAtMs = 0L
            )
        }
    }

    private class FakeApi : SessionKeeperApi {
        var checkCount = 0
        var renewCount = 0
        var checkHandler: suspend () -> Boolean = { true }
        var renewHandler: suspend (Pan115Credential) -> Pan115Credential = { old ->
            old.copy(uid = "1001_R2_1799999999", cid = "cid_new", seid = "seid_new")
        }

        override suspend fun checkSessionValid(): Boolean {
            checkCount++
            return checkHandler()
        }

        override suspend fun selfRenewCredential(currentCred: Pan115Credential): Pan115Credential {
            renewCount++
            return renewHandler(currentCred)
        }
    }

    @Test
    fun maintainIfDue_skipsWhenNotLoggedIn() = runTest {
        val store = FakeStore(credential = Pan115Credential())
        val api = FakeApi()
        val keeper = SessionKeeper(store, api, nowProvider = { 10_000_000L })

        assertEquals(SessionKeeper.MaintenanceOutcome.SKIPPED_NOT_LOGGED_IN, keeper.maintainIfDue())
        assertEquals(0, api.checkCount)
        assertEquals(0, api.renewCount)
    }

    @Test
    fun maintainIfDue_skipsWithin24hAndRunsKeepAliveAfter24h() = runTest {
        val dayMs = 24L * 60L * 60L * 1000L
        var now = 100L * dayMs
        val store = FakeStore(
            meta = SessionMaintenanceMeta(
                credentialIssuedAtMs = now,
                lastKeepAliveAtMs = now
            )
        )
        val api = FakeApi()
        val keeper = SessionKeeper(store, api, nowProvider = { now })

        // 12 hours later: too recent -> zero network requests
        now += dayMs / 2
        assertEquals(SessionKeeper.MaintenanceOutcome.SKIPPED_RECENT, keeper.maintainIfDue())
        assertEquals(0, api.checkCount)
        assertEquals(0, api.renewCount)

        // 24 hours later: runs lightweight keep-alive once
        now += dayMs / 2
        assertEquals(SessionKeeper.MaintenanceOutcome.KEEP_ALIVE_OK, keeper.maintainIfDue())
        assertEquals(1, api.checkCount)
        assertEquals(0, api.renewCount)
        assertEquals(now, store.meta.lastKeepAliveAtMs)

        // Immediate second call: skipped
        assertEquals(SessionKeeper.MaintenanceOutcome.SKIPPED_RECENT, keeper.maintainIfDue())
        assertEquals(1, api.checkCount)
    }

    @Test
    fun maintainIfDue_selfRenewsSilentlyAfter7DaysAndResetsTimestamps() = runTest {
        val dayMs = 24L * 60L * 60L * 1000L
        var now = 100L * dayMs
        val store = FakeStore(
            meta = SessionMaintenanceMeta(
                credentialIssuedAtMs = now - 7L * dayMs,
                lastKeepAliveAtMs = now - dayMs
            )
        )
        val api = FakeApi()
        val keeper = SessionKeeper(store, api, nowProvider = { now })

        assertEquals(SessionKeeper.MaintenanceOutcome.RENEWED, keeper.maintainIfDue())
        assertEquals(1, api.renewCount)
        assertEquals(0, api.checkCount)
        assertEquals(1, store.saveRenewedCount)
        assertEquals("seid_new", store.credential.seid)
        assertEquals(now, store.meta.credentialIssuedAtMs)
        assertEquals(now, store.meta.lastKeepAliveAtMs)

        // Subsequent launch right after renewal does nothing
        assertEquals(SessionKeeper.MaintenanceOutcome.SKIPPED_RECENT, keeper.maintainIfDue())
        assertEquals(1, api.renewCount)
    }

    @Test
    fun maintainIfDue_preservesExistingSessionAndBacksOff24hOnRenewFailure() = runTest {
        val dayMs = 24L * 60L * 60L * 1000L
        var now = 100L * dayMs
        val store = FakeStore(
            meta = SessionMaintenanceMeta(
                credentialIssuedAtMs = now - 8L * dayMs,
                lastKeepAliveAtMs = now
            )
        )
        val api = FakeApi().apply {
            renewHandler = { throw Pan115Exception.ApiError(403, "IP登录异常") }
        }
        val keeper = SessionKeeper(store, api, nowProvider = { now })

        assertEquals(SessionKeeper.MaintenanceOutcome.RENEW_FAILED_BACKOFF, keeper.maintainIfDue())
        assertEquals(1, api.renewCount)
        assertEquals("Existing valid credential must stay intact", "seid_1", store.credential.seid)
        assertEquals(now, store.meta.lastRenewAttemptAtMs)

        // 6 hours later: still inside 24h failure cooldown -> must NOT retry self-renewal
        now += 6L * 60L * 60L * 1000L
        assertEquals(SessionKeeper.MaintenanceOutcome.SKIPPED_RECENT, keeper.maintainIfDue())
        assertEquals(1, api.renewCount)

        // 24 hours later: cooldown elapsed -> eligible to retry
        now += 18L * 60L * 60L * 1000L
        api.renewHandler = { old -> old.copy(seid = "seid_recovered") }
        assertEquals(SessionKeeper.MaintenanceOutcome.RENEWED, keeper.maintainIfDue())
        assertEquals(2, api.renewCount)
        assertEquals("seid_recovered", store.credential.seid)
    }

    @Test
    fun maintainIfDue_doesNotResurrectSessionIfUserLoggedOutDuringRenewal() = runTest {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 100L * dayMs
        val store = FakeStore(
            meta = SessionMaintenanceMeta(
                credentialIssuedAtMs = now - 8L * dayMs,
                lastKeepAliveAtMs = now - dayMs
            )
        )
        val api = FakeApi().apply {
            renewHandler = { old ->
                // Simulate user clicking logout while renewal network call was in flight
                store.credential = Pan115Credential()
                old.copy(seid = "seid_should_not_save")
            }
        }
        val keeper = SessionKeeper(store, api, nowProvider = { now })

        assertEquals(SessionKeeper.MaintenanceOutcome.SKIPPED_NOT_LOGGED_IN, keeper.maintainIfDue())
        assertEquals(0, store.saveRenewedCount)
        assertTrue(!store.credential.isValid())
    }

    @Test
    fun maintainIfDue_legacySessionWithoutIssuedAtSeedsGracefullyAndRunsKeepAliveFirst() = runTest {
        val dayMs = 24L * 60L * 60L * 1000L
        var now = 100L * dayMs
        val store = FakeStore(meta = SessionMaintenanceMeta()) // all zeros from legacy upgrade
        val api = FakeApi()
        val keeper = SessionKeeper(store, api, nowProvider = { now })

        // First launch after upgrade seeds issuedAt to (now - 6d) and only runs keep-alive
        assertEquals(SessionKeeper.MaintenanceOutcome.KEEP_ALIVE_OK, keeper.maintainIfDue())
        assertEquals(1, api.checkCount)
        assertEquals(0, api.renewCount)
        assertEquals(now - 6L * dayMs, store.meta.credentialIssuedAtMs)

        // 24h later, seeded age reaches 7d -> silently renews
        now += dayMs
        assertEquals(SessionKeeper.MaintenanceOutcome.RENEWED, keeper.maintainIfDue())
        assertEquals(1, api.renewCount)
    }
}
