package io.github.tosifbuilds.prism.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.github.tosifbuilds.prism.model.FormatUtils
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass
import kotlinx.coroutines.delay

@Stable
class TranscriptAudioController internal constructor(
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val hasStarted: Boolean,
    val currentPositionMs: Long,
    val durationMs: Long,
    val onTogglePlayPause: () -> Unit,
    val onSeekToMs: (Long) -> Unit
)

@Composable
fun rememberTranscriptAudioController(
    cardKey: String,
    audioUri: String?,
    fallbackDurationSeconds: Int,
    isResolvingStream: Boolean,
    onRequestStreamResolve: () -> Unit
): TranscriptAudioController {
    val context = LocalContext.current

    var playerInstance by remember(cardKey) { mutableStateOf<ExoPlayer?>(null) }
    var preparedUri by remember(cardKey) { mutableStateOf<String?>(null) }
    var pendingAutoPlay by remember(cardKey) { mutableStateOf(false) }
    var pendingSeekMs by remember(cardKey) { mutableStateOf<Long?>(null) }

    var isPlaying by remember(cardKey) { mutableStateOf(false) }
    var isBuffering by remember(cardKey) { mutableStateOf(false) }
    var hasStarted by remember(cardKey) { mutableStateOf(false) }
    var currentPositionMs by remember(cardKey) { mutableLongStateOf(0L) }
    var durationMs by remember(cardKey) {
        mutableLongStateOf(fallbackDurationSeconds.toLong().coerceAtLeast(0L) * 1000L)
    }

    fun getOrCreatePlayer(): ExoPlayer {
        playerInstance?.let { return it }
        return ExoPlayer.Builder(context.applicationContext).build().also { exo ->
            exo.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                    if (playing) hasStarted = true
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        val d = exo.duration
                        if (d > 0L) durationMs = d
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        isPlaying = false
                        currentPositionMs = exo.duration.coerceAtLeast(0L)
                    }
                }
            })
            playerInstance = exo
        }
    }

    fun loadAndPlay(targetUri: String, seekMs: Long?) {
        val exo = getOrCreatePlayer()
        if (preparedUri != targetUri) {
            exo.setMediaItem(MediaItem.fromUri(Uri.parse(targetUri)))
            exo.prepare()
            preparedUri = targetUri
        }
        if (seekMs != null) {
            exo.seekTo(seekMs.coerceAtLeast(0L))
            currentPositionMs = seekMs.coerceAtLeast(0L)
        } else if (exo.playbackState == Player.STATE_ENDED) {
            exo.seekTo(0L)
            currentPositionMs = 0L
        }
        exo.playWhenReady = true
        hasStarted = true
    }

    // Automatically start playback once an online stream URL finishes resolving after user tap
    LaunchedEffect(audioUri, pendingAutoPlay) {
        if (pendingAutoPlay && !audioUri.isNullOrBlank()) {
            val targetSeek = pendingSeekMs
            pendingAutoPlay = false
            pendingSeekMs = null
            loadAndPlay(audioUri, targetSeek)
        }
    }

    // 100ms real-time playback position polling for voice-synced transcript highlighting
    LaunchedEffect(playerInstance, isPlaying) {
        val exo = playerInstance ?: return@LaunchedEffect
        while (isPlaying) {
            currentPositionMs = exo.currentPosition.coerceAtLeast(0L)
            val d = exo.duration
            if (d > 0L) durationMs = d
            delay(100L)
        }
    }

    // Guaranteed ExoPlayer release on card close / tab exit / dispose
    DisposableEffect(cardKey) {
        onDispose {
            runCatching {
                playerInstance?.stop()
                playerInstance?.release()
            }
            playerInstance = null
            preparedUri = null
        }
    }

    val effectiveBuffering = isBuffering || (isResolvingStream && pendingAutoPlay)

    return TranscriptAudioController(
        isPlaying = isPlaying,
        isBuffering = effectiveBuffering,
        hasStarted = hasStarted || effectiveBuffering,
        currentPositionMs = currentPositionMs,
        durationMs = durationMs,
        onTogglePlayPause = {
            if (isPlaying) {
                playerInstance?.pause()
                isPlaying = false
            } else if (!audioUri.isNullOrBlank()) {
                loadAndPlay(audioUri, null)
            } else {
                pendingAutoPlay = true
                onRequestStreamResolve()
            }
        },
        onSeekToMs = { targetMs ->
            val clamped = targetMs.coerceAtLeast(0L)
            currentPositionMs = clamped
            if (!audioUri.isNullOrBlank()) {
                loadAndPlay(audioUri, clamped)
            } else {
                pendingAutoPlay = true
                pendingSeekMs = clamped
                onRequestStreamResolve()
            }
        }
    )
}

@Composable
fun TranscriptPreviewPlayPill(
    controller: TranscriptAudioController,
    primaryAccent: Color,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val active = controller.isPlaying || controller.isBuffering

    Surface(
        shape = CircleShape,
        color = if (active) {
            primaryAccent.copy(alpha = if (glass.isDark) 0.28f else 0.16f)
        } else {
            glass.innerFill
        },
        border = BorderStroke(
            1.dp,
            if (active) primaryAccent.copy(alpha = 0.6f) else glass.subtleDivider
        ),
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = controller.onTogglePlayPause)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (controller.isBuffering) {
                PrismLoadingIndicator(
                    color = primaryAccent,
                    modifier = Modifier.size(15.dp)
                )
            } else {
                Icon(
                    imageVector = if (controller.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (controller.isPlaying) "Pause preview" else "Play preview",
                    tint = if (active) primaryAccent else glass.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = if (controller.isPlaying) "Pause" else "Preview",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = glass.textPrimary
            )
        }
    }
}

@Composable
fun TranscriptWavySeekBar(
    currentPositionMs: Long,
    durationMs: Long,
    primaryAccent: Color,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    var widthPx by remember { mutableLongStateOf(1L) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = glass.innerFill,
        border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .onSizeChanged { widthPx = it.width.toLong().coerceAtLeast(1L) }
                    .pointerInput(durationMs) {
                        detectTapGestures { offset ->
                            val pct = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            onSeekToMs((pct * safeDuration.toFloat()).toLong())
                        }
                    }
                    .pointerInput(durationMs) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val pct = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            onSeekToMs((pct * safeDuration.toFloat()).toLong())
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                PrismWavyProgressIndicator(
                    progress = fraction,
                    color = primaryAccent,
                    trackColor = glass.subtleDivider,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = FormatUtils.formatDuration((currentPositionMs / 1000L).toInt()).ifEmpty { "00:00" },
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryAccent,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (durationMs > 0L) {
                        FormatUtils.formatDuration((durationMs / 1000L).toInt()).ifEmpty { "00:00" }
                    } else {
                        "--:--"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary
                )
            }
        }
    }
}
