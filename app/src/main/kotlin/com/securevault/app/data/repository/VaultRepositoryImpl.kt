package com.securevault.app.data.repository

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.securevault.app.core.crypto.CryptoManager
import com.securevault.app.core.util.FileUtils
import com.securevault.app.core.util.SecureDelete
import com.securevault.app.core.util.VaultStorage
import com.securevault.app.data.local.db.dao.FolderDao
import com.securevault.app.data.local.db.dao.MediaDao
import com.securevault.app.data.local.db.entity.FolderEntity
import com.securevault.app.domain.model.Folder
import com.securevault.app.domain.model.MediaItem
import com.securevault.app.domain.repository.HideProgress
import com.securevault.app.domain.repository.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VaultRepositoryImpl @Inject constructor(
    private val context: Context,
    private val mediaDao: MediaDao,
    private val folderDao: FolderDao,
    private val cryptoManager: CryptoManager,
    private val vaultStorage: VaultStorage,
    private val fileUtils: FileUtils,
    private val secureDelete: SecureDelete
) : VaultRepository {

    override fun observeVault(folderId: Long?, decoy: Boolean): Flow<List<MediaItem>> =
        (if (folderId == null) mediaDao.observeAll(decoy) else mediaDao.observeByFolder(folderId, decoy))
            .map { list -> list.map { it.toDomain() } }

    override fun search(query: String, mediaTypeFilter: String?, decoy: Boolean): Flow<List<MediaItem>> =
        mediaDao.search(query, mediaTypeFilter, decoy).map { list -> list.map { it.toDomain() } }

    override fun observeFolders(decoy: Boolean): Flow<List<Folder>> =
        combine(folderDao.observeAll(decoy), mediaDao.observeAll(decoy)) { folders, media ->
            folders.map { f ->
                f.toDomain(itemCount = media.count { it.folderId == f.id })
            }
        }

    override suspend fun createFolder(name: String, decoy: Boolean): Folder = withContext(Dispatchers.IO) {
        val entity = FolderEntity(name = name, createdAt = System.currentTimeMillis(), isDecoy = decoy)
        val id = folderDao.insert(entity)
        entity.copy(id = id).toDomain()
    }

    override suspend fun deleteFolder(folderId: Long) = withContext(Dispatchers.IO) {
        folderDao.getById(folderId)?.let { folderDao.delete(it) }
        // media rows fall back to folderId = null via ON DELETE SET NULL (files are untouched)
    }

    override fun hideMedia(
        uris: List<Uri>,
        folderId: Long?,
        deleteOriginal: Boolean,
        decoy: Boolean
    ): Flow<HideProgress> = flow {
        val total = uris.size
        uris.forEachIndexed { index, uri ->
            val displayName = fileUtils.queryDisplayName(uri)
            emit(HideProgress.InProgress(index + 1, total, displayName))
            try {
                val item = encryptSingle(uri, folderId, decoy)
                if (deleteOriginal) {
                    secureDelete.deleteOriginalViaMediaStore(context.contentResolver, uri)
                }
                emit(HideProgress.ItemComplete(item))
            } catch (e: Exception) {
                emit(HideProgress.ItemFailed(displayName, e.message ?: "Unknown error"))
            }
        }
        emit(HideProgress.Done)
    }.flowOn(Dispatchers.IO)

    private suspend fun encryptSingle(uri: Uri, folderId: Long?, decoy: Boolean): MediaItem {
        val displayName = fileUtils.queryDisplayName(uri)
        val mime = fileUtils.mimeType(uri)
        val mediaType = fileUtils.mediaTypeFromMime(mime)
        val size = fileUtils.querySize(uri)

        val destFile = vaultStorage.newEncryptedFile(decoy, displayName.substringAfterLast('.', ""))
        val sha256 = context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                cryptoManager.encryptStream(input, output, useDecoyKey = decoy)
            }
        } ?: throw IllegalStateException("Could not open input stream for $uri")

        // Thumbnail: decrypt-free path — generate from a temp copy since we need raw bytes
        var thumbnailPath: String? = null
        var durationMs: Long? = null
        try {
            val tempRaw = File(vaultStorage.tempDecryptedDir(), "thumbsrc_${System.currentTimeMillis()}")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempRaw).use { it2 -> input.copyTo(it2) }
            }
            val thumbBytes = fileUtils.generateThumbnail(tempRaw, mediaType)
            if (mediaType == com.securevault.app.domain.model.MediaType.VIDEO) {
                durationMs = fileUtils.videoDurationMs(tempRaw)
            }
            if (thumbBytes != null) {
                val thumbFile = vaultStorage.newThumbnailFile(decoy)
                java.io.ByteArrayInputStream(thumbBytes).use { input ->
                    FileOutputStream(thumbFile).use { output ->
                        cryptoManager.encryptStream(input, output, useDecoyKey = decoy)
                    }
                }
                thumbnailPath = thumbFile.absolutePath
            }
            secureDelete.wipeFile(tempRaw)
        } catch (e: Exception) {
            // Thumbnail generation is best-effort; the vault item is still valid without one.
        }

        val entity = com.securevault.app.data.local.db.entity.MediaEntity(
            originalFileName = displayName,
            encryptedFilePath = destFile.absolutePath,
            thumbnailPath = thumbnailPath,
            mediaType = mediaType.name,
            folderId = folderId,
            sizeBytes = size,
            sha256 = sha256,
            dateHidden = System.currentTimeMillis(),
            dateOriginalCreated = null,
            mimeType = mime,
            durationMs = durationMs,
            isDecoy = decoy
        )
        val id = mediaDao.insert(entity)
        return entity.copy(id = id).toDomain()
    }

    override suspend fun decryptToTempFile(item: MediaItem, decoy: Boolean): File = withContext(Dispatchers.IO) {
        val outFile = File(vaultStorage.tempDecryptedDir(), "${item.id}_${item.originalFileName}")
        FileInputStream(item.encryptedFilePath).use { input ->
            FileOutputStream(outFile).use { output ->
                cryptoManager.decryptStream(input, output, useDecoyKey = decoy)
            }
        }
        outFile
    }

    override suspend fun unhideToGallery(item: MediaItem, decoy: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            val decrypted = decryptToTempFile(item, decoy)
            val resolver = context.contentResolver
            val collection = if (item.mediaType == com.securevault.app.domain.model.MediaType.VIDEO) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, item.originalFileName)
                put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SecureVault")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(collection, values) ?: return@withContext false
            resolver.openOutputStream(uri)?.use { out ->
                decrypted.inputStream().use { it.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            secureDelete.wipeFile(decrypted)

            // Remove from vault: delete encrypted files + row
            File(item.encryptedFilePath).delete()
            item.thumbnailPath?.let { File(it).delete() }
            mediaDao.deleteById(item.id)
            true
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun deletePermanently(item: MediaItem, decoy: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            secureDelete.wipeFile(File(item.encryptedFilePath))
            item.thumbnailPath?.let { secureDelete.wipeFile(File(it)) }
            mediaDao.deleteById(item.id)
            true
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun verifyIntegrity(item: MediaItem, decoy: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            val tempFile = File(vaultStorage.tempDecryptedDir(), "integrity_check_${item.id}")
            FileInputStream(item.encryptedFilePath).use { input ->
                FileOutputStream(tempFile).use { output ->
                    cryptoManager.decryptStream(input, output, useDecoyKey = decoy)
                }
            }
            val hash = tempFile.inputStream().use { stream ->
                cryptoManager.sha256Hex(stream.readBytes())
            }
            secureDelete.wipeFile(tempFile)
            hash == item.sha256
        } catch (e: SecurityException) {
            false // GCM tag mismatch -> tampered/corrupted
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun getVaultStats(decoy: Boolean): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val all = mediaDao.getAllOnce(decoy)
        all.size to all.sumOf { it.sizeBytes }
    }
}
