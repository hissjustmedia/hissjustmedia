package com.example.data.remote

import com.example.data.model.HomeFilter
import com.example.data.model.VideoQualityPreference
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest

sealed interface RemoteValidationResult {
    data class Valid(
        val resolvedPayload: RemoteConfigPayload,
        val appliedRuleDescription: String?
    ) : RemoteValidationResult

    data class Invalid(
        val reasons: List<String>,
        val isVersionIncompatible: Boolean = false
    ) : RemoteValidationResult
}

object RemoteConfigValidator {

    private val hexColorRegex = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    private val sha256Regex = Regex("^[0-9a-fA-F]{64}$")

    private val allowedTabIds = setOf("home", "shorts", "posts", "subscriptions", "you", "music", "trending", "downloads")
    private val allowedActionTypes = setOf(
        "route",
        "search",
        "trending",
        "playlist",
        "channel",
        "https_url",
        "refresh_config",
        "open_apk_update"
    )
    private val allowedPlacements = setOf("home_top", "home_inline", "you_top")
    private val allowedHomeFilterIds = HomeFilter.entries.map { it.name }.toSet()

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        isLenient = false
    }

    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 2048) return false
        val httpUrl = trimmed.toHttpUrlOrNull() ?: return false
        if (!httpUrl.isHttps) return false
        val host = httpUrl.host
        return host.isNotBlank() && !host.equals("localhost", ignoreCase = true)
    }

    fun isValidColorHex(hex: String): Boolean = hexColorRegex.matches(hex.trim())

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }

    fun normalizeSha256Pin(raw: String): String =
        raw.trim().removePrefix("sha256:").removePrefix("SHA256:").replace(":", "").lowercase()

    fun isValidSha256Pin(raw: String): Boolean {
        val cleaned = normalizeSha256Pin(raw)
        return cleaned.isEmpty() || sha256Regex.matches(cleaned)
    }

    fun parseAndValidate(
        rawJson: String,
        appVersionCode: Int,
        expectedSha256Pin: String = "",
        headerSha256: String? = null
    ): RemoteValidationResult {
        if (rawJson.isBlank()) {
            return RemoteValidationResult.Invalid(listOf("Boş JSON cavabı qəbul edilmədi."))
        }
        if (rawJson.length > 512 * 1024) {
            return RemoteValidationResult.Invalid(listOf("JSON ölçüsü təhlükəsiz limiti (512 KB) aşır."))
        }

        val normalizedPin = normalizeSha256Pin(expectedSha256Pin)
        if (normalizedPin.isNotEmpty()) {
            if (!sha256Regex.matches(normalizedPin)) {
                return RemoteValidationResult.Invalid(listOf("SHA-256 doğrulama açarı yanlış formatdadır."))
            }
            val actualSha = computeSha256Hex(rawJson.toByteArray(Charsets.UTF_8))
            if (!actualSha.equals(normalizedPin, ignoreCase = true)) {
                return RemoteValidationResult.Invalid(listOf("Server məlumatının SHA-256 imzası uyğun gəlmədi."))
            }
        }
        if (!headerSha256.isNullOrBlank()) {
            val cleanedHeader = normalizeSha256Pin(headerSha256)
            if (sha256Regex.matches(cleanedHeader)) {
                val actualSha = computeSha256Hex(rawJson.toByteArray(Charsets.UTF_8))
                if (!actualSha.equals(cleanedHeader, ignoreCase = true)) {
                    return RemoteValidationResult.Invalid(listOf("Server başlığındakı SHA-256 yoxlaması uğursuz oldu."))
                }
            }
        }

        val rootElement: JsonElement = try {
            json.parseToJsonElement(rawJson)
        } catch (e: Exception) {
            return RemoteValidationResult.Invalid(listOf("JSON sintaksis xətası: ${e.message ?: "naməlum"}"))
        }

        val rootObject = rootElement as? JsonObject
            ?: return RemoteValidationResult.Invalid(listOf("Kök JSON elementi obyekt olmalıdır."))

        val requiredTopLevelKeys = listOf("schemaVersion", "configVersion")
        val missingKeys = requiredTopLevelKeys.filter { it !in rootObject }
        if (missingKeys.isNotEmpty()) {
            return RemoteValidationResult.Invalid(
                listOf("Natamam konfiqurasiya: ${missingKeys.joinToString(", ")} sahəsi yoxdur.")
            )
        }

        val parsed = try {
            json.decodeFromJsonElement(RemoteConfigPayload.serializer(), rootObject)
        } catch (e: Exception) {
            return RemoteValidationResult.Invalid(listOf("Konfiqurasiya strukturu yanlışdır: ${e.message ?: "xəta"}"))
        }

        return validatePayload(parsed, appVersionCode)
    }

    fun validatePayload(
        payload: RemoteConfigPayload,
        appVersionCode: Int
    ): RemoteValidationResult {
        val errors = mutableListOf<String>()

        if (payload.schemaVersion < 1) {
            errors += "schemaVersion >= 1 olmalıdır."
        }
        if (payload.compatibility.minSupportedSchemaVersion > SUPPORTED_REMOTE_SCHEMA_VERSION) {
            return RemoteValidationResult.Invalid(
                reasons = listOf(
                    "Server sxemi (min=${payload.compatibility.minSupportedSchemaVersion}) bu tətbiq versiyası ilə uyğun deyil."
                ),
                isVersionIncompatible = true
            )
        }
        if (payload.configVersion < 1L) {
            errors += "configVersion >= 1 olmalıdır."
        }
        if (payload.ttlSeconds !in 30L..604_800L) {
            errors += "ttlSeconds 30..604800 aralığında olmalıdır."
        }

        // Check version compatibility (or a matching versionOverride for older APKs)
        val matchingOverride = payload.versionOverrides.firstOrNull { rule ->
            appVersionCode >= rule.minVersionCode &&
                (rule.maxVersionCode == null || appVersionCode <= rule.maxVersionCode)
        }
        val minVer = payload.compatibility.minAppVersionCode
        val maxVer = payload.compatibility.maxAppVersionCode
        if (minVer < 1 || (maxVer != null && maxVer < minVer)) {
            errors += "compatibility versiya aralığı yanlışdır."
        } else if (matchingOverride == null && (appVersionCode < minVer || (maxVer != null && appVersionCode > maxVer))) {
            return RemoteValidationResult.Invalid(
                reasons = listOf("Konfiqurasiya bu tətbiq versiyası (v$appVersionCode) üçün uyğun deyil."),
                isVersionIncompatible = true
            )
        }

        // Apply version-specific override cleanly onto base payload for validation & consumption
        val resolved = if (matchingOverride != null) {
            payload.copy(
                theme = matchingOverride.theme ?: payload.theme,
                navigation = matchingOverride.navigation ?: payload.navigation,
                sections = matchingOverride.sections ?: payload.sections,
                buttons = matchingOverride.buttons ?: payload.buttons,
                features = matchingOverride.features ?: payload.features,
                parameters = matchingOverride.parameters ?: payload.parameters
            )
        } else {
            payload
        }

        // APK update metadata validation
        if (resolved.apkUpdate.officialUpdateUrl.isNotBlank() &&
            !isValidHttpsUrl(resolved.apkUpdate.officialUpdateUrl)
        ) {
            errors += "apkUpdate.officialUpdateUrl yalnız HTTPS olmalıdır."
        }

        // Theme validation
        validateTheme(resolved.theme, errors)

        // Navigation validation
        validateNavigation(resolved.navigation, errors)

        // Sections validation
        validateSections(resolved.sections, errors)

        // Buttons validation
        validateButtons(resolved.buttons, errors)

        // Functional parameters validation
        validateParameters(resolved.parameters, errors)

        return if (errors.isEmpty()) {
            RemoteValidationResult.Valid(
                resolvedPayload = resolved,
                appliedRuleDescription = matchingOverride?.description?.takeIf { it.isNotBlank() }
            )
        } else {
            RemoteValidationResult.Invalid(reasons = errors)
        }
    }

    private fun validateTheme(theme: RemoteThemeConfig, errors: MutableList<String>) {
        val hexFields = listOf(
            "primaryColorHex" to theme.primaryColorHex,
            "secondaryColorHex" to theme.secondaryColorHex,
            "tertiaryColorHex" to theme.tertiaryColorHex,
            "darkBackgroundTopHex" to theme.darkBackgroundTopHex,
            "darkBackgroundBottomHex" to theme.darkBackgroundBottomHex,
            "lightBackgroundTopHex" to theme.lightBackgroundTopHex,
            "lightBackgroundBottomHex" to theme.lightBackgroundBottomHex,
            "ambientGlowPrimaryHex" to theme.ambientGlowPrimaryHex,
            "ambientGlowSecondaryHex" to theme.ambientGlowSecondaryHex
        )
        hexFields.forEach { (name, value) ->
            if (!isValidColorHex(value)) {
                errors += "theme.$name yanlış rəng kodudur: $value"
            }
        }
        if (theme.cardCornerRadiusDp !in 4f..40f) {
            errors += "theme.cardCornerRadiusDp 4..40 aralığında olmalıdır."
        }
        if (theme.glassSurfaceAlphaScale !in 0.4f..1.6f) {
            errors += "theme.glassSurfaceAlphaScale 0.4..1.6 aralığında olmalıdır."
        }
    }

    private fun validateNavigation(nav: RemoteNavigationConfig, errors: MutableList<String>) {
        if (nav.bottomTabs.isEmpty()) {
            errors += "navigation.bottomTabs boş ola bilməz."
        } else {
            val ids = nav.bottomTabs.map { it.id.lowercase() }
            if (ids.any { it !in allowedTabIds }) {
                errors += "navigation.bottomTabs naməlum tab ID ehtiva edir."
            }
            if (ids.distinct().size != ids.size) {
                errors += "navigation.bottomTabs dublikat tab ID ehtiva edir."
            }
            val enabledIds = nav.bottomTabs.filter { it.enabled }.map { it.id.lowercase() }.toSet()
            if ("home" !in enabledIds || "you" !in enabledIds) {
                errors += "navigation.bottomTabs daxilində 'home' və 'you' aktiv qalmalıdır."
            }
        }

        nav.exploreMenuItems.forEach { item ->
            if (item.id.isBlank() || item.label.isBlank()) {
                errors += "exploreMenuItems elementinin id və label sahələri boş ola bilməz."
            }
            validateAction(item.action, "exploreMenuItems[${item.id}].action", errors)
        }

        if (nav.homeFilters.isEmpty()) {
            errors += "navigation.homeFilters boş ola bilməz."
        } else {
            nav.homeFilters.forEach { filter ->
                if (filter.id.uppercase() !in allowedHomeFilterIds) {
                    errors += "Naməlum HomeFilter ID: ${filter.id}"
                }
            }
            if (nav.homeFilters.none { it.enabled }) {
                errors += "Ən azı bir HomeFilter aktiv olmalıdır."
            }
            if (nav.defaultHomeFilterId.uppercase() !in allowedHomeFilterIds) {
                errors += "defaultHomeFilterId yanlışdır: ${nav.defaultHomeFilterId}"
            }
        }
    }

    private fun validateSections(sections: RemoteSectionsConfig, errors: MutableList<String>) {
        (sections.homeBanners + sections.youBanners).forEach { banner ->
            if (banner.id.isBlank() || banner.title.isBlank()) {
                errors += "Banner id və title boş ola bilməz."
            }
            if (banner.placement !in allowedPlacements) {
                errors += "Banner placement yanlışdır: ${banner.placement}"
            }
            if (!banner.accentColorHex.isNullOrBlank() && !isValidColorHex(banner.accentColorHex)) {
                errors += "Banner accentColorHex yanlışdır: ${banner.accentColorHex}"
            }
            banner.action?.let { validateAction(it, "banner[${banner.id}].action", errors) }
        }
        if (sections.shortsShelfMaxItems !in 1..12) {
            errors += "sections.shortsShelfMaxItems 1..12 aralığında olmalıdır."
        }
        if (sections.shortsShelfInsertIndex !in 0..20) {
            errors += "sections.shortsShelfInsertIndex 0..20 aralığında olmalıdır."
        }
    }

    private fun validateButtons(buttons: RemoteButtonsConfig, errors: MutableList<String>) {
        buttons.homeQuickActions.forEach { btn ->
            if (btn.id.isBlank() || btn.label.isBlank()) {
                errors += "homeQuickActions düyməsinin id və label sahələri boş ola bilməz."
            }
            validateAction(btn.action, "homeQuickActions[${btn.id}].action", errors)
        }
    }

    private fun validateParameters(params: RemoteFunctionalParameters, errors: MutableList<String>) {
        if (params.feedPageSize !in 5..60) {
            errors += "parameters.feedPageSize 5..60 aralığında olmalıdır."
        }
        if (params.configRefreshIntervalMinutes !in 1..1440) {
            errors += "parameters.configRefreshIntervalMinutes 1..1440 aralığında olmalıdır."
        }
        if (params.networkTimeoutSeconds !in 3..60) {
            errors += "parameters.networkTimeoutSeconds 3..60 aralığında olmalıdır."
        }
        if (params.maxConcurrentDownloads !in 1..4) {
            errors += "parameters.maxConcurrentDownloads 1..4 aralığında olmalıdır."
        }
        val quality = params.defaultQualityOverride
        if (!quality.isNullOrBlank() &&
            VideoQualityPreference.entries.none { it.name.equals(quality, ignoreCase = true) }
        ) {
            errors += "parameters.defaultQualityOverride yanlışdır: $quality"
        }
    }

    private fun validateAction(action: RemoteAction, fieldName: String, errors: MutableList<String>) {
        val type = action.type.lowercase()
        if (type !in allowedActionTypes) {
            errors += "$fieldName.type dəstəklənmir: ${action.type}"
            return
        }
        if (type == "https_url" && !isValidHttpsUrl(action.target)) {
            errors += "$fieldName.target etibarlı HTTPS URL olmalıdır."
        }
        if (type != "refresh_config" && type != "open_apk_update" && action.target.isBlank()) {
            errors += "$fieldName.target boş ola bilməz."
        }
    }
}
