package com.pan115.player.data.update

import com.pan115.player.domain.AppVersionComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String? = null,
    val sha256AssetUrl: String? = null
)

sealed interface UpdateCheckResult {
    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String
    ) : UpdateCheckResult

    data class UpdateAvailable(
        val release: AppReleaseInfo
    ) : UpdateCheckResult
}

data class DownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val percent: Int
        get() = (fraction * 100f).toInt().coerceIn(0, 100)
}

class AppUpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

class AppUpdateService(
    private val okHttpClient: OkHttpClient,
    private val latestReleaseApiUrl: String = DEFAULT_LATEST_RELEASE_URL
) {

    companion object {
        const val DEFAULT_LATEST_RELEASE_URL = "https://api.github.com/repos/hestudy/115s/releases/latest"
        private const val UPDATE_USER_AGENT = "115s-Android-Updater/1.0"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(latestReleaseApiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", UPDATE_USER_AGENT)
            .get()
            .build()

        val response = try {
            okHttpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw AppUpdateException("检查更新失败：网络连接异常 (${e.message})", e)
        }

        val bodyText = response.use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 404) {
                throw AppUpdateException("暂无已发布的 Release 版本")
            }
            if (resp.code == 403) {
                throw AppUpdateException("GitHub API 请求频率受限，请稍后再试")
            }
            if (!resp.isSuccessful) {
                throw AppUpdateException("检查更新失败 (HTTP ${resp.code})")
            }
            body
        }

        val root = try {
            json.parseToJsonElement(bodyText).jsonObject
        } catch (e: Exception) {
            throw AppUpdateException("解析更新信息失败", e)
        }

        val tagName = root.str("tag_name")
        if (tagName.isBlank()) {
            throw AppUpdateException("发布信息缺少版本号")
        }
        val remoteVersion = AppVersionComparator.normalizeVersion(tagName)
        if (!AppVersionComparator.isRemoteNewer(currentVersion, remoteVersion)) {
            return@withContext UpdateCheckResult.UpToDate(
                currentVersion = AppVersionComparator.normalizeVersion(currentVersion),
                latestVersion = remoteVersion
            )
        }

        val assets = root["assets"] as? JsonArray ?: JsonArray(emptyList())
        val apkAsset = assets
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it.str("name").endsWith(".apk", ignoreCase = true) }
            ?: throw AppUpdateException("新版本 $tagName 尚未上传 Android APK 安装包")

        val shaAsset = assets
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it.str("name").endsWith(".sha256", ignoreCase = true) }

        val release = AppReleaseInfo(
            tagName = tagName,
            versionName = remoteVersion,
            title = root.str("name").ifBlank { "115s $tagName" },
            releaseNotes = root.str("body").trim().ifBlank { "包含体验优化与问题修复。" },
            htmlUrl = root.str("html_url"),
            publishedAt = root.str("published_at"),
            apkName = apkAsset.str("name"),
            apkDownloadUrl = apkAsset.str("browser_download_url"),
            apkSizeBytes = apkAsset.lng("size"),
            expectedSha256 = AppVersionComparator.extractSha256(apkAsset.str("digest")),
            sha256AssetUrl = shaAsset?.str("browser_download_url")?.takeIf { it.isNotBlank() }
        )

        if (release.apkDownloadUrl.isBlank()) {
            throw AppUpdateException("未找到 APK 下载链接")
        }

        UpdateCheckResult.UpdateAvailable(release)
    }

    /**
     * Streams the release APK to [targetDir], reports progress, and verifies SHA-256 integrity
     * (from GitHub asset digest or accompanying .sha256 file) before finalizing the file.
     */
    suspend fun downloadApk(
        release: AppReleaseInfo,
        targetDir: File,
        onProgress: (DownloadProgress) -> Unit,
        onVerifying: () -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()

        val safeName = release.apkName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "115s-${release.versionName}.apk" }
        val finalFile = File(targetDir, safeName)
        val tmpFile = File(targetDir, "$safeName.tmp")

        // Resolve expected SHA-256 upfront (or from sidecar .sha256 asset)
        val expectedSha256 = release.expectedSha256 ?: release.sha256AssetUrl?.let { fetchExpectedSha256(it) }

        // If already downloaded & matches SHA-256, reuse immediately without re-downloading!
        if (finalFile.exists() && finalFile.length() > 0L) {
            if (expectedSha256 != null) {
                onVerifying()
                if (computeFileSha256(finalFile).equals(expectedSha256, ignoreCase = true)) {
                    onProgress(DownloadProgress(finalFile.length(), finalFile.length()))
                    return@withContext finalFile
                }
            } else if (release.apkSizeBytes > 0L && finalFile.length() == release.apkSizeBytes) {
                onProgress(DownloadProgress(finalFile.length(), finalFile.length()))
                return@withContext finalFile
            }
            finalFile.delete()
        }

        // Remove stale APKs from older update attempts
        targetDir.listFiles()?.forEach { old ->
            if (old.name != tmpFile.name) old.delete()
        }

        val request = Request.Builder()
            .url(release.apkDownloadUrl)
            .header("User-Agent", UPDATE_USER_AGENT)
            .get()
            .build()

        val response = try {
            okHttpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw AppUpdateException("下载安装包失败：${e.message}", e)
        }

        try {
            response.use { resp ->
                if (!resp.isSuccessful) {
                    throw AppUpdateException("下载安装包失败 (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw AppUpdateException("安装包响应为空")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastReportMs = 0L

                onProgress(DownloadProgress(0L, totalBytes))

                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 80L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastReportMs = now
                                onProgress(DownloadProgress(downloaded, totalBytes))
                            }
                        }
                        output.flush()
                    }
                }

                onProgress(DownloadProgress(downloaded, maxOf(totalBytes, downloaded)))
                onVerifying()

                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (expectedSha256 != null && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    tmpFile.delete()
                    throw AppUpdateException("安装包完整性校验失败（SHA-256 不匹配），请重新下载")
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.copyTo(finalFile, overwrite = true)
                    tmpFile.delete()
                }
                finalFile
            }
        } catch (e: Throwable) {
            tmpFile.delete()
            if (e is AppUpdateException) throw e
            if (e is kotlinx.coroutines.CancellationException) throw e
            throw AppUpdateException("下载安装包中断：${e.message}", e)
        }
    }

    private fun fetchExpectedSha256(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", UPDATE_USER_AGENT)
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null
                else AppVersionComparator.extractSha256(resp.body?.string())
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.lng(key: String): Long =
        (this[key] as? JsonPrimitive)?.longOrNull ?: 0L
}
