package com.securevault.app.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Stores encrypted intruder-selfie file paths captured after failed unlock attempts. */
@Entity(tableName = "intruder_captures")
data class IntruderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val encryptedFilePath: String,
    val capturedAt: Long
)
