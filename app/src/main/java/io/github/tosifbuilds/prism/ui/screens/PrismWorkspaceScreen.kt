package io.github.tosifbuilds.prism.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.tosifbuilds.prism.R
import io.github.tosifbuilds.prism.model.AudioBitrateOption
import io.github.tosifbuilds.prism.model.CardDownloadState
import io.github.tosifbuilds.prism.model.MediaMetadata
import io.github.tosifbuilds.prism.model.MediaTab
import io.github.tosifbuilds.prism.model.SubtitleTrack
import io.github.tosifbuilds.prism.model.TranscriptCue
import io.github.tosifbuilds.prism.model.VideoQualityOption
import io.github.tosifbuilds.prism.ui.LinkCardState
import io.github.tosifbuilds.prism.ui.PrismUiState
import io.github.tosifbuilds.prism.ui.PrismViewModel
import io.github.tosifbuilds.prism.ui.components.GlassCard
import io.github.tosifbuilds.prism.ui.components.PrismConnectedModeGroup
import io.github.tosifbuilds.prism.ui.components.PrismLoadingIndicator
import io.github.tosifbuilds.prism.ui.components.PrismWavyProgressIndicator
import io.github.tosifbuilds.prism.ui.components.TranscriptPreviewPlayPill
import io.github.tosifbuilds.prism.ui.components.TranscriptWavySeekBar
import io.github.tosifbuilds.prism.ui.components.rememberTranscriptAudioController
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass
import io.github.tosifbuilds.prism.ui.theme.MintSignal

