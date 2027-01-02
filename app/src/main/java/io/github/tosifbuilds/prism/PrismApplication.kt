package io.github.tosifbuilds.prism

import android.app.Application
import android.content.Context
import android.util.Log
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class PrismApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineReadyDeferred = CompletableDeferred<Result<Unit>>()

    override fun onCreate() {
        super.onCreate()
        instance = this
        applicationScope.launch {
            initializeEngines()
        }
    }

    private fun initializeEngines() {
        // Reclaim disk space from legacy English-only Vosk model if upgrading
        runCatching {
            val legacyVoskDir = File(filesDir, "vosk-model")
            if (legacyVoskDir.exists()) {
                legacyVoskDir.deleteRecursively()
            }
        }

        val result = runCatching {
            YoutubeDL.getInstance().init(this@PrismApplication)
            FFmpeg.getInstance().init(this@PrismApplication)
            runCatching { Aria2c.getInstance().init(this@PrismApplication) }
            Unit
        }.onFailure { error ->
            Log.e(TAG, "Engine initialization failed", error)
        }
        if (!engineReadyDeferred.isCompleted) {
            engineReadyDeferred.complete(result)
        }

        // Silent non-blocking once-per-24h Nightly extractor update check after engine is ready
        if (result.isSuccess) {
            maybeCheckNightlyUpdateInBackground()
        }
    }

    private fun maybeCheckNightlyUpdateInBackground() {
        val prefs = getSharedPreferences(PREFS_ENGINE, Context.MODE_PRIVATE)
        val lastCheckMs = prefs.getLong(KEY_LAST_NIGHTLY_CHECK, 0L)
        val now = System.currentTimeMillis()
        if ((now - lastCheckMs) < UPDATE_CHECK_INTERVAL_MS) return

        runCatching {
            prefs.edit().putLong(KEY_LAST_NIGHTLY_CHECK, now).apply()
            YoutubeDL.getInstance().updateYoutubeDL(
                this@PrismApplication,
                YoutubeDL.UpdateChannel.NIGHTLY
            )
        }.onFailure { err ->
            Log.d(TAG, "Background nightly update skipped: ${err.message}")
        }
    }

    suspend fun awaitEngineReady(): Result<Unit> {
        val initial = engineReadyDeferred.await()
        if (initial.isSuccess) return initial
        // Retry once on demand if initial cold start failed
        return withContext(Dispatchers.IO) {
            runCatching {
                YoutubeDL.getInstance().init(this@PrismApplication)
                FFmpeg.getInstance().init(this@PrismApplication)
                runCatching { Aria2c.getInstance().init(this@PrismApplication) }
                Unit
            }
        }
    }

    companion object {
        private const val TAG = "PrismApplication"
        private const val PREFS_ENGINE = "prism_engine_meta"
        private const val KEY_LAST_NIGHTLY_CHECK = "last_nightly_check_ms"
        private const val UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

        @Volatile
        lateinit var instance: PrismApplication
            private set
    }
}
