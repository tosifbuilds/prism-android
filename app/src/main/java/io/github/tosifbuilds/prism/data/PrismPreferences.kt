package io.github.tosifbuilds.prism.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.tosifbuilds.prism.model.HistoryEntry
import io.github.tosifbuilds.prism.model.SavedFormat
import io.github.tosifbuilds.prism.model.SavedItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.prismDataStore: DataStore<Preferences> by preferencesDataStore(name = "prism_settings")

data class StoredSettings(
    val isDarkTheme: Boolean = true,
    val autoExtractOnPaste: Boolean = true,
    val useSessionCookies: Boolean = true,
    val customDownloadTreeUri: String? = null,
    val customDownloadFolderLabel: String = "/Downloads/Prism",
    val savedItems: List<SavedItem> = emptyList(),
    val historyEntries: List<HistoryEntry> = emptyList()
)

class PrismPreferences(private val context: Context) {

    private val appContext = context.applicationContext

    val settingsFlow: Flow<StoredSettings> = appContext.prismDataStore.data.map { prefs ->
        val customUri = prefs[KEY_CUSTOM_DOWNLOAD_URI]?.takeIf { it.isNotBlank() }
        val customLabel = prefs[KEY_CUSTOM_DOWNLOAD_LABEL]
            ?.takeIf { it.isNotBlank() && customUri != null }
            ?: "/Downloads/Prism"
        val now = System.currentTimeMillis()
        val activeHistory = deserializeHistory(prefs[KEY_HISTORY_JSON].orEmpty())
            .filterNot { it.isExpired(now) }

        StoredSettings(
            isDarkTheme = prefs[KEY_DARK_THEME] ?: true,
            autoExtractOnPaste = prefs[KEY_AUTO_EXTRACT] ?: true,
            useSessionCookies = prefs[KEY_USE_COOKIES] ?: true,
            customDownloadTreeUri = customUri,
            customDownloadFolderLabel = customLabel,
            savedItems = deserializeSavedItems(prefs[KEY_SAVED_ITEMS_JSON].orEmpty()),
            historyEntries = activeHistory
        )
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        appContext.prismDataStore.edit { it[KEY_DARK_THEME] = isDark }
    }

    suspend fun setAutoExtractOnPaste(enabled: Boolean) {
        appContext.prismDataStore.edit { it[KEY_AUTO_EXTRACT] = enabled }
    }

    suspend fun setUseSessionCookies(enabled: Boolean) {
        appContext.prismDataStore.edit { it[KEY_USE_COOKIES] = enabled }
    }

