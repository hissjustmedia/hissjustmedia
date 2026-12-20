package com.example.data.remote

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteConfigManagerTest {

    private lateinit var context: Context
    private lateinit var store: RemoteConfigStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = RemoteConfigStore(context)
        runBlocking {
            store.clearCachedConfigs()
            store.setServerConfig("", "")
        }
    }

    @Test
    fun `api client strictly rejects non-https and localhost endpoints`() = runBlocking {
        val apiClient = RemoteConfigApiClient(OkHttpClient())

        val httpOutcome = apiClient.fetchConfig(
            url = "http://example.com/config.json",
            etag = null,
            appVersionCode = 1,
            appVersionName = "1.0",
            timeoutSeconds = 10
        )
        assertTrue(httpOutcome is RemoteFetchOutcome.SecurityRejected)

        val localhostOutcome = apiClient.fetchConfig(
            url = "https://localhost/config.json",
            etag = null,
            appVersionCode = 1,
            appVersionName = "1.0",
            timeoutSeconds = 10
        )
        assertTrue(localhostOutcome is RemoteFetchOutcome.SecurityRejected)
    }

    @Test
    fun `api client fails gracefully without throwing when server is unreachable`() = runBlocking {
        val apiClient = RemoteConfigApiClient(OkHttpClient())
        val outcome = apiClient.fetchConfig(
            url = "https://nonexistent.example.invalid/remote-config.json",
            etag = null,
            appVersionCode = 1,
            appVersionName = "1.0",
            timeoutSeconds = 3
        )
        assertTrue(outcome is RemoteFetchOutcome.NetworkError)
    }

    @Test
    fun `store supports atomic save and rollback to previous valid config`() = runBlocking {
        val v1 = """{"schemaVersion":1,"configVersion":10,"theme":{"primaryColorHex":"#112233"}}"""
        val v2 = """{"schemaVersion":1,"configVersion":11,"theme":{"primaryColorHex":"#445566"}}"""

        store.saveValidatedConfigAtomically(v1, etag = "\"v10\"", attemptMs = 100L, successMs = 100L)
        var cached = store.readCachedConfigs()
        assertEquals(v1, cached.currentJson)
        assertFalse(cached.hasPreviousJson)

        store.saveValidatedConfigAtomically(v2, etag = "\"v11\"", attemptMs = 200L, successMs = 200L)
        cached = store.readCachedConfigs()
        assertEquals(v2, cached.currentJson)
        assertTrue(cached.hasPreviousJson)

        val rolledBack = store.rollbackToPreviousJson(appVersionCode = 1)
        assertNotNull(rolledBack)
        assertEquals(10L, rolledBack!!.second.resolvedPayload.configVersion)
        assertEquals("#112233", rolledBack.second.resolvedPayload.theme.primaryColorHex)

        store.clearCachedConfigs()
        val cleared = store.readCachedConfigs()
        assertNull(cleared.currentJson)
        assertFalse(cleared.hasPreviousJson)
    }

    @Test
    fun `manager keeps cached configuration when server url is invalid or unreachable`() = runBlocking {
        val v5 = """{"schemaVersion":1,"configVersion":5,"parameters":{"feedPageSize":16}}"""
        store.saveValidatedConfigAtomically(v5, etag = "\"v5\"", attemptMs = 50L, successMs = 50L)
        store.setServerConfig("https://nonexistent.example.invalid/config.json", "")

        val manager = RemoteConfigManager(
            context = context,
            baseHttpClient = OkHttpClient(),
            appVersionCode = 1,
            appVersionName = "1.0"
        )
        manager.initializeAndSyncOnLaunch()

        // Allow IO coroutine to settle
        var attempts = 0
        while (attempts < 40 && manager.snapshot.value.config.configVersion != 5L) {
            Thread.sleep(50)
            attempts++
        }

        val snap = manager.snapshot.value
        assertEquals(5L, snap.config.configVersion)
        assertEquals(16, snap.config.parameters.feedPageSize)
        assertEquals(RemoteConfigSource.DISK_CACHE, snap.source)
    }
}
