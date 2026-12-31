package io.github.tosifbuilds.prism.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import io.github.tosifbuilds.prism.PrismApplication
import io.github.tosifbuilds.prism.data.MediaStorageHelper
import io.github.tosifbuilds.prism.data.PublishedMediaFile
import io.github.tosifbuilds.prism.model.AudioBitrateOption
import io.github.tosifbuilds.prism.model.FormatUtils
import io.github.tosifbuilds.prism.model.MediaErrorType
import io.github.tosifbuilds.prism.model.MediaMetadata
import io.github.tosifbuilds.prism.model.PlatformDetector
import io.github.tosifbuilds.prism.model.PrismMediaException
import io.github.tosifbuilds.prism.model.SubtitleTrack
import io.github.tosifbuilds.prism.model.TranscriptCue
import io.github.tosifbuilds.prism.model.VideoQualityOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

data class Layer1TranscriptResult(
    val cues: List<TranscriptCue>,
    val availableTracks: List<SubtitleTrack>,
    val activeLanguageCode: String?
)

data class DownloadProgressSnapshot(
    val percent: Float,
    val etaSeconds: Long,
    val speedLabel: String
)

class PrismEngine(private val context: Context) {

    private val appContext = context.applicationContext

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val imageLoader = ImageLoader.Builder(appContext)
        .okHttpClient(httpClient)
        .build()

    private val ytdlpSpeedRegex = Regex("""at\s+([0-9.]+\s*[KMGTP]?i?B/s)""", RegexOption.IGNORE_CASE)
    private val aria2SpeedRegex = Regex("""DL:([0-9.]+\s*[KMGTP]?i?B)""", RegexOption.IGNORE_CASE)

