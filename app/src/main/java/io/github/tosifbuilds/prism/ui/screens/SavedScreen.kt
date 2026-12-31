package io.github.tosifbuilds.prism.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.tosifbuilds.prism.model.SavedFilter
import io.github.tosifbuilds.prism.model.SavedFormat
import io.github.tosifbuilds.prism.model.SavedItem
import io.github.tosifbuilds.prism.ui.components.GlassCard
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass

@Composable
fun SavedScreen(
    savedItems: List<SavedItem>,
    selectedFilter: SavedFilter,
    primaryAccent: Color,
    onSelectFilter: (SavedFilter) -> Unit,
    onOpenItem: (android.content.Context, SavedItem) -> Unit,
    onShareItem: (android.content.Context, SavedItem) -> Unit,
    onDeleteItem: (SavedItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val context = LocalContext.current

    val filteredItems = remember(savedItems, selectedFilter) {
        when (selectedFilter) {
            SavedFilter.ALL -> savedItems
            SavedFilter.MP4 -> savedItems.filter { it.format == SavedFormat.MP4 }
            SavedFilter.MP3 -> savedItems.filter { it.format == SavedFormat.MP3 }
            SavedFilter.TEXT -> savedItems.filter { it.format == SavedFormat.TEXT }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 18.dp,
            bottom = 116.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "Saved",
                        style = MaterialTheme.typography.displaySmall,
                        color = glass.textPrimary
                    )
                    Text(
                        text = "${savedItems.size} items",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                // Filter Chips: All | MP4 | MP3 | Text
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SavedFilter.entries.forEach { filter ->
                        val selected = selectedFilter == filter
                        Surface(
                            shape = CircleShape,
                            color = if (selected) primaryAccent else glass.cardFillTop,
                            border = BorderStroke(
                                1.dp,
                                if (selected) primaryAccent else glass.specularTopEdge
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSelectFilter(filter) }
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else glass.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        if (filteredItems.isEmpty()) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
                GlassCard(
                    accentHighlight = primaryAccent,
                    contentPadding = PaddingValues(vertical = 40.dp, horizontal = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = primaryAccent,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = "Nothing saved yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Text(
                            text = "Downloaded videos, MP3s, transcripts, and covers appear here for instant opening or sharing.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredItems, key = { it.id }) { item ->
                SavedMediaGlassCard(
                    item = item,
                    primaryAccent = primaryAccent,
                    onOpen = { onOpenItem(context, item) },
                    onShare = { onShareItem(context, item) },
                    onDelete = { onDeleteItem(item) }
                )
            }
        }
    }
}

@Composable
private fun SavedMediaGlassCard(
    item: SavedItem,
    primaryAccent: Color,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val glass = LocalPrismGlass.current

    GlassCard(
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Thumbnail or format emblem
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(glass.innerFill),
                contentAlignment = Alignment.Center
            ) {
                if (!item.thumbnailUrl.isNullOrBlank() && item.format != SavedFormat.TEXT) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (item.format) {
                        SavedFormat.MP4 -> Icons.Outlined.Movie
                        SavedFormat.MP3 -> Icons.Outlined.AudioFile
                        SavedFormat.TEXT -> Icons.Outlined.Description
                        SavedFormat.COVER -> Icons.Outlined.Image
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = primaryAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = primaryAccent.copy(alpha = if (glass.isDark) 0.24f else 0.14f)
                    ) {
                        Text(
                            text = item.format.badge,
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    val metaText = buildString {
                        append(item.qualityLabel)
                        if (item.sizeText.isNotBlank()) {
                            append(" • ")
                            append(item.sizeText)
                        }
                    }
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpen, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInNew,
                        contentDescription = "Open",
                        tint = glass.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share",
                        tint = glass.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete",
                        tint = glass.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
