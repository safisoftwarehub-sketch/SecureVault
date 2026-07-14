package com.securevault.app.core.util

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.securevault.app.domain.model.MediaType
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileUtils @Inject constructor(
    private val context: Context
) {
    fun queryDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx != -1 && cursor.moveToFirst()) return cursor.getString(idx)
        }
        return uri.lastPathSegment ?: "file_${System.currentTimeMillis()}"
    }

    fun querySize(uri: Uri): Long {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (idx != -1 && cursor.moveToFirst()) return cursor.getLong(idx)
        }
        return 0L
    }

    fun mimeType(uri: Uri): String =
        context.contentResolver.getType(uri) ?: guessMimeFromName(queryDisplayName(uri))

    private fun guessMimeFromName(name: String): String {
        val ext = MimeTypeMap.getFileExtensionFromUrl(name)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    fun mediaTypeFromMime(mime: String): MediaType =
        if (mime.startsWith("video")) MediaType.VIDEO else MediaType.IMAGE

    /** Generates a small JPEG thumbnail (as bytes) for images or videos, for gallery-grid previews. */
    fun generateThumbnail(sourceFile: File, mediaType: MediaType): ByteArray? {
        return try {
            val bitmap: Bitmap? = when (mediaType) {
                MediaType.IMAGE -> {
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                    android.graphics.BitmapFactory.decodeFile(sourceFile.absolutePath, opts)
                }
                MediaType.VIDEO -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(sourceFile.absolutePath)
                        retriever.frameAtTime
                    } finally {
                        retriever.release()
                    }
                }
            }
            bitmap?.let {
                val scaled = Bitmap.createScaledBitmap(
                    it, 320, (320f * it.height / it.width).toInt().coerceAtLeast(1), true
                )
                ByteArrayOutputStream().use { stream ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 70, stream)
                    stream.toByteArray()
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    fun videoDurationMs(sourceFile: File): Long? = try {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(sourceFile.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } finally {
            retriever.release()
        }
    } catch (e: Exception) {
        null
    }
}
