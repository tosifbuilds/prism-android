package io.github.tosifbuilds.prism.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import io.github.tosifbuilds.prism.model.SavedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class PublishedMediaFile(
    val contentUri: String,
    val filePath: String?,
    val fileName: String,
    val displayPath: String,
    val sizeBytes: Long,
    val mimeType: String
)

object MediaStorageHelper {

    private const val DOWNLOADS_SUBFOLDER = "Prism"
    private const val PICTURES_SUBFOLDER = "Prism"

    fun formatTreeUriLabel(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        return when {
            docId.startsWith("primary:") -> {
                val rel = docId.removePrefix("primary:").trim('/')
                if (rel.isEmpty()) "/Internal Storage" else "/$rel"
            }
            docId.contains(":") -> {
                val parts = docId.split(":", limit = 2)
                val volume = parts[0].ifBlank { "Storage" }
                val rel = parts.getOrNull(1).orEmpty().trim('/')
                if (rel.isEmpty()) "/$volume" else "/$volume/$rel"
            }
            else -> {
                val last = treeUri.lastPathSegment.orEmpty().substringAfter(':').trim('/')
                if (last.isNotEmpty()) "/$last" else "/Downloads/Prism"
            }
        }
    }

    suspend fun publishFileToDownloads(
        context: Context,
        sourceFile: File,
        desiredFileName: String,
        mimeType: String,
        customTreeUri: String? = null,
        customFolderLabel: String? = null
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        val sizeBytes = sourceFile.length()

        // 1. Try user-selected SAF folder via DocumentFile if configured and writable
        if (!customTreeUri.isNullOrBlank()) {
            val safResult = runCatching {
                publishViaSafTree(
                    context = context,
                    treeUri = Uri.parse(customTreeUri),
                    folderLabel = customFolderLabel ?: formatTreeUriLabel(Uri.parse(customTreeUri)),
                    sourceFile = sourceFile,
                    desiredFileName = desiredFileName,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes
                )
            }.getOrNull()
            if (safResult != null) return@withContext safResult
        }

        // 2. Seamless fallback to default MediaStore Downloads/Prism
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_SUBFOLDER"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, desiredFileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to save file to Downloads")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Unable to open output stream")

