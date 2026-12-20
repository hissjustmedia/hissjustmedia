package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.account.AccountAuthRequiredException
import com.example.account.AccountTransientNetworkException
import com.example.account.HttpResponseData
import com.example.account.YouTubeAccountInnertubeClient
import com.example.account.YouTubeAccountParsers
import com.example.account.YouTubeAccountRepository
import com.example.account.YouTubeAccountSyncWorker
import com.example.account.YouTubeHttpTransport
import com.example.account.YouTubeWebSessionProvider
import com.example.account.WebCookieSource
import com.example.auth.AuthMode
import com.example.auth.AuthRepository
import com.example.auth.AuthUserProfile
import com.example.data.api.YouTubeDataApiRepository
import com.example.data.api.YoutubeService
import com.example.data.api.YoutubeServiceException
import com.example.data.extractor.CommentsInnertubeHelper
import com.example.data.extractor.NewPipeRepository
import com.example.data.local.PendingAccountActionEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.YouTubeGoDatabase
import com.example.data.model.AzFormatters
import com.example.data.model.CommentModel
import com.example.data.model.VideoItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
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
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YouTubeAccountFeaturesTest {

    private lateinit var context: Context
    private lateinit var db: YouTubeGoDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var cookieSource: FakeWebCookieSource
    private lateinit var transport: RecordingYouTubeTransport
    private lateinit var sessionProvider: YouTubeWebSessionProvider
    private lateinit var innertubeClient: YouTubeAccountInnertubeClient
    private lateinit var accountRepo: YouTubeAccountRepository

    private val testVideo = VideoItem(
        id = "dQw4w9WgXcQ",
        url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        title = "Test Video Title",
        channelName = "Test Kanal",
        channelUrl = "https://www.youtube.com/@testkanal",
        channelAvatarUrl = "https://yt3.ggpht.com/avatar.jpg",
        thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        viewCount = 1200L,
        viewCountText = "1.2K baxış",
        uploadDateText = "1 gün əvvəl",
        durationSeconds = 180L,
        durationText = "3:00"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, YouTubeGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val ytCfgInterceptor = Interceptor { chain ->
            val html = """
                <html><script>ytcfg.set({"INNERTUBE_API_KEY":"AIzaTestApiKey123","INNERTUBE_CLIENT_VERSION":"2.20260401.01.00","VISITOR_DATA":"CgtVisitor123","DELEGATED_SESSION_ID":"10987654321","SESSION_INDEX":"0"});</script></html>
            """.trimIndent()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(html.toResponseBody("text/html; charset=utf-8".toMediaType()))
                .build()
        }
        val okHttp = OkHttpClient.Builder().addInterceptor(ytCfgInterceptor).build()
        authRepo = AuthRepository(context, okHttp)
        cookieSource = FakeWebCookieSource()
        transport = RecordingYouTubeTransport()
        sessionProvider = YouTubeWebSessionProvider(okHttp, cookieSource)
        innertubeClient = YouTubeAccountInnertubeClient(sessionProvider, transport)
        accountRepo = YouTubeAccountRepository(
            appContext = context,
            database = db,
            authRepository = authRepo,
            sessionProvider = sessionProvider,
            innertubeClient = innertubeClient
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun signInTestAccount(
        userId: String = "sub_1",
        email: String = "istifadeci@gmail.com",
        displayName: String = "Orxan Əliyev"
    ) {
        cookieSource.youtubeCookies = "SID=sid_$userId; SAPISID=test_sapisid_secret; __Secure-3PAPISID=sec_sapisid; PREF=hl=az"
        cookieSource.mobileYoutubeCookies = cookieSource.youtubeCookies
        cookieSource.googleCookies = "SID=sid_$userId; HSID=hsid_val"
        authRepo.persistVerifiedGoogleProfile(
            AuthUserProfile(
                userId = userId,
                email = email,
                displayName = displayName,
                givenName = displayName.substringBefore(" "),
                photoUrl = "https://yt3.ggpht.com/profile_avatar.jpg",
                channelHandle = "@${userId.lowercase()}",
                authMethod = AuthUserProfile.AUTH_METHOD_GOOGLE_WEB
            )
        )
        authRepo.sessionState.first { it.mode == AuthMode.GOOGLE && it.profile?.userId == userId }
    }

    // ---------------------------------------------------------------------------------------------
    // 1. PARSER TESTS (HTTP Errors, m.youtube.com/feed/subscriptions, Playlists, Comments Tokens)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `parsers map unauthenticated 401 403 and json body errors to AccountAuthRequiredException`() {
        assertTrue(YouTubeAccountParsers.mapHttpErrorOrBodyError(401, "") is AccountAuthRequiredException)
        assertTrue(YouTubeAccountParsers.mapHttpErrorOrBodyError(403, "") is AccountAuthRequiredException)
        val bodyErr = YouTubeAccountParsers.mapHttpErrorOrBodyError(
            200,
            """{"error":{"code":401,"message":"Request is missing required authentication credential.","status":"UNAUTHENTICATED"}}"""
        )
        assertTrue(bodyErr is AccountAuthRequiredException)
        assertNull(YouTubeAccountParsers.mapHttpErrorOrBodyError(200, """{"responseContext":{}}"""))
    }

    @Test
    fun `parsers extract channels from m youtube com feed subscriptions html and browse continuations`() {
        val html = """
            <html><script>
            var ytInitialData = {"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[{"channelListSubMenuRenderer":{"contents":[{"channelListSubMenuAvatarRenderer":{"title":{"simpleText":"AzərTech"},"navigationEndpoint":{"browseEndpoint":{"browseId":"UC1111111111111111111111","canonicalBaseUrl":"/@azertech"}},"thumbnail":{"thumbnails":[{"url":"//yt3.ggpht.com/azertech.jpg"}]}}}]}}]}}]}}}}]}}};
            </script></html>
        """.trimIndent()

        val (htmlChannels, _) = YouTubeAccountParsers.parseSubscriptionsFromHtml(html)
        assertEquals(1, htmlChannels.size)
        assertEquals("UC1111111111111111111111", htmlChannels[0].channelId)
        assertEquals("AzərTech", htmlChannels[0].channelName)
        assertEquals("https://www.youtube.com/channel/UC1111111111111111111111", htmlChannels[0].channelUrl)
        assertEquals("https://yt3.ggpht.com/azertech.jpg", htmlChannels[0].avatarUrl)

        val browseJson = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "itemSectionRenderer": {
                              "contents": [{
                                "channelRenderer": {
                                  "channelId": "UC2222222222222222222222",
                                  "title": {"simpleText": "Bakı Musiqi"},
                                  "thumbnail": {"thumbnails": [{"url": "https://yt3.ggpht.com/baki.jpg"}]}
                                }
                              }, {
                                "continuationItemRenderer": {
                                  "continuationEndpoint": {
                                    "continuationCommand": { "token": "CONT_SUBS_PAGE_2" }
                                  }
                                }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()
        val (browseChannels, nextToken) = YouTubeAccountParsers.parseSubscriptionsFromBrowseResponse(browseJson)
        assertEquals(1, browseChannels.size)
        assertEquals("UC2222222222222222222222", browseChannels[0].channelId)
        assertEquals("Bakı Musiqi", browseChannels[0].channelName)
        assertEquals("CONT_SUBS_PAGE_2", nextToken)
    }

    @Test
    fun `parsers extract add to playlist options including Watch Later Sonra bax and setVideoId`() {
        val addToPlaylistJson = """
            {
              "contents": [{
                "addToPlaylistRenderer": {
                  "playlists": [
                    {
                      "playlistAddToOptionRenderer": {
                        "playlistId": "PL_CUSTOM_1",
                        "title": {"simpleText": "Sevimlilər"},
                        "containsSelectedVideos": "NONE"
                      }
                    },
                    {
                      "playlistAddToOptionRenderer": {
                        "playlistId": "WL",
                        "title": {"simpleText": "Watch later"},
                        "containsSelectedVideos": "ALL"
                      }
                    }
                  ]
                }
              }]
            }
        """.trimIndent()

        val entries = YouTubeAccountParsers.parseAddToPlaylistResponse(addToPlaylistJson)
        assertEquals(2, entries.size)
        assertTrue(entries[0].isWatchLater)
        assertEquals("WL", entries[0].playlistId)
        assertEquals("Sonra bax", entries[0].title)
        assertTrue(entries[0].containsVideo)
        assertEquals("PL_CUSTOM_1", entries[1].playlistId)
        assertFalse(entries[1].containsVideo)

        val playlistBrowseJson = """
            {
              "contents": {
                "playlistVideoListRenderer": {
                  "contents": [
                    {
                      "playlistVideoRenderer": {
                        "videoId": "dQw4w9WgXcQ",
                        "setVideoId": "SET_VID_789"
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val (foundSetId, _) = YouTubeAccountParsers.findSetVideoIdInPlaylistBrowse(playlistBrowseJson, "dQw4w9WgXcQ")
        assertEquals("SET_VID_789", foundSetId)
    }

    @Test
    fun `parsers extract own comment tokens reply tokens and delete action params from continuation`() {
        val authenticatedContinuationJson = """
            {
              "onResponseReceivedEndpoints": [
                {
                  "reloadContinuationItemsCommand": {
                    "continuationItems": [
                      {
                        "commentsHeaderRenderer": {
                          "createRenderer": {
                            "commentSimpleboxRenderer": {
                              "submitButton": {
                                "buttonRenderer": {
                                  "serviceEndpoint": {
                                    "createCommentEndpoint": {
                                      "createCommentParams": "CREATE_COMMENT_TOKEN_ABC"
                                    }
                                  }
                                }
                              }
                            }
                          }
                        }
                      },
                      {
                        "commentThreadRenderer": {
                          "commentViewModel": {
                            "commentViewModel": {
                              "commentKey": "COMMENT_KEY_1",
                              "commentId": "UgxOwnComment123",
                              "toolbarStateKey": "TOOLBAR_KEY_1",
                              "commentSurfaceKey": "SURFACE_KEY_1"
                            }
                          }
                        }
                      }
                    ]
                  }
                }
              ],
              "frameworkUpdates": {
                "entityBatchUpdate": {
                  "mutations": [
                    {
                      "entityKey": "COMMENT_KEY_1",
                      "payload": {
                        "commentEntityPayload": {
                          "properties": {
                            "commentId": "UgxOwnComment123",
                            "content": {"content": "Çox gözəl video!"},
                            "publishedTime": "1 dəqiqə əvvəl"
                          },
                          "author": {
                            "displayName": "Orxan Əliyev",
                            "avatarThumbnailUrl": "https://yt3.ggpht.com/me.jpg"
                          },
                          "toolbar": {
                            "replyButtonA11y": "Cavab yaz"
                          }
                        }
                      }
                    },
                    {
                      "entityKey": "TOOLBAR_KEY_1",
                      "payload": {
                        "engagementToolbarStateEntityPayload": {
                          "likeState": "TOOLBAR_LIKE_STATE_INDIFFERENT"
                        }
                      }
                    },
                    {
                      "entityKey": "SURFACE_KEY_1",
                      "payload": {
                        "engagementToolbarSurfaceEntityPayload": {
                          "commentId": "UgxOwnComment123",
                          "prepareCommentReplyEndpoint": {
                            "createReplyParams": "REPLY_TOKEN_XYZ"
                          },
                          "menuCommand": {
                            "menuRenderer": {
                              "items": [
                                {
                                  "menuServiceItemRenderer": {
                                    "text": {"runs": [{"text": "Delete"}]},
                                    "icon": {"iconType": "DELETE"},
                                    "serviceEndpoint": {
                                      "performCommentActionEndpoint": {
                                        "action": "DELETE_ACTION_PARAM_999"
                                      }
                                    }
                                  }
                                }
                              ]
                            }
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val parsed = CommentsInnertubeHelper.parseContinuationResponse(
            rawJson = authenticatedContinuationJson,
            client = CommentsInnertubeHelper.ClientType.WEB
        )
        assertEquals("CREATE_COMMENT_TOKEN_ABC", parsed.createCommentParams)
        assertEquals(1, parsed.comments.size)
        val c = parsed.comments[0]
        assertEquals("UgxOwnComment123", c.id)
        assertEquals("Çox gözəl video!", c.text)
        assertTrue(c.isOwnComment)
    }

    // ---------------------------------------------------------------------------------------------
    // 2. UNAUTHENTICATED / NO-MOCK SAFETY TESTS
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `unauthenticated user actions fail cleanly with AccountAuthRequiredException and never fake Room state`() = runBlocking {
        // Guest mode without Google session
        authRepo.enterGuestMode()
        authRepo.sessionState.first { it.mode == AuthMode.GUEST }

        val likeRes = accountRepo.toggleVideoLike(testVideo, shouldLike = true)
        assertTrue(likeRes.isFailure)
        assertTrue(likeRes.exceptionOrNull() is AccountAuthRequiredException)
        assertFalse(db.likedVideosDao().getByIdSync(testVideo.id) != null)

        val subRes = accountRepo.toggleChannelSubscription(
            channelUrlOrId = "UC1111111111111111111111",
            channelName = "Test",
            avatarUrl = "",
            shouldSubscribe = true
        )
        assertTrue(subRes.isFailure)
        assertTrue(subRes.exceptionOrNull() is AccountAuthRequiredException)
        assertTrue(db.subscriptionDao().getAllSync().isEmpty())

        val plCreateRes = accountRepo.createPlaylist("Mənim Pleylistim")
        assertTrue(plCreateRes.isFailure)
        assertTrue(plCreateRes.exceptionOrNull() is AccountAuthRequiredException)

        val commentRes = accountRepo.createComment(testVideo.id, "Salam", "PARAMS")
        assertTrue(commentRes.isFailure)
        assertTrue(commentRes.exceptionOrNull() is AccountAuthRequiredException)

        // Ensure zero InnerTube API requests were fired when unauthenticated
        assertTrue(transport.recordedRequests.isEmpty())
    }

    // ---------------------------------------------------------------------------------------------
    // 3. AUTHENTICATED REAL ACCOUNT FLOWS + ROLLBACK + WORKMANAGER SYNC TESTS
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `like and unlike send real Innertube requests and roll back Room state on server error`() = runBlocking {
        signInTestAccount()

        transport.postResponder = { url, _ ->
            when {
                url.contains("like/like") -> HttpResponseData(200, """{"responseContext":{}}""")
                url.contains("like/removelike") -> HttpResponseData(200, """{"responseContext":{}}""")
                else -> HttpResponseData(200, "{}")
            }
        }

        val aid = authRepo.currentAccountId()
        val likeRes = accountRepo.toggleVideoLike(testVideo, shouldLike = true)
        assertTrue(likeRes.isSuccess)
        assertTrue(db.likedVideosDao().getByIdSync(testVideo.id, aid) != null)
        val likeCall = transport.recordedRequests.last { it.url.contains("like/like") }
        assertTrue(likeCall.headers["Authorization"].orEmpty().startsWith("SAPISIDHASH "))
        assertTrue(likeCall.body.contains(testVideo.id))

        val unlikeRes = accountRepo.toggleVideoLike(testVideo, shouldLike = false)
        assertTrue(unlikeRes.isSuccess)
        assertFalse(db.likedVideosDao().getByIdSync(testVideo.id, aid) != null)
        assertTrue(transport.recordedRequests.any { it.url.contains("like/removelike") })

        // Server rejects like with HTTP 500 -> optimistic state must roll back!
        transport.postResponder = { _, _ -> HttpResponseData(500, """{"error":{"code":500,"message":"Internal error"}}""") }
        val failedLike = accountRepo.toggleVideoLike(testVideo, shouldLike = true)
        assertTrue(failedLike.isFailure)
        assertFalse(db.likedVideosDao().getByIdSync(testVideo.id, aid) != null)
    }

    @Test
    fun `subscribe resolves handle to UC channel id subscribes unsubscribes and refreshes paginated subscriptions`() = runBlocking {
        signInTestAccount()

        transport.getResponder = { url, _ ->
            if (url.startsWith(YouTubeAccountInnertubeClient.MWEB_SUBSCRIPTIONS_URL)) {
                val html = """
                    <html><script>var ytInitialData = {"contents":{"channelListSubMenuAvatarRenderer":{"title":{"simpleText":"Kanal Bir"},"navigationEndpoint":{"browseEndpoint":{"browseId":"UCaaaaaaaaaaaaaaaaaaaaaa"}},"thumbnail":{"thumbnails":[{"url":"https://yt3.ggpht.com/ch1.jpg"}]}}}};</script></html>
                """.trimIndent()
                HttpResponseData(200, html)
            } else {
                HttpResponseData(404, "")
            }
        }
        transport.postResponder = { url, body ->
            when {
                url.contains("navigation/resolve_url") -> HttpResponseData(
                    200,
                    """{"endpoint":{"browseEndpoint":{"browseId":"UCbbbbbbbbbbbbbbbbbbbbbb"}}}"""
                )
                url.contains("subscription/subscribe") -> HttpResponseData(200, """{"responseContext":{}}""")
                url.contains("subscription/unsubscribe") -> HttpResponseData(200, """{"responseContext":{}}""")
                url.contains("youtubei/v1/browse") -> {
                    val reqObj = Json.parseToJsonElement(body) as JsonObject
                    val cont = reqObj["continuation"]?.jsonPrimitive?.content
                    if (cont == null) {
                        HttpResponseData(
                            200,
                            """{"contents":{"channelRenderer":{"channelId":"UCbbbbbbbbbbbbbbbbbbbbbb","title":{"simpleText":"Kanal İki"},"thumbnail":{"thumbnails":[{"url":"https://yt3.ggpht.com/ch2.jpg"}]}},"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"PAGE_2"}}}}}"""
                        )
                    } else {
                        HttpResponseData(
                            200,
                            """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[{"channelRenderer":{"channelId":"UCcccccccccccccccccccccc","title":{"simpleText":"Kanal Üç"},"thumbnail":{"thumbnails":[{"url":"https://yt3.ggpht.com/ch3.jpg"}]}}}]}}]}"""
                        )
                    }
                }
                else -> HttpResponseData(200, "{}")
            }
        }

        // Subscribe using @handle -> resolves to UC... via navigation/resolve_url
        val aid = authRepo.currentAccountId()
        val subRes = accountRepo.toggleChannelSubscription(
            channelUrlOrId = "https://www.youtube.com/@kanaliki",
            channelName = "Kanal İki",
            avatarUrl = "https://yt3.ggpht.com/ch2.jpg",
            shouldSubscribe = true
        )
        assertTrue(subRes.isSuccess)
        val subsAfterAdd = db.subscriptionDao().getAllSync(aid)
        assertEquals(1, subsAfterAdd.size)
        assertEquals("UCbbbbbbbbbbbbbbbbbbbbbb", subsAfterAdd[0].channelId)
        val subReq = transport.recordedRequests.last { it.url.contains("subscription/subscribe") }
        assertTrue(subReq.body.contains("UCbbbbbbbbbbbbbbbbbbbbbb"))

        // Refresh full subscriptions feed (m.youtube.com/feed/subscriptions + FEchannels + continuation PAGE_2)
        val refreshRes = accountRepo.refreshSubscriptions(force = true)
        assertTrue(refreshRes.isSuccess)
        val allCached = db.subscriptionDao().getAllSync(aid)
        assertEquals(3, allCached.size)
        assertTrue(allCached.any { it.channelId == "UCaaaaaaaaaaaaaaaaaaaaaa" && it.channelName == "Kanal Bir" })
        assertTrue(allCached.any { it.channelId == "UCbbbbbbbbbbbbbbbbbbbbbb" && it.channelName == "Kanal İki" })
        assertTrue(allCached.any { it.channelId == "UCcccccccccccccccccccccc" && it.channelName == "Kanal Üç" })

        // Unsubscribe
        val unsubRes = accountRepo.toggleChannelSubscription(
            channelUrlOrId = "UCbbbbbbbbbbbbbbbbbbbbbb",
            channelName = "Kanal İki",
            avatarUrl = "",
            shouldSubscribe = false
        )
        assertTrue(unsubRes.isSuccess)
        assertFalse(db.subscriptionDao().getAllSync(aid).any { it.channelId == "UCbbbbbbbbbbbbbbbbbbbbbb" })
        assertTrue(transport.recordedRequests.any { it.url.contains("subscription/unsubscribe") })
    }

    @Test
    fun `playlists sync includes Watch Later creates playlists adds and removes videos with setVideoId`() = runBlocking {
        signInTestAccount()

        transport.postResponder = { url, body ->
            when {
                url.contains("playlist/get_add_to_playlist") -> HttpResponseData(
                    200,
                    """
                    {
                      "contents": [{
                        "addToPlaylistRenderer": {
                          "playlists": [
                            {"playlistAddToOptionRenderer": {"playlistId": "WL", "title": {"simpleText": "Watch later"}, "containsSelectedVideos": "NONE"}},
                            {"playlistAddToOptionRenderer": {"playlistId": "PL_EXIST_1", "title": {"simpleText": "Mənim Siyahım"}, "containsSelectedVideos": "ALL"}}
                          ]
                        }
                      }]
                    }
                    """.trimIndent()
                )
                url.contains("playlist/create") -> HttpResponseData(
                    200,
                    """{"playlistId":"PL_NEW_999"}"""
                )
                url.contains("browse/edit_playlist") -> {
                    if (body.contains("ACTION_ADD_VIDEO")) {
                        HttpResponseData(
                            200,
                            """{"status":"STATUS_SUCCEEDED","playlistEditResults":[{"playlistEditVideoAddedResultData":{"videoId":"${testVideo.id}","setVideoId":"SET_VID_ABC"}}]}"""
                        )
                    } else {
                        HttpResponseData(200, """{"status":"STATUS_SUCCEEDED"}""")
                    }
                }
                else -> HttpResponseData(200, "{}")
            }
        }

        val aid = authRepo.currentAccountId()
        val synced = accountRepo.syncPlaylistsForVideo(testVideo).getOrThrow()
        assertEquals(2, synced.size)
        val wlEntity = db.playlistDao().getByRemoteId("WL", aid)
        assertNotNull(wlEntity)
        assertTrue(wlEntity!!.isWatchLater)
        assertEquals("Sonra bax", wlEntity.name)

        // Existing playlist PL_EXIST_1 should have testVideo marked saved
        val memberIdsBefore = db.playlistDao().observePlaylistIdsForVideo(testVideo.id, aid).first()
        assertEquals(1, memberIdsBefore.size)

        // Add to Watch Later
        val addWlRes = accountRepo.toggleVideoInPlaylist(wlEntity, testVideo, shouldAdd = true)
        assertTrue(addWlRes.isSuccess)
        val wlVideoEntry = db.playlistDao().getPlaylistVideo(wlEntity.id, testVideo.id)
        assertNotNull(wlVideoEntry)
        assertEquals("SET_VID_ABC", wlVideoEntry?.setVideoId)

        // Remove from Watch Later -> sends ACTION_REMOVE_VIDEO with SET_VID_ABC
        val remWlRes = accountRepo.toggleVideoInPlaylist(wlEntity, testVideo, shouldAdd = false)
        assertTrue(remWlRes.isSuccess)
        assertNull(db.playlistDao().getPlaylistVideo(wlEntity.id, testVideo.id))
        val remBody = transport.recordedRequests.last { it.url.contains("browse/edit_playlist") }.body
        assertTrue(remBody.contains("ACTION_REMOVE_VIDEO"))
        assertTrue(remBody.contains("SET_VID_ABC"))

        // Create a brand new playlist with initial video
        val createdPl = accountRepo.createPlaylist("Yeni Siyahı", initialVideo = testVideo).getOrThrow()
        assertEquals("PL_NEW_999", createdPl.remotePlaylistId)
        assertNotNull(db.playlistDao().getPlaylistVideo(createdPl.id, testVideo.id))
    }

    @Test
    fun `comments create reply and delete send real endpoints and guard non-own deletes`() = runBlocking {
        signInTestAccount()

        transport.postResponder = { url, _ ->
            when {
                url.contains("comment/create_comment_reply") -> HttpResponseData(
                    200,
                    """
                    {
                      "frameworkUpdates": {
                        "entityBatchUpdate": {
                          "mutations": [{
                            "payload": {
                              "commentEntityPayload": {
                                "properties": {"commentId": "ReplyId_456", "content": {"content": "Dəqiq cavab!"}, "publishedTime": "0 seconds ago"},
                                "author": {"displayName": "Orxan Əliyev"}
                              }
                            }
                          }]
                        }
                      },
                      "actions": [{
                        "performCommentActionEndpoint": {"action": "DEL_REPLY_456"}
                      }]
                    }
                    """.trimIndent()
                )
                url.contains("comment/create_comment") -> HttpResponseData(
                    200,
                    """
                    {
                      "actions": [{
                        "createCommentAction": {
                          "contents": {
                            "commentThreadRenderer": {
                              "comment": {
                                "commentRenderer": {
                                  "commentId": "CommentId_123",
                                  "contentText": {"runs": [{"text": "Əla paylaşımdır"}]},
                                  "authorText": {"simpleText": "Orxan Əliyev"},
                                  "actionButtons": {
                                    "commentActionButtonsRenderer": {
                                      "replyButton": {
                                        "buttonRenderer": {
                                          "serviceEndpoint": {
                                            "createCommentReplyEndpoint": {"createReplyParams": "REPLY_PARAM_123"}
                                          }
                                        }
                                      }
                                    }
                                  }
                                }
                              }
                            }
                          }
                        }
                      }, {
                        "menuServiceItemRenderer": {
                          "text": {"simpleText": "Sil"},
                          "serviceEndpoint": {
                            "performCommentActionEndpoint": {"action": "DEL_COMMENT_123"}
                          }
                        }
                      }]
                    }
                    """.trimIndent()
                )
                url.contains("comment/perform_comment_action") -> HttpResponseData(200, """{"responseContext":{}}""")
                else -> HttpResponseData(200, "{}")
            }
        }

        val created = accountRepo.createComment(
            videoId = testVideo.id,
            text = "Əla paylaşımdır",
            createCommentParams = "CREATE_PARAM_XYZ"
        ).getOrThrow()
        assertEquals("CommentId_123", created.id)
        assertEquals("Əla paylaşımdır", created.text)
        assertTrue(created.isOwnComment)

        val reply = accountRepo.replyToComment(created, "Dəqiq cavab!").getOrThrow()
        assertEquals("ReplyId_456", reply.id)
        assertTrue(reply.isOwnComment)

        // Delete own comment
        val delOwn = accountRepo.deleteComment(created)
        assertTrue(delOwn.isSuccess)
        val delReq = transport.recordedRequests.last { it.url.contains("comment/perform_comment_action") }
        assertTrue(delReq.body.contains("DEL_COMMENT_123"))

        // Reject deleting someone else's comment without deleteActionParams
        val foreignComment = CommentModel(
            id = "Other_1",
            authorName = "Digər",
            authorAvatarUrl = "",
            text = "Başqa şərh",
            dateText = "1 saat əvvəl",
            likeCountText = "2",
            replyCount = 0,
            isHearted = false,
            isPinned = false,
            isVerified = false,
            isOwnComment = false,
            deleteActionParams = null
        )
        assertTrue(accountRepo.deleteComment(foreignComment).isFailure)
    }

    @Test
    fun `pending transient failures are queued and retried in background by WorkManager`() = runBlocking {
        signInTestAccount()

        // Simulate transient network IOException on first Like attempt
        transport.throwIoException = true
        val res = accountRepo.toggleVideoLike(testVideo, shouldLike = true)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is AccountTransientNetworkException)

        // Pending action must be persisted in Room for background WorkManager retry
        val aid = authRepo.currentAccountId()
        val pending = db.pendingAccountActionDao().getAllSync(aid)
        assertEquals(1, pending.size)
        assertEquals("like_${aid}_${testVideo.id}", pending[0].actionKey)
        assertTrue(pending[0].extraParam.contains(testVideo.title))

        // Now network recovers -> flush via processPendingActions()
        transport.throwIoException = false
        transport.postResponder = { _, _ -> HttpResponseData(200, """{"responseContext":{}}""") }

        val processed = accountRepo.processPendingActions()
        assertEquals(1, processed)
        assertTrue(db.pendingAccountActionDao().getAllSync(aid).isEmpty())
        val restoredLike = db.likedVideosDao().getByIdSync(testVideo.id, aid)
        assertNotNull(restoredLike)
        assertEquals(testVideo.title, restoredLike!!.title)

        // Verify YouTubeAccountSyncWorker runs cleanly under WorkManager TestListenableWorkerBuilder
        val worker = TestListenableWorkerBuilder<YouTubeAccountSyncWorker>(context).build()
        val workerResult = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), workerResult)
    }

    @Test
    fun `logout never deletes remote account data isolates accounts and re-login restores synced likes subs playlists and history`() = runBlocking {
        // 1. Account A signs in, likes video, subscribes, creates playlist, watches local video
        signInTestAccount(userId = "acc_A", email = "a@gmail.com", displayName = "Account A")
        val videoA = testVideo.copy(id = "vidA_111111", title = "Account A Video")
        transport.postResponder = { url, body ->
            when {
                url.contains("like/like") -> HttpResponseData(200, """{"responseContext":{}}""")
                url.contains("subscription/subscribe") -> HttpResponseData(200, """{"responseContext":{}}""")
                url.contains("playlist/create") -> HttpResponseData(200, """{"playlistId":"PL_A_1"}""")
                url.contains("browse/edit_playlist") -> HttpResponseData(200, """{"status":"STATUS_SUCCEEDED","playlistEditResults":[{"playlistEditVideoAddedResultData":{"videoId":"vidA_111111","setVideoId":"SET_A"}}]}""")
                url.contains("youtubei/v1/browse") -> {
                    val req = Json.parseToJsonElement(body).jsonObject
                    when (req["browseId"]?.jsonPrimitive?.content) {
                        "VLLL" -> HttpResponseData(
                            200,
                            """{"contents":{"playlistVideoListRenderer":{"contents":[{"playlistVideoRenderer":{"videoId":"vidA_111111","title":{"simpleText":"Account A Video"},"shortBylineText":{"runs":[{"text":"Channel A"}]},"lengthText":{"simpleText":"2:10"}}}]}}}"""
                        )
                        "FEchannels" -> HttpResponseData(
                            200,
                            """{"contents":{"channelRenderer":{"channelId":"UCaaaaaaaaaaaaaaaaaaaaaa","title":{"simpleText":"Kanal A"}}}}"""
                        )
                        "FEhistory" -> HttpResponseData(
                            200,
                            """{"contents":{"videoRenderer":{"videoId":"histA_99999","title":{"simpleText":"Old Watched Video"},"longBylineText":{"runs":[{"text":"History Channel"}]},"lengthText":{"simpleText":"5:00"}}}}"""
                        )
                        else -> HttpResponseData(200, "{}")
                    }
                }
                url.contains("playlist/get_add_to_playlist") -> HttpResponseData(
                    200,
                    """{"contents":[{"addToPlaylistRenderer":{"playlists":[{"playlistAddToOptionRenderer":{"playlistId":"WL","title":{"simpleText":"Watch later"},"containsSelectedVideos":"NONE"}},{"playlistAddToOptionRenderer":{"playlistId":"PL_A_1","title":{"simpleText":"List A"},"containsSelectedVideos":"NONE"}}]}}]}"""
                )
                else -> HttpResponseData(200, "{}")
            }
        }
        transport.getResponder = { _, _ -> HttpResponseData(404, "") }

        assertTrue(accountRepo.toggleVideoLike(videoA, shouldLike = true).isSuccess)
        assertTrue(accountRepo.toggleChannelSubscription("UCaaaaaaaaaaaaaaaaaaaaaa", "Kanal A", "", shouldSubscribe = true).isSuccess)
        assertTrue(accountRepo.createPlaylist("List A", initialVideo = videoA).isSuccess)
        db.watchHistoryDao().upsert(WatchHistoryEntity("localA_1", "https://www.youtube.com/watch?v=localA_1", "Local A", "ChA", "", "1:00", accountId = "acc_A"))

        val recordedBeforeLogout = transport.recordedRequests.size

        // 2. Logout -> clears session ONLY, MUST NOT send any remove/unlike/unsubscribe/delete requests!
        accountRepo.onSignedOut()
        authRepo.signOut()
        authRepo.sessionState.first { it.mode == AuthMode.SIGNED_OUT || it.mode == AuthMode.GUEST }
        assertEquals(recordedBeforeLogout, transport.recordedRequests.size)

        // 3. Sign in Account B -> zero leakage from Account A!
        signInTestAccount(userId = "acc_B", email = "b@gmail.com", displayName = "Account B")
        assertTrue(db.likedVideosDao().getAllSync("acc_B").isEmpty())
        assertTrue(db.subscriptionDao().getAllSync("acc_B").isEmpty())
        assertTrue(db.playlistDao().getAllPlaylistsSync("acc_B").isEmpty())
        assertTrue(db.watchHistoryDao().getAllSync("acc_B").isEmpty())

        // Account A's cached data also remained untouched under "acc_A"
        assertEquals(1, db.likedVideosDao().getAllSync("acc_A").size)

        // 4. Sign back into Account A -> clear local A cache first to verify remote reload works end-to-end
        db.likedVideosDao().replaceLikedVideos("acc_A", emptyList())
        assertTrue(db.likedVideosDao().getAllSync("acc_A").isEmpty())
        signInTestAccount(userId = "acc_A", email = "a@gmail.com", displayName = "Account A")

        val likedSync = accountRepo.refreshLikedVideos(force = true).getOrThrow()
        assertEquals(1, likedSync.size)
        assertEquals("vidA_111111", likedSync.first().videoId)

        val subsSync = accountRepo.refreshSubscriptions(force = true).getOrThrow()
        assertTrue(subsSync.any { it.channelId == "UCaaaaaaaaaaaaaaaaaaaaaa" })

        val plSync = accountRepo.refreshUserPlaylists(force = true).getOrThrow()
        assertTrue(plSync.any { it.remotePlaylistId == "WL" })
        assertTrue(plSync.any { it.remotePlaylistId == "PL_A_1" })

        val histOutcome = accountRepo.refreshWatchHistory(force = true).getOrThrow()
        assertFalse(histOutcome.isOfficialDataApiSupported)
        assertEquals(YouTubeAccountRepository.OFFICIAL_WATCH_HISTORY_LIMITATION_AZ, histOutcome.disclosureMessage)
        assertTrue(histOutcome.items.any { it.videoId == "histA_99999" })
        assertTrue(histOutcome.items.any { it.videoId == "localA_1" })
    }

    @Test
    fun `playlists protect Watch Later from deletion and sync remote videos and delete custom playlists`() = runBlocking {
        signInTestAccount()
        val aid = authRepo.currentAccountId()
        transport.postResponder = { url, body ->
            when {
                url.contains("playlist/get_add_to_playlist") -> HttpResponseData(
                    200,
                    """{"contents":[{"addToPlaylistRenderer":{"playlists":[{"playlistAddToOptionRenderer":{"playlistId":"WL","title":{"simpleText":"Watch later"},"containsSelectedVideos":"NONE"}},{"playlistAddToOptionRenderer":{"playlistId":"PL_CUSTOM_DEL","title":{"simpleText":"Silinəcək"},"containsSelectedVideos":"NONE"}}]}}]}"""
                )
                url.contains("youtubei/v1/browse") -> {
                    val req = Json.parseToJsonElement(body).jsonObject
                    if (req["browseId"]?.jsonPrimitive?.content == "VLPL_CUSTOM_DEL") {
                        HttpResponseData(
                            200,
                            """{"contents":{"playlistVideoListRenderer":{"contents":[{"playlistVideoRenderer":{"videoId":"v_pl_1","setVideoId":"SET_PL_1","title":{"simpleText":"Playlist Video 1"},"shortBylineText":{"runs":[{"text":"Creator"}]},"lengthText":{"simpleText":"4:12"}}}]}}}"""
                        )
                    } else {
                        HttpResponseData(200, "{}")
                    }
                }
                url.contains("playlist/delete") -> HttpResponseData(200, """{"responseContext":{}}""")
                else -> HttpResponseData(200, "{}")
            }
        }

        val playlists = accountRepo.refreshUserPlaylists(force = true).getOrThrow()
        val wl = playlists.first { it.remotePlaylistId == "WL" }
        val custom = playlists.first { it.remotePlaylistId == "PL_CUSTOM_DEL" }

        val videos = accountRepo.refreshPlaylistVideos(custom).getOrThrow()
        assertEquals(1, videos.size)
        assertEquals("v_pl_1", videos.first().videoId)
        assertEquals("SET_PL_1", videos.first().setVideoId)

        // WL cannot be deleted
        val wlDelete = accountRepo.deleteUserPlaylist(wl)
        assertTrue(wlDelete.isFailure)
        assertFalse(transport.recordedRequests.any { it.url.contains("playlist/delete") })

        // Custom playlist calls playlist/delete and cleans local rows
        val customDelete = accountRepo.deleteUserPlaylist(custom)
        assertTrue(customDelete.isSuccess)
        assertTrue(transport.recordedRequests.any { it.url.contains("playlist/delete") && it.body.contains("PL_CUSTOM_DEL") })
        assertNull(db.playlistDao().getByRemoteId("PL_CUSTOM_DEL", aid))
    }

    @Test
    fun `azFormatters parses preview view counts accurately across locales and abbreviations`() {
        assertEquals(1_234L, AzFormatters.parseCompactCount("1,234 views"))
        assertEquals(1_234_567L, AzFormatters.parseCompactCount("1,234,567 baxış"))
        assertEquals(1_234L, AzFormatters.parseCompactCount("1.234 views"))
        assertEquals(1_200_000L, AzFormatters.parseCompactCount("1.2M views"))
        assertEquals(1_200_000L, AzFormatters.parseCompactCount("1,2 mln baxış"))
        assertEquals(1_500_000L, AzFormatters.parseCompactCount("1,5 milyon baxış"))
        assertEquals(2_300_000_000L, AzFormatters.parseCompactCount("2,3 milyard baxış"))
        assertEquals(1_500_000L, AzFormatters.parseCompactCount("1.5 million views"))
        assertEquals(245_000L, AzFormatters.parseCompactCount("245 min baxış"))
        assertEquals(1_500L, AzFormatters.parseCompactCount("1,5 тыс. просм."))
        assertEquals(15_000L, AzFormatters.parseCompactCount("15 B görüntüleme"))
        assertEquals(15_000L, AzFormatters.parseCompactCount("15 B", "tr"))
        assertEquals(1_400_000_000L, AzFormatters.parseCompactCount("1,4B"))
        assertEquals(0L, AzFormatters.parseCompactCount("No views"))
    }

    @Test
    fun `pending like action with missing title never leaks raw json string`() = runBlocking {
        signInTestAccount(userId = "google_sub_json_title", email = "blank@gmail.com", displayName = "Blank Test")
        val aid = authRepo.currentAccountId()
        transport.throwIoException = true
        val blankTitleVideo = testVideo.copy(id = "vid_blank_t", title = "")
        val queuedRes = accountRepo.toggleVideoLike(blankTitleVideo, shouldLike = true)
        assertTrue(queuedRes.isFailure)

        transport.throwIoException = false
        transport.postResponder = { _, _ -> HttpResponseData(200, """{"responseContext":{}}""") }

        val synced = accountRepo.processPendingActions()
        assertEquals(1, synced)
        val liked = db.likedVideosDao().getByIdSync("vid_blank_t", aid)
        assertNotNull(liked)
        assertEquals("YouTube Video", liked!!.title)
    }

    @Test
    fun `room MIGRATION_5_6 upgrades v5 database to v6 preserving legacy rows under guest`() = runBlocking {
        val dbName = "migration_test_5_6_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(5) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE `watch_history` (`videoId` TEXT NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, `channelName` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `durationText` TEXT NOT NULL, `watchedAt` INTEGER NOT NULL, PRIMARY KEY(`videoId`))")
                db.execSQL("CREATE TABLE `search_history` (`query` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`query`))")
                db.execSQL("CREATE TABLE `liked_videos` (`videoId` TEXT NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, `channelName` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `durationText` TEXT NOT NULL, `likedAt` INTEGER NOT NULL, PRIMARY KEY(`videoId`))")
                db.execSQL("CREATE TABLE `user_playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `remotePlaylistId` TEXT, `isWatchLater` INTEGER NOT NULL DEFAULT 0, `videoCount` INTEGER NOT NULL DEFAULT 0, `syncedAt` INTEGER NOT NULL DEFAULT 0)")
                db.execSQL("CREATE TABLE `playlist_items` (`playlistId` INTEGER NOT NULL, `videoId` TEXT NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, `channelName` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `durationText` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `setVideoId` TEXT, PRIMARY KEY(`playlistId`, `videoId`))")
                db.execSQL("CREATE TABLE `subscriptions` (`channelUrl` TEXT NOT NULL, `channelName` TEXT NOT NULL, `avatarUrl` TEXT NOT NULL, `subscribedAt` INTEGER NOT NULL, `channelId` TEXT NOT NULL DEFAULT '', `isSyncedFromAccount` INTEGER NOT NULL DEFAULT 0, `lastSyncedAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`channelUrl`))")
                db.execSQL("CREATE TABLE `saved_remote_playlists` (`playlistId` TEXT NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, `uploaderName` TEXT NOT NULL, `uploaderAvatarUrl` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `streamCount` INTEGER NOT NULL, `viewCountText` TEXT NOT NULL, `isAlbum` INTEGER NOT NULL, `savedAt` INTEGER NOT NULL, PRIMARY KEY(`playlistId`))")
                db.execSQL("CREATE TABLE `pending_account_actions` (`actionKey` TEXT NOT NULL, `actionType` TEXT NOT NULL, `targetId` TEXT NOT NULL, `secondaryId` TEXT NOT NULL, `extraParam` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`actionKey`))")
                db.execSQL("CREATE TABLE `video_shares` (`videoId` TEXT NOT NULL, `shareCount` INTEGER NOT NULL, `lastSharedAt` INTEGER NOT NULL, PRIMARY KEY(`videoId`))")
                db.execSQL("CREATE TABLE `downloads` (`id` TEXT NOT NULL, `videoId` TEXT NOT NULL, `title` TEXT NOT NULL, `channelName` TEXT NOT NULL, `channelUrl` TEXT NOT NULL, `channelAvatarUrl` TEXT NOT NULL, `durationSeconds` INTEGER NOT NULL, `durationText` TEXT NOT NULL, `isShort` INTEGER NOT NULL, `aspectRatio` REAL NOT NULL, `mediaType` TEXT NOT NULL, `qualityLabel` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `videoStreamUrl` TEXT NOT NULL, `audioStreamUrl` TEXT NOT NULL, `thumbnailSourceUrl` TEXT NOT NULL, `clientUserAgent` TEXT NOT NULL, `targetBitrateKbps` INTEGER NOT NULL, `expectedTotalBytes` INTEGER NOT NULL, `downloadedBytes` INTEGER NOT NULL, `speedBytesPerSec` INTEGER NOT NULL, `progressPercent` INTEGER NOT NULL, `status` TEXT NOT NULL, `errorMessage` TEXT, `localFilePath` TEXT NOT NULL, `localThumbnailPath` TEXT NOT NULL, `cachedCommentsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")

                db.execSQL("INSERT INTO `liked_videos` VALUES ('legacyVid1', 'https://youtube.com/watch?v=legacyVid1', 'Legacy Like', 'Ch', '', '2:00', 1000)")
                db.execSQL("INSERT INTO `user_playlists` VALUES (7, 'Legacy Playlist', 1000, 'PL_LEGACY', 0, 1, 1000)")
                db.execSQL("INSERT INTO `playlist_items` VALUES (7, 'legacyVid1', 'https://youtube.com/watch?v=legacyVid1', 'Legacy Like', 'Ch', '', '2:00', 1000, 'SET_LEG')")
                db.execSQL("INSERT INTO `subscriptions` VALUES ('https://www.youtube.com/channel/UClegacy', 'Legacy Sub', '', 1000, 'UClegacy', 1, 1000)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, YouTubeGoDatabase::class.java, dbName)
            .addMigrations(YouTubeGoDatabase.MIGRATION_5_6, YouTubeGoDatabase.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals("Legacy Like", migratedDb.likedVideosDao().getByIdSync("legacyVid1", AuthRepository.ACCOUNT_ID_GUEST)?.title)
            assertEquals("Legacy Playlist", migratedDb.playlistDao().getAllPlaylistsSync(AuthRepository.ACCOUNT_ID_GUEST).first().name)
            assertEquals("SET_LEG", migratedDb.playlistDao().getPlaylistVideo(7L, "legacyVid1")?.setVideoId)
            val legacySub = migratedDb.subscriptionDao().getAllSync(AuthRepository.ACCOUNT_ID_GUEST).first()
            assertEquals("UClegacy", legacySub.channelId)
            assertEquals("", legacySub.handle)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `youtubeService falls back gracefully when API key is missing instead of failing with missingApiKey`() = runBlocking {
        val okHttp = OkHttpClient.Builder().build()
        val newPipeRepo = NewPipeRepository()
        val dataApiRepo = YouTubeDataApiRepository(context, okHttp)
        val service = YoutubeService(
            context = context,
            httpClient = okHttp,
            dataApiRepository = dataApiRepo,
            newPipeRepository = newPipeRepo,
            apiKeyProvider = { "" }
        )

        val liveRes = service.fetchLiveStreams(regionCode = "AZ")
        assertTrue(liveRes.isSuccess)
        val errLive = liveRes.exceptionOrNull() as? YoutubeServiceException
        assertFalse(errLive?.isMissingApiKey == true)

        val trendsRes = service.fetchSoundTrends(regionCode = "AZ")
        assertTrue(trendsRes.isSuccess)
        val errTrends = trendsRes.exceptionOrNull() as? YoutubeServiceException
        assertFalse(errTrends?.isMissingApiKey == true)
    }

    @Test
    fun `personal account DATASYNC_ID is never sent as X-Goog-PageId or onBehalfOfUser on like subscribe FEchannels or playlists`() = runBlocking {
        val personalHtml = """
            <html><script>ytcfg.set({"INNERTUBE_API_KEY":"AIzaPersonalKey","INNERTUBE_CLIENT_NAME":"WEB","INNERTUBE_CLIENT_VERSION":"2.20260410.01.00","VISITOR_DATA":"CgtPersonalVisitor","DATASYNC_ID":"123456789012||987654321098","SESSION_INDEX":"0"});</script></html>
        """.trimIndent()
        val parsed = YouTubeWebSessionProvider.parseYtCfgFromHtml(personalHtml, "SAPISID=abc", mapOf("SAPISID" to "abc"))
        assertNull(parsed.delegatedSessionId)
        assertEquals("AIzaPersonalKey", parsed.apiKey)
        assertEquals("2.20260410.01.00", parsed.webClientVersion)
        assertEquals(YouTubeWebSessionProvider.DEFAULT_MWEB_CLIENT_VERSION, parsed.mwebClientVersion)

        // Malformed non-numeric DELEGATED_SESSION_ID must also be rejected
        val malformedHtml = """
            <html><script>ytcfg.set({"INNERTUBE_API_KEY":"AIzaKey","DELEGATED_SESSION_ID":"abc||def","SESSION_INDEX":"0"});</script></html>
        """.trimIndent()
        assertNull(YouTubeWebSessionProvider.parseYtCfgFromHtml(malformedHtml, "SAPISID=abc", mapOf("SAPISID" to "abc")).delegatedSessionId)

        // Valid Brand Account numeric DELEGATED_SESSION_ID must still be kept
        val brandHtml = """
            <html><script>ytcfg.set({"INNERTUBE_API_KEY":"AIzaBrandKey","DELEGATED_SESSION_ID":"109876543210987654321","SESSION_INDEX":"1"});</script></html>
        """.trimIndent()
        val brandCfg = YouTubeWebSessionProvider.parseYtCfgFromHtml(brandHtml, "SAPISID=abc", mapOf("SAPISID" to "abc"))
        assertEquals("109876543210987654321", brandCfg.delegatedSessionId)
        assertEquals("1", brandCfg.sessionIndex)

        // Verify full request payloads/headers for a personal account session
        val personalOkHttp = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(personalHtml.toResponseBody("text/html; charset=utf-8".toMediaType()))
                .build()
        }.build()
        val localSessionProvider = YouTubeWebSessionProvider(personalOkHttp, cookieSource)
        val localTransport = RecordingYouTubeTransport()
        localTransport.postResponder = { _, _ -> HttpResponseData(200, """{"responseContext":{}}""") }
        val localClient = YouTubeAccountInnertubeClient(localSessionProvider, localTransport)
        cookieSource.youtubeCookies = "SID=s1; SAPISID=secret1"
        cookieSource.mobileYoutubeCookies = cookieSource.youtubeCookies

        assertTrue(localClient.setVideoLike("https://www.youtube.com/watch?v=dQw4w9WgXcQ", true).isSuccess)
        assertTrue(localClient.fetchAllSubscriptions().isSuccess)
        assertTrue(localClient.setChannelSubscription("UC9998887776665554443332", true).isSuccess)
        assertTrue(localClient.addVideoToPlaylist("VLPL_TEST_123", "dQw4w9WgXcQ").isSuccess)

        val likeReq = localTransport.recordedRequests.first { it.url.contains("like/like") }
        val subsReq = localTransport.recordedRequests.first { it.url.contains("youtubei/v1/browse") }
        val subReq = localTransport.recordedRequests.first { it.url.contains("subscription/subscribe") }
        val plReq = localTransport.recordedRequests.first { it.url.contains("browse/edit_playlist") }

        listOf(likeReq, subsReq, subReq, plReq).forEach { req ->
            assertNull("X-Goog-PageId must not be sent for personal account: ${req.url}", req.headers["X-Goog-PageId"])
            assertFalse("onBehalfOfUser must not be sent for personal account: ${req.url}", req.body.contains("onBehalfOfUser"))
            assertFalse("DATASYNC_ID must never leak into body: ${req.url}", req.body.contains("123456789012"))
        }
        // VL prefix must be stripped for browse/edit_playlist
        assertTrue(plReq.body.contains(""""playlistId":"PL_TEST_123""""))
        assertFalse(plReq.body.contains("VLPL_TEST_123"))
        // Extracted clean 11-char videoId must be sent
        assertTrue(likeReq.body.contains(""""videoId":"dQw4w9WgXcQ""""))
    }

    @Test
    fun `mweb ytcfg separates clientVersion and invalid apiKey is never cached`() = runBlocking {
        val mwebHtml = """
            <html><script>ytcfg.set({"INNERTUBE_API_KEY":"AIzaMwebKey","INNERTUBE_CLIENT_NAME":"MWEB","INNERTUBE_CLIENT_VERSION":"2.20260405.00.00"});</script></html>
        """.trimIndent()
        val mwebCfg = YouTubeWebSessionProvider.parseYtCfgFromHtml(mwebHtml, "SAPISID=abc", mapOf("SAPISID" to "abc"))
        assertEquals("2.20260405.00.00", mwebCfg.mwebClientVersion)
        assertEquals(YouTubeWebSessionProvider.DEFAULT_WEB_CLIENT_VERSION, mwebCfg.webClientVersion)
        assertEquals("2.20260405.00.00", mwebCfg.clientVersionFor("MWEB"))
        assertEquals(YouTubeWebSessionProvider.DEFAULT_WEB_CLIENT_VERSION, mwebCfg.clientVersionFor("WEB"))

        var calls = 0
        val flakyOkHttp = OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            val body = if (calls <= 2) {
                "<html><body>temporary error</body></html>"
            } else {
                mwebHtml
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("text/html; charset=utf-8".toMediaType()))
                .build()
        }.build()
        cookieSource.youtubeCookies = "SID=s1; SAPISID=secret1"
        val provider = YouTubeWebSessionProvider(flakyOkHttp, cookieSource)
        val first = provider.getOrFetchSessionConfig().getOrThrow()
        assertEquals("", first.apiKey)
        val second = provider.getOrFetchSessionConfig().getOrThrow()
        assertEquals("AIzaMwebKey", second.apiKey)
    }

    @Test
    fun `invalid argument retries once without optional headers and rolls back if server still rejects`() = runBlocking {
        signInTestAccount()
        val aid = authRepo.currentAccountId()

        // 1. Optional header rejected on attempt 0 -> succeeds cleanly on retry without X-Goog-PageId / visitorData
        var attempts = 0
        transport.postResponder = { _, _ ->
            attempts++
            if (attempts == 1) {
                HttpResponseData(
                    400,
                    """{"error":{"code":400,"message":"Request contains an invalid argument.","status":"INVALID_ARGUMENT"}}"""
                )
            } else {
                HttpResponseData(200, """{"responseContext":{}}""")
            }
        }
        val retrySuccess = accountRepo.toggleVideoLike(testVideo, shouldLike = true)
        assertTrue(retrySuccess.isSuccess)
        assertEquals(2, attempts)
        val retryReq = transport.recordedRequests.last { it.url.contains("like/like") }
        assertNull(retryReq.headers["X-Goog-PageId"])
        assertNull(retryReq.headers["X-Goog-Visitor-Id"])
        assertFalse(retryReq.body.contains("onBehalfOfUser"))

        // 2. Permanent 400 INVALID_ARGUMENT must return failure and roll back Room state
        val alreadyLiked = testVideo.copy(id = "vid_fail_40")
        transport.postResponder = { _, _ ->
            HttpResponseData(
                400,
                """{"error":{"code":400,"message":"Request contains an invalid argument.","status":"INVALID_ARGUMENT"}}"""
            )
        }
        val failedLike = accountRepo.toggleVideoLike(alreadyLiked, shouldLike = true)
        assertTrue(failedLike.isFailure)
        assertNull(db.likedVideosDao().getByIdSync(alreadyLiked.id, aid))

        // 3. Invalid video ID rejected locally without calling server
        val requestsBefore = transport.recordedRequests.size
        val badIdRes = innertubeClient.setVideoLike("not_a_valid_youtube_id_!!", true)
        assertTrue(badIdRes.isFailure)
        assertEquals(requestsBefore, transport.recordedRequests.size)
    }

    @Test
    fun `subscriptions parser extracts real handles and leaves missing handles blank`() {
        val json = """
            {
              "contents": {
                "items": [
                  {
                    "channelRenderer": {
                      "channelId": "UC1111111111111111111111",
                      "title": {"simpleText": "Damla Official"},
                      "navigationEndpoint": {
                        "commandMetadata": {
                          "webCommandMetadata": {
                            "url": "/@damla_official"
                          }
                        },
                        "browseEndpoint": {
                          "browseId": "UC1111111111111111111111",
                          "canonicalBaseUrl": "/@damla_official"
                        }
                      },
                      "thumbnail": {"thumbnails": [{"url": "https://yt3.ggpht.com/damla.jpg"}]}
                    }
                  },
                  {
                    "channelRenderer": {
                      "channelId": "UC2222222222222222222222",
                      "title": {"simpleText": "Ayaz Babayev"},
                      "subscriberCountText": {"simpleText": "@ayaz_babayev"},
                      "thumbnail": {"thumbnails": [{"url": "https://yt3.ggpht.com/ayaz.jpg"}]}
                    }
                  },
                  {
                    "channelRenderer": {
                      "channelId": "UC3333333333333333333333",
                      "title": {"simpleText": "Release - Topic"},
                      "subscriberCountText": {"simpleText": "1.2K subscribers"},
                      "thumbnail": {"thumbnails": []}
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val (channels, _) = YouTubeAccountParsers.parseSubscriptionsFromBrowseResponse(json)
        assertEquals(3, channels.size)
        val damla = channels.first { it.channelId == "UC1111111111111111111111" }
        assertEquals("@damla_official", damla.handle)
        val ayaz = channels.first { it.channelId == "UC2222222222222222222222" }
        assertEquals("@ayaz_babayev", ayaz.handle)
        val topic = channels.first { it.channelId == "UC3333333333333333333333" }
        assertEquals("", topic.handle)

        val defaultTabIds = com.example.data.remote.RemoteConfigDefaults.defaultBottomTabs().map { it.id }
        val postsIdx = defaultTabIds.indexOf("posts")
        val subsIdx = defaultTabIds.indexOf("subscriptions")
        assertTrue(postsIdx >= 0)
        assertEquals(postsIdx + 1, subsIdx)
    }

    private class FakeWebCookieSource : WebCookieSource {
        var youtubeCookies: String = ""
        var mobileYoutubeCookies: String = ""
        var googleCookies: String = ""

        override fun getYoutubeCookieHeader(): String = youtubeCookies
        override fun getMobileYoutubeCookieHeader(): String = mobileYoutubeCookies
        override fun getGoogleCookieHeader(): String = googleCookies
    }

    private data class RecordedCall(
        val method: String,
        val url: String,
        val headers: Map<String, String>,
        val body: String
    )

    private class RecordingYouTubeTransport : YouTubeHttpTransport {
        val recordedRequests = mutableListOf<RecordedCall>()
        var throwIoException: Boolean = false
        var getResponder: (String, Map<String, String>) -> HttpResponseData = { _, _ -> HttpResponseData(404, "") }
        var postResponder: (String, String) -> HttpResponseData = { _, _ -> HttpResponseData(200, "{}") }

        override fun get(url: String, headers: Map<String, String>): HttpResponseData {
            recordedRequests.add(RecordedCall("GET", url, headers, ""))
            if (throwIoException) throw IOException("Offline")
            return getResponder(url, headers)
        }

        override fun postJson(url: String, headers: Map<String, String>, jsonBody: String): HttpResponseData {
            recordedRequests.add(RecordedCall("POST", url, headers, jsonBody))
            if (throwIoException) throw IOException("Offline")
            return postResponder(url, jsonBody)
        }
    }
}
