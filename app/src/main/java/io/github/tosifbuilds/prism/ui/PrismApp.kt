package io.github.tosifbuilds.prism.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tosifbuilds.prism.model.MainTab
import io.github.tosifbuilds.prism.ui.components.CookieWebViewDialog
import io.github.tosifbuilds.prism.ui.components.FloatingGlassBottomBar
import io.github.tosifbuilds.prism.ui.components.LiquidWaveBackdrop
import io.github.tosifbuilds.prism.ui.screens.MoreScreen
import io.github.tosifbuilds.prism.ui.screens.PrismWorkspaceScreen
import io.github.tosifbuilds.prism.ui.screens.SavedScreen
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass
import io.github.tosifbuilds.prism.ui.theme.PrismTheme

@Composable
fun PrismApp(
    viewModel: PrismViewModel,
    onThemeChanged: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.isDarkTheme) {
        onThemeChanged(uiState.isDarkTheme)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    PrismTheme(
        darkTheme = uiState.isDarkTheme,
        primaryAccent = uiState.primaryAccent,
        secondaryAccent = uiState.secondaryAccent
    ) {
        val glass = LocalPrismGlass.current

        Box(modifier = Modifier.fillMaxSize()) {
            // 60fps Organic Multi-Layer Liquid Wave Backdrop
            LiquidWaveBackdrop(
                primaryColor = uiState.primaryAccent,
                secondaryColor = uiState.secondaryAccent,
                isAccelerated = uiState.isWaveAccelerated
            )

            // Active Tab Content
            Crossfade(
                targetState = uiState.activeMainTab,
                animationSpec = tween(240),
                label = "mainTabCrossfade"
            ) { tab ->
                when (tab) {
                    MainTab.PRISM -> PrismWorkspaceScreen(
                        uiState = uiState,
                        onToggleTheme = viewModel::toggleTheme,
                        onUrlChanged = viewModel::onUrlInputChanged,
                        onClearUrl = viewModel::clearUrlInput,
                        onSubmitUrl = viewModel::submitCurrentUrl,
                        onSelectMediaTab = viewModel::selectMediaTab,
                        onSelectVideoQuality = viewModel::selectVideoQuality,
                        onToggleIncludeAudio = viewModel::setIncludeAudioInVideo,
                        onSelectAudioBitrate = viewModel::selectAudioBitrate,
                        onToggleEmbedCover = viewModel::setEmbedCoverArtInAudio,
                        onDownloadClick = viewModel::startPrimaryDownload,
                        onCancelClick = viewModel::cancelActiveTask,
                        onOpenCookieConnect = { viewModel.openCookieConnectDialog() },
                        onSelectSubtitleLanguage = { code -> viewModel.loadLayer1Transcript(code) },
                        onTranscriptSearchChanged = viewModel::updateTranscriptSearch,
                        onToggleTimestamps = viewModel::toggleTranscriptTimestamps,
                        onCopyTranscript = viewModel::postMessage,
                        onSaveTxt = viewModel::saveTranscriptTxt,
                        onSaveSrt = viewModel::saveTranscriptSrt,
                        onRunByokTranscript = viewModel::runByokTranscriptFallback
                    )

                    MainTab.SAVED -> SavedScreen(
                        savedItems = uiState.savedItems,
                        selectedFilter = uiState.savedFilter,
                        primaryAccent = uiState.primaryAccent,
                        onSelectFilter = viewModel::setSavedFilter,
                        onOpenItem = viewModel::openSaved,
                        onShareItem = viewModel::shareSaved,
                        onDeleteItem = viewModel::deleteSaved
                    )

                    MainTab.MORE -> MoreScreen(
                        uiState = uiState,
                        primaryAccent = uiState.primaryAccent,
                        onUpdateEngine = viewModel::updateExtractionEngine,
                        onToggleTheme = viewModel::toggleTheme,
                        onToggleAutoExtract = viewModel::setAutoExtractOnPaste,
                        onToggleUseCookies = viewModel::setUseSessionCookies,
                        onConnectCookies = { viewModel.openCookieConnectDialog() },
                        onClearCookies = viewModel::clearLocalCookies,
                        onSaveTranscriptAi = viewModel::saveTranscriptAiSettings
                    )
                }
            }

            // Floating Snackbar above Bottom Navigation Bar
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp, start = 20.dp, end = 20.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(18.dp),
                    containerColor = if (glass.isDark) Color(0xFF1E293B) else Color(0xFF0F172A),
                    contentColor = Color.White
                )
            }

            // Floating Frosted-Glass Bottom Navigation Bar
            FloatingGlassBottomBar(
                activeTab = uiState.activeMainTab,
                savedCount = uiState.savedItems.size,
                primaryAccent = uiState.primaryAccent,
                secondaryAccent = uiState.secondaryAccent,
                onSelectTab = viewModel::selectMainTab,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // Optional In-App Local Cookie WebView Bridge
            if (uiState.showCookieWebView) {
                CookieWebViewDialog(
                    initialUrl = uiState.cookieWebViewUrl,
                    primaryAccent = uiState.primaryAccent,
                    onDismiss = viewModel::dismissCookieConnectDialog,
                    onSaveCookies = viewModel::saveCookiesFromWebView
                )
            }
        }
    }
}
