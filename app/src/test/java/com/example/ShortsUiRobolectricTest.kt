package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.VideoItem
import com.example.ui.components.GlassSearchShortsShelfSection
import com.example.ui.screens.shorts.PendingShortsLaunchHolder
import com.example.ui.theme.YouTubeGoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShortsUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleShort(id: String, title: String, channel: String, views: String, date: String) = VideoItem(
        id = id,
        url = "https://www.youtube.com/shorts/$id",
        title = title,
        channelName = channel,
        channelUrl = "https://www.youtube.com/channel/UC$id",
        channelAvatarUrl = "",
        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        viewCount = 278_000L,
        viewCountText = views,
        uploadDateText = date,
        durationSeconds = 32L,
        durationText = "0:32",
        isShort = true,
        aspectRatio = 9f / 16f
    )

    @Test
    fun twoColumnShortsShelf_displaysChannelViewsDateAndRoutesClickedShort() {
        val short1 = sampleShort("s1", "#Hiss #Best", "Hissjust", "278K baxış", "1 il əvvəl")
        val short2 = sampleShort("s2", "#Hiss #TheBest", "ATV Music", "356K baxış", "1 il əvvəl")
        var openedId: String? = null

        composeRule.setContent {
            YouTubeGoTheme {
                GlassSearchShortsShelfSection(
                    shorts = listOf(short1, short2),
                    onOpenShort = { openedId = it.id }
                )
            }
        }

        composeRule.onNodeWithTag("search_shorts_shelf").assertIsDisplayed()
        composeRule.onNodeWithTag("search_short_card_s1").assertIsDisplayed()
        composeRule.onNodeWithTag("search_short_card_s2").assertIsDisplayed()
        composeRule.onNodeWithTag("short_grid_more_s1").assertIsDisplayed()
        composeRule.onNodeWithText("Hissjust").assertIsDisplayed()
        composeRule.onNodeWithText("278K baxış • 1 il əvvəl").assertIsDisplayed()

        composeRule.onNodeWithTag("search_short_card_s2").performClick()
        assertEquals("s2", openedId)
    }

    @Test
    fun pendingShortsLaunchHolder_transfersQueueAndClearsAfterConsume() {
        val s1 = sampleShort("a1", "Short 1", "Chan 1", "10K baxış", "1 gün əvvəl")
        val s2 = sampleShort("a2", "Short 2", "Chan 2", "20K baxış", "2 gün əvvəl")

        val nonce = PendingShortsLaunchHolder.set(s1, listOf(s1, s2))
        assertNull(PendingShortsLaunchHolder.consume(nonce + 99L))

        val consumed = PendingShortsLaunchHolder.consume(nonce)
        assertNotNull(consumed)
        assertEquals("a1", consumed?.initialVideo?.id)
        assertEquals(listOf("a1", "a2"), consumed?.queue?.map { it.id })
        assertNull(PendingShortsLaunchHolder.consume(nonce))
    }
}
