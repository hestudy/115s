package com.pan115.player.data.remote

import com.pan115.player.core.network.ApiRateLimiter
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class Pan115ApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var api: Pan115ApiClient
    private var credential = Pan115Credential(
        uid = "1001_A1_999",
        cid = "cid_abc",
        seid = "seid_xyz",
        kid = "kid_123",
        userAgent = Pan115Constants.DEFAULT_USER_AGENT
    )

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        val base = server.url("/").toString().trimEnd('/')
        api = Pan115ApiClient(
            okHttpClient = OkHttpClient(),
            credentialProvider = { credential },
            endpoints = Pan115Endpoints(
                qrTokenUrl = "$base/qr/token",
                qrStatusUrl = "$base/qr/status",
                qrLoginTemplate = "$base/qr/login/%s",
                statusCheckUrl = "$base/status",
                userInfoUrl = "$base/userinfo",
                fileListUrl = "$base/files",
                fileListNatsortUrl = "$base/natsort/files",
                videoInfoUrl = "$base/files/video",
                videoM3u8PrimaryTemplate = "$base/m3u8/%s.m3u8",
                videoM3u8FallbackTemplate = "$base/m3u8-fallback/%s.m3u8",
                chromeDownUrl = "$base/chrome/downurl",
                androidDownUrl = "$base/android/downurl"
            ),
            rateLimiter = ApiRateLimiter(minIntervalMs = 0L)
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun qrLoginFlow_startPollAndFinish() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"state":1,"data":{"uid":"qr_u1","time":1700000000,"sign":"sig123","qrcode":"https://115.com/scan/qr_u1"}}"""
            )
        )
        server.enqueue(
            MockResponse().setBody("""{"state":1,"data":{"status":1,"msg":"scanned"}}""")
        )
        server.enqueue(
            MockResponse().setBody("""{"state":1,"data":{"status":2,"msg":"allowed"}}""")
        )
        server.enqueue(
            MockResponse().setBody(
                """{
                    "state":1,
                    "data":{
                        "user_name":"TestVIP",
                        "is_vip":1,
                        "face":{"face_m":"https://img/face.jpg"},
                        "cookie":{"UID":"U1","CID":"C1","SEID":"S1","KID":"K1"}
                    }
                }"""
            )
        )

        val session = api.startQrLogin()
        assertEquals("qr_u1", session.uid)
        assertEquals("https://115.com/scan/qr_u1", session.qrcodeContent)

        val scanned = api.pollQrStatus(session)
        assertTrue(scanned.isScanned)

        val allowed = api.pollQrStatus(session)
        assertTrue(allowed.isAllowed)

        val cred = api.finishQrLogin(session, LoginApp.ALIPAY_MINI)
        assertTrue(cred.isValid())
        assertEquals("U1", cred.uid)
        assertEquals("TestVIP", cred.userName)
        assertTrue(cred.isVip)
        assertEquals("UID=U1; CID=C1; SEID=S1; KID=K1", cred.toCookieHeader())
    }

    @Test
    fun listFiles_parsesFoldersAndVideosAndFallsBackOn20130827() = runTest {
        // First response triggers natsort fallback error 20130827
        server.enqueue(
            MockResponse().setBody("""{"state":false,"errNo":20130827,"error":"use natsort"}""")
        )
        // Second response from natsort succeeds with mixed JSON string/int fields
        server.enqueue(
            MockResponse().setBody(
                """{
                    "state":true,
                    "count":2,
                    "offset":0,
                    "data":[
                        {"cid":"9001","pid":"0","n":"BT Downloads","t":"1700000100","tp":1700000000},
                        {"fid":"8001","cid":"0","n":"Big.Movie.4K.mkv","ico":"mkv","s":"16106127360","sha":"AABBCC","pc":"pick8001","iv":1,"play_long":7250.5,"vdi":5,"u":"https://thumb.115.com/1.jpg","t":"2026-12-01 20:30","tp":"1700000500"}
                    ]
                }"""
            )
        )

        val page = api.listFiles(cid = "0")
        assertEquals(2, page.items.size)
        assertFalse(page.hasMore)

        val dir = page.items[0]
        assertTrue(dir.isDirectory)
        assertEquals("9001", dir.id)

        val video = page.items[1]
        assertFalse(video.isDirectory)
        assertTrue(video.isVideo)
        assertEquals("pick8001", video.pickCode)
        assertEquals(16106127360L, video.sizeBytes)
        assertEquals(7250L, video.durationSeconds)
        assertEquals("4K", video.definitionBadge)
        assertEquals("https://thumb.115.com/1.jpg", video.thumbUrl)
    }

    @Test
    fun listFiles_detectsRiskControlAndAuthExpiry() = runTest {
        server.enqueue(MockResponse().setBody("""{"state":false,"errno":911,"error":"need verify"}"""))
        try {
            api.listFiles("0")
            fail("Expected RiskControlRequired")
        } catch (e: Pan115Exception.RiskControlRequired) {
            assertEquals(911, e.errorCode)
        }

        server.enqueue(MockResponse().setBody("""{"state":false,"errno":99,"error":"relogin"}"""))
        try {
            api.listFiles("0")
            fail("Expected AuthExpired")
        } catch (_: Pan115Exception.AuthExpired) {
            // expected
        }
    }

    @Test
    fun getVideoPlayInfo_combinesMetadataAndMultiBitrateM3u8WithPreviewStream() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/files/video") -> MockResponse().setBody(
                        """{
                            "state":true,
                            "file_name":"Private.BT.4K.mkv",
                            "play_long":5400,
                            "thumb_url":"https://thumb.115.com/v.jpg"
                        }"""
                    )
                    path.startsWith("/m3u8/pc123.m3u8") -> MockResponse().setBody(
                        """
                        #EXTM3U
                        #EXT-X-STREAM-INF:BANDWIDTH=600000,RESOLUTION=640x360,NAME="SD"
                        https://cdn.115.com/360p.m3u8
                        #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,NAME="BD"
                        https://cdn.115.com/1080p.m3u8
                        """.trimIndent()
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val info = api.getVideoPlayInfo(pickCode = "pc123")
        assertEquals("Private.BT.4K.mkv", info.title)
        assertEquals(5400L, info.durationSeconds)
        assertEquals("https://thumb.115.com/v.jpg", info.thumbUrl)
        assertEquals(2, info.streams.size)
        assertEquals(1080, info.streams[0].resolutionHeight)
        assertEquals(360, info.streams[1].resolutionHeight)
        // Preview stream must pick lowest-bitrate HLS stream for fast scrubbing
        assertNotNull(info.previewStream)
        assertEquals("https://cdn.115.com/360p.m3u8", info.previewStream!!.url)
        assertEquals(Pan115Constants.DEFAULT_USER_AGENT, info.streams[0].headers["User-Agent"])
    }
}
