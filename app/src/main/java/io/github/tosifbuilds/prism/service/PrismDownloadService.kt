package io.github.tosifbuilds.prism.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.tosifbuilds.prism.MainActivity
import io.github.tosifbuilds.prism.R
import io.github.tosifbuilds.prism.data.PublishedMediaFile
import io.github.tosifbuilds.prism.engine.LocalMediaTranscriber
import io.github.tosifbuilds.prism.engine.PrismEngine
import io.github.tosifbuilds.prism.model.CardDownloadState
import io.github.tosifbuilds.prism.model.MediaMetadata
import io.github.tosifbuilds.prism.model.SavedFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed class DownloadTaskSpec {
    abstract val cardId: String
    abstract val metadata: MediaMetadata
    abstract val folderLabel: String

    data class RemoteVideo(
        override val cardId: String,
        override val metadata: MediaMetadata,
        val maxHeight: Int,
        val qualityLabel: String,
        val includeAudio: Boolean,
        val cookieFile: File?,
        val customTreeUri: String?,
        override val folderLabel: String
    ) : DownloadTaskSpec()

    data class RemoteAudio(
        override val cardId: String,
        override val metadata: MediaMetadata,
        val bitrateKbps: Int,
        val bitrateLabel: String,
        val embedCover: Boolean,
        val cookieFile: File?,
        val customTreeUri: String?,
        override val folderLabel: String
    ) : DownloadTaskSpec()

    data class LocalMp3(
        override val cardId: String,
        val localUri: String,
        override val metadata: MediaMetadata,
        val bitrateKbps: Int,
        val bitrateLabel: String,
        val customTreeUri: String?,
        override val folderLabel: String
    ) : DownloadTaskSpec()
}

data class CardTransferProgress(
    val cardId: String,
    val state: CardDownloadState,
    val progress: Float,
    val speedLabel: String,
    val statusText: String
)

sealed class TransferTerminalEvent {
    data class Completed(
        val cardId: String,
        val metadata: MediaMetadata,
        val format: SavedFormat,
        val qualityLabel: String,
        val published: PublishedMediaFile,
        val folderLabel: String
    ) : TransferTerminalEvent()

    data class Failed(
        val cardId: String,
        val message: String
    ) : TransferTerminalEvent()

    data class Canceled(
        val cardId: String
    ) : TransferTerminalEvent()
}

object DownloadServiceController {
    private val _progressFlow = MutableStateFlow<Map<String, CardTransferProgress>>(emptyMap())
    val progressFlow: StateFlow<Map<String, CardTransferProgress>> = _progressFlow.asStateFlow()

    private val _eventsFlow = MutableSharedFlow<TransferTerminalEvent>(extraBufferCapacity = 32)
    val eventsFlow: SharedFlow<TransferTerminalEvent> = _eventsFlow.asSharedFlow()

    internal val pendingSpecs = ArrayDeque<DownloadTaskSpec>()
    internal val activeSpecs = ConcurrentHashMap<String, DownloadTaskSpec>()
    internal val activeProcessIds = ConcurrentHashMap<String, String>()
    internal val lock = Any()

    @Volatile
    private var runningService: PrismDownloadService? = null

    fun enqueue(context: Context, spec: DownloadTaskSpec): Boolean {
        val queuedOnly: Boolean
        synchronized(lock) {
            if (activeSpecs.containsKey(spec.cardId) || pendingSpecs.any { it.cardId == spec.cardId }) {
                return false
            }
            pendingSpecs.addLast(spec)
            queuedOnly = activeSpecs.size >= PrismDownloadService.MAX_CONCURRENT_DOWNLOADS
        }

        updateProgress(
            CardTransferProgress(
                cardId = spec.cardId,
                state = if (queuedOnly) CardDownloadState.QUEUED else CardDownloadState.DOWNLOADING,
                progress = if (queuedOnly) 0f else 2f,
                speedLabel = "",
                statusText = if (queuedOnly) "Queued" else initialStatusFor(spec)
            )
        )

        val intent = Intent(context.applicationContext, PrismDownloadService::class.java).apply {
            action = PrismDownloadService.ACTION_START_QUEUE
        }
        runCatching {
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }.onFailure {
            runningService?.kickQueue()
        }
        return queuedOnly
    }

    fun cancel(context: Context, cardId: String, silent: Boolean = false) {
        val svc = runningService
        if (svc != null) {
            svc.cancelCard(cardId, silent)
        } else {
            val removed = synchronized(lock) {
                pendingSpecs.removeAll { it.cardId == cardId }
            }
            if (removed) {
                clearProgress(cardId)
                if (!silent) {
                    emitEvent(TransferTerminalEvent.Canceled(cardId))
                }
            }
        }
    }

