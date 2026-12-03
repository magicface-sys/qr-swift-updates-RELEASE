package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class HistorySource {
    SCANNED_CAMERA,
    SCANNED_GALLERY,
    GENERATED
}

@Entity(
    tableName = "qr_history",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["source"])
    ]
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val content: String,
    val contentType: String,
    val source: String,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "") val title: String = "",
    @ColumnInfo(defaultValue = "0") val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "QR_CODE") val barcodeFormat: String = "QR_CODE"
)
