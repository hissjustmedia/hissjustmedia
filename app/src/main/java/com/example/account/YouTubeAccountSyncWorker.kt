package com.example.account

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.YouTubeGoApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class YouTubeAccountSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as? YouTubeGoApp ?: return@withContext Result.failure()
        val repo = app.accountRepository

        if (!repo.isSignedInWithYouTubeSession()) {
            return@withContext Result.success()
        }

        val pendingCount = repo.processPendingActions()
        val subsResult = repo.refreshSubscriptions(force = true)
        val likesResult = repo.refreshLikedVideos(force = true)
        val playlistsResult = repo.refreshUserPlaylists(force = true)

        val errors = listOfNotNull(
            subsResult.exceptionOrNull(),
            likesResult.exceptionOrNull(),
            playlistsResult.exceptionOrNull()
        )
        when {
            errors.any { it is AccountAuthRequiredException } -> Result.failure()
            errors.any { it is AccountTransientNetworkException } && runAttemptCount < 3 -> Result.retry()
            pendingCount > 0 || subsResult.isSuccess || likesResult.isSuccess || playlistsResult.isSuccess -> Result.success()
            else -> Result.success()
        }
    }
}
