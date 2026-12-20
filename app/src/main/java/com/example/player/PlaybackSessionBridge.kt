package com.example.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.VideoItem
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Pure Kotlin queue & history navigator so Next / Previous controls work reliably across
 * background notification, lock screen, Bluetooth headsets, and in-app UI.
 */
class PlaybackQueueNavigator(
    private val maxHistorySize: Int = 25
) {
    private val previousStack = ArrayDeque<VideoItem>()
    private val recentIds = ArrayDeque<String>()
    private var explicitQueue: List<VideoItem> = emptyList()

    @Synchronized
    fun setExplicitQueue(items: List<VideoItem>) {
        explicitQueue = items.distinctBy { it.id }
    }

    @Synchronized
    fun pushPrevious(video: VideoItem) {
        if (video.id.isBlank()) return
        if (previousStack.lastOrNull()?.id != video.id) {
            previousStack.addLast(video)
            while (previousStack.size > maxHistorySize) {
                previousStack.removeFirst()
            }
        }
        recordVisitedId(video.id)
    }

    @Synchronized
    fun popPrevious(): VideoItem? {
        return if (previousStack.isNotEmpty()) previousStack.removeLast() else null
    }

    @Synchronized
    fun hasPrevious(): Boolean = previousStack.isNotEmpty()

    @Synchronized
    fun recordVisitedId(videoId: String) {
        if (videoId.isBlank()) return
        if (recentIds.lastOrNull() != videoId) {
            recentIds.addLast(videoId)
            while (recentIds.size > maxHistorySize) {
                recentIds.removeFirst()
            }
        }
    }

    @Synchronized
    fun pickNext(
        currentVideoId: String,
        relatedVideos: List<VideoItem>
    ): VideoItem? {
        if (explicitQueue.isNotEmpty()) {
            val currentIdx = explicitQueue.indexOfFirst { it.id == currentVideoId }
            if (currentIdx >= 0 && currentIdx + 1 < explicitQueue.size) {
                return explicitQueue[currentIdx + 1]
            }
            val unplayedFromQueue = explicitQueue.firstOrNull {
                it.id != currentVideoId && it.id !in recentIds
            }
            if (unplayedFromQueue != null) return unplayedFromQueue
        }

        return relatedVideos.firstOrNull { it.id != currentVideoId && it.id !in recentIds }
            ?: relatedVideos.firstOrNull { it.id != currentVideoId }
            ?: relatedVideos.firstOrNull()
    }

    @Synchronized
    fun addToQueue(currentVideo: VideoItem?, video: VideoItem) {
        if (video.id.isBlank()) return
        val mutable = explicitQueue.toMutableList()
        if (mutable.isEmpty() && currentVideo != null && currentVideo.id.isNotBlank() && currentVideo.id != video.id) {
            mutable.add(currentVideo)
        }
        if (mutable.none { it.id == video.id }) {
            mutable.add(video)
        }
        explicitQueue = mutable
    }

    @Synchronized
    fun removeFromQueue(videoId: String) {
        if (videoId.isBlank()) return
        explicitQueue = explicitQueue.filterNot { it.id == videoId }
    }

    @Synchronized
    fun getUpcomingQueue(
        currentVideoId: String,
        relatedVideos: List<VideoItem>
    ): List<VideoItem> {
        val result = mutableListOf<VideoItem>()
        if (explicitQueue.isNotEmpty()) {
            val idx = explicitQueue.indexOfFirst { it.id == currentVideoId }
            val afterCurrent = if (idx >= 0) explicitQueue.drop(idx + 1) else explicitQueue
            afterCurrent.filter { it.id != currentVideoId }.forEach { result.add(it) }
        }
        val existingIds = result.mapTo(mutableSetOf()) { it.id }
        relatedVideos.forEach { rel ->
            if (rel.id != currentVideoId && existingIds.add(rel.id)) {
                result.add(rel)
            }
        }
        return result
    }

    @Synchronized
    fun clear() {
        previousStack.clear()
        recentIds.clear()
        explicitQueue = emptyList()
    }
}

