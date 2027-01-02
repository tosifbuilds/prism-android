package io.github.tosifbuilds.prism.engine

import android.content.Context
import android.text.Html
import io.github.tosifbuilds.prism.PrismApplication
import io.github.tosifbuilds.prism.data.MediaStorageHelper
import io.github.tosifbuilds.prism.data.PublishedMediaFile
import io.github.tosifbuilds.prism.model.AudioBitrateOption
import io.github.tosifbuilds.prism.model.FormatUtils
import io.github.tosifbuilds.prism.model.MediaErrorType
import io.github.tosifbuilds.prism.model.MediaMetadata
import io.github.tosifbuilds.prism.model.PlatformDetector
import io.github.tosifbuilds.prism.model.PrismMediaException
import io.github.tosifbuilds.prism.model.VideoQualityOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight OkHttp HTML / JSON-LD / OpenGraph fallback extractor used only when yt-dlp fails
 * on niche pages, Pinterest, Threads, or IG carousels.
 */
object WebMediaFallbackExtractor {

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val directStreamCache = ConcurrentHashMap<String, String>()
    private val activeCalls = ConcurrentHashMap<String, okhttp3.Call>()

    private val jsonLdRegex = Regex(
        """<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val metaTagRegex = Regex(
        """<meta\b[^>]+>""",
        RegexOption.IGNORE_CASE
    )
    private val attrRegex = Regex(
        """(property|name|content)\s*=\s*["']([^"']*)["']""",
        RegexOption.IGNORE_CASE
    )
    private val videoSrcRegex = Regex(
        """<(?:video|source)[^>]+src=["'](https?://[^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val mp4UrlRegex = Regex(
        """https?(?::\\?/\\?/|\://)[^\s"'<>\\]+\.mp4(?:\?[^\s"'<>\\]*)?""",
        RegexOption.IGNORE_CASE
    )
    private val previewHintRegex = Regex("""(trailer|preview|teaser|sample|promo)""", RegexOption.IGNORE_CASE)

    fun hasDirectStream(pageUrl: String): Boolean = directStreamCache.containsKey(pageUrl.trim())

    fun getDirectStream(pageUrl: String): String? = directStreamCache[pageUrl.trim()]

    fun cancelCall(processId: String) {
        activeCalls.remove(processId)?.cancel()
    }

    suspend fun extract(
        pageUrl: String,
        httpClient: OkHttpClient
    ): MediaMetadata? = withContext(Dispatchers.IO) {
        val cleanUrl = pageUrl.trim()
        val html = runCatching {
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentType = resp.header("Content-Type").orEmpty()
                if (contentType.startsWith("video/", ignoreCase = true) ||
                    contentType.startsWith("audio/", ignoreCase = true)
                ) {
                    directStreamCache[cleanUrl] = cleanUrl
                    val brand = PlatformDetector.detect(cleanUrl)
                    return@withContext buildMetadata(
                        pageUrl = cleanUrl,
                        title = "${brand.name} Media",
                        uploader = brand.name,
                        thumbnail = null,
                        durationSeconds = 0
                    )
                }
                resp.body?.string()?.take(600_000)
            }
        }.getOrNull() ?: return@withContext null

        val metas = parseMetaTags(html)
        var title = metas["og:title"] ?: metas["twitter:title"]
        var thumbnail = metas["og:image"] ?: metas["twitter:image"]
        var durationSeconds = 0
        val candidates = LinkedHashSet<String>()

        // 1. JSON-LD VideoObject inspection
        jsonLdRegex.findAll(html).forEach { match ->
            val rawJson = match.groupValues[1].trim()
            parseJsonLdCandidates(rawJson, candidates) { ldTitle, ldThumb, ldDur ->
                if (title.isNullOrBlank() && !ldTitle.isNullOrBlank()) title = ldTitle
                if (thumbnail.isNullOrBlank() && !ldThumb.isNullOrBlank()) thumbnail = ldThumb
                if (durationSeconds <= 0 && ldDur > 0) durationSeconds = ldDur
            }
        }

        // 2. OpenGraph / Twitter direct video tags
        listOf(
            "og:video:secure_url",
            "og:video",
            "og:video:url",
            "twitter:player:stream"
        ).forEach { key ->
            val v = metas[key]?.let { unescapeUrl(it) }
            if (!v.isNullOrBlank() && looksLikeDirectMedia(v)) {
                candidates.add(v)
            }
        }

        // 3. Inline <video> / <source> tags
        videoSrcRegex.findAll(html).forEach { match ->
            val v = unescapeUrl(match.groupValues[1])
            if (looksLikeDirectMedia(v)) candidates.add(v)
        }

        // 4. Escaped MP4 URLs in inline JSON blobs (Pinterest, Threads, IG embeds)
        mp4UrlRegex.findAll(html).take(20).forEach { match ->
            val raw = unescapeUrl(match.value)
            if (raw.startsWith("https://") || raw.startsWith("http://")) {
                candidates.add(raw)
            }
        }

        if (candidates.isEmpty()) return@withContext null

        // Prefer non-preview/non-trailer direct streams
        val nonPreview = candidates.filterNot { previewHintRegex.containsMatchIn(it) }
        val chosen = (if (nonPreview.isNotEmpty()) nonPreview else candidates.toList()).first()
        directStreamCache[cleanUrl] = chosen

        buildMetadata(
            pageUrl = cleanUrl,
            title = title?.let { Html.fromHtml(it, Html.FROM_HTML_MODE_LEGACY).toString().trim() },
            uploader = PlatformDetector.detect(cleanUrl).name,
            thumbnail = thumbnail?.let { unescapeUrl(it) },
            durationSeconds = durationSeconds
        )
    }

