package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
class AuthAndProfileTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `you tab opens fullscreen in-app google browser on login click and supports guest mode and library`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_you").performClick()
        composeTestRule.waitForIdle()

        // Signed-out Login UI is visible with "Google hesabı ilə daxil ol"
        composeTestRule.onNodeWithTag("you_login_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("you_google_signin_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Google hesabı ilə daxil ol").assertIsDisplayed()
        composeTestRule.onNodeWithTag("you_guest_mode_button").performScrollTo().assertIsDisplayed()

        // Clicking Google sign-in opens the fullscreen Chrome-free in-app WebView browser
        composeTestRule.onNodeWithTag("you_google_signin_button").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("google_auth_webview_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("google_auth_webview_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_webview_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_webview_close_button").assertIsDisplayed()

        // Closing the in-app browser returns cleanly to "Siz" login screen
        composeTestRule.onNodeWithTag("auth_webview_close_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("you_login_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("you_login_card").assertIsDisplayed()

        // Guest mode transitions smoothly into Personal Profile with expected sections
        composeTestRule.onNodeWithTag("you_guest_mode_button").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("you_profile_header_card").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("you_profile_header_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("you_profile_name").assertIsDisplayed()
        composeTestRule.onNodeWithTag("you_settings_button").assertIsDisplayed()
        listOf(
            "you_section_history",
            "you_section_playlists"
        ).forEach { tag ->
            composeTestRule.onNodeWithTag("you_profile_list").performScrollToNode(hasTestTag(tag))
            composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
        }

        // Open Tarixçə and verify back navigation
        composeTestRule.onNodeWithTag("you_profile_list").performScrollToNode(hasTestTag("you_section_history"))
        composeTestRule.onNodeWithTag("you_section_history").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("watch_history_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("watch_history_screen_back_button").performClick()
        composeTestRule.waitForIdle()

        // Open Pleylistlər, create a real playlist in Room, verify it renders, and navigate back
        composeTestRule.onNodeWithTag("you_profile_list").performScrollToNode(hasTestTag("you_section_playlists"))
        composeTestRule.onNodeWithTag("you_section_playlists").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("user_playlists_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_playlist_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("new_playlist_name_input").performTextInput("Mənim Musiqilərim")
        composeTestRule.onNodeWithTag("confirm_create_playlist_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("user_playlists_screen").fetchSemanticsNodes().isNotEmpty() &&
                composeTestRule.onAllNodes(hasText("Mənim Musiqilərim")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Mənim Musiqilərim").assertIsDisplayed()
        composeTestRule.onNodeWithTag("user_playlists_screen_back_button").performClick()
        composeTestRule.waitForIdle()

        // Sign out of Guest mode returns cleanly to Login UI
        composeTestRule.onNodeWithTag("you_profile_list").performScrollToNode(hasTestTag("you_profile_header_card"))
        composeTestRule.onNodeWithTag("you_sign_out_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("you_login_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("you_login_card").assertIsDisplayed()
    }
}