/**
 * Shared process-wide bridge connecting ExoPlayer, YouTubePlaybackService (MediaSessionService),
 * PlayerViewModel, and ShortsViewModel for single-player background audio/video coordination.
 */
@OptIn(UnstableApi::class)
object PlaybackSessionBridge {

    @Volatile
    private var sharedPlayer: ExoPlayer? = null

    @Volatile
    private var controllerFuture: ListenableFuture<MediaController>? = null

    @Volatile
    private var onSkipNextHandler: (() -> Unit)? = null

    @Volatile
    private var onSkipPreviousHandler: (() -> Unit)? = null

    @Volatile
    private var canSkipNextProvider: (() -> Boolean)? = null

    @Volatile
    private var canSkipPreviousProvider: (() -> Boolean)? = null

    private val externalPlaybackStopListeners = CopyOnWriteArraySet<() -> Unit>()

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        return sharedPlayer ?: synchronized(this) {
            sharedPlayer ?: run {
                val appContext = context.applicationContext
                val audioAttrs = AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build()

                ExoPlayer.Builder(appContext)
                    .setLoadControl(
                        DefaultLoadControl.Builder()
                            .setBufferDurationsMs(4_000, 30_000, 300, 800)
                            .setPrioritizeTimeOverSizeThresholds(true)
                            .build()
                    )
                    .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
                    .setHandleAudioBecomingNoisy(true)
                    .setWakeMode(C.WAKE_MODE_NETWORK)
                    .build()
                    .also { sharedPlayer = it }
            }
        }
    }

    fun registerNavigationHandlers(
        onSkipNext: () -> Unit,
        onSkipPrevious: () -> Unit,
        canSkipNext: () -> Boolean,
        canSkipPrevious: () -> Boolean
    ) {
        onSkipNextHandler = onSkipNext
        onSkipPreviousHandler = onSkipPrevious
        canSkipNextProvider = canSkipNext
        canSkipPreviousProvider = canSkipPrevious
    }

    fun unregisterNavigationHandlers() {
        onSkipNextHandler = null
        onSkipPreviousHandler = null
        canSkipNextProvider = null
        canSkipPreviousProvider = null
    }

    fun addOnMainPlaybackStartedListener(listener: () -> Unit) {
        externalPlaybackStopListeners.add(listener)
    }

    fun removeOnMainPlaybackStartedListener(listener: () -> Unit) {
        externalPlaybackStopListeners.remove(listener)
    }

    fun notifyMainPlaybackActive() {
        externalPlaybackStopListeners.forEach { listener ->
            runCatching { listener.invoke() }
        }
    }

    fun canSkipNext(): Boolean = canSkipNextProvider?.invoke() ?: false

    fun canSkipPrevious(): Boolean = canSkipPreviousProvider?.invoke() ?: true

    fun requestSkipNext() {
        onSkipNextHandler?.invoke()
    }

    fun requestSkipPrevious() {
        onSkipPreviousHandler?.invoke()
    }

    fun ensureMediaSessionConnected(context: Context) {
        val appContext = context.applicationContext
        if (controllerFuture == null) {
            synchronized(this) {
                if (controllerFuture == null) {
                    val token = SessionToken(
                        appContext,
                        ComponentName(appContext, YouTubePlaybackService::class.java)
                    )
                    controllerFuture = MediaController.Builder(appContext, token).buildAsync()
                }
            }
        }
        // Also ensure service is started cleanly if app is in foreground
        runCatching {
            appContext.startService(Intent(appContext, YouTubePlaybackService::class.java))
        }
    }

    fun stopServiceAndClearController(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            controllerFuture?.let { MediaController.releaseFuture(it) }
        }
        controllerFuture = null
        runCatching {
            appContext.stopService(Intent(appContext, YouTubePlaybackService::class.java))
        }
    }

    fun onServiceDestroyed() {
        // Keep shared ExoPlayer alive for in-process UI reuse; controller will rebind on next play
    }
}
