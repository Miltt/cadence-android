package com.example.ai

import com.example.data.catalog.ServiceLogoHelper
import com.example.data.model.SubscriptionCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class DirectWebsiteMetadata(
    val title: String,
    val websiteUrl: String,
    val logoUrl: String,
    val description: String,
    val themeColorHex: Long?,
    val guessedCategory: SubscriptionCategory
)

class WebsiteMetadataFetcher {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun fetchFromQueryOrUrl(queryOrUrl: String): DirectWebsiteMetadata? =
        withContext(Dispatchers.IO) {
            val candidates = buildCandidateUrls(queryOrUrl)
            for (candidate in candidates) {
                val meta = fetchSingleUrl(candidate)
                if (meta != null) return@withContext meta
            }
            null
        }

    suspend fun fetchFromUrl(url: String): DirectWebsiteMetadata? =
        withContext(Dispatchers.IO) {
            val normalized = ServiceLogoHelper.normalizeWebsiteUrl(url)
            if (normalized.isEmpty()) return@withContext null
            fetchSingleUrl(normalized)
        }

    private fun buildCandidateUrls(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()

        // If user entered a URL or domain directly (e.g. nextdns.io or https://nextdns.io/)
        if (trimmed.contains('.') && !trimmed.contains(' ')) {
            val normalized = ServiceLogoHelper.normalizeWebsiteUrl(trimmed)
            return if (normalized.isNotEmpty()) listOf(normalized) else emptyList()
        }

        // Otherwise build clean domain candidates for single-word or simple brand names
        val slug = trimmed.lowercase().replace(Regex("[^a-z0-9]"), "")
        if (slug.length < 2 || slug.length > 40) return emptyList()
        return listOf(
            "https://$slug.com",
            "https://$slug.io",
            "https://$slug.app"
        )
    }

