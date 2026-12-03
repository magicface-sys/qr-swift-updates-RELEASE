package com.example.data.local

import com.example.domain.qr.QrContentClassifier
import kotlinx.coroutines.flow.Flow

class HistoryRepository(private val historyDao: HistoryDao) {

    fun observeHistory(): Flow<List<HistoryEntity>> = historyDao.observeAll()

    fun observeFavorites(): Flow<List<HistoryEntity>> = historyDao.observeFavorites()

    fun observeCount(): Flow<Int> = historyDao.observeCount()

    suspend fun getAllSnapshot(): List<HistoryEntity> = historyDao.getAllSnapshot()

    suspend fun saveEntry(
        content: String,
        source: HistorySource,
        timestamp: Long = System.currentTimeMillis(),
        title: String = "",
        isFavorite: Boolean = false,
        barcodeFormat: String = "QR_CODE"
    ): Long {
        val classification = QrContentClassifier.classify(content)
        val entity = HistoryEntity(
            content = content,
            contentType = classification.type.name,
            source = source.name,
            createdAt = timestamp,
            title = title.trim().take(80),
            isFavorite = isFavorite,
            barcodeFormat = barcodeFormat.ifBlank { "QR_CODE" }
        )
        return historyDao.insert(entity)
    }

    suspend fun setFavorite(id: Long, isFavorite: Boolean) {
        historyDao.setFavorite(id, isFavorite)
    }

    suspend fun renameEntry(id: Long, newTitle: String) {
        historyDao.rename(id, newTitle.trim().take(80))
    }

    suspend fun deleteById(id: Long) {
        historyDao.deleteById(id)
    }

    suspend fun clearAll() {
        historyDao.clearAll()
    }
}
