package com.example.ui.screens.you

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.example.ui.icons.automirrored.filled.Logout
import com.example.ui.icons.automirrored.filled.PlaylistPlay
import com.example.ui.icons.automirrored.outlined.Login
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.DeleteOutline
import com.example.ui.icons.filled.ErrorOutline
import com.example.ui.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import com.example.ui.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbUp
import com.example.ui.icons.filled.VerifiedUser
import com.example.ui.icons.outlined.NotificationsNone
import com.example.ui.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Settings
import com.example.ui.icons.outlined.SwitchAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.auth.AuthMode
import com.example.auth.AuthSessionState
import com.example.data.local.LikedVideoEntity
import com.example.data.local.SavedPlaylistEntity
import com.example.data.local.UserPlaylistEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.VideoItem
import com.example.data.remote.RemoteAction
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.OfficialApkUpdateBanner
import com.example.ui.components.RemoteBannerCard
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.LocalRemoteConfigSnapshot

@Composable
fun YouScreen(
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenLikedVideos: () -> Unit = {},
    onOpenPlaylists: () -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
    onOpenMovies: () -> Unit = {},
    onOpenChannel: (String) -> Unit = {},
    onOpenRemotePlaylist: (String) -> Unit = {},
    onOpenGoogleLogin: (switchAccount: Boolean) -> Unit = {},
    onPlayVideo: (VideoItem) -> Unit = {},
    onRemoteAction: (RemoteAction) -> Unit = {},
    onDismissBanner: (String) -> Unit = {},
    bottomContentPadding: Dp,
    viewModel: YouViewModel = viewModel()
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val remoteSnapshot = LocalRemoteConfigSnapshot.current
    val remoteConfig = remoteSnapshot.config
    val context = LocalContext.current

    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val likedVideos by viewModel.likedVideos.collectAsStateWithLifecycle()
    val userPlaylists by viewModel.userPlaylists.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val isSigningIn by viewModel.isSigningIn.collectAsStateWithLifecycle()
    val authErrorMessage by viewModel.authErrorMessage.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()

    val youTopBanners = remember(remoteConfig.sections.youBanners, remoteSnapshot.dismissedBannerIds) {
        remoteConfig.sections.youBanners
            .filter { it.visible && it.placement == "you_top" && it.id !in remoteSnapshot.dismissedBannerIds }
            .sortedBy { it.order }
    }

    var showSignOutDialog by remember { mutableStateOf(false) }
    var showAccountInfoDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top-right clean YouTube action bar: Notifications, Search, Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = { showNotificationsDialog = true },
                    modifier = Modifier.testTag("you_notifications_button")
                ) {
                    Icon(
                        imageVector = if (notificationsEnabled) {
                            Icons.Outlined.NotificationsNone
                        } else {
                            Icons.Filled.Notifications
                        },
                        contentDescription = strings.notificationsTitle,
                        tint = glass.textPrimary
                    )
                }
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("you_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = strings.search,
                        tint = glass.textPrimary
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("you_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = strings.settings,
                        tint = glass.textPrimary
                    )
                }
            }

            AnimatedContent(
                targetState = authState.mode,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(160))
                },
                label = "you_auth_mode_transition",
                modifier = Modifier.fillMaxSize()
            ) { mode ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("you_profile_list"),
                    contentPadding = PaddingValues(bottom = bottomContentPadding + 20.dp)
                ) {
                    if (remoteConfig.apkUpdate.latestVersionCode > BuildConfig.VERSION_CODE) {
                        item(key = "you_apk_update_banner") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                OfficialApkUpdateBanner(
                                    apkUpdate = remoteConfig.apkUpdate,
                                    currentVersionCode = BuildConfig.VERSION_CODE,
                                    onOpenOfficialUpdateUrl = { url ->
                                        onRemoteAction(RemoteAction(type = "open_apk_update", target = url))
                                    }
                                )
                            }
                        }
                    }

                    items(
                        items = youTopBanners,
                        key = { "you_banner_${it.id}" }
                    ) { banner ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            RemoteBannerCard(
                                banner = banner,
                                onAction = onRemoteAction,
                                onDismiss = if (banner.dismissible) {
                                    { onDismissBanner(banner.id) }
                                } else null
                            )
                        }
                    }

                    if (mode == AuthMode.SIGNED_OUT) {
                        item(key = "you_login_card") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                YouLoginCard(
                                    isSigningIn = isSigningIn,
                                    errorMessage = authErrorMessage,
                                    onSignInWithGoogle = { onOpenGoogleLogin(false) },
                                    onContinueAsGuest = { viewModel.continueAsGuest() },
                                    onDismissError = { viewModel.clearAuthError() }
                                )
                            }
                        }
                    } else {
                        // 1. Clean YouTube-style profile header (Avatar, Name, @handle • Kanala baxın ›)
                        item(key = "you_profile_header") {
                            YouCleanProfileHeader(
                                authState = authState,
                                authErrorMessage = authErrorMessage,
                                onViewChannel = {
                                    val handle = authState.profile?.channelHandle
                                        ?.trim()
                                        ?.takeIf { it.startsWith("@") }
                                    if (handle != null) {
                                        onOpenChannel("https://www.youtube.com/$handle")
                                    } else {
                                        showAccountInfoDialog = true
                                    }
                                },
                                onDismissError = { viewModel.clearAuthError() }
                            )
                        }

                        // 2. Horizontal action pill row (Hesablar arasında keçid edin, Google Hesabı, Hesabdan çıxış)
                        item(key = "you_account_pills") {
                            YouAccountActionPillsRow(
                                authState = authState,
                                isSigningIn = isSigningIn,
                                onSwitchOrSignInGoogle = {
                                    onOpenGoogleLogin(authState.mode == AuthMode.GOOGLE)
                                },
                                onOpenGoogleAccountInfo = { showAccountInfoDialog = true },
                                onRequestSignOut = {
                                    if (authState.mode == AuthMode.GOOGLE) {
                                        showSignOutDialog = true
                                    } else {
                                        viewModel.signOut(context)
                                    }
                                }
                            )
                        }

                        // 3. Tarixçə horizontal shelf
                        item(key = "you_history_shelf") {
                            YouHistoryShelf(
                                items = watchHistory.take(15),
                                onSeeAll = onOpenHistory,
                                onPlayVideo = { entity -> onPlayVideo(entity.toVideoItem()) },
                                onRemoveItem = { videoId -> viewModel.removeHistoryItem(videoId) }
                            )
                        }

                        // 4. Pleylistlər horizontal shelf (+ button to create new playlist)
                        item(key = "you_playlists_shelf") {
                            YouPlaylistsShelf(
                                likedVideos = likedVideos,
                                userPlaylists = userPlaylists,
                                savedPlaylists = savedPlaylists,
                                onSeeAll = onOpenPlaylists,
                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                onOpenLikedVideos = onOpenLikedVideos,
                                onOpenUserPlaylists = onOpenPlaylists,
                                onOpenRemotePlaylist = onOpenRemotePlaylist
                            )
                        }

                        item(key = "you_menu_divider_mid") {
                            HorizontalDivider(
                                color = glass.glassBorderBottom.copy(alpha = 0.45f),
                                thickness = 0.7.dp,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        statusMessage?.let { msg ->
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = bottomContentPadding + 12.dp),
                action = {
                    TextButton(onClick = { viewModel.clearStatusMessage() }) {
                        Text(strings.close)
                    }
                }
            ) {
                Text(msg)
            }
        }
    }

    if (showAccountInfoDialog) {
        val profile = authState.profile
        val isGoogle = authState.isSignedInWithGoogle && profile != null
        AlertDialog(
            onDismissRequest = { showAccountInfoDialog = false },
            title = { Text(if (isGoogle) "Google Hesabı" else "Profil məlumatı") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isGoogle) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (profile.email.isNotBlank()) {
                            Text(
                                text = profile.email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }
                        profile.channelHandle?.takeIf { it.isNotBlank() }?.let { handle ->
                            Text(
                                text = handle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Aktiv Google/YouTube sessiyası. Bəyənmələr, abunəliklər və pleylistlər hesabınızla sinxronlaşdırılır.",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    } else {
                        Text(
                            text = "Hazırda qonaq rejimindəsiniz. Məlumatlar yalnız bu cihazda saxlanılır.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                if (isGoogle) {
                    TextButton(
                        onClick = {
                            showAccountInfoDialog = false
                            onOpenGoogleLogin(true)
                        }
                    ) {
                        Text("Hesabı dəyiş")
                    }
                } else {
                    TextButton(
                        onClick = {
                            showAccountInfoDialog = false
                            onOpenGoogleLogin(false)
                        }
                    ) {
                        Text("Google ilə daxil ol")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountInfoDialog = false }) {
                    Text(strings.close)
                }
            }
        )
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text(strings.notificationsTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.notificationsSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { viewModel.setNotificationsEnabled(it) }
                        )
                    }
                    Text(
                        text = "Hazırda yeni bildiriş yoxdur.",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotificationsDialog = false
                        onOpenSettings()
                    }
                ) {
                    Text(strings.settings)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationsDialog = false }) {
                    Text(strings.close)
                }
            }
        )
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Yeni pleylist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Pleylist adı") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("you_new_playlist_input")
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newPlaylistName.trim().isNotEmpty(),
                    onClick = {
                        viewModel.createPlaylist(newPlaylistName)
                        newPlaylistName = ""
                        showCreatePlaylistDialog = false
                    },
                    modifier = Modifier.testTag("you_confirm_create_playlist_button")
                ) {
                    Text("Yarat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Ləğv et")
                }
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Hesabdan çıxış") },
            text = {
                Text(
                    "Google hesabınızdan çıxış etmək istədiyinizə əminsiniz? Bəyəndiyiniz videolar, abunəlikləriniz və pleylistləriniz YouTube hesabınızda təhlükəsiz şəkildə saxlanılır və yenidən daxil olduqda bərpa ediləcək."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        viewModel.signOut(context)
                    },
                    modifier = Modifier.testTag("you_confirm_sign_out_button")
                ) {
                    Text("Çıxış et", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Ləğv et")
                }
            }
        )
    }
}

