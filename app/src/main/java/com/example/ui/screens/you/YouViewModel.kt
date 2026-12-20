package com.example.ui.screens.you

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.YouTubeGoApp
import com.example.auth.AuthMode
import com.example.auth.AuthSessionState
import com.example.auth.GoogleIdentityResult
import com.example.data.api.YouTubeDataApiParser
import com.example.data.local.DownloadEntity
import com.example.data.local.LikedVideoEntity
import com.example.data.local.PlaylistVideoEntity
import com.example.data.local.SavedPlaylistEntity
import com.example.data.local.SubscribedChannelEntity
import com.example.data.local.UserPlaylistEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.VideoItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class YouViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YouTubeGoApp
    private val authRepository = app.authRepository
    private val accountRepository = app.accountRepository
    private val db = app.database

    val authState: StateFlow<AuthSessionState> = authRepository.sessionState

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = authRepository.activeAccountId
        .flatMapLatest { accountId -> db.watchHistoryDao().observeAll(accountId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val likedVideos: StateFlow<List<LikedVideoEntity>> = authRepository.activeAccountId
        .flatMapLatest { accountId -> db.likedVideosDao().observeAll(accountId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val userPlaylists: StateFlow<List<UserPlaylistEntity>> = authRepository.activeAccountId
        .flatMapLatest { accountId -> db.playlistDao().observePlaylists(accountId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedPlaylists: StateFlow<List<SavedPlaylistEntity>> = authRepository.activeAccountId
        .flatMapLatest { accountId -> db.savedPlaylistDao().observeAll(accountId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val subscriptions: StateFlow<List<SubscribedChannelEntity>> = authRepository.activeAccountId
        .flatMapLatest { accountId -> db.subscriptionDao().observeAll(accountId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = app.downloadManager.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isSyncingSubscriptions: StateFlow<Boolean> = accountRepository.isSyncingSubscriptions
    val subscriptionsSyncError: StateFlow<String?> = accountRepository.subscriptionsSyncError
    val isSyncingLikes: StateFlow<Boolean> = accountRepository.isSyncingLikes
    val likesSyncError: StateFlow<String?> = accountRepository.likesSyncError
    val isSyncingPlaylists: StateFlow<Boolean> = accountRepository.isSyncingPlaylists
    val playlistsSyncError: StateFlow<String?> = accountRepository.playlistsSyncError
    val isSyncingHistory: StateFlow<Boolean> = accountRepository.isSyncingHistory
    val watchHistoryDisclosure: StateFlow<String> = accountRepository.watchHistoryDisclosure

    val notificationsEnabled: StateFlow<Boolean> = app.settingsRepository.settingsFlow
        .map { it.notificationsEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { app.settingsRepository.setNotificationsEnabled(enabled) }
        }
    }

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _authErrorMessage = MutableStateFlow<String?>(null)
    val authErrorMessage: StateFlow<String?> = _authErrorMessage.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            combine(authState, authRepository.activeAccountId) { state, accountId ->
                state.mode to accountId
            }
                .distinctUntilChanged()
                .collect { (mode, _) ->
                    if (mode == AuthMode.GOOGLE) {
                        accountRepository.scheduleBackgroundAccountSync(immediate = true)
                        refreshAllAccountSections(force = false)
                    }
                }
        }
    }

    fun prepareWebLogin(clearPreviousCookies: Boolean) {
        _authErrorMessage.value = null
        if (clearPreviousCookies) {
            authRepository.clearWebAuthCookies()
        }
    }

    fun completeWebSignIn(
        youtubeCookies: String,
        googleCookies: String?,
        onCompleted: () -> Unit
    ) {
        if (_isSigningIn.value) return
        viewModelScope.launch {
            _isSigningIn.value = true
            _authErrorMessage.value = null
            val result = authRepository.completeWebSignIn(youtubeCookies, googleCookies)
            _isSigningIn.value = false
            result.onSuccess { profile ->
                _statusMessage.value = "Xoş gəldiniz, ${profile.givenName}"
                accountRepository.scheduleBackgroundAccountSync(immediate = true)
                refreshAllAccountSections(force = true)
                onCompleted()
            }.onFailure { err ->
                _authErrorMessage.value = err.message?.takeIf { it.isNotBlank() }
                    ?: "Google girişi tamamlanmadı."
            }
        }
    }

    fun signInWithGoogleIdentityFallback(
        uiContext: Context,
        onCompleted: () -> Unit = {}
    ) {
        if (_isSigningIn.value) return
        viewModelScope.launch {
            _isSigningIn.value = true
            _authErrorMessage.value = null
            when (val result = authRepository.signInWithGoogleIdentityFallback(uiContext, forceAccountPicker = true)) {
                is GoogleIdentityResult.Success -> {
                    _statusMessage.value = "Xoş gəldiniz, ${result.profile.givenName}"
                    accountRepository.scheduleBackgroundAccountSync(immediate = true)
                    refreshAllAccountSections(force = true)
                    onCompleted()
                }
                GoogleIdentityResult.Cancelled -> {
                    // User dismissed Google Identity sheet cleanly
                }
                GoogleIdentityResult.NoGoogleAccounts -> {
                    _authErrorMessage.value =
                        "Cihazda aktiv Google hesabı tapılmadı. Cihaz ayarlarından Google hesabı əlavə edin."
                }
                GoogleIdentityResult.ClientIdNotConfigured -> {
                    _authErrorMessage.value =
                        "Google bu cihazda WebView girişini blokladı. Google Identity ehtiyat girişi üçün GOOGLE_WEB_CLIENT_ID tələb olunur."
                }
                is GoogleIdentityResult.Error -> {
                    _authErrorMessage.value = result.messageAz
                }
            }
            _isSigningIn.value = false
        }
    }

    fun continueAsGuest() {
        viewModelScope.launch {
            _authErrorMessage.value = null
            authRepository.enterGuestMode()
        }
    }

    fun signOut(uiContext: Context) {
        viewModelScope.launch {
            accountRepository.onSignedOut()
            authRepository.signOut(uiContext)
            _authErrorMessage.value = null
            _statusMessage.value = "Hesabdan çıxış edildi • YouTube hesabınızdakı məlumatlar saxlanılır"
        }
    }

    fun clearAuthError() {
        _authErrorMessage.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private suspend fun getLocalePair(): Pair<String, String> {
        val settings = runCatching { app.settingsRepository.settingsFlow.firstOrNull() }.getOrNull()
        return (settings?.countryCode ?: "AZ") to (settings?.languageCode ?: "az")
    }

    fun refreshAllAccountSections(force: Boolean = false) {
        viewModelScope.launch {
            if (!accountRepository.isSignedInWithYouTubeSession()) return@launch
            val (country, lang) = getLocalePair()
            accountRepository.processPendingActions()
            accountRepository.refreshSubscriptions(force = force, countryCode = country, languageCode = lang)
            accountRepository.refreshLikedVideos(force = force, countryCode = country, languageCode = lang)
            accountRepository.refreshUserPlaylists(force = force, countryCode = country, languageCode = lang)
            accountRepository.refreshWatchHistory(force = force, countryCode = country, languageCode = lang)
        }
    }

    fun refreshSubscriptionsFromAccount(force: Boolean = true) {
        viewModelScope.launch {
            val (country, lang) = getLocalePair()
            val res = accountRepository.refreshSubscriptions(
                force = force,
                countryCode = country,
                languageCode = lang
            )
            if (force) {
                res.onFailure { err ->
                    _statusMessage.value = err.message ?: "Abunəliklər yenilənə bilmədi."
                }
            }
        }
    }

    fun refreshLikedVideosFromAccount(force: Boolean = true) {
        viewModelScope.launch {
            val (country, lang) = getLocalePair()
            val res = accountRepository.refreshLikedVideos(
                force = force,
                countryCode = country,
                languageCode = lang
            )
            if (force) {
                res.onFailure { err ->
                    _statusMessage.value = err.message ?: "Bəyənilən videolar yenilənə bilmədi."
                }
            }
        }
    }

    fun refreshUserPlaylistsFromAccount(force: Boolean = true) {
        viewModelScope.launch {
            val (country, lang) = getLocalePair()
            val res = accountRepository.refreshUserPlaylists(
                force = force,
                countryCode = country,
                languageCode = lang
            )
            if (force) {
                res.onFailure { err ->
                    _statusMessage.value = err.message ?: "Pleylistlər yenilənə bilmədi."
                }
            }
        }
    }

    fun refreshPlaylistVideosFromAccount(playlist: UserPlaylistEntity) {
        viewModelScope.launch {
            val (country, lang) = getLocalePair()
            accountRepository.refreshPlaylistVideos(
                playlist = playlist,
                countryCode = country,
                languageCode = lang
            )
        }
    }

    fun refreshWatchHistoryFromAccount(force: Boolean = true) {
        viewModelScope.launch {
            val (country, lang) = getLocalePair()
            val res = accountRepository.refreshWatchHistory(
                force = force,
                countryCode = country,
                languageCode = lang
            )
            if (force) {
                res.onFailure { err ->
                    _statusMessage.value = err.message ?: "Tarixçə yenilənə bilmədi."
                }
            }
        }
    }

    fun removeHistoryItem(videoId: String) {
        viewModelScope.launch {
            db.watchHistoryDao().deleteById(videoId, authRepository.currentAccountId())
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            db.watchHistoryDao().clearAll(authRepository.currentAccountId())
            _statusMessage.value = "Cihazdakı izləmə tarixçəsi təmizləndi"
        }
    }

    fun unlikeVideo(videoId: String) {
        viewModelScope.launch {
            val accountId = authRepository.currentAccountId()
            val existing = db.likedVideosDao().getByIdSync(videoId, accountId)
            if (accountRepository.isSignedInWithYouTubeSession()) {
                val (country, lang) = getLocalePair()
                val video = VideoItem(
                    id = videoId,
                    url = existing?.url ?: "https://www.youtube.com/watch?v=$videoId",
                    title = existing?.title.orEmpty(),
                    channelName = existing?.channelName.orEmpty(),
                    channelUrl = "",
                    channelAvatarUrl = "",
                    thumbnailUrl = existing?.thumbnailUrl.orEmpty(),
                    viewCount = -1L,
                    viewCountText = "",
                    uploadDateText = "",
                    durationSeconds = 0L,
                    durationText = existing?.durationText.orEmpty()
                )
                accountRepository.toggleVideoLike(
                    video = video,
                    shouldLike = false,
                    countryCode = country,
                    languageCode = lang
                )
                    .onSuccess { _statusMessage.value = "Bəyənmə geri götürüldü" }
                    .onFailure { err -> _statusMessage.value = err.message ?: "Bəyənmə geri götürülə bilmədi." }
            } else {
                db.likedVideosDao().unlike(videoId, accountId)
            }
        }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val accountId = authRepository.currentAccountId()
            if (accountRepository.isSignedInWithYouTubeSession()) {
                val (country, lang) = getLocalePair()
                accountRepository.createPlaylist(
                    name = trimmed,
                    countryCode = country,
                    languageCode = lang
                ).onSuccess {
                    _statusMessage.value = "\"$trimmed\" pleylisti YouTube hesabınızda yaradıldı"
                }.onFailure { err ->
                    _statusMessage.value = err.message ?: "Pleylist yaradıla bilmədi."
                }
            } else {
                db.playlistDao().createPlaylist(UserPlaylistEntity(name = trimmed, accountId = accountId))
                _statusMessage.value = "\"$trimmed\" lokal pleylisti yaradıldı"
            }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            val playlist = db.playlistDao().getById(playlistId) ?: return@launch
            val (country, lang) = getLocalePair()
            accountRepository.deleteUserPlaylist(playlist, countryCode = country, languageCode = lang)
                .onSuccess {
                    _statusMessage.value = "Pleylist silindi"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Pleylist silinə bilmədi."
                }
        }
    }

    fun removeVideoFromPlaylist(playlistId: Long, videoId: String) {
        viewModelScope.launch {
            val playlist = db.playlistDao().getById(playlistId)
            if (playlist != null && !playlist.remotePlaylistId.isNullOrBlank()) {
                val (country, lang) = getLocalePair()
                val item = db.playlistDao().getPlaylistVideo(playlistId, videoId)
                val video = VideoItem(
                    id = videoId,
                    url = item?.url ?: "https://www.youtube.com/watch?v=$videoId",
                    title = item?.title.orEmpty(),
                    channelName = item?.channelName.orEmpty(),
                    channelUrl = "",
                    channelAvatarUrl = "",
                    thumbnailUrl = item?.thumbnailUrl.orEmpty(),
                    viewCount = -1L,
                    viewCountText = "",
                    uploadDateText = "",
                    durationSeconds = 0L,
                    durationText = item?.durationText.orEmpty()
                )
                accountRepository.toggleVideoInPlaylist(
                    playlist = playlist,
                    video = video,
                    shouldAdd = false,
                    countryCode = country,
                    languageCode = lang
                ).onSuccess {
                    _statusMessage.value = "Video \"${playlist.name}\" pleylistindən silindi"
                }.onFailure { err ->
                    _statusMessage.value = err.message ?: "Video pleylistdən silinə bilmədi."
                }
            } else {
                db.playlistDao().removeVideoFromPlaylist(playlistId, videoId)
            }
        }
    }

    fun observePlaylistVideos(playlistId: Long): Flow<List<PlaylistVideoEntity>> {
        return db.playlistDao().observePlaylistVideos(playlistId)
    }

    fun unsaveRemotePlaylist(playlistId: String) {
        viewModelScope.launch {
            db.savedPlaylistDao().unsave(playlistId, authRepository.currentAccountId())
        }
    }

    fun unsubscribeChannel(channelUrl: String, channelId: String = "") {
        viewModelScope.launch {
            val cid = channelId.ifBlank { YouTubeDataApiParser.extractChannelId(channelUrl) }
            if (accountRepository.isSignedInWithYouTubeSession()) {
                val (country, lang) = getLocalePair()
                accountRepository.toggleChannelSubscription(
                    channelUrlOrId = cid.ifBlank { channelUrl },
                    channelName = "",
                    avatarUrl = "",
                    shouldSubscribe = false,
                    countryCode = country,
                    languageCode = lang
                ).onSuccess {
                    _statusMessage.value = "Abunəlikdən çıxarıldı"
                }.onFailure { err ->
                    _statusMessage.value = err.message ?: "Abunəlikdən çıxmaq mümkün olmadı."
                }
            } else {
                db.subscriptionDao().unsubscribe(channelUrl, cid, authRepository.currentAccountId())
            }
        }
    }
}
