package com.example.account

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.auth.AuthMode
import com.example.auth.AuthRepository
import com.example.data.api.YouTubeDataApiParser
import com.example.data.local.LikedVideoEntity
import com.example.data.local.PendingAccountActionEntity
import com.example.data.local.PlaylistVideoEntity
import com.example.data.local.SubscribedChannelEntity
import com.example.data.local.UserPlaylistEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.YouTubeGoDatabase
import com.example.data.model.CommentModel
import com.example.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class WatchHistorySyncOutcome(
    val items: List<WatchHistoryEntity>,
    val isOfficialDataApiSupported: Boolean = false,
    val fetchedFromWebSession: Boolean,
    val disclosureMessage: String
)

@Serializable
private data class QueuedVideoMetadata(
    val url: String = "",
    val title: String = "",
    val channelName: String = "",
    val thumbnailUrl: String = "",
    val durationText: String = ""
)

class YouTubeAccountRepository(
    private val appContext: Context,
    private val database: YouTubeGoDatabase,
    private val authRepository: AuthRepository,
    val sessionProvider: YouTubeWebSessionProvider,
    val innertubeClient: YouTubeAccountInnertubeClient
) {
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val subscriptionsSyncMutex = Mutex()
    private val playlistsSyncMutex = Mutex()
    private val likesSyncMutex = Mutex()
    private val historySyncMutex = Mutex()
    private val metadataJson = Json { ignoreUnknownKeys = true }

    @Volatile
    private var lastSyncedAccountId: String? = null

    @Volatile
    private var lastSubscriptionsSyncMs: Long = 0L

    @Volatile
    private var lastLikesSyncMs: Long = 0L

    @Volatile
    private var lastPlaylistsSyncMs: Long = 0L

    @Volatile
    private var lastHistorySyncMs: Long = 0L

    private val _isSyncingSubscriptions = MutableStateFlow(false)
    val isSyncingSubscriptions: StateFlow<Boolean> = _isSyncingSubscriptions.asStateFlow()

    private val _subscriptionsSyncError = MutableStateFlow<String?>(null)
    val subscriptionsSyncError: StateFlow<String?> = _subscriptionsSyncError.asStateFlow()

    private val _isSyncingLikes = MutableStateFlow(false)
    val isSyncingLikes: StateFlow<Boolean> = _isSyncingLikes.asStateFlow()

    private val _likesSyncError = MutableStateFlow<String?>(null)
    val likesSyncError: StateFlow<String?> = _likesSyncError.asStateFlow()

    private val _isSyncingPlaylists = MutableStateFlow(false)
    val isSyncingPlaylists: StateFlow<Boolean> = _isSyncingPlaylists.asStateFlow()

    private val _playlistsSyncError = MutableStateFlow<String?>(null)
    val playlistsSyncError: StateFlow<String?> = _playlistsSyncError.asStateFlow()

    private val _isSyncingHistory = MutableStateFlow(false)
    val isSyncingHistory: StateFlow<Boolean> = _isSyncingHistory.asStateFlow()

    private val _watchHistoryDisclosure = MutableStateFlow(OFFICIAL_WATCH_HISTORY_LIMITATION_AZ)
    val watchHistoryDisclosure: StateFlow<String> = _watchHistoryDisclosure.asStateFlow()

    fun isSignedInWithYouTubeSession(): Boolean {
        return authRepository.sessionState.value.mode == AuthMode.GOOGLE &&
            sessionProvider.hasAuthenticatedWebSession()
    }

    fun getActiveAuthorProfile(): Pair<String, String> {
        val profile = authRepository.sessionState.value.profile
        return (profile?.displayName?.ifBlank { "Siz" } ?: "Siz") to (profile?.photoUrl.orEmpty())
    }

    /**
     * Clears only transient local session caches when signing out.
     * NEVER deletes user data on YouTube (Likes, Subscriptions, Playlists) or persisted account rows.
     */
    fun onSignedOut() {
        sessionProvider.invalidateConfigCache()
        lastSyncedAccountId = null
        lastSubscriptionsSyncMs = 0L
        lastLikesSyncMs = 0L
        lastPlaylistsSyncMs = 0L
        lastHistorySyncMs = 0L
        _subscriptionsSyncError.value = null
        _likesSyncError.value = null
        _playlistsSyncError.value = null
        _watchHistoryDisclosure.value = OFFICIAL_WATCH_HISTORY_LIMITATION_AZ
    }

    private fun ensureAccountSyncWindow(accountId: String) {
        if (lastSyncedAccountId != accountId) {
            lastSyncedAccountId = accountId
            lastSubscriptionsSyncMs = 0L
            lastLikesSyncMs = 0L
            lastPlaylistsSyncMs = 0L
            lastHistorySyncMs = 0L
        }
    }

    private fun ensureAuthenticatedOrFailure(): AccountAuthRequiredException? {
        val state = authRepository.sessionState.value
        if (state.mode != AuthMode.GOOGLE) {
            return AccountAuthRequiredException(
                "Bu əməliyyat üçün «Siz» bölməsindən Google hesabı ilə daxil olun."
            )
        }
        if (!sessionProvider.hasAuthenticatedWebSession()) {
            return AccountAuthRequiredException(
                "YouTube hesab sessiyası aktiv deyil. Zəhmət olmasa «Siz» -> Google hesabı ilə daxil olun."
            )
        }
        return null
    }

    suspend fun toggleVideoLike(
        video: VideoItem,
        shouldLike: Boolean,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }

        val accountId = authRepository.currentAccountId()
        val videoId = YouTubeAccountInnertubeClient.extractValidVideoId(video.id)
            ?: YouTubeAccountInnertubeClient.extractValidVideoId(video.url)
            ?: return@withContext Result.failure(IllegalArgumentException("Video ID müəyyən edilə bilmədi."))
        val key = "like_${accountId}_$videoId"
        if (!inFlightKeys.add(key)) {
            return@withContext Result.failure(IllegalStateException("Sorğu artıq icra olunur."))
        }

        val dao = database.likedVideosDao()
        val previousEntity = dao.getByIdSync(videoId, accountId)

        return@withContext try {
            // Immediate optimistic local feedback
            if (shouldLike) {
                dao.like(
                    LikedVideoEntity(
                        videoId = videoId,
                        url = video.url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
                        title = video.title,
                        channelName = video.channelName,
                        thumbnailUrl = video.thumbnailUrl,
                        durationText = video.durationText,
                        accountId = accountId
                    )
                )
            } else {
                dao.unlike(videoId, accountId)
            }

            val remoteRes = innertubeClient.setVideoLike(videoId, shouldLike, countryCode, languageCode)
            remoteRes.fold(
                onSuccess = {
                    database.pendingAccountActionDao().deleteByKey(key, accountId)
                    Result.success(shouldLike)
                },
                onFailure = { err ->
                    // Roll back optimistic state so we never fake success
                    if (previousEntity != null) dao.like(previousEntity) else dao.unlike(videoId, accountId)
                    if (err is AccountTransientNetworkException) {
                        val encodedMeta = metadataJson.encodeToString(
                            QueuedVideoMetadata(
                                url = video.url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
                                title = video.title,
                                channelName = video.channelName,
                                thumbnailUrl = video.thumbnailUrl,
                                durationText = video.durationText
                            )
                        )
                        queuePendingAction(
                            PendingAccountActionEntity(
                                actionKey = key,
                                actionType = if (shouldLike) ACTION_LIKE else ACTION_UNLIKE,
                                targetId = videoId,
                                secondaryId = video.url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
                                extraParam = encodedMeta,
                                accountId = accountId
                            )
                        )
                    }
                    Result.failure(err)
                }
            )
        } finally {
            inFlightKeys.remove(key)
        }
    }

    suspend fun toggleChannelSubscription(
        channelUrlOrId: String,
        channelName: String,
        avatarUrl: String,
        shouldSubscribe: Boolean,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }
        if (channelUrlOrId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Kanal ID və ya ünvanı tapılmadı."))
        }

        val accountId = authRepository.currentAccountId()
        val resolvedChannelId = innertubeClient.resolveCanonicalChannelId(channelUrlOrId, countryCode, languageCode)
            .getOrElse { return@withContext Result.failure(it) }
        if (!resolvedChannelId.startsWith("UC")) {
            return@withContext Result.failure(IllegalArgumentException("Kanal ID düzgün deyil."))
        }
        val canonicalUrl = "https://www.youtube.com/channel/$resolvedChannelId"
        val key = "sub_${accountId}_$resolvedChannelId"
        if (!inFlightKeys.add(key)) {
            return@withContext Result.failure(IllegalStateException("Abunəlik əməliyyatı davam edir."))
        }

        val dao = database.subscriptionDao()
        val previousSnapshot = dao.getAllSync(accountId).firstOrNull {
            it.channelId == resolvedChannelId || it.channelUrl == canonicalUrl || it.channelUrl == channelUrlOrId
        }

        return@withContext try {
            // Immediate optimistic local feedback
            if (shouldSubscribe) {
                dao.subscribe(
                    SubscribedChannelEntity(
                        channelUrl = canonicalUrl,
                        channelName = channelName.ifBlank { "YouTube Kanalı" },
                        avatarUrl = avatarUrl,
                        channelId = resolvedChannelId,
                        isSyncedFromAccount = true,
                        lastSyncedAt = System.currentTimeMillis(),
                        accountId = accountId
                    )
                )
            } else {
                dao.unsubscribe(canonicalUrl, resolvedChannelId, accountId)
                if (channelUrlOrId != canonicalUrl) {
                    dao.unsubscribe(channelUrlOrId, resolvedChannelId, accountId)
                }
            }

            val remoteRes = innertubeClient.setChannelSubscription(
                channelIdOrUrl = resolvedChannelId,
                subscribe = shouldSubscribe,
                countryCode = countryCode,
                languageCode = languageCode
            )
            remoteRes.fold(
                onSuccess = {
                    database.pendingAccountActionDao().deleteByKey(key, accountId)
                    Result.success(shouldSubscribe)
                },
                onFailure = { err ->
                    // Roll back on failure
                    if (previousSnapshot != null) {
                        dao.subscribe(previousSnapshot)
                    } else {
                        dao.unsubscribe(canonicalUrl, resolvedChannelId, accountId)
                        dao.unsubscribe(channelUrlOrId, resolvedChannelId, accountId)
                    }
                    if (err is AccountTransientNetworkException) {
                        queuePendingAction(
                            PendingAccountActionEntity(
                                actionKey = key,
                                actionType = if (shouldSubscribe) ACTION_SUBSCRIBE else ACTION_UNSUBSCRIBE,
                                targetId = resolvedChannelId,
                                secondaryId = channelName,
                                extraParam = avatarUrl,
                                accountId = accountId
                            )
                        )
                    }
                    Result.failure(err)
                }
            )
        } finally {
            inFlightKeys.remove(key)
        }
    }

    suspend fun syncVideoEngagement(
        video: VideoItem,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): VideoAccountEngagementState? = withContext(Dispatchers.IO) {
        if (!isSignedInWithYouTubeSession() || video.id.isBlank()) return@withContext null
        val accountId = authRepository.currentAccountId()
        val key = "engage_${accountId}_${video.id}"
        if (!inFlightKeys.add(key)) return@withContext null

        return@withContext try {
            val state = innertubeClient.fetchVideoAccountEngagement(video.id, countryCode, languageCode)
                .getOrNull() ?: return@withContext null

            state.isLiked?.let { liked ->
                if (liked) {
                    database.likedVideosDao().like(
                        LikedVideoEntity(
                            videoId = video.id,
                            url = video.url.ifBlank { "https://www.youtube.com/watch?v=${video.id}" },
                            title = video.title,
                            channelName = video.channelName,
                            thumbnailUrl = video.thumbnailUrl,
                            durationText = video.durationText,
                            accountId = accountId
                        )
                    )
                } else {
                    database.likedVideosDao().unlike(video.id, accountId)
                }
            }

            val cid = state.resolvedChannelId?.takeIf { it.startsWith("UC") }
                ?: YouTubeDataApiParser.extractChannelId(video.channelUrl).takeIf { it.startsWith("UC") }
            if (!cid.isNullOrBlank() && state.isSubscribed != null) {
                val canonicalUrl = "https://www.youtube.com/channel/$cid"
                if (state.isSubscribed) {
                    database.subscriptionDao().subscribe(
                        SubscribedChannelEntity(
                            channelUrl = canonicalUrl,
                            channelName = video.channelName.ifBlank { "YouTube Kanalı" },
                            avatarUrl = video.channelAvatarUrl,
                            channelId = cid,
                            isSyncedFromAccount = true,
                            lastSyncedAt = System.currentTimeMillis(),
                            accountId = accountId
                        )
                    )
                } else {
                    database.subscriptionDao().unsubscribe(canonicalUrl, cid, accountId)
                }
            }
            state
        } finally {
            inFlightKeys.remove(key)
        }
    }

    suspend fun syncChannelSubscriptionStatus(
        channelUrlOrId: String,
        channelName: String,
        avatarUrl: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Boolean? = withContext(Dispatchers.IO) {
        if (!isSignedInWithYouTubeSession()) return@withContext null
        val accountId = authRepository.currentAccountId()
        val list = refreshSubscriptions(force = false, countryCode = countryCode, languageCode = languageCode).getOrNull()
            ?: database.subscriptionDao().getAllSync(accountId)
        val cid = YouTubeDataApiParser.extractChannelId(channelUrlOrId)
        val matched = list.any {
            (cid.startsWith("UC") && (it.channelId == cid || it.channelUrl.contains(cid))) ||
                it.channelUrl.equals(channelUrlOrId, ignoreCase = true)
        }
        matched
    }

    suspend fun refreshSubscriptions(
        force: Boolean = false,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<SubscribedChannelEntity>> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let {
            _subscriptionsSyncError.value = it.message
            return@withContext Result.failure(it)
        }

        val accountId = authRepository.currentAccountId()
        ensureAccountSyncWindow(accountId)
        val now = System.currentTimeMillis()
        val cached = database.subscriptionDao().getAllSync(accountId)
        if (!force && cached.isNotEmpty() && (now - lastSubscriptionsSyncMs) < ACCOUNT_CACHE_TTL_MS) {
            return@withContext Result.success(cached)
        }

        subscriptionsSyncMutex.withLock {
            val rechecked = database.subscriptionDao().getAllSync(accountId)
            if (!force && rechecked.isNotEmpty() &&
                (System.currentTimeMillis() - lastSubscriptionsSyncMs) < ACCOUNT_CACHE_TTL_MS
            ) {
                return@withLock Result.success(rechecked)
            }

            _isSyncingSubscriptions.value = true
            _subscriptionsSyncError.value = null
            try {
                val res = innertubeClient.fetchAllSubscriptions(countryCode, languageCode)
                res.fold(
                    onSuccess = { remoteChannels ->
                        val ts = System.currentTimeMillis()
                        val entities = remoteChannels.mapIndexed { idx, ch ->
                            SubscribedChannelEntity(
                                channelUrl = ch.channelUrl,
                                channelName = ch.channelName,
                                avatarUrl = ch.avatarUrl,
                                subscribedAt = ts - idx,
                                channelId = ch.channelId,
                                isSyncedFromAccount = true,
                                lastSyncedAt = ts,
                                accountId = accountId,
                                handle = ch.handle
                            )
                        }
                        database.subscriptionDao().replaceSyncedSubscriptions(accountId, entities)
                        lastSubscriptionsSyncMs = ts
                        _subscriptionsSyncError.value = null
                        Result.success(entities)
                    },
                    onFailure = { err ->
                        _subscriptionsSyncError.value = err.message
                        Result.failure(err)
                    }
                )
            } finally {
                _isSyncingSubscriptions.value = false
            }
        }
    }

    suspend fun refreshLikedVideos(
        force: Boolean = false,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<LikedVideoEntity>> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let {
            _likesSyncError.value = it.message
            return@withContext Result.failure(it)
        }

        val accountId = authRepository.currentAccountId()
        ensureAccountSyncWindow(accountId)
        val now = System.currentTimeMillis()
        val cached = database.likedVideosDao().getAllSync(accountId)
        if (!force && cached.isNotEmpty() && (now - lastLikesSyncMs) < ACCOUNT_CACHE_TTL_MS) {
            return@withContext Result.success(cached)
        }

        likesSyncMutex.withLock {
            val rechecked = database.likedVideosDao().getAllSync(accountId)
            if (!force && rechecked.isNotEmpty() &&
                (System.currentTimeMillis() - lastLikesSyncMs) < ACCOUNT_CACHE_TTL_MS
            ) {
                return@withLock Result.success(rechecked)
            }

            _isSyncingLikes.value = true
            _likesSyncError.value = null
            try {
                val res = innertubeClient.fetchLikedVideos(countryCode, languageCode)
                res.fold(
                    onSuccess = { remoteItems ->
                        val ts = System.currentTimeMillis()
                        val entities = remoteItems.mapIndexed { idx, item ->
                            LikedVideoEntity(
                                videoId = item.videoId,
                                url = item.url,
                                title = item.title,
                                channelName = item.channelName,
                                thumbnailUrl = item.thumbnailUrl,
                                durationText = item.durationText,
                                likedAt = ts - idx,
                                accountId = accountId
                            )
                        }
                        database.likedVideosDao().replaceLikedVideos(accountId, entities)
                        lastLikesSyncMs = ts
                        _likesSyncError.value = null
                        Result.success(entities)
                    },
                    onFailure = { err ->
                        _likesSyncError.value = err.message
                        Result.failure(err)
                    }
                )
            } finally {
                _isSyncingLikes.value = false
            }
        }
    }

    suspend fun refreshUserPlaylists(
        force: Boolean = false,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<UserPlaylistEntity>> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let {
            _playlistsSyncError.value = it.message
            return@withContext Result.failure(it)
        }

        val accountId = authRepository.currentAccountId()
        ensureAccountSyncWindow(accountId)
        val now = System.currentTimeMillis()
        val cached = database.playlistDao().getAllPlaylistsSync(accountId)
        if (!force && cached.any { !it.remotePlaylistId.isNullOrBlank() } &&
            (now - lastPlaylistsSyncMs) < ACCOUNT_CACHE_TTL_MS
        ) {
            return@withContext Result.success(cached)
        }

        playlistsSyncMutex.withLock {
            _isSyncingPlaylists.value = true
            _playlistsSyncError.value = null
            try {
                val res = innertubeClient.fetchUserPlaylists(countryCode, languageCode)
                res.fold(
                    onSuccess = { remoteList ->
                        val playlistDao = database.playlistDao()
                        val ts = System.currentTimeMillis()
                        val remoteIds = remoteList.map { it.playlistId }.toSet()

                        // Remove locally cached remote playlists that were removed on official YouTube
                        playlistDao.getAllPlaylistsSync(accountId).forEach { local ->
                            val rid = local.remotePlaylistId
                            if (!rid.isNullOrBlank() && rid !in remoteIds) {
                                playlistDao.deletePlaylistWithItems(local.id)
                            }
                        }

                        remoteList.forEachIndexed { idx, remote ->
                            val existing = playlistDao.getByRemoteId(remote.playlistId, accountId)
                            if (existing != null) {
                                playlistDao.createPlaylist(
                                    existing.copy(
                                        name = remote.title,
                                        isWatchLater = remote.isWatchLater,
                                        videoCount = maxOf(existing.videoCount, remote.videoCount),
                                        syncedAt = ts
                                    )
                                )
                            } else {
                                playlistDao.createPlaylist(
                                    UserPlaylistEntity(
                                        name = remote.title,
                                        createdAt = if (remote.isWatchLater) 0L else ts + idx,
                                        remotePlaylistId = remote.playlistId,
                                        isWatchLater = remote.isWatchLater,
                                        videoCount = remote.videoCount,
                                        syncedAt = ts,
                                        accountId = accountId
                                    )
                                )
                            }
                        }
                        lastPlaylistsSyncMs = ts
                        _playlistsSyncError.value = null
                        Result.success(playlistDao.getAllPlaylistsSync(accountId))
                    },
                    onFailure = { err ->
                        _playlistsSyncError.value = err.message
                        Result.failure(err)
                    }
                )
            } finally {
                _isSyncingPlaylists.value = false
            }
        }
    }

    suspend fun refreshPlaylistVideos(
        playlist: UserPlaylistEntity,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<PlaylistVideoEntity>> = withContext(Dispatchers.IO) {
        val remoteId = playlist.remotePlaylistId?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.success(database.playlistDao().getPlaylistVideosSync(playlist.id))

        ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }

        playlistsSyncMutex.withLock {
            _isSyncingPlaylists.value = true
            try {
                val res = innertubeClient.fetchPlaylistVideos(remoteId, countryCode, languageCode)
                res.fold(
                    onSuccess = { remoteItems ->
                        val ts = System.currentTimeMillis()
                        val entities = remoteItems.mapIndexed { idx, item ->
                            PlaylistVideoEntity(
                                playlistId = playlist.id,
                                videoId = item.videoId,
                                url = item.url,
                                title = item.title,
                                channelName = item.channelName,
                                thumbnailUrl = item.thumbnailUrl,
                                durationText = item.durationText,
                                addedAt = ts - idx,
                                setVideoId = item.setVideoId
                            )
                        }
                        val playlistDao = database.playlistDao()
                        playlistDao.replacePlaylistVideos(playlist.id, entities)
                        playlistDao.createPlaylist(
                            playlist.copy(
                                videoCount = entities.size,
                                syncedAt = ts
                            )
                        )
                        Result.success(entities)
                    },
                    onFailure = { err -> Result.failure(err) }
                )
            } finally {
                _isSyncingPlaylists.value = false
            }
        }
    }

    suspend fun deleteUserPlaylist(
        playlist: UserPlaylistEntity,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (playlist.isWatchLater || playlist.remotePlaylistId == "WL") {
            return@withContext Result.failure(IllegalArgumentException("«Sonra bax» sistem pleylisti silinə bilməz."))
        }
        val remoteId = playlist.remotePlaylistId?.takeIf { it.isNotBlank() }
        if (remoteId != null) {
            ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }
            innertubeClient.deletePlaylist(remoteId, countryCode, languageCode)
                .getOrElse { return@withContext Result.failure(it) }
        }
        database.playlistDao().deletePlaylistWithItems(playlist.id)
        Result.success(Unit)
    }

    /**
     * Checks Watch History honestly:
     * Official YouTube Data API v3 deprecated/disabled Watch History read & write.
     * Therefore we NEVER claim official Data API Watch History sync.
     * When the user has an active WebView YouTube Google session, read-only prior web history
     * from FEhistory can be imported into the active account's history; otherwise local app
     * history for that account is returned alongside an explicit limitation notice.
     */
    suspend fun refreshWatchHistory(
        force: Boolean = false,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<WatchHistorySyncOutcome> = withContext(Dispatchers.IO) {
        val accountId = authRepository.currentAccountId()
        ensureAccountSyncWindow(accountId)
        _watchHistoryDisclosure.value = OFFICIAL_WATCH_HISTORY_LIMITATION_AZ

        if (!isSignedInWithYouTubeSession()) {
            val cached = database.watchHistoryDao().getAllSync(accountId)
            return@withContext Result.success(
                WatchHistorySyncOutcome(
                    items = cached,
                    isOfficialDataApiSupported = false,
                    fetchedFromWebSession = false,
                    disclosureMessage = OFFICIAL_WATCH_HISTORY_LIMITATION_AZ
                )
            )
        }

        val now = System.currentTimeMillis()
        val cached = database.watchHistoryDao().getAllSync(accountId)
        if (!force && (now - lastHistorySyncMs) < ACCOUNT_CACHE_TTL_MS && cached.isNotEmpty()) {
            return@withContext Result.success(
                WatchHistorySyncOutcome(
                    items = cached,
                    isOfficialDataApiSupported = false,
                    fetchedFromWebSession = true,
                    disclosureMessage = OFFICIAL_WATCH_HISTORY_LIMITATION_AZ
                )
            )
        }

        historySyncMutex.withLock {
            _isSyncingHistory.value = true
            try {
                val res = innertubeClient.fetchWatchHistory(countryCode, languageCode)
                res.fold(
                    onSuccess = { remoteItems ->
                        val entities = remoteItems.map { item ->
                            WatchHistoryEntity(
                                videoId = item.videoId,
                                url = item.url,
                                title = item.title,
                                channelName = item.channelName,
                                thumbnailUrl = item.thumbnailUrl,
                                durationText = item.durationText,
                                watchedAt = item.watchedAtMs,
                                accountId = accountId
                            )
                        }
                        if (entities.isNotEmpty()) {
                            database.watchHistoryDao().insertIgnoreAll(entities)
                        }
                        lastHistorySyncMs = System.currentTimeMillis()
                        Result.success(
                            WatchHistorySyncOutcome(
                                items = database.watchHistoryDao().getAllSync(accountId),
                                isOfficialDataApiSupported = false,
                                fetchedFromWebSession = true,
                                disclosureMessage = OFFICIAL_WATCH_HISTORY_LIMITATION_AZ
                            )
                        )
                    },
                    onFailure = { err ->
                        Result.failure(err)
                    }
                )
            } finally {
                _isSyncingHistory.value = false
            }
        }
    }

    suspend fun syncPlaylistsForVideo(
        video: VideoItem,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<RemotePlaylistEntry>> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }
        val accountId = authRepository.currentAccountId()
        val videoId = YouTubeAccountInnertubeClient.extractValidVideoId(video.id)
            ?: YouTubeAccountInnertubeClient.extractValidVideoId(video.url)
            ?: return@withContext Result.failure(IllegalArgumentException("Video ID düzgün deyil və ya boşdur."))

        playlistsSyncMutex.withLock {
            _isSyncingPlaylists.value = true
            try {
                val remoteRes = innertubeClient.fetchPlaylistsForVideo(videoId, countryCode, languageCode)
                remoteRes.onSuccess { remoteList ->
                    val playlistDao = database.playlistDao()
                    val now = System.currentTimeMillis()

                    // Rebuild remote membership accurately for this video within active account
                    playlistDao.clearRemoteMembershipForVideo(videoId, accountId)

                    remoteList.forEachIndexed { idx, remote ->
                        val existing = playlistDao.getByRemoteId(remote.playlistId, accountId)
                        val localId = if (existing != null) {
                            playlistDao.createPlaylist(
                                existing.copy(
                                    name = remote.title,
                                    isWatchLater = remote.isWatchLater,
                                    syncedAt = now
                                )
                            )
                            existing.id
                        } else {
                            playlistDao.createPlaylist(
                                UserPlaylistEntity(
                                    name = remote.title,
                                    createdAt = if (remote.isWatchLater) 0L else now + idx,
                                    remotePlaylistId = remote.playlistId,
                                    isWatchLater = remote.isWatchLater,
                                    syncedAt = now,
                                    accountId = accountId
                                )
                            )
                        }

                        if (remote.containsVideo) {
                            playlistDao.addVideoToPlaylist(
                                PlaylistVideoEntity(
                                    playlistId = localId,
                                    videoId = videoId,
                                    url = video.url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
                                    title = video.title,
                                    channelName = video.channelName,
                                    thumbnailUrl = video.thumbnailUrl,
                                    durationText = video.durationText,
                                    setVideoId = remote.setVideoId
                                )
                            )
                        }
                    }
                }
                remoteRes
            } finally {
                _isSyncingPlaylists.value = false
            }
        }
    }

    suspend fun toggleVideoInPlaylist(
        playlist: UserPlaylistEntity,
        video: VideoItem,
        shouldAdd: Boolean,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val accountId = authRepository.currentAccountId()
        val remoteId = playlist.remotePlaylistId
            ?.let { YouTubeAccountInnertubeClient.normalizePlaylistId(it) }
            ?.takeIf { it.isNotBlank() }
        val videoId = YouTubeAccountInnertubeClient.extractValidVideoId(video.id)
            ?: YouTubeAccountInnertubeClient.extractValidVideoId(video.url)
            ?: if (remoteId != null) {
                return@withContext Result.failure(IllegalArgumentException("Video ID düzgün deyil və ya boşdur."))
            } else {
                video.id.trim()
            }
        if (remoteId != null) {
            ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }
        }
        val key = "pl_${accountId}_${playlist.id}_$videoId"
        if (!inFlightKeys.add(key)) {
            return@withContext Result.failure(IllegalStateException("Pleylist əməliyyatı davam edir."))
        }

        val dao = database.playlistDao()
        val prevEntry = dao.getPlaylistVideo(playlist.id, videoId)

        return@withContext try {
            // Immediate optimistic local reaction
            if (shouldAdd) {
                dao.addVideoToPlaylist(
                    PlaylistVideoEntity(
                        playlistId = playlist.id,
                        videoId = videoId,
                        url = video.url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
                        title = video.title,
                        channelName = video.channelName,
                        thumbnailUrl = video.thumbnailUrl,
                        durationText = video.durationText
                    )
                )
            } else {
                dao.removeVideoFromPlaylist(playlist.id, videoId)
            }

            if (remoteId == null) {
                // Local-only custom playlist fallback
                return@withContext Result.success(shouldAdd)
            }

            val remoteRes = if (shouldAdd) {
                innertubeClient.addVideoToPlaylist(remoteId, videoId, countryCode, languageCode)
                    .map { setVideoId ->
                        if (!setVideoId.isNullOrBlank()) {
                            dao.addVideoToPlaylist(
                                PlaylistVideoEntity(
                                    playlistId = playlist.id,
                                    videoId = videoId,
                                    url = video.url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
                                    title = video.title,
                                    channelName = video.channelName,
                                    thumbnailUrl = video.thumbnailUrl,
                                    durationText = video.durationText,
                                    setVideoId = setVideoId
                                )
                            )
                        }
                        database.pendingAccountActionDao().deleteByKey(key, accountId)
                        true
                    }
            } else {
                innertubeClient.removeVideoFromPlaylist(
                    playlistId = remoteId,
                    videoId = videoId,
                    knownSetVideoId = prevEntry?.setVideoId,
                    countryCode = countryCode,
                    languageCode = languageCode
                ).map {
                    database.pendingAccountActionDao().deleteByKey(key, accountId)
                    false
                }
            }

            remoteRes.onFailure { err ->
                // Roll back optimistic state on error
                if (prevEntry != null) dao.addVideoToPlaylist(prevEntry)
                else dao.removeVideoFromPlaylist(playlist.id, videoId)

                if (err is AccountTransientNetworkException) {
                    queuePendingAction(
                        PendingAccountActionEntity(
                            actionKey = key,
                            actionType = if (shouldAdd) ACTION_PLAYLIST_ADD else ACTION_PLAYLIST_REMOVE,
                            targetId = remoteId,
                            secondaryId = videoId,
                            extraParam = prevEntry?.setVideoId.orEmpty(),
                            accountId = accountId
                        )
                    )
                }
            }
        } finally {
            inFlightKeys.remove(key)
        }
    }

    suspend fun createPlaylist(
        name: String,
        initialVideo: VideoItem? = null,
        privacyStatus: String = "PRIVATE",
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<UserPlaylistEntity> = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Pleylist adı boş ola bilməz."))
        }
        ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }

        val accountId = authRepository.currentAccountId()
        val key = "create_pl_${accountId}_${trimmed.lowercase()}"
        if (!inFlightKeys.add(key)) {
            return@withContext Result.failure(IllegalStateException("Pleylist yaradılır..."))
        }

        val cleanInitialVideoId = initialVideo?.let {
            YouTubeAccountInnertubeClient.extractValidVideoId(it.id)
                ?: YouTubeAccountInnertubeClient.extractValidVideoId(it.url)
        }
        return@withContext try {
            val remoteId = innertubeClient.createPlaylist(
                title = trimmed,
                initialVideoId = cleanInitialVideoId,
                privacyStatus = privacyStatus,
                countryCode = countryCode,
                languageCode = languageCode
            ).getOrElse { return@withContext Result.failure(it) }

            val now = System.currentTimeMillis()
            val entity = UserPlaylistEntity(
                name = trimmed,
                createdAt = now,
                remotePlaylistId = remoteId,
                isWatchLater = false,
                videoCount = if (initialVideo != null && cleanInitialVideoId != null) 1 else 0,
                syncedAt = now,
                accountId = accountId
            )
            val localId = database.playlistDao().createPlaylist(entity)
            val savedEntity = entity.copy(id = localId)
            if (initialVideo != null && cleanInitialVideoId != null) {
                database.playlistDao().addVideoToPlaylist(
                    PlaylistVideoEntity(
                        playlistId = localId,
                        videoId = cleanInitialVideoId,
                        url = initialVideo.url.ifBlank { "https://www.youtube.com/watch?v=$cleanInitialVideoId" },
                        title = initialVideo.title,
                        channelName = initialVideo.channelName,
                        thumbnailUrl = initialVideo.thumbnailUrl,
                        durationText = initialVideo.durationText
                    )
                )
            }
            Result.success(savedEntity)
        } finally {
            inFlightKeys.remove(key)
        }
    }

    suspend fun createComment(
        videoId: String,
        text: String,
        createCommentParams: String?,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<CommentModel> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }
        val (authorName, avatarUrl) = getActiveAuthorProfile()
        innertubeClient.createComment(
            videoId = videoId,
            text = text,
            createCommentParams = createCommentParams,
            authorName = authorName,
            authorAvatarUrl = avatarUrl,
            countryCode = countryCode,
            languageCode = languageCode
        ).map { it.comment }
    }

    suspend fun replyToComment(
        parentComment: CommentModel,
        text: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<CommentModel> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }
        val replyParams = parentComment.createReplyParams?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(
                IllegalStateException("Bu şərhə cavab yazmaq üçün YouTube parametri tapılmadı. Şərhləri yeniləyin.")
            )
        val (authorName, avatarUrl) = getActiveAuthorProfile()
        innertubeClient.createCommentReply(
            text = text,
            createReplyParams = replyParams,
            authorName = authorName,
            authorAvatarUrl = avatarUrl,
            countryCode = countryCode,
            languageCode = languageCode
        ).map { it.comment }
    }

    suspend fun deleteComment(
        comment: CommentModel,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        ensureAuthenticatedOrFailure()?.let { return@withContext Result.failure(it) }
        val deleteParams = comment.deleteActionParams?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(
                IllegalStateException("Yalnız öz şərhlərinizi silə bilərsiniz.")
            )
        innertubeClient.deleteComment(deleteParams, countryCode, languageCode)
    }

    suspend fun processPendingActions(): Int = withContext(Dispatchers.IO) {
        if (!isSignedInWithYouTubeSession()) return@withContext 0
        val accountId = authRepository.currentAccountId()
        val pending = database.pendingAccountActionDao().getAllSync(accountId)
        var succeeded = 0
        for (action in pending) {
            val res: Result<Unit> = when (action.actionType) {
                ACTION_LIKE -> innertubeClient.setVideoLike(action.targetId, true).onSuccess {
                    val decoded = runCatching {
                        metadataJson.decodeFromString<QueuedVideoMetadata>(action.extraParam)
                    }.getOrNull()
                    database.likedVideosDao().like(
                        LikedVideoEntity(
                            videoId = action.targetId,
                            url = decoded?.url?.ifBlank { action.secondaryId } ?: action.secondaryId,
                            title = decoded?.title?.ifBlank { "YouTube Video" } ?: "YouTube Video",
                            channelName = decoded?.channelName.orEmpty(),
                            thumbnailUrl = decoded?.thumbnailUrl
                                ?.ifBlank { "https://i.ytimg.com/vi/${action.targetId}/hqdefault.jpg" }
                                ?: "https://i.ytimg.com/vi/${action.targetId}/hqdefault.jpg",
                            durationText = decoded?.durationText.orEmpty(),
                            accountId = accountId
                        )
                    )
                }
                ACTION_UNLIKE -> innertubeClient.setVideoLike(action.targetId, false).onSuccess {
                    database.likedVideosDao().unlike(action.targetId, accountId)
                }
                ACTION_SUBSCRIBE -> innertubeClient.setChannelSubscription(action.targetId, true).map { }.onSuccess {
                    database.subscriptionDao().subscribe(
                        SubscribedChannelEntity(
                            channelUrl = "https://www.youtube.com/channel/${action.targetId}",
                            channelName = action.secondaryId.ifBlank { "YouTube Kanalı" },
                            avatarUrl = action.extraParam,
                            channelId = action.targetId,
                            isSyncedFromAccount = true,
                            lastSyncedAt = System.currentTimeMillis(),
                            accountId = accountId
                        )
                    )
                }
                ACTION_UNSUBSCRIBE -> innertubeClient.setChannelSubscription(action.targetId, false).map { }.onSuccess {
                    database.subscriptionDao().unsubscribe(
                        "https://www.youtube.com/channel/${action.targetId}",
                        action.targetId,
                        accountId
                    )
                }
                ACTION_PLAYLIST_ADD -> innertubeClient.addVideoToPlaylist(action.targetId, action.secondaryId).map { }
                ACTION_PLAYLIST_REMOVE -> innertubeClient.removeVideoFromPlaylist(
                    playlistId = action.targetId,
                    videoId = action.secondaryId,
                    knownSetVideoId = action.extraParam.ifBlank { null }
                )
                else -> Result.success(Unit)
            }
            if (res.isSuccess) {
                database.pendingAccountActionDao().deleteByKey(action.actionKey, accountId)
                succeeded++
            } else if (res.exceptionOrNull() !is AccountTransientNetworkException || action.retryCount >= 3) {
                database.pendingAccountActionDao().deleteByKey(action.actionKey, accountId)
            } else {
                database.pendingAccountActionDao().upsert(action.copy(retryCount = action.retryCount + 1))
            }
        }
        succeeded
    }

    fun scheduleBackgroundAccountSync(immediate: Boolean = true) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        runCatching {
            val wm = WorkManager.getInstance(appContext)
            if (immediate) {
                val oneTime = OneTimeWorkRequestBuilder<YouTubeAccountSyncWorker>()
                    .setConstraints(constraints)
                    .build()
                wm.enqueueUniqueWork(
                    UNIQUE_ONETIME_SYNC_WORK,
                    ExistingWorkPolicy.REPLACE,
                    oneTime
                )
            }
            val periodic = PeriodicWorkRequestBuilder<YouTubeAccountSyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_SYNC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                periodic
            )
        }
    }

    private suspend fun queuePendingAction(action: PendingAccountActionEntity) {
        database.pendingAccountActionDao().upsert(action)
        scheduleBackgroundAccountSync(immediate = true)
    }

    companion object {
        private const val ACCOUNT_CACHE_TTL_MS = 3L * 60L * 1000L
        private const val UNIQUE_ONETIME_SYNC_WORK = "yt_go_account_sync_now"
        private const val UNIQUE_PERIODIC_SYNC_WORK = "yt_go_account_sync_periodic"

        const val OFFICIAL_WATCH_HISTORY_LIMITATION_AZ =
            "Rəsmi YouTube Data API v3 izləmə tarixçəsini oxumağı və yazmağı dəstəkləmir. " +
                "Google Web sessiyası aktiv olduqda əvvəlki tarixçəniz yalnız baxış üçün göstərilir; " +
                "yeni izlədiyiniz videolar isə bu hesab profilinizdə saxlanılır."

        const val ACTION_LIKE = "LIKE"
        const val ACTION_UNLIKE = "UNLIKE"
        const val ACTION_SUBSCRIBE = "SUBSCRIBE"
        const val ACTION_UNSUBSCRIBE = "UNSUBSCRIBE"
        const val ACTION_PLAYLIST_ADD = "PLAYLIST_ADD"
        const val ACTION_PLAYLIST_REMOVE = "PLAYLIST_REMOVE"
    }
}
