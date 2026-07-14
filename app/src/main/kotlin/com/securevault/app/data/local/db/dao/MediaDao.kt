package com.securevault.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.securevault.app.data.local.db.entity.MediaEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {

    @Query("SELECT * FROM media_items WHERE isDecoy = :decoy ORDER BY dateHidden DESC")
    fun observeAll(decoy: Boolean): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE folderId = :folderId AND isDecoy = :decoy ORDER BY dateHidden DESC")
    fun observeByFolder(folderId: Long, decoy: Boolean): Flow<List<MediaEntity>>

    @Query(
        """SELECT * FROM media_items 
           WHERE isDecoy = :decoy 
             AND (:mediaType IS NULL OR mediaType = :mediaType)
             AND (originalFileName LIKE '%' || :query || '%')
           ORDER BY dateHidden DESC"""
    )
    fun search(query: String, mediaType: String?, decoy: Boolean): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MediaEntity?

    @Query("SELECT * FROM media_items WHERE isDecoy = :decoy")
    suspend fun getAllOnce(decoy: Boolean): List<MediaEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: MediaEntity): Long

    @Update
    suspend fun update(entity: MediaEntity)

    @Delete
    suspend fun delete(entity: MediaEntity)

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM media_items WHERE folderId = :folderId")
    suspend fun countInFolder(folderId: Long): Int
}
