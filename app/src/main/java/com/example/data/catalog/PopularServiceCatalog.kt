package com.example.data.catalog

import com.example.data.model.BillingCycle
import com.example.data.model.SubscriptionCategory
import java.net.URI

data class ServicePreset(
    val key: String,
    val name: String,
    val monogram: String,
    val category: SubscriptionCategory,
    val colorHex: Long,
    val defaultCycle: BillingCycle,
    val suggestedAmountCents: Long,
    val websiteUrl: String
) {
    val logoUrl: String
        get() = ServiceLogoHelper.faviconUrlForWebsite(websiteUrl).orEmpty()
}

object ServiceLogoHelper {

    fun normalizeWebsiteUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        // Reject unsafe non-http(s) schemes
        if (lower.contains("://") && !lower.startsWith("https://") && !lower.startsWith("http://")) {
            return ""
        }
        val withScheme = if (lower.startsWith("http://") || lower.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return runCatching {
            val uri = URI(withScheme)
            if (uri.host.isNullOrBlank()) "" else withScheme
        }.getOrDefault("")
    }

    fun extractHost(urlOrDomain: String): String? {
        val normalized = normalizeWebsiteUrl(urlOrDomain)
        if (normalized.isEmpty()) return null
        return runCatching {
            URI(normalized).host
                ?.lowercase()
                ?.removePrefix("www.")
                ?.takeIf { it.contains('.') }
        }.getOrNull()
    }

    fun faviconUrlForWebsite(websiteUrl: String): String? {
        val host = extractHost(websiteUrl) ?: return null
        return "https://www.google.com/s2/favicons?domain=$host&sz=128"
    }

    fun resolveLogoUrl(explicitLogoUrl: String, websiteUrl: String): String {
        val cleaned = explicitLogoUrl.trim()
        if (cleaned.startsWith("https://") || cleaned.startsWith("http://")) {
            return cleaned
        }
        return faviconUrlForWebsite(websiteUrl).orEmpty()
    }
}

object PopularServiceCatalog {

