package com.pan115.player.data.update

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class AppUpdateServiceTest {

    private lateinit var server: MockWebServer
    private lateinit var service: AppUpdateService
    private lateinit var tempDir: File

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        val base = server.url("/").toString().trimEnd('/')
        service = AppUpdateService(
            okHttpClient = OkHttpClient(),
            latestReleaseApiUrl = "$base/repos/hestudy/115s/releases/latest"
        )
        tempDir = Files.createTempDirectory("pan115_update_test").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    @Test
    fun checkForUpdate_returnsUpdateAvailableWhenRemoteIsNewer() = runTest {
        val base = server.url("/").toString().trimEnd('/')
        val fakeHash = "a".repeat(64)
        server.enqueue(
            MockResponse().setBody(
                """{
                    "tag_name": "v0.2.0",
                    "name": "115s v0.2.0",
                    "body": "## What's New\n- Liquid Glass UI\n- In-app updater",
                    "html_url": "https://github.com/hestudy/115s/releases/tag/v0.2.0",
                    "published_at": "2026-12-28T09:00:00Z",
                    "assets": [
                        {
                            "name": "115s-v0.2.0-android.apk",
                            "size": 20971520,
                            "digest": "sha256:$fakeHash",
                            "browser_download_url": "$base/download/115s-v0.2.0-android.apk"
                        },
                        {
                            "name": "115s-v0.2.0-android.apk.sha256",
                            "size": 90,
                            "browser_download_url": "$base/download/115s-v0.2.0-android.apk.sha256"
                        }
                    ]
                }"""
            )
        )

        val result = service.checkForUpdate("0.1.0")
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val release = (result as UpdateCheckResult.UpdateAvailable).release
        assertEquals("v0.2.0", release.tagName)
        assertEquals("0.2.0", release.versionName)
        assertEquals("115s-v0.2.0-android.apk", release.apkName)
        assertEquals(20971520L, release.apkSizeBytes)
        assertEquals(fakeHash, release.expectedSha256)
        assertTrue(release.releaseNotes.contains("Liquid Glass UI"))
    }

    @Test
    fun checkForUpdate_returnsUpToDateWhenSameOrOlder() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"tag_name":"v0.1.0","name":"115s v0.1.0","body":"","assets":[]}"""
            )
        )
        val same = service.checkForUpdate("0.1.0")
        assertTrue(same is UpdateCheckResult.UpToDate)
        assertEquals("0.1.0", (same as UpdateCheckResult.UpToDate).latestVersion)
    }

    @Test
    fun checkForUpdate_throwsDescriptiveErrorOn404And403() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        try {
            service.checkForUpdate("0.1.0")
            fail("Expected AppUpdateException on 404")
        } catch (e: AppUpdateException) {
            assertTrue(e.message!!.contains("暂无已发布"))
        }

        server.enqueue(MockResponse().setResponseCode(403))
        try {
            service.checkForUpdate("0.1.0")
            fail("Expected AppUpdateException on 403")
        } catch (e: AppUpdateException) {
            assertTrue(e.message!!.contains("受限"))
        }
    }

    @Test
    fun downloadApk_streamsProgressVerifiesSidecarSha256AndReusesCachedFile() = runTest {
        val apkBytes = ByteArray(128 * 1024) { (it * 31 + 7).toByte() }
        val expectedSha = sha256Hex(apkBytes)
        var apkDownloads = 0

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/download/app.apk" -> {
                        apkDownloads++
                        MockResponse().setBody(Buffer().write(apkBytes))
                    }
                    "/download/app.apk.sha256" -> MockResponse().setBody("$expectedSha  115s-v0.2.0-android.apk\n")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val base = server.url("/").toString().trimEnd('/')
        val release = AppReleaseInfo(
            tagName = "v0.2.0",
            versionName = "0.2.0",
            title = "115s v0.2.0",
            releaseNotes = "notes",
            htmlUrl = "https://github.com/hestudy/115s/releases/tag/v0.2.0",
            publishedAt = "",
            apkName = "115s-v0.2.0-android.apk",
            apkDownloadUrl = "$base/download/app.apk",
            apkSizeBytes = apkBytes.size.toLong(),
            expectedSha256 = null,
            sha256AssetUrl = "$base/download/app.apk.sha256"
        )

        val progressEvents = mutableListOf<DownloadProgress>()
        var verifyCalled = false
        val file = service.downloadApk(
            release = release,
            targetDir = tempDir,
            onProgress = { progressEvents += it },
            onVerifying = { verifyCalled = true }
        )

        assertTrue(file.exists())
        assertEquals(apkBytes.size.toLong(), file.length())
        assertTrue(verifyCalled)
        assertTrue(progressEvents.isNotEmpty())
        assertEquals(100, progressEvents.last().percent)
        assertEquals(1, apkDownloads)

        // Second call should verify existing file and reuse without hitting network for the APK
        val reused = service.downloadApk(
            release = release,
            targetDir = tempDir,
            onProgress = {}
        )
        assertEquals(file.absolutePath, reused.absolutePath)
        assertEquals(1, apkDownloads)
    }

    @Test
    fun downloadApk_rejectsSha256MismatchAndCleansTmpFile() = runTest {
        val apkBytes = "corrupted-apk-bytes".toByteArray()
        server.enqueue(MockResponse().setBody(Buffer().write(apkBytes)))

        val base = server.url("/").toString().trimEnd('/')
        val release = AppReleaseInfo(
            tagName = "v0.2.0",
            versionName = "0.2.0",
            title = "115s v0.2.0",
            releaseNotes = "notes",
            htmlUrl = "",
            publishedAt = "",
            apkName = "corrupt.apk",
            apkDownloadUrl = "$base/download/corrupt.apk",
            apkSizeBytes = apkBytes.size.toLong(),
            expectedSha256 = "0".repeat(64)
        )

        try {
            service.downloadApk(release = release, targetDir = tempDir, onProgress = {})
            fail("Expected SHA-256 mismatch error")
        } catch (e: AppUpdateException) {
            assertTrue(e.message!!.contains("SHA-256"))
        }

        assertFalse(File(tempDir, "corrupt.apk").exists())
        assertFalse(File(tempDir, "corrupt.apk.tmp").exists())
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
