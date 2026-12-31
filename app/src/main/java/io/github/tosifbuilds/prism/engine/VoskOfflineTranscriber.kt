package io.github.tosifbuilds.prism.engine

import android.content.Context
import io.github.tosifbuilds.prism.model.MediaErrorType
import io.github.tosifbuilds.prism.model.PrismMediaException
import io.github.tosifbuilds.prism.model.TranscriptCue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

object VoskOfflineTranscriber {

    private const val MODEL_FOLDER_NAME = "vosk-model"
    private const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
    private const val SAMPLE_RATE = 16000f

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getModelRoot(context: Context): File {
        return File(context.applicationContext.filesDir, MODEL_FOLDER_NAME)
    }

    fun resolveReadyModelDir(context: Context): File? {
        val root = getModelRoot(context)
        if (!root.exists() || !root.isDirectory) return null
        if (isValidVoskModelDir(root)) return root
        return root.listFiles()?.firstOrNull { it.isDirectory && isValidVoskModelDir(it) }
    }

    fun isModelDownloaded(context: Context): Boolean {
        return resolveReadyModelDir(context) != null
    }

    suspend fun ensureModelDownloaded(
        context: Context,
        onStatus: (progressPercent: Float, statusText: String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        resolveReadyModelDir(context)?.let { return@withContext it }

        val appContext = context.applicationContext
        val modelRoot = getModelRoot(appContext)
        val tempZip = File(appContext.cacheDir, "vosk_small_en_in.zip")

        try {
            onStatus(2f, "Downloading offline speech pack...")

            val request = Request.Builder()
                .url(MODEL_URL)
                .build()

            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw PrismMediaException(
                        MediaErrorType.GENERAL,
                        "Couldn't download offline speech pack (HTTP ${response.code})."
                    )
                }

                val body = response.body ?: throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Offline speech pack download was empty."
                )
                val totalBytes = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempZip).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var lastReported = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            if (downloaded - lastReported >= 256 * 1024 || downloaded == totalBytes) {
                                lastReported = downloaded
                                val pct = if (totalBytes > 0L) {
                                    (downloaded.toFloat() / totalBytes.toFloat()) * 42f
                                } else {
                                    20f
                                }
                                val mbDone = downloaded / (1024f * 1024f)
                                val label = if (totalBytes > 0L) {
                                    val mbTotal = totalBytes / (1024f * 1024f)
                                    String.format("Downloading speech pack • %.1f / %.0f MB", mbDone, mbTotal)
                                } else {
                                    String.format("Downloading speech pack • %.1f MB", mbDone)
                                }
                                onStatus(pct.coerceIn(2f, 44f), label)
                            }
                        }
                    }
                }
            }

            currentCoroutineContext().ensureActive()
            onStatus(46f, "Unpacking offline speech pack...")

            modelRoot.deleteRecursively()
            modelRoot.mkdirs()

            val canonicalRoot = modelRoot.canonicalPath + File.separator
            ZipInputStream(BufferedInputStream(FileInputStream(tempZip))).use { zis ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = zis.nextEntry ?: break
                    val outFile = File(modelRoot, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                        throw SecurityException("Invalid zip entry path")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val count = zis.read(buffer)
                                if (count <= 0) break
                                fos.write(buffer, 0, count)
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }

            val readyDir = resolveReadyModelDir(appContext)
                ?: throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Offline speech pack could not be verified. Please try again."
                )

            onStatus(50f, "Speech pack ready")
            readyDir
        } catch (e: CancellationException) {
            modelRoot.deleteRecursively()
            throw e
        } catch (e: Exception) {
            modelRoot.deleteRecursively()
            if (e is PrismMediaException) throw e
            throw PrismMediaException(
                MediaErrorType.GENERAL,
                "Couldn't set up offline speech pack. Check your connection and try again.",
                e
            )
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    suspend fun transcribeWavFile(
        wavFile: File,
        modelDir: File,
        onStatus: (progressPercent: Float, statusText: String) -> Unit
    ): List<TranscriptCue> = withContext(Dispatchers.IO) {
        if (!wavFile.exists() || wavFile.length() < 64L) {
            throw PrismMediaException(
                MediaErrorType.GENERAL,
                "Audio file was empty or couldn't be converted."
            )
        }

        val (dataOffset, dataLength) = findWavDataChunk(wavFile)
        val totalPcmBytes = dataLength.coerceAtLeast(1L)

        onStatus(64f, "Transcribing offline...")

        val cues = mutableListOf<TranscriptCue>()
        var bytesReadTotal = 0L
        var lastSegmentEndMs = 0L

        Model(modelDir.absolutePath).use { model ->
            Recognizer(model, SAMPLE_RATE).use { recognizer ->
                recognizer.setWords(true)

                BufferedInputStream(FileInputStream(wavFile), 32 * 1024).use { input ->
                    skipFully(input, dataOffset)
                    val buffer = ByteArray(4096)
                    var remaining = totalPcmBytes
                    var lastReportedPct = 64f

                    while (remaining > 0L) {
                        currentCoroutineContext().ensureActive()
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read <= 0) break

                        remaining -= read
                        bytesReadTotal += read

                        if (recognizer.acceptWaveForm(buffer, read)) {
                            val resultJson = recognizer.result
                            val parsed = parseResultChunk(resultJson, lastSegmentEndMs)
                            if (parsed.isNotEmpty()) {
                                cues.addAll(parsed)
                                lastSegmentEndMs = parsed.last().endMs
                            }
                        }

                        val pct = 64f + (bytesReadTotal.toFloat() / totalPcmBytes.toFloat()) * 34f
                        if (pct - lastReportedPct >= 2f) {
                            lastReportedPct = pct
                            onStatus(pct.coerceIn(64f, 98f), "Transcribing offline • ${pct.toInt()}%")
                        }
                    }
                }

                currentCoroutineContext().ensureActive()
                val finalParsed = parseResultChunk(recognizer.finalResult, lastSegmentEndMs)
                if (finalParsed.isNotEmpty()) {
                    cues.addAll(finalParsed)
                }
            }
        }

        onStatus(100f, "Transcript ready")
        cues
    }

    private fun parseResultChunk(rawJson: String?, fallbackStartMs: Long): List<TranscriptCue> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val json = JSONObject(rawJson)
            val text = json.optString("text").trim()
            if (text.isEmpty()) return@runCatching emptyList()

            val words = json.optJSONArray("result")
            if (words == null || words.length() == 0) {
                val startMs = fallbackStartMs
                val endMs = startMs + 3000L
                return@runCatching listOf(
                    TranscriptCue(
                        startMs = startMs,
                        endMs = endMs,
                        timestampLabel = TranscriptParser.formatShortTimestamp(startMs),
                        text = text
                    )
                )
            }

            // Group recognized words into comfortable readable caption lines (~10 words or natural pause)
            val chunked = mutableListOf<TranscriptCue>()
            val currentWords = mutableListOf<String>()
            var lineStartMs = -1L
            var lineEndMs = fallbackStartMs
            var prevWordEndSec = -1.0

            for (i in 0 until words.length()) {
                val w = words.optJSONObject(i) ?: continue
                val wordStr = w.optString("word").trim()
                if (wordStr.isEmpty()) continue
                val startSec = w.optDouble("start", lineEndMs / 1000.0)
                val endSec = w.optDouble("end", startSec + 0.35)

                val pauseGap = if (prevWordEndSec >= 0.0) startSec - prevWordEndSec else 0.0
                if (currentWords.isNotEmpty() && (pauseGap >= 0.85 || currentWords.size >= 11)) {
                    val sMs = lineStartMs.coerceAtLeast(0L)
                    val eMs = lineEndMs.coerceAtLeast(sMs + 400L)
                    chunked.add(
                        TranscriptCue(
                            startMs = sMs,
                            endMs = eMs,
                            timestampLabel = TranscriptParser.formatShortTimestamp(sMs),
                            text = currentWords.joinToString(" ")
                        )
                    )
                    currentWords.clear()
                    lineStartMs = -1L
                }

                if (lineStartMs < 0L) {
                    lineStartMs = (startSec * 1000.0).toLong()
                }
                lineEndMs = (endSec * 1000.0).toLong()
                currentWords.add(wordStr)
                prevWordEndSec = endSec
            }

            if (currentWords.isNotEmpty()) {
                val sMs = lineStartMs.coerceAtLeast(fallbackStartMs)
                val eMs = lineEndMs.coerceAtLeast(sMs + 400L)
                chunked.add(
                    TranscriptCue(
                        startMs = sMs,
                        endMs = eMs,
                        timestampLabel = TranscriptParser.formatShortTimestamp(sMs),
                        text = currentWords.joinToString(" ")
                    )
                )
            }
            chunked
        }.getOrDefault(emptyList())
    }

    /**
     * Scans the RIFF/WAVE header for the "data" subchunk so variable-length metadata chunks
     * written by FFmpeg (LIST/INFO) never corrupt Vosk PCM decoding.
     */
    private fun findWavDataChunk(wavFile: File): Pair<Long, Long> {
        FileInputStream(wavFile).use { fis ->
            val header = ByteArray(12)
            if (fis.read(header) < 12) return 44L to (wavFile.length() - 44L).coerceAtLeast(0L)
            val riff = String(header, 0, 4, Charsets.US_ASCII)
            val wave = String(header, 8, 4, Charsets.US_ASCII)
            if (riff != "RIFF" || wave != "WAVE") {
                return 0L to wavFile.length()
            }

            var offset = 12L
            val chunkHeader = ByteArray(8)
            while (offset < wavFile.length()) {
                val read = fis.read(chunkHeader)
                if (read < 8) break
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(chunkHeader, 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .int
                    .toLong() and 0xFFFFFFFFL
                offset += 8L

                if (id == "data") {
                    val safeLen = if (size in 1L..wavFile.length()) size else (wavFile.length() - offset)
                    return offset to safeLen.coerceAtLeast(0L)
                }
                val skipCount = if (size % 2L == 1L) size + 1L else size
                skipFully(fis, skipCount)
                offset += skipCount
            }
        }
        return 44L to (wavFile.length() - 44L).coerceAtLeast(0L)
    }

    private fun skipFully(stream: java.io.InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (stream.read() == -1) break
                remaining--
            }
        }
    }

    private fun isValidVoskModelDir(dir: File): Boolean {
        return File(dir, "conf").isDirectory && File(dir, "am").isDirectory
    }
}