    internal fun attachService(service: PrismDownloadService) {
        runningService = service
    }

    internal fun detachService(service: PrismDownloadService) {
        if (runningService === service) runningService = null
    }

    internal fun updateProgress(snapshot: CardTransferProgress) {
        _progressFlow.update { current ->
            current + (snapshot.cardId to snapshot)
        }
    }

    internal fun clearProgress(cardId: String) {
        _progressFlow.update { current -> current - cardId }
    }

    internal fun emitEvent(event: TransferTerminalEvent) {
        _eventsFlow.tryEmit(event)
    }

    internal fun initialStatusFor(spec: DownloadTaskSpec): String = when (spec) {
        is DownloadTaskSpec.RemoteVideo -> "Downloading ${spec.qualityLabel}..."
        is DownloadTaskSpec.RemoteAudio -> "Extracting ${spec.bitrateLabel}..."
        is DownloadTaskSpec.LocalMp3 -> "Converting to ${spec.bitrateLabel}..."
    }
}

class PrismDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private lateinit var engine: PrismEngine
    private lateinit var notificationManager: NotificationManager
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotificationUpdateMs = 0L

    override fun onCreate() {
        super.onCreate()
        engine = PrismEngine(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
        DownloadServiceController.attachService(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_ALL -> {
                cancelAll()
                return START_NOT_STICKY
            }
            ACTION_CANCEL_CARD -> {
                val cardId = intent.getStringExtra(EXTRA_CARD_ID)
                if (!cardId.isNullOrBlank()) cancelCard(cardId, silent = false)
                return START_NOT_STICKY
            }
            else -> {
                promoteToForeground()
                kickQueue()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        cancelAll()
        releaseWakeLock()
        serviceScope.cancel()
        DownloadServiceController.detachService(this)
        super.onDestroy()
    }

    internal fun kickQueue() {
        synchronized(DownloadServiceController.lock) {
            while (activeJobs.size < MAX_CONCURRENT_DOWNLOADS && DownloadServiceController.pendingSpecs.isNotEmpty()) {
                val spec = DownloadServiceController.pendingSpecs.removeFirst()
                DownloadServiceController.activeSpecs[spec.cardId] = spec
                startTask(spec)
            }
        }
        if (activeJobs.isNotEmpty()) {
            acquireWakeLock()
            refreshNotification(force = true)
        } else {
            finishIfIdle()
        }
    }

    internal fun cancelCard(cardId: String, silent: Boolean) {
        val removedPending = synchronized(DownloadServiceController.lock) {
            DownloadServiceController.pendingSpecs.removeAll { it.cardId == cardId }
        }
        val pid = DownloadServiceController.activeProcessIds.remove(cardId)
        val activeSpec = DownloadServiceController.activeSpecs[cardId]
        if (pid != null) {
            if (activeSpec is DownloadTaskSpec.LocalMp3) {
                LocalMediaTranscriber.cancelJob(pid)
            } else {
                engine.cancelProcess(pid)
            }
        }
        activeJobs.remove(cardId)?.cancel()
        DownloadServiceController.activeSpecs.remove(cardId)
        DownloadServiceController.clearProgress(cardId)

        if (!silent && (removedPending || pid != null || activeSpec != null)) {
            DownloadServiceController.emitEvent(TransferTerminalEvent.Canceled(cardId))
        }
        kickQueue()
    }

    private fun cancelAll() {
        val ids = synchronized(DownloadServiceController.lock) {
            val all = mutableSetOf<String>()
            all.addAll(DownloadServiceController.activeSpecs.keys)
            DownloadServiceController.pendingSpecs.forEach { all.add(it.cardId) }
            DownloadServiceController.pendingSpecs.clear()
            all
        }
        ids.forEach { id ->
            val pid = DownloadServiceController.activeProcessIds.remove(id)
            val spec = DownloadServiceController.activeSpecs.remove(id)
            if (pid != null) {
                if (spec is DownloadTaskSpec.LocalMp3) {
                    LocalMediaTranscriber.cancelJob(pid)
                } else {
                    engine.cancelProcess(pid)
                }
            }
            activeJobs.remove(id)?.cancel()
            DownloadServiceController.clearProgress(id)
            DownloadServiceController.emitEvent(TransferTerminalEvent.Canceled(id))
        }
        finishIfIdle()
    }

    private fun startTask(spec: DownloadTaskSpec) {
        val prefix = when (spec) {
            is DownloadTaskSpec.RemoteVideo -> "vid"
            is DownloadTaskSpec.RemoteAudio -> "aud"
            is DownloadTaskSpec.LocalMp3 -> "locmp3"
        }
        val pid = "${prefix}_${spec.cardId.take(4)}_${UUID.randomUUID().toString().take(6)}"
        DownloadServiceController.activeProcessIds[spec.cardId] = pid

        DownloadServiceController.updateProgress(
            CardTransferProgress(
                cardId = spec.cardId,
                state = CardDownloadState.DOWNLOADING,
                progress = 2f,
                speedLabel = "",
                statusText = DownloadServiceController.initialStatusFor(spec)
            )
        )

        val job = serviceScope.launch {
            try {
                when (spec) {
                    is DownloadTaskSpec.RemoteVideo -> {
                        val published = engine.downloadVideo(
                            url = spec.metadata.url,
                            maxHeight = spec.maxHeight,
                            includeAudio = spec.includeAudio,
                            titleHint = spec.metadata.title,
                            cookieFile = spec.cookieFile,
                            customTreeUri = spec.customTreeUri,
                            customFolderLabel = spec.folderLabel,
                            processId = pid,
                            onProgress = { snap ->
                                val prev = DownloadServiceController.progressFlow.value[spec.cardId]
                                val pct = if (snap.percent > 0f) {
                                    snap.percent.coerceAtLeast((prev?.progress ?: 2f).coerceAtMost(98f))
                                } else {
                                    prev?.progress ?: 2f
                                }
                                val speed = snap.speedLabel.ifEmpty { prev?.speedLabel.orEmpty() }
                                val text = if (pct >= 99f) {
                                    "Finishing MP4..."
                                } else {
                                    "Downloading ${spec.qualityLabel} • ${pct.toInt()}%"
                                }
                                DownloadServiceController.updateProgress(
                                    CardTransferProgress(spec.cardId, CardDownloadState.DOWNLOADING, pct, speed, text)
                                )
                                refreshNotification(force = false)
                            }
                        )
                        val label = buildString {
                            append(spec.qualityLabel)
                            if (!spec.includeAudio) append(" • Muted")
                        }
                        DownloadServiceController.emitEvent(
                            TransferTerminalEvent.Completed(
                                cardId = spec.cardId,
                                metadata = spec.metadata,
                                format = SavedFormat.MP4,
                                qualityLabel = label,
                                published = published,
                                folderLabel = spec.folderLabel
                            )
                        )
                    }

                    is DownloadTaskSpec.RemoteAudio -> {
                        val published = engine.downloadAudio(
                            url = spec.metadata.url,
                            bitrateKbps = spec.bitrateKbps,
                            embedCoverArt = spec.embedCover,
                            titleHint = spec.metadata.title,
                            cookieFile = spec.cookieFile,
                            customTreeUri = spec.customTreeUri,
                            customFolderLabel = spec.folderLabel,
                            processId = pid,
                            onProgress = { snap ->
                                val prev = DownloadServiceController.progressFlow.value[spec.cardId]
                                val pct = if (snap.percent > 0f) {
                                    snap.percent.coerceAtLeast((prev?.progress ?: 2f).coerceAtMost(98f))
                                } else {
                                    prev?.progress ?: 2f
                                }
                                val speed = snap.speedLabel.ifEmpty { prev?.speedLabel.orEmpty() }
                                val text = if (pct >= 98f) {
                                    "Encoding MP3..."
                                } else {
                                    "Extracting ${spec.bitrateLabel} • ${pct.toInt()}%"
                                }
                                DownloadServiceController.updateProgress(
                                    CardTransferProgress(spec.cardId, CardDownloadState.DOWNLOADING, pct, speed, text)
                                )
                                refreshNotification(force = false)
                            }
                        )
                        DownloadServiceController.emitEvent(
                            TransferTerminalEvent.Completed(
                                cardId = spec.cardId,
                                metadata = spec.metadata,
                                format = SavedFormat.MP3,
                                qualityLabel = spec.bitrateLabel,
                                published = published,
                                folderLabel = spec.folderLabel
                            )
                        )
                    }

                    is DownloadTaskSpec.LocalMp3 -> {
                        val published = LocalMediaTranscriber.convertLocalUriToMp3(
                            context = applicationContext,
                            uri = Uri.parse(spec.localUri),
                            bitrateKbps = spec.bitrateKbps,
                            titleHint = spec.metadata.title,
                            customTreeUri = spec.customTreeUri,
                            customFolderLabel = spec.folderLabel,
                            jobId = pid,
                            durationSeconds = spec.metadata.durationSeconds,
                            onProgress = { snap ->
                                val text = if (snap.percent >= 98f) {
                                    "Saving MP3..."
                                } else {
                                    "Converting to ${spec.bitrateLabel} • ${snap.percent.toInt()}%"
                                }
                                DownloadServiceController.updateProgress(
                                    CardTransferProgress(
                                        spec.cardId,
                                        CardDownloadState.DOWNLOADING,
                                        snap.percent,
                                        snap.speedLabel,
                                        text
                                    )
                                )
                                refreshNotification(force = false)
                            }
                        )
                        DownloadServiceController.emitEvent(
                            TransferTerminalEvent.Completed(
                                cardId = spec.cardId,
                                metadata = spec.metadata,
                                format = SavedFormat.MP3,
                                qualityLabel = spec.bitrateLabel,
                                published = published,
                                folderLabel = spec.folderLabel
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
                DownloadServiceController.clearProgress(spec.cardId)
            } catch (e: Exception) {
                DownloadServiceController.clearProgress(spec.cardId)
                DownloadServiceController.emitEvent(
                    TransferTerminalEvent.Failed(
                        cardId = spec.cardId,
                        message = e.message ?: "Download failed"
                    )
                )
            } finally {
                DownloadServiceController.activeProcessIds.remove(spec.cardId, pid)
                DownloadServiceController.activeSpecs.remove(spec.cardId)
                activeJobs.remove(spec.cardId)
                kickQueue()
            }
        }
        activeJobs[spec.cardId] = job
    }

    private fun promoteToForeground() {
        val notification = buildNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun refreshNotification(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastNotificationUpdateMs) < 350L) return
        lastNotificationUpdateMs = now
        runCatching {
            notificationManager.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        val activeList = DownloadServiceController.activeSpecs.values.toList()
        val pendingCount = synchronized(DownloadServiceController.lock) {
            DownloadServiceController.pendingSpecs.size
        }
        val progressMap = DownloadServiceController.progressFlow.value

        val title = when {
            activeList.isEmpty() -> "Preparing download..."
            activeList.size == 1 && pendingCount == 0 -> activeList.first().metadata.title
            pendingCount > 0 -> "${activeList.size} downloading • $pendingCount queued"
            else -> "${activeList.size} downloads active"
        }

        val avgPct = if (activeList.isNotEmpty()) {
            activeList.map { progressMap[it.cardId]?.progress ?: 0f }.average().toInt().coerceIn(0, 100)
        } else {
            0
        }

        val firstSpeed = activeList.firstNotNullOfOrNull {
            progressMap[it.cardId]?.speedLabel?.takeIf { s -> s.isNotBlank() }
        }.orEmpty()

        val contentText = buildString {
            append("$avgPct%")
            if (firstSpeed.isNotEmpty()) {
                append(" • ")
                append(firstSpeed)
            }
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = if (activeList.size == 1 && pendingCount == 0) {
            Intent(this, PrismDownloadService::class.java).apply {
                action = ACTION_CANCEL_CARD
                putExtra(EXTRA_CARD_ID, activeList.first().cardId)
            }
        } else {
            Intent(this, PrismDownloadService::class.java).apply {
                action = ACTION_CANCEL_ALL
            }
        }

        val cancelPendingIntent = PendingIntent.getService(
            this,
            1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.prism_launcher_icon)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, avgPct, activeList.isEmpty())
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPendingIntent)
            .build()
    }

    private fun acquireWakeLock() {
        val current = wakeLock
        if (current != null && current.isHeld) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Prism::DownloadWakeLock").apply {
            setReferenceCounted(false)
            acquire(30L * 60L * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun finishIfIdle() {
        val isIdle = synchronized(DownloadServiceController.lock) {
            activeJobs.isEmpty() && DownloadServiceController.pendingSpecs.isEmpty()
        }
        if (isIdle) {
            releaseWakeLock()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            refreshNotification(force = true)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active video, audio, and MP3 conversions"
                setSound(null, null)
                enableVibration(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 2
        const val ACTION_START_QUEUE = "io.github.tosifbuilds.prism.action.START_QUEUE"
        const val ACTION_CANCEL_CARD = "io.github.tosifbuilds.prism.action.CANCEL_CARD"
        const val ACTION_CANCEL_ALL = "io.github.tosifbuilds.prism.action.CANCEL_ALL"
        const val EXTRA_CARD_ID = "extra_card_id"
        private const val CHANNEL_ID = "prism_downloads"
        private const val NOTIFICATION_ID = 4201
    }
}
