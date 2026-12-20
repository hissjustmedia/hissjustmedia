package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.account.YouTubeAccountInnertubeClient
import com.example.account.YouTubeAccountRepository
import com.example.account.YouTubeWebSessionProvider
import com.example.auth.AuthRepository
import com.example.data.api.GlobalMusicChartRepository
import com.example.data.api.YouTubeDataApiRepository
import com.example.data.api.YoutubeService
import com.example.data.download.DownloadAnalyzer
import com.example.data.download.DownloadManager
import com.example.data.extractor.NewPipeRepository
import com.example.data.extractor.OkHttpDownloader
import com.example.data.local.SettingsRepository
import com.example.data.local.YouTubeGoDatabase
import com.example.data.model.SupportedCountries
import com.example.data.remote.RemoteConfigManager
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class YouTubeGoApp : Application(), ImageLoaderFactory {

    lateinit var downloader: OkHttpDownloader
        private set
    lateinit var newPipeRepository: NewPipeRepository
        private set
    lateinit var dataApiRepository: YouTubeDataApiRepository
        private set
    lateinit var youtubeService: YoutubeService
        private set
    lateinit var globalMusicChartRepository: GlobalMusicChartRepository
        private set
    lateinit var database: YouTubeGoDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var downloadAnalyzer: DownloadAnalyzer
        private set
    lateinit var downloadManager: DownloadManager
        private set
    lateinit var remoteConfigManager: RemoteConfigManager
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var accountRepository: YouTubeAccountRepository
        private set

    override fun onCreate() {
        super.onCreate()
        downloader = OkHttpDownloader.getInstance(this)
        val defaultCountry = SupportedCountries.detectDeviceCountry(this).code
        NewPipe.init(
            downloader,
            Localization("en", defaultCountry),
            ContentCountry(defaultCountry)
        )
        newPipeRepository = NewPipeRepository()
        dataApiRepository = YouTubeDataApiRepository(this, downloader.streamClient)
        youtubeService = YoutubeService(
            context = this,
            httpClient = downloader.streamClient,
            dataApiRepository = dataApiRepository,
            newPipeRepository = newPipeRepository
        )
        globalMusicChartRepository = GlobalMusicChartRepository(
            dataApiRepository = dataApiRepository,
            newPipeRepository = newPipeRepository,
            httpClient = downloader.streamClient
        )
        database = YouTubeGoDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        downloadAnalyzer = DownloadAnalyzer(
            newPipeRepository = newPipeRepository,
            httpClient = downloader.streamClient
        )
        downloadManager = DownloadManager(
            context = this,
            downloadDao = database.downloadDao(),
            httpClient = downloader.streamClient
        )
        remoteConfigManager = RemoteConfigManager(
            context = this,
            baseHttpClient = downloader.streamClient
        )
        remoteConfigManager.initializeAndSyncOnLaunch()
        authRepository = AuthRepository(
            appContext = this,
            httpClient = downloader.streamClient
        )
        val webSessionProvider = YouTubeWebSessionProvider(httpClient = downloader.streamClient)
        val accountInnertubeClient = YouTubeAccountInnertubeClient(
            sessionProvider = webSessionProvider,
            okHttpClient = downloader.streamClient
        )
        accountRepository = YouTubeAccountRepository(
            appContext = this,
            database = database,
            authRepository = authRepository,
            sessionProvider = webSessionProvider,
            innertubeClient = accountInnertubeClient
        )
    }

    fun updateRegionalLocalization(languageCode: String, countryCode: String) {
        val country = countryCode.uppercase().ifBlank { SupportedCountries.detectDeviceCountry(this).code }
        runCatching {
            // Keep NewPipeExtractor hl="en" so StreamInfoItem.viewCount parses English suffixes (K/M/B) accurately;
            // ContentCountry stays localized and AzFormatters formats displayed text into the selected language.
            NewPipe.setPreferredLocalization(Localization("en", country))
            NewPipe.setPreferredContentCountry(ContentCountry(country))
        }
    }

    override fun newImageLoader(): ImageLoader {
        // RAM & disk optimized Coil ImageLoader
        return ImageLoader.Builder(this)
            .okHttpClient(downloader.client)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .crossfade(120)
            .respectCacheHeaders(false)
            .build()
    }
}
