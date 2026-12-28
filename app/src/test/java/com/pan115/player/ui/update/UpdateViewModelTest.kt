package com.pan115.player.ui.update

import com.pan115.player.data.update.AppUpdateService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var tempDir: File

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        server = MockWebServer()
        server.start()
        tempDir = Files.createTempDirectory("pan115_update_vm_test").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        server.shutdown()
        tempDir.deleteRecursively()
    }

    @Test
    fun silentCheckUpToDate_staysQuietAndManualCheckReportsLatest() = runTest {
        server.enqueue(MockResponse().setBody("""{"tag_name":"v0.1.0","name":"115s v0.1.0","body":"","assets":[]}"""))
        server.enqueue(MockResponse().setBody("""{"tag_name":"v0.1.0","name":"115s v0.1.0","body":"","assets":[]}"""))

        val service = AppUpdateService(OkHttpClient(), server.url("/latest").toString())
        val vm = UpdateViewModel(service, { tempDir }, currentVersion = "0.1.0")

        vm.autoCheckOnce()
        waitUntil { !vm.uiState.value.isChecking }
        assertNull(vm.uiState.value.statusSummary)
        assertEquals(UpdateDialogState.Hidden, vm.uiState.value.dialogState)

        vm.checkForUpdate(silent = false)
        waitUntil { !vm.uiState.value.isChecking && vm.uiState.value.statusSummary != null }
        assertTrue(vm.uiState.value.statusSummary!!.contains("已是最新版本"))
        assertEquals(UpdateDialogState.Hidden, vm.uiState.value.dialogState)
    }

    @Test
    fun availableUpdate_downloadsAndTransitionsToReadyToInstall() = runTest {
        val apkBytes = ByteArray(64 * 1024) { (it % 251).toByte() }
        val sha = MessageDigest.getInstance("SHA-256").digest(apkBytes).joinToString("") { "%02x".format(it) }
        val base = server.url("/").toString().trimEnd('/')

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/latest" -> MockResponse().setBody(
                    """{
                        "tag_name": "v0.3.0",
                        "name": "115s v0.3.0",
                        "body": "New features",
                        "html_url": "https://github.com/hestudy/115s/releases/tag/v0.3.0",
                        "assets": [{
                            "name": "115s-v0.3.0-android.apk",
                            "size": ${apkBytes.size},
                            "digest": "sha256:$sha",
                            "browser_download_url": "$base/apk"
                        }]
                    }"""
                )
                "/apk" -> MockResponse().setBody(Buffer().write(apkBytes))
                else -> MockResponse().setResponseCode(404)
            }
        }

        val service = AppUpdateService(OkHttpClient(), "$base/latest")
        val vm = UpdateViewModel(service, { tempDir }, currentVersion = "0.1.0")

        vm.checkForUpdate(silent = false)
        waitUntil { vm.uiState.value.dialogState is UpdateDialogState.Available }

        val release = (vm.uiState.value.dialogState as UpdateDialogState.Available).release
        vm.startDownload(release)
        waitUntil { vm.uiState.value.dialogState is UpdateDialogState.ReadyToInstall }

        val ready = vm.uiState.value.dialogState as UpdateDialogState.ReadyToInstall
        assertTrue(ready.apkFile.exists())
        assertEquals(apkBytes.size.toLong(), ready.apkFile.length())
    }

    private fun kotlinx.coroutines.test.TestScope.waitUntil(
        timeoutMs: Long = 3_000L,
        condition: () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            Thread.sleep(15)
        }
        advanceUntilIdle()
    }
}
