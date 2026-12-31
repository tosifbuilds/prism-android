package io.github.tosifbuilds.prism

import android.app.Application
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

        @Volatile
        lateinit var instance: PrismApplication
            private set
    }
}
