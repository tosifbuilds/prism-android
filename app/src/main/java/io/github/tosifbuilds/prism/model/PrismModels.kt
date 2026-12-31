package io.github.tosifbuilds.prism.model

import androidx.compose.ui.graphics.Color
import java.net.URI
import java.util.Locale

enum class MainTab(val label: String) {
    PRISM("Prism"),
    SAVED("Saved"),
    MORE("More")
}

enum class MediaTab(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    TEXT("Text"),
    COVER("Cover")
}

enum class SavedFilter(val label: String) {
    ALL("All"),
    MP4("MP4"),
    MP3("MP3"),
    TEXT("Text")
}

enum class SavedFormat(val badge: String) {
    MP4("MP4"),
    MP3("MP3"),
    TEXT("Text"),
    COVER("Cover")
}

data class PlatformBrand(
    val name: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val isPresetPlatform: Boolean,
    val isStoryOrPrivateHint: Boolean = false,
    val loginUrl: String = "https://www.instagram.com/accounts/login/"
) {
    companion object {
        val DefaultPrism = PlatformBrand(
            name = "Prism",
            primaryColor = Color(0xFF3B4BFF),
            secondaryColor = Color(0xFF00D4FF),
            isPresetPlatform = true,
            isStoryOrPrivateHint = false
        )
    }
}

