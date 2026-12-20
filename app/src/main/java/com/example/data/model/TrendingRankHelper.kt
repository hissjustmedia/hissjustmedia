package com.example.data.model

sealed interface FeaturedHashtagItem {
    data class GlobalMusicChart(
        val rank: Int,
        val label: String = "#$rank"
    ) : FeaturedHashtagItem

    data class Trending(
        val badge: TrendingBadgeInfo,
        val label: String
    ) : FeaturedHashtagItem

    data class Ordinary(
        val hashtag: String
    ) : FeaturedHashtagItem
}

object TrendingRankHelper {

    val BADGE_CATEGORIES: List<TrendingCategory> = listOf(
        TrendingCategory.MUSIC,
        TrendingCategory.GAMES,
        TrendingCategory.MOVIES
    )

    fun findBestTrendingBadge(
        videoId: String,
        categoryVideos: Map<TrendingCategory, List<VideoItem>>,
        countryCode: String = ""
    ): TrendingBadgeInfo? {
        val targetId = AzFormatters.extractVideoId(videoId).trim()
        if (targetId.isBlank()) return null

        val matches = BADGE_CATEGORIES.mapNotNull { category ->
            val list = categoryVideos[category].orEmpty()
            val index = list.indexOfFirst { item ->
                val itemId = AzFormatters.extractVideoId(item.id.ifBlank { item.url }).trim()
                itemId == targetId
            }
            if (index >= 0) {
                TrendingBadgeInfo(
                    category = category,
                    rank = index + 1,
                    countryCode = countryCode
                )
            } else {
                null
            }
        }

        return matches.minWithOrNull(
            compareBy<TrendingBadgeInfo> { it.rank }
                .thenBy { if (it.category == TrendingCategory.NOW) 1 else 0 }
        )
    }

    private val PURE_RANK_REGEX = Regex("""^#?\d+$""")
    private val GLOBAL_CHART_PREFIX_REGEX = Regex("""#\d+\s+(?:global|top)\b""", RegexOption.IGNORE_CASE)

    fun isGlobalChartHashtag(raw: String?): Boolean {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return false
        val lower = text.lowercase()
        if (lower.contains("on trending") ||
            lower.contains("trenddə") ||
            lower.contains("trendlərində") ||
            lower.contains("trending")
        ) {
            return false
        }
        if (PURE_RANK_REGEX.matches(text)) return true
        return lower.contains("global top") ||
            lower.contains("top music video") ||
            lower.contains("top songs") ||
            lower.contains("qlobal top") ||
            lower.contains("diaqram") ||
            lower.contains("chart") ||
            GLOBAL_CHART_PREFIX_REGEX.containsMatchIn(lower)
    }

    fun extractChartRankFromText(raw: String?): Int? {
        if (!isGlobalChartHashtag(raw)) return null
        val rank = Regex("""#(\d+)""").find(raw.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()
        return rank?.takeIf { it in 1..100 }
    }

    fun parseInnertubeTrendingLabel(rawLabel: String?): TrendingBadgeInfo? {
        val text = rawLabel?.trim().orEmpty()
        if (text.isBlank() || isGlobalChartHashtag(text)) return null
        val rank = Regex("""#(\d+)""").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        val lower = text.lowercase()
        val category = when {
            lower.contains("music") || lower.contains("musiqi") || lower.contains("müzik") || lower.contains("музык") ->
                TrendingCategory.MUSIC
            lower.contains("gam") || lower.contains("oyun") || lower.contains("игр") ->
                TrendingCategory.GAMES
            lower.contains("movie") || lower.contains("film") || lower.contains("кино") ->
                TrendingCategory.MOVIES
            else -> TrendingCategory.NOW
        }
        return TrendingBadgeInfo(category = category, rank = rank, countryCode = "")
    }

    fun buildFeaturedHashtags(
        trendingBadge: TrendingBadgeInfo?,
        descriptionHashtags: List<String>,
        @Suppress("UNUSED_PARAMETER") globalMusicRank: Int? = null,
        innertubeTrendingLabel: String? = null,
        formatTrendingLabel: (TrendingBadgeInfo) -> String
    ): List<FeaturedHashtagItem> {
        val result = ArrayList<FeaturedHashtagItem>(1 + descriptionHashtags.size)
        val effectiveBadge = trendingBadge ?: parseInnertubeTrendingLabel(innertubeTrendingLabel)
        if (effectiveBadge != null && effectiveBadge.rank > 0) {
            result.add(
                FeaturedHashtagItem.Trending(
                    badge = effectiveBadge,
                    label = formatTrendingLabel(effectiveBadge)
                )
            )
        }
        val seen = HashSet<String>()
        descriptionHashtags.forEach { rawTag ->
            val normalized = rawTag.trim()
            if (normalized.isNotEmpty() &&
                !isGlobalChartHashtag(normalized) &&
                seen.add(normalized.lowercase())
            ) {
                result.add(FeaturedHashtagItem.Ordinary(normalized))
            }
        }
        return result
    }
}
