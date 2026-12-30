package com.pan115.player.data.remote

import com.pan115.player.core.network.ApiRateLimiter
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
                qrScanUrl = "$base/qr/scan",
                qrConfirmUrl = "$base/qr/confirm",
                qrLoginTemplate = "$base/qr/login/%s",
                statusCheckUrl = "$base/status",
                userInfoUrl = "$base/userinfo",
                fileListUrl = "$base/files",
                fileListNatsortUrl = "$base/natsort/files",
                fileSearchUrl = "$base/files/search",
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

    @Test
    fun listFiles_recursiveVideos_sendsShowDirZeroAndTypeFourAndPreservesNestedParentIds() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{
                    "state":true,
                    "count":250,
                    "offset":100,
                    "data":[
                        {"fid":"v101","cid":"sub_dir_1","n":"Nested.Movie.1.mkv","ico":"mkv","s":12000000000,"sha":"SHA101","pc":"pc101","iv":1,"play_long":5400,"vdi":5},
                        {"fid":"v102","cid":"sub_dir_2","n":"Nested.Movie.2.mp4","ico":"mp4","s":8000000000,"sha":"SHA102","pc":"pc102","iv":1,"play_long":4800,"vdi":3}
                    ]
                }"""
            )
        )

        val page = api.listFiles(
            cid = "root_folder",
            offset = 100,
            limit = 50,
            showDir = false,
            fileType = 4
        )

        val recorded = server.takeRequest()
        val reqUrl = recorded.requestUrl!!
        assertEquals("/files", reqUrl.encodedPath)
        assertEquals("root_folder", reqUrl.queryParameter("cid"))
        assertEquals("0", reqUrl.queryParameter("show_dir"))
        assertEquals("4", reqUrl.queryParameter("type"))
        assertEquals("100", reqUrl.queryParameter("offset"))
        assertEquals("50", reqUrl.queryParameter("limit"))
        assertEquals("0", reqUrl.queryParameter("snap"))

        assertEquals(2, page.items.size)
        assertTrue(page.hasMore)
        assertEquals(250, page.totalCount)
        assertEquals("sub_dir_1", page.items[0].parentId)
        assertEquals("sub_dir_2", page.items[1].parentId)
        assertTrue(page.items.all { it.isVideo && !it.isDirectory })
    }

    @Test
    fun searchFiles_sendsSearchParamsSupportsAlternateFieldsAndPagination() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{
                    "state":true,
                    "count":120,
                    "offset":20,
                    "data":[
                        {"fid":"f1","cid":"dir_a","n":"Dune.Part.One.4K.mkv","ico":"mkv","s":40000000000,"sha":"SHAD1","pc":"pcd1","iv":1,"play_long":9300,"vdi":5},
                        {"file_id":"f2","category_id":"dir_b","file_name":"Dune.Part.Two.4K.mkv","file_size":"52000000000","sha1":"SHAD2","pick_code":"pcd2","iv":1,"play_long":9960,"vdi":5}
                    ]
                }"""
            )
        )

        val page = api.searchFiles(
            cid = "42",
            query = "  Dune 4K  ",
            offset = 20,
            limit = 50,
            fileType = 4
        )

        val recorded = server.takeRequest()
        val reqUrl = recorded.requestUrl!!
        assertEquals("/files/search", reqUrl.encodedPath)
        assertEquals("42", reqUrl.queryParameter("cid"))
        assertEquals("Dune 4K", reqUrl.queryParameter("search_value"))
        assertEquals("20", reqUrl.queryParameter("offset"))
        assertEquals("50", reqUrl.queryParameter("limit"))
        assertEquals("4", reqUrl.queryParameter("type"))

        assertEquals(2, page.items.size)
        assertTrue(page.hasMore)
        assertEquals(120, page.totalCount)
        assertEquals("f2", page.items[1].id)
        assertEquals("dir_b", page.items[1].parentId)
        assertEquals("Dune.Part.Two.4K.mkv", page.items[1].name)
        assertEquals("pcd2", page.items[1].pickCode)
        assertEquals("SHAD2", page.items[1].sha1)
        assertEquals(52000000000L, page.items[1].sizeBytes)

        // Blank query returns empty without hitting server
        val blankPage = api.searchFiles(cid = "42", query = "   ")
        assertTrue(blankPage.items.isEmpty())
        assertFalse(blankPage.hasMore)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun searchFiles_detectsRiskControl911() = runTest {
        server.enqueue(MockResponse().setBody("""{"state":false,"errno":911,"error":"verify"}"""))
        try {
            api.searchFiles(cid = "0", query = "movie")
            fail("Expected RiskControlRequired")
        } catch (e: Pan115Exception.RiskControlRequired) {
            assertEquals(911, e.errorCode)
        }
    }

    @Test
    fun fetchCardPreviewStream_prefersLowestBitrateHlsWithoutHittingDownUrl() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                #EXTM3U
                #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,NAME="FHD"
                https://cdn.115.com/1080p.m3u8
                #EXT-X-STREAM-INF:BANDWIDTH=650000,RESOLUTION=854x480,NAME="SD"
                https://cdn.115.com/480p.m3u8
                """.trimIndent()
            )
        )

        val stream = api.fetchCardPreviewStream("pc_preview_1")
        assertNotNull(stream)
        assertTrue(stream!!.isHls)
        assertEquals("https://cdn.115.com/480p.m3u8", stream.url)
        assertEquals(480, stream.resolutionHeight)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun http403_mapsJson911ToRiskControlAndNonAuth403ToApiErrorWithoutFalseLogout() = runTest {
        // 403 carrying errno 911 must trigger RiskControlRequired, not AuthExpired
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody("""{"state":false,"errno":911,"error":"captcha"}""")
        )
        try {
            api.listFiles(cid = "0")
            fail("Expected RiskControlRequired")
        } catch (e: Pan115Exception.RiskControlRequired) {
            assertEquals(911, e.errorCode)
        }

        // Plain 403 rate-limit/forbidden must throw ApiError(403), NOT AuthExpired
        server.enqueue(MockResponse().setResponseCode(403).setBody("Forbidden"))
        try {
            api.listFiles(cid = "0")
            fail("Expected ApiError(403)")
        } catch (e: Pan115Exception.ApiError) {
            assertEquals(403, e.errorCode)
        }

        // HTTP 401 must throw AuthExpired
        server.enqueue(MockResponse().setResponseCode(401).setBody("Unauthorized"))
        try {
            api.listFiles(cid = "0")
            fail("Expected AuthExpired")
        } catch (_: Pan115Exception.AuthExpired) {
            // Expected
        }
    }

    @Test
    fun fetchFreshOriginalStream_corruptChromePayloadFallsBackToAndroidEndpoint() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path?.startsWith("/chrome/downurl") == true ->
                        // Malformed Base64/encrypted payload that previously crashed before fallback
                        MockResponse().setBody("""{"state":true,"data":"!!!not-valid-base64!!!"}""")
                    request.path?.startsWith("/android/downurl") == true ->
                        MockResponse().setBody("""{"state":false,"errno":50001,"error":"fallback reached"}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val paths = mutableListOf<String>()
        val originalDispatcher = server.dispatcher
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                paths += request.path.orEmpty()
                return originalDispatcher.dispatch(request)
            }
        }

        try {
            api.fetchFreshOriginalStream("pc_bad")
            fail("Expected ApiError after both endpoints failed")
        } catch (_: Pan115Exception.ApiError) {
            // Expected
        }
        assertTrue("Chrome endpoint must be attempted first", paths.any { it.startsWith("/chrome/downurl") })
        assertTrue("Android fallback must execute after malformed chrome payload", paths.any { it.startsWith("/android/downurl") })
    }

    @Test
    fun pollQrStatus_handlesExpiredCodeAndStateZeroWithoutStatus() = runTest {
        val session = com.pan115.player.data.model.QrCodeSession(
            uid = "u_exp",
            time = 1700000000L,
            sign = "sig",
            qrcodeContent = "https://115.com/scan/dg-u_exp"
        )
        server.enqueue(MockResponse().setBody("""{"state":0,"code":40199002,"message":"key invalid","data":{}}"""))
        val expired1 = api.pollQrStatus(session)
        assertTrue(expired1.isExpired)

        server.enqueue(MockResponse().setBody("""{"state":0,"code":0,"data":{}}"""))
        val expired2 = api.pollQrStatus(session)
        assertTrue(expired2.isExpired)
    }

    @Test
    fun validateWebViewCredential_rejectsUnauthenticatedNavResponseWithAuthExpired() = runTest {
        server.enqueue(
            MockResponse().setBody("""{"state":false,"data":[],"error":"请先登录,后操作！"}""")
        )
        try {
            api.validateWebViewCredential(credential)
            fail("Expected AuthExpired for unauthenticated nav response")
        } catch (_: Pan115Exception.AuthExpired) {
            // Expected
        }

        server.enqueue(
            MockResponse().setBody("""{"state":true,"data":{"user_id":"1001","user_name":"VIPUser","vip":1,"face":"https://img/a.jpg"}}""")
        )
        val profile = api.validateWebViewCredential(credential)
        assertEquals("VIPUser", profile.userName)
        assertTrue(profile.isVip)
    }

    @Test
    fun pollQrStatus_cancellingCoroutineAbortsInFlightLongPollImmediately() = runBlocking {
        val session = com.pan115.player.data.model.QrCodeSession(
            uid = "u_hang",
            time = 1700000000L,
            sign = "sig",
            qrcodeContent = "https://115.com/scan/dg-u_hang"
        )
        // Simulate a hung 115 long-poll connection that never responds before cancellation
        server.enqueue(
            MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE)
        )

        val job = launch(kotlinx.coroutines.Dispatchers.Default) {
            api.pollQrStatus(session)
        }
        // Wait until the server actually receives the HTTP request
        val recorded = server.takeRequest(3, java.util.concurrent.TimeUnit.SECONDS)
        assertNotNull("Expected pollQrStatus to open HTTP request", recorded)

        val startMs = System.currentTimeMillis()
        job.cancel()
        job.join()
        val elapsedMs = System.currentTimeMillis() - startMs
        assertTrue("Cancelling pollQrStatus must abort promptly (took ${elapsedMs}ms)", elapsedMs < 1000L)
    }

    @Test
    fun checkSessionValid_returnsFalseOnHtmlRedirectAndTrueOnJsonStateTrue() = runTest {
        server.enqueue(MockResponse().setBody("<!DOCTYPE html><html><body>login</body></html>"))
        assertFalse(api.checkSessionValid())

        server.enqueue(MockResponse().setBody("""{"state":true}"""))
        assertTrue(api.checkSessionValid())
    }

    @Test
    fun selfRenewCredential_runsTokenScanConfirmAndExchangesOnSameTerminalSlot() = runTest {
        val currentCred = Pan115Credential(
            uid = "1001_I1_1700000000",
            cid = "cid_old",
            seid = "seid_old",
            kid = "kid_old",
            userAgent = Pan115Constants.WEBVIEW_USER_AGENT,
            loginApp = LoginApp.TV.apiValue,
            userName = "OldName",
            isVip = true,
            avatarUrl = "https://img/old.jpg"
        )
        server.enqueue(
            MockResponse().setBody(
                """{"state":1,"data":{"uid":"renew_uid_1","time":1798600000,"sign":"sig_r","qrcode":"https://115.com/scan/dg-renew_uid_1"}}"""
            )
        )
        server.enqueue(MockResponse().setBody("""{"state":1,"data":{"status":true}}"""))
        server.enqueue(MockResponse().setBody("""{"state":true,"data":{"status":true}}"""))
        server.enqueue(
            MockResponse().setBody(
                """{
                    "state":1,
                    "data":{
                        "user_name":"",
                        "is_vip":0,
                        "cookie":{"UID":"1001_I1_1798600000","CID":"cid_new","SEID":"seid_new","KID":"kid_new"}
                    }
                }"""
            )
        )

        val renewed = api.selfRenewCredential(currentCred)
        assertEquals("1001_I1_1798600000", renewed.uid)
        assertEquals("cid_new", renewed.cid)
        assertEquals("seid_new", renewed.seid)
        assertEquals("kid_new", renewed.kid)
        assertEquals(LoginApp.TV.apiValue, renewed.loginApp)
        assertEquals(Pan115Constants.WEBVIEW_USER_AGENT, renewed.userAgent)
        assertEquals("OldName", renewed.userName)
        assertTrue(renewed.isVip)
        assertEquals("https://img/old.jpg", renewed.avatarUrl)

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        val req3 = server.takeRequest()
        val req4 = server.takeRequest()
        assertEquals("/qr/token", req1.requestUrl!!.encodedPath)
        assertEquals("/qr/scan", req2.requestUrl!!.encodedPath)
        assertEquals("renew_uid_1", req2.requestUrl!!.queryParameter("uid"))
        assertTrue(req2.getHeader("Cookie").orEmpty().contains("SEID=seid_old"))
        assertEquals("/qr/confirm", req3.requestUrl!!.encodedPath)
        assertEquals("renew_uid_1", req3.requestUrl!!.queryParameter("key"))
        assertEquals("0", req3.requestUrl!!.queryParameter("client"))
        assertEquals("/qr/login/tv", req4.requestUrl!!.encodedPath)
    }
}
