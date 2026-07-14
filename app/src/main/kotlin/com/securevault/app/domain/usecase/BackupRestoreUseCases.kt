package com.securevault.app.domain.usecase

import android.content.Context
import android.net.Uri
import com.securevault.app.core.crypto.CryptoManager
import com.securevault.app.core.util.VaultStorage
import com.securevault.app.data.local.db.dao.FolderDao
import com.securevault.app.data.local.db.dao.MediaDao
import com.securevault.app.data.local.db.entity.FolderEntity
import com.securevault.app.data.local.db.entity.MediaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject

/**
 * Portable backup: since the vault's real encryption key lives non-exportably
 * inside Android Keystore, a raw copy of the .enc files would only be
 * restorable on the *same device*. To make backups portable (e.g. moving to a
 * new phone), we decrypt each item transiently and re-encrypt it with a key
 * derived from a user-chosen backup password (PBKDF2 -> AES-256-GCM), bundled
 * together with a JSON manifest of metadata into a single .svbackup zip file.
 *
 * The backup password is never stored anywhere — losing it means the backup
 * is unrecoverable, which is the same trade-off as the vault PIN itself.
 */
class BackupVaultUseCase @Inject constructor(
    private val context: Context,
    private val mediaDao: MediaDao,
    private val folderDao: FolderDao,
    private val cryptoManager: CryptoManager,
    private val vaultStorage: VaultStorage
) {
    suspend operator fun invoke(destinationUri: Uri, backupPassword: String, decoy: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val media = mediaDao.getAllOnce(decoy)
                // Note: v1 backup format restores media into the root (no folder) on the target
                // device; folder structure is left as a documented future enhancement (see README).

                val manifest = JSONObject()
                val itemsJson = JSONArray()

                context.contentResolver.openOutputStream(destinationUri)?.use { rawOut ->
                    ZipOutputStream(rawOut).use { zip ->
                        // salt header entry (plaintext, needed to re-derive the key on restore)
                        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                        zip.putNextEntry(ZipEntry("salt.bin"))
                        zip.write(salt)
                        zip.closeEntry()
                        val realKey = deriveKey(backupPassword, salt)

                        media.forEachIndexed { index, item ->
                            val plain = File(vaultStorage.tempDecryptedDir(), "backup_tmp_$index")
                            java.io.FileInputStream(item.encryptedFilePath).use { input ->
                                plain.outputStream().use { out ->
                                    cryptoManager.decryptStream(input, out, useDecoyKey = decoy)
                                }
                            }
                            val entryName = "media/$index.bin"
                            zip.putNextEntry(ZipEntry(entryName))
                            encryptWithKey(plain.inputStream(), zip, realKey)
                            zip.closeEntry()
                            plain.delete()

                            itemsJson.put(
                                JSONObject().apply {
                                    put("entry", entryName)
                                    put("originalFileName", item.originalFileName)
                                    put("mediaType", item.mediaType)
                                    put("sizeBytes", item.sizeBytes)
                                    put("sha256", item.sha256)
                                    put("dateHidden", item.dateHidden)
                                    put("mimeType", item.mimeType)
                                    put("durationMs", item.durationMs ?: JSONObject.NULL)
                                }
                            )
                        }
                        manifest.put("items", itemsJson)
                        manifest.put("version", 1)
                        manifest.put("createdAt", System.currentTimeMillis())

                        zip.putNextEntry(ZipEntry("manifest.json"))
                        zip.write(manifest.toString().toByteArray())
                        zip.closeEntry()
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open destination"))

                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun encryptWithKey(input: java.io.InputStream, output: java.io.OutputStream, key: SecretKeySpec) {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        output.write(iv)
        javax.crypto.CipherOutputStream(output, cipher).use { cOut -> input.use { it.copyTo(cOut) } }
    }
}

class RestoreVaultUseCase @Inject constructor(
    private val context: Context,
    private val mediaDao: MediaDao,
    private val cryptoManager: CryptoManager,
    private val vaultStorage: VaultStorage
) {
    suspend operator fun invoke(sourceUri: Uri, backupPassword: String, decoy: Boolean): Result<Int> =
        withContext(Dispatchers.IO) {
            try {
                var restoredCount = 0
                context.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
                    // First pass: extract salt + manifest + media entries into a temp staging dir,
                    // since ZipInputStream is forward-only and manifest may appear after media entries.
                    val stagingDir = vaultStorage.backupStagingDir()
                    stagingDir.listFiles()?.forEach { it.delete() }

                    ZipInputStream(rawIn).use { zip ->
                        var entry: ZipEntry? = zip.nextEntry
                        while (entry != null) {
                            val outFile = File(stagingDir, entry.name.replace("/", "_"))
                            outFile.parentFile?.mkdirs()
                            outFile.outputStream().use { out -> zip.copyTo(out) }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }

                    val saltFile = File(stagingDir, "salt.bin")
                    val manifestFile = File(stagingDir, "manifest.json")
                    if (!saltFile.exists() || !manifestFile.exists()) {
                        return@withContext Result.failure(IllegalStateException("Not a valid SecureVault backup"))
                    }
                    val salt = saltFile.readBytes()
                    val key = deriveKey(backupPassword, salt)
                    val manifest = JSONObject(manifestFile.readText())
                    val items = manifest.getJSONArray("items")

                    for (i in 0 until items.length()) {
                        val obj = items.getJSONObject(i)
                        val entryFileName = (obj.getString("entry")).replace("/", "_")
                        val encryptedBackupEntry = File(stagingDir, entryFileName)
                        if (!encryptedBackupEntry.exists()) continue

                        // Decrypt with backup key, then re-encrypt with this device's Keystore key
                        val plainTemp = File(stagingDir, "plain_$i")
                        decryptWithKey(encryptedBackupEntry.inputStream(), plainTemp.outputStream(), key)

                        val destFile = vaultStorage.newEncryptedFile(decoy, "")
                        val sha256 = plainTemp.inputStream().use { input ->
                            destFile.outputStream().use { output ->
                                cryptoManager.encryptStream(input, output, useDecoyKey = decoy)
                            }
                        }
                        plainTemp.delete()

                        mediaDao.insert(
                            MediaEntity(
                                originalFileName = obj.getString("originalFileName"),
                                encryptedFilePath = destFile.absolutePath,
                                thumbnailPath = null,
                                mediaType = obj.getString("mediaType"),
                                folderId = null,
                                sizeBytes = obj.getLong("sizeBytes"),
                                sha256 = sha256,
                                dateHidden = obj.getLong("dateHidden"),
                                dateOriginalCreated = null,
                                mimeType = obj.getString("mimeType"),
                                durationMs = if (obj.isNull("durationMs")) null else obj.getLong("durationMs"),
                                isDecoy = decoy
                            )
                        )
                        restoredCount++
                    }
                    stagingDir.listFiles()?.forEach { it.delete() }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open backup file"))

                Result.success(restoredCount)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun decryptWithKey(input: java.io.InputStream, output: java.io.OutputStream, key: SecretKeySpec) {
        input.use { inp ->
            val iv = ByteArray(12)
            var read = 0
            while (read < 12) {
                val n = inp.read(iv, read, 12 - read)
                if (n == -1) throw java.io.EOFException("Truncated backup entry")
                read += n
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            javax.crypto.CipherInputStream(inp, cipher).use { cIn -> cIn.copyTo(output) }
        }
    }
}