    suspend fun setCustomDownloadFolder(treeUri: String?, displayLabel: String?) {
        appContext.prismDataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(KEY_CUSTOM_DOWNLOAD_URI)
                prefs.remove(KEY_CUSTOM_DOWNLOAD_LABEL)
            } else {
                prefs[KEY_CUSTOM_DOWNLOAD_URI] = treeUri
                prefs[KEY_CUSTOM_DOWNLOAD_LABEL] = displayLabel?.takeIf { it.isNotBlank() } ?: "/Downloads/Prism"
            }
        }
    }

    suspend fun addSavedItem(item: SavedItem) {
        appContext.prismDataStore.edit { prefs ->
            val current = deserializeSavedItems(prefs[KEY_SAVED_ITEMS_JSON].orEmpty()).toMutableList()
            current.removeAll { it.id == item.id || (it.contentUri == item.contentUri && item.contentUri.isNotBlank()) }
            current.add(0, item)
            prefs[KEY_SAVED_ITEMS_JSON] = serializeSavedItems(current.take(250))
        }
    }

    suspend fun removeSavedItem(itemId: String) {
        appContext.prismDataStore.edit { prefs ->
            val current = deserializeSavedItems(prefs[KEY_SAVED_ITEMS_JSON].orEmpty())
                .filterNot { it.id == itemId }
            prefs[KEY_SAVED_ITEMS_JSON] = serializeSavedItems(current)
        }
    }

    suspend fun upsertHistoryEntry(entry: HistoryEntry) {
        val now = System.currentTimeMillis()
        appContext.prismDataStore.edit { prefs ->
            val current = deserializeHistory(prefs[KEY_HISTORY_JSON].orEmpty())
                .filterNot { it.isExpired(now) }
                .toMutableList()
            val normalizedUrl = entry.url.trim()
            val existing = current.firstOrNull { it.url.trim() == normalizedUrl }
            current.removeAll { it.url.trim() == normalizedUrl }

            val merged = HistoryEntry(
                url = normalizedUrl,
                title = entry.title.takeIf { it.isNotBlank() && it != normalizedUrl }
                    ?: existing?.title
                    ?: normalizedUrl,
                thumbnailUrl = entry.thumbnailUrl?.takeIf { it.isNotBlank() } ?: existing?.thumbnailUrl,
                platformName = entry.platformName.ifBlank { existing?.platformName ?: "Prism" },
                createdAtEpochMs = now
            )
            current.add(0, merged)
            prefs[KEY_HISTORY_JSON] = serializeHistory(current.take(100))
        }
    }

    suspend fun purgeExpiredHistory() {
        val now = System.currentTimeMillis()
        appContext.prismDataStore.edit { prefs ->
            val existing = deserializeHistory(prefs[KEY_HISTORY_JSON].orEmpty())
            val pruned = existing.filterNot { it.isExpired(now) }
            if (pruned.size != existing.size) {
                prefs[KEY_HISTORY_JSON] = serializeHistory(pruned)
            }
        }
    }

    suspend fun removeHistoryEntry(url: String) {
        val target = url.trim()
        appContext.prismDataStore.edit { prefs ->
            val pruned = deserializeHistory(prefs[KEY_HISTORY_JSON].orEmpty())
                .filterNot { it.url.trim() == target }
            prefs[KEY_HISTORY_JSON] = serializeHistory(pruned)
        }
    }

    suspend fun clearAllHistory() {
        appContext.prismDataStore.edit { prefs ->
            prefs.remove(KEY_HISTORY_JSON)
        }
    }

    private fun serializeHistory(items: List<HistoryEntry>): String {
        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject().apply {
                put("url", item.url)
                put("title", item.title)
                put("thumbnailUrl", item.thumbnailUrl.orEmpty())
                put("platformName", item.platformName)
                put("createdAtEpochMs", item.createdAtEpochMs)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun deserializeHistory(rawJson: String): List<HistoryEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            val list = ArrayList<HistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if (url.isBlank()) continue
                list.add(
                    HistoryEntry(
                        url = url,
                        title = obj.optString("title").ifBlank { url },
                        thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                        platformName = obj.optString("platformName", "Prism"),
                        createdAtEpochMs = obj.optLong("createdAtEpochMs", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun serializeSavedItems(items: List<SavedItem>): String {
        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("platform", item.platform)
                put("format", item.format.name)
                put("qualityLabel", item.qualityLabel)
                put("sizeBytes", item.sizeBytes)
                put("sizeText", item.sizeText)
                put("thumbnailUrl", item.thumbnailUrl.orEmpty())
                put("contentUri", item.contentUri)
                put("filePath", item.filePath.orEmpty())
                put("fileName", item.fileName)
                put("displayPath", item.displayPath)
                put("mimeType", item.mimeType)
                put("createdAt", item.createdAt)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun deserializeSavedItems(rawJson: String): List<SavedItem> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            val list = ArrayList<SavedItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fmt = runCatching { SavedFormat.valueOf(obj.optString("format", "MP4")) }
                    .getOrDefault(SavedFormat.MP4)
                list.add(
                    SavedItem(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        platform = obj.optString("platform", "Prism"),
                        format = fmt,
                        qualityLabel = obj.optString("qualityLabel"),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        sizeText = obj.optString("sizeText"),
                        thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                        contentUri = obj.optString("contentUri"),
                        filePath = obj.optString("filePath").takeIf { it.isNotBlank() },
                        fileName = obj.optString("fileName"),
                        displayPath = obj.optString("displayPath", "/Downloads/Prism"),
                        mimeType = obj.optString("mimeType", "video/mp4"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    companion object {
        private val KEY_DARK_THEME = booleanPreferencesKey("dark_theme")
        private val KEY_AUTO_EXTRACT = booleanPreferencesKey("auto_extract_on_paste")
        private val KEY_USE_COOKIES = booleanPreferencesKey("use_session_cookies")
        private val KEY_CUSTOM_DOWNLOAD_URI = stringPreferencesKey("custom_download_tree_uri")
        private val KEY_CUSTOM_DOWNLOAD_LABEL = stringPreferencesKey("custom_download_folder_label")
        private val KEY_SAVED_ITEMS_JSON = stringPreferencesKey("saved_items_json")
        private val KEY_HISTORY_JSON = stringPreferencesKey("history_entries_json")
    }
}
