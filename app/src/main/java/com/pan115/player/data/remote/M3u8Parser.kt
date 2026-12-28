package com.pan115.player.data.remote

import com.pan115.player.data.model.VideoStreamSource
import java.net.URI

/**
 * Parses 115 HLS master playlists into quality-sorted VideoStreamSource entries.
 * Handles both master playlists (#EXT-X-STREAM-INF) and direct media playlists (#EXTINF).
 */
object M3u8Parser {

    private val RESOLUTION_REGEX = Regex("""RESOLUTION=(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
    private val BANDWIDTH_REGEX = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
    private val NAME_REGEX = Regex("""NAME="([^"]+)"""", RegexOption.IGNORE_CASE)

    fun parseMasterPlaylist(
        playlistUrl: String,
        content: String,
        headers: Map<String, String> = emptyMap()
    ): List<VideoStreamSource> {
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.none { it.startsWith("#EXTM3U") }) return emptyList()

        val variants = mutableListOf<VideoStreamSource>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val urlLine = lines.drop(i + 1).firstOrNull { !it.startsWith("#") }
                if (urlLine != null) {
                    val resolved = resolveUrl(playlistUrl, urlLine)
                    val resMatch = RESOLUTION_REGEX.find(line)
                    val height = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                    val bandwidth = BANDWIDTH_REGEX.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    val rawName = NAME_REGEX.find(line)?.groupValues?.getOrNull(1)
                    val label = formatQualityLabel(rawName, height, bandwidth)
                    variants += VideoStreamSource(
                        id = "hls_${height}_${bandwidth}_${variants.size}",
                        label = label,
                        resolutionHeight = height,
                        bandwidth = bandwidth,
                        url = resolved,
                        isHls = true,
                        isOriginal = false,
                        headers = headers
                    )
                }
            }
            i++
        }

        if (variants.isEmpty() && lines.any { it.startsWith("#EXTINF") }) {
            // Single-variant direct media playlist
            return listOf(
                VideoStreamSource(
                    id = "hls_default",
                    label = "在线流畅",
                    resolutionHeight = 720,
                    bandwidth = 0L,
                    url = playlistUrl,
                    isHls = true,
                    isOriginal = false,
                    headers = headers
                )
            )
        }

        return variants
            .distinctBy { it.url }
            .sortedWith(
                compareByDescending<VideoStreamSource> { it.resolutionHeight }
                    .thenByDescending { it.bandwidth }
            )
    }

    /**
     * Picks the lowest-bitrate HLS stream for fast, low-bandwidth real-time frame scrubbing.
     */
    fun selectPreviewStream(streams: List<VideoStreamSource>): VideoStreamSource? {
        val hlsStreams = streams.filter { it.isHls }
        if (hlsStreams.isNotEmpty()) {
            return hlsStreams.minWithOrNull(
                compareBy<VideoStreamSource> { if (it.resolutionHeight > 0) it.resolutionHeight else Int.MAX_VALUE }
                    .thenBy { if (it.bandwidth > 0L) it.bandwidth else Long.MAX_VALUE }
            )
        }
        return streams.firstOrNull()
    }

    private fun formatQualityLabel(rawName: String?, height: Int, bandwidth: Long): String {
        if (!rawName.isNullOrBlank()) {
            return when (rawName.uppercase()) {
                "BD" -> "蓝光 1080P"
                "UHD", "4K" -> "4K 超清"
                "FHD" -> "1080P"
                "HD" -> "720P"
                "SD" -> "标清"
                else -> if (height > 0) "${rawName} (${height}P)" else rawName
            }
        }
        return when {
            height >= 2000 -> "4K (${height}P)"
            height >= 1000 -> "1080P"
            height >= 700 -> "720P"
            height >= 450 -> "480P"
            height > 0 -> "${height}P"
            bandwidth >= 4_000_000 -> "超清"
            bandwidth >= 1_500_000 -> "高清"
            else -> "标清"
        }
    }

    internal fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        if (relativeOrAbsolute.startsWith("http://", ignoreCase = true) ||
            relativeOrAbsolute.startsWith("https://", ignoreCase = true)
        ) {
            return relativeOrAbsolute
        }
        return try {
            URI(baseUrl).resolve(relativeOrAbsolute).toString()
        } catch (_: Exception) {
            relativeOrAbsolute
        }
    }
}
