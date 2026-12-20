package com.example.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

@OptIn(UnstableApi::class)
object MediaCacheProvider {
    private const val CACHE_DIR_NAME = "media_cache"
    private const val MAX_MEDIA_CACHE_BYTES = 128L * 1024L * 1024L // 128 MB LRU media cache

    @Volatile
    private var simpleCache: SimpleCache? = null

    fun getSimpleCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val appContext = context.applicationContext
                val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_MEDIA_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(appContext)
                SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
            }
        }
    }

    fun getCacheSizeBytes(context: Context): Long {
        return runCatching {
            val existing = simpleCache
            if (existing != null) {
                existing.cacheSpace
            } else {
                folderSize(File(context.applicationContext.cacheDir, CACHE_DIR_NAME))
            }
        }.getOrDefault(0L)
    }

    fun clearCache(context: Context) {
        runCatching {
            val cache = simpleCache
            if (cache != null) {
                cache.keys.toList().forEach { key ->
                    runCatching { cache.removeResource(key) }
                }
            } else {
                File(context.applicationContext.cacheDir, CACHE_DIR_NAME).deleteRecursively()
            }
        }
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.listFiles()?.forEach { file ->
            total += if (file.isDirectory) folderSize(file) else file.length()
        }
        return total
    }
}
