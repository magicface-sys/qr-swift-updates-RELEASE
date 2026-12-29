package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.notifications.NotificationDao
import com.example.data.notifications.NotificationEntity
import com.example.data.product.ProductDao
import com.example.data.product.ProductEntity
import com.example.data.product.ProductScanHistoryEntity
import com.example.data.product.ProductSourceEntity
import com.example.data.sku.BinAssignmentEntity
import com.example.data.sku.LearnedQueryEntity
import com.example.data.sku.SkuDao
import com.example.data.sku.SkuItemEntity

@Database(
    entities = [
        HistoryEntity::class,
        WebsiteDraftEntity::class,
        NotificationEntity::class,
        ProductEntity::class,
        ProductSourceEntity::class,
        ProductScanHistoryEntity::class,
        SkuItemEntity::class,
        BinAssignmentEntity::class,
        LearnedQueryEntity::class,
        com.example.data.sku.PlatformMarkEntity::class,
        com.example.data.product.CachedProductEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun websiteDraftDao(): WebsiteDraftDao
    abstract fun notificationDao(): NotificationDao
    abstract fun productDao(): ProductDao
    abstract fun skuDao(): SkuDao
    abstract fun platformMarkDao(): com.example.data.sku.PlatformMarkDao
    abstract fun cachedProductDao(): com.example.data.product.CachedProductDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE qr_history ADD COLUMN title TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE qr_history ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE qr_history ADD COLUMN barcodeFormat TEXT NOT NULL DEFAULT 'QR_CODE'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `website_drafts` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `slug` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `deploymentStatus` TEXT NOT NULL,
                        `hostingProvider` TEXT NOT NULL,
                        `publishedUrl` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `isGuestDraft` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `cloudSyncedAtMs` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notifications` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dedupeKey` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `isRead` INTEGER NOT NULL,
                        `navigationTarget` TEXT NOT NULL,
                        `isSensitive` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_timestampMs` ON `notifications` (`timestampMs`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_dedupeKey` ON `notifications` (`dedupeKey`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `products` (
                        `barcode` TEXT NOT NULL,
                        `barcodeFormat` TEXT NOT NULL,
                        `productName` TEXT NOT NULL,
                        `brand` TEXT,
                        `manufacturer` TEXT,
                        `imageUrl` TEXT,
                        `category` TEXT,
                        `quantity` TEXT,
                        `countryOfOrigin` TEXT,
                        `mrp` TEXT,
                        `source` TEXT NOT NULL,
                        `sourceUrl` TEXT,
                        `license` TEXT,
                        `lastFetchedAt` INTEGER NOT NULL,
                        `lastUpdatedAt` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `verification` TEXT NOT NULL,
                        `userEdited` INTEGER NOT NULL,
                        PRIMARY KEY(`barcode`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `product_sources` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `barcode` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `productName` TEXT NOT NULL,
                        `brand` TEXT,
                        `imageUrl` TEXT,
                        `category` TEXT,
                        `quantity` TEXT,
                        `countryOfOrigin` TEXT,
                        `sourceUrl` TEXT,
                        `license` TEXT,
                        `fetchedAt` INTEGER NOT NULL,
                        `remoteUpdatedAt` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_product_sources_barcode_source` " +
                        "ON `product_sources` (`barcode`, `source`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `product_scan_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `barcode` TEXT NOT NULL,
                        `barcodeFormat` TEXT NOT NULL,
                        `scannedAt` INTEGER NOT NULL,
                        `found` INTEGER NOT NULL,
                        `source` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_product_scan_history_scannedAt` ON `product_scan_history` (`scannedAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_product_scan_history_barcode` ON `product_scan_history` (`barcode`)"
                )
            }
        }

        /** Smart Persistent Product Memory: a new table only, nothing existing is touched. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `product_memory` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`productId` TEXT NOT NULL, `dedupeKey` TEXT NOT NULL, `productName` TEXT NOT NULL, " +
                        "`normalizedName` TEXT NOT NULL, `sku` TEXT, `ean` TEXT, `brand` TEXT, `model` TEXT, " +
                        "`category` TEXT, `imageUrl` TEXT, `localImagePath` TEXT, `price` TEXT, `currency` TEXT, " +
                        "`description` TEXT, `source` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL, " +
                        "`firstSearchedAt` INTEGER NOT NULL, `lastUpdatedAt` INTEGER NOT NULL, `lastAccessedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_product_memory_dedupeKey` ON `product_memory` (`dedupeKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_memory_ean` ON `product_memory` (`ean`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_memory_sku` ON `product_memory` (`sku`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_memory_normalizedName` ON `product_memory` (`normalizedName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_memory_lastAccessedAt` ON `product_memory` (`lastAccessedAt`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sku_items` ADD COLUMN `company` TEXT")
                db.execSQL("ALTER TABLE `sku_items` ADD COLUMN `zone` TEXT")
                db.execSQL("ALTER TABLE `sku_items` ADD COLUMN `catalogCategory` TEXT")
                db.execSQL("ALTER TABLE `sku_items` ADD COLUMN `packType` TEXT")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `platform_marks` (`itemKey` TEXT NOT NULL, `platform` TEXT NOT NULL, " +
                        "`company` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`itemKey`))"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sku_items` (
                        `sku` TEXT NOT NULL,
                        `productName` TEXT NOT NULL,
                        `normalizedName` TEXT NOT NULL,
                        `brand` TEXT,
                        `category` TEXT NOT NULL,
                        `stackingGroup` TEXT,
                        `packSize` TEXT,
                        `packValue` REAL,
                        `packUnit` TEXT,
                        `organic` INTEGER NOT NULL,
                        `relatedEans` TEXT NOT NULL,
                        `mrp` TEXT,
                        `source` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `sourceUrl` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`sku`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sku_items_normalizedName` ON `sku_items` (`normalizedName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sku_items_stackingGroup` ON `sku_items` (`stackingGroup`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bin_assignments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `binCode` TEXT NOT NULL,
                        `itemKind` TEXT NOT NULL,
                        `itemKey` TEXT NOT NULL,
                        `label` TEXT,
                        `assignedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_bin_assignments_binCode_itemKind_itemKey` " +
                        "ON `bin_assignments` (`binCode`, `itemKind`, `itemKey`)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bin_assignments_itemKey` ON `bin_assignments` (`itemKey`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `learned_queries` (
                        `queryKey` TEXT NOT NULL,
                        `itemKey` TEXT NOT NULL,
                        `itemKind` TEXT NOT NULL,
                        `itemName` TEXT NOT NULL,
                        `packSize` TEXT,
                        `brand` TEXT,
                        `ean` TEXT,
                        `origin` TEXT NOT NULL,
                        `shareState` TEXT NOT NULL,
                        `hits` INTEGER NOT NULL,
                        `lastUsedAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`queryKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learned_queries_shareState` ON `learned_queries` (`shareState`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learned_queries_updatedAt` ON `learned_queries` (`updatedAt`)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "qr_swift_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
