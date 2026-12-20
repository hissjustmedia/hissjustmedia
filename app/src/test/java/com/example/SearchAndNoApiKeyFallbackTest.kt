package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.YouTubeDataApiParser
import com.example.data.api.YouTubeDataApiRepository
import com.example.data.extractor.SearchInnertubeHelper
import com.example.data.model.FeedEntry
import com.example.data.model.SearchFilter
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchAndNoApiKeyFallbackTest {

    @Test
    fun innertubeSearchParser_extractsChannelWithSwappedHandleAndVideoAndPlaylistAndSkipsUnrelatedShelf() {
        val sampleJson = """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "itemSectionRenderer": {
                            "contents": [
                              {
                                "channelRenderer": {
                                  "channelId": "UCKrK80OQbM3Hwk3JxtoAIqQ",
                                  "title": { "simpleText": "Hiss &amp; Friends" },
                                  "subscriberCountText": { "simpleText": "@hiss_official" },
                                  "videoCountText": { "simpleText": "185K subscribers" },
                                  "thumbnail": {
                                    "thumbnails": [
                                      { "url": "//yt3.googleusercontent.com/avatar=s176" }
                                    ]
                                  },
                                  "ownerBadges": [
                                    { "metadataBadgeRenderer": { "style": "BADGE_STYLE_TYPE_VERIFIED" } }
                                  ]
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "_GHCf380bZ0",
                                  "title": { "runs": [{ "text": "Hiss - Sayıram &amp; Best" }] },
                                  "ownerText": {
                                    "runs": [
                                      {
                                        "text": "Hiss &#39;Official&#39;",
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "UCKrK80OQbM3Hwk3JxtoAIqQ" }
                                        }
                                      }
                                    ]
                                  },
                                  "lengthText": { "simpleText": "3:45" },
                                  "viewCountText": { "simpleText": "1.2M views" },
                                  "publishedTimeText": { "simpleText": "2 months ago" },
                                  "thumbnail": {
                                    "thumbnails": [{ "url": "//i.ytimg.com/vi/_GHCf380bZ0/hqdefault.jpg" }]
                                  }
                                }
                              },
                              {
                                "playlistRenderer": {
                                  "playlistId": "PLtestPlaylist12345",
                                  "title": { "simpleText": "Best of Hiss &amp; Hits" },
                                  "longBylineText": { "runs": [{ "text": "Hiss Music" }] },
                                  "videoCount": "14",
                                  "thumbnails": [
                                    { "thumbnails": [{ "url": "https://i.ytimg.com/vi/_GHCf380bZ0/hqdefault.jpg" }] }
                                  ]
                                }
                              },
                              {
                                "lockupViewModel": {
                                  "contentId": "PLlockupPlaylist999",
                                  "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": { "content": "Alright - Album &amp; Live" },
                                      "metadata": {
                                        "contentMetadataViewModel": {
                                          "metadataRows": [
                                            { "metadataParts": [{ "text": { "content": "Playlist" } }] },
                                            { "metadataParts": [{ "text": { "content": "Hiss Official" } }] },
                                            { "metadataParts": [{ "text": { "content": "View full playlist" } }] }
                                          ]
                                        }
                                      }
                                    }
                                  },
                                  "contentImage": {
                                    "collectionThumbnailViewModel": {
                                      "primaryThumbnail": {
                                        "thumbnailViewModel": {
                                          "image": {
                                            "sources": [{ "url": "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg" }]
                                          },
                                          "overlays": [
                                            {
                                              "thumbnailOverlayBadgeViewModel": {
                                                "thumbnailBadges": [
                                                  { "thumbnailBadgeViewModel": { "text": "12 videos" } }
                                                ]
                                              }
                                            }
                                          ]
                                        }
                                      }
                                    }
                                  }
                                }
                              },
                              {
                                "lockupViewModel": {
                                  "contentId": "vidLockup11",
                                  "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": { "content": "Lockup Video &quot;Live&quot;" },
                                      "metadata": {
                                        "contentMetadataViewModel": {
                                          "metadataRows": [
                                            { "metadataParts": [{ "text": { "content": "Miro &amp; Hiss" } }] },
                                            {
                                              "metadataParts": [
                                                { "text": { "content": "450K views" } },
                                                { "text": { "content": "1 week ago" } }
                                              ]
                                            }
                                          ]
                                        }
                                      }
                                    }
                                  },
                                  "contentImage": {
                                    "thumbnailViewModel": {
                                      "image": {
                                        "sources": [{ "url": "https://i.ytimg.com/vi/vidLockup11/hqdefault.jpg" }]
                                      }
                                    }
                                  }
                                }
                              },
                              {
                                "shelfRenderer": {
                                  "title": { "simpleText": "People also watched" },
                                  "content": {
                                    "verticalListRenderer": {
                                      "items": [
                                        {
                                          "videoRenderer": {
                                            "videoId": "unrelated11",
                                            "title": { "simpleText": "Unrelated Suggestion Video" },
                                            "ownerText": { "runs": [{ "text": "Random Channel" }] },
                                            "lengthText": { "simpleText": "10:00" }
                                          }
                                        }
                                      ]
                                    }
                                  }
                                }
                              },
                              {
                                "reelShelfRenderer": {
                                  "title": { "simpleText": "Shorts" },
                                  "items": [
                                    {
                                      "shortsLockupViewModel": {
                                        "entityId": "shortId1234",
                                        "onTap": {
                                          "innertubeCommand": {
                                            "reelWatchEndpoint": { "videoId": "shortId1234" }
                                          }
                                        },
                                        "overlayMetadata": {
                                          "primaryText": { "content": "Hiss Shorts #1" },
                                          "secondaryText": { "content": "90K views" }
                                        },
                                        "thumbnail": {
                                          "sources": [{ "url": "https://i.ytimg.com/vi/shortId1234/oar2.jpg" }]
                                        }
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        },
                        {
                          "continuationItemRenderer": {
                            "continuationEndpoint": {
                              "continuationCommand": { "token": "NEXT_SEARCH_PAGE_TOKEN" }
                            }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val allPage = SearchInnertubeHelper.parseSearchJson(
            jsonText = sampleJson,
            filter = SearchFilter.ALL,
            languageCode = "az",
            pageKey = "test0"
        )

        assertTrue(allPage.hasMore)
        assertEquals("${SearchInnertubeHelper.TOKEN_PREFIX}NEXT_SEARCH_PAGE_TOKEN", allPage.nextPageToken)

        val channels = allPage.entries.filterIsInstance<FeedEntry.ChannelEntry>().map { it.channel }
        assertEquals(1, channels.size)
        assertEquals("Hiss & Friends", channels[0].name)
        assertEquals("@hiss_official", channels[0].handle)
        assertEquals(185_000L, channels[0].subscriberCount)
        assertEquals(com.example.data.model.AzFormatters.formatSubscribers(185_000L, "az"), channels[0].subscriberCountText)
        assertEquals("https://yt3.googleusercontent.com/avatar=s176", channels[0].avatarUrl)
        assertTrue(channels[0].isVerified)

        val playlists = allPage.entries.filterIsInstance<FeedEntry.PlaylistEntry>().map { it.playlist }
        assertEquals(2, playlists.size)
        assertEquals("Best of Hiss & Hits", playlists[0].title)
        assertEquals("Hiss Music", playlists[0].uploaderName)
        assertEquals("Alright - Album & Live", playlists[1].title)
        assertEquals("Hiss Official", playlists[1].uploaderName)
        assertEquals(12L, playlists[1].streamCount)

        val videos = allPage.entries.filterIsInstance<FeedEntry.VideoEntry>().map { it.video }
        assertEquals(2, videos.size)
        assertFalse(videos.any { it.id == "unrelated11" })
        assertEquals("Hiss - Sayıram & Best", videos[0].title)
        assertEquals("Hiss 'Official'", videos[0].channelName)
        assertEquals("https://i.ytimg.com/vi/_GHCf380bZ0/hqdefault.jpg", videos[0].thumbnailUrl)
        assertEquals("Lockup Video \"Live\"", videos[1].title)
        assertEquals("Miro & Hiss", videos[1].channelName)

        val shelves = allPage.entries.filterIsInstance<FeedEntry.ShortsShelfEntry>()
        assertEquals(1, shelves.size)
        assertEquals("shortId1234", shelves[0].shorts.first().id)

        val shortsPage = SearchInnertubeHelper.parseSearchJson(
            jsonText = sampleJson,
            filter = SearchFilter.SHORTS,
            languageCode = "az",
            pageKey = "test_shorts"
        )
        val directShorts = shortsPage.entries.filterIsInstance<FeedEntry.VideoEntry>().map { it.video }
        assertEquals(1, directShorts.size)
        assertEquals("shortId1234", directShorts[0].id)
        assertTrue(directShorts[0].isShort)
    }

    @Test
    fun dataApiParser_unescapesHtmlAndUsesChannelSnippetTitle() {
        val searchJson = """
            {
              "nextPageToken": "CAoQAA",
              "items": [
                {
                  "id": { "kind": "youtube#channel", "channelId": "UCchan123" },
                  "snippet": {
                    "title": "Röya &amp; Band",
                    "channelTitle": "Old Title",
                    "thumbnails": {
                      "high": { "url": "//yt3.googleusercontent.com/roya.jpg" }
                    }
                  }
                },
                {
                  "id": { "kind": "youtube#playlist", "playlistId": "PLplay123" },
                  "snippet": {
                    "title": "Hits &amp; Classics &#39;26",
                    "channelTitle": "Röya Official &amp; Co",
                    "thumbnails": {
                      "medium": { "url": "https://i.ytimg.com/vi/abc12345678/mqdefault.jpg" }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = YouTubeDataApiParser.parseSearchResponse(searchJson)
        assertEquals("CAoQAA", parsed.nextPageToken)
        assertEquals(1, parsed.channels.size)
        assertEquals("Röya & Band", parsed.channels[0].name)
        assertEquals("https://yt3.googleusercontent.com/roya.jpg", parsed.channels[0].avatarUrl)

        assertEquals(1, parsed.playlists.size)
        assertEquals("Hits & Classics '26", parsed.playlists[0].title)
        assertEquals("Röya Official & Co", parsed.playlists[0].uploaderName)
    }

    @Test
    fun repositoryWithoutApiKey_neverThrowsMissingKeyErrors() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = YouTubeDataApiRepository(context, OkHttpClient())

        val metaResult = repo.fetchVideoMetadataBatch(listOf("abc12345678"))
        assertTrue(metaResult.isSuccess)
        assertTrue(metaResult.getOrThrow().isEmpty())

        val blankSearch = repo.search("", SearchFilter.ALL, "AZ")
        assertTrue(blankSearch.isSuccess)
        assertTrue(blankSearch.getOrThrow().entries.isEmpty())

        val blankReplies = repo.fetchCommentReplies("")
        assertTrue(blankReplies.isSuccess)
        assertTrue(blankReplies.getOrThrow().comments.isEmpty())
    }

    @Test
    fun trendingParsers_handleGridVideoRendererChartLockupAndNextDateFormats() {
        // 1. FEhype_leaderboard / Gaming gridVideoRenderer (channelThumbnail + thumbnailOverlays duration)
        val gridJson = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "richGridRenderer": {
                            "contents": [
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "gridVideoRenderer": {
                                      "videoId": "hypeVid1234",
                                      "title": { "simpleText": "Hyped Creator Video" },
                                      "shortBylineText": {
                                        "runs": [
                                          {
                                            "text": "Az Creator",
                                            "navigationEndpoint": {
                                              "browseEndpoint": { "browseId": "UCazCreator1234567890" }
                                            }
                                          }
                                        ]
                                      },
                                      "channelThumbnail": {
                                        "thumbnails": [{ "url": "//yt3.ggpht.com/az_avatar.jpg" }]
                                      },
                                      "thumbnail": {
                                        "thumbnails": [{ "url": "https://i.ytimg.com/vi/hypeVid1234/hqdefault.jpg" }]
                                      },
                                      "thumbnailOverlays": [
                                        {
                                          "thumbnailOverlayTimeStatusRenderer": {
                                            "text": { "simpleText": "12:34" }
                                          }
                                        }
                                      ],
                                      "viewCountText": { "simpleText": "173K views" },
                                      "publishedTimeText": { "simpleText": "2 days ago" }
                                    }
                                  }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val parsedGrid = SearchInnertubeHelper.parseSearchJson(
            jsonText = gridJson,
            filter = SearchFilter.VIDEOS,
            languageCode = "az",
            pageKey = "trend_test"
        )
        val gridVideos = parsedGrid.entries.filterIsInstance<FeedEntry.VideoEntry>().map { it.video }
        assertEquals(1, gridVideos.size)
        assertEquals("hypeVid1234", gridVideos[0].id)
        assertEquals("Az Creator", gridVideos[0].channelName)
        assertEquals("https://yt3.ggpht.com/az_avatar.jpg", gridVideos[0].channelAvatarUrl)
        assertEquals("12:34", gridVideos[0].durationText)
        assertEquals(754L, gridVideos[0].durationSeconds)
        assertEquals(173_000L, gridVideos[0].viewCount)
        assertEquals("173K baxış", gridVideos[0].viewCountText)
        assertEquals("2 gün əvvəl", gridVideos[0].uploadDateText)

        // 2. FEmusic_charts playlist ID extraction priority
        val chartsJson = """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicCarouselShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "VLOLAK5uy_trending20" }
                                        }
                                      }
                                    },
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "VLPL4fGSI1pDJnDailyTop" }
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
              }
            }
        """.trimIndent()
        val chartIds = SearchInnertubeHelper.extractMusicChartPlaylistIds(chartsJson)
        assertEquals(listOf("PL4fGSI1pDJnDailyTop", "OLAK5uy_trending20"), chartIds)

        // 3. GlobalMusicChartRepository lockupViewModel parser with avatarStackViewModel & AUDIO_BADGE
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dataRepo = YouTubeDataApiRepository(context, OkHttpClient())
        val chartRepo = com.example.data.api.GlobalMusicChartRepository(
            dataApiRepository = dataRepo,
            newPipeRepository = com.example.data.extractor.NewPipeRepository(),
            httpClient = OkHttpClient()
        )
        val playlistLockupJson = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "richGridRenderer": {
                            "contents": [
                              {
                                "lockupViewModel": {
                                  "contentId": "musicVid123",
                                  "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": { "content": "Hit Song (Official Video)" },
                                      "image": {
                                        "avatarStackViewModel": {
                                          "avatars": [
                                            {
                                              "avatarViewModel": {
                                                "image": {
                                                  "sources": [{ "url": "//yt3.ggpht.com/artist_stack.jpg" }]
                                                }
                                              }
                                            }
                                          ]
                                        }
                                      },
                                      "metadata": {
                                        "contentMetadataViewModel": {
                                          "metadataRows": [
                                            {
                                              "metadataParts": [
                                                { "text": { "content": "Artist Star", "attachment": "AUDIO_BADGE" } }
                                              ]
                                            },
                                            {
                                              "metadataParts": [
                                                { "text": { "content": "1.5B views" } },
                                                { "text": { "content": "6 months ago" } }
                                              ]
                                            }
                                          ]
                                        }
                                      }
                                    }
                                  },
                                  "contentImage": {
                                    "thumbnailViewModel": {
                                      "image": {
                                        "sources": [{ "url": "https://i.ytimg.com/vi/musicVid123/hqdefault.jpg" }]
                                      },
                                      "overlays": [
                                        {
                                          "thumbnailOverlayBadgeViewModel": {
                                            "thumbnailBadges": [
                                              { "thumbnailBadgeViewModel": { "text": "3:35" } }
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
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val (chartVideos, _) = chartRepo.parsePlaylistViaInnertubeJson(playlistLockupJson)
        assertEquals(1, chartVideos.size)
        assertEquals("musicVid123", chartVideos[0].id)
        assertEquals("https://yt3.ggpht.com/artist_stack.jpg", chartVideos[0].channelAvatarUrl)
        assertEquals(1_500_000_000L, chartVideos[0].viewCount)
        assertEquals("1,5 mlrd baxış", chartVideos[0].viewCountText)
        assertEquals("6 ay əvvəl", chartVideos[0].uploadDateText)
        assertTrue(chartVideos[0].isOfficialArtistChannel)
        assertTrue(chartVideos[0].isMusicVideo)

        // 4. AzFormatters /next dateText parsing ("Dec 13, 2026")
        val nowDec19 = java.time.Instant.parse("2026-12-19T12:00:00Z").toEpochMilli()
        assertEquals(
            "6 gün əvvəl",
            com.example.data.model.AzFormatters.formatRelativeDate("Dec 13, 2026", nowMs = nowDec19, languageCode = "az")
        )
        assertEquals(
            "6 gün əvvəl",
            com.example.data.model.AzFormatters.formatRelativeDate("Premiered Dec 13, 2026", nowMs = nowDec19, languageCode = "az")
        )
    }
}
