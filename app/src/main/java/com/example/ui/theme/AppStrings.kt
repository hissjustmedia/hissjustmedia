package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.model.HomeFilter
import com.example.data.model.SearchFilter
import com.example.data.model.TrendingCategory
import com.example.data.model.VideoQualityPreference
import java.util.Locale

data class AppStrings(
    val languageCode: String,
    val navHome: String,
    val navShorts: String,
    val navPosts: String,
    val navMusic: String,
    val navTrending: String,
    val navYou: String,
    val filterAll: String,
    val filterVideos: String,
    val filterShorts: String,
    val filterMixes: String,
    val filterPlaylists: String,
    val filterPodcasts: String,
    val filterReleases: String,
    val filterPosts: String,
    val filterLive: String,
    val searchFilterChannels: String,
    val searchFilterMusic: String,
    val trendingNow: String,
    val trendingMusic: String,
    val trendingGames: String,
    val trendingMovies: String,
    val loadingContent: String,
    val loadingShorts: String,
    val loadingMore: String,
    val loadMoreVideos: String,
    val retry: String,
    val refresh: String,
    val search: String,
    val moreOptions: String,
    val back: String,
    val close: String,
    val clear: String,
    val liveBadge: String,
    val mixBadge: String,
    val playlistBadge: String,
    val videosSuffix: String,
    val tracksMixHint: String,
    val shortsTitle: String,
    val originalAudio: String,
    val like: String,
    val dislike: String,
    val comment: String,
    val share: String,
    val playlistAction: String,
    val play: String,
    val pause: String,
    val tvConnectToast: String,
    val noNotificationsToast: String,
    val noMixesFound: String,
    val noShortsFound: String,
    val noContentFound: String,
    val searchPlaceholder: String,
    val recentSearches: String,
    val clearAll: String,
    val searchEmptyHint: String,
    val musicSubtitle: String,
    val popularTopicSongs: String,
    val newTopicReleases: String,
    val albumSingleTracks: String,
    val officialAlbums: String,
    val topicChannels: String,
    val youEmptyTitle: String,
    val youEmptyBody: String,
    val settings: String,
    val about: String,
    val language: String,
    val contentLanguage: String,
    val country: String,
    val autoLabel: String,
    val appearanceMode: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDark: String,
    val autoVideoQuality: String,
    val shortsAutoPlayTitle: String,
    val shortsAutoPlaySubtitle: String,
    val watchHistoryTitle: String,
    val watchHistorySubtitle: String,
    val clearWatchHistoryTitle: String,
    val clearWatchHistorySubtitle: String,
    val clearCacheTitle: String,
    val cacheCurrentSizePrefix: String,
    val notificationsTitle: String,
    val notificationsSubtitle: String,
    val playlistLoadError: String,
    val globalMusicTop100Title: String,
    val globalChartLastUpdated: String,
    val globalChartNextRefresh: String,
    val globalChartEmptyError: String
) {
    fun homeFilterLabel(filter: HomeFilter): String = when (filter) {
        HomeFilter.ALL -> filterAll
        HomeFilter.VIDEOS -> filterVideos
        HomeFilter.MIXES -> filterMixes
        HomeFilter.PLAYLISTS -> filterPlaylists
        HomeFilter.PODCASTS -> filterPodcasts
        HomeFilter.RELEASES -> filterReleases
        HomeFilter.POSTS -> filterPosts
        HomeFilter.LIVE -> filterLive
    }

    fun trendingCategoryLabel(category: TrendingCategory): String = when (category) {
        TrendingCategory.NOW -> trendingNow
        TrendingCategory.MUSIC -> trendingMusic
        TrendingCategory.GAMES -> trendingGames
        TrendingCategory.MOVIES -> trendingMovies
    }

    fun trendingVideosHeading(): String = when (languageCode.trim().lowercase(Locale.US)) {
        "az" -> "Trend videolar"
        "tr" -> "Trend videolar"
        "ru" -> "Популярные видео"
        "uk" -> "Популярні відео"
        "uz" -> "Trend videolar"
        "kk" -> "Тренд видеолар"
        "de" -> "Angesagte Videos"
        "fr" -> "Vidéos tendances"
        "es" -> "Videos en tendencia"
        "ar" -> "الفيديوهات الرائجة"
        else -> "Trending videos"
    }

    fun searchFilterLabel(filter: SearchFilter): String = when (filter) {
        SearchFilter.ALL -> filterAll
        SearchFilter.VIDEOS -> filterVideos
        SearchFilter.SHORTS -> filterShorts
        SearchFilter.CHANNELS -> searchFilterChannels
        SearchFilter.MUSIC -> searchFilterMusic
        SearchFilter.PLAYLISTS -> filterPlaylists
        SearchFilter.PODCASTS -> filterPodcasts
    }

    fun themeLabel(mode: AppThemeMode): String = when (mode) {
        AppThemeMode.SYSTEM -> themeSystem
        AppThemeMode.LIGHT -> themeLight
        AppThemeMode.DARK -> themeDark
    }

    fun qualityLabel(pref: VideoQualityPreference): String = when (pref) {
        VideoQualityPreference.AUTO -> autoLabel
        else -> pref.labelAz
    }

    fun trendingRankHashtag(category: TrendingCategory, rank: Int): String {
        val base = languageCode.trim().lowercase(Locale.US).substringBefore("-")
        return when (base) {
            "az" -> when (category) {
                TrendingCategory.MUSIC -> "Musiqi trendlərində #$rank"
                TrendingCategory.GAMES -> "Oyun trendlərində #$rank"
                TrendingCategory.MOVIES -> "Film trendlərində #$rank"
                TrendingCategory.NOW -> "Trenddə #$rank"
            }
            "tr" -> when (category) {
                TrendingCategory.MUSIC -> "Müzik trendlerinde #$rank"
                TrendingCategory.GAMES -> "Oyun trendlerinde #$rank"
                TrendingCategory.MOVIES -> "Film trendlerinde #$rank"
                TrendingCategory.NOW -> "Trendlerde #$rank"
            }
            "ru" -> when (category) {
                TrendingCategory.MUSIC -> "#$rank в трендах музыки"
                TrendingCategory.GAMES -> "#$rank в трендах игр"
                TrendingCategory.MOVIES -> "#$rank в трендах фильмов"
                TrendingCategory.NOW -> "#$rank в тренде"
            }
            "uk" -> when (category) {
                TrendingCategory.MUSIC -> "#$rank у трендах музики"
                TrendingCategory.GAMES -> "#$rank у трендах ігор"
                TrendingCategory.MOVIES -> "#$rank у трендах фільмів"
                TrendingCategory.NOW -> "#$rank у тренді"
            }
            "uz" -> when (category) {
                TrendingCategory.MUSIC -> "Musiqa trendlarida #$rank"
                TrendingCategory.GAMES -> "O'yin trendlarida #$rank"
                TrendingCategory.MOVIES -> "Film trendlarida #$rank"
                TrendingCategory.NOW -> "Trendda #$rank"
            }
            "kk" -> when (category) {
                TrendingCategory.MUSIC -> "Музыка трендтерінде #$rank"
                TrendingCategory.GAMES -> "Ойын трендтерінде #$rank"
                TrendingCategory.MOVIES -> "Фильм трендтерінде #$rank"
                TrendingCategory.NOW -> "Трендте #$rank"
            }
            "de" -> when (category) {
                TrendingCategory.MUSIC -> "#$rank der Musiktrends"
                TrendingCategory.GAMES -> "#$rank der Gaming-Trends"
                TrendingCategory.MOVIES -> "#$rank der Filmtrends"
                TrendingCategory.NOW -> "#$rank der Trends"
            }
            "fr" -> when (category) {
                TrendingCategory.MUSIC -> "#$rank des tendances Musique"
                TrendingCategory.GAMES -> "#$rank des tendances Jeux vidéo"
                TrendingCategory.MOVIES -> "#$rank des tendances Films"
                TrendingCategory.NOW -> "#$rank des tendances"
            }
            "es" -> when (category) {
                TrendingCategory.MUSIC -> "#$rank en Tendencias de música"
                TrendingCategory.GAMES -> "#$rank en Tendencias de videojuegos"
                TrendingCategory.MOVIES -> "#$rank en Tendencias de películas"
                TrendingCategory.NOW -> "#$rank en Tendencias"
            }
            "ar" -> when (category) {
                TrendingCategory.MUSIC -> "#$rank في المحتوى الرائج للموسيقى"
                TrendingCategory.GAMES -> "#$rank في المحتوى الرائج للألعاب"
                TrendingCategory.MOVIES -> "#$rank في المحتوى الرائج للأفلام"
                TrendingCategory.NOW -> "#$rank في المحتوى الرائج"
            }
            else -> when (category) {
                TrendingCategory.MUSIC -> "#$rank on Trending for music"
                TrendingCategory.GAMES -> "#$rank on Trending for gaming"
                TrendingCategory.MOVIES -> "#$rank on Trending for movies"
                TrendingCategory.NOW -> "#$rank on Trending"
            }
        }
    }

    companion object {
        fun forLanguage(code: String): AppStrings {
            val base = code.trim().lowercase(Locale.US).substringBefore("-")
            return when (base) {
                "az" -> AZ
                "tr" -> TR
                "ru" -> RU
                "de" -> DE
                "fr" -> FR
                "es" -> ES
                "uk" -> UK
                "uz" -> UZ
                "kk" -> KK
                "ar" -> AR
                "en" -> EN
                else -> EN.copy(languageCode = code)
            }
        }

        private val AZ = AppStrings(
            languageCode = "az",
            navHome = "Ana səhifə",
            navShorts = "Shorts",
            navPosts = "Postlar",
            navMusic = "Music",
            navTrending = "Trenddə olan",
            navYou = "Siz",
            filterAll = "Hamısı",
            filterVideos = "Videolar",
            filterShorts = "Shorts",
            filterMixes = "Miksler",
            filterPlaylists = "Playlistlər",
            filterPodcasts = "Podkastlar",
            filterReleases = "Buraxılışlar",
            filterPosts = "Postlar",
            filterLive = "Canlı yayımlar",
            searchFilterChannels = "Kanallar",
            searchFilterMusic = "Musiqilər",
            trendingNow = "İndi",
            trendingMusic = "Musiqi",
            trendingGames = "Oyunlar",
            trendingMovies = "Filmlər",
            loadingContent = "Məzmun yüklənir...",
            loadingShorts = "Shorts yüklənir...",
            loadingMore = "Yüklənir...",
            loadMoreVideos = "Daha çox video yüklə",
            retry = "Yenidən cəhd et",
            refresh = "Yenilə",
            search = "Axtarış",
            moreOptions = "Daha çox seçim",
            back = "Geri",
            close = "Bağla",
            clear = "Təmizlə",
            liveBadge = "CANLI",
            mixBadge = "Miks",
            playlistBadge = "Playlist",
            videosSuffix = "video",
            tracksMixHint = "YouTube Miks",
            shortsTitle = "Shorts",
            originalAudio = "Orijinal səs",
            like = "Bəyən",
            dislike = "Bəyənmə",
            comment = "Şərh",
            share = "Paylaş",
            playlistAction = "Playlist",
            play = "Oynat",
            pause = "Dayandır",
            tvConnectToast = "Smart TV-yə qoşulma axtarılır...",
            noNotificationsToast = "Yeni bildiriş yoxdur",
            noMixesFound = "Hazırda musiqi miksləri tapılmadı.",
            noShortsFound = "Shorts videoları tapılmadı.",
            noContentFound = "Bu kateqoriyada məzmun tapılmadı.",
            searchPlaceholder = "Video, Shorts, kanal, musiqi axtar...",
            recentSearches = "Son axtarışlar",
            clearAll = "Hamısını sil",
            searchEmptyHint = "İstənilən video, Shorts, musiqi və ya kanalı axtarın",
            musicSubtitle = "YouTube Music • Artist – Topic və rəsmi buraxılışlar",
            popularTopicSongs = "Populyar Topic mahnıları",
            newTopicReleases = "Yeni Topic buraxılışları",
            albumSingleTracks = "Albom və singl trekləri",
            officialAlbums = "Rəsmi albom və singl buraxılışları",
            topicChannels = "Artist – Topic kanalları",
            youEmptyTitle = "Siz bölməsi hələlik boşdur",
            youEmptyBody = "Bütün əsas video, Shorts, Music, Trending və Axtarış funksiyaları giriş etmədən tam işləkdir.",
            settings = "Ayarlar",
            about = "Haqqında",
            language = "Tətbiq dili",
            contentLanguage = "Tətbiq dili",
            country = "Məkan",
            autoLabel = "Avtomatik",
            appearanceMode = "Görünüş",
            themeSystem = "Sistemə uyğun",
            themeLight = "Açıq rejim",
            themeDark = "Qaranlıq rejim",
            autoVideoQuality = "Keyfiyyət",
            shortsAutoPlayTitle = "Shorts avtomatik oynatma",
            shortsAutoPlaySubtitle = "Shorts bitdikdə növbəti videoya keç",
            watchHistoryTitle = "Video tarixçəsi",
            watchHistorySubtitle = "İzlədiyiniz videoları cihazda yadda saxla",
            clearWatchHistoryTitle = "Video tarixçəsini təmizlə",
            clearWatchHistorySubtitle = "Yadda saxlanılan baxış tarixçəsini sil",
            clearCacheTitle = "Keşin təmizlənməsi",
            cacheCurrentSizePrefix = "Hazırkı keş ölçüsü:",
            notificationsTitle = "Bildirişlər",
            notificationsSubtitle = "Yeni videolar və trend yenilikləri",
            playlistLoadError = "Playlist yüklənə bilmədi.",
            globalMusicTop100Title = "Dünyanın Ən Yaxşı 100 Musiqi Videosu",
            globalChartLastUpdated = "Son yenilənmə",
            globalChartNextRefresh = "Növbəti yenilənmə",
            globalChartEmptyError = "Qlobal musiqi reytinqi hazırda əlçatan deyil."
        )

        private val EN = AppStrings(
            languageCode = "en",
            navHome = "Home",
            navShorts = "Shorts",
            navPosts = "Posts",
            navMusic = "Music",
            navTrending = "Trending",
            navYou = "You",
            filterAll = "All",
            filterVideos = "Videos",
            filterShorts = "Shorts",
            filterMixes = "Mixes",
            filterPlaylists = "Playlists",
            filterPodcasts = "Podcasts",
            filterReleases = "Releases",
            filterPosts = "Posts",
            filterLive = "Live",
            searchFilterChannels = "Channels",
            searchFilterMusic = "Music",
            trendingNow = "Now",
            trendingMusic = "Music",
            trendingGames = "Gaming",
            trendingMovies = "Movies",
            loadingContent = "Loading content...",
            loadingShorts = "Loading Shorts...",
            loadingMore = "Loading...",
            loadMoreVideos = "Load more videos",
            retry = "Try again",
            refresh = "Refresh",
            search = "Search",
            moreOptions = "More options",
            back = "Back",
            close = "Close",
            clear = "Clear",
            liveBadge = "LIVE",
            mixBadge = "Mix",
            playlistBadge = "Playlist",
            videosSuffix = "videos",
            tracksMixHint = "YouTube Mix",
            shortsTitle = "Shorts",
            originalAudio = "Original sound",
            like = "Like",
            dislike = "Dislike",
            comment = "Comment",
            share = "Share",
            playlistAction = "Playlist",
            play = "Play",
            pause = "Pause",
            tvConnectToast = "Searching for Smart TV...",
            noNotificationsToast = "No new notifications",
            noMixesFound = "No YouTube mixes found right now.",
            noShortsFound = "No Shorts videos found.",
            noContentFound = "No content found in this category.",
            searchPlaceholder = "Search videos, Shorts, channels, music...",
            recentSearches = "Recent searches",
            clearAll = "Clear all",
            searchEmptyHint = "Search any video, Shorts, music or channel",
            musicSubtitle = "YouTube Music • Artist – Topic & official releases",
            popularTopicSongs = "Popular Topic tracks",
            newTopicReleases = "New Topic releases",
            albumSingleTracks = "Album & single tracks",
            officialAlbums = "Official albums & singles",
            topicChannels = "Artist – Topic channels",
            youEmptyTitle = "Your library is empty for now",
            youEmptyBody = "Videos, Shorts, Music, Trending and Search work without signing in.",
            settings = "Settings",
            about = "About",
            language = "Language",
            contentLanguage = "App & content language",
            country = "Country",
            autoLabel = "Auto",
            appearanceMode = "Appearance",
            themeSystem = "System default",
            themeLight = "Light mode",
            themeDark = "Dark mode",
            autoVideoQuality = "Default video quality",
            shortsAutoPlayTitle = "Shorts auto-advance",
            shortsAutoPlaySubtitle = "Play next Short automatically when finished",
            watchHistoryTitle = "Watch history",
            watchHistorySubtitle = "Save watched videos locally on device",
            clearWatchHistoryTitle = "Clear watch history",
            clearWatchHistorySubtitle = "Delete saved watch history",
            clearCacheTitle = "Clear cache",
            cacheCurrentSizePrefix = "Current cache size:",
            notificationsTitle = "Notifications",
            notificationsSubtitle = "New videos and trending updates",
            playlistLoadError = "Could not load playlist.",
            globalMusicTop100Title = "Global Top 100 Music Videos",
            globalChartLastUpdated = "Last updated",
            globalChartNextRefresh = "Next update",
            globalChartEmptyError = "Global music chart is currently unavailable."
        )

        private val TR = AppStrings(
            languageCode = "tr",
            navHome = "Ana Sayfa",
            navShorts = "Shorts",
            navPosts = "Gönderiler",
            navMusic = "Müzik",
            navTrending = "Trendler",
            navYou = "Siz",
            filterAll = "Tümü",
            filterVideos = "Videolar",
            filterShorts = "Shorts",
            filterMixes = "Miksler",
            filterPlaylists = "Oynatma listeleri",
            filterPodcasts = "Podcast'ler",
            filterReleases = "Yayınlar",
            filterPosts = "Gönderiler",
            filterLive = "Canlı",
            searchFilterChannels = "Kanallar",
            searchFilterMusic = "Müzikler",
            trendingNow = "Şimdi",
            trendingMusic = "Müzik",
            trendingGames = "Oyun",
            trendingMovies = "Filmler",
            loadingContent = "İçerik yükleniyor...",
            loadingShorts = "Shorts yükleniyor...",
            loadingMore = "Yükleniyor...",
            loadMoreVideos = "Daha fazla video yükle",
            retry = "Tekrar dene",
            refresh = "Yenile",
            search = "Ara",
            moreOptions = "Diğer seçenekler",
            back = "Geri",
            close = "Kapat",
            clear = "Temizle",
            liveBadge = "CANLI",
            mixBadge = "Miks",
            playlistBadge = "Liste",
            videosSuffix = "video",
            tracksMixHint = "YouTube Miks",
            shortsTitle = "Shorts",
            originalAudio = "Orijinal ses",
            like = "Beğen",
            dislike = "Beğenme",
            comment = "Yorum",
            share = "Paylaş",
            playlistAction = "Liste",
            play = "Oynat",
            pause = "Duraklat",
            tvConnectToast = "Smart TV bağlantısı aranıyor...",
            noNotificationsToast = "Yeni bildirim yok",
            noMixesFound = "Şu anda müzik miksi bulunamadı.",
            noShortsFound = "Shorts videosu bulunamadı.",
            noContentFound = "Bu kategoride içerik bulunamadı.",
            searchPlaceholder = "Video, Shorts, kanal, müzik ara...",
            recentSearches = "Son aramalar",
            clearAll = "Tümünü temizle",
            searchEmptyHint = "İstediğiniz video, Shorts, müzik veya kanalı arayın",
            musicSubtitle = "YouTube Music • Artist – Topic ve resmi yayınlar",
            popularTopicSongs = "Popüler Topic şarkıları",
            newTopicReleases = "Yeni Topic yayınları",
            albumSingleTracks = "Albüm ve tekli parçalar",
            officialAlbums = "Resmi albüm ve tekliler",
            topicChannels = "Artist – Topic kanalları",
            youEmptyTitle = "Siz sekmesi şimdilik boş",
            youEmptyBody = "Video, Shorts, Müzik, Trendler ve Arama özellikleri oturum açmadan çalışır.",
            settings = "Ayarlar",
            about = "Hakkında",
            language = "Dil",
            contentLanguage = "Uygulama ve içerik dili",
            country = "Ülke",
            autoLabel = "Otomatik",
            appearanceMode = "Görünüm modu",
            themeSystem = "Sisteme uygun",
            themeLight = "Açık mod",
            themeDark = "Karanlık mod",
            autoVideoQuality = "Varsayılan video kalitesi",
            shortsAutoPlayTitle = "Shorts otomatik oynatma",
            shortsAutoPlaySubtitle = "Bitince sonraki Short videosuna geç",
            watchHistoryTitle = "İzleme geçmişi",
            watchHistorySubtitle = "İzlenen videoları cihazda sakla",
            clearWatchHistoryTitle = "İzleme geçmişini temizle",
            clearWatchHistorySubtitle = "Kayıtlı izleme geçmişini sil",
            clearCacheTitle = "Önbelleği temizle",
            cacheCurrentSizePrefix = "Mevcut önbellek boyutu:",
            notificationsTitle = "Bildirimler",
            notificationsSubtitle = "Yeni videolar ve trend güncellemeleri",
            playlistLoadError = "Oynatma listesi yüklenemedi.",
            globalMusicTop100Title = "Dünyanın En İyi 100 Müzik Videosu",
            globalChartLastUpdated = "Son güncelleme",
            globalChartNextRefresh = "Sonraki güncelleme",
            globalChartEmptyError = "Küresel müzik listesi şu anda kullanılamıyor."
        )

        private val RU = AppStrings(
            languageCode = "ru",
            navHome = "Главная",
            navShorts = "Shorts",
            navPosts = "Записи",
            navMusic = "Музыка",
            navTrending = "В тренде",
            navYou = "Вы",
            filterAll = "Все",
            filterVideos = "Видео",
            filterShorts = "Shorts",
            filterMixes = "Миксы",
            filterPlaylists = "Плейлисты",
            filterPodcasts = "Подкасты",
            filterReleases = "Релизы",
            filterPosts = "Записи",
            filterLive = "Эфиры",
            searchFilterChannels = "Каналы",
            searchFilterMusic = "Музыка",
            trendingNow = "Сейчас",
            trendingMusic = "Музыка",
            trendingGames = "Игры",
            trendingMovies = "Фильмы",
            loadingContent = "Загрузка контента...",
            loadingShorts = "Загрузка Shorts...",
            loadingMore = "Загрузка...",
            loadMoreVideos = "Загрузить ещё",
            retry = "Повторить",
            refresh = "Обновить",
            search = "Поиск",
            moreOptions = "Ещё",
            back = "Назад",
            close = "Закрыть",
            clear = "Очистить",
            liveBadge = "ЭФИР",
            mixBadge = "Микс",
            playlistBadge = "Плейлист",
            videosSuffix = "видео",
            tracksMixHint = "YouTube Микс",
            shortsTitle = "Shorts",
            originalAudio = "Оригинальный звук",
            like = "Нравится",
            dislike = "Не нрав.",
            comment = "Комм.",
            share = "Подел.",
            playlistAction = "В лист",
            play = "Воспроизвести",
            pause = "Пауза",
            tvConnectToast = "Поиск Smart TV...",
            noNotificationsToast = "Нет новых уведомлений",
            noMixesFound = "Миксы пока не найдены.",
            noShortsFound = "Видео Shorts не найдены.",
            noContentFound = "В этой категории ничего не найдено.",
            searchPlaceholder = "Поиск видео, Shorts, каналов, музыки...",
            recentSearches = "Недавние запросы",
            clearAll = "Очистить всё",
            searchEmptyHint = "Ищите видео, Shorts, музыку или каналы",
            musicSubtitle = "YouTube Music • Artist – Topic и релизы",
            popularTopicSongs = "Популярные треки Topic",
            newTopicReleases = "Новые релизы Topic",
            albumSingleTracks = "Альбомы и синглы",
            officialAlbums = "Официальные альбомы",
            topicChannels = "Каналы Artist – Topic",
            youEmptyTitle = "Раздел «Вы» пока пуст",
            youEmptyBody = "Видео, Shorts, Музыка, Тренды и Поиск работают без входа.",
            settings = "Настройки",
            about = "О приложении",
            language = "Язык",
            contentLanguage = "Язык приложения и контента",
            country = "Страна",
            autoLabel = "Авто",
            appearanceMode = "Тема оформления",
            themeSystem = "Системная",
            themeLight = "Светлая",
            themeDark = "Тёмная",
            autoVideoQuality = "Качество видео по умолчанию",
            shortsAutoPlayTitle = "Автопроигрывание Shorts",
            shortsAutoPlaySubtitle = "Переключать на следующий Short автоматически",
            watchHistoryTitle = "История просмотров",
            watchHistorySubtitle = "Сохранять историю на устройстве",
            clearWatchHistoryTitle = "Очистить историю",
            clearWatchHistorySubtitle = "Удалить сохранённую историю просмотров",
            clearCacheTitle = "Очистить кэш",
            cacheCurrentSizePrefix = "Текущий размер кэша:",
            notificationsTitle = "Уведомления",
            notificationsSubtitle = "Новые видео и тренды",
            playlistLoadError = "Не удалось загрузить плейлист.",
            globalMusicTop100Title = "100 лучших музыкальных видео в мире",
            globalChartLastUpdated = "Обновлено",
            globalChartNextRefresh = "Следующее обновление",
            globalChartEmptyError = "Глобальный музыкальный чарт сейчас недоступен."
        )

        private val DE = EN.copy(
            languageCode = "de",
            navHome = "Start",
            navPosts = "Beiträge",
            navMusic = "Musik",
            navTrending = "Trends",
            navYou = "Mein Bereich",
            filterAll = "Alle",
            filterVideos = "Videos",
            filterMixes = "Mixe",
            filterPlaylists = "Playlists",
            filterReleases = "Releases",
            filterPosts = "Beiträge",
            filterLive = "Live",
            searchFilterChannels = "Kanäle",
            searchFilterMusic = "Musik",
            trendingNow = "Jetzt",
            trendingMusic = "Musik",
            trendingGames = "Gaming",
            trendingMovies = "Filme",
            settings = "Einstellungen",
            language = "Sprache",
            country = "Land",
            globalMusicTop100Title = "Top 100 Musikvideos weltweit",
            globalChartLastUpdated = "Zuletzt aktualisiert",
            globalChartNextRefresh = "Nächste Aktualisierung",
            globalChartEmptyError = "Die globalen Musikcharts sind derzeit nicht verfügbar."
        )

        private val FR = EN.copy(
            languageCode = "fr",
            navHome = "Accueil",
            navPosts = "Posts",
            navMusic = "Musique",
            navTrending = "Tendances",
            navYou = "Vous",
            filterAll = "Tout",
            filterVideos = "Vidéos",
            filterMixes = "Mix",
            filterPlaylists = "Playlists",
            filterReleases = "Sorties",
            filterPosts = "Posts",
            filterLive = "En direct",
            searchFilterChannels = "Chaînes",
            searchFilterMusic = "Musique",
            trendingNow = "Maintenant",
            trendingMusic = "Musique",
            trendingGames = "Jeux vidéo",
            trendingMovies = "Films",
            settings = "Paramètres",
            language = "Langue",
            country = "Pays",
            globalMusicTop100Title = "Top 100 mondial des clips musicaux",
            globalChartLastUpdated = "Dernière mise à jour",
            globalChartNextRefresh = "Prochaine mise à jour",
            globalChartEmptyError = "Le classement musical mondial est actuellement indisponible."
        )

        private val ES = EN.copy(
            languageCode = "es",
            navHome = "Inicio",
            navPosts = "Publicaciones",
            navMusic = "Música",
            navTrending = "Tendencias",
            navYou = "Tú",
            filterAll = "Todo",
            filterVideos = "Videos",
            filterMixes = "Mixes",
            filterPlaylists = "Listas",
            filterReleases = "Lanzamientos",
            filterPosts = "Publicaciones",
            filterLive = "En vivo",
            searchFilterChannels = "Canales",
            searchFilterMusic = "Música",
            trendingNow = "Ahora",
            trendingMusic = "Música",
            trendingGames = "Videojuegos",
            trendingMovies = "Películas",
            settings = "Ajustes",
            language = "Idioma",
            country = "País",
            globalMusicTop100Title = "Top 100 mundial de videos musicales",
            globalChartLastUpdated = "Última actualización",
            globalChartNextRefresh = "Próxima actualización",
            globalChartEmptyError = "La lista musical global no está disponible en este momento."
        )

        private val UK = RU.copy(
            languageCode = "uk",
            navHome = "Головна",
            navPosts = "Дописи",
            navMusic = "Музика",
            navTrending = "У тренді",
            navYou = "Ви",
            filterAll = "Усі",
            filterVideos = "Відео",
            filterMixes = "Мікси",
            filterPlaylists = "Плейлисти",
            trendingNow = "Зараз",
            trendingMusic = "Музика",
            trendingGames = "Ігри",
            trendingMovies = "Фільми",
            settings = "Налаштування",
            language = "Мова",
            country = "Країна",
            globalMusicTop100Title = "100 найкращих музичних відео світу",
            globalChartLastUpdated = "Оновлено",
            globalChartNextRefresh = "Наступне оновлення",
            globalChartEmptyError = "Глобальний музичний чарт зараз недоступний."
        )

        private val UZ = AZ.copy(
            languageCode = "uz",
            navHome = "Bosh sahifa",
            navPosts = "Postlar",
            navMusic = "Musiqa",
            navTrending = "Trendda",
            navYou = "Siz",
            filterAll = "Barchasi",
            filterVideos = "Videolar",
            filterMixes = "Mikslar",
            filterPlaylists = "Pleylistlar",
            trendingNow = "Hozir",
            trendingMusic = "Musiqa",
            trendingGames = "O'yinlar",
            trendingMovies = "Filmlar",
            moreOptions = "Ko'proq",
            settings = "Sozlamalar",
            language = "Til",
            country = "Davlat",
            globalMusicTop100Title = "Dunyoning Eng Yaxshi 100 Musiqa Videosi",
            globalChartLastUpdated = "So'nggi yangilanish",
            globalChartNextRefresh = "Keyingi yangilanish",
            globalChartEmptyError = "Global musiqa reytingi hozircha mavjud emas."
        )

        private val KK = RU.copy(
            languageCode = "kk",
            navHome = "Басты бет",
            navPosts = "Жазбалар",
            navMusic = "Музыка",
            navTrending = "Трендтер",
            navYou = "Сіз",
            filterAll = "Барлығы",
            filterVideos = "Бейнелер",
            filterMixes = "Микстер",
            filterPlaylists = "Ойнату тізімдері",
            trendingNow = "Қазір",
            trendingMusic = "Музыка",
            trendingGames = "Ойындар",
            trendingMovies = "Фильмдер",
            moreOptions = "Қосымша",
            settings = "Баптаулар",
            language = "Тіл",
            country = "Ел",
            globalMusicTop100Title = "Әлемнің Үздік 100 Музыкалық Бейнесі",
            globalChartLastUpdated = "Соңғы жаңарту",
            globalChartNextRefresh = "Келесі жаңарту",
            globalChartEmptyError = "Жаһандық музыкалық чарт қазір қолжетімсіз."
        )

        private val AR = EN.copy(
            languageCode = "ar",
            navHome = "الرئيسية",
            navPosts = "المنشورات",
            navMusic = "الموسيقى",
            navTrending = "المحتوى الرائج",
            navYou = "أنت",
            filterAll = "الكل",
            filterVideos = "فيديوهات",
            filterMixes = "مزيج",
            filterPlaylists = "قوائم التشغيل",
            trendingNow = "الآن",
            trendingMusic = "موسيقى",
            trendingGames = "ألعاب فيديو",
            trendingMovies = "أفلام",
            moreOptions = "خيارات إضافية",
            settings = "الإعدادات",
            language = "اللغة",
            country = "البلد",
            globalMusicTop100Title = "أفضل 100 فيديو موسيقي في العالم",
            globalChartLastUpdated = "آخر تحديث",
            globalChartNextRefresh = "التحديث التالي",
            globalChartEmptyError = "قائمة الموسيقى العالمية غير متوفرة حاليًا."
        )
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings.forLanguage("az") }
