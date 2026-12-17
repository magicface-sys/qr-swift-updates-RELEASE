package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WebsiteDraftDao {
    @Query("SELECT * FROM website_drafts ORDER BY updatedAtMs DESC")
    fun observeAllDrafts(): Flow<List<WebsiteDraftEntity>>

    @Query("SELECT * FROM website_drafts WHERE isGuestDraft = 1 ORDER BY updatedAtMs DESC")
    suspend fun getPendingGuestDrafts(): List<WebsiteDraftEntity>

    @Query("SELECT * FROM website_drafts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WebsiteDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(draft: WebsiteDraftEntity)

    @Query("DELETE FROM website_drafts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM website_drafts WHERE isGuestDraft = 1")
    suspend fun countGuestDrafts(): Int
}
