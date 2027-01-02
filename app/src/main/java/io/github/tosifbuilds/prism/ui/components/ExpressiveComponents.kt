package io.github.tosifbuilds.prism.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tosifbuilds.prism.model.MediaTab
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val PrismExpressivePolygons = listOf(
    MaterialShapes.SoftBurst,
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Pentagon,
    MaterialShapes.Pill,
    MaterialShapes.Sunny,
    MaterialShapes.Cookie4Sided,
    MaterialShapes.Oval
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PrismLoadingIndicator(
    color: Color,
    modifier: Modifier = Modifier
) {
    LoadingIndicator(
        modifier = modifier,
        color = color,
        polygons = PrismExpressivePolygons
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PrismWavyProgressIndicator(
    progress: Float?,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    if (progress != null) {
        val clamped = progress.coerceIn(0f, 1f)
        LinearWavyProgressIndicator(
            progress = { clamped },
            modifier = modifier,
            color = color,
            trackColor = trackColor
        )
    } else {
        LinearWavyProgressIndicator(
            modifier = modifier,
            color = color,
            trackColor = trackColor
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PrismConnectedModeGroup(
    tabs: List<MediaTab>,
    selectedTab: MediaTab,
    primaryAccent: Color,
    onSelectTab: (MediaTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        tabs.forEachIndexed { index, tab ->
            val checked = selectedTab == tab
            val shapes = when {
                tabs.size == 1 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }

            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelectTab(tab) },
                shapes = shapes,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = glass.innerFill,
                    contentColor = glass.textSecondary,
                    checkedContainerColor = primaryAccent,
                    checkedContentColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