object PlatformDetector {
    private val urlRegex = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)

    private val drmDomains = listOf(
        "netflix.com",
        "hotstar.com",
        "disneyplus.com",
        "primevideo.com",
        "open.spotify.com",
        "tv.apple.com",
        "hulu.com",
        "max.com"
    )

    private val friendlySiteNames = mapOf(
        "vimeo" to "Vimeo",
        "pinterest" to "Pinterest",
        "pinimg" to "Pinterest",
        "soundcloud" to "SoundCloud",
        "twitch" to "Twitch",
        "dailymotion" to "Dailymotion",
        "dai" to "Dailymotion",
        "threads" to "Threads",
        "linkedin" to "LinkedIn",
        "bilibili" to "Bilibili",
        "b23" to "Bilibili",
        "tumblr" to "Tumblr",
        "streamable" to "Streamable",
        "imgur" to "Imgur",
        "bandcamp" to "Bandcamp",
        "loom" to "Loom",
        "rumble" to "Rumble",
        "odysee" to "Odysee",
        "vk" to "VK",
        "ok" to "OK",
        "bluesky" to "Bluesky",
        "bsky" to "Bluesky",
        "mastodon" to "Mastodon",
        "kick" to "Kick"
    )

    fun extractFirstUrl(text: String): String? {
        val match = urlRegex.find(text.trim()) ?: return null
        return match.value.trimEnd('.', ',', ')', ']', ';', '!')
    }

    fun isLikelyDrmUrl(url: String): Boolean {
        val host = parseHost(url) ?: return false
        return drmDomains.any { host == it || host.endsWith(".$it") }
    }

    fun detect(url: String, extractorKey: String? = null): PlatformBrand {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return PlatformBrand.DefaultPrism

        val normalized = trimmed.lowercase(Locale.US)
        val host = parseHost(trimmed) ?: ""
        val path = parsePath(trimmed)

        // 1. YouTube
        if (host.contains("youtube.com") || host == "youtu.be" || host.endsWith(".youtu.be")) {
            return PlatformBrand(
                name = "YouTube",
                primaryColor = Color(0xFFFF0033),
                secondaryColor = Color(0xFFFF5E62),
                isPresetPlatform = true,
                isStoryOrPrivateHint = false,
                loginUrl = "https://accounts.google.com/ServiceLogin?service=youtube"
            )
        }

        // 2. Instagram Stories vs Reels/Posts
        if (host.contains("instagram.com") || host == "instagr.am") {
            val isStory = path.contains("/stories/") || normalized.contains("instagram.com/stories")
            return if (isStory) {
                PlatformBrand(
                    name = "Instagram Story",
                    primaryColor = Color(0xFFE1306C),
                    secondaryColor = Color(0xFFF77737),
                    isPresetPlatform = true,
                    isStoryOrPrivateHint = true,
                    loginUrl = "https://www.instagram.com/accounts/login/"
                )
            } else {
                PlatformBrand(
                    name = "Instagram",
                    primaryColor = Color(0xFF833AB4),
                    secondaryColor = Color(0xFFE1306C),
                    isPresetPlatform = true,
                    isStoryOrPrivateHint = path.contains("/CloseFriends", ignoreCase = true),
                    loginUrl = "https://www.instagram.com/accounts/login/"
                )
            }
        }

        // 3. Facebook
        if (host.contains("facebook.com") || host.contains("fb.watch") || host == "fb.com" || host.endsWith(".fb.com")) {
            val isStory = path.contains("/stories/")
            return PlatformBrand(
                name = if (isStory) "Facebook Story" else "Facebook",
                primaryColor = Color(0xFF1877F2),
                secondaryColor = Color(0xFF4EA1FF),
                isPresetPlatform = true,
                isStoryOrPrivateHint = isStory,
                loginUrl = "https://m.facebook.com/login/"
            )
        }

        // 4. X / Twitter
        if (host == "x.com" || host.endsWith(".x.com") ||
            host == "twitter.com" || host.endsWith(".twitter.com") ||
            host == "t.co"
        ) {
            return PlatformBrand(
                name = "X",
                primaryColor = Color(0xFF475569),
                secondaryColor = Color(0xFFCBD5E1),
                isPresetPlatform = true,
                isStoryOrPrivateHint = false,
                loginUrl = "https://x.com/i/flow/login"
            )
        }

        // 5. TikTok
        if (host.contains("tiktok.com")) {
            return PlatformBrand(
                name = "TikTok",
                primaryColor = Color(0xFF25F4EE),
                secondaryColor = Color(0xFFFE2C55),
                isPresetPlatform = true,
                isStoryOrPrivateHint = false,
                loginUrl = "https://www.tiktok.com/login"
            )
        }

        // 6. Reddit
        if (host.contains("reddit.com") || host == "redd.it" || host.endsWith(".redd.it")) {
            return PlatformBrand(
                name = "Reddit",
                primaryColor = Color(0xFFFF4500),
                secondaryColor = Color(0xFFFF8717),
                isPresetPlatform = true,
                isStoryOrPrivateHint = false,
                loginUrl = "https://www.reddit.com/login/"
            )
        }

        // 7. Universal Worldwide Auto-Detect (1,000+ other sites)
        val cleanExtractor = formatExtractorName(extractorKey, host)
        val originLogin = if (host.isNotBlank()) "https://$host" else "https://www.instagram.com/accounts/login/"

        return PlatformBrand(
            name = cleanExtractor,
            primaryColor = Color(0xFF3B4BFF),
            secondaryColor = Color(0xFF00D4FF),
            isPresetPlatform = false,
            isStoryOrPrivateHint = path.contains("/stories/") || path.contains("/private/"),
            loginUrl = originLogin
        )
    }

    private fun formatExtractorName(extractorKey: String?, host: String): String {
        val rawExtractor = extractorKey?.trim().orEmpty()
        if (rawExtractor.isNotEmpty() && !rawExtractor.equals("Generic", ignoreCase = true)) {
            val base = rawExtractor
                .replace(Regex("(Vod|Clip|Video|Stream|Playlist|User|Post|Story|Tab)$", RegexOption.IGNORE_CASE), "")
                .ifBlank { rawExtractor }
            val lower = base.lowercase(Locale.US)
            friendlySiteNames[lower]?.let { return it }
            return when (lower) {
                "soundcloud" -> "SoundCloud"
                "bilibili", "bilibilibangumi" -> "Bilibili"
                "linkedin", "linkedinlearning" -> "LinkedIn"
                "youtube", "youtubetab" -> "YouTube"
                else -> base.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            }
        }

        if (host.isNotBlank()) {
            val parts = host.removePrefix("www.").removePrefix("m.").removePrefix("mobile.").split('.')
            val core = when {
                parts.size >= 3 && parts[parts.size - 2].length <= 3 -> parts[parts.size - 3]
                parts.size >= 2 -> parts[parts.size - 2]
                else -> parts.firstOrNull().orEmpty()
            }
            val lower = core.lowercase(Locale.US)
            friendlySiteNames[lower]?.let { return it }
            if (core.isNotBlank()) {
                return core.replaceFirstChar { it.titlecase(Locale.US) }
            }
        }

        return "Web Media"
    }

    private fun parseHost(url: String): String? {
        return runCatching {
            val candidate = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                url
            } else {
                "https://$url"
            }
            URI(candidate).host?.lowercase(Locale.US)?.removePrefix("www.")
        }.getOrNull()
    }

    private fun parsePath(url: String): String {
        return runCatching {
            val candidate = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                url
            } else {
                "https://$url"
            }
            URI(candidate).path.orEmpty()
        }.getOrDefault("")
    }
}

