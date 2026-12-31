package io.github.tosifbuilds.prism.ui.screens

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
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.tosifbuilds.prism.BuildConfig
import io.github.tosifbuilds.prism.model.TranscriptAiProvider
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
    onToggleUseCookies: (Boolean) -> Unit,
    onConnectCookies: () -> Unit,
    onClearCookies: () -> Unit,
    onSaveTranscriptAi: (TranscriptAiProvider, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current

    var selectedProvider by remember(uiState.transcriptAiProvider) {
        mutableStateOf(uiState.transcriptAiProvider)
    }
    var apiKeyDraft by remember(uiState.transcriptAiApiKey) {
        mutableStateOf(uiState.transcriptAiApiKey)
    }
    var showApiKey by remember { mutableStateOf(false) }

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

        // 2. Workflow & Appearance Card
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

        // 3. Local Session Cookie Manager Card
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cookie,
                            contentDescription = null,
                            tint = primaryAccent
                        )
                        Column {
                            Text(
                                text = "Local Session Cookie",
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.textPrimary
                            )
                            Text(
                                text = if (uiState.hasSavedCookies) {
                                    "Connected locally on this device"
                                } else {
                                    "Optional for Stories and private clips"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (uiState.hasSavedCookies) MintSignal else glass.textSecondary
                            )
                        }
                    }

                    if (uiState.hasSavedCookies) {
                        Switch(
                            checked = uiState.useSessionCookies,
                            onCheckedChange = onToggleUseCookies,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = primaryAccent
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onConnectCookies,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (uiState.hasSavedCookies) "Reconnect" else "Connect")
                    }

                    if (uiState.hasSavedCookies) {
                        OutlinedButton(
                            onClick = onClearCookies,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, glass.subtleDivider),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear", color = glass.textPrimary)
                        }
                    }
                }
            }
        }

        // 4. Optional BYOK Transcript AI Card
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = primaryAccent
                    )
                    Column {
                        Text(
                            text = "Transcript AI",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Text(
                            text = "Optional free key for clips without built-in captions. Stored only on your phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TranscriptAiProvider.entries.forEach { provider ->
                        val selected = selectedProvider == provider
                        Surface(
                            shape = CircleShape,
                            color = if (selected) primaryAccent else glass.innerFill,
                            border = BorderStroke(
                                1.dp,
                                if (selected) primaryAccent else glass.subtleDivider
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .clickable { selectedProvider = provider }
                        ) {
                            Text(
                                text = provider.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else glass.textPrimary,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 12.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = {
                        Text(
                            text = selectedProvider.placeholder,
                            color = glass.textSecondary
                        )
                    },
                    visualTransformation = if (showApiKey) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle visibility",
                                tint = glass.textSecondary
                            )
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onSaveTranscriptAi(selectedProvider, apiKeyDraft) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Key")
                    }
                    if (apiKeyDraft.isNotBlank() || uiState.transcriptAiApiKey.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                apiKeyDraft = ""
                                onSaveTranscriptAi(selectedProvider, "")
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, glass.subtleDivider)
                        ) {
                            Text("Clear", color = glass.textPrimary)
                        }
                    }
                }
            }
        }

        // 5. Storage & Version Info Card
        GlassCard(contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = primaryAccent
                    )
                    Column {
                        Text(
                            text = "Download Folder",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Text(
                            text = "/Downloads/Prism • Covers in /Pictures/Prism",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Prism v${BuildConfig.VERSION_NAME} • On-device & tracker-free",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
            }
        }
    }
}
