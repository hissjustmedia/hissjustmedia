package com.example.data.local

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "watch_history", primaryKeys = ["accountId", "videoId"])
data class WatchHistoryEntity(
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationText: String,
    val watchedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "guest") val accountId: String = "guest"
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "liked_videos", primaryKeys = ["accountId", "videoId"])
data class LikedVideoEntity(
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationText: String,
    val likedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "guest") val accountId: String = "guest"
)

@Entity(tableName = "user_playlists")
data class UserPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val remotePlaylistId: String? = null,
    val isWatchLater: Boolean = false,
    val videoCount: Int = 0,
    val syncedAt: Long = 0L,
    @ColumnInfo(defaultValue = "guest") val accountId: String = "guest"
)

@Entity(tableName = "playlist_items", primaryKeys = ["playlistId", "videoId"])
data class PlaylistVideoEntity(
    val playlistId: Long,
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationText: String,
    val addedAt: Long = System.currentTimeMillis(),
    val setVideoId: String? = null
)

@Entity(tableName = "subscriptions", primaryKeys = ["accountId", "channelUrl"])
data class SubscribedChannelEntity(
    val channelUrl: String,
    val channelName: String,
    val avatarUrl: String,
    val subscribedAt: Long = System.currentTimeMillis(),
    val channelId: String = "",
    val isSyncedFromAccount: Boolean = false,
    val lastSyncedAt: Long = 0L,
    @ColumnInfo(defaultValue = "guest") val accountId: String = "guest",
    @ColumnInfo(defaultValue = "") val handle: String = ""
)

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history WHERE accountId = :accountId ORDER BY watchedAt DESC LIMIT 200")
    fun observeAll(accountId: String = "guest"): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE accountId = :accountId ORDER BY watchedAt DESC LIMIT 200")
    suspend fun getAllSync(accountId: String = "guest"): List<WatchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(items: List<WatchHistoryEntity>)

    @Query("DELETE FROM watch_history WHERE accountId = :accountId AND videoId = :videoId")
    suspend fun deleteById(videoId: String, accountId: String = "guest")

    @Query("DELETE FROM watch_history WHERE accountId = :accountId")
    suspend fun clearAll(accountId: String = "guest")
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 25")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface LikedVideosDao {
    @Query("SELECT * FROM liked_videos WHERE accountId = :accountId ORDER BY likedAt DESC")
    fun observeAll(accountId: String = "guest"): Flow<List<LikedVideoEntity>>

    @Query("SELECT * FROM liked_videos WHERE accountId = :accountId ORDER BY likedAt DESC")
    suspend fun getAllSync(accountId: String = "guest"): List<LikedVideoEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM liked_videos WHERE accountId = :accountId AND videoId = :videoId)")
    fun observeIsLiked(videoId: String, accountId: String = "guest"): Flow<Boolean>

    @Query("SELECT * FROM liked_videos WHERE accountId = :accountId AND videoId = :videoId LIMIT 1")
    suspend fun getByIdSync(videoId: String, accountId: String = "guest"): LikedVideoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun like(item: LikedVideoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LikedVideoEntity>)

    @Query("DELETE FROM liked_videos WHERE accountId = :accountId AND videoId = :videoId")
    suspend fun unlike(videoId: String, accountId: String = "guest")

    @Query("DELETE FROM liked_videos WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Transaction
    suspend fun replaceLikedVideos(accountId: String, items: List<LikedVideoEntity>) {
        deleteAllForAccount(accountId)
        if (items.isNotEmpty()) {
            upsertAll(items)
        }
    }
}

