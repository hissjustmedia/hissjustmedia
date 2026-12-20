package com.example

import com.example.data.extractor.LiveChatInnertubeHelper
import com.example.data.model.LiveChatMode
import com.example.data.model.LiveChatUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveChatParserTest {

    @Test
    fun parseAvailability_returnsNoneWhenNoLiveChatRenderer() {
        val raw = """{ "contents": { "twoColumnWatchNextResults": {} } }"""
        val avail = LiveChatInnertubeHelper.parseAvailabilityFromNextResponse(raw)
        assertEquals(LiveChatMode.NONE, avail.mode)
        assertFalse(avail.isReplay)
    }

    @Test
    fun parseAvailability_detectsReplayAndFilterContinuations() {
        val raw = """
            {
              "contents": {
                "twoColumnWatchNextResults": {
                  "conversationBar": {
                    "liveChatRenderer": {
                      "isReplay": true,
                      "continuations": [
                        { "reloadContinuationData": { "continuation": "INIT_REPLAY_TOK" } }
                      ],
                      "header": {
                        "liveChatHeaderRenderer": {
                          "viewSelector": {
                            "sortFilterSubMenuRenderer": {
                              "subMenuItems": [
                                {
                                  "title": "Top chat replay",
                                  "continuation": { "reloadContinuationData": { "continuation": "TOP_TOK" } }
                                },
                                {
                                  "title": "Live chat replay",
                                  "continuation": { "reloadContinuationData": { "continuation": "ALL_TOK" } }
                                }
                              ]
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val avail = LiveChatInnertubeHelper.parseAvailabilityFromNextResponse(raw)
        assertEquals(LiveChatMode.REPLAY, avail.mode)
        assertTrue(avail.isReplay)
        assertEquals("INIT_REPLAY_TOK", avail.initialContinuation)
        assertEquals("TOP_TOK", avail.topContinuation)
        assertEquals("ALL_TOK", avail.allContinuation)
    }

    @Test
    fun parseLiveChatPage_parsesReplayMessagesAndSendParams() {
        val raw = """
            {
              "continuationContents": {
                "liveChatContinuation": {
                  "actions": [
                    {
                      "replayChatItemAction": {
                        "actions": [
                          {
                            "addChatItemAction": {
                              "item": {
                                "liveChatTextMessageRenderer": {
                                  "id": "msg_1",
                                  "authorName": { "simpleText": "@nvayzs" },
                                  "authorExternalChannelId": "UCabc",
                                  "authorPhoto": {
                                    "thumbnails": [
                                      { "url": "https://example.com/avatar.jpg" }
                                    ]
                                  },
                                  "message": {
                                    "runs": [
                                      { "text": "Partlayis gelir " },
                                      { "emoji": { "emojiId": "🔥", "isCustomEmoji": false } }
                                    ]
                                  },
                                  "authorBadges": [
                                    { "liveChatAuthorBadgeRenderer": { "icon": { "iconType": "OWNER" } } }
                                  ],
                                  "timestampUsec": "1730000000000000"
                                }
                              }
                            }
                          }
                        ]
                      }
                    }
                  ],
                  "continuations": [
                    {
                      "timedContinuationData": {
                        "continuation": "NEXT_TOK",
                        "timeoutMs": 5000
                      }
                    }
                  ],
                  "actionPanel": {
                    "liveChatMessageInputRenderer": {
                      "sendButton": {
                        "buttonRenderer": {
                          "serviceEndpoint": {
                            "sendLiveChatMessageEndpoint": {
                              "params": "SEND_PARAM_123"
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val page = LiveChatInnertubeHelper.parseLiveChatPageResponse(raw)
        assertEquals(1, page.messages.size)
        val msg = page.messages.first()
        assertEquals("msg_1", msg.id)
        assertEquals("@nvayzs", msg.authorName)
        assertEquals("https://example.com/avatar.jpg", msg.authorAvatarUrl)
        assertEquals("Partlayis gelir 🔥", msg.text)
        assertTrue(msg.isOwner)
        assertEquals("NEXT_TOK", page.nextContinuation)
        assertEquals(5000L, page.pollingIntervalMs)
        assertEquals("SEND_PARAM_123", page.sendMessageParams)
        assertNotNull(LiveChatUiState(mode = LiveChatMode.REPLAY).titleAz)
        assertEquals("Canlı söhbətin oxudulması", LiveChatUiState(mode = LiveChatMode.REPLAY).titleAz)
        assertEquals("Canlı söhbət", LiveChatUiState(mode = LiveChatMode.ACTIVE).titleAz)
    }
}