@Composable
fun PrismWorkspaceScreen(
    uiState: PrismUiState,
    onToggleTheme: () -> Unit,
    onOpenHistory: () -> Unit,
    onAddAnotherLink: () -> Unit,
    onFocusCard: (String, Boolean) -> Unit,
    onCardUrlChanged: (String, String, Boolean) -> Unit,
    onCardRemoveOrClear: (String) -> Unit,
    onCardSubmitUrl: (String) -> Unit,
    onCardCancelFetch: (String) -> Unit,
    onCardSelectMediaTab: (String, MediaTab) -> Unit,
    onCardSelectVideoQuality: (String, VideoQualityOption) -> Unit,
    onCardToggleIncludeAudio: (String, Boolean) -> Unit,
    onCardSelectAudioBitrate: (String, AudioBitrateOption) -> Unit,
    onCardToggleEmbedCover: (String, Boolean) -> Unit,
    onCardDownloadClick: (String) -> Unit,
    onCardCancelDownload: (String) -> Unit,
    onOpenCookieConnect: (String) -> Unit,
    onCardSelectSubtitleLanguage: (String, String) -> Unit,
    onCardTranscriptSearchChanged: (String, String) -> Unit,
    onCardToggleTimestamps: (String) -> Unit,
    onCardSaveTxt: (String) -> Unit,
    onCardSaveSrt: (String) -> Unit,
    onCardGenerateOfflineTranscript: (String) -> Unit,
    onCardCancelTranscript: (String) -> Unit,
    onCardRequestAudioPreview: (String) -> Unit,
    onOpenCoverLightbox: (MediaMetadata, String) -> Unit,
    onLocalMediaPicked: (Uri) -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val workspaceListState = rememberLazyListState()

    // Smoothly bring index 0 into view whenever a new link or local file is prepended
    LaunchedEffect(uiState.scrollToTopNonce) {
        if (uiState.scrollToTopNonce > 0) {
            workspaceListState.animateScrollToItem(0)
        }
    }

    val localMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onLocalMediaPicked(pickedUri)
        }
    }

    val animatedPrimary by animateColorAsState(
        targetValue = uiState.primaryAccent,
        animationSpec = tween(700),
        label = "workspacePrimary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = uiState.secondaryAccent,
        animationSpec = tween(700),
        label = "workspaceSecondary"
    )

    val activeCard = uiState.activeCard
    val headerPlatform = when {
        activeCard.isLocalFile -> "Local File"
        activeCard.urlInput.isBlank() -> "Ready for any link"
        else -> activeCard.platformBrand.name
    }

    val linkInputCards = remember(uiState.cards) {
        uiState.cards.filterNot { it.isLocalFile }
    }

    val displayCards = remember(uiState.cards, uiState.hasSavedCookies, uiState.useSessionCookies) {
        uiState.cards.filter { card ->
            card.isLocalFile ||
                card.metadata != null ||
                card.isFetchingMetadata ||
                card.errorMessage != null ||
                (card.shouldShowCookieBar && (!uiState.hasSavedCookies || !uiState.useSessionCookies))
        }
    }

    LazyColumn(
        state = workspaceListState,
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Compact Frosted Glass Header Row with History + Theme Toggle
        item(key = "header") {
            PrismTopHeader(
                platformName = headerPlatform,
                hasActivePlatform = activeCard.isLocalFile || activeCard.urlInput.isNotBlank(),
                isDarkTheme = uiState.isDarkTheme,
                historyCount = uiState.historyEntries.size,
                primaryAccent = animatedPrimary,
                onOpenHistory = onOpenHistory,
                onToggleTheme = onToggleTheme
            )
        }

        // 2. Multi-Link Dynamic Input Glass Card (newest rows stacked on top)
        item(key = "link_inputs") {
            GlassCard(
                accentHighlight = animatedPrimary,
                contentPadding = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (linkInputCards.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = glass.innerFill,
                            border = BorderStroke(1.dp, glass.subtleDivider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onAddAnotherLink)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Link,
                                    contentDescription = null,
                                    tint = animatedPrimary
                                )
                                Text(
                                    text = "Paste a video or story link...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = glass.textSecondary
                                )
                            }
                        }
                    } else {
                        linkInputCards.forEachIndexed { idx, card ->
                            val cardAccent by animateColorAsState(
                                targetValue = card.primaryAccent,
                                animationSpec = tween(550),
                                label = "inputAccent_${card.id}"
                            )
                            val cardSecondary by animateColorAsState(
                                targetValue = card.secondaryAccent,
                                animationSpec = tween(550),
                                label = "inputSec_${card.id}"
                            )

                            OutlinedTextField(
                                value = card.urlInput,
                                onValueChange = { onCardUrlChanged(card.id, it, false) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                placeholder = {
                                    Text(
                                        text = if (idx == 0) {
                                            "Paste any video or story link..."
                                        } else {
                                            "Earlier link..."
                                        },
                                        color = glass.textSecondary.copy(alpha = 0.8f),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Link,
                                        contentDescription = null,
                                        tint = cardAccent
                                    )
                                },
                                trailingIcon = {
                                    if (card.urlInput.isBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(end = 6.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = cardAccent.copy(alpha = if (glass.isDark) 0.22f else 0.14f),
                                                border = BorderStroke(1.dp, cardAccent.copy(alpha = 0.42f)),
                                                modifier = Modifier.clickable {
                                                    val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                                                    if (clip.isNotEmpty()) {
                                                        onCardUrlChanged(card.id, clip, true)
                                                        focusManager.clearFocus()
                                                    }
                                                }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.ContentPaste,
                                                        contentDescription = "Paste",
                                                        tint = cardAccent,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "Paste",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = glass.textPrimary
                                                    )
                                                }
                                            }
                                            if (uiState.cards.size > 1) {
                                                IconButton(
                                                    onClick = { onCardRemoveOrClear(card.id) },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Close,
                                                        contentDescription = "Remove",
                                                        tint = glass.textSecondary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(end = 4.dp)
                                        ) {
                                            IconButton(
                                                onClick = { onCardRemoveOrClear(card.id) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = "Clear",
                                                    tint = glass.textSecondary,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.linearGradient(listOf(cardAccent, cardSecondary))
                                                    )
                                                    .clickable {
                                                        focusManager.clearFocus()
                                                        onCardSubmitUrl(card.id)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                                    contentDescription = "Fetch",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        focusManager.clearFocus()
                                        onCardSubmitUrl(card.id)
                                    }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = glass.innerFill,
                                    unfocusedContainerColor = glass.innerFill.copy(alpha = 0.55f),
                                    focusedBorderColor = cardAccent,
                                    unfocusedBorderColor = glass.subtleDivider,
                                    focusedTextColor = glass.textPrimary,
                                    unfocusedTextColor = glass.textPrimary,
                                    cursorColor = cardSecondary
                                )
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = uiState.canAddAnotherLink && linkInputCards.isNotEmpty(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = animatedPrimary.copy(alpha = if (glass.isDark) 0.16f else 0.10f),
                            border = BorderStroke(1.dp, animatedPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onAddAnotherLink)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = animatedPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Add another link",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = glass.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Action Row: Unified Local Video/Audio picker + Queue status badge
        item(key = "actions_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = glass.cardFillTop,
                    border = BorderStroke(1.dp, glass.specularTopEdge),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            localMediaPicker.launch(arrayOf("video/*", "audio/*"))
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VideoFile,
                            contentDescription = null,
                            tint = animatedPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "Local Video / Audio",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = glass.textPrimary
                        )
                    }
                }

                if (uiState.activeDownloadCount > 0 || uiState.queuedDownloadCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = animatedPrimary.copy(alpha = if (glass.isDark) 0.22f else 0.14f),
                        border = BorderStroke(1.dp, animatedPrimary.copy(alpha = 0.4f))
                    ) {
                        val label = if (uiState.queuedDownloadCount > 0) {
                            "${uiState.activeDownloadCount} active • ${uiState.queuedDownloadCount} queued"
                        } else {
                            "${uiState.activeDownloadCount} active"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = animatedPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // 4. Unified Media Cards (newest prepended at index 0) or Idle Hero Card
        if (displayCards.isNotEmpty()) {
            items(displayCards, key = { it.id }) { card ->
                LinkMediaGlassCard(
                    card = card,
                    isActiveFocused = card.id == uiState.activeCardId,
                    hasSavedCookies = uiState.hasSavedCookies,
                    useSessionCookies = uiState.useSessionCookies,
                    isOfflineModelReady = uiState.isOfflineModelReady,
                    onFocusToggleExpand = { onFocusCard(card.id, true) },
                    onFocus = { onFocusCard(card.id, false) },
                    onRemoveCard = { onCardRemoveOrClear(card.id) },
                    onCancelFetch = { onCardCancelFetch(card.id) },
                    onOpenCookieConnect = { onOpenCookieConnect(card.platformBrand.loginUrl) },
                    onSelectMediaTab = { tab -> onCardSelectMediaTab(card.id, tab) },
                    onSelectVideoQuality = { q -> onCardSelectVideoQuality(card.id, q) },
                    onToggleIncludeAudio = { v -> onCardToggleIncludeAudio(card.id, v) },
                    onSelectAudioBitrate = { b -> onCardSelectAudioBitrate(card.id, b) },
                    onToggleEmbedCover = { v -> onCardToggleEmbedCover(card.id, v) },
                    onDownloadClick = { onCardDownloadClick(card.id) },
                    onCancelDownload = { onCardCancelDownload(card.id) },
                    onSelectSubtitleLanguage = { code -> onCardSelectSubtitleLanguage(card.id, code) },
                    onTranscriptSearchChanged = { q -> onCardTranscriptSearchChanged(card.id, q) },
                    onToggleTimestamps = { onCardToggleTimestamps(card.id) },
                    onCopyTranscript = onToast,
                    onSaveTxt = { onCardSaveTxt(card.id) },
                    onSaveSrt = { onCardSaveSrt(card.id) },
                    onGenerateOfflineTranscript = { onCardGenerateOfflineTranscript(card.id) },
                    onCancelTranscript = { onCardCancelTranscript(card.id) },
                    onRequestAudioPreview = { onCardRequestAudioPreview(card.id) },
                    onOpenCoverLightbox = onOpenCoverLightbox
                )
            }
        } else {
            item(key = "idle_hero") {
                IdleHeroCard(
                    primaryAccent = animatedPrimary,
                    secondaryAccent = animatedSecondary
                )
            }
        }
    }
}

@Composable
private fun PrismTopHeader(
    platformName: String,
    hasActivePlatform: Boolean,
    isDarkTheme: Boolean,
    historyCount: Int,
    primaryAccent: Color,
    onOpenHistory: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val glass = LocalPrismGlass.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            shape = CircleShape,
            color = glass.cardFillTop,
            border = BorderStroke(1.dp, glass.specularTopEdge),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Row(
                modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.prism_launcher_icon),
                    contentDescription = "Prism",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                )
                Text(
                    text = "Prism",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(primaryAccent)
                )
                Text(
                    text = platformName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (hasActivePlatform) primaryAccent else glass.textSecondary,
                    fontWeight = if (hasActivePlatform) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = CircleShape,
                color = glass.cardFillTop,
                border = BorderStroke(1.dp, glass.specularTopEdge),
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenHistory)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = "History",
                        tint = glass.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    if (historyCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 9.dp, end = 9.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(primaryAccent)
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = glass.cardFillTop,
                border = BorderStroke(1.dp, glass.specularTopEdge),
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleTheme)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = "Toggle theme",
                        tint = glass.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdleHeroCard(
    primaryAccent: Color,
    secondaryAccent: Color
) {
    val glass = LocalPrismGlass.current

    GlassCard(
        accentHighlight = primaryAccent,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.prism_logo_wordmark),
                contentDescription = "Prism",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(144.dp)
                    .fillMaxWidth(0.64f)
            )

            Text(
                text = "Ready for any link",
                style = MaterialTheme.typography.headlineMedium,
                color = glass.textPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Paste multiple links or pick a local video to save MP4, MP3, transcripts, or HD covers.",
                style = MaterialTheme.typography.bodyLarge,
                color = glass.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IdleCapabilityPill(icon = Icons.Outlined.Movie, label = "Video", accent = primaryAccent)
                IdleCapabilityPill(icon = Icons.Outlined.AudioFile, label = "Audio", accent = secondaryAccent)
                IdleCapabilityPill(icon = Icons.Outlined.Description, label = "Text", accent = primaryAccent)
                IdleCapabilityPill(icon = Icons.Outlined.Image, label = "Cover", accent = secondaryAccent)
            }
        }
    }
}

@Composable
private fun IdleCapabilityPill(
    icon: ImageVector,
    label: String,
    accent: Color
) {
    val glass = LocalPrismGlass.current
    Surface(
        shape = CircleShape,
        color = glass.innerFill,
        border = BorderStroke(1.dp, glass.subtleDivider)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = glass.textPrimary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkMediaGlassCard(
    card: LinkCardState,
    isActiveFocused: Boolean,
    hasSavedCookies: Boolean,
    useSessionCookies: Boolean,
    isOfflineModelReady: Boolean,
    onFocusToggleExpand: () -> Unit,
    onFocus: () -> Unit,
    onRemoveCard: () -> Unit,
    onCancelFetch: () -> Unit,
    onOpenCookieConnect: () -> Unit,
    onSelectMediaTab: (MediaTab) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onToggleIncludeAudio: (Boolean) -> Unit,
    onSelectAudioBitrate: (AudioBitrateOption) -> Unit,
    onToggleEmbedCover: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onSelectSubtitleLanguage: (String) -> Unit,
    onTranscriptSearchChanged: (String) -> Unit,
    onToggleTimestamps: () -> Unit,
    onCopyTranscript: (String) -> Unit,
    onSaveTxt: () -> Unit,
    onSaveSrt: () -> Unit,
    onGenerateOfflineTranscript: () -> Unit,
    onCancelTranscript: () -> Unit,
    onRequestAudioPreview: () -> Unit,
    onOpenCoverLightbox: (MediaMetadata, String) -> Unit
) {
    val glass = LocalPrismGlass.current
    val primaryAccent by animateColorAsState(
        targetValue = card.primaryAccent,
        animationSpec = tween(600),
        label = "cardPrimary_${card.id}"
    )
    val secondaryAccent by animateColorAsState(
        targetValue = card.secondaryAccent,
        animationSpec = tween(600),
        label = "cardSecondary_${card.id}"
    )

    val showCookieBar = card.shouldShowCookieBar && (!hasSavedCookies || !useSessionCookies)
    val meta = card.metadata

    GlassCard(
        accentHighlight = if (isActiveFocused) primaryAccent else primaryAccent.copy(alpha = 0.45f),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Expressive wavy fetching bar when no preview yet
            if (card.isFetchingMetadata && meta == null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrismWavyProgressIndicator(
                        progress = null,
                        color = primaryAccent,
                        trackColor = glass.subtleDivider,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PrismLoadingIndicator(
                                color = primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Reading ${card.platformBrand.name} link...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryAccent,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onCancelFetch)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Friendly error banner
            if (card.errorMessage != null && !card.isFetchingMetadata) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFEF4444).copy(alpha = if (glass.isDark) 0.16f else 0.10f),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f))
                ) {
                    Text(
                        text = card.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (glass.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Subtle Cookie Bar (only for Stories / private links / gated preview auth error)
            if (showCookieBar) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = glass.innerFill,
                    border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LockOpen,
                                contentDescription = null,
                                tint = primaryAccent,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "Private or gated? Sign in to unlock full media.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = primaryAccent,
                            modifier = Modifier.clickable(onClick = onOpenCookieConnect)
                        ) {
                            Text(
                                text = "Connect",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (meta != null) {
                // Collapsible Card Header (tapping morphs wave colors & toggles expand)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onFocusToggleExpand)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!card.isExpanded && !meta.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = meta.thumbnailUrl,
                            contentDescription = meta.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(glass.innerFill)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(primaryAccent)
                            )
                            Text(
                                text = meta.platformName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = primaryAccent
                            )
                            if (card.downloadState == CardDownloadState.QUEUED) {
                                Text(
                                    text = "• Queued",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.textSecondary
                                )
                            } else if (card.downloadState == CardDownloadState.DOWNLOADING) {
                                Text(
                                    text = "• ${card.downloadProgress.toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = primaryAccent
                                )
                            } else if (card.downloadState == CardDownloadState.COMPLETED) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Saved",
                                    tint = MintSignal,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Text(
                            text = meta.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = glass.textPrimary,
                            maxLines = if (card.isExpanded) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        val subLine = buildString {
                            append(meta.uploader)
                            if (!meta.viewCountText.isNullOrBlank()) {
                                append(" • ")
                                append(meta.viewCountText)
                            }
                            if (card.isLocalFile && meta.durationText.isNotBlank()) {
                                append(" • ")
                                append(meta.durationText)
                            }
                        }
                        Text(
                            text = subLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (card.isLocalFile) {
                        IconButton(
                            onClick = onRemoveCard,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close",
                                tint = glass.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Icon(
                        imageVector = if (card.isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (card.isExpanded) "Collapse" else "Expand",
                        tint = glass.textSecondary
                    )
                }

                // Expanded Card Body
                AnimatedVisibility(
                    visible = card.isExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                onClick = onFocus
                            ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Thumbnail preview on Video / Audio / Text tabs
                        if (card.selectedMediaTab != MediaTab.COVER && !meta.thumbnailUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(glass.innerFill)
                            ) {
                                AsyncImage(
                                    model = meta.thumbnailUrl,
                                    contentDescription = meta.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (meta.durationText.isNotBlank()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.68f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = meta.durationText,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Official Material 3 Expressive Connected Button Group
                        PrismConnectedModeGroup(
                            tabs = card.availableTabs,
                            selectedTab = card.selectedMediaTab,
                            primaryAccent = primaryAccent,
                            onSelectTab = onSelectMediaTab
                        )

                        // Active Download / Conversion Wavy Progress Bar + Cancel
                        AnimatedVisibility(
                            visible = card.downloadState == CardDownloadState.DOWNLOADING ||
                                card.downloadState == CardDownloadState.QUEUED,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = glass.innerFill,
                                border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = card.downloadStatusText.ifBlank {
                                                    if (card.isQueued) "Queued" else "Working..."
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = glass.textPrimary
                                            )
                                            if (card.downloadSpeedLabel.isNotBlank()) {
                                                Text(
                                                    text = card.downloadSpeedLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = primaryAccent
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onCancelDownload,
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.6f)),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(
                                                text = "Cancel",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = glass.textPrimary
                                            )
                                        }
                                    }

                                    if (card.isDownloading) {
                                        PrismWavyProgressIndicator(
                                            progress = (card.downloadProgress / 100f).coerceIn(0.02f, 1f),
                                            color = primaryAccent,
                                            trackColor = glass.subtleDivider,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // Skeleton quality pills while Stage 2 format fetch runs
                        if (meta.isPreviewOnly && card.isFetchingMetadata && card.selectedMediaTab != MediaTab.COVER && !card.isLocalFile) {
                            QualitySkeletonRow(
                                primaryAccent = primaryAccent,
                                onCancelClick = onCancelFetch
                            )
                        } else {
                            when (card.selectedMediaTab) {
                                MediaTab.VIDEO -> {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        meta.videoQualities.forEach { option ->
                                            SelectableOptionChip(
                                                title = option.label,
                                                subtitle = option.sizeText,
                                                selected = card.selectedVideoQuality?.height == option.height,
                                                primaryAccent = primaryAccent,
                                                onClick = { onSelectVideoQuality(option) }
                                            )
                                        }
                                    }

                                    GlassToggleRow(
                                        title = "Include audio",
                                        subtitle = if (card.includeAudioInVideo) "Full video with sound" else "Muted video stream for editing",
                                        checked = card.includeAudioInVideo,
                                        accent = primaryAccent,
                                        onCheckedChange = onToggleIncludeAudio
                                    )

                                    if (!card.isDownloading && !card.isQueued && !meta.isPreviewOnly) {
                                        PrimaryGradientDownloadButton(
                                            text = "Download",
                                            primaryAccent = primaryAccent,
                                            secondaryAccent = secondaryAccent,
                                            onClick = onDownloadClick
                                        )
                                    }
                                }

                                MediaTab.AUDIO -> {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        meta.audioBitrates.forEach { option ->
                                            SelectableOptionChip(
                                                title = option.label,
                                                subtitle = option.sizeText,
                                                selected = card.selectedAudioBitrate?.kbps == option.kbps,
                                                primaryAccent = primaryAccent,
                                                onClick = { onSelectAudioBitrate(option) }
                                            )
                                        }
                                    }

                                    if (!card.isLocalFile) {
                                        GlassToggleRow(
                                            title = "Embed cover art",
                                            subtitle = "Include artwork and track metadata in MP3",
                                            checked = card.embedCoverArtInAudio,
                                            accent = primaryAccent,
                                            onCheckedChange = onToggleEmbedCover
                                        )
                                    }

                                    if (!card.isDownloading && !card.isQueued && !meta.isPreviewOnly) {
                                        PrimaryGradientDownloadButton(
                                            text = if (card.isLocalFile) "Convert to MP3" else "Download",
                                            primaryAccent = primaryAccent,
                                            secondaryAccent = secondaryAccent,
                                            onClick = onDownloadClick
                                        )
                                    }
                                }

                                MediaTab.TEXT -> {
                                    TranscriptReaderSection(
                                        cardKey = card.id,
                                        audioUri = card.audioPreviewUri ?: card.localUri,
                                        fallbackDurationSeconds = meta.durationSeconds,
                                        isResolvingAudio = card.isResolvingAudioPreview,
                                        onRequestAudioPreview = onRequestAudioPreview,
                                        cues = card.transcriptCues,
                                        detectedLanguageLabel = card.detectedLanguageLabel,
                                        isLoading = card.isLoadingTranscript,
                                        progress = card.transcriptProgress,
                                        statusText = card.transcriptStatusText,
                                        searchQuery = card.transcriptSearchQuery,
                                        showTimestamps = card.showTranscriptTimestamps,
                                        noEmbeddedCaptions = card.noEmbeddedCaptions,
                                        isOfflineModelReady = isOfflineModelReady,
                                        errorMessage = card.transcriptError,
                                        availableTracks = card.availableSubtitleTracks,
                                        selectedTrackCode = card.selectedSubtitleCode,
                                        primaryAccent = primaryAccent,
                                        secondaryAccent = secondaryAccent,
                                        onCancel = onCancelTranscript,
                                        onSelectLanguage = onSelectSubtitleLanguage,
                                        onSearchChanged = onTranscriptSearchChanged,
                                        onToggleTimestamps = onToggleTimestamps,
                                        onCopy = onCopyTranscript,
                                        onSaveTxt = onSaveTxt,
                                        onSaveSrt = onSaveSrt,
                                        onGenerateOffline = onGenerateOfflineTranscript
                                    )
                                }

                                MediaTab.COVER -> {
                                    NativeAspectCoverTab(
                                        meta = meta,
                                        primaryAccent = primaryAccent,
                                        secondaryAccent = secondaryAccent,
                                        isDownloading = card.isDownloading,
                                        onOpenLightbox = { resLabel ->
                                            onOpenCoverLightbox(meta, resLabel)
                                        },
                                        onDownload = onDownloadClick
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeAspectCoverTab(
    meta: MediaMetadata,
    primaryAccent: Color,
    secondaryAccent: Color,
    isDownloading: Boolean,
    onOpenLightbox: (String) -> Unit,
    onDownload: () -> Unit
) {
    val glass = LocalPrismGlass.current
    var intrinsicW by remember(meta.thumbnailUrl) { mutableIntStateOf(meta.mediaWidth) }
    var intrinsicH by remember(meta.thumbnailUrl) { mutableIntStateOf(meta.mediaHeight) }

    val ratio = if (intrinsicW > 0 && intrinsicH > 0) {
        (intrinsicW.toFloat() / intrinsicH.toFloat()).coerceIn(0.45f, 2.4f)
    } else {
        16f / 9f
    }

    val orientationLabel = when {
        intrinsicW <= 0 || intrinsicH <= 0 -> "Original Ratio"
        intrinsicW.toFloat() / intrinsicH.toFloat() >= 1.15f -> "Horizontal"
        intrinsicH.toFloat() / intrinsicW.toFloat() >= 1.15f -> "Vertical"
        else -> "Square"
    }

    val resBadgeText = if (intrinsicW > 0 && intrinsicH > 0) {
        "$intrinsicW × $intrinsicH • $orientationLabel"
    } else {
        meta.thumbnailResolutionText ?: "HD Cover"
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!meta.thumbnailUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = if (glass.isDark) 0.42f else 0.08f))
                    .border(1.dp, glass.subtleDivider, RoundedCornerShape(20.dp))
                    .clickable { onOpenLightbox(resBadgeText) },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = meta.thumbnailUrl,
                    contentDescription = meta.title,
                    contentScale = ContentScale.Fit,
                    onSuccess = { state ->
                        val w = state.result.drawable.intrinsicWidth
                        val h = state.result.drawable.intrinsicHeight
                        if (w > 0 && h > 0) {
                            intrinsicW = w
                            intrinsicH = h
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 420.dp)
                        .aspectRatio(ratio)
                )

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = resBadgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.64f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fullscreen,
                            contentDescription = "Fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            if (!isDownloading) {
                PrimaryGradientDownloadButton(
                    text = "Save HD Cover",
                    primaryAccent = primaryAccent,
                    secondaryAccent = secondaryAccent,
                    onClick = onDownload
                )
            }
        }
    }
}

@Composable
private fun TranscriptReaderSection(
    cardKey: String,
    audioUri: String?,
    fallbackDurationSeconds: Int,
    isResolvingAudio: Boolean,
    onRequestAudioPreview: () -> Unit,
    cues: List<TranscriptCue>,
    detectedLanguageLabel: String?,
    isLoading: Boolean,
    progress: Float,
    statusText: String,
    searchQuery: String,
    showTimestamps: Boolean,
    noEmbeddedCaptions: Boolean,
    isOfflineModelReady: Boolean,
    errorMessage: String?,
    availableTracks: List<SubtitleTrack>,
    selectedTrackCode: String?,
    primaryAccent: Color,
    secondaryAccent: Color,
    onCancel: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSearchChanged: (String) -> Unit,
    onToggleTimestamps: () -> Unit,
    onCopy: (String) -> Unit,
    onSaveTxt: () -> Unit,
    onSaveSrt: () -> Unit,
    onGenerateOffline: () -> Unit
) {
    val glass = LocalPrismGlass.current
    val clipboard = LocalClipboardManager.current
    var showLangMenu by remember { mutableStateOf(false) }

    val audioController = rememberTranscriptAudioController(
        cardKey = cardKey,
        audioUri = audioUri,
        fallbackDurationSeconds = fallbackDurationSeconds,
        isResolvingStream = isResolvingAudio,
        onRequestStreamResolve = onRequestAudioPreview
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Live wavy progress bar shown both while preparing AND while streaming 30s Whisper chunks
        if (isLoading) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = glass.innerFill,
                border = BorderStroke(1.dp, glass.subtleDivider)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            PrismLoadingIndicator(
                                color = primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = statusText.ifBlank { "Working..." },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = glass.textPrimary
                            )
                        }
                        TextButton(
                            onClick = onCancel,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Cancel", color = primaryAccent)
                        }
                    }
                    PrismWavyProgressIndicator(
                        progress = if (progress > 0f) (progress / 100f).coerceIn(0.03f, 1f) else null,
                        color = primaryAccent,
                        trackColor = glass.subtleDivider,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (cues.isNotEmpty()) {
            val filteredCues = remember(cues, searchQuery) {
                PrismViewModel.filterCues(cues, searchQuery)
            }
            val transcriptListState = rememberLazyListState()

            val activeCueIndex = remember(filteredCues, audioController.currentPositionMs, audioController.hasStarted) {
                if (!audioController.hasStarted) {
                    -1
                } else {
                    val pos = audioController.currentPositionMs
                    filteredCues.indexOfLast { pos >= it.startMs && pos <= (it.endMs + 450L) }
                        .takeIf { it >= 0 }
                        ?: filteredCues.indexOfLast { pos >= it.startMs }
                }
            }

            LaunchedEffect(activeCueIndex, audioController.isPlaying) {
                if (audioController.isPlaying && activeCueIndex >= 0 && activeCueIndex < filteredCues.size) {
                    transcriptListState.animateScrollToItem((activeCueIndex - 1).coerceAtLeast(0))
                }
            }

            val activeLangLabel = remember(availableTracks, selectedTrackCode, detectedLanguageLabel) {
                availableTracks.firstOrNull { it.code == selectedTrackCode }?.label
                    ?: detectedLanguageLabel
                    ?: selectedTrackCode?.uppercase()
                    ?: "${cues.size} lines"
            }

            // Header bar: Language pill | Preview Play/Pause pill | 00:00 timestamp toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (availableTracks.isNotEmpty()) {
                    Box {
                        Surface(
                            shape = CircleShape,
                            color = glass.innerFill,
                            border = BorderStroke(1.dp, glass.subtleDivider),
                            modifier = Modifier.clickable(enabled = availableTracks.size > 1) {
                                showLangMenu = true
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = "Language",
                                    tint = primaryAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = activeLangLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = glass.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showLangMenu,
                            onDismissRequest = { showLangMenu = false }
                        ) {
                            availableTracks.forEach { track ->
                                DropdownMenuItem(
                                    text = { Text(track.label) },
                                    onClick = {
                                        showLangMenu = false
                                        onSelectLanguage(track.code)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = glass.innerFill,
                        border = BorderStroke(1.dp, glass.subtleDivider)
                    ) {
                        Text(
                            text = detectedLanguageLabel?.let { "$it • ${cues.size}" } ?: "${cues.size} lines",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TranscriptPreviewPlayPill(
                        controller = audioController,
                        primaryAccent = primaryAccent
                    )

                    Surface(
                        shape = CircleShape,
                        color = if (showTimestamps) {
                            primaryAccent.copy(alpha = if (glass.isDark) 0.24f else 0.14f)
                        } else {
                            glass.innerFill
                        },
                        border = BorderStroke(
                            1.dp,
                            if (showTimestamps) primaryAccent.copy(alpha = 0.55f) else glass.subtleDivider
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onToggleTimestamps)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = "Timestamps",
                                tint = if (showTimestamps) primaryAccent else glass.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "00:00",
                                style = MaterialTheme.typography.labelMedium,
                                color = glass.textPrimary
                            )
                        }
                    }
                }
            }

            // Inline Expressive Wavy Seekbar when preview playback is active
            AnimatedVisibility(
                visible = audioController.hasStarted,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                TranscriptWavySeekBar(
                    currentPositionMs = audioController.currentPositionMs,
                    durationMs = audioController.durationMs,
                    primaryAccent = primaryAccent,
                    onSeekToMs = audioController.onSeekToMs
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChanged,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = {
                    Text(
                        text = "Search in transcript...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = "${filteredCues.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = primaryAccent
                            )
                            IconButton(
                                onClick = { onSearchChanged("") },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = glass.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = glass.innerFill,
                    unfocusedContainerColor = glass.innerFill.copy(alpha = 0.55f),
                    focusedBorderColor = primaryAccent,
                    unfocusedBorderColor = glass.subtleDivider,
                    focusedTextColor = glass.textPrimary,
                    unfocusedTextColor = glass.textPrimary
                )
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = glass.innerFill,
                border = BorderStroke(1.dp, glass.subtleDivider)
            ) {
                if (filteredCues.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching lines",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        state = transcriptListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 280.dp),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(filteredCues) { index, cue ->
                            val isActiveCue = index == activeCueIndex
                            val bgColor by animateColorAsState(
                                targetValue = if (isActiveCue) {
                                    primaryAccent.copy(alpha = if (glass.isDark) 0.24f else 0.14f)
                                } else {
                                    Color.Transparent
                                },
                                animationSpec = tween(200),
                                label = "cueBg_$index"
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bgColor)
                                    .then(
                                        if (isActiveCue) {
                                            Modifier.border(
                                                1.dp,
                                                primaryAccent.copy(alpha = 0.45f),
                                                RoundedCornerShape(12.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { audioController.onSeekToMs(cue.startMs) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (showTimestamps) {
                                    Text(
                                        text = cue.timestampLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isActiveCue) FontWeight.Bold else FontWeight.Medium,
                                        color = primaryAccent,
                                        modifier = Modifier.padding(top = 1.dp)
                                    )
                                }
                                Text(
                                    text = highlightQuery(cue.text, searchQuery, primaryAccent),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isActiveCue) FontWeight.SemiBold else FontWeight.Normal,
                                    color = glass.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TranscriptActionPill(
                    icon = Icons.Outlined.ContentCopy,
                    label = "Copy",
                    primaryAccent = primaryAccent,
                    onClick = {
                        val formatted = filteredCues.joinToString("\n") { c ->
                            if (showTimestamps) "[${c.timestampLabel}] ${c.text}" else c.text
                        }
                        clipboard.setText(AnnotatedString(formatted))
                        onCopy("Copied transcript")
                    },
                    modifier = Modifier.weight(1f)
                )
                TranscriptActionPill(
                    icon = Icons.Outlined.Download,
                    label = "Save .TXT",
                    primaryAccent = primaryAccent,
                    onClick = onSaveTxt,
                    modifier = Modifier.weight(1f)
                )
                TranscriptActionPill(
                    icon = Icons.Outlined.Description,
                    label = "Save .SRT",
                    primaryAccent = secondaryAccent,
                    onClick = onSaveSrt,
                    modifier = Modifier.weight(1f)
                )
            }
        } else if (!isLoading && noEmbeddedCaptions) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = glass.innerFill,
                border = BorderStroke(1.dp, glass.subtleDivider)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "No built-in captions found",
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary
                    )
                    Text(
                        text = if (isOfflineModelReady) {
                            "Transcribe in 99+ languages directly on your phone — free and offline."
                        } else {
                            "Generate a free offline transcript in 99+ languages. Downloads the 145 MB Whisper pack once."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFF87171)
                        )
                    }
                    Button(
                        onClick = onGenerateOffline,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Offline Transcript")
                    }
                }
            }
        } else if (!isLoading && !errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFEF4444).copy(alpha = if (glass.isDark) 0.16f else 0.10f),
                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f))
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (glass.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun QualitySkeletonRow(
    primaryAccent: Color,
    onCancelClick: () -> Unit
) {
    val glass = LocalPrismGlass.current
    val shimmerTransition = rememberInfiniteTransition(label = "skeletonPulse")
    val pulseAlpha by shimmerTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .alpha(pulseAlpha)
                        .clip(RoundedCornerShape(16.dp))
                        .background(glass.innerFill)
                        .border(1.dp, glass.subtleDivider, RoundedCornerShape(16.dp))
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrismLoadingIndicator(
                    color = primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Finding formats...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary
                )
            }
            Text(
                text = "Cancel",
                style = MaterialTheme.typography.labelMedium,
                color = primaryAccent,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onCancelClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun SelectableOptionChip(
    title: String,
    subtitle: String?,
    selected: Boolean,
    primaryAccent: Color,
    onClick: () -> Unit
) {
    val glass = LocalPrismGlass.current
    val shape = RoundedCornerShape(16.dp)

    Surface(
        shape = shape,
        color = if (selected) {
            primaryAccent.copy(alpha = if (glass.isDark) 0.25f else 0.14f)
        } else {
            glass.innerFill
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) primaryAccent else glass.subtleDivider
        ),
        modifier = Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = glass.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) primaryAccent else glass.textSecondary
                )
            }
        }
    }
}

@Composable
private fun GlassToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val glass = LocalPrismGlass.current

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = glass.innerFill,
        border = BorderStroke(1.dp, glass.subtleDivider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent
                )
            )
        }
    }
}

@Composable
private fun PrimaryGradientDownloadButton(
    text: String,
    primaryAccent: Color,
    secondaryAccent: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(primaryAccent, secondaryAccent)
                )
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Download,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun TranscriptActionPill(
    icon: ImageVector,
    label: String,
    primaryAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val shape = RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = glass.innerFill,
        border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.4f)),
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = primaryAccent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = glass.textPrimary,
                maxLines = 1
            )
        }
    }
}

private fun highlightQuery(
    text: String,
    query: String,
    highlightColor: Color
): AnnotatedString {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var startIndex = 0
        val lowerText = text.lowercase()
        val lowerQuery = trimmed.lowercase()
        while (startIndex < text.length) {
            val matchIndex = lowerText.indexOf(lowerQuery, startIndex)
            if (matchIndex < 0) {
                append(text.substring(startIndex))
                break
            }
            if (matchIndex > startIndex) {
                append(text.substring(startIndex, matchIndex))
            }
            withStyle(
                SpanStyle(
                    color = highlightColor,
                    fontWeight = FontWeight.Bold,
                    background = highlightColor.copy(alpha = 0.18f)
                )
            ) {
                append(text.substring(matchIndex, matchIndex + trimmed.length))
            }
            startIndex = matchIndex + trimmed.length
        }
    }
}
