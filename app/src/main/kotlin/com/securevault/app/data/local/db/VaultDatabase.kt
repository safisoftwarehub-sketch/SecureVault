package com.securevault.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.securevault.app.data.local.db.dao.FolderDao
import com.securevault.app.data.local.db.dao.IntruderDao
import com.securevault.app.data.local.db.dao.MediaDao
import com.securevault.app.data.local.db.entity.FolderEntity
import com.securevault.app.data.local.db.entity.IntruderEntity
import com.securevault.app.data.local.db.entity.MediaEntity

/**
 * Note on "encrypting the database": the *files* referenced by these rows are
 * AES-256-GCM encrypted on disk via [com.securevault.app.core.crypto.CryptoManager].
 * The metadata database itself (filenames, timestamps, folder names) lives in
 * this Room/SQLite file inside the app's private storage, which is sandboxed by
 * the OS and inaccessible to other apps without root. For an additional layer
 * on top of that (encrypting the SQLite pages themselves), swap this out for
 * SQLCipher's SupportFactory — see README "Hardening ideas" section for how to
 * wire that in without changing any DAO code.
 */
@Database(
    entities = [MediaEntity::class, FolderEntity::class, IntruderEntity::class],
    version = 1,
    exportSchema = true
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun folderDao(): FolderDao
    abstract fun intruderDao(): IntruderDao

    companion object {
        const val DATABASE_NAME = "securevault.db"
    }
}
