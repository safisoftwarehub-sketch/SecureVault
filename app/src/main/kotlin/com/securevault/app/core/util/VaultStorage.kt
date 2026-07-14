package com.securevault.app.core.util

import android.content.Context
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * All encrypted media lives under the app's private storage
 * (`/data/data/com.securevault.app/files/...`), which is sandboxed by Android
 * and not accessible to other apps or the media scanner without root.
 */
@Singleton
class VaultStorage @Inject constructor(
    private val context: Context
) {
    private fun root(decoy: Boolean): File {
        val dirName = if (decoy) "decoy_vault" else "vault"
        return File(context.filesDir, dirName).apply { mkdirs() }
    }

    fun encryptedMediaDir(decoy: Boolean): File = File(root(decoy), "media").apply { mkdirs() }
    fun thumbnailDir(decoy: Boolean): File = File(root(decoy), "thumbnails").apply { mkdirs() }

    fun newEncryptedFile(decoy: Boolean, extensionHint: String): File =
        File(encryptedMediaDir(decoy), "${UUID.randomUUID()}.enc")

    fun newThumbnailFile(decoy: Boolean): File =
        File(thumbnailDir(decoy), "${UUID.randomUUID()}.enc")

    /** Scratch space for decrypt-to-view / decrypt-to-share; wiped via [SecureDelete] after use. */
    fun tempDecryptedDir(): File = File(context.cacheDir, "decrypted").apply { mkdirs() }

    fun sharedMediaDir(): File = File(context.cacheDir, "shared").apply { mkdirs() }

    fun backupStagingDir(): File = File(context.cacheDir, "backup_staging").apply { mkdirs() }

    fun clearTempCaches() {
        tempDecryptedDir().listFiles()?.forEach { it.delete() }
        sharedMediaDir().listFiles()?.forEach { it.delete() }
    }
}
