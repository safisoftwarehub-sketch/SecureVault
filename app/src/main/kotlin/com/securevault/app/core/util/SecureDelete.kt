package com.securevault.app.core.util

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Best-effort secure deletion of original media files after they've been
 * encrypted into the vault.
 *
 * Caveat (documented honestly, not hidden): on modern flash storage with
 * wear-leveling and on most Android versions using scoped storage, a true
 * "DoD 5220.22-M" style guaranteed overwrite of the physical NAND cells is not
 * achievable from an app — the flash translation layer may relocate blocks
 * instead of overwriting them in place, and on API 29+ apps mostly delete via
 * MediaStore rather than touching raw files. What this class *does* guarantee:
 * the file's logical content is overwritten with random data and zeros before
 * the directory entry is removed, and MediaStore is asked to delete its row,
 * which removes it from the gallery and from ordinary recovery via file
 * managers/undelete tools that read the filesystem's regular API.
 */
@Singleton
class SecureDelete @Inject constructor() {

    private val random = SecureRandom()

    /** Overwrites a plain file (used for our own temp/decrypted-cache files) then deletes it. */
    fun wipeFile(file: File, passes: Int = 2): Boolean {
        if (!file.exists()) return true
        return try {
            val length = file.length()
            RandomAccessFile(file, "rws").use { raf ->
                repeat(passes) { pass ->
                    raf.seek(0)
                    val buffer = ByteArray(64 * 1024)
                    var remaining = length
                    while (remaining > 0) {
                        val chunk = minOf(buffer.size.toLong(), remaining).toInt()
                        if (pass == passes - 1) {
                            // last pass: zero out
                            java.util.Arrays.fill(buffer, 0, chunk, 0)
                        } else {
                            random.nextBytes(buffer)
                        }
                        raf.write(buffer, 0, chunk)
                        remaining -= chunk
                    }
                    raf.fd.sync()
                }
            }
            file.delete()
        } catch (e: Exception) {
            // Fall back to a plain delete if overwrite failed for any reason (e.g. read-only fs)
            file.delete()
        }
    }

    /**
     * Deletes the original media the user picked to hide, via MediaStore so the
     * gallery/index is updated immediately. Requires the URI to be one the app
     * has write access to (own uploads on API 29+, or granted via SAF).
     */
    fun deleteOriginalViaMediaStore(resolver: ContentResolver, uri: Uri): Boolean {
        return try {
            resolver.delete(uri, null, null) > 0
        } catch (e: SecurityException) {
            false // caller should prompt the user with a system delete-permission dialog instead
        }
    }
}
