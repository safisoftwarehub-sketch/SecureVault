package com.securevault.app.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "media_items",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("folderId"), Index("dateHidden"), Index("originalFileName")]
)
data class MediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalFileName: String,
    val encryptedFilePath: String,
    val thumbnailPath: String?,
    @ColumnInfo(defaultValue = "IMAGE") val mediaType: String,
    val folderId: Long?,
    val sizeBytes: Long,
    val sha256: String,
    val dateHidden: Long,
    val dateOriginalCreated: Long?,
    val mimeType: String,
    val durationMs: Long?,
    @ColumnInfo(defaultValue = "0") val isDecoy: Boolean = false
)