@Composable
private fun YouCleanProfileHeader(
    authState: AuthSessionState,
    authErrorMessage: String?,
    onViewChannel: () -> Unit,
    onDismissError: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val profile = authState.profile
    val isGoogle = authState.isSignedInWithGoogle && profile != null
    val displayName = if (isGoogle) profile.displayName else "Qonaq istifadəçi"
    val handleText = if (isGoogle) {
        profile.channelHandle?.takeIf {
            it.isNotBlank() && !it.equals(profile.email, ignoreCase = true)
        } ?: profile.email
    } else {
        "Qonaq rejimi"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 14.dp)
            .testTag("you_profile_header_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(
                    if (isGoogle) Modifier.clickable(onClick = onViewChannel)
                    else Modifier
                )
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            YouAccountAvatar(
                photoUrl = profile?.photoUrl,
                displayName = displayName,
                isGuest = !isGoogle,
                size = 72.dp
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = glass.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("you_profile_name")
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("you_profile_subtitle")
                ) {
                    Text(
                        text = handleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isGoogle) {
                        Text(
                            text = "  •  ",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                        Text(
                            text = "Kanala baxın",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Kanala baxın",
                            tint = glass.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (!authErrorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("you_auth_error_banner"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = authErrorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismissError) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Bağla",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun YouAccountActionPillsRow(
    authState: AuthSessionState,
    isSigningIn: Boolean,
    onSwitchOrSignInGoogle: () -> Unit,
    onOpenGoogleAccountInfo: () -> Unit,
    onRequestSignOut: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val isGoogle = authState.isSignedInWithGoogle && authState.profile != null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isGoogle) {
            YouPillActionButton(
                label = "Hesablar arasında keçid edin",
                onClick = onSwitchOrSignInGoogle,
                testTag = "you_switch_account_button",
                leading = {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.SwitchAccount,
                            contentDescription = null,
                            tint = glass.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
            YouPillActionButton(
                label = "Google Hesabı",
                onClick = onOpenGoogleAccountInfo,
                testTag = "you_google_account_button",
                leading = {
                    GoogleGMark(
                        color = glass.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        } else {
            YouPillActionButton(
                label = "Google ilə daxil ol",
                onClick = onSwitchOrSignInGoogle,
                testTag = "you_guest_upgrade_google_button",
                accent = true,
                leading = {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Login,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
        }

        YouPillActionButton(
            label = if (isGoogle) "Hesabdan çıxış" else "Rejimi dəyiş",
            onClick = onRequestSignOut,
            testTag = "you_sign_out_button",
            leading = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = if (isGoogle) glass.textPrimary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        )
    }
}

@Composable
private fun YouPillActionButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    accent: Boolean = false,
    leading: @Composable () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val bgColor = if (accent) {
        MaterialTheme.colorScheme.primary
    } else {
        glass.glassSurfaceElevated
    }
    val fgColor = if (accent) Color.White else glass.textPrimary

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(
                width = 0.8.dp,
                color = if (accent) Color.Transparent else glass.glassBorderBottom,
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        leading()
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fgColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun YouSectionHeaderRow(
    title: String,
    onClickTitle: () -> Unit,
    headerTestTag: String,
    trailing: (@Composable () -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClickTitle)
                .padding(end = 8.dp, top = 4.dp, bottom = 4.dp)
                .testTag(headerTestTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 19.sp,
                color = glass.textPrimary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = title,
                tint = glass.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun YouHistoryShelf(
    items: List<WatchHistoryEntity>,
    onSeeAll: () -> Unit,
    onPlayVideo: (WatchHistoryEntity) -> Unit,
    onRemoveItem: (String) -> Unit
) {
    val glass = LocalLiquidGlassColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        YouSectionHeaderRow(
            title = "Tarixçə",
            onClickTitle = onSeeAll,
            headerTestTag = "you_section_history"
        )

        if (items.isEmpty()) {
            LiquidGlassCard(
                onClick = onSeeAll,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = glass.textSecondary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "İzlədiyiniz videolar burada görünəcək.",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                items(items, key = { "you_hist_${it.videoId}" }) { item ->
                    YouHistoryMediaCard(
                        item = item,
                        onPlay = { onPlayVideo(item) },
                        onRemove = { onRemoveItem(item.videoId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun YouHistoryMediaCard(
    item: WatchHistoryEntity,
    onPlay: () -> Unit,
    onRemove: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onPlay)
            .testTag("you_history_card_${item.videoId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(glass.glassSurfaceElevated)
        ) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.durationText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.80f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = item.durationText,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 13.sp,
                    color = glass.textPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
                if (item.channelName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.channelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true }
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Seçimlər",
                        tint = glass.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Tarixçədən sil") },
                        leadingIcon = {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun YouPlaylistsShelf(
    likedVideos: List<LikedVideoEntity>,
    userPlaylists: List<UserPlaylistEntity>,
    savedPlaylists: List<SavedPlaylistEntity>,
    onSeeAll: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenLikedVideos: () -> Unit,
    onOpenUserPlaylists: () -> Unit,
    onOpenRemotePlaylist: (String) -> Unit
) {
    val glass = LocalLiquidGlassColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        YouSectionHeaderRow(
            title = "Pleylistlər",
            onClickTitle = onSeeAll,
            headerTestTag = "you_section_playlists",
            trailing = {
                IconButton(
                    onClick = onCreatePlaylist,
                    modifier = Modifier.testTag("you_create_playlist_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Yeni pleylist",
                        tint = glass.textPrimary
                    )
                }
            }
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            // Card 1: Liked Videos stack card matching reference screenshot
            item(key = "you_pl_liked_videos") {
                YouPlaylistStackCard(
                    title = "Bəyənilən videolar",
                    subtitle = "Şəxsi",
                    thumbnailUrl = likedVideos.firstOrNull()?.thumbnailUrl,
                    centerIcon = Icons.Filled.ThumbUp,
                    badgeCountText = likedVideos.size.toString(),
                    showCenterOverlay = true,
                    onClick = onOpenLikedVideos,
                    testTag = "you_playlist_liked_card"
                )
            }

            items(userPlaylists, key = { "you_pl_user_${it.id}" }) { pl ->
                val countLabel = if (pl.videoCount > 0) pl.videoCount.toString() else null
                YouPlaylistStackCard(
                    title = pl.name,
                    subtitle = if (pl.isWatchLater) "Sonra bax • Şəxsi" else "Pleylist",
                    thumbnailUrl = null,
                    centerIcon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    badgeCountText = countLabel,
                    showCenterOverlay = false,
                    onClick = onOpenUserPlaylists,
                    testTag = "you_playlist_card_${pl.id}"
                )
            }

            items(savedPlaylists, key = { "you_pl_saved_${it.playlistId}" }) { saved ->
                YouPlaylistStackCard(
                    title = saved.title,
                    subtitle = saved.uploaderName.ifBlank { "Pleylist" },
                    thumbnailUrl = saved.thumbnailUrl,
                    centerIcon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    badgeCountText = saved.streamCount.takeIf { it > 0 }?.toString(),
                    showCenterOverlay = false,
                    onClick = { onOpenRemotePlaylist(saved.url) },
                    testTag = "you_saved_playlist_card_${saved.playlistId}"
                )
            }
        }
    }
}

@Composable
private fun YouPlaylistStackCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    centerIcon: ImageVector,
    badgeCountText: String?,
    showCenterOverlay: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val glass = LocalLiquidGlassColors.current
    val stackBarColor = if (glass.isDark) Color.White.copy(alpha = 0.22f) else Color(0xFFD6CEC2)

    Column(
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        // Subtle YouTube stacked playlist top tab
        Box(
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .background(stackBarColor)
        )
        Spacer(modifier = Modifier.height(1.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (glass.isDark) Color(0xFF1F2430) else Color(0xFF2B2F3A)
                )
        ) {
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (showCenterOverlay) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = centerIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        if (!badgeCountText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = badgeCountText,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                if (thumbnailUrl.isNullOrBlank()) {
                    Icon(
                        imageVector = centerIcon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .size(30.dp)
                            .align(Alignment.Center)
                    )
                }
                if (!badgeCountText.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.80f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = badgeCountText,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 13.sp,
            color = glass.textPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = glass.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}


@Composable
private fun YouLoginCard(
    isSigningIn: Boolean,
    errorMessage: String?,
    onSignInWithGoogle: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onDismissError: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val primary = MaterialTheme.colorScheme.primary

    LiquidGlassCard(
        shape = RoundedCornerShape(28.dp),
        elevated = true,
        contentPadding = PaddingValues(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("you_login_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                primary.copy(alpha = 0.24f),
                                glass.glassSurfaceElevated
                            )
                        )
                    )
                    .border(1.dp, glass.glassBorderTop, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = "Profil girişi",
                    tint = primary,
                    modifier = Modifier.size(44.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Hesabınıza daxil olun",
                style = MaterialTheme.typography.headlineSmall,
                color = glass.textPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Tarixçə, bəyəndiyiniz videolar, pleylistlər və abunəliklərinizi şəxsi profilinizdə idarə edin.",
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(glass.glassSurface)
                    .border(1.dp, glass.glassBorderBottom, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Daxili təhlükəsiz brauzer • Şifrə tətbiqdə saxlanılmır",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("you_auth_error_banner"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Bağla",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            LiquidGlassButton(
                onClick = onSignInWithGoogle,
                isAccent = true,
                enabled = !isSigningIn,
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("you_google_signin_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        GoogleGMark(color = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isSigningIn) "Google hesabı yoxlanılır..." else "Google hesabı ilə daxil ol",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LiquidGlassButton(
                onClick = onContinueAsGuest,
                isAccent = false,
                enabled = !isSigningIn,
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("you_guest_mode_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonOutline,
                        contentDescription = null,
                        tint = glass.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Qonaq rejimi ilə davam et",
                        color = glass.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Qonaq rejimində tarixçə, bəyənmələr və pleylistlər yalnız cihazınızda saxlanılır.",
                style = MaterialTheme.typography.labelSmall,
                color = glass.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun YouAccountAvatar(
    photoUrl: String?,
    displayName: String,
    isGuest: Boolean,
    size: Dp
) {
    val glass = LocalLiquidGlassColors.current
    val primary = MaterialTheme.colorScheme.primary
    val initial = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "U"
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        primary.copy(alpha = 0.85f),
                        primary.copy(alpha = 0.45f)
                    )
                )
            )
            .border(1.dp, glass.glassBorderTop, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (isGuest) {
            Icon(
                imageVector = Icons.Filled.PersonOutline,
                contentDescription = "Qonaq profili",
                tint = Color.White,
                modifier = Modifier.size(size * 0.52f)
            )
        } else {
            Text(
                text = initial,
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            if (!photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = "$displayName profil şəkli",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }
    }
}

@Composable
private fun GoogleGMark(
    color: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.22f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        drawArc(
            color = color,
            startAngle = -35f,
            sweepAngle = 295f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.52f, size.height * 0.5f),
            end = Offset(size.width - inset, size.height * 0.5f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}
