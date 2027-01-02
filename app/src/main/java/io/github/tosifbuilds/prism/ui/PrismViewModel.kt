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
import io.github.tosifbuilds.prism.engine.LocalMediaTranscriber
import io.github.tosifbuilds.prism.engine.PrismEngine
import io.github.tosifbuilds.prism.engine.TranscriptParser
import io.github.tosifbuilds.prism.model.AudioBitrateOption
import io.github.tosifbuilds.prism.model.CardDownloadState
import io.github.tosifbuilds.prism.model.FormatUtils
import io.github.tosifbuilds.prism.model.HistoryEntry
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
import io.github.tosifbuilds.prism.service.DownloadServiceController
import io.github.tosifbuilds.prism.service.DownloadTaskSpec
import io.github.tosifbuilds.prism.service.TransferTerminalEvent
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

data class LinkCardState(
    val id: String = UUID.randomUUID().toString(),
    val urlInput: String = "",
    val isLocalFile: Boolean = false,
    val localUri: String? = null,
    val audioPreviewUri: String? = null,
    val isResolvingAudioPreview: Boolean = false,
    val detectedLanguageLabel: String? = null,

    val platformBrand: PlatformBrand = PlatformBrand.DefaultPrism,
    val customPaletteColors: Pair<Color, Color>? = null,

    val isFetchingMetadata: Boolean = false,
    val metadata: MediaMetadata? = null,
    val errorMessage: String? = null,
    val errorNeedsCookie: Boolean = false,
    val selectedMediaTab: MediaTab = MediaTab.VIDEO,
    val isExpanded: Boolean = true,

    val selectedVideoQuality: VideoQualityOption? = null,
    val includeAudioInVideo: Boolean = true,

    val selectedAudioBitrate: AudioBitrateOption? = null,
    val embedCoverArtInAudio: Boolean = true,

    val downloadState: CardDownloadState = CardDownloadState.IDLE,
    val downloadProgress: Float = 0f,
    val downloadSpeedLabel: String = "",
    val downloadStatusText: String = "",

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
    val transcriptError: String? = null
) {
    val availableTabs: List<MediaTab>
        get() = if (isLocalFile) listOf(MediaTab.AUDIO, MediaTab.TEXT) else MediaTab.entries

    val isBlankIdle: Boolean
        get() = !isLocalFile && urlInput.isBlank() && metadata == null && !isFetchingMetadata && errorMessage == null

    val primaryAccent: Color
        get() = customPaletteColors?.first ?: platformBrand.primaryColor

    val secondaryAccent: Color
        get() = customPaletteColors?.second ?: platformBrand.secondaryColor

    val isDownloading: Boolean
        get() = downloadState == CardDownloadState.DOWNLOADING

    val isQueued: Boolean
        get() = downloadState == CardDownloadState.QUEUED

    val shouldShowCookieBar: Boolean
        get() = !isLocalFile && (errorNeedsCookie || platformBrand.isStoryOrPrivateHint)
}

data class LightboxCoverData(
    val thumbnailUrl: String,
    val title: String,
    val resolutionLabel: String,
    val platformName: String,
    val sourceMetadata: MediaMetadata
)

