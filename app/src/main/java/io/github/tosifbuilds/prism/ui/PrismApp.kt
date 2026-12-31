package io.github.tosifbuilds.prism.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tosifbuilds.prism.model.MainTab
import io.github.tosifbuilds.prism.ui.components.CookieWebViewDialog
import io.github.tosifbuilds.prism.ui.components.FloatingGlassBottomBar
import io.github.tosifbuilds.prism.ui.components.FullscreenCoverLightbox
import io.github.tosifbuilds.prism.ui.components.HistoryDrawerSheetContent
import io.github.tosifbuilds.prism.ui.components.LiquidWaveBackdrop
import io.github.tosifbuilds.prism.ui.screens.MoreScreen
import io.github.tosifbuilds.prism.ui.screens.PrismWorkspaceScreen
import io.github.tosifbuilds.prism.ui.screens.SavedScreen
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass
import io.github.tosifbuilds.prism.ui.theme.PrismTheme
import kotlinx.coroutines.launch

@Composable
fun PrismApp(
    viewModel: PrismViewModel,
    onThemeChanged: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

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

        // Flip direction temporarily so ModalNavigationDrawer slides cleanly from the right edge (next to History icon)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = drawerState.isOpen,
                scrimColor = Color.Black.copy(alpha = if (glass.isDark) 0.56f else 0.34f),
                drawerContent = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        HistoryDrawerSheetContent(
                            entries = uiState.historyEntries,
                            primaryAccent = uiState.primaryAccent,
                            onSelectEntry = { entry ->
                                scope.launch { drawerState.close() }
                                viewModel.loadHistoryEntry(entry)
                            },
                            onClearAll = viewModel::clearAllHistory,
                            onClose = { scope.launch { drawerState.close() } }
                        )
                    }
                }
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LiquidWaveBackdrop(
                            primaryColor = uiState.primaryAccent,
                            secondaryColor = uiState.secondaryAccent,
                            isAccelerated = uiState.isWaveAccelerated
                        )

                        Crossfade(
                            targetState = uiState.activeMainTab,
                            animationSpec = tween(240),
                            label = "mainTabCrossfade"
                        ) { tab ->
                            when (tab) {
                                MainTab.PRISM -> PrismWorkspaceScreen(
                                    uiState = uiState,
                                    onToggleTheme = viewModel::toggleTheme,
                                    onOpenHistory = {
                                        viewModel.onHistoryDrawerOpened()
                                        scope.launch { drawerState.open() }
                                    },
                                    onAddAnotherLink = viewModel::addAnotherLinkRow,
                                    onFocusCard = viewModel::focusCard,
                                    onCardUrlChanged = viewModel::onCardUrlChanged,
                                    onCardRemoveOrClear = viewModel::removeOrClearCard,
                                    onCardSubmitUrl = viewModel::submitCardUrl,
                                    onCardCancelFetch = viewModel::cancelCardFetch,
                                    onCardSelectMediaTab = viewModel::selectCardMediaTab,
                                    onCardSelectVideoQuality = viewModel::selectCardVideoQuality,
                                    onCardToggleIncludeAudio = viewModel::setCardIncludeAudio,
                                    onCardSelectAudioBitrate = viewModel::selectCardAudioBitrate,
                                    onCardToggleEmbedCover = viewModel::setCardEmbedCover,
                                    onCardDownloadClick = viewModel::enqueueCardDownload,
                                    onCardCancelDownload = { cardId -> viewModel.cancelCardDownload(cardId) },
                                    onOpenCookieConnect = { loginUrl -> viewModel.openCookieConnectDialog(loginUrl) },
                                    onCardSelectSubtitleLanguage = { cardId, code ->
                                        viewModel.loadLayer1Transcript(cardId, code)
                                    },
                                    onCardTranscriptSearchChanged = viewModel::updateCardTranscriptSearch,
                                    onCardToggleTimestamps = viewModel::toggleCardTranscriptTimestamps,
                                    onCardSaveTxt = viewModel::saveCardTranscriptTxt,
                                    onCardSaveSrt = viewModel::saveCardTranscriptSrt,
                                    onCardGenerateOfflineTranscript = viewModel::generateCardOfflineTranscript,
                                    onCardCancelTranscript = viewModel::cancelCardTranscript,
                                    onOpenCoverLightbox = viewModel::openCoverLightbox,
                                    onLocalMediaPicked = viewModel::startLocalMediaTranscription,
                                    onCancelLocalTranscript = viewModel::cancelLocalTranscription,
                                    onDismissLocalTranscript = viewModel::dismissLocalTranscript,
                                    onLocalTranscriptSearchChanged = viewModel::updateLocalTranscriptSearch,
                                    onLocalToggleTimestamps = viewModel::toggleLocalTranscriptTimestamps,
                                    onLocalSaveTxt = viewModel::saveLocalTranscriptTxt,
                                    onLocalSaveSrt = viewModel::saveLocalTranscriptSrt,
                                    onToast = viewModel::postMessage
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
                                    onConnectCookies = { viewModel.openCookieConnectDialog() },
                                    onClearCookies = viewModel::clearLocalCookies,
                                    onPickCustomFolder = viewModel::setCustomDownloadFolder,
                                    onResetFolder = viewModel::resetDownloadFolder
                                )
                            }
                        }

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

                        FloatingGlassBottomBar(
                            activeTab = uiState.activeMainTab,
                            savedCount = uiState.savedItems.size,
                            primaryAccent = uiState.primaryAccent,
                            secondaryAccent = uiState.secondaryAccent,
                            onSelectTab = viewModel::selectMainTab,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        if (uiState.showCookieWebView) {
                            CookieWebViewDialog(
                                initialUrl = uiState.cookieWebViewUrl,
                                primaryAccent = uiState.primaryAccent,
                                onDismiss = viewModel::dismissCookieConnectDialog,
                                onSaveCookies = viewModel::saveCookiesFromWebView
                            )
                        }

                        uiState.lightboxCover?.let { cover ->
                            FullscreenCoverLightbox(
                                cover = cover,
                                primaryAccent = uiState.primaryAccent,
                                secondaryAccent = uiState.secondaryAccent,
                                onDismiss = viewModel::closeCoverLightbox,
                                onSaveCover = {
                                    viewModel.downloadCoverDirect(null, cover.sourceMetadata)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
