package com.example.data.notifications

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY timestampMs DESC, id DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT * FROM notifications WHERE dedupeKey = :dedupeKey AND timestampMs >= :sinceMs ORDER BY timestampMs DESC LIMIT 1")
    suspend fun findRecentDuplicate(dedupeKey: String, sinceMs: Long): NotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: NotificationEntity): Long

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markAsRead(id: Long)

    @Query("UPDATE notifications SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllAsRead()

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notifications")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM notifications")
    suspend fun countAll(): Int

    @Query(
        """
        DELETE FROM notifications
        WHERE id NOT IN (
            SELECT id FROM notifications
            ORDER BY timestampMs DESC, id DESC
            LIMIT :maxCount
        )
        """
    )
    suspend fun pruneToLimit(maxCount: Int)

    @Transaction
    suspend fun insertWithDedupeAndLimit(
        entity: NotificationEntity,
        dedupeWindowMs: Long,
        maxCount: Int = MAX_STORED_NOTIFICATIONS
    ): Long? {
        if (entity.dedupeKey.isNotBlank() && dedupeWindowMs > 0L) {
            val cutoff = entity.timestampMs - dedupeWindowMs
            val recent = findRecentDuplicate(entity.dedupeKey, cutoff)
            if (recent != null) return null
        }
        val insertedId = insert(entity)
        pruneToLimit(maxCount)
        return insertedId
    }

    companion object {
        const val MAX_STORED_NOTIFICATIONS = 100
    }
}