data class PrismUiState(
    val isDarkTheme: Boolean = true,
    val activeMainTab: MainTab = MainTab.PRISM,

    // Unified multi-link & local media cards (newest ALWAYS prepended at index 0)
    val cards: List<LinkCardState> = listOf(LinkCardState()),
    val activeCardId: String = "",
    val scrollToTopNonce: Int = 0,

    // History Drawer (7-day auto-expiry + selective swipe/tap delete)
    val historyEntries: List<HistoryEntry> = emptyList(),

    // Fullscreen Cover Lightbox
    val lightboxCover: LightboxCoverData? = null,

    // Saved tab
    val savedItems: List<SavedItem> = emptyList(),
    val savedFilter: SavedFilter = SavedFilter.ALL,

    // Preferences & Cookie Bridge & More tab
    val autoExtractOnPaste: Boolean = true,
    val customDownloadTreeUri: String? = null,
    val downloadFolderLabel: String = "/Downloads/Prism",
    val hasSavedCookies: Boolean = false,
    val useSessionCookies: Boolean = true,
    val showCookieWebView: Boolean = false,
    val cookieWebViewUrl: String = "https://www.instagram.com/accounts/login/",
    val isOfflineModelReady: Boolean = false,

    val engineVersion: String? = null,
    val isUpdatingEngine: Boolean = false,
    val snackbarMessage: String? = null
) {
    val activeCard: LinkCardState
        get() = cards.firstOrNull { it.id == activeCardId } ?: cards.first()

    val primaryAccent: Color
        get() = activeCard.primaryAccent

    val secondaryAccent: Color
        get() = activeCard.secondaryAccent

    val isWaveAccelerated: Boolean
        get() = cards.any { it.isFetchingMetadata || it.isDownloading || it.isLoadingTranscript } ||
            isUpdatingEngine

    val canAddAnotherLink: Boolean
        get() = cards.size < 6 &&
            cards.firstOrNull { !it.isLocalFile }?.let {
                PlatformDetector.extractFirstUrl(it.urlInput) != null
            } ?: true

    val activeDownloadCount: Int
        get() = cards.count { it.downloadState == CardDownloadState.DOWNLOADING }

    val queuedDownloadCount: Int
        get() = cards.count { it.downloadState == CardDownloadState.QUEUED }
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

    private val initialCard = LinkCardState()
    private val _uiState = MutableStateFlow(
        PrismUiState(
            cards = listOf(initialCard),
            activeCardId = initialCard.id,
            hasSavedCookies = CookieBridge.hasSavedCookies(appContext),
            isOfflineModelReady = engine.isOfflineModelReady()
        )
    )
    val uiState: StateFlow<PrismUiState> = _uiState.asStateFlow()

    // Per-card async job trackers (downloads live inside PrismDownloadService)
    private val fetchJobs = HashMap<String, Job>()
    private val debounceJobs = HashMap<String, Job>()
    private val transcriptJobs = HashMap<String, Job>()
    private val transcriptProcessIds = HashMap<String, String>()
    private val localTranscriptJobIds = HashMap<String, String>()
    private val audioPreviewJobs = HashMap<String, Job>()

    init {
        viewModelScope.launch {
            preferences.purgeExpiredHistory()
        }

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
                        historyEntries = stored.historyEntries,
                        hasSavedCookies = CookieBridge.hasSavedCookies(appContext),
                        isOfflineModelReady = engine.isOfflineModelReady()
                    )
                }
            }
        }

        // Observe live download progress from PrismDownloadService
        viewModelScope.launch {
            DownloadServiceController.progressFlow.collect { progressMap ->
                _uiState.update { state ->
                    val updated = state.cards.map { card ->
                        val p = progressMap[card.id]
                        if (p != null) {
                            card.copy(
                                downloadState = p.state,
                                downloadProgress = p.progress,
                                downloadSpeedLabel = p.speedLabel,
                                downloadStatusText = p.statusText
                            )
                        } else {
                            card
                        }
                    }
                    state.copy(cards = updated)
                }
            }
        }

        // Observe completion / failure / cancel events from PrismDownloadService
        viewModelScope.launch {
            DownloadServiceController.eventsFlow.collect { event ->
                when (event) {
                    is TransferTerminalEvent.Completed -> {
                        recordSavedDownload(
                            meta = event.metadata,
                            format = event.format,
                            qualityLabel = event.qualityLabel,
                            published = event.published
                        )
                        updateCard(event.cardId) { card ->
                            card.copy(
                                downloadState = CardDownloadState.COMPLETED,
                                downloadProgress = 100f,
                                downloadSpeedLabel = "",
                                downloadStatusText = "Saved",
                                audioPreviewUri = if (event.format == SavedFormat.MP3 || event.format == SavedFormat.MP4) {
                                    event.published.contentUri
                                } else {
                                    card.audioPreviewUri
                                }
                            )
                        }
                        val label = when (event.format) {
                            SavedFormat.MP3 -> "Saved MP3 to ${event.folderLabel}"
                            else -> "Saved to ${event.folderLabel}"
                        }
                        postMessage(label)
                    }

                    is TransferTerminalEvent.Failed -> {
                        updateCard(event.cardId) {
                            it.copy(
                                downloadState = CardDownloadState.IDLE,
                                downloadProgress = 0f,
                                downloadSpeedLabel = "",
                                downloadStatusText = ""
                            )
                        }
                        postMessage(event.message)
                    }

                    is TransferTerminalEvent.Canceled -> {
                        updateCard(event.cardId) {
                            it.copy(
                                downloadState = CardDownloadState.IDLE,
                                downloadProgress = 0f,
                                downloadSpeedLabel = "",
                                downloadStatusText = ""
                            )
                        }
                        postMessage("Canceled")
                    }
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

    fun focusCard(cardId: String, toggleExpandIfSame: Boolean = false) {
        _uiState.update { state ->
            val updated = state.cards.map { card ->
                if (card.id == cardId) {
                    val nextExpanded = if (toggleExpandIfSame && card.metadata != null) {
                        !card.isExpanded
                    } else {
                        true
                    }
                    card.copy(isExpanded = nextExpanded)
                } else {
                    card
                }
            }
            state.copy(cards = updated, activeCardId = cardId)
        }
    }

    /**
     * Always prepends new link input rows at index 0 (top-stack continuity).
     */
    fun addAnotherLinkRow() {
        val current = _uiState.value.cards
        if (current.size >= MAX_ACTIVE_LINKS) {
            postMessage("Up to $MAX_ACTIVE_LINKS active items at once")
            return
        }
        val newCard = LinkCardState(isExpanded = true)
        _uiState.update { state ->
            state.copy(
                cards = listOf(newCard) + state.cards,
                activeCardId = newCard.id,
                scrollToTopNonce = state.scrollToTopNonce + 1
            )
        }
    }

    fun removeOrClearCard(cardId: String) {
        fetchJobs.remove(cardId)?.cancel()
        debounceJobs.remove(cardId)?.cancel()
        audioPreviewJobs.remove(cardId)?.cancel()
        transcriptJobs.remove(cardId)?.cancel()
        transcriptProcessIds.remove(cardId)?.let { engine.cancelProcess(it) }
        localTranscriptJobIds.remove(cardId)?.let { LocalMediaTranscriber.cancelJob(it) }
        DownloadServiceController.cancel(appContext, cardId, silent = true)

        _uiState.update { state ->
            if (state.cards.size <= 1) {
                val resetCard = LinkCardState()
                state.copy(
                    cards = listOf(resetCard),
                    activeCardId = resetCard.id
                )
            } else {
                val remaining = state.cards.filterNot { it.id == cardId }
                val nextActive = if (state.activeCardId == cardId) remaining.first().id else state.activeCardId
                state.copy(
                    cards = remaining,
                    activeCardId = nextActive
                )
            }
        }
    }

    fun onCardUrlChanged(cardId: String, newText: String, fromExplicitPaste: Boolean = false) {
        val currentCard = findCard(cardId) ?: return
        val previous = currentCard.urlInput
        val extractedUrl = PlatformDetector.extractFirstUrl(newText)
        val effectiveText = if (fromExplicitPaste && extractedUrl != null) extractedUrl else newText
        val detectedBrand = PlatformDetector.detect(effectiveText)
        val urlChanged = effectiveText.trim() != previous.trim()

        updateCard(cardId) { card ->
            card.copy(
                urlInput = effectiveText,
                platformBrand = detectedBrand,
                customPaletteColors = if (urlChanged) null else card.customPaletteColors,
                errorMessage = if (urlChanged) null else card.errorMessage,
                errorNeedsCookie = if (urlChanged) false else card.errorNeedsCookie,
                audioPreviewUri = if (urlChanged) null else card.audioPreviewUri,
                detectedLanguageLabel = if (urlChanged) null else card.detectedLanguageLabel,
                isExpanded = true
            )
        }
        _uiState.update { it.copy(activeCardId = cardId) }

        debounceJobs.remove(cardId)?.cancel()
        val candidateUrl = PlatformDetector.extractFirstUrl(effectiveText) ?: return

        val looksLikeKeyboardPaste = !fromExplicitPaste &&
            (effectiveText.length - previous.length) >= 10 &&
            candidateUrl != currentCard.metadata?.url

        if (fromExplicitPaste && _uiState.value.autoExtractOnPaste) {
            fetchMetadataForCard(cardId, candidateUrl)
        } else if (looksLikeKeyboardPaste && _uiState.value.autoExtractOnPaste) {
            debounceJobs[cardId] = viewModelScope.launch {
                delay(280L)
                fetchMetadataForCard(cardId, candidateUrl)
            }
        }
    }

    fun submitCardUrl(cardId: String) {
        val card = findCard(cardId) ?: return
        val raw = card.urlInput.trim()
        val url = PlatformDetector.extractFirstUrl(raw) ?: raw
        if (url.isBlank()) {
            postMessage("Paste a video or story link first")
            return
        }
        _uiState.update { it.copy(activeCardId = cardId) }
        fetchMetadataForCard(cardId, url)
    }

    fun handleIncomingSharedText(sharedText: String) {
        val url = PlatformDetector.extractFirstUrl(sharedText) ?: sharedText.trim()
        if (url.isBlank()) return
        loadUrlIntoWorkspace(url)
    }

    fun loadHistoryEntry(entry: HistoryEntry) {
        loadUrlIntoWorkspace(entry.url)
    }

    /**
     * Always moves/prepends loaded URLs (share intent, history tap) to index 0 (top).
     */
    private fun loadUrlIntoWorkspace(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) return

        val existing = _uiState.value.cards.firstOrNull { !it.isLocalFile && it.urlInput.trim() == clean }
        if (existing != null) {
            val movedToTop = listOf(existing.copy(isExpanded = true)) +
                _uiState.value.cards.filterNot { it.id == existing.id }
            _uiState.update {
                it.copy(
                    activeMainTab = MainTab.PRISM,
                    cards = movedToTop,
                    activeCardId = existing.id,
                    scrollToTopNonce = it.scrollToTopNonce + 1
                )
            }
            if (existing.metadata == null && !existing.isFetchingMetadata) {
                fetchMetadataForCard(existing.id, clean)
            }
            return
        }

        val currentCards = _uiState.value.cards
        val blankCard = currentCards.firstOrNull { it.isBlankIdle }
        val targetCardId: String
        if (blankCard != null) {
            targetCardId = blankCard.id
            val updated = blankCard.copy(
                urlInput = clean,
                platformBrand = PlatformDetector.detect(clean),
                customPaletteColors = null,
                errorMessage = null,
                errorNeedsCookie = false,
                isExpanded = true
            )
            val reordered = listOf(updated) + currentCards.filterNot { it.id == targetCardId }
            _uiState.update {
                it.copy(
                    activeMainTab = MainTab.PRISM,
                    cards = reordered,
                    activeCardId = targetCardId,
                    scrollToTopNonce = it.scrollToTopNonce + 1
                )
            }
        } else {
            val newCard = LinkCardState(
                urlInput = clean,
                platformBrand = PlatformDetector.detect(clean),
                isExpanded = true
            )
            targetCardId = newCard.id
            val droppedLast = if (currentCards.size >= MAX_ACTIVE_LINKS) {
                val dropped = currentCards.last()
                DownloadServiceController.cancel(appContext, dropped.id, silent = true)
                currentCards.dropLast(1)
            } else {
                currentCards
            }
            _uiState.update {
                it.copy(
                    activeMainTab = MainTab.PRISM,
                    cards = listOf(newCard) + droppedLast,
                    activeCardId = targetCardId,
                    scrollToTopNonce = it.scrollToTopNonce + 1
                )
            }
        }

        fetchMetadataForCard(targetCardId, clean)
    }

    /**
     * Unified Local Video/Audio Card: prepends at index 0, inspects via zero-copy FD,
     * extracts frame thumbnail & palette, and starts multilingual Whisper transcription.
     */
    fun onLocalMediaPicked(uri: Uri) {
        val uriStr = uri.toString()
        val existing = _uiState.value.cards.firstOrNull { it.isLocalFile && it.localUri == uriStr }
        if (existing != null) {
            _uiState.update { state ->
                state.copy(
                    activeMainTab = MainTab.PRISM,
                    cards = listOf(existing.copy(isExpanded = true)) + state.cards.filterNot { it.id == existing.id },
                    activeCardId = existing.id,
                    scrollToTopNonce = state.scrollToTopNonce + 1
                )
            }
            return
        }

        val initialName = LocalMediaTranscriber.resolveDisplayName(appContext, uri)
        val localCard = LinkCardState(
            urlInput = uriStr,
            isLocalFile = true,
            localUri = uriStr,
            audioPreviewUri = uriStr,
            platformBrand = PlatformBrand(
                name = "Local File",
                primaryColor = Color(0xFF3B4BFF),
                secondaryColor = Color(0xFF00D4FF),
                isPresetPlatform = false
            ),
            isFetchingMetadata = true,
            selectedMediaTab = MediaTab.TEXT,
            isExpanded = true,
            metadata = MediaMetadata(
                url = uriStr,
                title = initialName.substringBeforeLast('.').ifBlank { initialName },
                uploader = "On-device media",
                durationSeconds = 0,
                durationText = "",
                viewCountText = null,
                thumbnailUrl = null,
                thumbnailResolutionText = null,
                extractorKey = "local",
                platformName = "Local File",
                videoQualities = emptyList(),
                audioBitrates = listOf(320, 192, 128).map {
                    AudioBitrateOption(it, "${it}K", "$it kbps")
                },
                isPreviewOnly = true
            )
        )

        _uiState.update { state ->
            val trimmed = state.cards.filterNot { it.isBlankIdle }
            val capped = if (trimmed.size >= MAX_ACTIVE_LINKS) {
                val dropped = trimmed.last()
                DownloadServiceController.cancel(appContext, dropped.id, silent = true)
                trimmed.dropLast(1)
            } else {
                trimmed
            }
            state.copy(
                activeMainTab = MainTab.PRISM,
                cards = listOf(localCard) + capped,
                activeCardId = localCard.id,
                scrollToTopNonce = state.scrollToTopNonce + 1
            )
        }

        fetchJobs[localCard.id] = viewModelScope.launch {
            try {
                val inspected = LocalMediaTranscriber.inspectLocalMedia(appContext, uri)
                val defaultAudio = inspected.audioBitrates.firstOrNull { it.kbps == 320 }
                    ?: inspected.audioBitrates.firstOrNull()
                updateCard(localCard.id) { card ->
                    card.copy(
                        isFetchingMetadata = false,
                        metadata = inspected,
                        selectedAudioBitrate = defaultAudio
                    )
                }

                if (!inspected.thumbnailUrl.isNullOrBlank()) {
                    launch {
                        val palette = engine.extractThumbnailPalette(inspected.thumbnailUrl)
                        if (palette != null) {
                            updateCard(localCard.id) { it.copy(customPaletteColors = palette) }
                        }
                    }
                }

                // Auto-start multilingual Whisper offline transcription on the Text tab
                if (findCard(localCard.id)?.selectedMediaTab == MediaTab.TEXT) {
                    generateCardOfflineTranscript(localCard.id)
                }
            } catch (e: CancellationException) {
                updateCard(localCard.id) { it.copy(isFetchingMetadata = false) }
            } catch (e: Exception) {
                updateCard(localCard.id) {
                    it.copy(
                        isFetchingMetadata = false,
                        errorMessage = e.message ?: "Couldn't inspect the selected file."
                    )
                }
            } finally {
                fetchJobs.remove(localCard.id)
            }
        }
    }

    private fun fetchMetadataForCard(cardId: String, targetUrl: String) {
        fetchJobs.remove(cardId)?.cancel()
        transcriptJobs.remove(cardId)?.cancel()

        val normalizedKey = targetUrl.trim()
        val initialBrand = PlatformDetector.detect(normalizedKey)

        viewModelScope.launch {
            preferences.upsertHistoryEntry(
                HistoryEntry(
                    url = normalizedKey,
                    title = initialBrand.name,
                    thumbnailUrl = null,
                    platformName = initialBrand.name,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            )
        }

        // 0ms LRU Cache Hit
        val cached = synchronized(metadataCache) { metadataCache[normalizedKey] }
        if (cached != null && !cached.isPreviewOnly) {
            val cachedBrand = PlatformDetector.detect(normalizedKey, cached.extractorKey)
            val defaultVideo = cached.videoQualities.firstOrNull { it.height == 1080 }
                ?: cached.videoQualities.firstOrNull { it.height <= 1080 }
                ?: cached.videoQualities.firstOrNull()
            val defaultAudio = cached.audioBitrates.firstOrNull { it.kbps == 320 }
                ?: cached.audioBitrates.firstOrNull()

            updateCard(cardId) { card ->
                card.copy(
                    isFetchingMetadata = false,
                    metadata = cached,
                    platformBrand = cachedBrand,
                    selectedVideoQuality = defaultVideo,
                    selectedAudioBitrate = defaultAudio,
                    errorMessage = null,
                    errorNeedsCookie = false,
                    isExpanded = true,
                    transcriptLoadedForUrl = null,
                    transcriptCues = emptyList(),
                    availableSubtitleTracks = emptyList(),
                    selectedSubtitleCode = null,
                    detectedLanguageLabel = null,
                    noEmbeddedCaptions = false,
                    transcriptError = null
                )
            }

            viewModelScope.launch {
                preferences.upsertHistoryEntry(
                    HistoryEntry(
                        url = normalizedKey,
                        title = cached.title,
                        thumbnailUrl = cached.thumbnailUrl,
                        platformName = cached.platformName,
                        createdAtEpochMs = System.currentTimeMillis()
                    )
                )
            }

            if (!cachedBrand.isPresetPlatform && !cached.thumbnailUrl.isNullOrBlank()) {
                viewModelScope.launch {
                    val palette = engine.extractThumbnailPalette(cached.thumbnailUrl)
                    if (palette != null && findCard(cardId)?.metadata?.url == cached.url) {
                        updateCard(cardId) { it.copy(customPaletteColors = palette) }
                    }
                }
            }
            if (findCard(cardId)?.selectedMediaTab == MediaTab.TEXT) {
                loadLayer1Transcript(cardId, preferredLanguage = null)
            }
            return
        }

        fetchJobs[cardId] = viewModelScope.launch {
            updateCard(cardId) { card ->
                card.copy(
                    isFetchingMetadata = true,
                    platformBrand = initialBrand,
                    customPaletteColors = null,
                    errorMessage = null,
                    errorNeedsCookie = false,
                    isExpanded = true,
                    metadata = if (card.metadata?.url == normalizedKey) card.metadata else null,
                    transcriptLoadedForUrl = null,
                    transcriptCues = emptyList(),
                    availableSubtitleTracks = emptyList(),
                    selectedSubtitleCode = null,
                    detectedLanguageLabel = null,
                    noEmbeddedCaptions = false,
                    transcriptError = null
                )
            }

            // Stage 1: Instant Preview (<800ms)
            val previewJob = launch {
                val preview = FastPreviewFetcher.fetchInstantPreview(normalizedKey) ?: return@launch
                val previewBrand = PlatformDetector.detect(normalizedKey, preview.extractorKey)
                var applied = false
                updateCard(cardId) { card ->
                    val current = card.metadata
                    if (current != null && !current.isPreviewOnly) {
                        card
                    } else {
                        applied = true
                        card.copy(metadata = preview, platformBrand = previewBrand)
                    }
                }
                if (applied) {
                    launch {
                        preferences.upsertHistoryEntry(
                            HistoryEntry(
                                url = normalizedKey,
                                title = preview.title,
                                thumbnailUrl = preview.thumbnailUrl,
                                platformName = preview.platformName,
                                createdAtEpochMs = System.currentTimeMillis()
                            )
                        )
                    }
                    if (!previewBrand.isPresetPlatform && !preview.thumbnailUrl.isNullOrBlank()) {
                        val palette = engine.extractThumbnailPalette(preview.thumbnailUrl)
                        if (palette != null && findCard(cardId)?.urlInput?.trim() == normalizedKey) {
                            updateCard(cardId) { it.copy(customPaletteColors = palette) }
                        }
                    }
                }
            }

            // Stage 2: Fast anti-throttle yt-dlp + zero-trailer inspection + fallback extractor
            try {
                val meta = engine.fetchMetadata(
                    url = normalizedKey,
                    cookieFile = resolveActiveCookieFile()
                )
                previewJob.cancel()

                synchronized(metadataCache) {
                    metadataCache[normalizedKey] = meta
                }

                val refinedBrand = PlatformDetector.detect(meta.url, meta.extractorKey)
                val defaultVideo = meta.videoQualities.firstOrNull { it.height == 1080 }
                    ?: meta.videoQualities.firstOrNull { it.height <= 1080 }
                    ?: meta.videoQualities.firstOrNull()
                val defaultAudio = meta.audioBitrates.firstOrNull { it.kbps == 320 }
                    ?: meta.audioBitrates.firstOrNull()

                updateCard(cardId) { card ->
                    card.copy(
                        isFetchingMetadata = false,
                        metadata = meta,
                        platformBrand = refinedBrand,
                        selectedVideoQuality = defaultVideo,
                        selectedAudioBitrate = defaultAudio,
                        errorMessage = null,
                        errorNeedsCookie = false
                    )
                }

                launch {
                    preferences.upsertHistoryEntry(
                        HistoryEntry(
                            url = normalizedKey,
                            title = meta.title,
                            thumbnailUrl = meta.thumbnailUrl,
                            platformName = meta.platformName,
                            createdAtEpochMs = System.currentTimeMillis()
                        )
                    )
                }

                if (!refinedBrand.isPresetPlatform && !meta.thumbnailUrl.isNullOrBlank()) {
                    launch {
                        val extractedPalette = engine.extractThumbnailPalette(meta.thumbnailUrl)
                        if (extractedPalette != null && findCard(cardId)?.metadata?.url == meta.url) {
                            updateCard(cardId) { it.copy(customPaletteColors = extractedPalette) }
                        }
                    }
                }

                if (findCard(cardId)?.selectedMediaTab == MediaTab.TEXT) {
                    loadLayer1Transcript(cardId, preferredLanguage = null)
                }
            } catch (_: CancellationException) {
                previewJob.cancel()
                updateCard(cardId) { it.copy(isFetchingMetadata = false) }
            } catch (e: PrismMediaException) {
                previewJob.cancel()
                updateCard(cardId) {
                    it.copy(
                        isFetchingMetadata = false,
                        errorMessage = e.message,
                        errorNeedsCookie = e.type == MediaErrorType.AUTH_REQUIRED
                    )
                }
            } catch (_: Exception) {
                previewJob.cancel()
                updateCard(cardId) {
                    it.copy(
                        isFetchingMetadata = false,
                        errorMessage = "Couldn't load media details. Check the link and try again."
                    )
                }
            } finally {
                fetchJobs.remove(cardId)
            }
        }
    }

    fun cancelCardFetch(cardId: String) {
        fetchJobs.remove(cardId)?.cancel()
        updateCard(cardId) { it.copy(isFetchingMetadata = false) }
    }

    fun selectCardMediaTab(cardId: String, tab: MediaTab) {
        _uiState.update { it.copy(activeCardId = cardId) }
        updateCard(cardId) { it.copy(selectedMediaTab = tab, isExpanded = true) }
        val card = findCard(cardId) ?: return
        val meta = card.metadata
        if (tab == MediaTab.TEXT && meta != null && !meta.isPreviewOnly &&
            card.transcriptLoadedForUrl != meta.url &&
            !card.isLoadingTranscript
        ) {
            if (card.isLocalFile) {
                generateCardOfflineTranscript(cardId)
            } else {
                loadLayer1Transcript(cardId, preferredLanguage = null)
            }
        }
    }

    fun selectCardVideoQuality(cardId: String, option: VideoQualityOption) {
        updateCard(cardId) { it.copy(selectedVideoQuality = option) }
    }

    fun setCardIncludeAudio(cardId: String, include: Boolean) {
        updateCard(cardId) { it.copy(includeAudioInVideo = include) }
    }

    fun selectCardAudioBitrate(cardId: String, option: AudioBitrateOption) {
        updateCard(cardId) { it.copy(selectedAudioBitrate = option) }
    }

    fun setCardEmbedCover(cardId: String, embed: Boolean) {
        updateCard(cardId) { it.copy(embedCoverArtInAudio = embed) }
    }

    /**
     * Dispatches downloads & local MP3 conversions to PrismDownloadService (ForegroundService + WakeLock).
     */
    fun enqueueCardDownload(cardId: String) {
        val card = findCard(cardId) ?: return
        val meta = card.metadata ?: return
        if (card.downloadState == CardDownloadState.DOWNLOADING || card.downloadState == CardDownloadState.QUEUED) return

        val stateSnapshot = _uiState.value
        val spec = when {
            card.isLocalFile && card.selectedMediaTab == MediaTab.AUDIO -> {
                val localUri = card.localUri ?: return
                val bitrate = card.selectedAudioBitrate ?: meta.audioBitrates.firstOrNull()
                DownloadTaskSpec.LocalMp3(
                    cardId = cardId,
                    localUri = localUri,
                    metadata = meta,
                    bitrateKbps = bitrate?.kbps ?: 320,
                    bitrateLabel = bitrate?.label ?: "320 kbps",
                    customTreeUri = stateSnapshot.customDownloadTreeUri,
                    folderLabel = stateSnapshot.downloadFolderLabel
                )
            }

            card.selectedMediaTab == MediaTab.COVER -> {
                downloadCoverDirect(cardId, meta)
                return
            }

            card.selectedMediaTab == MediaTab.TEXT -> {
                saveCardTranscriptTxt(cardId)
                return
            }

            card.selectedMediaTab == MediaTab.VIDEO -> {
                if (meta.isPreviewOnly) return
                val q = card.selectedVideoQuality ?: meta.videoQualities.firstOrNull()
                DownloadTaskSpec.RemoteVideo(
                    cardId = cardId,
                    metadata = meta,
                    maxHeight = q?.height ?: 1080,
                    qualityLabel = q?.label ?: "video",
                    includeAudio = card.includeAudioInVideo,
                    cookieFile = resolveActiveCookieFile(),
                    customTreeUri = stateSnapshot.customDownloadTreeUri,
                    folderLabel = stateSnapshot.downloadFolderLabel
                )
            }

            else -> {
                if (meta.isPreviewOnly) return
                val bitrate = card.selectedAudioBitrate ?: meta.audioBitrates.firstOrNull()
                DownloadTaskSpec.RemoteAudio(
                    cardId = cardId,
                    metadata = meta,
                    bitrateKbps = bitrate?.kbps ?: 320,
                    bitrateLabel = bitrate?.label ?: "320 kbps",
                    embedCover = card.embedCoverArtInAudio,
                    cookieFile = resolveActiveCookieFile(),
                    customTreeUri = stateSnapshot.customDownloadTreeUri,
                    folderLabel = stateSnapshot.downloadFolderLabel
                )
            }
        }

        val queuedOnly = DownloadServiceController.enqueue(appContext, spec)
        if (queuedOnly) {
            postMessage("Added to queue")
        }
    }

    fun cancelCardDownload(cardId: String, silent: Boolean = false) {
        DownloadServiceController.cancel(appContext, cardId, silent = silent)
    }

    fun downloadCoverDirect(cardId: String?, meta: MediaMetadata) {
        val thumbUrl = meta.thumbnailUrl
        if (thumbUrl.isNullOrBlank()) {
            postMessage("No cover image available for this link")
            return
        }

        if (cardId != null) {
            updateCard(cardId) {
                it.copy(
                    downloadState = CardDownloadState.DOWNLOADING,
                    downloadProgress = 45f,
                    downloadStatusText = "Saving HD cover..."
                )
            }
        }

        viewModelScope.launch {
            try {
                val published = engine.downloadCover(
                    thumbnailUrl = thumbUrl,
                    titleHint = meta.title
                )
                recordSavedDownload(
                    meta = meta,
                    format = SavedFormat.COVER,
                    qualityLabel = meta.thumbnailResolutionText ?: "HD Cover",
                    published = published
                )
                if (cardId != null) {
                    updateCard(cardId) {
                        it.copy(
                            downloadState = CardDownloadState.COMPLETED,
                            downloadProgress = 100f,
                            downloadStatusText = "Saved to /Pictures/Prism"
                        )
                    }
                }
                postMessage("Saved cover to /Pictures/Prism")
            } catch (e: Exception) {
                if (cardId != null) {
                    updateCard(cardId) {
                        it.copy(
                            downloadState = CardDownloadState.IDLE,
                            downloadProgress = 0f,
                            downloadStatusText = ""
                        )
                    }
                }
                postMessage(e.message ?: "Couldn't save cover")
            }
        }
    }

    // Resolves direct playable stream URL for ExoPlayer voice-synced preview on online transcripts
    fun requestCardAudioPreview(cardId: String) {
        val card = findCard(cardId) ?: return
        if (!card.audioPreviewUri.isNullOrBlank() || card.isResolvingAudioPreview) return
        val meta = card.metadata ?: return
        if (card.isLocalFile) {
            updateCard(cardId) { it.copy(audioPreviewUri = card.localUri) }
            return
        }

        audioPreviewJobs.remove(cardId)?.cancel()
        audioPreviewJobs[cardId] = viewModelScope.launch {
            updateCard(cardId) { it.copy(isResolvingAudioPreview = true) }
            val resolved = engine.resolvePlayableAudioUrl(meta.url, resolveActiveCookieFile())
            updateCard(cardId) {
                it.copy(
                    isResolvingAudioPreview = false,
                    audioPreviewUri = resolved
                )
            }
            if (resolved == null) {
                postMessage("Couldn't stream audio preview for this link")
            }
            audioPreviewJobs.remove(cardId)
        }
    }

    // Fullscreen Cover Lightbox
    fun openCoverLightbox(meta: MediaMetadata, resolutionLabel: String) {
        val url = meta.thumbnailUrl ?: return
        _uiState.update {
            it.copy(
                lightboxCover = LightboxCoverData(
                    thumbnailUrl = url,
                    title = meta.title,
                    resolutionLabel = resolutionLabel,
                    platformName = meta.platformName,
                    sourceMetadata = meta
                )
            )
        }
    }

    fun closeCoverLightbox() {
        _uiState.update { it.copy(lightboxCover = null) }
    }

    // Per-card Transcript Engine (Layer 1 yt-dlp captions)
    fun loadLayer1Transcript(cardId: String, preferredLanguage: String? = null) {
        val card = findCard(cardId) ?: return
        val meta = card.metadata ?: return
        if (card.isLocalFile) {
            generateCardOfflineTranscript(cardId)
            return
        }

        val pid = "sub_${cardId.take(4)}_${UUID.randomUUID().toString().take(6)}"
        transcriptProcessIds[cardId] = pid

        transcriptJobs.remove(cardId)?.cancel()
        transcriptJobs[cardId] = viewModelScope.launch {
            updateCard(cardId) {
                it.copy(
                    isLoadingTranscript = true,
                    transcriptProgress = 0f,
                    transcriptStatusText = "Checking built-in captions...",
                    transcriptError = null,
                    noEmbeddedCaptions = false,
                    selectedSubtitleCode = preferredLanguage ?: it.selectedSubtitleCode
                )
            }
            try {
                val result = engine.fetchLayer1Transcript(
                    url = meta.url,
                    preferredLanguageCode = preferredLanguage,
                    cookieFile = resolveActiveCookieFile(),
                    processId = pid
                )
                updateCard(cardId) { state ->
                    state.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        transcriptLoadedForUrl = meta.url,
                        transcriptCues = result.cues,
                        availableSubtitleTracks = result.availableTracks.ifEmpty { state.availableSubtitleTracks },
                        selectedSubtitleCode = result.activeLanguageCode ?: preferredLanguage,
                        noEmbeddedCaptions = result.cues.isEmpty(),
                        transcriptError = null
                    )
                }
            } catch (_: CancellationException) {
                updateCard(cardId) { it.copy(isLoadingTranscript = false, transcriptProgress = 0f) }
            } catch (e: Exception) {
                updateCard(cardId) {
                    it.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        transcriptLoadedForUrl = meta.url,
                        noEmbeddedCaptions = it.transcriptCues.isEmpty(),
                        transcriptError = e.message
                    )
                }
            } finally {
                if (transcriptProcessIds[cardId] == pid) transcriptProcessIds.remove(cardId)
                transcriptJobs.remove(cardId)
                _uiState.update { it.copy(isOfflineModelReady = engine.isOfflineModelReady()) }
            }
        }
    }

    /**
     * Multilingual Whisper `base` offline transcription (~99+ languages, 30s live streaming chunks)
     * supporting both local uploaded videos/audio (zero-copy FD) and online captionless clips.
     */
    fun generateCardOfflineTranscript(cardId: String) {
        val card = findCard(cardId) ?: return
        val meta = card.metadata ?: return

        transcriptJobs.remove(cardId)?.cancel()
        val pid = "whisp_${cardId.take(4)}_${UUID.randomUUID().toString().take(6)}"
        if (card.isLocalFile) {
            localTranscriptJobIds[cardId] = pid
        } else {
            transcriptProcessIds[cardId] = pid
        }

        transcriptJobs[cardId] = viewModelScope.launch {
            updateCard(cardId) {
                it.copy(
                    isLoadingTranscript = true,
                    transcriptProgress = 2f,
                    transcriptCues = emptyList(),
                    detectedLanguageLabel = null,
                    transcriptStatusText = if (engine.isOfflineModelReady()) {
                        "Extracting audio..."
                    } else {
                        "Downloading Whisper pack..."
                    },
                    transcriptError = null,
                    noEmbeddedCaptions = false
                )
            }
            try {
                val cuesAndLang: Pair<List<TranscriptCue>, String?> = if (card.isLocalFile) {
                    val uri = Uri.parse(card.localUri ?: meta.url)
                    val (_, cues, lang) = LocalMediaTranscriber.transcribeLocalUri(
                        context = appContext,
                        uri = uri,
                        jobId = pid,
                        durationSeconds = meta.durationSeconds,
                        onStatus = { pct, label ->
                            updateCard(cardId) { s ->
                                s.copy(
                                    transcriptProgress = pct.coerceIn(0f, 100f),
                                    transcriptStatusText = label
                                )
                            }
                        },
                        onPartialCues = { partialCues, lang ->
                            updateCard(cardId) { s ->
                                s.copy(
                                    transcriptCues = partialCues,
                                    detectedLanguageLabel = lang ?: s.detectedLanguageLabel
                                )
                            }
                        }
                    )
                    cues to lang
                } else {
                    engine.transcribeOfflineWithWhisper(
                        url = meta.url,
                        cookieFile = resolveActiveCookieFile(),
                        processId = pid,
                        onStatus = { pct, label ->
                            updateCard(cardId) { s ->
                                s.copy(
                                    transcriptProgress = pct.coerceIn(0f, 100f),
                                    transcriptStatusText = label
                                )
                            }
                        },
                        onPartialCues = { partialCues, lang ->
                            updateCard(cardId) { s ->
                                s.copy(
                                    transcriptCues = partialCues,
                                    detectedLanguageLabel = lang ?: s.detectedLanguageLabel
                                )
                            }
                        }
                    )
                }

                val (finalCues, finalLang) = cuesAndLang
                updateCard(cardId) {
                    it.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        transcriptLoadedForUrl = meta.url,
                        transcriptCues = finalCues,
                        detectedLanguageLabel = finalLang ?: it.detectedLanguageLabel,
                        noEmbeddedCaptions = finalCues.isEmpty(),
                        transcriptError = if (finalCues.isEmpty()) "No clear speech detected in this clip." else null
                    )
                }
            } catch (_: CancellationException) {
                updateCard(cardId) { it.copy(isLoadingTranscript = false, transcriptProgress = 0f) }
                postMessage("Canceled")
            } catch (e: Exception) {
                updateCard(cardId) {
                    it.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        transcriptError = e.message ?: "Offline transcription failed."
                    )
                }
            } finally {
                if (localTranscriptJobIds[cardId] == pid) localTranscriptJobIds.remove(cardId)
                if (transcriptProcessIds[cardId] == pid) transcriptProcessIds.remove(cardId)
                transcriptJobs.remove(cardId)
                _uiState.update { it.copy(isOfflineModelReady = engine.isOfflineModelReady()) }
            }
        }
    }

    fun cancelCardTranscript(cardId: String) {
        transcriptProcessIds.remove(cardId)?.let { engine.cancelProcess(it) }
        localTranscriptJobIds.remove(cardId)?.let { LocalMediaTranscriber.cancelJob(it) }
        transcriptJobs.remove(cardId)?.cancel()
        updateCard(cardId) {
            it.copy(
                isLoadingTranscript = false,
                transcriptProgress = 0f,
                transcriptStatusText = "Preparing transcript..."
            )
        }
    }

    fun updateCardTranscriptSearch(cardId: String, query: String) {
        updateCard(cardId) { it.copy(transcriptSearchQuery = query) }
    }

    fun toggleCardTranscriptTimestamps(cardId: String) {
        updateCard(cardId) { it.copy(showTranscriptTimestamps = !it.showTranscriptTimestamps) }
    }

    fun saveCardTranscriptTxt(cardId: String) {
        val card = findCard(cardId) ?: return
        val meta = card.metadata ?: return
        if (card.transcriptCues.isEmpty()) return

        saveTranscriptFile(
            title = meta.title,
            platformName = meta.platformName,
            thumbnailUrl = meta.thumbnailUrl,
            cues = card.transcriptCues,
            includeTimestamps = card.showTranscriptTimestamps,
            asSrt = false
        )
    }

    fun saveCardTranscriptSrt(cardId: String) {
        val card = findCard(cardId) ?: return
        val meta = card.metadata ?: return
        if (card.transcriptCues.isEmpty()) return

        saveTranscriptFile(
            title = meta.title,
            platformName = meta.platformName,
            thumbnailUrl = meta.thumbnailUrl,
            cues = card.transcriptCues,
            includeTimestamps = true,
            asSrt = true
        )
    }

    private fun saveTranscriptFile(
        title: String,
        platformName: String,
        thumbnailUrl: String?,
        cues: List<TranscriptCue>,
        includeTimestamps: Boolean,
        asSrt: Boolean
    ) {
        val stateSnapshot = _uiState.value
        viewModelScope.launch {
            runCatching {
                val content = if (asSrt) {
                    TranscriptParser.toSrt(cues)
                } else {
                    TranscriptParser.toPlainText(cues, includeTimestamps)
                }
                val ext = if (asSrt) "srt" else "txt"
                val mime = if (asSrt) "application/x-subrip" else "text/plain"
                val fileName = "${FormatUtils.sanitizeFileName(title)}.$ext"
                val published = MediaStorageHelper.saveTextToDownloads(
                    context = appContext,
                    desiredFileName = fileName,
                    mimeType = mime,
                    textContent = content,
                    customTreeUri = stateSnapshot.customDownloadTreeUri,
                    customFolderLabel = stateSnapshot.downloadFolderLabel
                )
                val saved = SavedItem(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    platform = platformName,
                    format = SavedFormat.TEXT,
                    qualityLabel = ext.uppercase(),
                    sizeBytes = published.sizeBytes,
                    sizeText = FormatUtils.formatBytes(published.sizeBytes),
                    thumbnailUrl = thumbnailUrl,
                    contentUri = published.contentUri,
                    filePath = published.filePath,
                    fileName = published.fileName,
                    displayPath = published.displayPath,
                    mimeType = published.mimeType,
                    createdAt = System.currentTimeMillis()
                )
                preferences.addSavedItem(saved)
                postMessage("Saved ${ext.uppercase()} to ${stateSnapshot.downloadFolderLabel}")
            }.onFailure {
                postMessage("Couldn't save ${if (asSrt) "SRT" else "TXT"} file")
            }
        }
    }

    // History Drawer actions (with 7-day purge & selective delete)
    fun onHistoryDrawerOpened() {
        viewModelScope.launch {
            preferences.purgeExpiredHistory()
        }
    }

    fun deleteHistoryEntry(entry: HistoryEntry) {
        viewModelScope.launch {
            preferences.removeHistoryEntry(entry.url)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            preferences.clearAllHistory()
            postMessage("History cleared")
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
        val target = customLoginUrl ?: _uiState.value.activeCard.platformBrand.loginUrl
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
                    cards = it.cards.map { c -> c.copy(errorNeedsCookie = false) }
                )
            }
            if (count > 0) {
                postMessage("Session connected")
                val pendingCard = _uiState.value.cards.firstOrNull {
                    !it.isLocalFile &&
                        PlatformDetector.extractFirstUrl(it.urlInput) != null &&
                        (it.metadata == null || it.metadata.isPreviewOnly)
                }
                val pendingUrl = pendingCard?.let { PlatformDetector.extractFirstUrl(it.urlInput) }
                if (pendingCard != null && pendingUrl != null) {
                    fetchMetadataForCard(pendingCard.id, pendingUrl)
                }
            } else {
                postMessage("Sign in first to connect a session")
            }
        }
    }

    fun clearLocalCookies() {
        viewModelScope.launch {
            CookieBridge.clearCookies(appContext)
            _uiState.update { it.copy(hasSavedCookies = false) }
            postMessage("Session cleared")
        }
    }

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

    private fun findCard(cardId: String): LinkCardState? {
        return _uiState.value.cards.firstOrNull { it.id == cardId }
    }

    private fun updateCard(cardId: String, transform: (LinkCardState) -> LinkCardState) {
        _uiState.update { state ->
            state.copy(
                cards = state.cards.map { card ->
                    if (card.id == cardId) transform(card) else card
                }
            )
        }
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
        const val MAX_ACTIVE_LINKS = 6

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