    private fun isSafePublicHost(url: String): Boolean {
        return runCatching {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") return false
            val host = uri.host?.lowercase() ?: return false
            if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
                return false
            }
            val addr = InetAddress.getByName(host)
            !(addr.isAnyLocalAddress ||
                addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isMulticastAddress)
        }.getOrDefault(false)
    }

    private fun fetchSingleUrl(url: String): DirectWebsiteMetadata? {
        if (!isSafePublicHost(url)) return null
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.isNotEmpty() && !contentType.contains("html") && !contentType.contains("xml")) {
                    return@use null
                }

                val finalUrl = response.request.url.toString()
                val bodyStream = response.body?.byteStream() ?: return@use null
                val html = readLimitedUtf8(bodyStream, maxBytes = 65_536)
                if (html.isBlank()) return@use null

                val ogSiteName = extractMetaContent(html, "property", "og:site_name")
                val ogTitle = extractMetaContent(html, "property", "og:title")
                val htmlTitle = extractHtmlTitle(html)
                val description = extractMetaContent(html, "name", "description")
                    ?: extractMetaContent(html, "property", "og:description")
                    ?: ""
                val themeColorRaw = extractMetaContent(html, "name", "theme-color")
                val themeColorHex = parseColorHex(themeColorRaw)

                val host = ServiceLogoHelper.extractHost(finalUrl) ?: ""
                val cleanName = cleanBrandName(ogSiteName ?: ogTitle ?: htmlTitle, host)

                val touchIconHref = extractIconHref(html)
                val resolvedTouchIcon = if (!touchIconHref.isNullOrBlank()) {
                    runCatching { URI(finalUrl).resolve(touchIconHref).toString() }.getOrNull()
                } else null

                val logoUrl = resolvedTouchIcon
                    ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    ?: ServiceLogoHelper.faviconUrlForWebsite(finalUrl).orEmpty()

                val inferredCategory = inferCategory("$cleanName $description $host")

                DirectWebsiteMetadata(
                    title = cleanName,
                    websiteUrl = finalUrl,
                    logoUrl = logoUrl,
                    description = decodeHtmlEntities(description).take(160),
                    themeColorHex = themeColorHex,
                    guessedCategory = inferredCategory
                )
            }
        }.getOrNull()
    }

    private fun readLimitedUtf8(stream: java.io.InputStream, maxBytes: Int): String {
        val buffer = ByteArray(4096)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun extractHtmlTitle(html: String): String? {
        val match = Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(html)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun extractMetaContent(html: String, attrName: String, attrValue: String): String? {
        val pattern1 = Regex(
            "<meta[^>]*$attrName\\s*=\\s*[\"']$attrValue[\"'][^>]*content\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        )
        val pattern2 = Regex(
            "<meta[^>]*content\\s*=\\s*[\"']([^\"']+)[\"'][^>]*$attrName\\s*=\\s*[\"']$attrValue[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        )
        return (pattern1.find(html) ?: pattern2.find(html))
            ?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun extractIconHref(html: String): String? {
        val appleIcon = Regex(
            "<link[^>]*rel\\s*=\\s*[\"'][^\"']*apple-touch-icon[^\"']*[\"'][^>]*href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)?.trim()
        if (!appleIcon.isNullOrBlank()) return appleIcon

        val appleIconRev = Regex(
            "<link[^>]*href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*rel\\s*=\\s*[\"'][^\"']*apple-touch-icon[^\"']*[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)?.trim()
        return appleIconRev?.takeIf { it.isNotBlank() }
    }

    private fun cleanBrandName(rawTitle: String?, host: String): String {
        val decoded = decodeHtmlEntities(rawTitle.orEmpty()).trim()
        if (decoded.isNotEmpty()) {
            val primarySegment = decoded
                .split(" — ", " – ", " - ", " | ", " : ")
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                .orEmpty()
            if (primarySegment.length in 2..40) return primarySegment
        }
        val hostPrefix = host.substringBefore('.').replaceFirstChar { it.uppercaseChar() }
        return hostPrefix.ifBlank { "Subscription" }
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun parseColorHex(raw: String?): Long? {
        val cleaned = raw?.trim()?.removePrefix("#") ?: return null
        val expanded = when (cleaned.length) {
            3 -> cleaned.map { "$it$it" }.joinToString("")
            6 -> cleaned
            else -> return null
        }
        val rgb = expanded.toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }

    private fun inferCategory(text: String): SubscriptionCategory {
        val lower = text.lowercase()
        return when {
            listOf("mobile plan", "carrier", "telecom", "fiber", "broadband", "internet provider", "energy", "electricity", "email hosting", "fastmail", "proton mail").any { it in lower } ->
                SubscriptionCategory.TELECOMS_UTILITIES
            listOf("dns", "vpn", "firewall", "privacy", "security", "password", "domain", "ai", "gpt", "llm", "copilot", "developer", "code", "api", "claude", "cloud", "storage", "backup", "drive", "hosting", "saas", "notes", "workspace", "design", "docs", "productivity").any { it in lower } ->
                SubscriptionCategory.SOFTWARE_SAAS
            listOf("course", "language", "learn", "tutor", "coaching", "training", "academy", "duolingo", "coursera", "udemy", "skill").any { it in lower } ->
                SubscriptionCategory.EDUCATION
            listOf("fitness", "workout", "gym", "run", "meditation", "health", "sleep", "therapy", "wellness", "spa", "yoga", "pilates").any { it in lower } ->
                SubscriptionCategory.HEALTH_WELLNESS
            listOf("meal kit", "coffee", "tea", "grocery", "wine", "snack", "food delivery", "recipe box").any { it in lower } ->
                SubscriptionCategory.FOOD_BEVERAGE
            listOf("lawn", "snow removal", "pest control", "cleaning", "hvac", "plumbing", "property", "handyman", "repair plan").any { it in lower } ->
                SubscriptionCategory.HOME_PROPERTY
            listOf("car subscription", "leasing", "bike pass", "scooter", "furniture rental", "hardware-as-a-service", "mobility", "vehicle").any { it in lower } ->
                SubscriptionCategory.MOBILITY_LEASING
            listOf("prime", "shipping", "delivery pass", "auto-refill", "replenish", "pet supplies", "supplements", "curated box").any { it in lower } ->
                SubscriptionCategory.COMMERCE_PERKS
            listOf("accounting", "bookkeeping", "legal retainer", "b2b", "agency", "marketing retainer", "it support", "payroll").any { it in lower } ->
                SubscriptionCategory.PROFESSIONAL_B2B
            listOf("theater", "opera", "museum", "car wash", "coworking", "club membership", "season pass", "venue").any { it in lower } ->
                SubscriptionCategory.CULTURE_VENUES
            listOf("stream", "movie", "tv", "video", "cinema", "anime", "music", "audio", "podcast", "audiobook", "news", "journal", "magazine", "newsletter", "substack", "patreon", "creator", "game", "gaming").any { it in lower } ->
                SubscriptionCategory.MEDIA_CONTENT
            else -> SubscriptionCategory.OTHER
        }
    }
}
