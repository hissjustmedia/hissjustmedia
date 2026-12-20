package com.example.data.extractor

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale

data class InnertubePlaylistHeaderMeta(
    val title: String = "",
    val uploaderName: String = "",
    val uploaderUrl: String = "",
    val uploaderAvatarUrl: String = "",
    val coverThumbnailUrl: String = "",
    val viewCountText: String = "",
    val videoCount: Long = -1L,
    val isAlbum: Boolean = false
)

/**
 * Fetches rich YouTube playlist / release-album header metadata via InnerTube `/youtubei/v1/browse`
 * (creator avatar, real playlist/album view count, square album artwork, and Album vs Playlist classification).
 */
object PlaylistInnertubeHelper {

    private val json = Json { ignoreUnknownKeys = true }
    private const val WEB_VERSION = "2.20250219.01.00"

    fun isAlbumPlaylistId(playlistId: String): Boolean {
        val clean = playlistId.trim()
        return clean.startsWith("OLAK5uy_", ignoreCase = true)
    }

    fun fetchHeaderMetadata(
        playlistId: String,
        httpClient: OkHttpClient,
        languageCode: String = "az",
        countryCode: String = "AZ"
    ): InnertubePlaylistHeaderMeta? {
        val cleanId = playlistId.trim()
        if (cleanId.isBlank()) return null

        val browseId = if (cleanId.startsWith("VL", ignoreCase = true)) cleanId else "VL$cleanId"
        val hl = languageCode.ifBlank { "az" }.lowercase(Locale.US)
        val gl = countryCode.ifBlank { "AZ" }.uppercase(Locale.US)

        return runCatching {
            val payload = buildJsonObject {
                put("browseId", browseId)
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", "WEB")
                        put("clientVersion", WEB_VERSION)
                        put("hl", hl)
                        put("gl", gl)
                    }
                }
            }.toString()

