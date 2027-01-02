package io.github.tosifbuilds.prism.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.system.Os
import io.github.tosifbuilds.prism.PrismApplication
import io.github.tosifbuilds.prism.data.MediaStorageHelper
import io.github.tosifbuilds.prism.data.PublishedMediaFile
import io.github.tosifbuilds.prism.model.AudioBitrateOption
import io.github.tosifbuilds.prism.model.FormatUtils
import io.github.tosifbuilds.prism.model.MediaErrorType
import io.github.tosifbuilds.prism.model.MediaMetadata
import io.github.tosifbuilds.prism.model.PrismMediaException
import io.github.tosifbuilds.prism.model.TranscriptCue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Zero-copy local media inspector, MP3 converter, and multilingual Whisper transcriber.
 * Never copies multi-GB source videos into app cache: resolves a readable direct path when
 * exposed, otherwise serves byte-range reads directly from ContentResolver over loopback HTTP.
 */
object LocalMediaTranscriber {

    private val activeProcesses = ConcurrentHashMap<String, Process>()

    fun resolveDisplayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
        if (!queried.isNullOrBlank()) return queried
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Local Media"
    }

    private fun resolveFileSize(context: Context, uri: Uri): Long {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                    } else -1L
                }
        }.getOrNull() ?: -1L
        if (queried > 0L) return queried
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        }.getOrDefault(-1L)
    }

    fun cancelJob(jobId: String) {
        activeProcesses.remove(jobId)?.let { proc ->
            runCatching { proc.destroy() }
        }
    }

    suspend fun inspectLocalMedia(context: Context, uri: Uri): MediaMetadata = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val displayName = resolveDisplayName(appContext, uri)
        val sizeBytes = resolveFileSize(appContext, uri)

        var durationMs = 0L
        var width = 0
        var height = 0
        var thumbnailUrl: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            val opened = runCatching {
                appContext.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    retriever.setDataSource(pfd.fileDescriptor)
                    true
                } ?: false
            }.getOrDefault(false)

            if (!opened) {
                runCatching { retriever.setDataSource(appContext, uri) }
            }

            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0

            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            if (hasVideo) {
                val frame = runCatching {
                    val seekUs = if (durationMs > 2500L) 1_000_000L else 0L
                    retriever.getFrameAtTime(seekUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()

                if (frame != null) {
                    val thumbDir = File(appContext.cacheDir, "local_thumbs").apply { mkdirs() }
                    val thumbFile = File(thumbDir, "thumb_${uri.toString().hashCode().toUInt()}.jpg")
                    val scaled = scaleBitmapForThumb(frame, maxDim = 480)
                    FileOutputStream(thumbFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    if (scaled !== frame) scaled.recycle()
                    frame.recycle()
                    thumbnailUrl = thumbFile.toURI().toString()
                }
            }
        } catch (_: Throwable) {
            // Gracefully return basic file metadata if retriever cannot parse exotic containers
        } finally {
            runCatching { retriever.release() }
        }

        val durationSeconds = (durationMs / 1000L).toInt().coerceAtLeast(0)
        val audioBitrates = listOf(320, 192, 128).map { kbps ->
            val est = if (durationSeconds > 0) (durationSeconds.toLong() * kbps.toLong() * 1000L) / 8L else 0L
            AudioBitrateOption(
                kbps = kbps,
                qualityArg = "${kbps}K",
                label = "$kbps kbps",
                sizeText = est.takeIf { it > 0L }?.let { FormatUtils.formatBytes(it) }
            )
        }

        val titleStem = displayName.substringBeforeLast('.').ifBlank { displayName }
        MediaMetadata(
            url = uri.toString(),
            title = titleStem,
            uploader = FormatUtils.formatBytes(sizeBytes).ifBlank { "On-device media" },
            durationSeconds = durationSeconds,
            durationText = FormatUtils.formatDuration(durationSeconds),
            viewCountText = null,
            thumbnailUrl = thumbnailUrl,
            thumbnailResolutionText = if (width > 0 && height > 0) "$width × $height" else null,
            extractorKey = "local",
            platformName = "Local File",
            videoQualities = emptyList(),
            audioBitrates = audioBitrates,
            isPreviewOnly = false,
            mediaWidth = width,
            mediaHeight = height
        )
    }

    suspend fun convertLocalUriToMp3(
        context: Context,
        uri: Uri,
        bitrateKbps: Int,
        titleHint: String,
        customTreeUri: String?,
        customFolderLabel: String?,
        jobId: String,
        durationSeconds: Int,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val stagingDir = File(appContext.externalCacheDir ?: appContext.cacheDir, "local_mp3/$jobId").apply {
            deleteRecursively()
            mkdirs()
        }
        val outMp3 = File(stagingDir, "converted.mp3")

        var rangeServer: LocalUriRangeServer? = null
        try {
            PrismApplication.instance.awaitEngineReady().getOrElse { err ->
                throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Media engine is still starting up. Try again shortly.",
                    err
                )
            }

            onProgress(DownloadProgressSnapshot(percent = 2f, etaSeconds = -1L, speedLabel = ""))
            val inputArg = resolveZeroCopyInput(appContext, uri)?.also {
                // Direct readable path found
            } ?: LocalUriRangeServer(appContext, uri).also {
                rangeServer = it
                it.start()
            }.mediaUrl

            val args = listOf(
                "-y",
                "-i", inputArg,
                "-vn",
                "-c:a", "libmp3lame",
                "-b:a", "${bitrateKbps}k",
                "-progress", "pipe:1",
                "-nostats",
                outMp3.absolutePath
            )

            runFfmpeg(
                context = appContext,
                jobId = jobId,
                args = args,
                durationSeconds = durationSeconds,
                onPercent = { pct ->
                    onProgress(
                        DownloadProgressSnapshot(
                            percent = pct.coerceIn(2f, 99f),
                            etaSeconds = -1L,
                            speedLabel = ""
                        )
                    )
                }
            )

            if (!outMp3.exists() || outMp3.length() < 128L) {
                throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "No audio track found to convert."
                )
            }

            val cleanBase = FormatUtils.sanitizeFileName(titleHint)
            MediaStorageHelper.publishFileToDownloads(
                context = appContext,
                sourceFile = outMp3,
                desiredFileName = "$cleanBase.mp3",
                mimeType = "audio/mpeg",
                customTreeUri = customTreeUri,
                customFolderLabel = customFolderLabel
            )
        } finally {
            cancelJob(jobId)
            rangeServer?.close()
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    suspend fun transcribeLocalUri(
        context: Context,
        uri: Uri,
        jobId: String,
        durationSeconds: Int,
        onStatus: (progressPercent: Float, statusText: String) -> Unit,
        onPartialCues: (cues: List<TranscriptCue>, detectedLanguageLabel: String?) -> Unit
    ): Triple<String, List<TranscriptCue>, String?> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val displayName = resolveDisplayName(appContext, uri)
        val stagingDir = File(appContext.cacheDir, "local_transcript/$jobId").apply {
            deleteRecursively()
            mkdirs()
        }
        val outputWavFile = File(stagingDir, "extracted_16k.wav")
        var rangeServer: LocalUriRangeServer? = null

        try {
            PrismApplication.instance.awaitEngineReady().getOrElse { err ->
                throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Media engine is still starting up. Try again shortly.",
                    err
                )
            }

            // 1. Download Whisper multilingual base model once on-demand (~153 MB) if missing
            val modelDir = WhisperOfflineTranscriber.ensureModelDownloaded(appContext) { pct, text ->
                val mapped = (pct * 0.35f).coerceIn(2f, 35f)
                onStatus(mapped, text)
            }

            // 2. Zero-copy audio extraction straight to 16kHz mono PCM WAV (never copies huge source video)
            currentCoroutineContext().ensureActive()
            onStatus(36f, "Extracting audio...")
            val inputArg = resolveZeroCopyInput(appContext, uri) ?: LocalUriRangeServer(appContext, uri).also {
                rangeServer = it
                it.start()
            }.mediaUrl

            val ffmpegArgs = listOf(
                "-y",
                "-i", inputArg,
                "-vn",
                "-ac", "1",
                "-ar", "16000",
                "-c:a", "pcm_s16le",
                "-f", "wav",
                "-progress", "pipe:1",
                "-nostats",
                outputWavFile.absolutePath
            )
            runFfmpeg(
                context = appContext,
                jobId = jobId,
                args = ffmpegArgs,
                durationSeconds = durationSeconds,
                onPercent = { pct ->
                    val mapped = 36f + (pct / 100f) * 14f
                    onStatus(mapped.coerceIn(36f, 50f), "Extracting audio • ${pct.toInt()}%")
                }
            )

            // Release source file reader before heavy Whisper decoding starts
            rangeServer?.close()
            rangeServer = null

            if (!outputWavFile.exists() || outputWavFile.length() < 64L) {
                throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "No audio track found in this file."
                )
            }

            // 3. Stream 30-second chunks through Whisper base (99+ languages auto-detected)
            currentCoroutineContext().ensureActive()
            val (cues, langLabel) = WhisperOfflineTranscriber.transcribeWavStreaming(
                wavFile = outputWavFile,
                modelDir = modelDir,
                onProgress = onStatus,
                onChunkCues = onPartialCues
            )

            Triple(displayName, cues, langLabel)
        } catch (e: CancellationException) {
            cancelJob(jobId)
            throw e
        } finally {
            cancelJob(jobId)
            rangeServer?.close()
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    /**
     * Checks whether /proc/self/fd resolves to a real readable file path so FFmpeg can seek
     * natively without copying. Returns null for opaque SAF/provider pipes (handled via LocalUriRangeServer).
     */
    private fun resolveZeroCopyInput(context: Context, uri: Uri): String? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = uri.path?.let { File(it) }
            if (f != null && f.isFile && f.canRead()) return f.absolutePath
        }
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val target = Os.readlink("/proc/self/fd/${pfd.fd}")
                val file = File(target)
                if (target.startsWith("/") &&
                    !target.contains(" (deleted)") &&
                    file.isFile &&
                    file.canRead()
                ) {
                    target
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun runFfmpeg(
        context: Context,
        jobId: String,
        args: List<String>,
        durationSeconds: Int,
        onPercent: (Float) -> Unit
    ) {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val ffmpegBin = File(nativeDir, "libffmpeg.so")
        if (!ffmpegBin.exists()) {
            throw PrismMediaException(
                MediaErrorType.GENERAL,
                "Audio extractor is unavailable on this build."
            )
        }

        val baseDir = File(context.noBackupFilesDir, "youtubedl-android")
        val packagesDir = File(baseDir, "packages")
        val ffmpegLibDir = File(packagesDir, "ffmpeg/usr/lib")
        val pythonLibDir = File(packagesDir, "python/usr/lib")

        val cmd = ArrayList<String>(args.size + 1)
        cmd.add(ffmpegBin.absolutePath)
        cmd.addAll(args)

        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        val env = pb.environment()
        val existingLd = env["LD_LIBRARY_PATH"].orEmpty()
        env["LD_LIBRARY_PATH"] = listOf(
            ffmpegLibDir.absolutePath,
            pythonLibDir.absolutePath,
            nativeDir.absolutePath,
            existingLd
        ).filter { it.isNotBlank() }.joinToString(":")

        val process = pb.start()
        activeProcesses[jobId] = process

        val durationUs = durationSeconds.toLong() * 1_000_000L
        val exitCode = try {
            process.inputStream.bufferedReader().use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (Thread.currentThread().isInterrupted) {
                        process.destroy()
                        throw CancellationException("Canceled")
                    }
                    if (durationUs > 0L && line.startsWith("out_time_us=")) {
                        val us = line.substringAfter("out_time_us=").trim().toLongOrNull() ?: 0L
                        if (us > 0L) {
                            val pct = ((us.toDouble() / durationUs.toDouble()) * 100.0).toFloat()
                            onPercent(pct.coerceIn(0f, 99f))
                        }
                    } else if (durationUs > 0L && line.startsWith("out_time_ms=")) {
                        val us = line.substringAfter("out_time_ms=").trim().toLongOrNull() ?: 0L
                        if (us > 0L) {
                            val pct = ((us.toDouble() / durationUs.toDouble()) * 100.0).toFloat()
                            onPercent(pct.coerceIn(0f, 99f))
                        }
                    }
                }
            }
            process.waitFor()
        } catch (e: InterruptedException) {
            process.destroy()
            throw CancellationException("Canceled")
        } finally {
            activeProcesses.remove(jobId, process)
        }

        if (exitCode != 0) {
            throw PrismMediaException(
                MediaErrorType.GENERAL,
                "Couldn't extract audio from the selected file."
            )
        }
    }

    private fun scaleBitmapForThumb(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    /**
     * Minimal loopback-only HTTP/1.1 byte-range bridge exposing a ContentResolver URI
     * to bundled libffmpeg.so with zero bytes copied to disk and full seeking support for huge MP4s.
     */
    private class LocalUriRangeServer(
        private val context: Context,
        private val uri: Uri
    ) : Closeable {
        private val tokenPath = "/media/${UUID.randomUUID()}"
        private val running = AtomicBoolean(false)
        private var serverSocket: ServerSocket? = null
        private var acceptThread: Thread? = null

        var mediaUrl: String = ""
            private set

        fun start() {
            val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
            serverSocket = socket
            mediaUrl = "http://127.0.0.1:${socket.localPort}$tokenPath"
            running.set(true)

            acceptThread = Thread({
                while (running.get()) {
                    val client = try {
                        socket.accept()
                    } catch (_: Throwable) {
                        break
                    }
                    Thread({ handleClient(client) }, "PrismRangeClient").apply {
                        isDaemon = true
                        start()
                    }
                }
            }, "PrismRangeAccept").apply {
                isDaemon = true
                start()
            }
        }

        private fun handleClient(client: Socket) {
            client.use { sock ->
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.US_ASCII))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2 || parts[1] != tokenPath) {
                    val out = BufferedOutputStream(sock.getOutputStream())
                    out.write("HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n".toByteArray())
                    out.flush()
                    return
                }
                val isHead = parts[0].equals("HEAD", ignoreCase = true)

                var rangeHeader: String? = null
                while (true) {
                    val headerLine = reader.readLine() ?: break
                    if (headerLine.isEmpty()) break
                    if (headerLine.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = headerLine.substringAfter(':').trim()
                    }
                }

                val out = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)
                val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
                if (pfd != null) {
                    pfd.use { descriptor ->
                        val totalSize = descriptor.statSize
                        if (totalSize > 0L) {
                            val (start, end, isPartial) = parseRange(rangeHeader, totalSize)
                            val length = (end - start + 1L).coerceAtLeast(0L)
                            val status = if (isPartial) "206 Partial Content" else "200 OK"
                            val headers = buildString {
                                append("HTTP/1.1 $status\r\n")
                                append("Accept-Ranges: bytes\r\n")
                                append("Content-Type: application/octet-stream\r\n")
                                append("Content-Length: $length\r\n")
                                if (isPartial) {
                                    append("Content-Range: bytes $start-$end/$totalSize\r\n")
                                }
                                append("Connection: close\r\n\r\n")
                            }
                            out.write(headers.toByteArray(Charsets.US_ASCII))
                            if (!isHead && length > 0L) {
                                FileInputStream(descriptor.fileDescriptor).use { fis ->
                                    if (start > 0L) fis.channel.position(start)
                                    val buffer = ByteArray(64 * 1024)
                                    var remaining = length
                                    while (remaining > 0L && running.get()) {
                                        val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                                        val read = fis.read(buffer, 0, toRead)
                                        if (read <= 0) break
                                        out.write(buffer, 0, read)
                                        remaining -= read
                                    }
                                }
                            }
                            out.flush()
                            return
                        }
                    }
                }

                // Fallback non-seekable stream (unknown size provider)
                val headers = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nConnection: close\r\n\r\n"
                out.write(headers.toByteArray(Charsets.US_ASCII))
                if (!isHead) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (running.get()) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
                out.flush()
            }
        }

        private fun parseRange(header: String?, totalSize: Long): Triple<Long, Long, Boolean> {
            if (header.isNullOrBlank() || !header.startsWith("bytes=", ignoreCase = true)) {
                return Triple(0L, totalSize - 1L, false)
            }
            val spec = header.substringAfter('=').substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash < 0) return Triple(0L, totalSize - 1L, false)
            val startStr = spec.substring(0, dash).trim()
            val endStr = spec.substring(dash + 1).trim()
            return if (startStr.isEmpty()) {
                val suffix = endStr.toLongOrNull() ?: return Triple(0L, totalSize - 1L, false)
                val start = (totalSize - suffix).coerceAtLeast(0L)
                Triple(start, totalSize - 1L, true)
            } else {
                val start = startStr.toLongOrNull()?.coerceIn(0L, totalSize - 1L) ?: 0L
                val end = endStr.toLongOrNull()?.coerceIn(start, totalSize - 1L) ?: (totalSize - 1L)
                Triple(start, end, true)
            }
        }

        override fun close() {
            running.set(false)
            runCatching { serverSocket?.close() }
            serverSocket = null
            acceptThread = null
        }
    }
}