                val completeValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, completeValues, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }

            val publicPath = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "$DOWNLOADS_SUBFOLDER/$desiredFileName"
            ).absolutePath
            scanPathAsync(context, publicPath, mimeType)

            PublishedMediaFile(
                contentUri = uri.toString(),
                filePath = publicPath,
                fileName = desiredFileName,
                displayPath = "/Downloads/$DOWNLOADS_SUBFOLDER/$desiredFileName",
                sizeBytes = sizeBytes,
                mimeType = mimeType
            )
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                DOWNLOADS_SUBFOLDER
            )
            if (!dir.exists()) dir.mkdirs()
            val target = resolveUniqueFile(dir, desiredFileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(target).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            scanPathAsync(context, target.absolutePath, mimeType)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target
            )
            PublishedMediaFile(
                contentUri = uri.toString(),
                filePath = target.absolutePath,
                fileName = target.name,
                displayPath = "/Downloads/$DOWNLOADS_SUBFOLDER/${target.name}",
                sizeBytes = target.length(),
                mimeType = mimeType
            )
        }
    }

    private fun publishViaSafTree(
        context: Context,
        treeUri: Uri,
        folderLabel: String,
        sourceFile: File,
        desiredFileName: String,
        mimeType: String,
        sizeBytes: Long
    ): PublishedMediaFile? {
        val treeDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (!treeDoc.exists() || !treeDoc.canWrite()) return null

        val createdDoc = treeDoc.createFile(mimeType, desiredFileName) ?: return null
        try {
            context.contentResolver.openOutputStream(createdDoc.uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: run {
                createdDoc.delete()
                return null
            }
        } catch (e: Exception) {
            runCatching { createdDoc.delete() }
            return null
        }

        val resolvedName = createdDoc.name ?: desiredFileName
        return PublishedMediaFile(
            contentUri = createdDoc.uri.toString(),
            filePath = null,
            fileName = resolvedName,
            displayPath = "$folderLabel/$resolvedName",
            sizeBytes = sizeBytes,
            mimeType = mimeType
        )
    }

    suspend fun publishBytesToPictures(
        context: Context,
        bytes: ByteArray,
        desiredFileName: String,
        mimeType: String
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val relativePath = "${Environment.DIRECTORY_PICTURES}/$PICTURES_SUBFOLDER"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, desiredFileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to save image to Pictures")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                } ?: throw IllegalStateException("Unable to open image output stream")

                val completeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, completeValues, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }

            val publicPath = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "$PICTURES_SUBFOLDER/$desiredFileName"
            ).absolutePath
            scanPathAsync(context, publicPath, mimeType)

            PublishedMediaFile(
                contentUri = uri.toString(),
                filePath = publicPath,
                fileName = desiredFileName,
                displayPath = "/Pictures/$PICTURES_SUBFOLDER/$desiredFileName",
                sizeBytes = bytes.size.toLong(),
                mimeType = mimeType
            )
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                PICTURES_SUBFOLDER
            )
            if (!dir.exists()) dir.mkdirs()
            val target = resolveUniqueFile(dir, desiredFileName)
            target.writeBytes(bytes)
            scanPathAsync(context, target.absolutePath, mimeType)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target
            )
            PublishedMediaFile(
                contentUri = uri.toString(),
                filePath = target.absolutePath,
                fileName = target.name,
                displayPath = "/Pictures/$PICTURES_SUBFOLDER/${target.name}",
                sizeBytes = bytes.size.toLong(),
                mimeType = mimeType
            )
        }
    }

    suspend fun saveTextToDownloads(
        context: Context,
        desiredFileName: String,
        mimeType: String,
        textContent: String,
        customTreeUri: String? = null,
        customFolderLabel: String? = null
    ): PublishedMediaFile = withContext(Dispatchers.IO) {
        val stagingDir = File(context.cacheDir, "text_export").apply { mkdirs() }
        val tempFile = File(stagingDir, desiredFileName)
        try {
            tempFile.writeText(textContent, Charsets.UTF_8)
            publishFileToDownloads(
                context = context,
                sourceFile = tempFile,
                desiredFileName = desiredFileName,
                mimeType = mimeType,
                customTreeUri = customTreeUri,
                customFolderLabel = customFolderLabel
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    fun resolveShareableUri(context: Context, item: SavedItem): Uri? {
        if (item.contentUri.startsWith("content://")) {
            return Uri.parse(item.contentUri)
        }
        val path = item.filePath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }.getOrNull()
    }

    fun openSavedItem(context: Context, item: SavedItem): Boolean {
        val uri = resolveShareableUri(context, item) ?: return false
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, item.title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    fun shareSavedItem(context: Context, item: SavedItem): Boolean {
        val uri = resolveShareableUri(context, item) ?: return false
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Share").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    suspend fun deleteSavedItemFile(context: Context, item: SavedItem) = withContext(Dispatchers.IO) {
        if (item.contentUri.startsWith("content://")) {
            val uri = Uri.parse(item.contentUri)
            val deletedViaDoc = runCatching {
                DocumentFile.fromSingleUri(context, uri)?.delete() == true
            }.getOrDefault(false)
            if (!deletedViaDoc) {
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
        }
        item.filePath?.let { path ->
            runCatching {
                val file = File(path)
                if (file.exists()) file.delete()
            }
        }
    }

    private fun resolveUniqueFile(dir: File, desiredName: String): File {
        var candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val dot = desiredName.lastIndexOf('.')
        val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($index)$ext")
            index++
        }
        return candidate
    }

    private fun scanPathAsync(context: Context, path: String, mimeType: String) {
        runCatching {
            val file = File(path)
            if (file.exists()) {
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(path),
                    arrayOf(mimeType),
                    null
                )
            }
        }
    }
}
