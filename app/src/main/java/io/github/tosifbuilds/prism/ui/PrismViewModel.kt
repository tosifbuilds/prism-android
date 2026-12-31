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
    val primaryAccent: Color
        get() = customPaletteColors?.first ?: platformBrand.primaryColor

    val secondaryAccent: Color
        get() = customPaletteColors?.second ?: platformBrand.secondaryColor

    val isDownloading: Boolean
        get() = downloadState == CardDownloadState.DOWNLOADING

    val isQueued: Boolean
        get() = downloadState == CardDownloadState.QUEUED

    val shouldShowCookieBar: Boolean
        get() = errorNeedsCookie || platformBrand.isStoryOrPrivateHint
}

data class LocalTranscriptState(
    val isVisible: Boolean = false,
    val fileName: String = "",
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val cues: List<TranscriptCue> = emptyList(),
    val searchQuery: String = "",
    val showTimestamps: Boolean = true,
    val errorMessage: String? = null
)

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

    // Multi-link cards (up to 6 active)
    val cards: List<LinkCardState> = listOf(LinkCardState()),
    val activeCardId: String = "",

    // Local Video/Audio -> Offline Transcript
    val localTranscript: LocalTranscriptState = LocalTranscriptState(),

    // History Drawer (7-day auto-expiry)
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
            localTranscript.isProcessing ||
            isUpdatingEngine

    val canAddAnotherLink: Boolean
        get() = cards.size < 6 &&
            PlatformDetector.extractFirstUrl(cards.lastOrNull()?.urlInput.orEmpty()) != null

    val activeDownloadCount: Int
        get() = cards.count { it.downloadState == CardDownloadState.DOWNLOADING }

    val queuedDownloadCount: Int
        get() = cards.count { it.downloadState == CardDownloadState.QUEUED }
}

