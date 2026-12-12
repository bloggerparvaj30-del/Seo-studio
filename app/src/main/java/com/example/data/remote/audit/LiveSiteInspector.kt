package com.example.data.remote.audit

import com.example.core.common.ConnectivityObserver
import com.example.domain.model.BrokenLinkResult
import com.example.domain.model.LiveAuditResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LiveSiteInspector @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val connectivityObserver: ConnectivityObserver
) {

    suspend fun inspectWebsite(rawUrl: String): Result<LiveAuditResult> = withContext(Dispatchers.IO) {
        if (!connectivityObserver.isCurrentlyOnline()) {
            return@withContext Result.failure(
                IllegalStateException("Live website audit requires an active internet connection.")
            )
        }
        val normalizedUrl = normalizeHttpsUrl(rawUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid https:// website URL."))

        runCatching {
            val redirectChain = mutableListOf<String>()
            val noRedirectClient = okHttpClient.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()

            var currentUrl = normalizedUrl
            var responseStatus = 0
            var htmlBody = ""
            val startMs = System.currentTimeMillis()

            for (hop in 0..5) {
                redirectChain.add(currentUrl)
                val req = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "SEOStudio-Android-Audit/1.0")
                    .get()
                    .build()

                noRedirectClient.newCall(req).execute().use { resp ->
                    responseStatus = resp.code
                    if (resp.isRedirect) {
                        val loc = resp.header("Location")
                        if (loc.isNullOrBlank()) {
                            break
                        }
                        currentUrl = URI(currentUrl).resolve(loc).toString()
                    } else {
                        htmlBody = resp.body?.string().orEmpty()
                        break
                    }
                }
            }
            val elapsedMs = System.currentTimeMillis() - startMs

            val doc = Jsoup.parse(htmlBody, currentUrl)
            val pageTitle = doc.title().trim()
            val metaDesc = doc.selectFirst("meta[name=description]")?.attr("content").orEmpty().trim()
            val canonical = doc.selectFirst("link[rel=canonical]")?.attr("href").orEmpty().trim()
            val robotsMeta = doc.selectFirst("meta[name=robots]")?.attr("content").orEmpty().trim()

            val ogTags = doc.select("meta[property^=og:]").associate {
                it.attr("property").trim() to it.attr("content").trim()
            }
            val twitterTags = doc.select("meta[name^=twitter:]").associate {
                it.attr("name").trim() to it.attr("content").trim()
            }
            val jsonLdCount = doc.select("script[type=application/ld+json]").size

            val baseOrigin = runCatching {
                val uri = URI(currentUrl)
                "${uri.scheme}://${uri.authority}"
            }.getOrDefault(currentUrl.trimEnd('/'))

            val robotsTxt = fetchSmallResource("$baseOrigin/robots.txt")
            val robotsPresent = robotsTxt.first in 200..299 && robotsTxt.second.isNotBlank()

            val sitemapResp = fetchSmallResource("$baseOrigin/sitemap.xml")
            val sitemapPresent = sitemapResp.first in 200..299 &&
                (sitemapResp.second.contains("<urlset", ignoreCase = true) ||
                    sitemapResp.second.contains("<sitemapindex", ignoreCase = true))
            val sitemapUrlCount = if (sitemapPresent) {
                Regex("<loc>", RegexOption.IGNORE_CASE).findAll(sitemapResp.second).count()
            } else 0

            // Inspect up to 8 outbound/internal hyperlinks for broken status
            val candidateLinks = doc.select("a[href]")
                .map { it.absUrl("href").trim() }
                .filter { it.startsWith("https://") || it.startsWith("http://") }
                .distinct()
                .take(8)

            val brokenLinks = mutableListOf<BrokenLinkResult>()
            for (link in candidateLinks) {
                val code = checkLinkStatus(link)
                if (code >= 400 || code == 0) {
                    val msg = when (code) {
                        0 -> "Connection failed or timed out"
                        401, 403 -> "Access restricted (HTTP $code)"
                        429 -> "Rate limited (HTTP 429)"
                        else -> "HTTP $code"
                    }
                    brokenLinks.add(BrokenLinkResult(url = link, statusCode = code, message = msg))
                }
            }

            LiveAuditResult(
                targetUrl = normalizedUrl,
                finalUrl = currentUrl,
                httpStatusCode = responseStatus,
                redirectChain = redirectChain,
                responseTimeMs = elapsedMs,
                pageTitle = pageTitle,
                metaDescription = metaDesc,
                canonicalUrl = canonical,
                robotsMeta = robotsMeta,
                openGraphTags = ogTags,
                twitterTags = twitterTags,
                jsonLdCount = jsonLdCount,
                robotsTxtPresent = robotsPresent,
                robotsTxtPreview = robotsTxt.second.take(600),
                sitemapPresent = sitemapPresent,
                sitemapUrlCount = sitemapUrlCount,
                checkedLinksCount = candidateLinks.size,
                brokenLinks = brokenLinks,
                errorMessage = when {
                    responseStatus == 401 || responseStatus == 403 -> "Target site returned HTTP $responseStatus (authentication or bot protection)."
                    responseStatus == 429 -> "Target site rate-limited this request (HTTP 429)."
                    responseStatus >= 400 -> "Target site returned HTTP $responseStatus."
                    else -> null
                }
            )
        }
    }

    private fun fetchSmallResource(url: String): Pair<Int, String> = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SEOStudio-Android-Audit/1.0")
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty().take(120_000)
        }
    }.getOrDefault(0 to "")

    private fun checkLinkStatus(url: String): Int = runCatching {
        val headReq = Request.Builder()
            .url(url)
            .header("User-Agent", "SEOStudio-Android-Audit/1.0")
            .head()
            .build()
        okHttpClient.newCall(headReq).execute().use { resp ->
            if (resp.code == 405) {
                val getReq = Request.Builder()
                    .url(url)
                    .header("User-Agent", "SEOStudio-Android-Audit/1.0")
                    .get()
                    .build()
                okHttpClient.newCall(getReq).execute().use { it.code }
            } else {
                resp.code
            }
        }
    }.getOrDefault(0)

    private fun normalizeHttpsUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://" + trimmed.removePrefix("http://").removePrefix("HTTP://")
        } else {
            "https://$trimmed"
        }
        return runCatching {
            val uri = URI(withScheme)
            if (uri.host.isNullOrBlank()) null else uri.toString()
        }.getOrNull()
    }
}