data class VideoSaveCountRow(
    val videoId: String,
    val saveCount: Int
)

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM user_playlists WHERE accountId = :accountId ORDER BY isWatchLater DESC, createdAt ASC")
    fun observePlaylists(accountId: String = "guest"): Flow<List<UserPlaylistEntity>>

    @Query("SELECT * FROM user_playlists WHERE accountId = :accountId ORDER BY isWatchLater DESC, createdAt ASC")
    suspend fun getAllPlaylistsSync(accountId: String = "guest"): List<UserPlaylistEntity>

    @Query("SELECT * FROM user_playlists WHERE accountId = :accountId AND remotePlaylistId = :remotePlaylistId LIMIT 1")
    suspend fun getByRemoteId(remotePlaylistId: String, accountId: String = "guest"): UserPlaylistEntity?

    @Query("SELECT * FROM user_playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getById(playlistId: Long): UserPlaylistEntity?

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY addedAt DESC")
    fun observePlaylistVideos(playlistId: Long): Flow<List<PlaylistVideoEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY addedAt DESC")
    suspend fun getPlaylistVideosSync(playlistId: Long): List<PlaylistVideoEntity>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId AND videoId = :videoId LIMIT 1")
    suspend fun getPlaylistVideo(playlistId: Long, videoId: String): PlaylistVideoEntity?

    @Query(
        "SELECT pi.playlistId FROM playlist_items pi " +
            "INNER JOIN user_playlists up ON pi.playlistId = up.id " +
            "WHERE pi.videoId = :videoId AND up.accountId = :accountId"
    )
    fun observePlaylistIdsForVideo(videoId: String, accountId: String = "guest"): Flow<List<Long>>

    @Query(
        "SELECT pi.playlistId FROM playlist_items pi " +
            "INNER JOIN user_playlists up ON pi.playlistId = up.id " +
            "WHERE pi.videoId = :videoId AND up.accountId = :accountId"
    )
    suspend fun getPlaylistIdsForVideoSync(videoId: String, accountId: String = "guest"): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createPlaylist(playlist: UserPlaylistEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addVideoToPlaylist(item: PlaylistVideoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addVideosToPlaylist(items: List<PlaylistVideoEntity>)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: String)

    @Query(
        "DELETE FROM playlist_items WHERE videoId = :videoId " +
            "AND playlistId IN (SELECT id FROM user_playlists WHERE accountId = :accountId AND remotePlaylistId IS NOT NULL)"
    )
    suspend fun clearRemoteMembershipForVideo(videoId: String, accountId: String = "guest")

    @Query(
        "SELECT DISTINCT pi.videoId FROM playlist_items pi " +
            "INNER JOIN user_playlists up ON pi.playlistId = up.id " +
            "WHERE up.accountId = :accountId"
    )
    fun observeSavedVideoIds(accountId: String = "guest"): Flow<List<String>>

    @Query(
        "SELECT pi.videoId AS videoId, COUNT(DISTINCT pi.playlistId) AS saveCount " +
            "FROM playlist_items pi " +
            "INNER JOIN user_playlists up ON pi.playlistId = up.id " +
            "WHERE up.accountId = :accountId " +
            "GROUP BY pi.videoId"
    )
    fun observeSavedVideoCounts(accountId: String = "guest"): Flow<List<VideoSaveCountRow>>

    @Query("DELETE FROM user_playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clearPlaylistItems(playlistId: Long)

    @Transaction
    suspend fun replacePlaylistVideos(playlistId: Long, items: List<PlaylistVideoEntity>) {
        clearPlaylistItems(playlistId)
        if (items.isNotEmpty()) {
            addVideosToPlaylist(items)
        }
    }

    @Transaction
    suspend fun deletePlaylistWithItems(playlistId: Long) {
        clearPlaylistItems(playlistId)
        deletePlaylist(playlistId)
    }
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions WHERE accountId = :accountId ORDER BY subscribedAt DESC, channelName ASC")
    fun observeAll(accountId: String = "guest"): Flow<List<SubscribedChannelEntity>>

    @Query("SELECT * FROM subscriptions WHERE accountId = :accountId ORDER BY subscribedAt DESC, channelName ASC")
    suspend fun getAllSync(accountId: String = "guest"): List<SubscribedChannelEntity>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM subscriptions WHERE accountId = :accountId " +
            "AND (channelUrl = :channelUrl OR (:channelId != '' AND channelId = :channelId)))"
    )
    fun observeIsSubscribed(channelUrl: String, channelId: String = "", accountId: String = "guest"): Flow<Boolean>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM subscriptions WHERE accountId = :accountId " +
            "AND (channelUrl = :channelUrl OR (:channelId != '' AND channelId = :channelId)))"
    )
    suspend fun isSubscribedSync(channelUrl: String, channelId: String = "", accountId: String = "guest"): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun subscribe(channel: SubscribedChannelEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(channels: List<SubscribedChannelEntity>)

    @Query(
        "DELETE FROM subscriptions WHERE accountId = :accountId " +
            "AND (channelUrl = :channelUrl OR (:channelId != '' AND channelId = :channelId))"
    )
    suspend fun unsubscribe(channelUrl: String, channelId: String = "", accountId: String = "guest")

    @Query("DELETE FROM subscriptions WHERE accountId = :accountId AND isSyncedFromAccount = 1")
    suspend fun deleteAllSyncedFromAccount(accountId: String = "guest")

    @Transaction
    suspend fun replaceSyncedSubscriptions(accountId: String, channels: List<SubscribedChannelEntity>) {
        deleteAllSyncedFromAccount(accountId)
        if (channels.isNotEmpty()) {
            upsertAll(channels)
        }
    }
}

@Entity(tableName = "video_shares")
data class VideoShareEntity(
    @PrimaryKey val videoId: String,
    val shareCount: Long = 0L,
    val lastSharedAt: Long = System.currentTimeMillis()
)

@Dao
interface VideoShareDao {
    @Query("SELECT shareCount FROM video_shares WHERE videoId = :videoId")
    fun observeShareCount(videoId: String): Flow<Long?>

    @Query("SELECT * FROM video_shares")
    fun observeAll(): Flow<List<VideoShareEntity>>

    @Query("SELECT shareCount FROM video_shares WHERE videoId = :videoId")
    suspend fun getShareCountSync(videoId: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: VideoShareEntity)

    @Transaction
    suspend fun incrementShare(videoId: String, nowMs: Long = System.currentTimeMillis()) {
        val current = getShareCountSync(videoId) ?: 0L
        upsert(
            VideoShareEntity(
                videoId = videoId,
                shareCount = current + 1L,
                lastSharedAt = nowMs
            )
        )
    }
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val durationSeconds: Long,
    val durationText: String,
    val isShort: Boolean,
    val aspectRatio: Float,
    val mediaType: String, // VIDEO_MP4, AUDIO_MP3, THUMBNAIL_JPG, THUMBNAIL_PNG
    val qualityLabel: String,
    val mimeType: String,
    val videoStreamUrl: String,
    val audioStreamUrl: String,
    val thumbnailSourceUrl: String,
    val clientUserAgent: String,
    val targetBitrateKbps: Int,
    val expectedTotalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val progressPercent: Int,
    val status: String, // QUEUED, DOWNLOADING, MUXING, PAUSED, COMPLETED, FAILED
    val errorMessage: String? = null,
    val localFilePath: String = "",
    val localThumbnailPath: String = "",
    val cachedCommentsJson: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE videoId = :videoId ORDER BY createdAt DESC")
    fun observeByVideoId(videoId: String): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE videoId = :videoId AND status = 'COMPLETED' ORDER BY completedAt DESC")
    suspend fun getCompletedForVideo(videoId: String): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'DOWNLOADING', 'MUXING')")
    suspend fun getInProgressSync(): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadEntity)

    @Query(
        "UPDATE downloads SET downloadedBytes = :downloadedBytes, expectedTotalBytes = :expectedTotalBytes, " +
            "progressPercent = :progressPercent, speedBytesPerSec = :speedBytesPerSec, status = :status " +
            "WHERE id = :id"
    )
    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        expectedTotalBytes: Long,
        progressPercent: Int,
        speedBytesPerSec: Long,
        status: String
    )

    @Query("UPDATE downloads SET status = :status, errorMessage = :errorMessage, speedBytesPerSec = 0 WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, errorMessage: String? = null)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Entity(tableName = "saved_remote_playlists", primaryKeys = ["accountId", "playlistId"])
data class SavedPlaylistEntity(
    val playlistId: String,
    val url: String,
    val title: String,
    val uploaderName: String,
    val uploaderAvatarUrl: String,
    val thumbnailUrl: String,
    val streamCount: Long,
    val viewCountText: String,
    val isAlbum: Boolean,
    val savedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "guest") val accountId: String = "guest"
)

