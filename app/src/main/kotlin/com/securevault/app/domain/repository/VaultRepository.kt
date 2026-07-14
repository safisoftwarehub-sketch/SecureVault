package com.securevault.app.domain.repository

import android.net.Uri
import com.securevault.app.domain.model.Folder
import com.securevault.app.domain.model.MediaItem
import kotlinx.coroutines.flow.Flow
import java.io.File

sealed class HideProgress {
    data class InProgress(val current: Int, val total: Int, val fileName: String) : HideProgress()
    data class ItemComplete(val item: MediaItem) : HideProgress()
    data class ItemFailed(val fileName: String, val error: String) : HideProgress()
    data object Done : HideProgress()
}

interface VaultRepository {
    fun observeVault(folderId: Long?, decoy: Boolean): Flow<List<MediaItem>>
    fun search(query: String, mediaTypeFilter: String?, decoy: Boolean): Flow<List<MediaItem>>
    fun observeFolders(decoy: Boolean): Flow<List<Folder>>

    suspend fun createFolder(name: String, decoy: Boolean): Folder
    suspend fun deleteFolder(folderId: Long)

    /** Encrypts each picked URI into the vault, emitting progress as it goes. */
    fun hideMedia(uris: List<Uri>, folderId: Long?, deleteOriginal: Boolean, decoy: Boolean): Flow<HideProgress>

    /** Decrypts vault item to a temp file (for viewing, sharing, or exporting back to gallery). */
    suspend fun decryptToTempFile(item: MediaItem, decoy: Boolean): File

    /** Restores the item back into the public gallery (MediaStore) and removes it from the vault. */
    suspend fun unhideToGallery(item: MediaItem, decoy: Boolean): Boolean

    suspend fun deletePermanently(item: MediaItem, decoy: Boolean): Boolean

    suspend fun verifyIntegrity(item: MediaItem, decoy: Boolean): Boolean

    suspend fun getVaultStats(decoy: Boolean): Pair<Int, Long> // (item count, total bytes)
}
