package io.github.tosifbuilds.prism.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.tosifbuilds.prism.data.CookieBridge
import io.github.tosifbuilds.prism.data.MediaStorageHelper
import io.github.tosifbuilds.prism.data.PrismPreferences
import io.github.tosifbuilds.prism.data.PublishedMediaFile
import io.github.tosifbuilds.prism.engine.FastPreviewFetcher
import io.github.tosifbuilds.prism.engine.PrismEngine
import io.github.tosifbuilds.prism.engine.TranscriptParser
import io.github.tosifbuilds.prism.model.AudioBitrateOption
import io.github.tosifbuilds.prism.model.FormatUtils
import io.github.tosifbuilds.prism.model.MainTab
import io.github.tosifbuilds.prism.model.MediaErrorType
import io.github.tosifbuilds.prism.model.MediaMetadata
import io.github.tosifbuilds.prism.model.MediaTab
import io.github.tosifbuilds.prism.model.PlatformBrand
import io.github.tosifbuilds.prism.model.PlatformDetector
import io.github.tosifbuilds.prism.model.PrismMediaException
import io.github.tosifbuilds.prism.model.SavedFilter
import io.github.tosifbuilds.prism.model.SavedFormat
import io.github.tosifbuilds.prism.model.SavedItem
import io.github.tosifbuilds.prism.model.SubtitleTrack
import io.github.tosifbuilds.prism.model.TranscriptCue
import io.github.tosifbuilds.prism.model.VideoQualityOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class PrismUiState(
    val isDarkTheme: Boolean = true,
    val activeMainTab: MainTab = MainTab.PRISM,
    val urlInput: String = "",
    val platformBrand: PlatformBrand = PlatformBrand.DefaultPrism,
    val customPaletteColors: Pair<Color, Color>? = null,

    // Metadata & format controls
    val isFetchingMetadata: Boolean = false,
    val metadata: MediaMetadata? = null,
    val errorMessage: String? = null,
    val errorNeedsCookie: Boolean = false,
    val selectedMediaTab: MediaTab = MediaTab.VIDEO,

    // Video options
    val selectedVideoQuality: VideoQualityOption? = null,
    val includeAudioInVideo: Boolean = true,

    // Audio options
    val selectedAudioBitrate: AudioBitrateOption? = null,
    val embedCoverArtInAudio: Boolean = true,

    // Active download state
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadSpeedLabel: String = "",
    val downloadStatusText: String = "",

    // Transcript (Text tab) state
    val isLoadingTranscript: Boolean = false,
    val transcriptProgress: Float = 0f,
    val transcriptStatusText: String = "Preparing transcript...",
    val transcriptLoadedForUrl: String? = null,
    val transcriptCues: List<TranscriptCue> = emptyList(),
    val availableSubtitleTracks: List<SubtitleTrack> = emptyList(),
    val selectedSubtitleCode: String? = null,
    val transcriptSearchQuery: String = "",
    val showTranscriptTimestamps: Boolean = true,
    val noEmbeddedCaptions: Boolean = false,
    val isOfflineModelReady: Boolean = false,
    val transcriptError: String? = null,

    // Saved tab
    val savedItems: List<SavedItem> = emptyList(),
    val savedFilter: SavedFilter = SavedFilter.ALL,

    // Preferences, SAF Download Folder, Cookie Bridge & More tab
    val autoExtractOnPaste: Boolean = true,
    val customDownloadTreeUri: String? = null,
    val downloadFolderLabel: String = "/Downloads/Prism",
    val hasSavedCookies: Boolean = false,
    val useSessionCookies: Boolean = true,
    val showCookieWebView: Boolean = false,
    val cookieWebViewUrl: String = "https://www.instagram.com/accounts/login/",

    val engineVersion: String? = null,
    val isUpdatingEngine: Boolean = false,
    val snackbarMessage: String? = null
) {
    val primaryAccent: Color
        get() = customPaletteColors?.first ?: platformBrand.primaryColor

    val secondaryAccent: Color
        get() = customPaletteColors?.second ?: platformBrand.secondaryColor

    val isWaveAccelerated: Boolean
        get() = isFetchingMetadata || isDownloading || isLoadingTranscript || isUpdatingEngine

    val shouldShowCookieBar: Boolean
        get() = errorNeedsCookie || (platformBrand.isStoryOrPrivateHint && (!hasSavedCookies || !useSessionCookies))
}

class PrismViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = PrismPreferences(appContext)
    private val engine = PrismEngine(appContext)

    // In-memory LRU cache (last 15 links) for 0ms repeat link loading
    private val metadataCache = object : LinkedHashMap<String, MediaMetadata>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaMetadata>?): Boolean {
            return size > 15
        }
    }

    private val _uiState = MutableStateFlow(
        PrismUiState(
            hasSavedCookies = CookieBridge.hasSavedCookies(appContext),
            isOfflineModelReady = engine.isOfflineModelReady()
        )
    )
    val uiState: StateFlow<PrismUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null
    private var autoPasteDebounceJob: Job? = null
    private var downloadJob: Job? = null
    private var transcriptJob: Job? = null

    @Volatile
    private var activeProcessId: String? = null

    init {
        viewModelScope.launch {
            preferences.settingsFlow.collect { stored ->
                _uiState.update { current ->
                    current.copy(
                        isDarkTheme = stored.isDarkTheme,
                        autoExtractOnPaste = stored.autoExtractOnPaste,
                        useSessionCookies = stored.useSessionCookies,
                        customDownloadTreeUri = stored.customDownloadTreeUri,
                        downloadFolderLabel = stored.customDownloadFolderLabel,
                        savedItems = stored.savedItems,
                        hasSavedCookies = CookieBridge.hasSavedCookies(appContext),
                        isOfflineModelReady = engine.isOfflineModelReady()
                    )
                }
            }
        }

        viewModelScope.launch {
            val ver = engine.getEngineVersion()
            _uiState.update { it.copy(engineVersion = ver) }
        }
    }

    fun selectMainTab(tab: MainTab) {
        _uiState.update { it.copy(activeMainTab = tab) }
    }

    fun toggleTheme() {
        val next = !_uiState.value.isDarkTheme
        _uiState.update { it.copy(isDarkTheme = next) }
        viewModelScope.launch {
            preferences.setDarkTheme(next)
        }
    }

    fun onUrlInputChanged(newText: String, fromExplicitPaste: Boolean = false) {
        val previous = _uiState.value.urlInput
        val extractedUrl = PlatformDetector.extractFirstUrl(newText)
        val effectiveText = if (fromExplicitPaste && extractedUrl != null) extractedUrl else newText
        val detectedBrand = PlatformDetector.detect(effectiveText)

        val urlChanged = effectiveText.trim() != previous.trim()

        _uiState.update { state ->
            state.copy(
                urlInput = effectiveText,
                platformBrand = detectedBrand,
                customPaletteColors = if (urlChanged) null else state.customPaletteColors,
                errorMessage = if (urlChanged) null else state.errorMessage,
                errorNeedsCookie = if (urlChanged) false else state.errorNeedsCookie
            )
        }

        autoPasteDebounceJob?.cancel()
        val candidateUrl = PlatformDetector.extractFirstUrl(effectiveText) ?: return

        val looksLikeKeyboardPaste = !fromExplicitPaste &&
            (effectiveText.length - previous.length) >= 10 &&
            candidateUrl != _uiState.value.metadata?.url

        if (fromExplicitPaste && _uiState.value.autoExtractOnPaste) {
            fetchMetadataForCurrentUrl(candidateUrl)
        } else if (looksLikeKeyboardPaste && _uiState.value.autoExtractOnPaste) {
            autoPasteDebounceJob = viewModelScope.launch {
                delay(280L)
                fetchMetadataForCurrentUrl(candidateUrl)
            }
        }
    }

    fun handleIncomingSharedText(sharedText: String) {
        val url = PlatformDetector.extractFirstUrl(sharedText) ?: sharedText.trim()
        if (url.isBlank()) return
        val brand = PlatformDetector.detect(url)
        _uiState.update {
            it.copy(
                activeMainTab = MainTab.PRISM,
                urlInput = url,
                platformBrand = brand,
                customPaletteColors = null,
                errorMessage = null,
                errorNeedsCookie = false
            )
        }
        fetchMetadataForCurrentUrl(url)
    }

    fun clearUrlInput() {
        autoPasteDebounceJob?.cancel()
        fetchJob?.cancel()
        _uiState.update {
            it.copy(
                urlInput = "",
                platformBrand = PlatformBrand.DefaultPrism,
                customPaletteColors = null,
                isFetchingMetadata = false,
                metadata = null,
                errorMessage = null,
                errorNeedsCookie = false,
                transcriptLoadedForUrl = null,
                transcriptCues = emptyList(),
                availableSubtitleTracks = emptyList(),
                selectedSubtitleCode = null,
                transcriptSearchQuery = "",
                noEmbeddedCaptions = false,
                transcriptError = null
            )
        }
    }

    fun submitCurrentUrl() {
        val raw = _uiState.value.urlInput.trim()
        val url = PlatformDetector.extractFirstUrl(raw) ?: raw
        if (url.isBlank()) {
            postMessage("Paste a video or story link first")
            return
        }
        fetchMetadataForCurrentUrl(url)
    }

    private fun fetchMetadataForCurrentUrl(targetUrl: String) {
        fetchJob?.cancel()
        transcriptJob?.cancel()

        val normalizedKey = targetUrl.trim()

        // 0ms Instant LRU Cache Hit
        val cached = synchronized(metadataCache) { metadataCache[normalizedKey] }
        if (cached != null && !cached.isPreviewOnly) {
            val cachedBrand = PlatformDetector.detect(normalizedKey, cached.extractorKey)
            val defaultVideo = cached.videoQualities.firstOrNull { it.height == 1080 }
                ?: cached.videoQualities.firstOrNull { it.height <= 1080 }
                ?: cached.videoQualities.firstOrNull()
            val defaultAudio = cached.audioBitrates.firstOrNull { it.kbps == 320 }
                ?: cached.audioBitrates.firstOrNull()

            _uiState.update {
                it.copy(
                    isFetchingMetadata = false,
                    metadata = cached,
                    platformBrand = cachedBrand,
                    selectedVideoQuality = defaultVideo,
                    selectedAudioBitrate = defaultAudio,
                    errorMessage = null,
                    errorNeedsCookie = false,
                    transcriptLoadedForUrl = null,
                    transcriptCues = emptyList(),
                    availableSubtitleTracks = emptyList(),
                    selectedSubtitleCode = null,
                    noEmbeddedCaptions = false,
                    transcriptError = null
                )
            }
            if (!cachedBrand.isPresetPlatform && !cached.thumbnailUrl.isNullOrBlank()) {
                viewModelScope.launch {
                    val palette = engine.extractThumbnailPalette(cached.thumbnailUrl)
                    if (palette != null && _uiState.value.metadata?.url == normalizedKey) {
                        _uiState.update { it.copy(customPaletteColors = palette) }
                    }
                }
            }
            if (_uiState.value.selectedMediaTab == MediaTab.TEXT) {
                loadLayer1Transcript(preferredLanguage = null)
            }
            return
        }

        fetchJob = viewModelScope.launch {
            val initialBrand = PlatformDetector.detect(normalizedKey)
            _uiState.update {
                it.copy(
                    isFetchingMetadata = true,
                    platformBrand = initialBrand,
                    customPaletteColors = null,
                    errorMessage = null,
                    errorNeedsCookie = false,
                    metadata = if (it.metadata?.url == normalizedKey) it.metadata else null,
                    transcriptLoadedForUrl = null,
                    transcriptCues = emptyList(),
                    availableSubtitleTracks = emptyList(),
                    selectedSubtitleCode = null,
                    noEmbeddedCaptions = false,
                    transcriptError = null
                )
            }

            // Stage 1: Instant Preview (<800ms) in parallel via oEmbed / OpenGraph
            val previewJob = launch {
                val preview = FastPreviewFetcher.fetchInstantPreview(normalizedKey) ?: return@launch
                val previewBrand = PlatformDetector.detect(normalizedKey, preview.extractorKey)
                var appliedPreview = false
                _uiState.update { state ->
                    // Never overwrite full Stage-2 formats if they already arrived
                    val current = state.metadata
                    if (current != null && current.url == normalizedKey && !current.isPreviewOnly) {
                        state
                    } else {
                        appliedPreview = true
                        state.copy(
                            metadata = preview,
                            platformBrand = previewBrand
                        )
                    }
                }
                if (appliedPreview && !previewBrand.isPresetPlatform && !preview.thumbnailUrl.isNullOrBlank()) {
                    val palette = engine.extractThumbnailPalette(preview.thumbnailUrl)
                    if (palette != null && _uiState.value.metadata?.url == normalizedKey) {
                        _uiState.update { it.copy(customPaletteColors = palette) }
                    }
                }
            }

            // Stage 2: Fast concurrent yt-dlp full format resolution
            try {
                val meta = engine.fetchMetadata(
                    url = normalizedKey,
                    cookieFile = resolveActiveCookieFile()
                )
                previewJob.cancel()

                synchronized(metadataCache) {
                    metadataCache[normalizedKey] = meta
                }

                val refinedBrand = PlatformDetector.detect(normalizedKey, meta.extractorKey)
                val defaultVideo = meta.videoQualities.firstOrNull { it.height == 1080 }
                    ?: meta.videoQualities.firstOrNull { it.height <= 1080 }
                    ?: meta.videoQualities.firstOrNull()
                val defaultAudio = meta.audioBitrates.firstOrNull { it.kbps == 320 }
                    ?: meta.audioBitrates.firstOrNull()

                _uiState.update { state ->
                    state.copy(
                        isFetchingMetadata = false,
                        metadata = meta,
                        platformBrand = refinedBrand,
                        selectedVideoQuality = defaultVideo,
                        selectedAudioBitrate = defaultAudio,
                        errorMessage = null,
                        errorNeedsCookie = false
                    )
                }

                if (!refinedBrand.isPresetPlatform && !meta.thumbnailUrl.isNullOrBlank()) {
                    launch {
                        val extractedPalette = engine.extractThumbnailPalette(meta.thumbnailUrl)
                        if (extractedPalette != null && _uiState.value.metadata?.url == normalizedKey) {
                            _uiState.update { it.copy(customPaletteColors = extractedPalette) }
                        }
                    }
                }

                if (_uiState.value.selectedMediaTab == MediaTab.TEXT) {
                    loadLayer1Transcript(preferredLanguage = null)
                }
            } catch (e: CancellationException) {
                previewJob.cancel()
                _uiState.update { it.copy(isFetchingMetadata = false) }
            } catch (e: PrismMediaException) {
                previewJob.cancel()
                _uiState.update {
                    it.copy(
                        isFetchingMetadata = false,
                        errorMessage = e.message,
                        errorNeedsCookie = e.type == MediaErrorType.AUTH_REQUIRED
                    )
                }
            } catch (e: Exception) {
                previewJob.cancel()
                _uiState.update {
                    it.copy(
                        isFetchingMetadata = false,
                        errorMessage = "Couldn't load media details. Check the link and try again."
                    )
                }
            }
        }
    }

    fun selectMediaTab(tab: MediaTab) {
        _uiState.update { it.copy(selectedMediaTab = tab) }
        val meta = _uiState.value.metadata
        if (tab == MediaTab.TEXT && meta != null && !meta.isPreviewOnly &&
            _uiState.value.transcriptLoadedForUrl != meta.url &&
            !_uiState.value.isLoadingTranscript
        ) {
            loadLayer1Transcript(preferredLanguage = null)
        }
    }

    fun selectVideoQuality(option: VideoQualityOption) {
        _uiState.update { it.copy(selectedVideoQuality = option) }
    }

    fun setIncludeAudioInVideo(include: Boolean) {
        _uiState.update { it.copy(includeAudioInVideo = include) }
    }

    fun selectAudioBitrate(option: AudioBitrateOption) {
        _uiState.update { it.copy(selectedAudioBitrate = option) }
    }

    fun setEmbedCoverArtInAudio(embed: Boolean) {
        _uiState.update { it.copy(embedCoverArtInAudio = embed) }
    }

    fun startPrimaryDownload() {
        val state = _uiState.value
        val meta = state.metadata ?: return
        if (state.isDownloading || meta.isPreviewOnly) return

        when (state.selectedMediaTab) {
            MediaTab.VIDEO -> startVideoDownload(meta)
            MediaTab.AUDIO -> startAudioDownload(meta)
            MediaTab.COVER -> startCoverDownload(meta)
            MediaTab.TEXT -> saveTranscriptTxt()
        }
    }

    private fun startVideoDownload(meta: MediaMetadata) {
        val stateSnapshot = _uiState.value
        val quality = stateSnapshot.selectedVideoQuality ?: meta.videoQualities.firstOrNull()
        val includeAudio = stateSnapshot.includeAudioInVideo
        val customTreeUri = stateSnapshot.customDownloadTreeUri
        val folderLabel = stateSnapshot.downloadFolderLabel
        val pid = "vid_${UUID.randomUUID().toString().take(8)}"
        activeProcessId = pid

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 2f,
                    downloadSpeedLabel = "",
                    downloadStatusText = "Downloading ${quality?.label ?: "video"}..."
                )
            }
            try {
                val published = engine.downloadVideo(
                    url = meta.url,
                    maxHeight = quality?.height ?: 1080,
                    includeAudio = includeAudio,
                    titleHint = meta.title,
                    cookieFile = resolveActiveCookieFile(),
                    customTreeUri = customTreeUri,
                    customFolderLabel = folderLabel,
                    processId = pid,
                    onProgress = { snap ->
                        _uiState.update { state ->
                            val pct = if (snap.percent > 0f) {
                                snap.percent.coerceAtLeast(state.downloadProgress.coerceAtMost(98f))
                            } else {
                                state.downloadProgress
                            }
                            val speed = snap.speedLabel.ifEmpty { state.downloadSpeedLabel }
                            val baseLabel = if (pct >= 99f) {
                                "Finishing MP4..."
                            } else {
                                "Downloading ${quality?.label ?: "video"} • ${pct.toInt()}%"
                            }
                            state.copy(
                                downloadProgress = pct,
                                downloadSpeedLabel = speed,
                                downloadStatusText = baseLabel
                            )
                        }
                    }
                )
                val label = buildString {
                    append(quality?.label ?: "MP4")
                    if (!includeAudio) append(" • Muted")
                }
                recordSavedDownload(meta, SavedFormat.MP4, label, published)
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = 0f,
                        downloadSpeedLabel = "",
                        downloadStatusText = ""
                    )
                }
                postMessage("Saved to $folderLabel")
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(isDownloading = false, downloadProgress = 0f, downloadSpeedLabel = "", downloadStatusText = "")
                }
                postMessage("Download canceled")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isDownloading = false, downloadProgress = 0f, downloadSpeedLabel = "", downloadStatusText = "")
                }
                postMessage(e.message ?: "Download failed")
            } finally {
                if (activeProcessId == pid) activeProcessId = null
            }
        }
    }

    private fun startAudioDownload(meta: MediaMetadata) {
        val stateSnapshot = _uiState.value
        val bitrate = stateSnapshot.selectedAudioBitrate ?: meta.audioBitrates.firstOrNull()
        val embedCover = stateSnapshot.embedCoverArtInAudio
        val customTreeUri = stateSnapshot.customDownloadTreeUri
        val folderLabel = stateSnapshot.downloadFolderLabel
        val pid = "aud_${UUID.randomUUID().toString().take(8)}"
        activeProcessId = pid

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 3f,
                    downloadSpeedLabel = "",
                    downloadStatusText = "Extracting ${bitrate?.label ?: "MP3"}..."
                )
            }
            try {
                val published = engine.downloadAudio(
                    url = meta.url,
                    bitrateKbps = bitrate?.kbps ?: 320,
                    embedCoverArt = embedCover,
                    titleHint = meta.title,
                    cookieFile = resolveActiveCookieFile(),
                    customTreeUri = customTreeUri,
                    customFolderLabel = folderLabel,
                    processId = pid,
                    onProgress = { snap ->
                        _uiState.update { state ->
                            val pct = if (snap.percent > 0f) {
                                snap.percent.coerceAtLeast(state.downloadProgress.coerceAtMost(98f))
                            } else {
                                state.downloadProgress
                            }
                            val speed = snap.speedLabel.ifEmpty { state.downloadSpeedLabel }
                            val baseLabel = if (pct >= 98f) {
                                "Encoding MP3..."
                            } else {
                                "Extracting ${bitrate?.label ?: "MP3"} • ${pct.toInt()}%"
                            }
                            state.copy(
                                downloadProgress = pct,
                                downloadSpeedLabel = speed,
                                downloadStatusText = baseLabel
                            )
                        }
                    }
                )
                recordSavedDownload(meta, SavedFormat.MP3, bitrate?.label ?: "320 kbps", published)
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = 0f,
                        downloadSpeedLabel = "",
                        downloadStatusText = ""
                    )
                }
                postMessage("Saved MP3 to $folderLabel")
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(isDownloading = false, downloadProgress = 0f, downloadSpeedLabel = "", downloadStatusText = "")
                }
                postMessage("Canceled")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isDownloading = false, downloadProgress = 0f, downloadSpeedLabel = "", downloadStatusText = "")
                }
                postMessage(e.message ?: "Audio extraction failed")
            } finally {
                if (activeProcessId == pid) activeProcessId = null
            }
        }
    }

    fun startCoverDownload(meta: MediaMetadata? = _uiState.value.metadata) {
        val currentMeta = meta ?: return
        val thumbUrl = currentMeta.thumbnailUrl
        if (thumbUrl.isNullOrBlank()) {
            postMessage("No cover image available for this link")
            return
        }

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 45f,
                    downloadSpeedLabel = "",
                    downloadStatusText = "Saving HD cover..."
                )
            }
            try {
                val published = engine.downloadCover(
                    thumbnailUrl = thumbUrl,
                    titleHint = currentMeta.title
                )
                recordSavedDownload(
                    meta = currentMeta,
                    format = SavedFormat.COVER,
                    qualityLabel = currentMeta.thumbnailResolutionText ?: "HD Cover",
                    published = published
                )
                _uiState.update {
                    it.copy(isDownloading = false, downloadProgress = 0f, downloadSpeedLabel = "", downloadStatusText = "")
                }
                postMessage("Saved cover to /Pictures/Prism")
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(isDownloading = false, downloadProgress = 0f, downloadSpeedLabel = "", downloadStatusText = "")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isDownloading = false, downloadProgress = 0f, downloadSpeedLabel = "", downloadStatusText = "")
                }
                postMessage(e.message ?: "Couldn't save cover")
            }
        }
    }

    fun cancelActiveTask() {
        val pid = activeProcessId
        if (pid != null) {
            engine.cancelProcess(pid)
            activeProcessId = null
        }
        downloadJob?.cancel()
        transcriptJob?.cancel()
        fetchJob?.cancel()

        _uiState.update {
            it.copy(
                isDownloading = false,
                isFetchingMetadata = false,
                isLoadingTranscript = false,
                downloadProgress = 0f,
                downloadSpeedLabel = "",
                transcriptProgress = 0f,
                transcriptStatusText = "Preparing transcript...",
                downloadStatusText = ""
            )
        }
    }

    fun loadLayer1Transcript(preferredLanguage: String? = null) {
        val meta = _uiState.value.metadata ?: return
        val pid = "sub_${UUID.randomUUID().toString().take(8)}"
        activeProcessId = pid

        transcriptJob?.cancel()
        transcriptJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingTranscript = true,
                    transcriptProgress = 18f,
                    transcriptStatusText = "Checking built-in captions...",
                    transcriptError = null,
                    noEmbeddedCaptions = false,
                    selectedSubtitleCode = preferredLanguage ?: it.selectedSubtitleCode,
                    isOfflineModelReady = engine.isOfflineModelReady()
                )
            }
            try {
                val result = engine.fetchLayer1Transcript(
                    url = meta.url,
                    preferredLanguageCode = preferredLanguage,
                    cookieFile = resolveActiveCookieFile(),
                    processId = pid
                )
                _uiState.update { state ->
                    state.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        transcriptLoadedForUrl = meta.url,
                        transcriptCues = result.cues,
                        availableSubtitleTracks = result.availableTracks.ifEmpty { state.availableSubtitleTracks },
                        selectedSubtitleCode = result.activeLanguageCode ?: preferredLanguage,
                        noEmbeddedCaptions = result.cues.isEmpty(),
                        transcriptError = null,
                        isOfflineModelReady = engine.isOfflineModelReady()
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(isLoadingTranscript = false, transcriptProgress = 0f)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        transcriptLoadedForUrl = meta.url,
                        noEmbeddedCaptions = it.transcriptCues.isEmpty(),
                        transcriptError = e.message,
                        isOfflineModelReady = engine.isOfflineModelReady()
                    )
                }
            } finally {
                if (activeProcessId == pid) activeProcessId = null
            }
        }
    }

    fun generateOfflineTranscript() {
        val meta = _uiState.value.metadata ?: return
        val pid = "vosk_${UUID.randomUUID().toString().take(8)}"
        activeProcessId = pid

        transcriptJob?.cancel()
        transcriptJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingTranscript = true,
                    transcriptProgress = 2f,
                    transcriptStatusText = if (engine.isOfflineModelReady()) {
                        "Extracting audio..."
                    } else {
                        "Downloading offline speech pack..."
                    },
                    transcriptError = null
                )
            }
            try {
                val cues = engine.transcribeOfflineWithVosk(
                    url = meta.url,
                    cookieFile = resolveActiveCookieFile(),
                    processId = pid,
                    onStatus = { pct, label ->
                        _uiState.update { s ->
                            s.copy(
                                transcriptProgress = pct.coerceIn(0f, 100f),
                                transcriptStatusText = label
                            )
                        }
                    }
                )
                _uiState.update {
                    it.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        transcriptLoadedForUrl = meta.url,
                        transcriptCues = cues,
                        noEmbeddedCaptions = cues.isEmpty(),
                        isOfflineModelReady = engine.isOfflineModelReady(),
                        transcriptError = if (cues.isEmpty()) "No clear speech detected in this clip." else null
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(isLoadingTranscript = false, transcriptProgress = 0f)
                }
                postMessage("Canceled")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        isOfflineModelReady = engine.isOfflineModelReady(),
                        transcriptError = e.message ?: "Offline transcription failed."
                    )
                }
            } finally {
                if (activeProcessId == pid) activeProcessId = null
            }
        }
    }

    fun updateTranscriptSearch(query: String) {
        _uiState.update { it.copy(transcriptSearchQuery = query) }
    }

    fun toggleTranscriptTimestamps() {
        _uiState.update { it.copy(showTranscriptTimestamps = !it.showTranscriptTimestamps) }
    }

    fun saveTranscriptTxt() {
        val state = _uiState.value
        val meta = state.metadata ?: return
        if (state.transcriptCues.isEmpty()) return

        viewModelScope.launch {
            runCatching {
                val content = TranscriptParser.toPlainText(
                    state.transcriptCues,
                    state.showTranscriptTimestamps
                )
                val fileName = "${FormatUtils.sanitizeFileName(meta.title)}.txt"
                val published = MediaStorageHelper.saveTextToDownloads(
                    context = appContext,
                    desiredFileName = fileName,
                    mimeType = "text/plain",
                    textContent = content,
                    customTreeUri = state.customDownloadTreeUri,
                    customFolderLabel = state.downloadFolderLabel
                )
                recordSavedDownload(meta, SavedFormat.TEXT, "TXT", published)
                postMessage("Saved TXT to ${state.downloadFolderLabel}")
            }.onFailure {
                postMessage("Couldn't save TXT file")
            }
        }
    }

    fun saveTranscriptSrt() {
        val state = _uiState.value
        val meta = state.metadata ?: return
        if (state.transcriptCues.isEmpty()) return

        viewModelScope.launch {
            runCatching {
                val srtContent = TranscriptParser.toSrt(state.transcriptCues)
                val fileName = "${FormatUtils.sanitizeFileName(meta.title)}.srt"
                val published = MediaStorageHelper.saveTextToDownloads(
                    context = appContext,
                    desiredFileName = fileName,
                    mimeType = "application/x-subrip",
                    textContent = srtContent,
                    customTreeUri = state.customDownloadTreeUri,
                    customFolderLabel = state.downloadFolderLabel
                )
                recordSavedDownload(meta, SavedFormat.TEXT, "SRT", published)
                postMessage("Saved SRT to ${state.downloadFolderLabel}")
            }.onFailure {
                postMessage("Couldn't save SRT file")
            }
        }
    }

    // SAF Download Folder settings
    fun setCustomDownloadFolder(treeUri: Uri) {
        val label = MediaStorageHelper.formatTreeUriLabel(treeUri)
        viewModelScope.launch {
            preferences.setCustomDownloadFolder(treeUri.toString(), label)
            postMessage("Saving downloads to $label")
        }
    }

    fun resetDownloadFolder() {
        viewModelScope.launch {
            preferences.setCustomDownloadFolder(null, null)
            postMessage("Reset to /Downloads/Prism")
        }
    }

    // Saved tab actions
    fun setSavedFilter(filter: SavedFilter) {
        _uiState.update { it.copy(savedFilter = filter) }
    }

    fun openSaved(context: Context, item: SavedItem) {
        val ok = MediaStorageHelper.openSavedItem(context, item)
        if (!ok) {
            postMessage("File is no longer available on storage")
        }
    }

    fun shareSaved(context: Context, item: SavedItem) {
        val ok = MediaStorageHelper.shareSavedItem(context, item)
        if (!ok) {
            postMessage("Unable to share this file")
        }
    }

    fun deleteSaved(item: SavedItem) {
        viewModelScope.launch {
            MediaStorageHelper.deleteSavedItemFile(appContext, item)
            preferences.removeSavedItem(item.id)
            postMessage("Removed ${item.fileName}")
        }
    }

    // Cookie Bridge actions
    fun openCookieConnectDialog(customLoginUrl: String? = null) {
        val target = customLoginUrl ?: _uiState.value.platformBrand.loginUrl
        _uiState.update {
            it.copy(
                showCookieWebView = true,
                cookieWebViewUrl = target
            )
        }
    }

    fun dismissCookieConnectDialog() {
        _uiState.update { it.copy(showCookieWebView = false) }
    }

    fun saveCookiesFromWebView(visitedUrls: Set<String>) {
        viewModelScope.launch {
            val count = CookieBridge.exportWebViewCookies(appContext, visitedUrls)
            val hasFile = CookieBridge.hasSavedCookies(appContext)
            preferences.setUseSessionCookies(true)
            _uiState.update {
                it.copy(
                    showCookieWebView = false,
                    hasSavedCookies = hasFile,
                    useSessionCookies = true,
                    errorNeedsCookie = false
                )
            }
            if (count > 0) {
                postMessage("Session connected")
                val pendingUrl = PlatformDetector.extractFirstUrl(_uiState.value.urlInput)
                if (pendingUrl != null && (_uiState.value.metadata == null || _uiState.value.metadata?.isPreviewOnly == true)) {
                    fetchMetadataForCurrentUrl(pendingUrl)
                }
            } else {
                postMessage("Sign in first to connect a session")
            }
        }
    }

    fun clearLocalCookies() {
        viewModelScope.launch {
            CookieBridge.clearCookies(appContext)
            _uiState.update {
                it.copy(hasSavedCookies = false)
            }
            postMessage("Session cleared")
        }
    }

    // More tab settings
    fun setAutoExtractOnPaste(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoExtractOnPaste(enabled)
        }
    }

    fun updateExtractionEngine() {
        if (_uiState.value.isUpdatingEngine) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingEngine = true) }
            val (_, message) = engine.updateEngine()
            val refreshedVersion = engine.getEngineVersion()
            _uiState.update {
                it.copy(
                    isUpdatingEngine = false,
                    engineVersion = refreshedVersion ?: it.engineVersion
                )
            }
            postMessage(message)
        }
    }

    fun postMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun resolveActiveCookieFile(): File? {
        val state = _uiState.value
        if (!state.useSessionCookies) return null
        val file = CookieBridge.getCookieFile(appContext)
        return file.takeIf { it.exists() && it.length() > 48L }
    }

    private suspend fun recordSavedDownload(
        meta: MediaMetadata,
        format: SavedFormat,
        qualityLabel: String,
        published: PublishedMediaFile
    ) {
        val saved = SavedItem(
            id = UUID.randomUUID().toString(),
            title = meta.title,
            platform = meta.platformName,
            format = format,
            qualityLabel = qualityLabel,
            sizeBytes = published.sizeBytes,
            sizeText = FormatUtils.formatBytes(published.sizeBytes),
            thumbnailUrl = meta.thumbnailUrl,
            contentUri = published.contentUri,
            filePath = published.filePath,
            fileName = published.fileName,
            displayPath = published.displayPath,
            mimeType = published.mimeType,
            createdAt = System.currentTimeMillis()
        )
        preferences.addSavedItem(saved)
    }

    companion object {
        fun filterCues(cues: List<TranscriptCue>, query: String): List<TranscriptCue> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return cues
            return cues.filter {
                it.text.contains(trimmed, ignoreCase = true) ||
                    it.timestampLabel.contains(trimmed, ignoreCase = true)
            }
        }
    }
}