@Dao
interface SavedPlaylistDao {
    @Query("SELECT * FROM saved_remote_playlists WHERE accountId = :accountId ORDER BY savedAt DESC")
    fun observeAll(accountId: String = "guest"): Flow<List<SavedPlaylistEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_remote_playlists WHERE accountId = :accountId AND playlistId = :playlistId)")
    fun observeIsSaved(playlistId: String, accountId: String = "guest"): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(item: SavedPlaylistEntity)

    @Query("DELETE FROM saved_remote_playlists WHERE accountId = :accountId AND playlistId = :playlistId")
    suspend fun unsave(playlistId: String, accountId: String = "guest")
}

@Entity(tableName = "pending_account_actions", primaryKeys = ["accountId", "actionKey"])
data class PendingAccountActionEntity(
    val actionKey: String,
    val actionType: String, // LIKE, UNLIKE, SUBSCRIBE, UNSUBSCRIBE, PLAYLIST_ADD, PLAYLIST_REMOVE
    val targetId: String,
    val secondaryId: String = "",
    val extraParam: String = "",
    val retryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "guest") val accountId: String = "guest"
)

@Dao
interface PendingAccountActionDao {
    @Query("SELECT * FROM pending_account_actions WHERE accountId = :accountId ORDER BY createdAt ASC")
    suspend fun getAllSync(accountId: String = "guest"): List<PendingAccountActionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(action: PendingAccountActionEntity)

