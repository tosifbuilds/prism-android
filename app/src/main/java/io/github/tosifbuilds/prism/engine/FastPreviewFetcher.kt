package io.github.tosifbuilds.prism.engine

import io.github.tosifbuilds.prism.model.MediaMetadata
import io.github.tosifbuilds.prism.model.PlatformDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

object FastPreviewFetcher {

    private val client = OkHttpClient.Builder()
        .connectTimeout(2000, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    private val metaTagRegex = Regex(
        """<meta\s+[^>]*?(?:property|name)\s*=\s*["']([^"']+)["'][^>]*?content\s*=\s*["']([^"']*)["'][^>]*?>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val metaTagReverseRegex = Regex(
        """<meta\s+[^>]*?content\s*=\s*["']([^"']*)["'][^>]*?(?:property|name)\s*=\s*["']([^"']+)["'][^>]*?>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val titleTagRegex = Regex(
        """<title[^>]*>(.*?)</title>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    suspend fun fetchInstantPreview(rawUrl: String): MediaMetadata? = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return@withContext null
        if (PlatformDetector.isLikelyDrmUrl(url)) return@withContext null

        val lower = url.lowercase(Locale.US)
        val oembedEndpoint = resolveOembedEndpoint(url, lower)

        val preview = if (oembedEndpoint != null) {
            fetchOembed(url, oembedEndpoint) ?: fetchOpenGraph(url)
        } else {
            fetchOpenGraph(url)
        }

        preview
    }

    private fun resolveOembedEndpoint(url: String, lower: String): String? {
        val encoded = URLEncoder.encode(url, StandardCharsets.UTF_8.name())
        return when {
            lower.contains("youtube.com/") || lower.contains("youtu.be/") ->
                "https://www.youtube.com/oembed?url=$encoded&format=json"
            lower.contains("vimeo.com/") ->
                "https://vimeo.com/api/oembed.json?url=$encoded"
            lower.contains("tiktok.com/") ->
                "https://www.tiktok.com/oembed?url=$encoded"
            lower.contains("soundcloud.com/") ->
                "https://soundcloud.com/oembed?format=json&url=$encoded"
            lower.contains("reddit.com/") ->
                "https://www.reddit.com/oembed?url=$encoded"
            else -> null
        }
    }

    private fun fetchOembed(targetUrl: String, endpoint: String): MediaMetadata? {
        return runCatching {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val body = response.body?.string()?.takeIf { it.isNotBlank() } ?: return@runCatching null
                val json = JSONObject(body)

                val title = json.optString("title").trim()
                if (title.isBlank()) return@runCatching null

                val author = json.optString("author_name").trim()
                val provider = json.optString("provider_name").trim()
                val thumb = json.optString("thumbnail_url").trim()
                    .takeIf { it.isNotBlank() }
                    ?.let { upgradeHttps(it) }

                val brand = PlatformDetector.detect(targetUrl, provider.takeIf { it.isNotBlank() })
                MediaMetadata(
                    url = targetUrl,
                    title = decodeHtml(title),
                    uploader = decodeHtml(author.ifBlank { brand.name }),
                    durationSeconds = 0,
                    durationText = "",
                    viewCountText = null,
                    thumbnailUrl = thumb,
                    thumbnailResolutionText = null,
                    extractorKey = provider.takeIf { it.isNotBlank() },
                    platformName = brand.name,
                    videoQualities = emptyList(),
                    audioBitrates = emptyList(),
                    isPreviewOnly = true
                )
            }
        }.getOrNull()
    }

    private fun fetchOpenGraph(targetUrl: String): MediaMetadata? {
        return runCatching {
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val stream = response.body?.byteStream() ?: return@runCatching null

                // Read only the first 96 KB so HTML head parses in a few milliseconds
                val buffer = ByteArray(8192)
                val out = StringBuilder()
                var totalRead = 0
                val maxBytes = 96 * 1024
                while (totalRead < maxBytes) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    out.append(String(buffer, 0, read, StandardCharsets.UTF_8))
                    totalRead += read
                    if (out.contains("</head>", ignoreCase = true)) break
                }

                val html = out.toString()
                val meta = mutableMapOf<String, String>()
                metaTagRegex.findAll(html).forEach { match ->
                    val key = match.groupValues[1].lowercase(Locale.US).trim()
                    val value = match.groupValues[2].trim()
                    if (value.isNotEmpty() && !meta.containsKey(key)) {
                        meta[key] = decodeHtml(value)
                    }
                }
                metaTagReverseRegex.findAll(html).forEach { match ->
                    val value = match.groupValues[1].trim()
                    val key = match.groupValues[2].lowercase(Locale.US).trim()
                    if (value.isNotEmpty() && !meta.containsKey(key)) {
                        meta[key] = decodeHtml(value)
                    }
                }

                val pageTitle = meta["og:title"]
                    ?: meta["twitter:title"]
                    ?: titleTagRegex.find(html)?.groupValues?.getOrNull(1)?.let { decodeHtml(it).trim() }

                val imageUrl = (meta["og:image:secure_url"] ?: meta["og:image"] ?: meta["twitter:image"])
                    ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                    ?.let { upgradeHttps(it) }

                val siteName = meta["og:site_name"]?.trim()?.takeIf { it.isNotBlank() }

                if (pageTitle.isNullOrBlank() && imageUrl.isNullOrBlank()) return@runCatching null

                val brand = PlatformDetector.detect(targetUrl, siteName)
                val cleanedTitle = pageTitle?.replace(Regex("""\s+"""), " ")?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: brand.name

                MediaMetadata(
                    url = targetUrl,
                    title = cleanedTitle,
                    uploader = siteName ?: brand.name,
                    durationSeconds = 0,
                    durationText = "",
                    viewCountText = null,
                    thumbnailUrl = imageUrl,
                    thumbnailResolutionText = null,
                    extractorKey = siteName,
                    platformName = brand.name,
                    videoQualities = emptyList(),
                    audioBitrates = emptyList(),
                    isPreviewOnly = true
                )
            }
        }.getOrNull()
    }

    private fun upgradeHttps(url: String): String {
        return if (url.startsWith("http://", ignoreCase = true)) {
            "https://" + url.substring(7)
        } else {
            url
        }
    }

    private fun decodeHtml(input: String): String {
        var text = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        text = Regex("""&#(\d+);""").replace(text) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else ""
        }
        text = Regex("""&#x([0-9a-fA-F]+);""").replace(text) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else ""
        }
        return text
    }
}
