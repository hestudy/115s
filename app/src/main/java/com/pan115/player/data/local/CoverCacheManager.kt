package com.pan115.player.data.local

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Permanent local disk cache for video covers keyed by sha1/pickcode.
 * Even when 115's signed thumbnail URLs expire, cached covers load offline instantaneously.
 */
class CoverCacheManager(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val coverDir: File = File(context.filesDir, "video_covers").apply { mkdirs() }

    fun getCachedCoverFile(cacheKey: String): File? {
        val safeKey = sanitizeKey(cacheKey)
        if (safeKey.isBlank()) return null
        val file = File(coverDir, "$safeKey.jpg")
        return if (file.exists() && file.length() > 100L) file else null
    }

    suspend fun downloadAndCache(
        cacheKey: String,
        url: String,
        headers: Map<String, String> = emptyMap()
    ): File? = withContext(Dispatchers.IO) {
        val safeKey = sanitizeKey(cacheKey)
        if (safeKey.isBlank() || url.isBlank()) return@withContext null
        val target = File(coverDir, "$safeKey.jpg")
        if (target.exists() && target.length() > 100L) return@withContext target

        val reqBuilder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        try {
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bytes = resp.body?.bytes() ?: return@withContext null
                if (bytes.size < 100) return@withContext null
                val tmp = File(coverDir, "$safeKey.tmp")
                tmp.writeBytes(bytes)
                tmp.renameTo(target)
                target
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveBitmapCover(cacheKey: String, bitmap: Bitmap): File? = withContext(Dispatchers.IO) {
        val safeKey = sanitizeKey(cacheKey)
        if (safeKey.isBlank()) return@withContext null
        val target = File(coverDir, "$safeKey.jpg")
        val tmp = File(coverDir, "$safeKey.tmp")
        try {
            FileOutputStream(tmp).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            if (tmp.length() > 100L) {
                tmp.renameTo(target)
                target
            } else {
                tmp.delete()
                null
            }
        } catch (_: Exception) {
            tmp.delete()
            null
        }
    }

    fun getCacheStats(): Pair<Int, Long> {
        val files = coverDir.listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") }.orEmpty()
        val totalBytes = files.sumOf { it.length() }
        return files.size to totalBytes
    }

    fun clearCache() {
        coverDir.listFiles()?.forEach { it.delete() }
    }

    private fun sanitizeKey(key: String): String =
        key.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80)
}
