package com.example.link

import android.util.Log
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * YouTube Go daxilində və xaricindən daxil olan YouTube linklərinin
 * mərkəzləşdirilmiş idarəetmə və yönləndirmə meneceri.
 *
 * Linklər heç vaxt xarici YouTube tətbiqinə yönləndirilmir, birbaşa
 * daxili Compose ekranlarına və Media3 ExoPlayer-ə ötürülür.
 */
object YouTubeDeepLinkManager {

    private const val TAG = "YouTubeDeepLinkManager"

    private val _deepLinkEvents = MutableSharedFlow<YouTubeDeepLink>(
        replay = 1,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val deepLinkEvents: SharedFlow<YouTubeDeepLink> = _deepLinkEvents.asSharedFlow()

    @Volatile
    private var pendingLink: YouTubeDeepLink? = null

    /**
     * Xarici Intent (ACTION_VIEW) və ya daxili klik vasitəsilə link qəbul edildikdə çağırılır.
     * @return Əgər link tanınan YouTube linkidirsə `true`, əks halda `false`.
     */
    fun onDeepLinkReceived(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val parsed = YouTubeLinkParser.parse(rawUrl)
        if (parsed != null) {
            Log.d(TAG, "Deep link intercepted: $parsed for rawUrl: $rawUrl")
            pendingLink = parsed
            _deepLinkEvents.tryEmit(parsed)
            return true
        }
        Log.w(TAG, "URL not recognized as a YouTube link: $rawUrl")
        return false
    }

    /**
     * Tətbiq açılışı zamanı növbədə olan linki götürür və təmizləyir.
     */
    fun consumePendingLink(): YouTubeDeepLink? {
        val link = pendingLink
        pendingLink = null
        return link
    }

    /**
     * YouTube Go daxilində (məs. şərhlərdə, təsvirdə, axtarışda) hər hansı linkə toxunduqda
     * birbaşa daxildə açılması üçün köməkçi metod.
     */
    fun openInternal(rawUrl: String): Boolean {
        return onDeepLinkReceived(rawUrl)
    }
}
