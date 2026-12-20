package com.example.ui.screens.shorts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Transparent top overlay tab bar placed above the Shorts video under the status bar.
 * Left-to-right order: LIVE TV icon, İcma, İzləyir, Sizin üçün, Search icon.
 */
@Composable
fun ShortsTopTabs(
    selectedTab: ShortsTopTab,
    onSelectTab: (ShortsTopTab) -> Unit,
    onOpenLive: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("shorts_top_tabs"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onOpenLive,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("shorts_top_live_button")
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_live_tv),
                contentDescription = "Canlı",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShortsTopTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val tag = when (tab) {
                    ShortsTopTab.COMMUNITY -> "shorts_tab_community"
                    ShortsTopTab.FOLLOWING -> "shorts_tab_following"
                    ShortsTopTab.FOR_YOU -> "shorts_tab_for_you"
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectTab(tab) }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag(tag)
                ) {
                    Text(
                        text = tab.labelAz,
                        style = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.65f),
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.55f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 4f
                            )
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) Color.White else Color.Transparent)
                    )
                }
            }
        }

        IconButton(
            onClick = onOpenSearch,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("shorts_top_search_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Axtarış",
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
