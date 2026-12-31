package io.github.tosifbuilds.prism.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.getValue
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
import io.github.tosifbuilds.prism.model.MediaMetadata
import io.github.tosifbuilds.prism.model.MediaTab
import io.github.tosifbuilds.prism.model.VideoQualityOption
import io.github.tosifbuilds.prism.ui.PrismUiState
import io.github.tosifbuilds.prism.ui.PrismViewModel
import io.github.tosifbuilds.prism.ui.components.GlassCard
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass

@Composable
fun PrismWorkspaceScreen(
    uiState: PrismUiState,
    onToggleTheme: () -> Unit,
    onUrlChanged: (String, Boolean) -> Unit,
    onClearUrl: () -> Unit,
    onSubmitUrl: () -> Unit,
    onSelectMediaTab: (MediaTab) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onToggleIncludeAudio: (Boolean) -> Unit,
    onSelectAudioBitrate: (AudioBitrateOption) -> Unit,
    onToggleEmbedCover: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit,
    onOpenCookieConnect: () -> Unit,
    onSelectSubtitleLanguage: (String) -> Unit,
    onTranscriptSearchChanged: (String) -> Unit,
    onToggleTimestamps: () -> Unit,
    onCopyTranscript: (String) -> Unit,
    onSaveTxt: () -> Unit,
    onSaveSrt: () -> Unit,
    onGenerateOfflineTranscript: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current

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

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Compact Frosted Glass Header Row
        PrismTopHeader(
            platformName = if (uiState.urlInput.isBlank()) "Ready for any link" else uiState.platformBrand.name,
            hasActivePlatform = uiState.urlInput.isNotBlank(),
            isDarkTheme = uiState.isDarkTheme,
            primaryAccent = animatedPrimary,
            onToggleTheme = onToggleTheme
        )

        // 2. Link Input Frosted Glass Card
        GlassCard(
            accentHighlight = animatedPrimary,
            contentPadding = PaddingValues(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = uiState.urlInput,
                    onValueChange = { onUrlChanged(it, false) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    placeholder = {
                        Text(
                            text = "Paste any video or story link...",
                            color = glass.textSecondary.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = animatedPrimary
                        )
                    },
                    trailingIcon = {
                        if (uiState.urlInput.isBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = animatedPrimary.copy(alpha = if (glass.isDark) 0.22f else 0.14f),
                                border = BorderStroke(1.dp, animatedPrimary.copy(alpha = 0.42f)),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .clickable {
                                        val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                                        if (clip.isNotEmpty()) {
                                            onUrlChanged(clip, true)
                                            focusManager.clearFocus()
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentPaste,
                                        contentDescription = "Paste",
                                        tint = animatedPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Paste",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = glass.textPrimary
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                IconButton(
                                    onClick = onClearUrl,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Clear",
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(animatedPrimary, animatedSecondary)
                                            )
                                        )
                                        .clickable {
                                            focusManager.clearFocus()
                                            onSubmitUrl()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ArrowForward,
                                        contentDescription = "Fetch",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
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
                            onSubmitUrl()
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = glass.innerFill,
                        unfocusedContainerColor = glass.innerFill.copy(alpha = 0.55f),
                        focusedBorderColor = animatedPrimary,
                        unfocusedBorderColor = glass.subtleDivider,
                        focusedTextColor = glass.textPrimary,
                        unfocusedTextColor = glass.textPrimary,
                        cursorColor = animatedSecondary
                    )
                )

                // Fetching bar when no Stage-1 instant preview is shown yet
                AnimatedVisibility(
                    visible = uiState.isFetchingMetadata && uiState.metadata == null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = animatedPrimary,
                            trackColor = glass.subtleDivider
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Reading ${uiState.platformBrand.name} link...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelMedium,
                                color = animatedPrimary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onCancelClick)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Friendly Error Banner
                AnimatedVisibility(
                    visible = uiState.errorMessage != null && !uiState.isFetchingMetadata,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFEF4444).copy(alpha = if (glass.isDark) 0.16f else 0.10f),
                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = uiState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (glass.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // Subtle Cookie Bar (only for Stories / private links / auth errors)
                AnimatedVisibility(
                    visible = uiState.shouldShowCookieBar,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = glass.innerFill,
                        border = BorderStroke(1.dp, animatedPrimary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LockOpen,
                                    contentDescription = null,
                                    tint = animatedPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Story or private link? Sign in to unlock.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = animatedPrimary,
                                modifier = Modifier.clickable(onClick = onOpenCookieConnect)
                            ) {
                                Text(
                                    text = "Connect",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Live Media Card (Stage-1 preview OR Stage-2 full) OR Clean Idle Hero Card
        val meta = uiState.metadata
        if (meta != null) {
            LiveMediaWorkspaceCard(
                metadata = meta,
                uiState = uiState,
                primaryAccent = animatedPrimary,
                secondaryAccent = animatedSecondary,
                onSelectMediaTab = onSelectMediaTab,
                onSelectVideoQuality = onSelectVideoQuality,
                onToggleIncludeAudio = onToggleIncludeAudio,
                onSelectAudioBitrate = onSelectAudioBitrate,
                onToggleEmbedCover = onToggleEmbedCover,
                onDownloadClick = onDownloadClick,
                onCancelClick = onCancelClick,
                onSelectSubtitleLanguage = onSelectSubtitleLanguage,
                onTranscriptSearchChanged = onTranscriptSearchChanged,
                onToggleTimestamps = onToggleTimestamps,
                onCopyTranscript = onCopyTranscript,
                onSaveTxt = onSaveTxt,
                onSaveSrt = onSaveSrt,
                onGenerateOfflineTranscript = onGenerateOfflineTranscript
            )
        } else if (!uiState.isFetchingMetadata) {
            IdleHeroCard(
                primaryAccent = animatedPrimary,
                secondaryAccent = animatedSecondary
            )
        }
    }
}

@Composable
private fun PrismTopHeader(
    platformName: String,
    hasActivePlatform: Boolean,
    isDarkTheme: Boolean,
    primaryAccent: Color,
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
            border = BorderStroke(1.dp, glass.specularTopEdge)
        ) {
            Row(
                modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                    .height(148.dp)
                    .fillMaxWidth(0.66f)
            )

            Text(
                text = "Ready for any link",
                style = MaterialTheme.typography.headlineMedium,
                color = glass.textPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Paste or share from any app to save crisp video, clean audio, transcripts, or HD covers.",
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
private fun LiveMediaWorkspaceCard(
    metadata: MediaMetadata,
    uiState: PrismUiState,
    primaryAccent: Color,
    secondaryAccent: Color,
    onSelectMediaTab: (MediaTab) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onToggleIncludeAudio: (Boolean) -> Unit,
    onSelectAudioBitrate: (AudioBitrateOption) -> Unit,
    onToggleEmbedCover: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit,
    onSelectSubtitleLanguage: (String) -> Unit,
    onTranscriptSearchChanged: (String) -> Unit,
    onToggleTimestamps: () -> Unit,
    onCopyTranscript: (String) -> Unit,
    onSaveTxt: () -> Unit,
    onSaveSrt: () -> Unit,
    onGenerateOfflineTranscript: () -> Unit
) {
    val glass = LocalPrismGlass.current

    GlassCard(
        accentHighlight = primaryAccent,
        contentPadding = PaddingValues(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Instant HD Thumbnail Preview Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(glass.innerFill)
            ) {
                if (!metadata.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = metadata.thumbnailUrl,
                        contentDescription = metadata.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Platform pill top-left
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                            text = metadata.platformName,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }

                // Duration pill bottom-right (hidden while preview-only)
                if (metadata.durationText.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = metadata.durationText,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Title & Channel Metadata
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = metadata.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val subLine = buildString {
                    append(metadata.uploader)
                    if (!metadata.viewCountText.isNullOrBlank()) {
                        append(" • ")
                        append(metadata.viewCountText)
                    }
                }
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 4-Way Segmented Glass Switcher: Video | Audio | Text | Cover
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(glass.innerFill)
                    .border(1.dp, glass.subtleDivider, RoundedCornerShape(18.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MediaTab.entries.forEach { tab ->
                    val selected = uiState.selectedMediaTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .then(
                                if (selected) {
                                    Modifier.background(
                                        Brush.horizontalGradient(
                                            listOf(primaryAccent, secondaryAccent.copy(alpha = 0.88f))
                                        )
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectMediaTab(tab) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else glass.textSecondary
                        )
                    }
                }
            }

            // Live Progress + Speed Readout + Real Cancel Button
            AnimatedVisibility(
                visible = uiState.isDownloading,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = glass.innerFill,
                    border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.downloadStatusText.ifBlank { "Downloading..." },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = glass.textPrimary
                                )
                                if (uiState.downloadSpeedLabel.isNotBlank()) {
                                    Text(
                                        text = uiState.downloadSpeedLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = primaryAccent
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onCancelClick,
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

                        LinearProgressIndicator(
                            progress = { (uiState.downloadProgress / 100f).coerceIn(0.02f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape),
                            color = primaryAccent,
                            trackColor = glass.subtleDivider
                        )
                    }
                }
            }

            // Skeleton quality pills while Stage 2 runs in background
            if (metadata.isPreviewOnly && uiState.isFetchingMetadata && uiState.selectedMediaTab != MediaTab.COVER) {
                QualitySkeletonRow(
                    primaryAccent = primaryAccent,
                    onCancelClick = onCancelClick
                )
            } else {
                when (uiState.selectedMediaTab) {
                    MediaTab.VIDEO -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            metadata.videoQualities.forEach { option ->
                                val selected = uiState.selectedVideoQuality?.height == option.height
                                SelectableOptionChip(
                                    title = option.label,
                                    subtitle = option.sizeText,
                                    selected = selected,
                                    primaryAccent = primaryAccent,
                                    onClick = { onSelectVideoQuality(option) }
                                )
                            }
                        }

                        GlassToggleRow(
                            title = "Include audio",
                            subtitle = if (uiState.includeAudioInVideo) "Full video with sound" else "Muted video stream for editing",
                            checked = uiState.includeAudioInVideo,
                            accent = primaryAccent,
                            onCheckedChange = onToggleIncludeAudio
                        )

                        if (!uiState.isDownloading && !metadata.isPreviewOnly) {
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
                            metadata.audioBitrates.forEach { option ->
                                val selected = uiState.selectedAudioBitrate?.kbps == option.kbps
                                SelectableOptionChip(
                                    title = option.label,
                                    subtitle = option.sizeText,
                                    selected = selected,
                                    primaryAccent = primaryAccent,
                                    onClick = { onSelectAudioBitrate(option) }
                                )
                            }
                        }

                        GlassToggleRow(
                            title = "Embed cover art",
                            subtitle = "Include artwork and track metadata in MP3",
                            checked = uiState.embedCoverArtInAudio,
                            accent = primaryAccent,
                            onCheckedChange = onToggleEmbedCover
                        )

                        if (!uiState.isDownloading && !metadata.isPreviewOnly) {
                            PrimaryGradientDownloadButton(
                                text = "Download",
                                primaryAccent = primaryAccent,
                                secondaryAccent = secondaryAccent,
                                onClick = onDownloadClick
                            )
                        }
                    }

                    MediaTab.TEXT -> {
                        TranscriptTabContent(
                            uiState = uiState,
                            primaryAccent = primaryAccent,
                            secondaryAccent = secondaryAccent,
                            onCancelClick = onCancelClick,
                            onSelectSubtitleLanguage = onSelectSubtitleLanguage,
                            onTranscriptSearchChanged = onTranscriptSearchChanged,
                            onToggleTimestamps = onToggleTimestamps,
                            onCopyTranscript = onCopyTranscript,
                            onSaveTxt = onSaveTxt,
                            onSaveSrt = onSaveSrt,
                            onGenerateOfflineTranscript = onGenerateOfflineTranscript
                        )
                    }

                    MediaTab.COVER -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = glass.innerFill,
                            border = BorderStroke(1.dp, glass.subtleDivider)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Full-resolution cover",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = glass.textPrimary
                                    )
                                    Text(
                                        text = "${metadata.thumbnailResolutionText ?: "HD"} • Saves to /Pictures/Prism",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textSecondary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = primaryAccent
                                )
                            }
                        }

                        if (!uiState.isDownloading && !metadata.thumbnailUrl.isNullOrBlank()) {
                            PrimaryGradientDownloadButton(
                                text = "Download",
                                primaryAccent = primaryAccent,
                                secondaryAccent = secondaryAccent,
                                onClick = onDownloadClick
                            )
                        }
                    }
                }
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
                        .height(50.dp)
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
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = primaryAccent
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
private fun TranscriptTabContent(
    uiState: PrismUiState,
    primaryAccent: Color,
    secondaryAccent: Color,
    onCancelClick: () -> Unit,
    onSelectSubtitleLanguage: (String) -> Unit,
    onTranscriptSearchChanged: (String) -> Unit,
    onToggleTimestamps: () -> Unit,
    onCopyTranscript: (String) -> Unit,
    onSaveTxt: () -> Unit,
    onSaveSrt: () -> Unit,
    onGenerateOfflineTranscript: () -> Unit
) {
    val glass = LocalPrismGlass.current
    val clipboard = LocalClipboardManager.current
    var showLangMenu by remember { mutableStateOf(false) }

    if (uiState.isLoadingTranscript) {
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = uiState.transcriptStatusText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onCancelClick) {
                        Text("Cancel", color = primaryAccent)
                    }
                }
                LinearProgressIndicator(
                    progress = { (uiState.transcriptProgress / 100f).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = primaryAccent,
                    trackColor = glass.subtleDivider
                )
            }
        }
        return
    }

    if (uiState.transcriptCues.isNotEmpty()) {
        val filteredCues = remember(uiState.transcriptCues, uiState.transcriptSearchQuery) {
            PrismViewModel.filterCues(uiState.transcriptCues, uiState.transcriptSearchQuery)
        }
        val activeLangLabel = remember(uiState.availableSubtitleTracks, uiState.selectedSubtitleCode) {
            uiState.availableSubtitleTracks
                .firstOrNull { it.code == uiState.selectedSubtitleCode }
                ?.label
                ?: uiState.selectedSubtitleCode?.uppercase()
                ?: "Default"
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Surface(
                        shape = CircleShape,
                        color = glass.innerFill,
                        border = BorderStroke(1.dp, glass.subtleDivider),
                        modifier = Modifier.clickable(enabled = uiState.availableSubtitleTracks.size > 1) {
                            showLangMenu = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = "Language",
                                tint = primaryAccent,
                                modifier = Modifier.size(16.dp)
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
                        uiState.availableSubtitleTracks.forEach { track ->
                            DropdownMenuItem(
                                text = { Text(track.label) },
                                onClick = {
                                    showLangMenu = false
                                    onSelectSubtitleLanguage(track.code)
                                }
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (uiState.showTranscriptTimestamps) {
                        primaryAccent.copy(alpha = if (glass.isDark) 0.24f else 0.14f)
                    } else {
                        glass.innerFill
                    },
                    border = BorderStroke(
                        1.dp,
                        if (uiState.showTranscriptTimestamps) primaryAccent.copy(alpha = 0.55f) else glass.subtleDivider
                    ),
                    modifier = Modifier.clickable(onClick = onToggleTimestamps)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = "Timestamps",
                            tint = if (uiState.showTranscriptTimestamps) primaryAccent else glass.textSecondary,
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

            OutlinedTextField(
                value = uiState.transcriptSearchQuery,
                onValueChange = onTranscriptSearchChanged,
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
                    if (uiState.transcriptSearchQuery.isNotBlank()) {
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
                                onClick = { onTranscriptSearchChanged("") },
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 290.dp),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredCues) { cue ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (uiState.showTranscriptTimestamps) {
                                    Text(
                                        text = cue.timestampLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = primaryAccent,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                                Text(
                                    text = highlightQuery(cue.text, uiState.transcriptSearchQuery, primaryAccent),
                                    style = MaterialTheme.typography.bodyMedium,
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
                            if (uiState.showTranscriptTimestamps) "[${c.timestampLabel}] ${c.text}" else c.text
                        }
                        clipboard.setText(AnnotatedString(formatted))
                        onCopyTranscript("Copied transcript")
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
        }
    } else if (uiState.noEmbeddedCaptions) {
        // 100% Free Offline Vosk Transcription Card (Zero API Keys!)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = glass.innerFill,
            border = BorderStroke(1.dp, glass.subtleDivider)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "No built-in captions found",
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )
                Text(
                    text = if (uiState.isOfflineModelReady) {
                        "Transcribe the audio directly on your phone — free, offline, and private."
                    } else {
                        "Generate a free offline transcript directly on your phone. Downloads a compact 36 MB Indian-English speech pack once."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary
                )
                if (!uiState.transcriptError.isNullOrBlank()) {
                    Text(
                        text = uiState.transcriptError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFF87171)
                    )
                }
                Button(
                    onClick = onGenerateOfflineTranscript,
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
            .height(54.dp)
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
