package com.example.data.model

import java.net.URLDecoder
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

sealed interface DescriptionToken {
    data class Text(val value: String) : DescriptionToken
    data class Link(val displayText: String, val url: String) : DescriptionToken
    data class Hashtag(val tag: String) : DescriptionToken
    data class Timestamp(val displayText: String, val seconds: Long) : DescriptionToken
}

object DescriptionParser {

    private val ANCHOR_REGEX = Regex(
        """<a\s+[^>]*href\s*=\s*["']([^"']*)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val BR_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val BLOCK_CLOSE_REGEX = Regex("""</(?:p|div|li|h[1-6])>""", RegexOption.IGNORE_CASE)
    private val TAG_REGEX = Regex("""<[^>]+>""")
    private val URL_REGEX = Regex("""(?:https?://|www\.)[^\s<>()"']+""", RegexOption.IGNORE_CASE)
    private val HASHTAG_REGEX = Regex("""#[\p{L}\p{N}_]*\p{L}[\p{L}\p{N}_]*""")
    private val TIMESTAMP_REGEX = Regex("""(?<!\d)(?:(\d{1,2}):)?([0-5]?\d):([0-5]\d)(?!\d)""")
    private val NUMERIC_ENTITY_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")

    private val AZ_SHORT_MONTHS = arrayOf(
        "Yan", "Fev", "Mar", "Apr", "May", "İyn",
        "İyl", "Avq", "Sen", "Okt", "Noy", "Dek"
    )

    private val AZ_FULL_MONTHS = arrayOf(
        "Yanvar", "Fevral", "Mart", "Aprel", "May", "İyun",
        "İyul", "Avqust", "Sentyabr", "Oktyabr", "Noyabr", "Dekabr"
    )

    private fun localizedShortMonth(monthIndex0: Int, languageCode: String): String {
        val idx = monthIndex0.coerceIn(0, 11)
        val lang = languageCode.trim().lowercase(Locale.US).substringBefore('-').ifBlank { "az" }
        return when (lang) {
            "az" -> AZ_SHORT_MONTHS[idx]
            "tr" -> arrayOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")[idx]
            "en" -> arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")[idx]
            "ru" -> arrayOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")[idx]
            "uk" -> arrayOf("Січ", "Лют", "Бер", "Кві", "Тра", "Чер", "Лип", "Сер", "Вер", "Жов", "Лис", "Гру")[idx]
            "de" -> arrayOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")[idx]
            "fr" -> arrayOf("Janv.", "Févr.", "Mars", "Avr.", "Mai", "Juin", "Juil.", "Août", "Sept.", "Oct.", "Nov.", "Déc.")[idx]
            "es" -> arrayOf("Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic")[idx]
            "uz" -> arrayOf("Yan", "Fev", "Mar", "Apr", "May", "Iyn", "Iyl", "Avg", "Sen", "Okt", "Noy", "Dek")[idx]
            "kk" -> arrayOf("Қаң", "Ақп", "Нау", "Сәу", "Мам", "Мау", "Шіл", "Там", "Қыр", "Қаз", "Қар", "Жел")[idx]
            "ar" -> arrayOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")[idx]
            else -> AZ_SHORT_MONTHS[idx]
        }
    }

    private fun localizedFullMonth(monthIndex0: Int, languageCode: String): String {
        val idx = monthIndex0.coerceIn(0, 11)
        val lang = languageCode.trim().lowercase(Locale.US).substringBefore('-').ifBlank { "az" }
        return when (lang) {
            "az" -> AZ_FULL_MONTHS[idx]
            "tr" -> arrayOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")[idx]
            "en" -> arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")[idx]
            "ru" -> arrayOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря")[idx]
            "uk" -> arrayOf("січня", "лютого", "березня", "квітня", "травня", "червня", "липня", "серпня", "вересня", "жовтня", "листопада", "грудня")[idx]
            "de" -> arrayOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")[idx]
            "fr" -> arrayOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")[idx]
            "es" -> arrayOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")[idx]
            "uz" -> arrayOf("Yanvar", "Fevral", "Mart", "Aprel", "May", "Iyun", "Iyul", "Avgust", "Sentabr", "Oktabr", "Noyabr", "Dekabr")[idx]
            "kk" -> arrayOf("қаңтар", "ақпан", "наурыз", "сәуір", "мамыр", "маусым", "шілде", "тамыз", "қыркүйек", "қазан", "қараша", "желтоқсан")[idx]
            "ar" -> arrayOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")[idx]
            else -> AZ_FULL_MONTHS[idx]
        }
    }

    fun cleanDescriptionHtml(raw: String?): String {
        val input = raw?.trim().orEmpty()
        if (input.isBlank()) return ""

        val looksLikeHtml = input.contains("<a ", ignoreCase = true) ||
            input.contains("<br", ignoreCase = true) ||
            input.contains("</p>", ignoreCase = true) ||
            input.contains("</div>", ignoreCase = true)

        val processed = if (looksLikeHtml) {
            var text = BR_REGEX.replace(input, "\n")
            text = BLOCK_CLOSE_REGEX.replace(text, "\n")
            text = ANCHOR_REGEX.replace(text) { match ->
                val rawHref = unescapeHtml(match.groupValues[1]).trim()
                val rawLabel = unescapeHtml(TAG_REGEX.replace(match.groupValues[2], "")).trim()
                val unwrappedHref = unwrapYouTubeRedirect(rawHref)
                when {
                    rawLabel.startsWith("#") -> rawLabel
                    rawLabel.startsWith("@") -> rawLabel
                    unwrappedHref.startsWith("http://", ignoreCase = true) ||
                        unwrappedHref.startsWith("https://", ignoreCase = true) -> {
                        if (rawLabel.startsWith("http", ignoreCase = true) ||
                            rawLabel.endsWith("...") ||
                            rawLabel.endsWith("…") ||
                            rawLabel.contains('/') ||
                            rawLabel.isBlank()
                        ) {
                            unwrappedHref
                        } else {
                            "$rawLabel ($unwrappedHref)"
                        }
                    }
                    else -> rawLabel.ifBlank { unwrappedHref }
                }
            }
            text = TAG_REGEX.replace(text, "")
            unescapeHtml(text)
        } else {
            unescapeHtml(input)
        }

        return processed
            .replace("\r\n", "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    fun unwrapYouTubeRedirect(url: String): String {
        if (url.isBlank()) return ""
        val lower = url.lowercase(Locale.US)
        if (lower.contains("youtube.com/redirect") && lower.contains("q=")) {
            val qPart = url.substringAfter("q=").substringBefore('&')
            if (qPart.isNotBlank()) {
                return runCatching { URLDecoder.decode(qPart, "UTF-8") }.getOrDefault(url)
            }
        }
        return url
    }

    fun extractFeaturedHashtags(cleanDescription: String, maxCount: Int = 3): List<String> {
        if (cleanDescription.isBlank() || maxCount <= 0) return emptyList()
        val withoutUrls = URL_REGEX.replace(cleanDescription, " ")
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (match in HASHTAG_REGEX.findAll(withoutUrls)) {
            val start = match.range.first
            val prev = if (start > 0) withoutUrls[start - 1] else ' '
            if (start == 0 || prev.isWhitespace() || prev in charArrayOf('(', '[', '"', '\'', ',', '.', ':', ';', '!', '?')) {
                val tag = match.value
                if (tag.length > 1 && seen.add(tag.lowercase(Locale.ROOT))) {
                    result.add(tag)
                    if (result.size >= maxCount) break
                }
            }
        }
        return result
    }

    fun tokenizeDescription(cleanDescription: String): List<DescriptionToken> {
        if (cleanDescription.isEmpty()) return emptyList()

        data class SpanMatch(val start: Int, val endExclusive: Int, val token: DescriptionToken)

        val candidates = mutableListOf<SpanMatch>()

        URL_REGEX.findAll(cleanDescription).forEach { m ->
            val raw = m.value
            val trimmed = raw.trimEnd('.', ',', ')', ']', ';', '!', '?')
            if (trimmed.isNotBlank()) {
                val fullUrl = if (trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)
                ) {
                    trimmed
                } else {
                    "https://$trimmed"
                }
                candidates.add(
                    SpanMatch(
                        start = m.range.first,
                        endExclusive = m.range.first + trimmed.length,
                        token = DescriptionToken.Link(displayText = trimmed, url = fullUrl)
                    )
                )
            }
        }

        HASHTAG_REGEX.findAll(cleanDescription).forEach { m ->
            val start = m.range.first
            val prev = if (start > 0) cleanDescription[start - 1] else ' '
            if (m.value.length > 1 &&
                (start == 0 || prev.isWhitespace() || prev in charArrayOf('(', '[', '"', '\'', ',', '.', ':', ';', '!', '?'))
            ) {
                candidates.add(
                    SpanMatch(
                        start = start,
                        endExclusive = m.range.last + 1,
                        token = DescriptionToken.Hashtag(tag = m.value)
                    )
                )
            }
        }

        TIMESTAMP_REGEX.findAll(cleanDescription).forEach { m ->
            val start = m.range.first
            val endExclusive = m.range.last + 1
            val prev = if (start > 0) cleanDescription[start - 1] else ' '
            val next = if (endExclusive < cleanDescription.length) cleanDescription[endExclusive] else ' '
            val validBoundary = (start == 0 || prev.isWhitespace() || prev in charArrayOf('(', '[', '-', '•', '/')) &&
                (endExclusive == cleanDescription.length || next.isWhitespace() || next in charArrayOf(')', ']', ',', '.', '-', ':', ';', '!', '?'))
            if (validBoundary) {
                val hours = m.groupValues[1].toLongOrNull() ?: 0L
                val minutes = m.groupValues[2].toLongOrNull() ?: 0L
                val seconds = m.groupValues[3].toLongOrNull() ?: 0L
                val totalSeconds = hours * 3600L + minutes * 60L + seconds
                candidates.add(
                    SpanMatch(
                        start = start,
                        endExclusive = endExclusive,
                        token = DescriptionToken.Timestamp(displayText = m.value, seconds = totalSeconds)
                    )
                )
            }
        }

        // Priority: Link > Hashtag > Timestamp; sort by start, resolve overlaps greedily
        val sorted = candidates.sortedWith(
            compareBy<SpanMatch> { it.start }
                .thenBy {
                    when (it.token) {
                        is DescriptionToken.Link -> 0
                        is DescriptionToken.Hashtag -> 1
                        is DescriptionToken.Timestamp -> 2
                        is DescriptionToken.Text -> 3
                    }
                }
        )

        val tokens = mutableListOf<DescriptionToken>()
        var cursor = 0
        for (span in sorted) {
            if (span.start < cursor) continue
            if (span.start > cursor) {
                tokens.add(DescriptionToken.Text(cleanDescription.substring(cursor, span.start)))
            }
            tokens.add(span.token)
            cursor = span.endExclusive
        }
        if (cursor < cleanDescription.length) {
            tokens.add(DescriptionToken.Text(cleanDescription.substring(cursor)))
        }
        return tokens
    }

    fun formatExactNumber(count: Long): String {
        if (count < 0L) return "—"
        val raw = count.toString()
        val sb = StringBuilder(raw.length + raw.length / 3)
        var group = 0
        for (i in raw.length - 1 downTo 0) {
            if (group > 0 && group % 3 == 0) {
                sb.append(' ')
            }
            sb.append(raw[i])
            group++
        }
        return sb.reverse().toString()
    }

    fun formatExactNumberDots(count: Long): String {
        if (count < 0L) return "—"
        val raw = count.toString()
        val sb = StringBuilder(raw.length + raw.length / 3)
        var group = 0
        for (i in raw.length - 1 downTo 0) {
            if (group > 0 && group % 3 == 0) {
                sb.append('.')
            }
            sb.append(raw[i])
            group++
        }
        return sb.reverse().toString()
    }

    fun formatStatDateParts(
        publishedTimestampMs: Long,
        fallbackUploadDateText: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        languageCode: String = "az",
        fallbackLabel: String = "Tarix"
    ): Pair<String, String> {
        if (publishedTimestampMs > 0L) {
            runCatching {
                val zdt = Instant.ofEpochMilli(publishedTimestampMs).atZone(zoneId)
                val day = zdt.dayOfMonth
                val month = localizedShortMonth(zdt.monthValue - 1, languageCode)
                val year = zdt.year
                return "$day $month" to "$year"
            }
        }
        val cleanFallback = fallbackUploadDateText.trim()
        if (cleanFallback.isNotBlank()) {
            return cleanFallback to fallbackLabel
        }
        return "—" to fallbackLabel
    }

    fun formatYouTubeStatDateParts(
        publishedTimestampMs: Long,
        fallbackUploadDateText: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        languageCode: String = "az",
        fallbackLabel: String = "Tarix"
    ): Pair<String, String> {
        if (publishedTimestampMs > 0L) {
            runCatching {
                val zdt = Instant.ofEpochMilli(publishedTimestampMs).atZone(zoneId)
                val day = zdt.dayOfMonth
                val month = localizedShortMonth(zdt.monthValue - 1, languageCode)
                    .lowercase(Locale.ROOT)
                val year = zdt.year
                return "$year" to "$day $month"
            }
        }
        val cleanFallback = fallbackUploadDateText.trim()
        if (cleanFallback.isNotBlank()) {
            return cleanFallback to fallbackLabel
        }
        return "—" to fallbackLabel
    }

    fun formatFullDateAz(
        publishedTimestampMs: Long,
        fallbackUploadDateText: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = formatFullDate(publishedTimestampMs, fallbackUploadDateText, zoneId, "az")

    fun formatFullDate(
        publishedTimestampMs: Long,
        fallbackUploadDateText: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        languageCode: String = "az"
    ): String {
        if (publishedTimestampMs > 0L) {
            runCatching {
                val zdt = Instant.ofEpochMilli(publishedTimestampMs).atZone(zoneId)
                val day = zdt.dayOfMonth
                val month = localizedFullMonth(zdt.monthValue - 1, languageCode)
                val year = zdt.year
                return "$day $month $year"
            }
        }
        return fallbackUploadDateText.trim().ifBlank { "—" }
    }

    fun formatExactTime(
        publishedTimestampMs: Long,
        hasExactPublishTime: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (publishedTimestampMs <= 0L || !hasExactPublishTime) return "—"
        return formatClockTime(publishedTimestampMs, zoneId)
    }

    fun formatClockTime(
        timestampMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (timestampMs <= 0L) return "—"
        return runCatching {
            val zdt = Instant.ofEpochMilli(timestampMs).atZone(zoneId)
            String.format(Locale.US, "%02d:%02d:%02d", zdt.hour, zdt.minute, zdt.second)
        }.getOrDefault("—")
    }

    fun hasExplicitTimeInIso(raw: String?): Boolean {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return false
        return Regex("""^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}""").containsMatchIn(trimmed)
    }

    fun parseIsoTimestampMs(raw: String?): Long {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return -1L
        runCatching { return Instant.parse(trimmed).toEpochMilli() }
        runCatching { return java.time.OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
        if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(trimmed)) {
            runCatching {
                return java.time.LocalDate.parse(trimmed)
                    .atStartOfDay(java.time.ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
            }
        }
        return -1L
    }

    fun zoneIdForCountry(countryCode: String?): ZoneId {
        val code = countryCode?.trim()?.uppercase(Locale.US).orEmpty()
        val id = COUNTRY_TIMEZONES[code]
        if (!id.isNullOrBlank()) {
            runCatching { return ZoneId.of(id) }
        }
        return ZoneId.systemDefault()
    }

    private val COUNTRY_TIMEZONES: Map<String, String> = mapOf(
        "AE" to "Asia/Dubai",
        "AM" to "Asia/Yerevan",
        "AR" to "America/Argentina/Buenos_Aires",
        "AT" to "Europe/Vienna",
        "AU" to "Australia/Sydney",
        "AZ" to "Asia/Baku",
        "BA" to "Europe/Sarajevo",
        "BD" to "Asia/Dhaka",
        "BE" to "Europe/Brussels",
        "BG" to "Europe/Sofia",
        "BH" to "Asia/Bahrain",
        "BO" to "America/La_Paz",
        "BR" to "America/Sao_Paulo",
        "BY" to "Europe/Minsk",
        "CA" to "America/Toronto",
        "CH" to "Europe/Zurich",
        "CL" to "America/Santiago",
        "CO" to "America/Bogota",
        "CR" to "America/Costa_Rica",
        "CY" to "Asia/Nicosia",
        "CZ" to "Europe/Prague",
        "DE" to "Europe/Berlin",
        "DK" to "Europe/Copenhagen",
        "DO" to "America/Santo_Domingo",
        "DZ" to "Africa/Algiers",
        "EC" to "America/Guayaquil",
        "EE" to "Europe/Tallinn",
        "EG" to "Africa/Cairo",
        "ES" to "Europe/Madrid",
        "FI" to "Europe/Helsinki",
        "FR" to "Europe/Paris",
        "GB" to "Europe/London",
        "GE" to "Asia/Tbilisi",
        "GH" to "Africa/Accra",
        "GR" to "Europe/Athens",
        "GT" to "America/Guatemala",
        "HK" to "Asia/Hong_Kong",
        "HN" to "America/Tegucigalpa",
        "HR" to "Europe/Zagreb",
        "HU" to "Europe/Budapest",
        "ID" to "Asia/Jakarta",
        "IE" to "Europe/Dublin",
        "IL" to "Asia/Jerusalem",
        "IN" to "Asia/Kolkata",
        "IQ" to "Asia/Baghdad",
        "IS" to "Atlantic/Reykjavik",
        "IT" to "Europe/Rome",
        "JM" to "America/Jamaica",
        "JO" to "Asia/Amman",
        "JP" to "Asia/Tokyo",
        "KE" to "Africa/Nairobi",
        "KH" to "Asia/Phnom_Penh",
        "KR" to "Asia/Seoul",
        "KW" to "Asia/Kuwait",
        "KZ" to "Asia/Almaty",
        "LA" to "Asia/Vientiane",
        "LB" to "Asia/Beirut",
        "LI" to "Europe/Vaduz",
        "LK" to "Asia/Colombo",
        "LT" to "Europe/Vilnius",
        "LU" to "Europe/Luxembourg",
        "LV" to "Europe/Riga",
        "LY" to "Africa/Tripoli",
        "MA" to "Africa/Casablanca",
        "MD" to "Europe/Chisinau",
        "ME" to "Europe/Podgorica",
        "MK" to "Europe/Skopje",
        "MT" to "Europe/Malta",
        "MX" to "America/Mexico_City",
        "MY" to "Asia/Kuala_Lumpur",
        "NG" to "Africa/Lagos",
        "NI" to "America/Managua",
        "NL" to "Europe/Amsterdam",
        "NO" to "Europe/Oslo",
        "NP" to "Asia/Kathmandu",
        "NZ" to "Pacific/Auckland",
        "OM" to "Asia/Muscat",
        "PA" to "America/Panama",
        "PE" to "America/Lima",
        "PG" to "Pacific/Port_Moresby",
        "PH" to "Asia/Manila",
        "PK" to "Asia/Karachi",
        "PL" to "Europe/Warsaw",
        "PR" to "America/Puerto_Rico",
        "PT" to "Europe/Lisbon",
        "PY" to "America/Asuncion",
        "QA" to "Asia/Qatar",
        "RO" to "Europe/Bucharest",
        "RS" to "Europe/Belgrade",
        "RU" to "Europe/Moscow",
        "SA" to "Asia/Riyadh",
        "SE" to "Europe/Stockholm",
        "SG" to "Asia/Singapore",
        "SI" to "Europe/Ljubljana",
        "SK" to "Europe/Bratislava",
        "SN" to "Africa/Dakar",
        "SV" to "America/El_Salvador",
        "TH" to "Asia/Bangkok",
        "TN" to "Africa/Tunis",
        "TR" to "Europe/Istanbul",
        "TW" to "Asia/Taipei",
        "TZ" to "Africa/Dar_es_Salaam",
        "UA" to "Europe/Kyiv",
        "UG" to "Africa/Kampala",
        "US" to "America/New_York",
        "UY" to "America/Montevideo",
        "VE" to "America/Caracas",
        "VN" to "Asia/Ho_Chi_Minh",
        "YE" to "Asia/Aden",
        "ZA" to "Africa/Johannesburg",
        "ZW" to "Africa/Harare"
    )

    fun unescapeHtml(input: String): String {
        var out = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        out = NUMERIC_ENTITY_REGEX.replace(out) { m ->
            val token = m.groupValues[1]
            val codePoint = if (token.startsWith("x", ignoreCase = true)) {
                token.substring(1).toIntOrNull(16)
            } else {
                token.toIntOrNull(10)
            }
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                m.value
            }
        }
        return out
    }
}
