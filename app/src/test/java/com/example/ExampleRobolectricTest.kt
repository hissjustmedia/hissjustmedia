package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ui.navigation.ExploreCategory
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("YouTube Go", appName)
  }

  @Test
  fun `mainActivity launches and displays home screen and updated 5-tab nav bar`() {
    assertEquals(
      listOf("nav_home", "nav_shorts", "nav_posts", "nav_subscriptions", "nav_you"),
      com.example.ui.navigation.TopTab.entries.map { it.testTag }
    )
    assertEquals(R.drawable.ic_nav_posts, com.example.ui.navigation.TopTab.POSTS.customIconRes)
    assertEquals("İzlənilənlər", com.example.ui.navigation.TopTab.SUBSCRIPTIONS.labelAz)
    assertEquals(R.drawable.ic_nav_following, com.example.ui.navigation.TopTab.SUBSCRIPTIONS.customIconRes)

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_search_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_explore_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_filter_all").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_home").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_shorts").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_posts").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_subscriptions").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_you").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_music").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_trending").assertDoesNotExist()

    composeTestRule.onNodeWithTag("nav_posts").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("posts_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_subscriptions").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("subscriptions_screen").assertIsDisplayed()
  }

  @Test
  fun `explore drawer lists all 10 categories in order uses custom icons and navigates active categories`() {
    val expectedOrder = listOf(
      "Trending", "Charts", "Music", "Hype", "Films",
      "Live", "Gaming", "Sports", "News", "Podcast"
    )
    assertEquals(expectedOrder, ExploreCategory.entries.map { it.label })
    assertEquals(R.drawable.ic_explore_charts, ExploreCategory.CHARTS.drawableRes)
    assertEquals(R.drawable.ic_explore_hype, ExploreCategory.HYPE.drawableRes)
    assertEquals(R.drawable.ic_explore_gaming, ExploreCategory.GAMING.drawableRes)

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_explore_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("explore_drawer").assertIsDisplayed()
    ExploreCategory.entries.forEach { category ->
      val node = composeTestRule.onNodeWithTag(category.testTag)
      node.performScrollTo()
      node.assertIsDisplayed()
      if (category.isEnabled) {
        node.assertIsEnabled()
      } else {
        node.assertIsNotEnabled()
      }
    }

    composeTestRule.onNodeWithTag("explore_item_trending").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    val backBounds = composeTestRule.onNodeWithTag("trending_back_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    val titleRowBounds = composeTestRule.onNodeWithTag("trending_title_row").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    org.junit.Assert.assertTrue(
      "Trend logo and title row should be below the back arrow",
      titleRowBounds.top >= backBounds.bottom
    )
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Trenddə olan", context.getString(R.string.nav_trending))
    val azStrings = com.example.ui.theme.AppStrings.forLanguage("az")
    assertEquals("Trenddə olan", azStrings.navTrending)
    assertEquals("Trend videolar", azStrings.trendingVideosHeading())
    assertEquals(60_000L, com.example.ui.screens.trending.TrendingViewModel.AUTO_REFRESH_INTERVAL_MS)

    composeTestRule.onNodeWithTag("trending_animated_logo").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_header_title").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_tv_connect_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_search_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_more_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_tab_now").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_tab_music").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_tab_games").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_tab_movies").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trending_pager").assertIsDisplayed()
    // Bottom navigation bar must be completely hidden while inside Trends
    composeTestRule.onNodeWithTag("nav_home").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_shorts").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_posts").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_subscriptions").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_you").assertDoesNotExist()

    composeTestRule.onNodeWithTag("trending_back_button").performClick()
    composeTestRule.waitForIdle()
    // Bottom navigation bar must automatically return after leaving Trends
    composeTestRule.onNodeWithTag("nav_home").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_subscriptions").assertIsDisplayed()

    composeTestRule.onNodeWithTag("home_explore_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("explore_item_music").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("music_back_button").assertIsDisplayed()
  }

  @Test
  fun `youtube data api oac hint parser separates music artists from topic and gaming channels`() {
    val sampleJson = """
      {
        "items": [
          {
            "id": "UCartist12345678901234",
            "snippet": { "title": "Hiss", "description": "Official channel" },
            "topicDetails": { "topicCategories": ["https://en.wikipedia.org/wiki/Music", "https://en.wikipedia.org/wiki/Pop_music"] }
          },
          {
            "id": "UCtopic123456789012345",
            "snippet": { "title": "Hiss - Topic", "description": "Auto-generated by YouTube" },
            "topicDetails": { "topicCategories": ["https://en.wikipedia.org/wiki/Music"] }
          },
          {
            "id": "UCgaming12345678901234",
            "snippet": { "title": "GameZone", "description": "Gameplay" },
            "topicDetails": { "topicCategories": ["https://en.wikipedia.org/wiki/Video_game_culture"] }
          }
        ]
      }
    """.trimIndent()
    val hints = com.example.data.api.YouTubeDataApiParser.parseChannelOacHints(sampleJson)
    org.junit.Assert.assertFalse(hints["UCartist12345678901234"]!!.isAutoGeneratedTopic)
    org.junit.Assert.assertTrue(hints["UCartist12345678901234"]!!.hasMusicTopic)
    org.junit.Assert.assertTrue(hints["UCtopic123456789012345"]!!.isAutoGeneratedTopic)
    org.junit.Assert.assertTrue(hints["UCgaming12345678901234"]!!.hasMusicTopic.not())
  }

  @Test
  fun `background playback service and notification metadata are properly configured`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val serviceIntent = android.content.Intent("androidx.media3.session.MediaSessionService")
      .setPackage(context.packageName)
    val resolved = context.packageManager.queryIntentServices(serviceIntent, 0)
    org.junit.Assert.assertTrue(
      "YouTubePlaybackService should be discoverable via MediaSessionService intent",
      resolved.any { it.serviceInfo.name.endsWith("YouTubePlaybackService") }
    )

    val sampleStream = com.example.data.model.StreamPlaybackData(
      videoId = "abc12345678",
      url = "https://www.youtube.com/watch?v=abc12345678",
      title = "Bakı Gecələri",
      description = "Music",
      channelName = "Hiss - Topic",
      channelUrl = "",
      channelAvatarUrl = "",
      isChannelVerified = true,
      subscriberCount = 1000L,
      viewCount = 50000L,
      likeCount = 2000L,
      uploadDateText = "2 gün əvvəl",
      durationSeconds = 200L,
      thumbnailUrl = "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg",
      isLive = false,
      isShort = false,
      muxedStreams = emptyList(),
      videoOnlyStreams = emptyList(),
      audioStreams = emptyList(),
      hlsUrl = null,
      dashMpdUrl = null,
      relatedVideos = emptyList()
    )
    val metadata = com.example.player.MediaSourceHelper.buildMediaMetadata(sampleStream)
    assertEquals("Bakı Gecələri", metadata.title.toString())
    assertEquals("Hiss - Topic", metadata.artist.toString())
    assertEquals("https://i.ytimg.com/vi/abc12345678/hqdefault.jpg", metadata.artworkUri.toString())
  }
}

