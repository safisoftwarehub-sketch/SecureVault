package com.securevault.app.domain.model

enum class MediaType { IMAGE, VIDEO }

data class MediaItem(
    val id: Long = 0,
    val originalFileName: String,
    val encryptedFilePath: String,
    val thumbnailPath: String?,
    val mediaType: MediaType,
    val folderId: Long?,
    val sizeBytes: Long,
    val sha256: String,
    val dateHidden: Long,
    val dateOriginalCreated: Long?,
    val mimeType: String,
    val durationMs: Long? = null // videos only
)
