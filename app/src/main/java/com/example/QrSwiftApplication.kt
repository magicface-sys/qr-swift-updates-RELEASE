package com.example

import android.app.Application
import com.example.data.auth.AuthRepository
import com.example.data.auth.FirebaseAuthRepository
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.notifications.NotificationRepository
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.ensureChannels
import com.example.data.updates.UpdateScheduler
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.data.product.ProductFinderRepository
import com.example.data.sheets.GoogleSheetsGateway
import com.example.data.sheets.GoogleSheetsRepository
import com.example.domain.product.GoogleLensLauncher
import com.example.domain.product.MlKitProductAnalyzer
import com.example.domain.qr.QrCodeEngine
import com.example.domain.qr.QrDataTransferManager
import com.example.domain.qr.QrExportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class QrSwiftContainer(
    application: Application,
    authRepositoryOverride: AuthRepository? = null,
    googleSheetsGatewayOverride: GoogleSheetsGateway? = null
) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val historyRepository: HistoryRepository = HistoryRepository(database.historyDao())
    val userPreferencesRepository: UserPreferencesRepository = UserPreferencesRepository(application)
    val notificationRepository: NotificationRepository = NotificationRepository(
        context = application,
        dao = database.notificationDao(),
        preferences = userPreferencesRepository
    )
    val qrCodeEngine: QrCodeEngine = QrCodeEngine()
    val qrExportManager: QrExportManager = QrExportManager(application, qrCodeEngine)
    val qrDataTransferManager: QrDataTransferManager = QrDataTransferManager(application, qrExportManager)
    val mlKitProductAnalyzer: MlKitProductAnalyzer = MlKitProductAnalyzer()
    val productFinderRepository: ProductFinderRepository = ProductFinderRepository()
    val googleSheetsGateway: GoogleSheetsGateway = googleSheetsGatewayOverride ?: GoogleSheetsRepository()
    var authRepository: AuthRepository = authRepositoryOverride ?: FirebaseAuthRepository(application)
        internal set
}

class QrSwiftApplication : Application() {

    lateinit var container: QrSwiftContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = QrSwiftContainer(this)
        ensureChannels(this)
        // Daily release check runs only while the user keeps "New app versions" notifications on.
        appScope.launch {
            container.userPreferencesRepository.notificationSettings
                .map { it.isCategoryEnabled(NotificationCategory.APP_UPDATES) }
                .distinctUntilChanged()
                .collect { enabled -> UpdateScheduler.sync(this@QrSwiftApplication, enabled) }
        }
        // Clean stale temporary share/export/lens cache files off the main thread
        appScope.launch {
            container.qrExportManager.cleanupStaleTempFiles()
            GoogleLensLauncher.cleanupTempFiles(this@QrSwiftApplication)
            container.notificationRepository.seedWelcomeIfNeeded()
        }
    }
}
