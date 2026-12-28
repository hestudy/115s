package com.pan115.player.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3u8ParserTest {

    @Test
    fun parseMasterPlaylist_sortsDescendingAndSelectsLowestForPreview() {
        val playlist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360,NAME="SD"
            /hls/sd.m3u8?k=1
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,NAME="BD"
            https://cdn.115.com/hls/1080p.m3u8?k=2
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720,NAME="HD"
            https://cdn.115.com/hls/720p.m3u8?k=3
            #EXT-X-STREAM-INF:BANDWIDTH=12000000,RESOLUTION=3840x2160,NAME="4K"
            https://cdn.115.com/hls/4k.m3u8?k=4
        """.trimIndent()

        val streams = M3u8Parser.parseMasterPlaylist(
            playlistUrl = "https://115.com/api/video/m3u8/abc123.m3u8",
            content = playlist,
            headers = mapOf("User-Agent" to "Mozilla/5.0 115Browser/27.0.5.7")
        )

        assertEquals(4, streams.size)
        assertEquals(2160, streams[0].resolutionHeight)
        assertEquals(1080, streams[1].resolutionHeight)
        assertEquals(720, streams[2].resolutionHeight)
        assertEquals(360, streams[3].resolutionHeight)
        assertEquals("https://115.com/hls/sd.m3u8?k=1", streams[3].url)
        assertTrue(streams.all { it.isHls && !it.isOriginal })

        val preview = M3u8Parser.selectPreviewStream(streams)
        assertNotNull(preview)
        assertEquals(360, preview!!.resolutionHeight)
        assertEquals("https://115.com/hls/sd.m3u8?k=1", preview.url)
    }

    @Test
    fun parseDirectMediaPlaylist_returnsSingleStream() {
        val mediaPlaylist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:10
            #EXTINF:10.0,
            seg_0001.ts
        """.trimIndent()

        val streams = M3u8Parser.parseMasterPlaylist(
            playlistUrl = "https://115.com/api/video/m3u8/single.m3u8",
            content = mediaPlaylist
        )

        assertEquals(1, streams.size)
        assertEquals("https://115.com/api/video/m3u8/single.m3u8", streams[0].url)
        assertEquals(streams[0], M3u8Parser.selectPreviewStream(streams))
    }
}