    suspend fun downloadDirectVideo(
        context: Context,
        pageUrl: String,
        titleHint: String,
        httpClient: OkHttpClient,
        customTreeUri: String?,
        customFolderLabel: String?,
        processId: String,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        val streamUrl = directStreamCache[pageUrl.trim()]
            ?: throw PrismMediaException(MediaErrorType.GENERAL, "Couldn't resolve direct media stream.")

        val stagingDir = File(context.externalCacheDir ?: context.cacheDir, "dl_fallback/$processId").apply {
            deleteRecursively()
            mkdirs()
        }
        val tempFile = File(stagingDir, "fallback_media.mp4")

        try {
            streamToFile(streamUrl, pageUrl, tempFile, httpClient, processId, onProgress)
            val cleanBase = FormatUtils.sanitizeFileName(titleHint)
            MediaStorageHelper.publishFileToDownloads(
                context = context,
                sourceFile = tempFile,
                desiredFileName = "$cleanBase.mp4",
                mimeType = "video/mp4",
                customTreeUri = customTreeUri,
                customFolderLabel = customFolderLabel
            )
        } finally {
            activeCalls.remove(processId)
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    suspend fun downloadDirectAudio(
        context: Context,
        pageUrl: String,
        bitrateKbps: Int,
        titleHint: String,
        httpClient: OkHttpClient,
        customTreeUri: String?,
        customFolderLabel: String?,
        processId: String,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        val streamUrl = directStreamCache[pageUrl.trim()]
            ?: throw PrismMediaException(MediaErrorType.GENERAL, "Couldn't resolve direct media stream.")

        val stagingDir = File(context.externalCacheDir ?: context.cacheDir, "dl_fallback/$processId").apply {
            deleteRecursively()
            mkdirs()
        }
        val tempVideo = File(stagingDir, "source.mp4")
        val tempMp3 = File(stagingDir, "output.mp3")

        try {
            streamToFile(streamUrl, pageUrl, tempVideo, httpClient, processId) { snap ->
                onProgress(snap.copy(percent = (snap.percent * 0.82f).coerceIn(1f, 82f)))
            }
            PrismApplication.instance.awaitEngineReady().getOrThrow()
            convertFileToMp3(context, tempVideo, tempMp3, bitrateKbps)
            onProgress(DownloadProgressSnapshot(98f, -1L, ""))

            val cleanBase = FormatUtils.sanitizeFileName(titleHint)
            MediaStorageHelper.publishFileToDownloads(
                context = context,
                sourceFile = tempMp3,
                desiredFileName = "$cleanBase.mp3",
                mimeType = "audio/mpeg",
                customTreeUri = customTreeUri,
                customFolderLabel = customFolderLabel
            )
        } finally {
            activeCalls.remove(processId)
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private suspend fun streamToFile(
        streamUrl: String,
        referer: String,
        target: File,
        httpClient: OkHttpClient,
        processId: String,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ) {
        val req = Request.Builder()
            .url(streamUrl)
            .header("User-Agent", BROWSER_UA)
            .header("Referer", referer)
            .build()
        val call = httpClient.newCall(req)
        activeCalls[processId] = call

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw PrismMediaException(MediaErrorType.GENERAL, "Download failed (HTTP ${resp.code}).")
                }
                val body = resp.body ?: throw PrismMediaException(MediaErrorType.GENERAL, "Empty media stream.")
                val totalBytes = body.contentLength()
                val startTimeNs = System.nanoTime()
                var lastReportMs = 0L
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 160L) {
                                lastReportMs = now
                                val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0)
                                    .coerceAtLeast(0.05)
                                val bytesPerSec = downloaded / elapsedSec
                                val speedLabel = formatSpeed(bytesPerSec)
                                val pct = if (totalBytes > 0L) {
                                    ((downloaded.toDouble() / totalBytes.toDouble()) * 100.0).toFloat()
                                        .coerceIn(1f, 99f)
                                } else {
                                    40f
                                }
                                onProgress(DownloadProgressSnapshot(pct, -1L, speedLabel))
                            }
                        }
                    }
                }
            }
        } catch (e: java.io.IOException) {
            if (call.isCanceled()) throw CancellationException("Canceled")
            throw e
        }
    }

    private fun convertFileToMp3(context: Context, inputFile: File, outputMp3: File, bitrateKbps: Int) {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val ffmpegBin = File(nativeDir, "libffmpeg.so")
        if (!ffmpegBin.exists()) {
            throw PrismMediaException(MediaErrorType.GENERAL, "Audio converter unavailable.")
        }
        val baseDir = File(context.noBackupFilesDir, "youtubedl-android/packages")
        val pb = ProcessBuilder(
            ffmpegBin.absolutePath, "-y",
            "-i", inputFile.absolutePath,
            "-vn", "-c:a", "libmp3lame", "-b:a", "${bitrateKbps}k",
            outputMp3.absolutePath
        ).redirectErrorStream(true)
        val env = pb.environment()
        env["LD_LIBRARY_PATH"] = listOf(
            File(baseDir, "ffmpeg/usr/lib").absolutePath,
            File(baseDir, "python/usr/lib").absolutePath,
            nativeDir.absolutePath,
            env["LD_LIBRARY_PATH"].orEmpty()
        ).filter { it.isNotBlank() }.joinToString(":")

        val proc = pb.start()
        proc.inputStream.bufferedReader().use { r -> while (r.readLine() != null) {} }
        if (proc.waitFor() != 0 || !outputMp3.exists()) {
            throw PrismMediaException(MediaErrorType.GENERAL, "Couldn't convert media to MP3.")
        }
    }

    private fun buildMetadata(
        pageUrl: String,
        title: String?,
        uploader: String,
        thumbnail: String?,
        durationSeconds: Int
    ): MediaMetadata {
        val brand = PlatformDetector.detect(pageUrl)
        return MediaMetadata(
            url = pageUrl,
            title = title?.takeIf { it.isNotBlank() } ?: "${brand.name} Media",
            uploader = uploader,
            durationSeconds = durationSeconds,
            durationText = FormatUtils.formatDuration(durationSeconds),
            viewCountText = null,
            thumbnailUrl = thumbnail,
            thumbnailResolutionText = "HD Cover",
            extractorKey = brand.name,
            platformName = brand.name,
            videoQualities = listOf(VideoQualityOption(height = 1080, label = "Best Quality")),
            audioBitrates = listOf(320, 192, 128).map {
                AudioBitrateOption(it, "${it}K", "$it kbps")
            },
            isPreviewOnly = false
        )
    }

    private fun parseMetaTags(html: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        metaTagRegex.findAll(html).forEach { tagMatch ->
            val attrs = HashMap<String, String>()
            attrRegex.findAll(tagMatch.value).forEach { attrMatch ->
                attrs[attrMatch.groupValues[1].lowercase(Locale.US)] = attrMatch.groupValues[2]
            }
            val key = (attrs["property"] ?: attrs["name"])?.lowercase(Locale.US) ?: return@forEach
            val value = attrs["content"]?.trim().orEmpty()
            if (value.isNotEmpty() && !map.containsKey(key)) {
                map[key] = value
            }
        }
        return map
    }

    private fun parseJsonLdCandidates(
        rawJson: String,
        candidates: MutableSet<String>,
        onMeta: (title: String?, thumb: String?, durationSec: Int) -> Unit
    ) {
        runCatching {
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { inspectJsonLdObject(it, candidates, onMeta) }
                }
            } else if (trimmed.startsWith("{")) {
                inspectJsonLdObject(JSONObject(trimmed), candidates, onMeta)
            }
        }
    }

    private fun inspectJsonLdObject(
        obj: JSONObject,
        candidates: MutableSet<String>,
        onMeta: (title: String?, thumb: String?, durationSec: Int) -> Unit
    ) {
        val contentUrl = obj.optString("contentUrl").trim()
        if (contentUrl.startsWith("http") && looksLikeDirectMedia(contentUrl)) {
            candidates.add(unescapeUrl(contentUrl))
        }
        val title = obj.optString("name").ifBlank { obj.optString("headline") }.takeIf { it.isNotBlank() }
        val thumb = when (val rawThumb = obj.opt("thumbnailUrl")) {
            is String -> rawThumb.takeIf { it.startsWith("http") }
            is JSONArray -> rawThumb.optString(0).takeIf { it.startsWith("http") }
            else -> null
        }
        val dur = parseIso8601Duration(obj.optString("duration"))
        onMeta(title, thumb, dur)

        obj.optJSONArray("@graph")?.let { graph ->
            for (i in 0 until graph.length()) {
                graph.optJSONObject(i)?.let { inspectJsonLdObject(it, candidates, onMeta) }
            }
        }
    }

    private fun parseIso8601Duration(iso: String): Int {
        if (iso.isBlank()) return 0
        val match = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""", RegexOption.IGNORE_CASE).find(iso)
            ?: return 0
        val h = match.groupValues[1].toIntOrNull() ?: 0
        val m = match.groupValues[2].toIntOrNull() ?: 0
        val s = match.groupValues[3].toIntOrNull() ?: 0
        return h * 3600 + m * 60 + s
    }

    private fun looksLikeDirectMedia(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains(".mp4") || lower.contains(".m3u8") || lower.contains(".webm") || lower.contains("video")
    }

    private fun unescapeUrl(raw: String): String {
        return raw
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u003d", "=")
            .replace("\\u0025", "%")
            .replace("&amp;", "&")
            .trim()
    }

    private fun formatSpeed(bytesPerSec: Double): String {
        val mb = 1024.0 * 1024.0
        val kb = 1024.0
        return when {
            bytesPerSec >= mb -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / mb)
            bytesPerSec >= kb -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / kb)
            else -> "${bytesPerSec.toInt()} B/s"
        }
    }
}
