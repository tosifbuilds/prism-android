package io.github.tosifbuilds.prism.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.tosifbuilds.prism.model.MainTab
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    accentHighlight: Color? = null,
    elevation: Dp = 12.dp,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = LocalPrismGlass.current
    val topBorderColor = if (accentHighlight != null) {
        glass.specularTopEdge.copy(alpha = if (glass.isDark) 0.34f else 0.96f)
    } else {
        glass.specularTopEdge
    }

    val specularBorderBrush = Brush.verticalGradient(
        colors = listOf(
            topBorderColor,
            accentHighlight?.copy(alpha = if (glass.isDark) 0.18f else 0.22f) ?: glass.specularBottomEdge,
            glass.specularBottomEdge
        )
    )

    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            glass.cardFillTop,
            glass.cardFillBottom
        )
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (glass.isDark) 0.42f else 0.10f),
                spotColor = (accentHighlight ?: Color.Black).copy(alpha = if (glass.isDark) 0.28f else 0.10f)
            )
            .clip(shape)
            .background(brush = fillBrush)
            .border(width = 1.dp, brush = specularBorderBrush, shape = shape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (glass.isDark) 0.28f else 0.90f),
                            accentHighlight?.copy(alpha = if (glass.isDark) 0.30f else 0.35f)
                                ?: Color.White.copy(alpha = if (glass.isDark) 0.20f else 0.80f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatingGlassBottomBar(
    activeTab: MainTab,
    savedCount: Int,
    primaryAccent: Color,
    secondaryAccent: Color,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val animatedAccent by animateColorAsState(
        targetValue = primaryAccent,
        animationSpec = tween(600),
        label = "navAccent"
    )
    val barShape = RoundedCornerShape(30.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 18.dp,
                    shape = barShape,
                    ambientColor = Color.Black.copy(alpha = if (glass.isDark) 0.5f else 0.14f),
                    spotColor = animatedAccent.copy(alpha = 0.24f)
                )
                .clip(barShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            glass.cardFillTop.copy(alpha = if (glass.isDark) 0.88f else 0.92f),
                            glass.cardFillBottom.copy(alpha = if (glass.isDark) 0.84f else 0.88f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            glass.specularTopEdge,
                            glass.specularBottomEdge
                        )
                    ),
                    shape = barShape
                ),
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                toolbarContainerColor = Color.Transparent
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
            NavTabPill(
                icon = Icons.Outlined.AutoAwesome,
                label = MainTab.PRISM.label,
                selected = activeTab == MainTab.PRISM,
                badgeCount = null,
                primaryAccent = animatedAccent,
                secondaryAccent = secondaryAccent,
                onClick = { onSelectTab(MainTab.PRISM) },
                modifier = Modifier.weight(1f)
            )
            NavTabPill(
                icon = Icons.Outlined.FolderSpecial,
                label = MainTab.SAVED.label,
                selected = activeTab == MainTab.SAVED,
                badgeCount = savedCount.takeIf { it > 0 },
                primaryAccent = animatedAccent,
                secondaryAccent = secondaryAccent,
                onClick = { onSelectTab(MainTab.SAVED) },
                modifier = Modifier.weight(1f)
            )
            NavTabPill(
                icon = Icons.Outlined.Tune,
                label = MainTab.MORE.label,
                selected = activeTab == MainTab.MORE,
                badgeCount = null,
                primaryAccent = animatedAccent,
                secondaryAccent = secondaryAccent,
                onClick = { onSelectTab(MainTab.MORE) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NavTabPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int?,
    primaryAccent: Color,
    secondaryAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current
    val pillShape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .clip(pillShape)
            .then(
                if (selected) {
                    Modifier
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    primaryAccent.copy(alpha = if (glass.isDark) 0.28f else 0.16f),
                                    secondaryAccent.copy(alpha = if (glass.isDark) 0.20f else 0.12f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = primaryAccent.copy(alpha = if (glass.isDark) 0.48f else 0.35f),
                            shape = pillShape
                        )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) primaryAccent else glass.textSecondary,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) glass.textPrimary else glass.textSecondary,
                maxLines = 1
            )
            if (badgeCount != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(primaryAccent)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun hasConfirmedAuthCookie(cookieManager: CookieManager, url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase()

    if (lower.contains("instagram.com")) {
        val igCookie = runCatching { cookieManager.getCookie("https://www.instagram.com") }.getOrNull().orEmpty()
        if (Regex("""(^|;\s*)sessionid=[^;\s]+""").containsMatchIn(igCookie)) return true
    }
    if (lower.contains("youtube.com") || lower.contains("google.com")) {
        val ytCookie = runCatching { cookieManager.getCookie("https://www.youtube.com") }.getOrNull().orEmpty()
        val gCookie = runCatching { cookieManager.getCookie("https://accounts.google.com") }.getOrNull().orEmpty()
        val combined = "$ytCookie; $gCookie"
        if (Regex("""(^|;\s*)(SID|__Secure-3PSID|SAPISID)=[^;\s]+""").containsMatchIn(combined) &&
            !lower.contains("servicelogin") && !lower.contains("signin/identifier")
        ) {
            return true
        }
    }
    if (lower.contains("facebook.com")) {
        val fbCookie = runCatching { cookieManager.getCookie("https://www.facebook.com") }.getOrNull().orEmpty()
        if (Regex("""(^|;\s*)c_user=[^;\s]+""").containsMatchIn(fbCookie) &&
            Regex("""(^|;\s*)xs=[^;\s]+""").containsMatchIn(fbCookie)
        ) return true
    }
    if (lower.contains("x.com") || lower.contains("twitter.com")) {
        val xCookie = runCatching { cookieManager.getCookie("https://x.com") }.getOrNull().orEmpty()
        if (Regex("""(^|;\s*)auth_token=[^;\s]+""").containsMatchIn(xCookie)) return true
    }
    if (lower.contains("tiktok.com")) {
        val ttCookie = runCatching { cookieManager.getCookie("https://www.tiktok.com") }.getOrNull().orEmpty()
        if (Regex("""(^|;\s*)sessionid=[^;\s]+""").containsMatchIn(ttCookie)) return true
    }
    return false
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CookieWebViewDialog(
    initialUrl: String,
    primaryAccent: Color,
    onDismiss: () -> Unit,
    onSaveCookies: (Set<String>) -> Unit
) {
    val glass = LocalPrismGlass.current
    var currentUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var isLoadingPage by remember { mutableStateOf(true) }
    var autoExported by remember { mutableStateOf(false) }
    val visitedUrls = remember { mutableStateListOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    // Track whether the target platform was already logged in before opening (so reconnecting still lets user navigate)
    val initialAlreadyAuthenticated = remember(initialUrl) {
        hasConfirmedAuthCookie(CookieManager.getInstance(), initialUrl)
    }

    val quickSites = remember {
        listOf(
            "Instagram" to "https://www.instagram.com/accounts/login/",
            "YouTube" to "https://accounts.google.com/ServiceLogin?service=youtube",
            "Facebook" to "https://m.facebook.com/login/",
            "X" to "https://x.com/i/flow/login",
            "TikTok" to "https://www.tiktok.com/login"
        )
    }

    fun tryAutoExport(cm: CookieManager, url: String?) {
        if (autoExported) return
        if (hasConfirmedAuthCookie(cm, url) && (!initialAlreadyAuthenticated || url != initialUrl)) {
            autoExported = true
            val snapshot = visitedUrls.toSet() + setOfNotNull(url, webViewRef?.url)
            onSaveCookies(snapshot)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = glass.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = glass.textPrimary
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = "Sign in to connect",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Text(
                            text = currentUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            if (!autoExported) {
                                autoExported = true
                                val snapshot = visitedUrls.toSet() + setOfNotNull(webViewRef?.url)
                                onSaveCookies(snapshot)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryAccent,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Done")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickSites.forEach { (name, siteUrl) ->
                        Surface(
                            shape = CircleShape,
                            color = glass.innerFill,
                            border = BorderStroke(1.dp, glass.subtleDivider),
                            modifier = Modifier.clickable {
                                visitedUrls.add(siteUrl)
                                webViewRef?.loadUrl(siteUrl)
                            }
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelMedium,
                                color = glass.textPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (isLoadingPage) {
                    PrismWavyProgressIndicator(
                        progress = null,
                        color = primaryAccent,
                        trackColor = glass.subtleDivider,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadsImagesAutomatically = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoadingPage = true
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        visitedUrls.add(url)
                                    }
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        visitedUrls.add(url)
                                        tryAutoExport(cm, url)
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoadingPage = false
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        visitedUrls.add(url)
                                    }
                                    runCatching { cm.flush() }
                                    tryAutoExport(cm, url)
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val nextUrl = request?.url?.toString().orEmpty()
                                    if (nextUrl.startsWith("http://") || nextUrl.startsWith("https://")) {
                                        visitedUrls.add(nextUrl)
                                        return false
                                    }
                                    return true
                                }
                            }
                            loadUrl(initialUrl)
                            webViewRef = this
                        }
                    }
                )

                DisposableEffect(Unit) {
                    onDispose {
                        webViewRef?.stopLoading()
                        webViewRef?.destroy()
                        webViewRef = null
                    }
                }
            }
        }
    }
}
