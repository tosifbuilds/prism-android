package io.github.tosifbuilds.prism.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tosifbuilds.prism.BuildConfig
import io.github.tosifbuilds.prism.ui.PrismUiState
import io.github.tosifbuilds.prism.ui.components.GlassCard
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass
import io.github.tosifbuilds.prism.ui.theme.MintSignal

@Composable
fun MoreScreen(
    uiState: PrismUiState,
    primaryAccent: Color,
    onUpdateEngine: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleAutoExtract: (Boolean) -> Unit,
    onConnectCookies: () -> Unit,
    onClearCookies: () -> Unit,
    onPickCustomFolder: (Uri) -> Unit,
    onResetFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val context = LocalContext.current

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { selectedUri: Uri? ->
        if (selectedUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(selectedUri, flags)
            }
            onPickCustomFolder(selectedUri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 18.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "More",
            style = MaterialTheme.typography.displaySmall,
            color = glass.textPrimary
        )

        // 1. Extraction Engine Updater Card
        GlassCard(accentHighlight = primaryAccent) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdateAlt,
                        contentDescription = null,
                        tint = primaryAccent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Media Engine",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Text(
                            text = uiState.engineVersion?.let { "Installed: $it" }
                                ?: "Keep site support fresh with 1-tap updates",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                }

                Button(
                    onClick = onUpdateEngine,
                    enabled = !uiState.isUpdatingEngine,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryAccent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.isUpdatingEngine) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Checking for updates...")
                    } else {
                        Text("Update Engine")
                    }
                }
            }
        }

        // 2. Appearance & Behavior Card
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleTheme),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (uiState.isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            contentDescription = null,
                            tint = primaryAccent
                        )
                        Column {
                            Text(
                                text = "Dark Mode",
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.textPrimary
                            )
                            Text(
                                text = if (uiState.isDarkTheme) "Deep Obsidian canvas" else "Clean Daylight canvas",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }
                    }
                    Switch(
                        checked = uiState.isDarkTheme,
                        onCheckedChange = { onToggleTheme() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = primaryAccent
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAutoExtract(!uiState.autoExtractOnPaste) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Extract on Paste",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Text(
                            text = "Fetch details immediately when pasting a link",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                    Switch(
                        checked = uiState.autoExtractOnPaste,
                        onCheckedChange = onToggleAutoExtract,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = primaryAccent
                        )
                    )
                }
            }
        }

        // 3. Sleek 1-Line Local Session Cookie Row
        GlassCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LockOpen,
                    contentDescription = null,
                    tint = if (uiState.hasSavedCookies) MintSignal else primaryAccent,
                    modifier = Modifier.size(20.dp)
                )

                Text(
                    text = "Private Stories & Age-Restricted",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = CircleShape,
                    color = if (uiState.hasSavedCookies) {
                        MintSignal.copy(alpha = if (glass.isDark) 0.18f else 0.14f)
                    } else {
                        glass.innerFill
                    },
                    border = BorderStroke(
                        1.dp,
                        if (uiState.hasSavedCookies) MintSignal.copy(alpha = 0.45f) else glass.subtleDivider
                    )
                ) {
                    Text(
                        text = if (uiState.hasSavedCookies) "Connected" else "Off",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (uiState.hasSavedCookies) MintSignal else glass.textSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (uiState.hasSavedCookies) glass.innerFill else primaryAccent,
                    border = if (uiState.hasSavedCookies) BorderStroke(1.dp, glass.subtleDivider) else null,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            if (uiState.hasSavedCookies) onClearCookies() else onConnectCookies()
                        }
                ) {
                    Text(
                        text = if (uiState.hasSavedCookies) "Clear" else "Connect",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (uiState.hasSavedCookies) glass.textPrimary else Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // 4. Editable Download Folder (Android SAF)
        GlassCard(contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = primaryAccent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Download Folder",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Text(
                            text = uiState.downloadFolderLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { folderPickerLauncher.launch(null) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Change")
                    }

                    if (!uiState.customDownloadTreeUri.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onResetFolder,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, glass.subtleDivider),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reset", color = glass.textPrimary)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = "Prism v${BuildConfig.VERSION_NAME} • On-device & tracker-free",
            style = MaterialTheme.typography.bodySmall,
            color = glass.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}
