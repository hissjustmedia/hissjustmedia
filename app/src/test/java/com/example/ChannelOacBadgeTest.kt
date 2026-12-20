package com.example

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.ui.components.ChannelBadgeIcon
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.YouTubeGoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChannelOacBadgeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun oacBadgeRendersOnlyWhenIsOfficialArtistChannelIsTrue() {
        composeRule.setContent {
            YouTubeGoTheme(themeMode = AppThemeMode.LIGHT) {
                Row {
                    ChannelBadgeIcon(
                        isOfficialArtistChannel = true,
                        isVerified = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("oac_verified_badge").assertIsDisplayed()
    }

    @Test
    fun oacBadgeDoesNotRenderForRegularOrVerifiedNonOacChannel() {
        composeRule.setContent {
            YouTubeGoTheme(themeMode = AppThemeMode.DARK) {
                Row {
                    ChannelBadgeIcon(
                        isOfficialArtistChannel = false,
                        isVerified = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("oac_verified_badge").assertDoesNotExist()
    }
}
