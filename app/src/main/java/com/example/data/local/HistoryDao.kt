package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM qr_history ORDER BY createdAt DESC LIMIT :limit")
    fun observeAll(limit: Int = 500): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM qr_history WHERE isFavorite = 1 ORDER BY createdAt DESC LIMIT :limit")
    fun observeFavorites(limit: Int = 500): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM qr_history ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getAllSnapshot(limit: Int = 2000): List<HistoryEntity>

    @Query("SELECT * FROM qr_history ORDER BY createdAt DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun getPage(limit: Int, offset: Int): List<HistoryEntity>

    @Query("SELECT content FROM qr_history")
    suspend fun getAllContents(): List<String>

    @Query("SELECT * FROM qr_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): HistoryEntity?

    @Query("SELECT COUNT(*) FROM qr_history")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: HistoryEntity): Long

    @Query("UPDATE qr_history SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE qr_history SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("DELETE FROM qr_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM qr_history")
    suspend fun clearAll()
}
