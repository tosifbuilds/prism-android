package io.github.tosifbuilds.prism.engine

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import io.github.tosifbuilds.prism.model.FormatUtils
import io.github.tosifbuilds.prism.model.MediaErrorType
import io.github.tosifbuilds.prism.model.PrismMediaException
import io.github.tosifbuilds.prism.model.TranscriptCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * 100% Free, Zero-API-Key, Open-Source (Apache-2.0) Multilingual On-Device Speech Engine
 * powered by Sherpa-ONNX + Whisper `base` int8 (~153 MB, 99+ languages auto-detected).
 * Model weights are NEVER bundled inside the APK — downloaded once on-demand into filesDir.
 */
object WhisperOfflineTranscriber {

    private const val MODEL_DIR_NAME = "whisper-model"
    private const val BASE_URL = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main/"
    private const val SAMPLE_RATE = 16_000
    private const val BYTES_PER_SAMPLE = 2 // 16-bit signed mono PCM
    private const val CHUNK_SECONDS = 30
    private const val CHUNK_SAMPLES = SAMPLE_RATE * CHUNK_SECONDS
    private const val SILENCE_LOOKBACK_SAMPLES = SAMPLE_RATE * 2 // search last 2s for a quiet split

    private data class ModelArtifact(
        val fileName: String,
        val minValidBytes: Long,
        val approxBytes: Long
    )

    private val requiredArtifacts = listOf(
        ModelArtifact(
            fileName = "base-encoder.int8.onnx",
            minValidBytes = 28_000_000L,
            approxBytes = 29_120_534L
        ),
        ModelArtifact(
            fileName = "base-decoder.int8.onnx",
            minValidBytes = 125_000_000L,
            approxBytes = 130_672_026L
        ),
        ModelArtifact(
            fileName = "base-tokens.txt",
            minValidBytes = 750_000L,
            approxBytes = 816_730L
        )
    )

    private val totalApproxBytes = requiredArtifacts.sumOf { it.approxBytes }