private data class QueuedDownloadRequest(
    val cardId: String,
    val tab: MediaTab,
    val metadata: MediaMetadata,
    val videoQuality: VideoQualityOption?,
    val includeAudio: Boolean,
    val audioBitrate: AudioBitrateOption?,
    val embedCover: Boolean
)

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

    // Per-card async job trackers
    private val fetchJobs = HashMap<String, Job>()
    private val debounceJobs = HashMap<String, Job>()
    private val transcriptJobs = HashMap<String, Job>()
    private val transcriptProcessIds = HashMap<String, String>()

    // Smart Download Queue (max 2 concurrent)
    private val activeDownloadJobs = HashMap<String, Job>()
    private val downloadProcessIds = HashMap<String, String>()
    private val pendingDownloadQueue = ArrayDeque<QueuedDownloadRequest>()

    // Local Media Transcribe job
    private var localTranscriptJob: Job? = null

    init {
        // Purge expired 7-day history entries immediately on startup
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

    fun addAnotherLinkRow() {
        val current = _uiState.value.cards
        if (current.size >= MAX_ACTIVE_LINKS) return
        val newCard = LinkCardState(isExpanded = true)
        _uiState.update { state ->
            state.copy(
                cards = state.cards + newCard,
                activeCardId = newCard.id
            )
        }
    }

    fun removeOrClearCard(cardId: String) {
        fetchJobs.remove(cardId)?.cancel()
        debounceJobs.remove(cardId)?.cancel()
        transcriptJobs.remove(cardId)?.cancel()
        transcriptProcessIds.remove(cardId)?.let { engine.cancelProcess(it) }
        cancelCardDownload(cardId, silent = true)

        _uiState.update { state ->
            if (state.cards.size <= 1) {
                val resetCard = LinkCardState(id = cardId)
                state.copy(
                    cards = listOf(resetCard),
                    activeCardId = resetCard.id
                )
            } else {
                val remaining = state.cards.filterNot { it.id == cardId }
                val nextActive = if (state.activeCardId == cardId) remaining.last().id else state.activeCardId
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

    private fun loadUrlIntoWorkspace(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) return

        // If already open in a card, focus & expand it immediately
        val existing = _uiState.value.cards.firstOrNull { it.urlInput.trim() == clean }
        if (existing != null) {
            _uiState.update {
                it.copy(
                    activeMainTab = MainTab.PRISM,
                    activeCardId = existing.id,
                    cards = it.cards.map { c -> if (c.id == existing.id) c.copy(isExpanded = true) else c }
                )
            }
            if (existing.metadata == null && !existing.isFetchingMetadata) {
                fetchMetadataForCard(existing.id, clean)
            }
            return
        }

        // Reuse an empty card if available, otherwise append (up to 6)
        val blankCard = _uiState.value.cards.firstOrNull { it.urlInput.isBlank() && it.metadata == null }
        val targetCardId: String
        if (blankCard != null) {
            targetCardId = blankCard.id
            updateCard(targetCardId) {
                it.copy(
                    urlInput = clean,
                    platformBrand = PlatformDetector.detect(clean),
                    customPaletteColors = null,
                    errorMessage = null,
                    errorNeedsCookie = false,
                    isExpanded = true
                )
            }
            _uiState.update { it.copy(activeMainTab = MainTab.PRISM, activeCardId = targetCardId) }
        } else if (_uiState.value.cards.size < MAX_ACTIVE_LINKS) {
            val newCard = LinkCardState(
                urlInput = clean,
                platformBrand = PlatformDetector.detect(clean),
                isExpanded = true
            )
            targetCardId = newCard.id
            _uiState.update {
                it.copy(
                    activeMainTab = MainTab.PRISM,
                    cards = it.cards + newCard,
                    activeCardId = targetCardId
                )
            }
        } else {
            // Replace last card if already at max 6 links
            val last = _uiState.value.cards.last()
            targetCardId = last.id
            cancelCardDownload(targetCardId, silent = true)
            updateCard(targetCardId) {
                LinkCardState(
                    id = targetCardId,
                    urlInput = clean,
                    platformBrand = PlatformDetector.detect(clean),
                    isExpanded = true
                )
            }
            _uiState.update { it.copy(activeMainTab = MainTab.PRISM, activeCardId = targetCardId) }
        }

        fetchMetadataForCard(targetCardId, clean)
    }

    private fun fetchMetadataForCard(cardId: String, targetUrl: String) {
        fetchJobs.remove(cardId)?.cancel()
        transcriptJobs.remove(cardId)?.cancel()

        val normalizedKey = targetUrl.trim()
        val initialBrand = PlatformDetector.detect(normalizedKey)

        // Save pasted/shared link into 7-day auto-expiring history immediately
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
                    if (palette != null && findCard(cardId)?.metadata?.url == normalizedKey) {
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
                    if (current != null && current.url == normalizedKey && !current.isPreviewOnly) {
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
                        if (palette != null && findCard(cardId)?.metadata?.url == normalizedKey) {
                            updateCard(cardId) { it.copy(customPaletteColors = palette) }
                        }
                    }
                }
            }

            // Stage 2: Fast concurrent yt-dlp format resolution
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
                        if (extractedPalette != null && findCard(cardId)?.metadata?.url == normalizedKey) {
                            updateCard(cardId) { it.copy(customPaletteColors = extractedPalette) }
                        }
                    }
                }

                if (findCard(cardId)?.selectedMediaTab == MediaTab.TEXT) {
                    loadLayer1Transcript(cardId, preferredLanguage = null)
                }
            } catch (e: CancellationException) {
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
            } catch (e: Exception) {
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
            loadLayer1Transcript(cardId, preferredLanguage = null)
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

    // Smart Download Queue (up to 2 concurrent downloads)
    fun enqueueCardDownload(cardId: String) {
        val card = findCard(cardId) ?: return
        val meta = card.metadata ?: return
        if (card.downloadState == CardDownloadState.DOWNLOADING || card.downloadState == CardDownloadState.QUEUED) return

        when (card.selectedMediaTab) {
            MediaTab.COVER -> {
                downloadCoverDirect(cardId, meta)
                return
            }
            MediaTab.TEXT -> {
                saveCardTranscriptTxt(cardId)
                return
            }
            else -> {
                if (meta.isPreviewOnly) return
            }
        }

        val req = QueuedDownloadRequest(
            cardId = cardId,
            tab = card.selectedMediaTab,
            metadata = meta,
            videoQuality = card.selectedVideoQuality ?: meta.videoQualities.firstOrNull(),
            includeAudio = card.includeAudioInVideo,
            audioBitrate = card.selectedAudioBitrate ?: meta.audioBitrates.firstOrNull(),
            embedCover = card.embedCoverArtInAudio
        )

        if (activeDownloadJobs.size < MAX_CONCURRENT_DOWNLOADS) {
            launchQueuedDownload(req)
        } else {
            pendingDownloadQueue.removeAll { it.cardId == cardId }
            pendingDownloadQueue.addLast(req)
            updateCard(cardId) {
                it.copy(
                    downloadState = CardDownloadState.QUEUED,
                    downloadProgress = 0f,
                    downloadSpeedLabel = "",
                    downloadStatusText = "Queued"
                )
            }
            postMessage("Added to queue (${pendingDownloadQueue.size} waiting)")
        }
    }

    private fun drainDownloadQueue() {
        while (activeDownloadJobs.size < MAX_CONCURRENT_DOWNLOADS && pendingDownloadQueue.isNotEmpty()) {
            val next = pendingDownloadQueue.removeFirst()
            if (findCard(next.cardId) != null) {
                launchQueuedDownload(next)
            }
        }
    }

    private fun launchQueuedDownload(req: QueuedDownloadRequest) {
        val stateSnapshot = _uiState.value
        val customTreeUri = stateSnapshot.customDownloadTreeUri
        val folderLabel = stateSnapshot.downloadFolderLabel
        val prefix = if (req.tab == MediaTab.VIDEO) "vid" else "aud"
        val pid = "${prefix}_${req.cardId.take(4)}_${UUID.randomUUID().toString().take(6)}"
        downloadProcessIds[req.cardId] = pid

        val initialLabel = if (req.tab == MediaTab.VIDEO) {
            "Downloading ${req.videoQuality?.label ?: "video"}..."
        } else {
            "Extracting ${req.audioBitrate?.label ?: "MP3"}..."
        }

        updateCard(req.cardId) {
            it.copy(
                downloadState = CardDownloadState.DOWNLOADING,
                downloadProgress = 2f,
                downloadSpeedLabel = "",
                downloadStatusText = initialLabel
            )
        }

        val job = viewModelScope.launch {
            try {
                if (req.tab == MediaTab.VIDEO) {
                    val published = engine.downloadVideo(
                        url = req.metadata.url,
                        maxHeight = req.videoQuality?.height ?: 1080,
                        includeAudio = req.includeAudio,
                        titleHint = req.metadata.title,
                        cookieFile = resolveActiveCookieFile(),
                        customTreeUri = customTreeUri,
                        customFolderLabel = folderLabel,
                        processId = pid,
                        onProgress = { snap ->
                            updateCard(req.cardId) { card ->
                                val pct = if (snap.percent > 0f) {
                                    snap.percent.coerceAtLeast(card.downloadProgress.coerceAtMost(98f))
                                } else {
                                    card.downloadProgress
                                }
                                val speed = snap.speedLabel.ifEmpty { card.downloadSpeedLabel }
                                val text = if (pct >= 99f) {
                                    "Finishing MP4..."
                                } else {
                                    "Downloading ${req.videoQuality?.label ?: "video"} • ${pct.toInt()}%"
                                }
                                card.copy(
                                    downloadProgress = pct,
                                    downloadSpeedLabel = speed,
                                    downloadStatusText = text
                                )
                            }
                        }
                    )
                    val label = buildString {
                        append(req.videoQuality?.label ?: "MP4")
                        if (!req.includeAudio) append(" • Muted")
                    }
                    recordSavedDownload(req.metadata, SavedFormat.MP4, label, published)
                    postMessage("Saved to $folderLabel")
                } else {
                    val published = engine.downloadAudio(
                        url = req.metadata.url,
                        bitrateKbps = req.audioBitrate?.kbps ?: 320,
                        embedCoverArt = req.embedCover,
                        titleHint = req.metadata.title,
                        cookieFile = resolveActiveCookieFile(),
                        customTreeUri = customTreeUri,
                        customFolderLabel = folderLabel,
                        processId = pid,
                        onProgress = { snap ->
                            updateCard(req.cardId) { card ->
                                val pct = if (snap.percent > 0f) {
                                    snap.percent.coerceAtLeast(card.downloadProgress.coerceAtMost(98f))
                                } else {
                                    card.downloadProgress
                                }
                                val speed = snap.speedLabel.ifEmpty { card.downloadSpeedLabel }
                                val text = if (pct >= 98f) {
                                    "Encoding MP3..."
                                } else {
                                    "Extracting ${req.audioBitrate?.label ?: "MP3"} • ${pct.toInt()}%"
                                }
                                card.copy(
                                    downloadProgress = pct,
                                    downloadSpeedLabel = speed,
                                    downloadStatusText = text
                                )
                            }
                        }
                    )
                    recordSavedDownload(
                        req.metadata,
                        SavedFormat.MP3,
                        req.audioBitrate?.label ?: "320 kbps",
                        published
                    )
                    postMessage("Saved MP3 to $folderLabel")
                }

                updateCard(req.cardId) {
                    it.copy(
                        downloadState = CardDownloadState.COMPLETED,
                        downloadProgress = 100f,
                        downloadSpeedLabel = "",
                        downloadStatusText = "Saved"
                    )
                }
            } catch (e: CancellationException) {
                updateCard(req.cardId) {
                    it.copy(
                        downloadState = CardDownloadState.IDLE,
                        downloadProgress = 0f,
                        downloadSpeedLabel = "",
                        downloadStatusText = ""
                    )
                }
            } catch (e: Exception) {
                updateCard(req.cardId) {
                    it.copy(
                        downloadState = CardDownloadState.IDLE,
                        downloadProgress = 0f,
                        downloadSpeedLabel = "",
                        downloadStatusText = ""
                    )
                }
                postMessage(e.message ?: "Download failed")
            } finally {
                if (downloadProcessIds[req.cardId] == pid) {
                    downloadProcessIds.remove(req.cardId)
                }
                activeDownloadJobs.remove(req.cardId)
                drainDownloadQueue()
            }
        }
        activeDownloadJobs[req.cardId] = job
    }

    fun cancelCardDownload(cardId: String, silent: Boolean = false) {
        val removedFromQueue = pendingDownloadQueue.removeAll { it.cardId == cardId }
        val pid = downloadProcessIds.remove(cardId)
        if (pid != null) {
            engine.cancelProcess(pid)
        }
        activeDownloadJobs.remove(cardId)?.cancel()

        updateCard(cardId) {
            it.copy(
                downloadState = CardDownloadState.IDLE,
                downloadProgress = 0f,
                downloadSpeedLabel = "",
                downloadStatusText = ""
            )
        }
        if (!silent && (removedFromQueue || pid != null)) {
            postMessage("Canceled")
        }
        drainDownloadQueue()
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

    // Per-card Transcript Engine
    fun loadLayer1Transcript(cardId: String, preferredLanguage: String? = null) {
        val card = findCard(cardId) ?: return
        val meta = card.metadata ?: return
        val pid = "sub_${cardId.take(4)}_${UUID.randomUUID().toString().take(6)}"
        transcriptProcessIds[cardId] = pid

        transcriptJobs.remove(cardId)?.cancel()
        transcriptJobs[cardId] = viewModelScope.launch {
            updateCard(cardId) {
                it.copy(
                    isLoadingTranscript = true,
                    transcriptProgress = 18f,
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
            } catch (e: CancellationException) {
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

    fun generateCardOfflineTranscript(cardId: String) {
        val card = findCard(cardId) ?: return
        val meta = card.metadata ?: return
        val pid = "vosk_${cardId.take(4)}_${UUID.randomUUID().toString().take(6)}"
        transcriptProcessIds[cardId] = pid

        transcriptJobs.remove(cardId)?.cancel()
        transcriptJobs[cardId] = viewModelScope.launch {
            updateCard(cardId) {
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
                        updateCard(cardId) { s ->
                            s.copy(
                                transcriptProgress = pct.coerceIn(0f, 100f),
                                transcriptStatusText = label
                            )
                        }
                    }
                )
                updateCard(cardId) {
                    it.copy(
                        isLoadingTranscript = false,
                        transcriptProgress = 0f,
                        transcriptLoadedForUrl = meta.url,
                        transcriptCues = cues,
                        noEmbeddedCaptions = cues.isEmpty(),
                        transcriptError = if (cues.isEmpty()) "No clear speech detected in this clip." else null
                    )
                }
            } catch (e: CancellationException) {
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
                if (transcriptProcessIds[cardId] == pid) transcriptProcessIds.remove(cardId)
                transcriptJobs.remove(cardId)
                _uiState.update { it.copy(isOfflineModelReady = engine.isOfflineModelReady()) }
            }
        }
    }

    fun cancelCardTranscript(cardId: String) {
        transcriptProcessIds.remove(cardId)?.let { engine.cancelProcess(it) }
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

    // Local Video/Audio Upload -> Offline Transcript
    fun startLocalMediaTranscription(uri: Uri) {
        val jobId = "loc_${UUID.randomUUID().toString().take(8)}"
        val initialName = LocalMediaTranscriber.resolveDisplayName(appContext, uri)

        localTranscriptJob?.cancel()
        LocalMediaTranscriber.cancelActiveExtraction()

        localTranscriptJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    localTranscript = LocalTranscriptState(
                        isVisible = true,
                        fileName = initialName,
                        isProcessing = true,
                        progress = 4f,
                        statusText = if (engine.isOfflineModelReady()) "Reading selected file..." else "Downloading offline speech pack..."
                    )
                )
            }
            try {
                val (resolvedName, cues) = LocalMediaTranscriber.transcribeLocalUri(
                    context = appContext,
                    uri = uri,
                    jobId = jobId,
                    onStatus = { pct, status ->
                        _uiState.update { state ->
                            state.copy(
                                localTranscript = state.localTranscript.copy(
                                    progress = pct.coerceIn(0f, 100f),
                                    statusText = status
                                )
                            )
                        }
                    }
                )
                _uiState.update { state ->
                    state.copy(
                        isOfflineModelReady = engine.isOfflineModelReady(),
                        localTranscript = state.localTranscript.copy(
                            fileName = resolvedName,
                            isProcessing = false,
                            progress = 100f,
                            statusText = "Transcript ready",
                            cues = cues,
                            errorMessage = if (cues.isEmpty()) "No clear speech detected in this file." else null
                        )
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { state ->
                    state.copy(
                        localTranscript = state.localTranscript.copy(
                            isProcessing = false,
                            progress = 0f,
                            statusText = "Canceled"
                        )
                    )
                }
                postMessage("Canceled")
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        isOfflineModelReady = engine.isOfflineModelReady(),
                        localTranscript = state.localTranscript.copy(
                            isProcessing = false,
                            progress = 0f,
                            errorMessage = e.message ?: "Couldn't transcribe this file."
                        )
                    )
                }
            }
        }
    }

    fun cancelLocalTranscription() {
        LocalMediaTranscriber.cancelActiveExtraction()
        localTranscriptJob?.cancel()
        _uiState.update {
            it.copy(localTranscript = LocalTranscriptState(isVisible = false))
        }
    }

    fun dismissLocalTranscript() {
        LocalMediaTranscriber.cancelActiveExtraction()
        localTranscriptJob?.cancel()
        _uiState.update {
            it.copy(localTranscript = LocalTranscriptState(isVisible = false))
        }
    }

    fun updateLocalTranscriptSearch(query: String) {
        _uiState.update {
            it.copy(localTranscript = it.localTranscript.copy(searchQuery = query))
        }
    }

    fun toggleLocalTranscriptTimestamps() {
        _uiState.update {
            it.copy(localTranscript = it.localTranscript.copy(showTimestamps = !it.localTranscript.showTimestamps))
        }
    }

    fun saveLocalTranscriptTxt() {
        val local = _uiState.value.localTranscript
        if (local.cues.isEmpty()) return
        val stem = local.fileName.substringBeforeLast('.').ifBlank { "Local Transcript" }
        saveTranscriptFile(
            title = stem,
            platformName = "Local File",
            thumbnailUrl = null,
            cues = local.cues,
            includeTimestamps = local.showTimestamps,
            asSrt = false
        )
    }

    fun saveLocalTranscriptSrt() {
        val local = _uiState.value.localTranscript
        if (local.cues.isEmpty()) return
        val stem = local.fileName.substringBeforeLast('.').ifBlank { "Local Transcript" }
        saveTranscriptFile(
            title = stem,
            platformName = "Local File",
            thumbnailUrl = null,
            cues = local.cues,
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

    // History Drawer actions (with 7-day purge)
    fun onHistoryDrawerOpened() {
        viewModelScope.launch {
            preferences.purgeExpiredHistory()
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
                    val u = PlatformDetector.extractFirstUrl(it.urlInput)
                    u != null && (it.metadata == null || it.metadata.isPreviewOnly)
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
        const val MAX_CONCURRENT_DOWNLOADS = 2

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