    suspend fun fetchMetadata(
        url: String,
        cookieFile: File?
    ): MediaMetadata = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true))) {
            throw PrismMediaException(
                MediaErrorType.INVALID_URL,
                "Paste a valid http:// or https:// media link."
            )
        }

        if (PlatformDetector.isLikelyDrmUrl(cleanUrl)) {
            throw PrismMediaException(
                MediaErrorType.DRM_PROTECTED,
                "This streaming service uses DRM protection and cannot be downloaded."
            )
        }

        PrismApplication.instance.awaitEngineReady().getOrElse { err ->
            throw PrismMediaException(
                MediaErrorType.GENERAL,
                "Media engine is still starting up. Try again in a moment.",
                err
            )
        }

        val request = YoutubeDLRequest(cleanUrl).apply {
            addOption("--no-playlist")
            addOption("--no-check-certificates")
            addOption("--socket-timeout", "10")
            addOption("--skip-download")
            if (isYouTubeUrl(cleanUrl)) {
                addOption("--extractor-args", "youtube:player_client=android,web")
            }
            if (cookieFile != null && cookieFile.exists() && cookieFile.length() > 0L) {
                addOption("--cookies", cookieFile.absolutePath)
            }
        }

        val info: VideoInfo = try {
            YoutubeDL.getInstance().getInfo(request)
        } catch (e: YoutubeDL.CanceledException) {
            throw CancellationException("Canceled")
        } catch (e: InterruptedException) {
            throw CancellationException("Interrupted")
        } catch (e: Exception) {
            throw classifyError(cleanUrl, e)
        }

        val brand = PlatformDetector.detect(cleanUrl, info.extractorKey ?: info.extractor)
        val title = info.title?.trim()?.takeIf { it.isNotEmpty() }
            ?: info.fulltitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: "${brand.name} Media"
        val uploader = info.uploader?.trim()?.takeIf { it.isNotEmpty() }
            ?: info.uploaderId?.trim()?.takeIf { it.isNotEmpty() }
            ?: brand.name

        val bestThumbnailPair = selectBestThumbnail(info)
        val videoQualities = buildVideoQualities(info)
        val audioBitrates = buildAudioBitrates(info.duration)

        MediaMetadata(
            url = cleanUrl,
            title = title,
            uploader = uploader,
            durationSeconds = info.duration,
            durationText = FormatUtils.formatDuration(info.duration),
            viewCountText = FormatUtils.formatViews(info.viewCount),
            thumbnailUrl = bestThumbnailPair.first,
            thumbnailResolutionText = bestThumbnailPair.second,
            extractorKey = info.extractorKey ?: info.extractor,
            platformName = brand.name,
            videoQualities = videoQualities,
            audioBitrates = audioBitrates,
            isPreviewOnly = false,
            mediaWidth = info.width,
            mediaHeight = info.height
        )
    }

    suspend fun downloadVideo(
        url: String,
        maxHeight: Int,
        includeAudio: Boolean,
        titleHint: String,
        cookieFile: File?,
        customTreeUri: String?,
        customFolderLabel: String?,
        processId: String,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        PrismApplication.instance.awaitEngineReady().getOrThrow()

        val stagingDir = File(appContext.externalCacheDir ?: appContext.cacheDir, "dl_video/$processId").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-check-certificates")
                addOption("--socket-timeout", "10")
                addOption("--newline")
                if (isYouTubeUrl(url)) {
                    addOption("--extractor-args", "youtube:player_client=android,web")
                }
                applyNetworkAdaptiveSpeedOptions(this)

                if (cookieFile != null && cookieFile.exists() && cookieFile.length() > 0L) {
                    addOption("--cookies", cookieFile.absolutePath)
                }

                if (includeAudio) {
                    val formatSelector = if (maxHeight > 0) {
                        "bestvideo[height<=$maxHeight][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$maxHeight]+bestaudio/best[height<=$maxHeight][ext=mp4]/best[height<=$maxHeight]/best"
                    } else {
                        "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best[ext=mp4]/best"
                    }
                    addOption("-f", formatSelector)
                    // Fast stream-copy remuxing without slow video re-encoding
                    addOption("--merge-output-format", "mp4")
                } else {
                    val mutedSelector = if (maxHeight > 0) {
                        "bestvideo[height<=$maxHeight][ext=mp4]/bestvideo[height<=$maxHeight]/best[height<=$maxHeight]/best"
                    } else {
                        "bestvideo[ext=mp4]/bestvideo/best"
                    }
                    addOption("-f", mutedSelector)
                    addOption("--remux-video", "mp4")
                    addOption("--postprocessor-args", "ffmpeg:-an -c:v copy")
                }

                addOption("-o", File(stagingDir, "video_out.%(ext)s").absolutePath)
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, eta, line ->
                val speed = parseSpeedLabel(line)
                if (progress >= 0f || speed.isNotEmpty()) {
                    onProgress(
                        DownloadProgressSnapshot(
                            percent = progress.coerceIn(0f, 100f),
                            etaSeconds = eta,
                            speedLabel = speed
                        )
                    )
                }
            }

            val outputFile = findDownloadedMediaFile(stagingDir)
                ?: throw PrismMediaException(MediaErrorType.GENERAL, "Video download finished without an output file.")

            val ext = outputFile.extension.lowercase(Locale.US).ifBlank { "mp4" }
            val mimeType = when (ext) {
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                else -> "video/mp4"
            }
            val cleanBase = FormatUtils.sanitizeFileName(titleHint)
            val suffix = if (includeAudio) "" else "_muted"
            val finalName = "${cleanBase}${suffix}.$ext"

            MediaStorageHelper.publishFileToDownloads(
                context = appContext,
                sourceFile = outputFile,
                desiredFileName = finalName,
                mimeType = mimeType,
                customTreeUri = customTreeUri,
                customFolderLabel = customFolderLabel
            )
        } catch (e: YoutubeDL.CanceledException) {
            throw CancellationException("Download canceled")
        } catch (e: InterruptedException) {
            throw CancellationException("Download interrupted")
        } catch (e: PrismMediaException) {
            throw e
        } catch (e: Exception) {
            throw classifyError(url, e)
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    suspend fun downloadAudio(
        url: String,
        bitrateKbps: Int,
        embedCoverArt: Boolean,
        titleHint: String,
        cookieFile: File?,
        customTreeUri: String?,
        customFolderLabel: String?,
        processId: String,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        PrismApplication.instance.awaitEngineReady().getOrThrow()

        val stagingDir = File(appContext.externalCacheDir ?: appContext.cacheDir, "dl_audio/$processId").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-check-certificates")
                addOption("--socket-timeout", "10")
                addOption("--newline")
                if (isYouTubeUrl(url)) {
                    addOption("--extractor-args", "youtube:player_client=android,web")
                }
                applyNetworkAdaptiveSpeedOptions(this)

                if (cookieFile != null && cookieFile.exists() && cookieFile.length() > 0L) {
                    addOption("--cookies", cookieFile.absolutePath)
                }
                addOption("-f", "bestaudio/best")
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", "${bitrateKbps}K")
                if (embedCoverArt) {
                    addOption("--embed-thumbnail")
                    addOption("--convert-thumbnails", "jpg")
                    addOption("--add-metadata")
                }
                addOption("-o", File(stagingDir, "audio_out.%(ext)s").absolutePath)
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, eta, line ->
                val speed = parseSpeedLabel(line)
                if (progress >= 0f || speed.isNotEmpty()) {
                    onProgress(
                        DownloadProgressSnapshot(
                            percent = progress.coerceIn(0f, 100f),
                            etaSeconds = eta,
                            speedLabel = speed
                        )
                    )
                }
            }

            val outputFile = stagingDir.listFiles()
                ?.filter { it.isFile && it.extension.equals("mp3", ignoreCase = true) }
                ?.maxByOrNull { it.length() }
                ?: findDownloadedMediaFile(stagingDir)
                ?: throw PrismMediaException(MediaErrorType.GENERAL, "Audio extraction finished without an MP3 file.")

            val cleanBase = FormatUtils.sanitizeFileName(titleHint)
            val finalName = "$cleanBase.mp3"

            MediaStorageHelper.publishFileToDownloads(
                context = appContext,
                sourceFile = outputFile,
                desiredFileName = finalName,
                mimeType = "audio/mpeg",
                customTreeUri = customTreeUri,
                customFolderLabel = customFolderLabel
            )
        } catch (e: YoutubeDL.CanceledException) {
            throw CancellationException("Download canceled")
        } catch (e: InterruptedException) {
            throw CancellationException("Download interrupted")
        } catch (e: PrismMediaException) {
            throw e
        } catch (e: Exception) {
            throw classifyError(url, e)
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    suspend fun downloadCover(
        thumbnailUrl: String,
        titleHint: String
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(thumbnailUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/128.0.0.0 Mobile Safari/537.36")
            .build()

        val rawBytes = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw PrismMediaException(MediaErrorType.GENERAL, "Unable to download cover image (HTTP ${response.code}).")
            }
            response.body?.bytes() ?: throw PrismMediaException(MediaErrorType.GENERAL, "Cover image was empty.")
        }

        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
        val finalBytes = if (bitmap != null) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
            out.toByteArray()
        } else {
            rawBytes
        }

        val cleanBase = FormatUtils.sanitizeFileName(titleHint)
        MediaStorageHelper.publishBytesToPictures(
            context = appContext,
            bytes = finalBytes,
            desiredFileName = "${cleanBase}_cover.jpg",
            mimeType = "image/jpeg"
        )
    }

    suspend fun fetchLayer1Transcript(
        url: String,
        preferredLanguageCode: String?,
        cookieFile: File?,
        processId: String
    ): Layer1TranscriptResult = withContext(Dispatchers.IO) {
        PrismApplication.instance.awaitEngineReady().getOrThrow()

        val stagingDir = File(appContext.cacheDir, "subs/$processId").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            val targetLangSelector = preferredLanguageCode?.let { "$it,$it.*" } ?: "en.*,en,orig"

            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-check-certificates")
                addOption("--socket-timeout", "10")
                addOption("--skip-download")
                addOption("--write-info-json")
                addOption("--write-subs")
                addOption("--write-auto-subs")
                addOption("--sub-format", "vtt")
                addOption("--sub-langs", targetLangSelector)
                if (isYouTubeUrl(url)) {
                    addOption("--extractor-args", "youtube:player_client=android,web")
                }
                if (cookieFile != null && cookieFile.exists() && cookieFile.length() > 0L) {
                    addOption("--cookies", cookieFile.absolutePath)
                }
                addOption("-o", File(stagingDir, "caption").absolutePath)
            }

            runCatching {
                YoutubeDL.getInstance().execute(request, processId, null)
            }.onFailure { err ->
                if (err is YoutubeDL.CanceledException || err is InterruptedException) {
                    throw CancellationException("Transcript canceled")
                }
            }

            val infoJsonFile = stagingDir.listFiles()?.firstOrNull { it.name.endsWith(".info.json") }
            val availableTracks = infoJsonFile?.let { parseSubtitleTracksFromInfoJson(it) }.orEmpty()

            var vttFile = findBestVttFile(stagingDir, preferredLanguageCode)

            if (vttFile == null && preferredLanguageCode == null && availableTracks.isNotEmpty()) {
                val fallbackTrack = availableTracks.first()
                val secondRequest = YoutubeDLRequest(url).apply {
                    addOption("--no-playlist")
                    addOption("--no-check-certificates")
                    addOption("--socket-timeout", "10")
                    addOption("--skip-download")
                    addOption("--write-subs")
                    addOption("--write-auto-subs")
                    addOption("--sub-format", "vtt")
                    addOption("--sub-langs", fallbackTrack.code)
                    if (isYouTubeUrl(url)) {
                        addOption("--extractor-args", "youtube:player_client=android,web")
                    }
                    if (cookieFile != null && cookieFile.exists() && cookieFile.length() > 0L) {
                        addOption("--cookies", cookieFile.absolutePath)
                    }
                    addOption("-o", File(stagingDir, "caption_fallback").absolutePath)
                }
                runCatching {
                    YoutubeDL.getInstance().execute(secondRequest, "${processId}_fb", null)
                }
                vttFile = findBestVttFile(stagingDir, fallbackTrack.code)
            }

            if (vttFile == null || !vttFile.exists()) {
                return@withContext Layer1TranscriptResult(
                    cues = emptyList(),
                    availableTracks = availableTracks,
                    activeLanguageCode = null
                )
            }

            val detectedCode = extractLanguageCodeFromVttName(vttFile.name, availableTracks)
            val cues = TranscriptParser.parseVtt(vttFile.readText(Charsets.UTF_8))

            Layer1TranscriptResult(
                cues = cues,
                availableTracks = if (availableTracks.isEmpty() && detectedCode != null) {
                    listOf(SubtitleTrack(detectedCode, displayNameForLanguage(detectedCode), false))
                } else {
                    availableTracks
                },
                activeLanguageCode = detectedCode ?: preferredLanguageCode
            )
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    /**
     * 100% Free, Zero-API-Key Offline Transcription using open-source Vosk (vosk-model-small-en-in-0.4)
     * and bundled FFmpeg converting audio to 16kHz mono 16-bit PCM WAV.
     */
    suspend fun transcribeOfflineWithVosk(
        url: String,
        cookieFile: File?,
        processId: String,
        onStatus: (Float, String) -> Unit
    ): List<TranscriptCue> = withContext(Dispatchers.IO) {
        PrismApplication.instance.awaitEngineReady().getOrThrow()

        // Step 1: Download compact Indian-English/Hinglish model once on demand (~36 MB)
        val modelDir = VoskOfflineTranscriber.ensureModelDownloaded(appContext, onStatus)

        // Step 2: Extract audio directly to 16kHz mono 16-bit PCM WAV using bundled FFmpeg
        val stagingDir = File(appContext.cacheDir, "vosk_audio/$processId").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            onStatus(52f, "Extracting audio...")
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-check-certificates")
                addOption("--socket-timeout", "10")
                addOption("--newline")
                if (isYouTubeUrl(url)) {
                    addOption("--extractor-args", "youtube:player_client=android,web")
                }
                if (cookieFile != null && cookieFile.exists() && cookieFile.length() > 0L) {
                    addOption("--cookies", cookieFile.absolutePath)
                }
                addOption("-f", "bestaudio/best")
                addOption("-x")
                addOption("--audio-format", "wav")
                addOption("--postprocessor-args", "ffmpeg:-ar 16000 -ac 1 -c:a pcm_s16le")
                addOption("-o", File(stagingDir, "speech.%(ext)s").absolutePath)
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, _, _ ->
                if (progress >= 0f) {
                    val mapped = 52f + (progress / 100f) * 11f
                    onStatus(mapped.coerceIn(52f, 63f), "Extracting audio • ${progress.toInt()}%")
                }
            }

            val wavFile = stagingDir.listFiles()
                ?.firstOrNull { it.isFile && it.extension.equals("wav", ignoreCase = true) && it.length() > 64L }
                ?: throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Couldn't prepare audio track for offline transcription."
                )

            // Step 3: Run Vosk offline recognition locally on-device
            VoskOfflineTranscriber.transcribeWavFile(wavFile, modelDir, onStatus)
        } catch (e: YoutubeDL.CanceledException) {
            throw CancellationException("Canceled")
        } catch (e: InterruptedException) {
            throw CancellationException("Interrupted")
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    fun isOfflineModelReady(): Boolean = VoskOfflineTranscriber.isModelDownloaded(appContext)

    fun cancelProcess(processId: String): Boolean {
        val mainStopped = runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
        }.getOrDefault(false)
        runCatching {
            YoutubeDL.getInstance().destroyProcessById("${processId}_fb")
        }
        return mainStopped
    }

    suspend fun updateEngine(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        PrismApplication.instance.awaitEngineReady().getOrElse {
            return@withContext false to "Engine is still initializing. Try again shortly."
        }
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                appContext,
                YoutubeDL.UpdateChannel.STABLE
            )
            val ver = YoutubeDL.getInstance().version(appContext).orEmpty()
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> true to if (ver.isNotBlank()) {
                    "Updated to latest engine ($ver)"
                } else {
                    "Updated to latest engine"
                }
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> true to if (ver.isNotBlank()) {
                    "Engine is up to date ($ver)"
                } else {
                    "Engine is already up to date"
                }
                null -> false to "Couldn't check for engine updates right now."
            }
        } catch (e: Exception) {
            false to "Update check failed. Check your connection and try again."
        }
    }

    suspend fun getEngineVersion(): String? = withContext(Dispatchers.IO) {
        runCatching {
            PrismApplication.instance.awaitEngineReady()
            YoutubeDL.getInstance().version(appContext)
                ?: YoutubeDL.getInstance().versionName(appContext)
        }.getOrNull()
    }

    suspend fun extractThumbnailPalette(thumbnailUrl: String): Pair<Color, Color>? = withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(appContext)
                .data(thumbnailUrl)
                .size(240, 240)
                .allowHardware(false)
                .build()
            val result = imageLoader.execute(request)
            val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                ?: return@runCatching null

            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val primaryInt = palette.getVibrantColor(
                palette.getLightVibrantColor(
                    palette.getDominantColor(0xFF3B4BFF.toInt())
                )
            )
            val secondaryInt = palette.getLightVibrantColor(
                palette.getMutedColor(
                    palette.getDarkVibrantColor(0xFF00D4FF.toInt())
                )
            )

            val primaryAdjusted = ensureReadableAccent(primaryInt)
            val secondaryAdjusted = if (secondaryInt == primaryInt) {
                shiftHue(primaryAdjusted, 34f)
            } else {
                ensureReadableAccent(secondaryInt)
            }

            Color(primaryAdjusted) to Color(secondaryAdjusted)
        }.getOrNull()
    }

    private fun applyNetworkAdaptiveSpeedOptions(request: YoutubeDLRequest) {
        val isUnmetered = isUnmeteredFastNetwork()
        val concurrency = if (isUnmetered) 8 else 4
        request.addOption("-N", concurrency.toString())

        val aria2Binary = File(appContext.applicationInfo.nativeLibraryDir, "libaria2c.so")
        if (aria2Binary.exists()) {
            request.addOption("--downloader", "libaria2c.so")
            request.addOption("--downloader-args", "aria2c:-x $concurrency -s $concurrency -k 1M")
        }
    }

    private fun isUnmeteredFastNetwork(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(false)
    }

    private fun parseSpeedLabel(line: String): String {
        if (line.isBlank()) return ""
        ytdlpSpeedRegex.find(line)?.groupValues?.getOrNull(1)?.let { raw ->
            return normalizeSpeedDisplay(raw)
        }
        aria2SpeedRegex.find(line)?.groupValues?.getOrNull(1)?.let { raw ->
            return normalizeSpeedDisplay("$raw/s")
        }
        return ""
    }

    private fun normalizeSpeedDisplay(raw: String): String {
        return raw
            .replace(" ", "")
            .replace("MiB", " MB")
            .replace("KiB", " KB")
            .replace("GiB", " GB")
            .replace("MB", " MB")
            .replace("KB", " KB")
            .replace("GB", " GB")
            .replace("  ", " ")
            .trim()
    }

    private fun isYouTubeUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("youtube.com/") || lower.contains("youtu.be/")
    }

    private fun ensureReadableAccent(colorInt: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorInt, hsl)
        hsl[1] = hsl[1].coerceAtLeast(0.52f)
        hsl[2] = hsl[2].coerceIn(0.45f, 0.68f)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun shiftHue(colorInt: Int, deltaDegrees: Float): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorInt, hsl)
        hsl[0] = (hsl[0] + deltaDegrees) % 360f
        hsl[1] = hsl[1].coerceAtLeast(0.58f)
        hsl[2] = (hsl[2] + 0.08f).coerceIn(0.48f, 0.72f)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun selectBestThumbnail(info: VideoInfo): Pair<String?, String?> {
        val list = info.thumbnails.orEmpty()
        val bestFromList = list
            .filter { !it.url.isNullOrBlank() }
            .lastOrNull()
        val rawUrl = bestFromList?.url ?: info.thumbnail
        val upgradedUrl = rawUrl?.trim()?.let {
            if (it.startsWith("http://", ignoreCase = true)) {
                "https://" + it.removePrefix("http://").removePrefix("HTTP://")
            } else {
                it
            }
        }
        val resLabel = if (info.width > 0 && info.height > 0) {
            "${info.width} × ${info.height}"
        } else {
            "HD Cover"
        }
        return upgradedUrl to resLabel
    }

    private fun buildVideoQualities(info: VideoInfo): List<VideoQualityOption> {
        val formats = info.formats.orEmpty()
        val bestAudioSize = formats
            .filter { !it.acodec.isNullOrBlank() && it.acodec != "none" && (it.vcodec.isNullOrBlank() || it.vcodec == "none") }
            .map { it.fileSize.takeIf { s -> s > 0L } ?: it.fileSizeApproximate }
            .maxOrNull() ?: 0L

        val videoFormats = formats.filter { fmt ->
            val hasVideo = fmt.vcodec != "none" && (fmt.height > 0 || fmt.ext in listOf("mp4", "webm", "mkv", "mov"))
            hasVideo && fmt.height > 0
        }

        val grouped = videoFormats
            .groupBy { normalizeStandardHeight(it.height) }
            .mapNotNull { (height, candidates) ->
                if (height <= 0) return@mapNotNull null
                val preferred = candidates.sortedWith(
                    compareByDescending<VideoFormat> { it.ext.equals("mp4", ignoreCase = true) }
                        .thenByDescending { it.fileSize > 0L || it.fileSizeApproximate > 0L }
                        .thenByDescending { it.tbr }
                ).firstOrNull() ?: return@mapNotNull null

                val rawVideoBytes = preferred.fileSize.takeIf { it > 0L }
                    ?: preferred.fileSizeApproximate.takeIf { it > 0L }
                    ?: if (preferred.tbr > 0 && info.duration > 0) {
                        (info.duration.toLong() * preferred.tbr.toLong() * 1000L) / 8L
                    } else {
                        0L
                    }

                val isVideoOnly = preferred.acodec.isNullOrBlank() || preferred.acodec == "none"
                val totalBytes = when {
                    rawVideoBytes > 0L && isVideoOnly -> rawVideoBytes + bestAudioSize
                    rawVideoBytes > 0L -> rawVideoBytes
                    else -> 0L
                }

                val label = when (height) {
                    2160 -> "2160p 4K"
                    1440 -> "1440p QHD"
                    1080 -> "1080p HD"
                    720 -> "720p HD"
                    else -> "${height}p"
                }

                VideoQualityOption(
                    height = height,
                    label = label,
                    sizeBytes = totalBytes.takeIf { it > 0L },
                    sizeText = totalBytes.takeIf { it > 0L }?.let { FormatUtils.formatBytes(it) }
                )
            }
            .sortedByDescending { it.height }

        if (grouped.isNotEmpty()) return grouped

        val fallbackHeight = if (info.height > 0) normalizeStandardHeight(info.height) else 1080
        val fallbackSize = info.fileSize.takeIf { it > 0L } ?: info.fileSizeApproximate.takeIf { it > 0L }
        return listOf(
            VideoQualityOption(
                height = fallbackHeight,
                label = if (info.height > 0) "${fallbackHeight}p" else "Best Quality",
                sizeBytes = fallbackSize,
                sizeText = fallbackSize?.let { FormatUtils.formatBytes(it) }
            ),
            VideoQualityOption(height = 720, label = "720p"),
            VideoQualityOption(height = 480, label = "480p")
        ).distinctBy { it.height }
    }

    private fun normalizeStandardHeight(rawHeight: Int): Int {
        return when {
            rawHeight in 2000..2300 -> 2160
            rawHeight in 1350..1550 -> 1440
            rawHeight in 1000..1150 -> 1080
            rawHeight in 680..780 -> 720
            rawHeight in 450..520 -> 480
            rawHeight in 340..390 -> 360
            rawHeight in 220..270 -> 240
            else -> rawHeight
        }
    }

    private fun buildAudioBitrates(durationSeconds: Int): List<AudioBitrateOption> {
        val rates = listOf(320, 192, 128)
        return rates.map { kbps ->
            val estimatedBytes = if (durationSeconds > 0) {
                (durationSeconds.toLong() * kbps.toLong() * 1000L) / 8L
            } else {
                0L
            }
            AudioBitrateOption(
                kbps = kbps,
                qualityArg = "${kbps}K",
                label = "$kbps kbps",
                sizeText = estimatedBytes.takeIf { it > 0L }?.let { FormatUtils.formatBytes(it) }
            )
        }
    }

    private fun findDownloadedMediaFile(dir: File): File? {
        return dir.listFiles()
            ?.filter { file ->
                file.isFile &&
                    !file.name.endsWith(".part") &&
                    !file.name.endsWith(".ytdl") &&
                    !file.name.endsWith(".aria2") &&
                    !file.name.endsWith(".info.json") &&
                    !file.name.endsWith(".jpg") &&
                    !file.name.endsWith(".webp") &&
                    !file.name.endsWith(".png")
            }
            ?.maxByOrNull { it.length() }
    }

    private fun parseSubtitleTracksFromInfoJson(infoJsonFile: File): List<SubtitleTrack> {
        return runCatching {
            val json = JSONObject(infoJsonFile.readText(Charsets.UTF_8))
            val tracks = LinkedHashMap<String, SubtitleTrack>()

            val manualObj = json.optJSONObject("subtitles")
            if (manualObj != null) {
                val keys = manualObj.keys()
                while (keys.hasNext()) {
                    val code = keys.next()
                    if (code.equals("live_chat", ignoreCase = true)) continue
                    val arr = manualObj.optJSONArray(code)
                    val nameFromJson = extractTrackName(arr)
                    val label = nameFromJson ?: displayNameForLanguage(code)
                    tracks[code] = SubtitleTrack(code = code, label = label, isAuto = false)
                }
            }

            val autoObj = json.optJSONObject("automatic_captions")
            if (autoObj != null) {
                val preferredAutoCodes = linkedSetOf<String>()
                val videoLang = json.optString("language").trim()
                if (videoLang.isNotEmpty()) preferredAutoCodes.add(videoLang)

                val allAutoKeys = mutableListOf<String>()
                val keys = autoObj.keys()
                while (keys.hasNext()) {
                    allAutoKeys.add(keys.next())
                }

                allAutoKeys.filter { it.endsWith("-orig", ignoreCase = true) }.forEach { preferredAutoCodes.add(it) }
                val commonWorldLangs = listOf(
                    "en", "hi", "es", "fr", "de", "pt", "ar", "ja", "ko", "ru", "it", "id", "tr", "ur", "bn", "ta", "te", "mr", "zh-Hans", "zh"
                )
                commonWorldLangs.filter { it in allAutoKeys }.forEach { preferredAutoCodes.add(it) }
                if (preferredAutoCodes.isEmpty()) {
                    allAutoKeys.take(12).forEach { preferredAutoCodes.add(it) }
                }

                for (code in preferredAutoCodes) {
                    if (code.equals("live_chat", ignoreCase = true)) continue
                    val cleanBase = code.removeSuffix("-orig")
                    if (tracks.containsKey(code) || tracks.containsKey(cleanBase)) continue
                    val arr = autoObj.optJSONArray(code) ?: continue
                    val rawName = extractTrackName(arr) ?: displayNameForLanguage(cleanBase)
                    val cleanName = rawName.replace("(auto-generated)", "", ignoreCase = true).trim()
                    tracks[code] = SubtitleTrack(
                        code = code,
                        label = "$cleanName (Auto)",
                        isAuto = true
                    )
                }
            }

            tracks.values.toList()
        }.getOrDefault(emptyList())
    }

    private fun extractTrackName(arr: JSONArray?): String? {
        if (arr == null) return null
        for (i in 0 until arr.length()) {
            val name = arr.optJSONObject(i)?.optString("name")?.trim()
            if (!name.isNullOrEmpty()) return name
        }
        return null
    }

    private fun findBestVttFile(dir: File, preferredCode: String?): File? {
        val vtts = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".vtt", ignoreCase = true) && it.length() > 0L }
            .orEmpty()
        if (vtts.isEmpty()) return null
        if (preferredCode != null) {
            vtts.firstOrNull { it.name.contains(".$preferredCode.", ignoreCase = true) }?.let { return it }
        }
        vtts.firstOrNull { it.name.contains("-orig.vtt", ignoreCase = true) }?.let { return it }
        vtts.firstOrNull { it.name.contains(".en.", ignoreCase = true) }?.let { return it }
        return vtts.maxByOrNull { it.length() }
    }

    private fun extractLanguageCodeFromVttName(fileName: String, tracks: List<SubtitleTrack>): String? {
        val parts = fileName.removeSuffix(".vtt").split('.')
        val rawCode = if (parts.size >= 2) parts.last() else null
        if (rawCode != null) {
            tracks.firstOrNull { it.code.equals(rawCode, ignoreCase = true) }?.let { return it.code }
        }
        return rawCode
    }

    private fun displayNameForLanguage(code: String): String {
        val clean = code.removeSuffix("-orig").substringBefore('-')
        val locale = Locale.forLanguageTag(clean)
        val display = locale.getDisplayLanguage(Locale.ENGLISH)
        return if (display.isNullOrBlank() || display.equals(clean, ignoreCase = true)) {
            code.uppercase(Locale.US)
        } else {
            display.replaceFirstChar { it.titlecase(Locale.US) }
        }
    }

    private fun classifyError(url: String, error: Throwable): PrismMediaException {
        val raw = (error.message ?: error.cause?.message ?: "").lowercase(Locale.US)
        val isStoryUrl = url.contains("/stories/", ignoreCase = true)

        return when {
            raw.contains("drm") || raw.contains("widevine") || (raw.contains("encrypted") && raw.contains("protected")) -> {
                PrismMediaException(
                    MediaErrorType.DRM_PROTECTED,
                    "This video uses DRM protection and cannot be downloaded.",
                    error
                )
            }
            isStoryUrl ||
                raw.contains("login required") ||
                raw.contains("sign in") ||
                raw.contains("cookies") ||
                raw.contains("private video") ||
                raw.contains("registered users") ||
                raw.contains("members-only") ||
                raw.contains("rate-limit reached") ||
                raw.contains("not available, rate-limit") ||
                raw.contains("http error 401") ||
                (raw.contains("http error 403") && (url.contains("instagram.com", true) || url.contains("facebook.com", true) || url.contains("x.com", true))) -> {
                PrismMediaException(
                    MediaErrorType.AUTH_REQUIRED,
                    "This link needs an active session. Connect below to access it.",
                    error
                )
            }
            raw.contains("unsupported url") || raw.contains("is not a valid url") || raw.contains("incomplete youtube id") -> {
                PrismMediaException(
                    MediaErrorType.INVALID_URL,
                    "Couldn't find downloadable media at this link.",
                    error
                )
            }
            error is YoutubeDLException -> {
                PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Couldn't reach this media right now. Check the link or update the engine in More.",
                    error
                )
            }
            else -> {
                PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Something went wrong while reading this link. Please try again.",
                    error
                )
            }
        }
    }
}