data class VideoQualityOption(
    val height: Int,
    val label: String,
    val sizeBytes: Long? = null,
    val sizeText: String? = null
)

data class AudioBitrateOption(
    val kbps: Int,
    val qualityArg: String,
    val label: String,
    val sizeText: String? = null
)

data class SubtitleTrack(
    val code: String,
    val label: String,
    val isAuto: Boolean
)

data class TranscriptCue(
    val startMs: Long,
    val endMs: Long,
    val timestampLabel: String,
    val text: String
)

enum class CardDownloadState {
    IDLE,
    QUEUED,
    DOWNLOADING,
    COMPLETED
}

data class HistoryEntry(
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val platformName: String,
    val createdAtEpochMs: Long
) {
    fun daysRemaining(nowMs: Long = System.currentTimeMillis()): Int {
        val elapsedMs = (nowMs - createdAtEpochMs).coerceAtLeast(0L)
        val remainingMs = (SEVEN_DAYS_MS - elapsedMs).coerceAtLeast(0L)
        val days = ((remainingMs + DAY_MS - 1L) / DAY_MS).toInt()
        return days.coerceIn(1, 7)
    }

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        return (nowMs - createdAtEpochMs) > SEVEN_DAYS_MS
    }

    companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
        const val SEVEN_DAYS_MS = 7L * DAY_MS
    }
}

data class MediaMetadata(
    val url: String,
    val title: String,
    val uploader: String,
    val durationSeconds: Int,
    val durationText: String,
    val viewCountText: String?,
    val thumbnailUrl: String?,
    val thumbnailResolutionText: String?,
    val extractorKey: String?,
    val platformName: String,
    val videoQualities: List<VideoQualityOption>,
    val audioBitrates: List<AudioBitrateOption>,
    val isPreviewOnly: Boolean = false,
    val mediaWidth: Int = 0,
    val mediaHeight: Int = 0
)

data class SavedItem(
    val id: String,
    val title: String,
    val platform: String,
    val format: SavedFormat,
    val qualityLabel: String,
    val sizeBytes: Long,
    val sizeText: String,
    val thumbnailUrl: String?,
    val contentUri: String,
    val filePath: String?,
    val fileName: String,
    val displayPath: String,
    val mimeType: String,
    val createdAt: Long
)

enum class MediaErrorType {
    DRM_PROTECTED,
    AUTH_REQUIRED,
    INVALID_URL,
    GENERAL
}

class PrismMediaException(
    val type: MediaErrorType,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause)

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return ""
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatViews(rawViewCount: String?): String? {
        val count = rawViewCount?.toLongOrNull() ?: return null
        if (count <= 0L) return null
        return when {
            count >= 1_000_000_000L -> String.format(Locale.US, "%.1fB views", count / 1_000_000_000.0)
            count >= 1_000_000L -> String.format(Locale.US, "%.1fM views", count / 1_000_000.0)
            count >= 1_000L -> String.format(Locale.US, "%.1fK views", count / 1_000.0)
            else -> "$count views"
        }
    }

    fun sanitizeFileName(rawTitle: String, maxLen: Int = 72): String {
        val cleaned = rawTitle
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
        val base = cleaned.ifBlank { "Prism_${System.currentTimeMillis()}" }
        return if (base.length > maxLen) base.take(maxLen).trim() else base
    }
}
