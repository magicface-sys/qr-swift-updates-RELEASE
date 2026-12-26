package com.example.data.sku

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Insert
import com.example.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/** The selling platforms offered on a found product. */
object Platforms {
    const val FLIPKART = "FLIPKART"
    const val BIGBASKET = "BIGBASKET"
    const val ZEPTO = "ZEPTO"
    const val BLINKIT = "BLINKIT"
    const val OTHER = "OTHER"

    val all: List<String> = listOf(FLIPKART, BIGBASKET, ZEPTO, BLINKIT, OTHER)

    fun label(platform: String): String = when (platform) {
        FLIPKART -> "Flipkart"
        BIGBASKET -> "BigBasket"
        ZEPTO -> "Zepto"
        BLINKIT -> "Blinkit"
        else -> "Other"
    }

    const val COMPANY_MIN = 2
    const val COMPANY_MAX = 60

    /** Trims, collapses spaces and drops control characters. Null when the name is too short to be a company. */
    fun cleanCompany(raw: String?): String? {
        val t = raw.orEmpty().filter { !it.isISOControl() }.trim().replace(Regex("\\s+"), " ").take(COMPANY_MAX).trim()
        return t.takeIf { it.length >= COMPANY_MIN }
    }
}

/** The platform the person chose for one item, kept on the phone. [company] is only set for OTHER. */
@Entity(tableName = "platform_marks")
data class PlatformMarkEntity(
    @PrimaryKey val itemKey: String,
    val platform: String,
    val company: String?,
    val updatedAt: Long
)

@Dao
interface PlatformMarkDao {
    @Query("SELECT * FROM platform_marks WHERE itemKey = :key LIMIT 1")
    suspend fun find(key: String): PlatformMarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mark: PlatformMarkEntity)

    @Query("SELECT COUNT(*) FROM platform_marks")
    suspend fun count(): Int
}

/** What the admin dashboard receives. No photo, no search text. */
data class PlatformReport(val itemKey: String, val itemName: String, val platform: String, val company: String?)

interface PlatformReportSink {
    suspend fun send(report: PlatformReport)
}

/**
 * Remembers the platform choice on the phone. The choice is sent to the admin only when the person has switched
 * on "contribute" (see [ConsentState]); otherwise it stays here.
 */
class PlatformMarkRepository(
    private val dao: PlatformMarkDao,
    private val sink: PlatformReportSink,
    private val contributeConsent: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend fun get(itemKey: String): PlatformMarkEntity? = dao.find(itemKey)

    /** Returns an error message for the person, or null when saved. "Other" needs the company name. */
    suspend fun choose(itemKey: String, itemName: String, platform: String, company: String?): String? {
        if (platform !in Platforms.all) return "Pick one of the platforms."
        val cleaned = if (platform == Platforms.OTHER) {
            Platforms.cleanCompany(company) ?: return "Please enter the company name (at least 2 letters)."
        } else null
        if (itemKey.isBlank()) return "Nothing to attach the platform to."
        dao.upsert(PlatformMarkEntity(itemKey, platform, cleaned, now()))
        if (contributeConsent()) {
            try {
                sink.send(PlatformReport(itemKey.take(40), itemName.take(120), platform, cleaned))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline or signed out: the choice is kept on the phone.
            }
        }
        return null
    }
}

class FirestorePlatformReportSink(
    private val appContext: Context,
    private val authProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() },
    private val firestoreProvider: () -> FirebaseFirestore = {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
) : PlatformReportSink {
    override suspend fun send(report: PlatformReport) {
        val uid = authProvider().currentUser?.uid ?: return
        val digest = MessageDigest.getInstance("SHA-256").digest(report.itemKey.toByteArray(Charsets.UTF_8))
        val id = uid + "_" + digest.joinToString("") { "%02x".format(it) }.take(24)
        val doc = mutableMapOf<String, Any>(
            "uid" to uid, "itemKey" to report.itemKey, "itemName" to report.itemName.ifBlank { report.itemKey },
            "platform" to report.platform, "updatedAt" to FieldValue.serverTimestamp()
        )
        report.company?.let { doc["company"] = it }
        firestoreProvider().collection(COLLECTION).document(id).set(doc).await()
    }

    companion object {
        const val COLLECTION = "platformReports"
    }
}