    val services: List<ServicePreset> = listOf(
        ServicePreset("netflix", "Netflix", "N", SubscriptionCategory.MEDIA_CONTENT, 0xFFE50914, BillingCycle.MONTHLY, 1549, "https://www.netflix.com"),
        ServicePreset("spotify", "Spotify", "S", SubscriptionCategory.MEDIA_CONTENT, 0xFF1DB954, BillingCycle.MONTHLY, 1199, "https://www.spotify.com"),
        ServicePreset("youtube_premium", "YouTube Premium", "YT", SubscriptionCategory.MEDIA_CONTENT, 0xFFFF0033, BillingCycle.MONTHLY, 1399, "https://www.youtube.com/premium"),
        ServicePreset("chatgpt_plus", "ChatGPT Plus", "AI", SubscriptionCategory.SOFTWARE_SAAS, 0xFF10A37F, BillingCycle.MONTHLY, 2000, "https://chatgpt.com"),
        ServicePreset("claude_pro", "Claude Pro", "CL", SubscriptionCategory.SOFTWARE_SAAS, 0xFFD97757, BillingCycle.MONTHLY, 2000, "https://claude.ai"),
        ServicePreset("icloud_plus", "iCloud+", "iC", SubscriptionCategory.SOFTWARE_SAAS, 0xFF38BDF8, BillingCycle.MONTHLY, 299, "https://www.icloud.com"),
        ServicePreset("google_one", "Google One", "G1", SubscriptionCategory.SOFTWARE_SAAS, 0xFF4285F4, BillingCycle.MONTHLY, 199, "https://one.google.com"),
        ServicePreset("amazon_prime", "Amazon Prime", "a", SubscriptionCategory.COMMERCE_PERKS, 0xFF00A8E1, BillingCycle.YEARLY, 13900, "https://www.amazon.com/prime"),
        ServicePreset("disney_plus", "Disney+", "D+", SubscriptionCategory.MEDIA_CONTENT, 0xFF113CCF, BillingCycle.MONTHLY, 1399, "https://www.disneyplus.com"),
        ServicePreset("apple_one", "Apple One", "A1", SubscriptionCategory.MEDIA_CONTENT, 0xFF64748B, BillingCycle.MONTHLY, 1995, "https://www.apple.com/apple-one"),
        ServicePreset("apple_music", "Apple Music", "AM", SubscriptionCategory.MEDIA_CONTENT, 0xFFFA243C, BillingCycle.MONTHLY, 1099, "https://music.apple.com"),
        ServicePreset("max", "Max", "M", SubscriptionCategory.MEDIA_CONTENT, 0xFF2563EB, BillingCycle.MONTHLY, 1699, "https://www.max.com"),
        ServicePreset("adobe_cc", "Adobe Creative Cloud", "Ae", SubscriptionCategory.SOFTWARE_SAAS, 0xFFFF0000, BillingCycle.MONTHLY, 5999, "https://www.adobe.com/creativecloud.html"),
        ServicePreset("microsoft_365", "Microsoft 365", "M3", SubscriptionCategory.SOFTWARE_SAAS, 0xFF0078D4, BillingCycle.YEARLY, 6999, "https://www.microsoft.com/microsoft-365"),
        ServicePreset("notion", "Notion Plus", "No", SubscriptionCategory.SOFTWARE_SAAS, 0xFF475569, BillingCycle.MONTHLY, 1000, "https://www.notion.so"),
        ServicePreset("figma", "Figma Pro", "Fg", SubscriptionCategory.SOFTWARE_SAAS, 0xFFA259FF, BillingCycle.MONTHLY, 1500, "https://www.figma.com"),
        ServicePreset("github_copilot", "GitHub Copilot", "GH", SubscriptionCategory.SOFTWARE_SAAS, 0xFF6366F1, BillingCycle.MONTHLY, 1000, "https://github.com/features/copilot"),
        ServicePreset("dropbox", "Dropbox Plus", "Db", SubscriptionCategory.SOFTWARE_SAAS, 0xFF0061FF, BillingCycle.MONTHLY, 1199, "https://www.dropbox.com"),
        ServicePreset("onepassword", "1Password", "1P", SubscriptionCategory.SOFTWARE_SAAS, 0xFF0572EC, BillingCycle.YEARLY, 3588, "https://1password.com"),
        ServicePreset("xbox_game_pass", "Xbox Game Pass", "XB", SubscriptionCategory.MEDIA_CONTENT, 0xFF107C10, BillingCycle.MONTHLY, 1999, "https://www.xbox.com/xbox-game-pass"),
        ServicePreset("ps_plus", "PlayStation Plus", "PS", SubscriptionCategory.MEDIA_CONTENT, 0xFF00439C, BillingCycle.YEARLY, 7999, "https://www.playstation.com/ps-plus"),
        ServicePreset("nintendo_online", "Nintendo Switch Online", "NS", SubscriptionCategory.MEDIA_CONTENT, 0xFFE60012, BillingCycle.YEARLY, 1999, "https://www.nintendo.com/switch/online"),
        ServicePreset("audible", "Audible", "Au", SubscriptionCategory.MEDIA_CONTENT, 0xFFF7991C, BillingCycle.MONTHLY, 1495, "https://www.audible.com"),
        ServicePreset("nyt", "New York Times", "NY", SubscriptionCategory.MEDIA_CONTENT, 0xFF334155, BillingCycle.MONTHLY, 1700, "https://www.nytimes.com"),
        ServicePreset("duolingo", "Super Duolingo", "Du", SubscriptionCategory.EDUCATION, 0xFF58CC02, BillingCycle.YEARLY, 8399, "https://www.duolingo.com"),
        ServicePreset("strava", "Strava", "St", SubscriptionCategory.HEALTH_WELLNESS, 0xFFFC4C02, BillingCycle.YEARLY, 7999, "https://www.strava.com"),
        ServicePreset("headspace", "Headspace", "Hs", SubscriptionCategory.HEALTH_WELLNESS, 0xFFF47D31, BillingCycle.YEARLY, 6999, "https://www.headspace.com"),
        ServicePreset("gym", "Gym Membership", "GY", SubscriptionCategory.HEALTH_WELLNESS, 0xFFEC4899, BillingCycle.MONTHLY, 4500, ""),
        ServicePreset("nordvpn", "NordVPN", "NV", SubscriptionCategory.SOFTWARE_SAAS, 0xFF4687FF, BillingCycle.YEARLY, 5988, "https://nordvpn.com"),
        ServicePreset("internet", "Home Fiber Internet", "IN", SubscriptionCategory.TELECOMS_UTILITIES, 0xFF14B8A6, BillingCycle.MONTHLY, 6500, "")
    )

    val accentPalette: List<Long> = listOf(
        0xFF2EE59D, // Emerald
        0xFF5CB8FF, // Azure
        0xFFE50914, // Crimson
        0xFF1DB954, // Spotify Green
        0xFF8B5CF6, // Violet
        0xFFF59E0B, // Amber
        0xFFEC4899, // Rose
        0xFF14B8A6, // Teal
        0xFF3B82F6, // Cobalt
        0xFF64748B  // Slate
    )

    val supportedCurrencies: List<Pair<String, String>> = listOf(
        "USD" to "US Dollar ($)",
        "EUR" to "Euro (€)",
        "GBP" to "British Pound (£)",
        "CAD" to "Canadian Dollar (CA$)",
        "AUD" to "Australian Dollar (A$)",
        "CHF" to "Swiss Franc (CHF)",
        "JPY" to "Japanese Yen (¥)",
        "PLN" to "Polish Zloty (zł)",
        "INR" to "Indian Rupee (₹)"
    )

    fun search(query: String): List<ServicePreset> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return services
        return services.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.category.displayName.contains(trimmed, ignoreCase = true) ||
                it.websiteUrl.contains(trimmed, ignoreCase = true)
        }
    }
}