    @Query("DELETE FROM pending_account_actions WHERE accountId = :accountId AND actionKey = :actionKey")
    suspend fun deleteByKey(actionKey: String, accountId: String = "guest")

    @Query("DELETE FROM pending_account_actions WHERE accountId = :accountId")
    suspend fun clearAll(accountId: String = "guest")
}

@Database(
    entities = [
        WatchHistoryEntity::class,
        SearchHistoryEntity::class,
        LikedVideoEntity::class,
        UserPlaylistEntity::class,
        PlaylistVideoEntity::class,
        SubscribedChannelEntity::class,
        VideoShareEntity::class,
        DownloadEntity::class,
        SavedPlaylistEntity::class,
        PendingAccountActionEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class YouTubeGoDatabase : RoomDatabase() {
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun likedVideosDao(): LikedVideosDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun videoShareDao(): VideoShareDao
    abstract fun downloadDao(): DownloadDao
    abstract fun savedPlaylistDao(): SavedPlaylistDao
    abstract fun pendingAccountActionDao(): PendingAccountActionDao

    companion object {
        @Volatile
        private var INSTANCE: YouTubeGoDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `video_shares` (
                        `videoId` TEXT NOT NULL,
                        `shareCount` INTEGER NOT NULL,
                        `lastSharedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`videoId`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloads` (
                        `id` TEXT NOT NULL,
                        `videoId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `channelName` TEXT NOT NULL,
                        `channelUrl` TEXT NOT NULL,
                        `channelAvatarUrl` TEXT NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `durationText` TEXT NOT NULL,
                        `isShort` INTEGER NOT NULL,
                        `aspectRatio` REAL NOT NULL,
                        `mediaType` TEXT NOT NULL,
                        `qualityLabel` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `videoStreamUrl` TEXT NOT NULL,
                        `audioStreamUrl` TEXT NOT NULL,
                        `thumbnailSourceUrl` TEXT NOT NULL,
                        `clientUserAgent` TEXT NOT NULL,
                        `targetBitrateKbps` INTEGER NOT NULL,
                        `expectedTotalBytes` INTEGER NOT NULL,
                        `downloadedBytes` INTEGER NOT NULL,
                        `speedBytesPerSec` INTEGER NOT NULL,
                        `progressPercent` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `localFilePath` TEXT NOT NULL,
                        `localThumbnailPath` TEXT NOT NULL,
                        `cachedCommentsJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_remote_playlists` (
                        `playlistId` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `uploaderName` TEXT NOT NULL,
                        `uploaderAvatarUrl` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `streamCount` INTEGER NOT NULL,
                        `viewCountText` TEXT NOT NULL,
                        `isAlbum` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_playlists` ADD COLUMN `remotePlaylistId` TEXT")
                db.execSQL("ALTER TABLE `user_playlists` ADD COLUMN `isWatchLater` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `user_playlists` ADD COLUMN `videoCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `user_playlists` ADD COLUMN `syncedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `playlist_items` ADD COLUMN `setVideoId` TEXT")
                db.execSQL("ALTER TABLE `subscriptions` ADD COLUMN `channelId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `subscriptions` ADD COLUMN `isSyncedFromAccount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `subscriptions` ADD COLUMN `lastSyncedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_account_actions` (
                        `actionKey` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `targetId` TEXT NOT NULL,
                        `secondaryId` TEXT NOT NULL,
                        `extraParam` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`actionKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. watch_history -> composite PK (accountId, videoId)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_history_v6` (
                        `videoId` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `channelName` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `durationText` TEXT NOT NULL,
                        `watchedAt` INTEGER NOT NULL,
                        `accountId` TEXT NOT NULL DEFAULT 'guest',
                        PRIMARY KEY(`accountId`, `videoId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `watch_history_v6` (`videoId`, `url`, `title`, `channelName`, `thumbnailUrl`, `durationText`, `watchedAt`, `accountId`) " +
                        "SELECT `videoId`, `url`, `title`, `channelName`, `thumbnailUrl`, `durationText`, `watchedAt`, 'guest' FROM `watch_history`"
                )
                db.execSQL("DROP TABLE `watch_history`")
                db.execSQL("ALTER TABLE `watch_history_v6` RENAME TO `watch_history`")

                // 2. liked_videos -> composite PK (accountId, videoId)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `liked_videos_v6` (
                        `videoId` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `channelName` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `durationText` TEXT NOT NULL,
                        `likedAt` INTEGER NOT NULL,
                        `accountId` TEXT NOT NULL DEFAULT 'guest',
                        PRIMARY KEY(`accountId`, `videoId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `liked_videos_v6` (`videoId`, `url`, `title`, `channelName`, `thumbnailUrl`, `durationText`, `likedAt`, `accountId`) " +
                        "SELECT `videoId`, `url`, `title`, `channelName`, `thumbnailUrl`, `durationText`, `likedAt`, 'guest' FROM `liked_videos`"
                )
                db.execSQL("DROP TABLE `liked_videos`")
                db.execSQL("ALTER TABLE `liked_videos_v6` RENAME TO `liked_videos`")

                // 3. user_playlists -> add accountId column preserving existing ids for playlist_items
                db.execSQL("ALTER TABLE `user_playlists` ADD COLUMN `accountId` TEXT NOT NULL DEFAULT 'guest'")

                // 4. subscriptions -> composite PK (accountId, channelUrl)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subscriptions_v6` (
                        `channelUrl` TEXT NOT NULL,
                        `channelName` TEXT NOT NULL,
                        `avatarUrl` TEXT NOT NULL,
                        `subscribedAt` INTEGER NOT NULL,
                        `channelId` TEXT NOT NULL,
                        `isSyncedFromAccount` INTEGER NOT NULL,
                        `lastSyncedAt` INTEGER NOT NULL,
                        `accountId` TEXT NOT NULL DEFAULT 'guest',
                        PRIMARY KEY(`accountId`, `channelUrl`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `subscriptions_v6` (`channelUrl`, `channelName`, `avatarUrl`, `subscribedAt`, `channelId`, `isSyncedFromAccount`, `lastSyncedAt`, `accountId`) " +
                        "SELECT `channelUrl`, `channelName`, `avatarUrl`, `subscribedAt`, `channelId`, `isSyncedFromAccount`, `lastSyncedAt`, 'guest' FROM `subscriptions`"
                )
                db.execSQL("DROP TABLE `subscriptions`")
                db.execSQL("ALTER TABLE `subscriptions_v6` RENAME TO `subscriptions`")

                // 5. saved_remote_playlists -> composite PK (accountId, playlistId)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_remote_playlists_v6` (
                        `playlistId` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `uploaderName` TEXT NOT NULL,
                        `uploaderAvatarUrl` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `streamCount` INTEGER NOT NULL,
                        `viewCountText` TEXT NOT NULL,
                        `isAlbum` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        `accountId` TEXT NOT NULL DEFAULT 'guest',
                        PRIMARY KEY(`accountId`, `playlistId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `saved_remote_playlists_v6` (`playlistId`, `url`, `title`, `uploaderName`, `uploaderAvatarUrl`, `thumbnailUrl`, `streamCount`, `viewCountText`, `isAlbum`, `savedAt`, `accountId`) " +
                        "SELECT `playlistId`, `url`, `title`, `uploaderName`, `uploaderAvatarUrl`, `thumbnailUrl`, `streamCount`, `viewCountText`, `isAlbum`, `savedAt`, 'guest' FROM `saved_remote_playlists`"
                )
                db.execSQL("DROP TABLE `saved_remote_playlists`")
                db.execSQL("ALTER TABLE `saved_remote_playlists_v6` RENAME TO `saved_remote_playlists`")

                // 6. pending_account_actions -> composite PK (accountId, actionKey)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_account_actions_v6` (
                        `actionKey` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `targetId` TEXT NOT NULL,
                        `secondaryId` TEXT NOT NULL,
                        `extraParam` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `accountId` TEXT NOT NULL DEFAULT 'guest',
                        PRIMARY KEY(`accountId`, `actionKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `pending_account_actions_v6` (`actionKey`, `actionType`, `targetId`, `secondaryId`, `extraParam`, `retryCount`, `createdAt`, `accountId`) " +
                        "SELECT `actionKey`, `actionType`, `targetId`, `secondaryId`, `extraParam`, `retryCount`, `createdAt`, 'guest' FROM `pending_account_actions`"
                )
                db.execSQL("DROP TABLE `pending_account_actions`")
                db.execSQL("ALTER TABLE `pending_account_actions_v6` RENAME TO `pending_account_actions`")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `subscriptions` ADD COLUMN `handle` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): YouTubeGoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    YouTubeGoDatabase::class.java,
                    "youtube_go_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
