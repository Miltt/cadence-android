package com.example.ai

import android.util.Log
import com.example.data.catalog.ServiceLogoHelper
import com.example.data.model.BillingCycle
import com.example.data.model.SubscriptionCategory
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.roundToLong

data class DiscoveredPlan(
    val planName: String,
    val amountCents: Long,
    val currencyCode: String,
    val billingCycle: BillingCycle
)

enum class LookupSource {
    GEMINI_AI,
    DIRECT_WEBSITE
}

data class DiscoveredServiceInfo(
    val officialName: String,
    val websiteUrl: String,
    val logoUrl: String,
    val category: SubscriptionCategory,
    val accentColorHex: Long,
    val summary: String,
    val hasFreeTrial: Boolean,
    val typicalTrialDays: Int,
    val plans: List<DiscoveredPlan>,
    val source: LookupSource = LookupSource.GEMINI_AI,
    val sourceNote: String? = null
)

private const val TAG = "ServiceLookupRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class ServiceLookupRepository(
    private val websiteMetadataFetcher: WebsiteMetadataFetcher = WebsiteMetadataFetcher()
) {

    private val lookupSchema = Schema.obj(
        properties = mapOf(
            "officialName" to Schema.string(description = "Official consumer-facing brand name of the service"),
            "websiteUrl" to Schema.string(description = "Official homepage URL starting with https://"),
            "category" to Schema.enumeration(
                values = SubscriptionCategory.entries.map { it.name },
                description = "Closest matching subscription category enum name"
            ),
            "accentColorHex" to Schema.string(description = "Brand primary color as 6-digit hex like #2EE59D"),
            "summary" to Schema.string(description = "Brief 1-sentence description of what the subscription includes"),
            "hasFreeTrial" to Schema.boolean(description = "Whether the service commonly offers a free trial for paid plans"),
            "typicalTrialDays" to Schema.integer(description = "Typical free trial length in days, or 0 if none"),
            "plans" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "planName" to Schema.string(description = "Plan tier name, e.g. Pro Monthly or Annual"),
                        "price" to Schema.double(description = "Numeric price per billing cycle, e.g. 1.99 or 19.90"),
                        "currencyCode" to Schema.string(description = "3-letter ISO currency code such as USD or EUR"),
                        "billingCycle" to Schema.enumeration(
                            values = listOf("WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY"),
                            description = "Billing cadence for this plan"
                        )
                    )
                ),
                description = "Up to 4 common paid subscription plans with typical pricing"
            )
        ),
        optionalProperties = listOf("typicalTrialDays")
    )

    // Standard Gemini models without Google Search Grounding work on the free tier without billing.
    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = lookupSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        buildModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isFirebaseInitialized(): Boolean =
        runCatching { FirebaseApp.getInstance() }.isSuccess

    private fun isFirebaseConfigFailure(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return (e is IllegalStateException && ("firebaseapp" in msg || "not initialized" in msg)) ||
            "firebaseapp is not initialized" in msg ||
            "app check" in msg ||
            "api key not valid" in msg ||
            "unregistered caller" in msg
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    /**
     * Looks up a service using free-tier Gemini structured output (no paid Search Grounding tool),
     * enriched with live website metadata when available. If Gemini quota is unavailable, falls back
     * to fetching real live metadata directly from the service's website over HTTP.
     */
    suspend fun lookupService(
        query: String,
        preferredCurrency: String
    ): DiscoveredServiceInfo {
        val cleanedQuery = query.trim()
        require(cleanedQuery.isNotEmpty()) { "Enter a service name or website URL to search." }

        // If the query is already a direct URL/domain, fetch live website hints to enrich the prompt & logo.
        val directSiteHint = if (cleanedQuery.contains('.') && !cleanedQuery.contains(' ')) {
            websiteMetadataFetcher.fetchFromUrl(cleanedQuery)
        } else {
            null
        }

        // In builds without Firebase config (e.g. GitHub builds missing google-services.json),
        // skip Gemini and fetch live website metadata directly instead of throwing an init error.
        if (!isFirebaseInitialized()) {
            val liveMeta = directSiteHint ?: websiteMetadataFetcher.fetchFromQueryOrUrl(cleanedQuery)
            if (liveMeta != null) {
                return liveMeta.toDiscoveredServiceInfo(
                    sourceNote = "Fetched directly from ${ServiceLogoHelper.extractHost(liveMeta.websiteUrl) ?: liveMeta.websiteUrl} — enter your plan price below (AI lookup is not configured in this build)."
                )
            }
            error("AI lookup isn't configured in this build, and no website was reached for \"$cleanedQuery\". Enter a full website URL or fill details manually.")
        }

        val siteContext = if (directSiteHint != null) {
            "\nLive website context from ${directSiteHint.websiteUrl}: Title=\"${directSiteHint.title}\", Description=\"${directSiteHint.description}\"."
        } else {
            ""
        }

        val categoryGuide = SubscriptionCategory.entries.joinToString("; ") {
            "${it.name} (${it.displayName})"
        }
        val prompt = """
            Provide structured consumer subscription details for the service "$cleanedQuery".$siteContext
            Return accurate details:
            - officialName: the service's clean brand name
            - websiteUrl: official homepage URL (https://...)
            - category: closest match from $categoryGuide
            - accentColorHex: recognizable brand color hex (e.g. #007AFF)
            - summary: concise 1-sentence summary of what the service provides
            - hasFreeTrial and typicalTrialDays
            - plans: up to 4 common paid subscription plans (prefer prices in $preferredCurrency if known, otherwise USD) with billingCycle (WEEKLY, MONTHLY, QUARTERLY, or YEARLY).
        """.trimIndent()

        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val text = chunk.text
                    if (!text.isNullOrEmpty()) {
                        buffer.append(text)
                    }
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                error("Search returned an empty response. Please try again.")
            }

            val parsed = parseResponse(rawJson, cleanedQuery, preferredCurrency)
            // Enrich logo with high-res apple-touch-icon if direct site hint matched
            if (directSiteHint != null && directSiteHint.logoUrl.isNotBlank()) {
                parsed.copy(logoUrl = directSiteHint.logoUrl)
            } else {
                parsed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val configFailure = isFirebaseConfigFailure(e)
            // If AI quota, config, or transient service failure occurs, attempt live website metadata fetch.
            if (isTransientAiFailure(e) || configFailure || e is TimeoutCancellationException) {
                Log.w(TAG, "AI lookup unavailable; attempting live website metadata fetch for $cleanedQuery", e)
                val liveMeta = directSiteHint ?: websiteMetadataFetcher.fetchFromQueryOrUrl(cleanedQuery)
                if (liveMeta != null) {
                    val reason = if (configFailure) {
                        "AI lookup unavailable in this build — enter your plan price below."
                    } else {
                        "AI pricing quota reached — enter your plan price below."
                    }
                    return liveMeta.toDiscoveredServiceInfo(
                        sourceNote = "Fetched directly from ${ServiceLogoHelper.extractHost(liveMeta.websiteUrl) ?: liveMeta.websiteUrl} ($reason)"
                    )
                }
                if (configFailure) {
                    error("AI lookup isn't configured in this build, and no website was reached for \"$cleanedQuery\". Enter a full website URL or fill details manually.")
                }
            }
            throw e
        }
    }

    /**
     * Directly fetches live title, description, brand theme color, and logo from a URL with zero AI quota.
     */
    suspend fun lookupDirectWebsite(urlOrDomain: String): DiscoveredServiceInfo {
        val trimmed = urlOrDomain.trim()
        require(trimmed.isNotEmpty()) { "Enter a website URL like https://nextdns.io" }
        val meta = websiteMetadataFetcher.fetchFromQueryOrUrl(trimmed)
            ?: error("Could not reach a website for \"$trimmed\". Check the URL and try again.")
        return meta.toDiscoveredServiceInfo(
            sourceNote = "Fetched live from ${ServiceLogoHelper.extractHost(meta.websiteUrl) ?: meta.websiteUrl} — enter your plan price below."
        )
    }

    private fun DirectWebsiteMetadata.toDiscoveredServiceInfo(sourceNote: String): DiscoveredServiceInfo =
        DiscoveredServiceInfo(
            officialName = title,
            websiteUrl = websiteUrl,
            logoUrl = logoUrl,
            category = guessedCategory,
            accentColorHex = themeColorHex ?: guessedCategory.defaultColorHex,
            summary = description,
            hasFreeTrial = false,
            typicalTrialDays = 0,
            plans = emptyList(),
            source = LookupSource.DIRECT_WEBSITE,
            sourceNote = sourceNote
        )

    private fun parseResponse(
        rawJson: String,
        fallbackName: String,
        preferredCurrency: String
    ): DiscoveredServiceInfo {
        val root = JSONObject(rawJson)
        val officialName = root.optString("officialName").trim().ifEmpty { fallbackName }
        val normalizedWebsite = ServiceLogoHelper.normalizeWebsiteUrl(
            root.optString("websiteUrl").ifBlank {
                if (fallbackName.contains('.')) fallbackName else ""
            }
        )
        val logoUrl = ServiceLogoHelper.faviconUrlForWebsite(normalizedWebsite).orEmpty()

        val category = SubscriptionCategory.fromStoredName(root.optString("category"))

        val accentHex = parseHexColor(root.optString("accentColorHex"))
            ?: category.defaultColorHex

        val summary = root.optString("summary").trim()
        val hasFreeTrial = root.optBoolean("hasFreeTrial", false)
        val typicalTrialDays = root.optInt("typicalTrialDays", if (hasFreeTrial) 7 else 0).coerceIn(0, 365)

        val plansArray = root.optJSONArray("plans")
        val plans = buildList {
            if (plansArray != null) {
                for (i in 0 until plansArray.length()) {
                    val obj = plansArray.optJSONObject(i) ?: continue
                    val price = obj.optDouble("price", Double.NaN)
                    if (price.isNaN() || price <= 0.0) continue
                    val planName = obj.optString("planName").trim().ifEmpty { "Standard" }
                    val currency = obj.optString("currencyCode").trim().uppercase()
                        .takeIf { it.length == 3 } ?: preferredCurrency
                    val cycle = runCatching {
                        BillingCycle.valueOf(obj.optString("billingCycle").trim().uppercase())
                    }.getOrDefault(BillingCycle.MONTHLY)
                    add(
                        DiscoveredPlan(
                            planName = planName,
                            amountCents = (price * 100.0).roundToLong(),
                            currencyCode = currency,
                            billingCycle = cycle
                        )
                    )
                }
            }
        }

        return DiscoveredServiceInfo(
            officialName = officialName,
            websiteUrl = normalizedWebsite,
            logoUrl = logoUrl,
            category = category,
            accentColorHex = accentHex,
            summary = summary,
            hasFreeTrial = hasFreeTrial,
            typicalTrialDays = typicalTrialDays,
            plans = plans,
            source = LookupSource.GEMINI_AI
        )
    }

    private fun parseHexColor(raw: String): Long? {
        val cleaned = raw.trim().removePrefix("#")
        if (cleaned.length != 6) return null
        val rgb = cleaned.toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }
}
