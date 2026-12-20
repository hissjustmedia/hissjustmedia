package com.example

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.api.YouTubeDataApiParser
import com.example.data.extractor.CommentsInnertubeHelper
import com.example.data.model.CommentFilter
import com.example.data.model.CommentModel
import com.example.data.model.CommentTextParser
import com.example.data.model.CommentTextSegment
import com.example.data.model.CommentTopicModel
import com.example.data.model.CommentsUiState
import com.example.ui.components.CommentsSheetContent
import com.example.ui.theme.YouTubeGoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommentsSectionTests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun commentTextParser_detectsSingleDigitDoubleDigitAndHoursTimestamps() {
        val text = "Başlanğıc 0:7 çox yaxşıdır, əsas hissə 00:26 və final 00:02:50 möhtəşəmdir!"
        val segments = CommentTextParser.parseCommentText(text)

        val timestamps = segments.filterIsInstance<CommentTextSegment.Timestamp>()
        assertEquals(3, timestamps.size)
        assertEquals(CommentTextSegment.Timestamp("0:7", 7L), timestamps[0])
        assertEquals(CommentTextSegment.Timestamp("00:26", 26L), timestamps[1])
        assertEquals(CommentTextSegment.Timestamp("00:02:50", 170L), timestamps[2])

        val plainParts = segments.filterIsInstance<CommentTextSegment.PlainText>()
        assertTrue(plainParts.any { it.text.contains("Başlanğıc ") })
        assertTrue(plainParts.any { it.text.contains(" möhtəşəmdir!") })
    }

    @Test
    fun commentTextParser_ignoresTimestampsInsideUrls() {
        val text = "Bax: https://example.com/clip/0:7/watch və sonra 0:7 izlə"
        val segments = CommentTextParser.parseCommentText(text)

        val urls = segments.filterIsInstance<CommentTextSegment.Url>()
        val timestamps = segments.filterIsInstance<CommentTextSegment.Timestamp>()
        assertEquals(1, urls.size)
        assertEquals(1, timestamps.size)
        assertEquals(7L, timestamps[0].seconds)
    }

    @Test
    fun innertubeParser_parsesEntityMutationsTopicsTimedAndReplies() {
        val nextMetadataJson = """
            {
              "engagementPanels": [
                {
                  "engagementPanelSectionListRenderer": {
                    "panelIdentifier": "engagement-panel-comments-section",
                    "header": {
                      "engagementPanelTitleHeaderRenderer": {
                        "contextualInfo": { "runs": [{ "text": "1.2K" }] },
                        "menu": {
                          "sortFilterSubMenuRenderer": {
                            "subMenuItems": [
                              {
                                "title": "Top comments",
                                "serviceEndpoint": { "continuationCommand": { "token": "TOP_TOK" } }
                              },
                              {
                                "title": "Timed",
                                "serviceEndpoint": { "continuationCommand": { "token": "TIMED_TOK" } }
                              },
                              {
                                "title": "Newest first",
                                "serviceEndpoint": { "continuationCommand": { "token": "NEWEST_TOK" } }
                              }
                            ]
                          }
                        }
                      }
                    },
                    "content": {
                      "sectionListRenderer": {
                        "contents": [
                          {
                            "itemSectionRenderer": {
                              "sectionIdentifier": "comment-item-section",
                              "contents": [
                                {
                                  "continuationItemRenderer": {
                                    "continuationEndpoint": {
                                      "continuationCommand": { "token": "INIT_TOK" }
                                    }
                                  }
                                }
                              ]
                            }
                          }
                        ]
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val meta = CommentsInnertubeHelper.parseNextCommentsMetadata(
            nextMetadataJson,
            CommentsInnertubeHelper.ClientType.ANDROID
        )
        assertEquals(1200L, meta.totalCommentCount)
        assertEquals("IT_ANDR::TOP_TOK", meta.topContinuation)
        assertEquals("IT_ANDR::TIMED_TOK", meta.timedContinuation)
        assertEquals("IT_ANDR::NEWEST_TOK", meta.newestContinuation)
        assertFalse(meta.commentsDisabled)

        val continuationJson = """
            {
              "onResponseReceivedEndpoints": [
                {
                  "reloadContinuationItemsCommand": {
                    "continuationItems": [
                      {
                        "commentTopicsViewModel": {
                          "topics": [
                            {
                              "title": { "simpleText": "Musiqi və səs" },
                              "snippet": { "simpleText": "00:26 hissəsi əladır" },
                              "navigationEndpoint": {
                                "continuationCommand": { "token": "TOPIC_MUSIC_TOK" }
                              }
                            }
                          ]
                        }
                      },
                      {
                        "commentThreadRenderer": {
                          "renderingPriority": "RENDERING_PRIORITY_PINNED_COMMENT",
                          "commentViewModel": {
                            "commentViewModel": {
                              "commentKey": "ck_1",
                              "toolbarStateKey": "tk_1"
                            }
                          },
                          "replies": {
                            "commentRepliesRenderer": {
                              "continuations": [
                                { "nextContinuationData": { "continuation": "REP_TOK_1" } }
                              ]
                            }
                          }
                        }
                      },
                      {
                        "continuationItemRenderer": {
                          "continuationEndpoint": {
                            "continuationCommand": { "token": "NEXT_PAGE_TOK" }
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
                      "entityKey": "ck_1",
                      "payload": {
                        "commentEntityPayload": {
                          "properties": {
                            "commentId": "Ugx123",
                            "content": { "content": "Super 0:7 və 00:02:50!" },
                            "publishedTime": "2 days ago (edited)"
                          },
                          "author": {
                            "displayName": "@testuser",
                            "avatarThumbnailUrl": "https://example.com/a.jpg",
                            "channelId": "UCabc",
                            "isVerified": true
                          },
                          "toolbar": {
                            "likeCountNotliked": "42",
                            "replyCount": "5"
                          }
                        }
                      }
                    },
                    {
                      "entityKey": "tk_1",
                      "payload": {
                        "engagementToolbarStateEntityPayload": {
                          "heartState": "TOOLBAR_HEART_STATE_HEARTED"
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val page = CommentsInnertubeHelper.parseContinuationResponse(
            continuationJson,
            CommentsInnertubeHelper.ClientType.ANDROID
        )
        assertTrue(page.hasTopicsFilter)
        assertEquals(1, page.topics.size)
        assertEquals("Musiqi və səs", page.topics[0].title)
        assertEquals("IT_ANDR::TOPIC_MUSIC_TOK", page.topics[0].continuationToken)

        assertEquals(1, page.comments.size)
        val c = page.comments[0]
        assertEquals("Ugx123", c.id)
        assertEquals("@testuser", c.authorName)
        assertTrue(c.isEdited)
        assertTrue(c.isHearted)
        assertTrue(c.isPinned)
        assertTrue(c.isVerified)
        assertEquals(5, c.replyCount)
        assertEquals("IT_ANDR::REP_TOK_1", c.repliesContinuation)
        assertEquals("IT_ANDR::NEXT_PAGE_TOK", page.nextPageToken)
    }

    @Test
    fun innertubeParser_hidesTopicsAndTimedWhenAbsent() {
        val plainNextJson = """
            {
              "engagementPanels": [
                {
                  "engagementPanelSectionListRenderer": {
                    "panelIdentifier": "engagement-panel-comments-section",
                    "header": {
                      "engagementPanelTitleHeaderRenderer": {
                        "menu": {
                          "sortFilterSubMenuRenderer": {
                            "subMenuItems": [
                              {
                                "title": "Top comments",
                                "serviceEndpoint": { "continuationCommand": { "token": "TOP_ONLY" } }
                              },
                              {
                                "title": "Newest first",
                                "serviceEndpoint": { "continuationCommand": { "token": "NEW_ONLY" } }
                              }
                            ]
                          }
                        }
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val meta = CommentsInnertubeHelper.parseNextCommentsMetadata(
            plainNextJson,
            CommentsInnertubeHelper.ClientType.WEB
        )
        assertEquals("IT_WEB::TOP_ONLY", meta.topContinuation)
        assertEquals("IT_WEB::NEW_ONLY", meta.newestContinuation)
        assertEquals(null, meta.timedContinuation)
        assertTrue(meta.topics.isEmpty())
    }

    @Test
    fun dataApiParser_parsesInlineRepliesAndParentPaginationMarker() {
        val json = """
            {
              "nextPageToken": "API_NEXT",
              "pageInfo": { "totalResults": 1 },
              "items": [
                {
                  "id": "thread1",
                  "snippet": {
                    "totalReplyCount": 4,
                    "topLevelComment": {
                      "id": "c_top",
                      "snippet": {
                        "authorDisplayName": "Author",
                        "authorProfileImageUrl": "https://example.com/p.jpg",
                        "authorChannelUrl": "https://youtube.com/@author",
                        "textDisplay": "0:7 baxın",
                        "likeCount": 12,
                        "publishedAt": "2026-12-01T10:00:00Z",
                        "updatedAt": "2026-12-01T11:00:00Z"
                      }
                    }
                  },
                  "replies": {
                    "comments": [
                      {
                        "id": "c_rep1",
                        "snippet": {
                          "authorDisplayName": "Replier",
                          "authorProfileImageUrl": "",
                          "textDisplay": "Düzdür",
                          "likeCount": 2,
                          "publishedAt": "2026-12-01T10:15:00Z",
                          "updatedAt": "2026-12-01T10:15:00Z"
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = YouTubeDataApiParser.parseCommentThreadsPage(json)
        assertEquals("API_NEXT", parsed.nextPageToken)
        assertEquals(1, parsed.comments.size)
        val top = parsed.comments[0]
        assertTrue(top.isEdited)
        assertEquals(1, top.replies.size)
        assertEquals("c_rep1", top.replies[0].id)
        assertEquals("PARENT::c_top", top.repliesNextPageToken)
    }

    @Test
    fun commentsUi_hidesTopicsAndTimedChipsWhenUnavailable() {
        val state = CommentsUiState(
            videoId = "vid1",
            selectedFilter = CommentFilter.TOP,
            commentsByFilter = mapOf(
                CommentFilter.TOP to listOf(
                    CommentModel(
                        id = "c1",
                        authorName = "User1",
                        authorAvatarUrl = "",
                        text = "Normal comment 0:7",
                        dateText = "1 gün əvvəl",
                        likeCountText = "10",
                        replyCount = 0,
                        isHearted = false,
                        isPinned = false,
                        isVerified = false
                    )
                )
            ),
            hasTopicsFilter = false,
            hasTimedFilter = false
        )

        composeRule.setContent {
            YouTubeGoTheme {
                CommentsSheetContent(
                    commentsState = state,
                    onSelectFilter = {},
                    onOpenTopic = {},
                    onCloseTopic = {},
                    onLoadMore = {},
                    onRetry = {},
                    onToggleReplies = {},
                    onLoadMoreReplies = {},
                    onSeekTimestampMs = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comments_filter_top").assertIsDisplayed()
        composeRule.onNodeWithTag("comments_filter_newest").assertIsDisplayed()
        composeRule.onAllNodesWithTag("comments_filter_topics").assertCountEquals(0)
        composeRule.onAllNodesWithTag("comments_filter_timed").assertCountEquals(0)
    }

    @Test
    fun commentsUi_rendersAll4ChipsTopicsDrilldownAndTimedBadge() {
        val topic = CommentTopicModel(
            id = "t1",
            title = "Klip və rəqs",
            summarySnippet = "Rəqslər çox enerjilidir",
            continuationToken = "IT_ANDR::T1"
        )
        val timedComment = CommentModel(
            id = "ct1",
            authorName = "TimedUser",
            authorAvatarUrl = "",
            text = "00:26 əsas hissə!",
            dateText = "2 saat əvvəl",
            likeCountText = "5",
            replyCount = 2,
            isHearted = false,
            isPinned = false,
            isVerified = false,
            isTimedComment = true,
            timedTimestampSeconds = 26L,
            timedTimestampText = "0:26"
        )

        var selectedFilterClicked: CommentFilter? = null
        var topicClicked: CommentTopicModel? = null
        var seekMs = -1L

        val stateTopics = CommentsUiState(
            videoId = "vid2",
            selectedFilter = CommentFilter.TOPICS,
            topics = listOf(topic),
            hasTopicsFilter = true,
            hasTimedFilter = true,
            timedContinuation = "IT_ANDR::TIMED",
            commentsByFilter = mapOf(CommentFilter.TIMED to listOf(timedComment))
        )

        composeRule.setContent {
            YouTubeGoTheme {
                CommentsSheetContent(
                    commentsState = stateTopics,
                    onSelectFilter = { selectedFilterClicked = it },
                    onOpenTopic = { topicClicked = it },
                    onCloseTopic = {},
                    onLoadMore = {},
                    onRetry = {},
                    onToggleReplies = {},
                    onLoadMoreReplies = {},
                    onSeekTimestampMs = { seekMs = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comments_filter_top").assertIsDisplayed()
        composeRule.onNodeWithTag("comments_filter_topics").assertIsDisplayed()
        composeRule.onNodeWithTag("comments_filter_timed").assertIsDisplayed()
        composeRule.onNodeWithTag("comments_filter_newest").assertIsDisplayed()
        composeRule.onNodeWithTag("comments_topics_disclaimer").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_topic_card_t1").performClick()
        assertEquals("t1", topicClicked?.id)

        composeRule.onNodeWithTag("comments_filter_timed").performClick()
        assertEquals(CommentFilter.TIMED, selectedFilterClicked)
    }

    @Test
    fun commentsUi_timedBadgeClickSeeksToTimestamp() {
        var seekMs = -1L
        val timedComment = CommentModel(
            id = "ct_seek",
            authorName = "Timer",
            authorAvatarUrl = "",
            text = "00:02:50 super hissə",
            dateText = "1 saat əvvəl",
            likeCountText = "3",
            replyCount = 0,
            isHearted = false,
            isPinned = false,
            isVerified = false,
            isTimedComment = true,
            timedTimestampSeconds = 170L,
            timedTimestampText = "2:50"
        )

        val state = CommentsUiState(
            videoId = "vid3",
            selectedFilter = CommentFilter.TIMED,
            hasTimedFilter = true,
            timedContinuation = "IT_ANDR::TIMED",
            commentsByFilter = mapOf(CommentFilter.TIMED to listOf(timedComment))
        )

        composeRule.setContent {
            YouTubeGoTheme {
                CommentsSheetContent(
                    commentsState = state,
                    onSelectFilter = {},
                    onOpenTopic = {},
                    onCloseTopic = {},
                    onLoadMore = {},
                    onRetry = {},
                    onToggleReplies = {},
                    onLoadMoreReplies = {},
                    onSeekTimestampMs = { seekMs = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timed_comment_badge_ct_seek").performClick()
        assertEquals(170_000L, seekMs)
    }
}
