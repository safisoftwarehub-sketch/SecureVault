package com.securevault.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.securevault.app.data.local.db.entity.IntruderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IntruderDao {
    @Query("SELECT * FROM intruder_captures ORDER BY capturedAt DESC")
    fun observeAll(): Flow<List<IntruderEntity>>

    @Insert
    suspend fun insert(entity: IntruderEntity): Long

    @Delete
    suspend fun delete(entity: IntruderEntity)

    @Query("DELETE FROM intruder_captures")
    suspend fun clearAll()
}
