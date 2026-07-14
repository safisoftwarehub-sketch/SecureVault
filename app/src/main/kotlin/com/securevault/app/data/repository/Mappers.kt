package com.securevault.app.data.repository

import com.securevault.app.data.local.db.entity.FolderEntity
import com.securevault.app.data.local.db.entity.MediaEntity
import com.securevault.app.domain.model.Folder
import com.securevault.app.domain.model.MediaItem
import com.securevault.app.domain.model.MediaType

fun MediaEntity.toDomain(): MediaItem = MediaItem(
    id = id,
    originalFileName = originalFileName,
    encryptedFilePath = encryptedFilePath,
    thumbnailPath = thumbnailPath,
    mediaType = MediaType.valueOf(mediaType),
    folderId = folderId,
    sizeBytes = sizeBytes,
    sha256 = sha256,
    dateHidden = dateHidden,
    dateOriginalCreated = dateOriginalCreated,
    mimeType = mimeType,
    durationMs = durationMs
)

fun MediaItem.toEntity(isDecoy: Boolean): MediaEntity = MediaEntity(
    id = id,
    originalFileName = originalFileName,
    encryptedFilePath = encryptedFilePath,
    thumbnailPath = thumbnailPath,
    mediaType = mediaType.name,
    folderId = folderId,
    sizeBytes = sizeBytes,
    sha256 = sha256,
    dateHidden = dateHidden,
    dateOriginalCreated = dateOriginalCreated,
    mimeType = mimeType,
    durationMs = durationMs,
    isDecoy = isDecoy
)

fun FolderEntity.toDomain(itemCount: Int = 0): Folder = Folder(
    id = id,
    name = name,
    createdAt = createdAt,
    itemCount = itemCount
)
