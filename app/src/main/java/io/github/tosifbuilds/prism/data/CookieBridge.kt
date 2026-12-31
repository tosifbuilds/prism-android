package io.github.tosifbuilds.prism.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.Locale

object CookieBridge {

    private const val COOKIE_DIR = "cookies"
    private const val COOKIE_FILE_NAME = "cookies.txt"

    private val defaultCookieTargets = listOf(
        "https://www.instagram.com",
        "https://i.instagram.com",
        "https://www.youtube.com",
        "https://accounts.google.com",
        "https://www.facebook.com",
        "https://m.facebook.com",
        "https://x.com",
        "https://twitter.com",
        "https://www.tiktok.com",
        "https://www.reddit.com",
        "https://vimeo.com"
    )

    fun getCookieFile(context: Context): File {
        val dir = File(context.applicationContext.filesDir, COOKIE_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, COOKIE_FILE_NAME)
    }

    fun hasSavedCookies(context: Context): Boolean {
        val file = getCookieFile(context)
        return file.exists() && file.length() > 48L
    }

    suspend fun exportWebViewCookies(
        context: Context,
        visitedUrls: Collection<String>
    ): Int = withContext(Dispatchers.IO) {
        val cookieManager = CookieManager.getInstance()
        runCatching { cookieManager.flush() }

        val origins = LinkedHashSet<String>()
        origins.addAll(defaultCookieTargets)
        for (raw in visitedUrls) {
            extractOrigin(raw)?.let { origins.add(it) }
        }

        val expiryEpoch = (System.currentTimeMillis() / 1000L) + (90L * 24L * 3600L)
        val entries = LinkedHashMap<String, String>()

        for (origin in origins) {
            val cookieHeader = runCatching { cookieManager.getCookie(origin) }.getOrNull()
            if (cookieHeader.isNullOrBlank()) continue

            val domain = extractNetscapeDomain(origin) ?: continue
            val isHttps = origin.startsWith("https://", ignoreCase = true)
            val includeSubdomains = if (domain.startsWith(".")) "TRUE" else "FALSE"
            val secureFlag = if (isHttps) "TRUE" else "FALSE"

            val pairs = cookieHeader.split(';')
            for (pair in pairs) {
                val eqIndex = pair.indexOf('=')
                if (eqIndex <= 0) continue
                val name = pair.substring(0, eqIndex).trim()
                val value = pair.substring(eqIndex + 1).trim()
                if (name.isEmpty() || name.contains('\t') || value.contains('\n')) continue

                val key = "$domain|$name"
                entries[key] = listOf(
                    domain,
                    includeSubdomains,
                    "/",
                    secureFlag,
                    expiryEpoch.toString(),
                    name,
                    value
                ).joinToString("\t")
            }
        }

        if (entries.isEmpty()) return@withContext 0

        val sb = StringBuilder()
        sb.append("# Netscape HTTP Cookie File\n")
        sb.append("# Local Prism session file — stored strictly on-device\n\n")
        entries.values.forEach { line ->
            sb.append(line).append('\n')
        }

        val file = getCookieFile(context)
        file.writeText(sb.toString(), Charsets.UTF_8)
        entries.size
    }

    suspend fun clearCookies(context: Context) = withContext(Dispatchers.IO) {
        val file = getCookieFile(context)
        if (file.exists()) {
            file.delete()
        }
        withContext(Dispatchers.Main) {
            runCatching {
                val cm = CookieManager.getInstance()
                cm.removeAllCookies(null)
                cm.flush()
                WebStorage.getInstance().deleteAllData()
            }
        }
    }

    private fun extractOrigin(url: String): String? {
        return runCatching {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            val host = uri.host?.lowercase(Locale.US) ?: return null
            "$scheme://$host"
        }.getOrNull()
    }

    private fun extractNetscapeDomain(origin: String): String? {
        return runCatching {
            val host = URI(origin).host?.lowercase(Locale.US) ?: return null
            val stripped = host
                .removePrefix("www.")
                .removePrefix("m.")
                .removePrefix("i.")
                .removePrefix("mobile.")
            if (stripped.contains('.')) ".$stripped" else stripped
        }.getOrNull()
    }
}
