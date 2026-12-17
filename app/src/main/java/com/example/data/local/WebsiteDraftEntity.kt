package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local offline-first Room table for Website Studio drafts and synced website caches.
 * Enables seamless Guest Mode, offline editing, autosave recovery, and safe Guest-to-Account migration.
 */
@Entity(tableName = "website_drafts")
data class WebsiteDraftEntity(
    @PrimaryKey val id: String,
    val name: String,
    val slug: String,
    val category: String,
    val deploymentStatus: String,
    val hostingProvider: String,
    val publishedUrl: String,
    val payloadJson: String,
    val isGuestDraft: Boolean,
    val ownerUid: String,
    val cloudSyncedAtMs: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long
)
