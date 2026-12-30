package com.msmmovin.tubemate.data.status

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.local.LocalStorageManager
import com.msmmovin.tubemate.data.model.StatusItem
import com.msmmovin.tubemate.util.UrlAndFileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class WhatsAppStatusRepository(
    private val context: Context,
    private val storageManager: LocalStorageManager
) {

    companion object {
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "3gp", "webm")
    }

    fun buildSafPickerIntent(isBusiness: Boolean): Intent {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val subPath = if (isBusiness) {
                "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"
            } else {
                "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"
            }
            val initialUri = DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:$subPath"
            )
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
        }
        return intent
    }

    suspend fun persistSafPermission(uri: Uri, isBusiness: Boolean) {
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            storageManager.setWhatsAppTreeUri(uri.toString(), isBusiness)
        }
    }

    suspend fun loadStatuses(
        waTreeUriStr: String?,
        wabTreeUriStr: String?
    ): List<StatusItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<StatusItem>()
        val seenNames = mutableSetOf<String>()

        // 1. Read persisted SAF URIs (Android 11-16+)
        readSafTree(waTreeUriStr, "WhatsApp", results, seenNames)
        readSafTree(wabTreeUriStr, "WhatsApp Business", results, seenNames)

        // 2. Fallback / Legacy Direct Storage Paths (Android <= 10 or granted storage)
        if (hasLegacyReadPermission()) {
            val roots = listOf(
                Environment.getExternalStorageDirectory().absolutePath + "/WhatsApp/Media/.Statuses" to "WhatsApp",
                Environment.getExternalStorageDirectory().absolutePath + "/Android/media/com.whatsapp/WhatsApp/Media/.Statuses" to "WhatsApp",
                Environment.getExternalStorageDirectory().absolutePath + "/WhatsApp Business/Media/.Statuses" to "WhatsApp Business",
                Environment.getExternalStorageDirectory().absolutePath + "/Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses" to "WhatsApp Business"
            )
            for ((path, label) in roots) {
                val dir = File(path)
                if (dir.exists() && dir.isDirectory) {
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile && !file.name.startsWith(".")) {
                            val ext = file.extension.lowercase()
                            val isVideo = ext in VIDEO_EXTENSIONS
                            val isImage = ext in IMAGE_EXTENSIONS
                            if ((isVideo || isImage) && seenNames.add(file.name)) {
                                results.add(
                                    StatusItem(
                                        uri = Uri.fromFile(file),
                                        fileName = file.name,
                                        isVideo = isVideo,
                                        lastModifiedMillis = file.lastModified(),
                                        sizeBytes = file.length(),
                                        sourceApp = label
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        results.sortedByDescending { it.lastModifiedMillis }
    }

    private fun readSafTree(
        uriStr: String?,
        sourceLabel: String,
        out: MutableList<StatusItem>,
        seenNames: MutableSet<String>
    ) {
        if (uriStr.isNullOrBlank()) return
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return
        val rootDoc = runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull() ?: return
        if (!rootDoc.exists() || !rootDoc.canRead()) return

        // If user selected parent Media folder instead of .Statuses, auto-descend into .Statuses
        val targetDoc = if (rootDoc.name == ".Statuses") {
            rootDoc
        } else {
            rootDoc.findFile(".Statuses") ?: rootDoc
        }

        targetDoc.listFiles().forEach { doc ->
            val name = doc.name ?: return@forEach
            if (!doc.isFile || name.startsWith(".")) return@forEach
            val ext = name.substringAfterLast('.', "").lowercase()
            val isVideo = ext in VIDEO_EXTENSIONS
            val isImage = ext in IMAGE_EXTENSIONS
            if ((isVideo || isImage) && seenNames.add(name)) {
                out.add(
                    StatusItem(
                        uri = doc.uri,
                        fileName = name,
                        isVideo = isVideo,
                        lastModifiedMillis = doc.lastModified(),
                        sizeBytes = doc.length(),
                        sourceApp = sourceLabel
                    )
                )
            }
        }
    }

    private fun hasLegacyReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun saveStatusToGallery(item: StatusItem): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val mimeType = if (item.isVideo) "video/mp4" else "image/jpeg"
            val ext = item.fileName.substringAfterLast('.', if (item.isVideo) "mp4" else "jpg")
            val cleanName = "WA_Status_${System.currentTimeMillis()}.$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (item.isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relativePath = if (item.isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/${AppConstants.DOWNLOAD_FOLDER_NAME}"
                } else {
                    "${Environment.DIRECTORY_PICTURES}/${AppConstants.DOWNLOAD_FOLDER_NAME}"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val destUri = context.contentResolver.insert(collection, values)
                    ?: error("Failed to create MediaStore entry")

                openStatusInputStream(item.uri)?.use { input ->
                    context.contentResolver.openOutputStream(destUri)?.use { output ->
                        input.copyTo(output)
                    } ?: error("Failed to open output stream")
                } ?: error("Failed to read source status")

                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                context.contentResolver.update(destUri, values, null, null)
                "$relativePath/$cleanName"
            } else {
                val dir = UrlAndFileUtils.getPublicDownloadDir()
                val destFile = File(dir, cleanName)
                openStatusInputStream(item.uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Failed to read source status")
                UrlAndFileUtils.scanMediaFile(context, destFile)
                destFile.absolutePath
            }
        }
    }

    private fun openStatusInputStream(uri: Uri) =
        if (uri.scheme == "file") {
            FileInputStream(File(uri.path!!))
        } else {
            context.contentResolver.openInputStream(uri)
        }
}
