package io.github.tosifbuilds.prism.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.tosifbuilds.prism.PrismApplication
import io.github.tosifbuilds.prism.model.MediaErrorType
import io.github.tosifbuilds.prism.model.PrismMediaException
import io.github.tosifbuilds.prism.model.TranscriptCue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object LocalMediaTranscriber {

    @Volatile
    private var activeFfmpegProcess: Process? = null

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

    fun cancelActiveExtraction() {
        runCatching {
            activeFfmpegProcess?.destroy()
        }
        activeFfmpegProcess = null
    }

    suspend fun transcribeLocalUri(
        context: Context,
        uri: Uri,
        jobId: String,
        onStatus: (progressPercent: Float, statusText: String) -> Unit
    ): Pair<String, List<TranscriptCue>> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val displayName = resolveDisplayName(appContext, uri)
        val stagingDir = File(appContext.cacheDir, "local_transcript/$jobId").apply {
            deleteRecursively()
            mkdirs()
        }

        val inputTempFile = File(stagingDir, "source_media")
        val outputWavFile = File(stagingDir, "extracted_16k.wav")

        try {
            // Ensure bundled FFmpeg libraries are initialized
            PrismApplication.instance.awaitEngineReady().getOrElse { err ->
                throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "Media engine is still starting up. Try again shortly.",
                    err
                )
            }

            // 1. Download Vosk compact model once on demand (~36 MB) if missing
            val modelDir = VoskOfflineTranscriber.ensureModelDownloaded(appContext) { pct, text ->
                // Map 0..50 into 2..36% when downloading model
                val mapped = (pct * 0.7f).coerceIn(2f, 36f)
                onStatus(mapped, text)
            }

            // 2. Stream/copy selected content:// URI cleanly to temp cache file
            onStatus(38f, "Reading selected file...")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(inputTempFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw PrismMediaException(
                MediaErrorType.GENERAL,
                "Couldn't open the selected file."
            )

            if (!inputTempFile.exists() || inputTempFile.length() == 0L) {
                throw PrismMediaException(MediaErrorType.GENERAL, "Selected file is empty.")
            }

            // 3. Extract ONLY 16kHz mono PCM WAV track via bundled FFmpeg
            currentCoroutineContext().ensureActive()
            onStatus(48f, "Extracting audio...")
            runFfmpegTo16kWav(appContext, inputTempFile, outputWavFile)

            // Free source media temp copy immediately before speech decoding
            runCatching { inputTempFile.delete() }

            if (!outputWavFile.exists() || outputWavFile.length() < 64L) {
                throw PrismMediaException(
                    MediaErrorType.GENERAL,
                    "No audio track found in this file."
                )
            }

            // 4. Transcribe locally on-device with Vosk
            currentCoroutineContext().ensureActive()
            val cues = VoskOfflineTranscriber.transcribeWavFile(outputWavFile, modelDir) { pct, text ->
                val displayText = if (pct >= 99f) "Transcript ready" else "Transcribing • ${pct.toInt()}%"
                onStatus(pct.coerceIn(58f, 100f), if (text.startsWith("Transcribing")) displayText else text)
            }

            displayName to cues
        } catch (e: CancellationException) {
            cancelActiveExtraction()
            throw e
        } finally {
            activeFfmpegProcess = null
            // Guarantee zero leftover temp audio/WAV files in cache
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private fun runFfmpegTo16kWav(
        context: Context,
        inputFile: File,
        outputWav: File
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

        val pb = ProcessBuilder(
            ffmpegBin.absolutePath,
            "-y",
            "-i", inputFile.absolutePath,
            "-vn",
            "-ac", "1",
            "-ar", "16000",
            "-c:a", "pcm_s16le",
            "-f", "wav",
            outputWav.absolutePath
        ).redirectErrorStream(true)

        val env = pb.environment()
        val existingLd = env["LD_LIBRARY_PATH"].orEmpty()
        env["LD_LIBRARY_PATH"] = listOf(
            ffmpegLibDir.absolutePath,
            pythonLibDir.absolutePath,
            nativeDir.absolutePath,
            existingLd
        ).filter { it.isNotBlank() }.joinToString(":")

        val process = pb.start()
        activeFfmpegProcess = process

        val exitCode = try {
            // Drain stdout/stderr so FFmpeg never blocks on a full pipe buffer
            process.inputStream.bufferedReader().use { reader ->
                while (reader.readLine() != null) {
                    if (Thread.currentThread().isInterrupted) {
                        process.destroy()
                        throw CancellationException("Canceled")
                    }
                }
            }
            process.waitFor()
        } catch (e: InterruptedException) {
            process.destroy()
            throw CancellationException("Canceled")
        } finally {
            activeFfmpegProcess = null
        }

        if (exitCode != 0) {
            throw PrismMediaException(
                MediaErrorType.GENERAL,
                "Couldn't extract audio from the selected file."
            )
        }
    }
}