            val request = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
                .header("Content-Type", "application/json")
                .header("User-Agent", StreamClientHelper.UA_WEB)
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/playlist?list=$cleanId")
                .header("X-YouTube-Client-Name", "1")
                .header("X-YouTube-Client-Version", WEB_VERSION)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val body = httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@runCatching null
            parseHeaderMetadataFromJson(body, cleanId)
        }.getOrNull()
    }

    fun parseHeaderMetadataFromJson(jsonText: String, playlistId: String): InnertubePlaylistHeaderMeta? {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
        val headerObj = root["header"]?.jsonObject

        // 1. Modern YouTube pageHeaderRenderer -> pageHeaderViewModel
        val pageHeaderVm = headerObj?.get("pageHeaderRenderer")?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("pageHeaderViewModel")?.jsonObject
            ?: findFirstObject(root, "pageHeaderViewModel")

        if (pageHeaderVm != null) {
            val title = pageHeaderVm["title"]?.jsonObject
                ?.get("dynamicTextViewModel")?.jsonObject
                ?.get("text")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                .orEmpty().trim()

            var uploaderName = ""
            var uploaderUrl = ""
            var uploaderAvatar = ""
            var viewCountText = ""
            var videoCount = -1L
            var isAlbum = isAlbumPlaylistId(playlistId)

            val metadataRows = pageHeaderVm["metadata"]?.jsonObject
                ?.get("contentMetadataViewModel")?.jsonObject
                ?.get("metadataRows")?.jsonArray.orEmpty()

            metadataRows.forEach { rowEl ->
                val row = rowEl.jsonObject
                val parts = row["metadataParts"]?.jsonArray.orEmpty()
                parts.forEach { partEl ->
                    val part = partEl.jsonObject
                    val avatarStack = part["avatarStack"]?.jsonObject
                    if (avatarStack != null) {
                        val avatars = avatarStack["avatars"]?.jsonArray.orEmpty()
                        val firstAvatarSources = avatars.firstOrNull()?.jsonObject
                            ?.get("avatarViewModel")?.jsonObject
                            ?.get("image")?.jsonObject
                            ?.get("sources")?.jsonArray
                        if (uploaderAvatar.isBlank()) {
                            uploaderAvatar = bestSourceUrl(firstAvatarSources)
                        }
                        if (uploaderName.isBlank()) {
                            uploaderName = avatarStack["text"]?.jsonObject
                                ?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
                                .removePrefix("by ").trim()
                        }
                    }

                    val textObj = part["text"]?.jsonObject
                    val content = textObj?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    if (content.isNotBlank()) {
                        val lower = content.lowercase(Locale.US)
                        val cmdRuns = textObj?.get("commandRuns")?.jsonArray.orEmpty()
                        val browseId = cmdRuns.firstOrNull()?.jsonObject
                            ?.get("onTap")?.jsonObject
                            ?.get("innertubeCommand")?.jsonObject
                            ?.get("browseEndpoint")?.jsonObject
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()

                        if (browseId.startsWith("UC") && uploaderUrl.isBlank()) {
                            uploaderUrl = "https://www.youtube.com/channel/$browseId"
                            if (uploaderName.isBlank()) {
                                uploaderName = content.removePrefix("by ").trim()
                            }
                        } else if (lower.contains("album") || lower.contains("albom") ||
                            lower == "single" || lower == "ep" || lower.contains("buraxılış")
                        ) {
                            isAlbum = true
                        } else if (isViewCountText(lower)) {
                            viewCountText = formatViewCountAz(content)
                        } else if (isVideoCountText(lower)) {
                            val parsed = extractDigits(content)
                            if (parsed > 0L) videoCount = parsed
                        }
                    }
                }
            }

            // Also look for decoratedAvatarViewModel / avatarViewModel in header
            if (uploaderAvatar.isBlank()) {
                val avatarVm = findFirstObject(pageHeaderVm, "avatarViewModel")
                uploaderAvatar = bestSourceUrl(avatarVm?.get("image")?.jsonObject?.get("sources")?.jsonArray)
            }

            // Cover artwork (square for album, wide or square for playlist)
            val heroThumbVm = pageHeaderVm["heroImage"]?.jsonObject
                ?.get("contentPreviewImageViewModel")?.jsonObject
                ?.get("image")?.jsonObject
                ?.get("sources")?.jsonArray
                ?: findFirstSourcesArray(pageHeaderVm["heroImage"])
            val coverUrl = bestSourceUrl(heroThumbVm)

            if (title.isNotBlank() || uploaderName.isNotBlank() || viewCountText.isNotBlank() || coverUrl.isNotBlank()) {
                return InnertubePlaylistHeaderMeta(
                    title = title,
                    uploaderName = uploaderName,
                    uploaderUrl = uploaderUrl,
                    uploaderAvatarUrl = uploaderAvatar,
                    coverThumbnailUrl = coverUrl,
                    viewCountText = viewCountText,
                    videoCount = videoCount,
                    isAlbum = isAlbum
                )
            }
        }

        // 2. Classic playlistHeaderRenderer fallback
        val plHeader = headerObj?.get("playlistHeaderRenderer")?.jsonObject
            ?: findFirstObject(root, "playlistHeaderRenderer")
        if (plHeader != null) {
            val title = readText(plHeader["title"]?.jsonObject).orEmpty().trim()
            val ownerRuns = plHeader["ownerText"]?.jsonObject?.get("runs")?.jsonArray
            val ownerName = ownerRuns?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val ownerBrowseId = ownerRuns?.firstOrNull()?.jsonObject
                ?.get("navigationEndpoint")?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
            val ownerUrl = if (ownerBrowseId.startsWith("UC")) {
                "https://www.youtube.com/channel/$ownerBrowseId"
            } else ""
            val viewTextRaw = readText(plHeader["viewCountText"]?.jsonObject).orEmpty().trim()
            val numVideosText = readText(plHeader["numVideosText"]?.jsonObject).orEmpty().trim()
            val cover = bestThumbUrl(
                plHeader["playlistHeaderBanner"]?.jsonObject
                    ?.get("heroPlaylistThumbnailRenderer")?.jsonObject
                    ?.get("thumbnail")?.jsonObject
                    ?.get("thumbnails")?.jsonArray
            )
            return InnertubePlaylistHeaderMeta(
                title = title,
                uploaderName = ownerName,
                uploaderUrl = ownerUrl,
                uploaderAvatarUrl = "",
                coverThumbnailUrl = cover,
                viewCountText = if (viewTextRaw.isNotBlank()) formatViewCountAz(viewTextRaw) else "",
                videoCount = extractDigits(numVideosText),
                isAlbum = isAlbumPlaylistId(playlistId)
            )
        }

        return null
    }

    fun formatViewCountAz(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val lower = trimmed.lowercase(Locale.US)
        if (lower.contains("baxış")) return trimmed
        if (lower.contains("no views")) return "0 baxış"
        // Replace English / Russian / Turkish suffixes cleanly
        val numPart = trimmed
            .replace(Regex("""\s*(views?|просмотр(?:ов|а)?|görüntüleme|izlenme)\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        return if (numPart.isNotBlank()) "$numPart baxış" else trimmed
    }

    private fun isViewCountText(lower: String): Boolean {
        return lower.contains("view") ||
            lower.contains("baxış") ||
            lower.contains("просмотр") ||
            lower.contains("görüntüleme")
    }

    private fun isVideoCountText(lower: String): Boolean {
        return lower.contains("video") || lower.contains("track") || lower.contains("mahnı")
    }

    private fun extractDigits(raw: String): Long {
        val cleaned = raw.replace(",", "").replace(".", "").replace(" ", "")
        return Regex("""\d+""").find(cleaned)?.value?.toLongOrNull() ?: -1L
    }

    private fun bestSourceUrl(sources: JsonArray?): String {
        if (sources == null || sources.isEmpty()) return ""
        return sources.mapNotNull { el ->
            val obj = el.jsonObject
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            val h = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
            Triple(url, w, h)
        }.maxByOrNull { it.second * it.third + it.second }?.first.orEmpty()
    }

    private fun bestThumbUrl(thumbnails: JsonArray?): String {
        if (thumbnails == null || thumbnails.isEmpty()) return ""
        return thumbnails.mapNotNull { el ->
            val obj = el.jsonObject
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            val h = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
            Triple(url, w, h)
        }.maxByOrNull { it.second * it.third + it.second }?.first.orEmpty()
    }

    private fun readText(obj: JsonObject?): String? {
        if (obj == null) return null
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        obj["content"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"]?.jsonArray ?: return null
        return runs.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            .takeIf { it.isNotBlank() }
    }

    private fun findFirstObject(el: JsonElement?, targetKey: String): JsonObject? {
        if (el == null) return null
        when (el) {
            is JsonObject -> {
                el[targetKey]?.jsonObject?.let { return it }
                el.values.forEach { child ->
                    findFirstObject(child, targetKey)?.let { return it }
                }
            }
            is JsonArray -> {
                el.forEach { child ->
                    findFirstObject(child, targetKey)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    private fun findFirstSourcesArray(el: JsonElement?): JsonArray? {
        if (el == null) return null
        when (el) {
            is JsonObject -> {
                el["sources"]?.jsonArray?.let { return it }
                el.values.forEach { child ->
                    findFirstSourcesArray(child)?.let { return it }
                }
            }
            is JsonArray -> {
                el.forEach { child ->
                    findFirstSourcesArray(child)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }
}
