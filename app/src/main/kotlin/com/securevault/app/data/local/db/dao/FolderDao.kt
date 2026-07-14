package com.securevault.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.securevault.app.data.local.db.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {

    @Query("SELECT * FROM folders WHERE isDecoy = :decoy ORDER BY name ASC")
    fun observeAll(decoy: Boolean): Flow<List<FolderEntity>>

    @Insert
    suspend fun insert(entity: FolderEntity): Long

    @Delete
    suspend fun delete(entity: FolderEntity)

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FolderEntity?
}
