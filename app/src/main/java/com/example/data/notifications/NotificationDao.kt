package com.example.data.notifications

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query("SELECT * FROM app_notifications ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeAll(limit: Int = 100): Flow<List<AppNotificationEntity>>

    @Query("SELECT COUNT(*) FROM app_notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert
    suspend fun insert(entity: AppNotificationEntity): Long

    @Query("UPDATE app_notifications SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE app_notifications SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM app_notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM app_notifications")
    suspend fun clearAll()

    /** Keeps the inbox small: removes everything except the newest [keep] rows. */
    @Query(
        "DELETE FROM app_notifications WHERE id NOT IN " +
            "(SELECT id FROM app_notifications ORDER BY createdAt DESC, id DESC LIMIT :keep)"
    )
    suspend fun trimTo(keep: Int)
}