    private val downloadMutex = Mutex()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val nonSpeechArtifactsRegex = Regex(
        """^\s*(\[(?:blank_audio|music|applause|laughter|silence|noise|inaudible)]|\((?:music|applause|laughter|silence|noise|inaudible)\)|♪+|\.+)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val sentenceSplitRegex = Regex("""(?<=[.!?।؟。！？])\s+""")

    fun getModelDir(context: Context): File = File(context.applicationContext.filesDir, MODEL_DIR_NAME)

    fun isModelDownloaded(context: Context): Boolean {
        val dir = getModelDir(context)
        if (!dir.exists() || !dir.isDirectory) return false
        return requiredArtifacts.all { artifact ->
            val f = File(dir, artifact.fileName)
            f.exists() && f.isFile && f.length() >= artifact.minValidBytes
        }
    }

    suspend fun ensureModelDownloaded(
        context: Context,
        onProgress: (percent: Float, statusText: String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            val modelDir = getModelDir(context)
            if (isModelDownloaded(context)) return@withLock modelDir

            modelDir.mkdirs()

            var completedBytes = 0L
            for (artifact in requiredArtifacts) {
                val target = File(modelDir, artifact.fileName)
                if (target.exists() && target.length() >= artifact.minValidBytes) {
                    completedBytes += target.length()
                    continue
                }

                val partFile = File(modelDir, "${artifact.fileName}.part")
                if (partFile.exists()) partFile.delete()

                try {
                    val req = Request.Builder()
                        .url("$BASE_URL${artifact.fileName}")
                        .header("User-Agent", "Prism-Android/1.2.0")
                        .build()

                    downloadClient.newCall(req).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw PrismMediaException(
                                MediaErrorType.GENERAL,
                                "Couldn't download Whisper speech pack (HTTP ${response.code})."
                            )
                        }
                        val body = response.body ?: throw PrismMediaException(
                            MediaErrorType.GENERAL,
                            "Speech pack response was empty."
                        )

                        var fileWritten = 0L
                        body.byteStream().use { input ->
                            FileOutputStream(partFile).use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var lastReportMs = 0L
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                    fileWritten += read

                                    val now = System.currentTimeMillis()
                                    if (now - lastReportMs >= 120L) {
                                        lastReportMs = now
                                        val aggregate = completedBytes + fileWritten
                                        val pct = ((aggregate.toDouble() / totalApproxBytes.toDouble()) * 100.0)
                                            .toFloat()
                                            .coerceIn(1f, 99f)
                                        val mbDone = aggregate / (1024 * 1024)
                                        val mbTotal = (totalApproxBytes / (1024 * 1024)).coerceAtLeast(1L)
                                        onProgress(pct, "Downloading Whisper pack • ${mbDone}/${mbTotal} MB")
                                    }
                                }
                            }
                        }

                        if (fileWritten < artifact.minValidBytes) {
                            throw PrismMediaException(
                                MediaErrorType.GENERAL,
                                "Speech pack download was incomplete. Please try again."
                            )
                        }
                    }

                    if (target.exists()) target.delete()
                    if (!partFile.renameTo(target)) {
                        partFile.copyTo(target, overwrite = true)
                        partFile.delete()
                    }
                    completedBytes += target.length()
                } catch (e: Throwable) {
                    runCatching { partFile.delete() }
                    throw e
                }
            }

            if (!isModelDownloaded(context)) {
                throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Whisper model files couldn't be verified."
                )
            }

            onProgress(100f, "Whisper pack ready")
            modelDir
        }
    }

    /**
     * Streams a 16kHz mono 16-bit PCM WAV file in 30-second chunks (with silence-aware split),
     * auto-detects language across 99+ languages, and emits accumulated cues after every chunk.
     */
    suspend fun transcribeWavStreaming(
        wavFile: File,
        modelDir: File,
        onProgress: (percent: Float, statusText: String) -> Unit,
        onChunkCues: (cues: List<TranscriptCue>, detectedLanguageLabel: String?) -> Unit
    ): Pair<List<TranscriptCue>, String?> = withContext(Dispatchers.IO) {
        if (!wavFile.exists() || wavFile.length() <= 44L) {
            return@withContext emptyList<TranscriptCue>() to null
        }

        val encoderFile = File(modelDir, "base-encoder.int8.onnx")
        val decoderFile = File(modelDir, "base-decoder.int8.onnx")
        val tokensFile = File(modelDir, "base-tokens.txt")

        onProgress(50f, "Loading Whisper base...")

        val numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val whisperConfig = OfflineWhisperModelConfig(
            encoder = encoderFile.absolutePath,
            decoder = decoderFile.absolutePath,
            language = "", // automatic 99+ language detection
            task = "transcribe",
            tailPaddings = 1000
        )
        val modelConfig = OfflineModelConfig(
            whisper = whisperConfig,
            tokens = tokensFile.absolutePath,
            numThreads = numThreads,
            debug = false,
            provider = "cpu",
            modelType = "whisper"
        )
        val recognizerConfig = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = modelConfig
        )

        val recognizer = try {
            OfflineRecognizer(assetManager = null, config = recognizerConfig)
        } catch (e: Throwable) {
            throw PrismMediaException(
                MediaErrorType.GENERAL,
                "Couldn't initialize Whisper offline engine.",
                e
            )
        }

        val accumulatedCues = ArrayList<TranscriptCue>()
        var detectedLangLabel: String? = null

        try {
            RandomAccessFile(wavFile, "r").use { raf ->
                val (dataOffset, dataBytes) = parseWavDataChunk(raf)
                val totalSamples = (dataBytes / BYTES_PER_SAMPLE).coerceAtLeast(0L)
                if (totalSamples == 0L) {
                    return@withContext emptyList<TranscriptCue>() to null
                }

                var sampleCursor = 0L
                val rawBuffer = ByteArray(CHUNK_SAMPLES * BYTES_PER_SAMPLE)

                while (sampleCursor < totalSamples) {
                    currentCoroutineContext().ensureActive()

                    val remaining = totalSamples - sampleCursor
                    val desiredSamples = minOf(remaining, CHUNK_SAMPLES.toLong()).toInt()
                    val desiredBytes = desiredSamples * BYTES_PER_SAMPLE

                    raf.seek(dataOffset + sampleCursor * BYTES_PER_SAMPLE)
                    var bytesReadTotal = 0
                    while (bytesReadTotal < desiredBytes) {
                        val n = raf.read(rawBuffer, bytesReadTotal, desiredBytes - bytesReadTotal)
                        if (n <= 0) break
                        bytesReadTotal += n
                    }

                    val actualSamples = bytesReadTotal / BYTES_PER_SAMPLE
                    if (actualSamples < SAMPLE_RATE / 4) break

                    // Find quiet split near end of a full 30s chunk so words aren't severed mid-syllable
                    val chunkLenSamples = if (remaining > CHUNK_SAMPLES && actualSamples == CHUNK_SAMPLES) {
                        findQuietSplitSample(rawBuffer, actualSamples)
                    } else {
                        actualSamples
                    }

                    val floatSamples = pcm16LeToFloatArray(rawBuffer, chunkLenSamples)
                    val chunkStartMs = (sampleCursor * 1000L) / SAMPLE_RATE
                    val chunkEndMs = ((sampleCursor + chunkLenSamples) * 1000L) / SAMPLE_RATE

                    val stream = recognizer.createStream()
                    val result = try {
                        stream.acceptWaveform(floatSamples, SAMPLE_RATE)
                        recognizer.decode(stream)
                        recognizer.getResult(stream)
                    } finally {
                        stream.release()
                    }

                    val rawLang = result.lang
                        .trim()
                        .removePrefix("<|")
                        .removeSuffix("|>")
                        .takeIf { it.isNotBlank() }
                    if (detectedLangLabel == null && rawLang != null) {
                        detectedLangLabel = humanizeLanguageCode(rawLang)
                    }

                    val rawText = result.text.trim()
                    if (rawText.isNotEmpty() && !nonSpeechArtifactsRegex.matches(rawText)) {
                        val chunkCues = splitChunkIntoCues(rawText, chunkStartMs, chunkEndMs)
                        if (chunkCues.isNotEmpty()) {
                            accumulatedCues.addAll(chunkCues)
                            onChunkCues(accumulatedCues.toList(), detectedLangLabel)
                        }
                    }

                    sampleCursor += chunkLenSamples

                    val ratio = (sampleCursor.toDouble() / totalSamples.toDouble()).coerceIn(0.0, 1.0)
                    val pct = (50f + ratio.toFloat() * 49f).coerceIn(50f, 99f)
                    val langSuffix = detectedLangLabel?.let { " • $it" }.orEmpty()
                    onProgress(pct, "Transcribing ${(ratio * 100).toInt()}%$langSuffix")
                }
            }

            onProgress(100f, "Transcript ready")
            accumulatedCues to detectedLangLabel
        } finally {
            runCatching { recognizer.release() }
        }
    }

    private fun parseWavDataChunk(raf: RandomAccessFile): Pair<Long, Long> {
        val fileLen = raf.length()
        if (fileLen < 44L) return 0L to 0L
        return runCatching {
            val header = ByteArray(12)
            raf.seek(0L)
            raf.readFully(header)
            val riff = String(header, 0, 4, Charsets.US_ASCII)
            val wave = String(header, 8, 4, Charsets.US_ASCII)
            if (riff != "RIFF" || wave != "WAVE") {
                return@runCatching 44L to (fileLen - 44L)
            }

            var pos = 12L
            val chunkHeader = ByteArray(8)
            while (pos + 8L <= fileLen) {
                raf.seek(pos)
                raf.readFully(chunkHeader)
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(chunkHeader, 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .int
                    .toLong() and 0xFFFF_FFFFL
                val payloadStart = pos + 8L
                if (id == "data") {
                    val safeSize = if (size == 0L || payloadStart + size > fileLen) {
                        (fileLen - payloadStart).coerceAtLeast(0L)
                    } else {
                        size
                    }
                    return@runCatching payloadStart to safeSize
                }
                val paddedSize = if (size % 2L == 1L) size + 1L else size
                pos = payloadStart + paddedSize
            }
            44L to (fileLen - 44L)
        }.getOrDefault(44L to (fileLen - 44L).coerceAtLeast(0L))
    }

    private fun findQuietSplitSample(rawBuffer: ByteArray, sampleCount: Int): Int {
        val searchStart = (sampleCount - SILENCE_LOOKBACK_SAMPLES).coerceAtLeast(sampleCount / 2)
        val windowSamples = SAMPLE_RATE / 20 // 50ms window
        var minEnergy = Long.MAX_VALUE
        var bestPos = sampleCount

        var start = searchStart
        while (start + windowSamples <= sampleCount) {
            var energy = 0L
            var s = start
            while (s < start + windowSamples) {
                val byteIdx = s * 2
                val lo = rawBuffer[byteIdx].toInt() and 0xFF
                val hi = rawBuffer[byteIdx + 1].toInt()
                val sample = ((hi shl 8) or lo).toShort().toInt()
                energy += abs(sample)
                s += 4
            }
            if (energy < minEnergy) {
                minEnergy = energy
                bestPos = start + (windowSamples / 2)
            }
            start += windowSamples / 2
        }
        return bestPos.coerceIn(SAMPLE_RATE, sampleCount)
    }

    private fun pcm16LeToFloatArray(rawBuffer: ByteArray, sampleCount: Int): FloatArray {
        val out = FloatArray(sampleCount)
        var i = 0
        var byteIdx = 0
        while (i < sampleCount) {
            val lo = rawBuffer[byteIdx].toInt() and 0xFF
            val hi = rawBuffer[byteIdx + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort()
            out[i] = sample / 32768.0f
            i++
            byteIdx += 2
        }
        return out
    }

    private fun splitChunkIntoCues(
        text: String,
        chunkStartMs: Long,
        chunkEndMs: Long
    ): List<TranscriptCue> {
        val cleaned = text.replace(Regex("""\s+"""), " ").trim()
        if (cleaned.isEmpty()) return emptyList()

        val rawParts = sentenceSplitRegex.split(cleaned)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !nonSpeechArtifactsRegex.matches(it) }

        val segments = mutableListOf<String>()
        if (rawParts.isEmpty()) {
            segments.add(cleaned)
        } else {
            for (part in rawParts) {
                if (part.length <= 130) {
                    segments.add(part)
                } else {
                    // Break very long run-on segments smoothly into ~100-char readable lines
                    val words = part.split(' ')
                    val sb = StringBuilder()
                    for (w in words) {
                        if (sb.length + w.length + 1 > 105 && sb.isNotEmpty()) {
                            segments.add(sb.toString().trim())
                            sb.clear()
                        }
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(w)
                    }
                    if (sb.isNotEmpty()) segments.add(sb.toString().trim())
                }
            }
        }

        val totalChars = segments.sumOf { it.length }.coerceAtLeast(1)
        val spanMs = (chunkEndMs - chunkStartMs).coerceAtLeast(1000L)
        var cursorMs = chunkStartMs

        return segments.mapIndexed { idx, seg ->
            val segDuration = if (idx == segments.lastIndex) {
                (chunkEndMs - cursorMs).coerceAtLeast(500L)
            } else {
                ((spanMs * seg.length.toLong()) / totalChars.toLong()).coerceAtLeast(700L)
            }
            val start = cursorMs
            val end = (start + segDuration).coerceAtMost(chunkEndMs.coerceAtLeast(start + 500L))
            cursorMs = end
            TranscriptCue(
                startMs = start,
                endMs = end,
                timestampLabel = FormatUtils.formatDuration((start / 1000L).toInt()).ifEmpty { "00:00" },
                text = seg
            )
        }
    }

    private fun humanizeLanguageCode(code: String): String {
        val clean = code.lowercase(Locale.US).trim()
        val display = Locale.forLanguageTag(clean).getDisplayLanguage(Locale.ENGLISH)
        return if (display.isNullOrBlank() || display.equals(clean, ignoreCase = true)) {
            clean.uppercase(Locale.US)
        } else {
            display.replaceFirstChar { it.titlecase(Locale.US) }
        }
    }
}
