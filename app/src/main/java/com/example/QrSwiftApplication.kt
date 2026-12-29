package com.example

import android.app.Application
import com.example.data.auth.AuthRepository
import com.example.data.auth.FirebaseAuthRepository
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.notifications.AndroidNotificationManager
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationEventHandler
import com.example.data.notifications.NotificationRepository
import com.example.data.notifications.SystemNotificationDispatcher
import com.example.data.product.ProductFinderRepository
import com.example.data.product.ProductIntelligenceRepository
import com.example.data.product.RoomProductStore
import com.example.data.insights.FirestoreInsightSink
import com.example.data.insights.InsightProfile
import com.example.data.insights.InsightReporter
import com.example.data.insights.InsightType
import com.example.data.insights.InsightEvent
import com.example.data.sku.ConsentState
import com.example.data.sku.FirestoreSharedLearningGateway
import com.example.data.sku.SharedLearningSync
import com.example.data.sku.IntelligenceEanSource
import com.example.data.sku.RoomSkuStore
import com.example.data.sku.SkuLookupRepository
import com.example.data.sku.SkuSeedLoader
import com.example.data.push.PushTopicManager
import com.example.data.remote.RemoteConfigRepository
import com.example.data.remote.RemoteConfigSource
import com.example.data.sheets.GoogleSheetsGateway
import com.example.data.sheets.GoogleSheetsRepository
import com.example.data.updates.UpdateScheduler
import com.example.data.website.FirestoreWebsiteCloudGateway
import com.example.data.website.HostingOrchestrator
import com.example.data.website.WebsiteCloudSyncGateway
import com.example.data.website.WebsiteCredentialVault
import com.example.data.website.WebsiteHostingGateway
import com.example.data.website.WebsiteRepository
import com.example.domain.product.GoogleLensLauncher
import com.example.domain.product.MlKitProductAnalyzer
import com.example.domain.qr.QrCodeEngine
import com.example.domain.qr.QrDataTransferManager
import com.example.domain.qr.QrExportManager
import com.example.domain.website.FirebaseWebsiteAiEngine
import com.example.domain.website.WebsiteAiGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class QrSwiftContainer(
    application: Application,
    authRepositoryOverride: AuthRepository? = null,
    googleSheetsGatewayOverride: GoogleSheetsGateway? = null,
    websiteAiGatewayOverride: WebsiteAiGateway? = null,
    websiteCloudGatewayOverride: WebsiteCloudSyncGateway? = null,
    websiteHostingGatewayOverride: WebsiteHostingGateway? = null,
    systemNotificationDispatcherOverride: SystemNotificationDispatcher? = null,
    remoteConfigSourceOverride: RemoteConfigSource? = null
) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val historyRepository: HistoryRepository = HistoryRepository(database.historyDao())
    val userPreferencesRepository: UserPreferencesRepository = UserPreferencesRepository(application)
    val backgroundImageStore: com.example.data.appearance.BackgroundImageStore =
        com.example.data.appearance.BackgroundImageStore(application)
    val notificationRepository: NotificationRepository = NotificationRepository(
        notificationDao = database.notificationDao(),
        preferencesRepository = userPreferencesRepository
    )
    val androidNotificationManager: SystemNotificationDispatcher =
        systemNotificationDispatcherOverride ?: AndroidNotificationManager(application)
    val notificationEventHandler: NotificationEventHandler = NotificationEventHandler(
        store = notificationRepository,
        systemDispatcher = androidNotificationManager
    )
    val remoteConfigSource: RemoteConfigSource =
        remoteConfigSourceOverride ?: RemoteConfigRepository(application)
    val pushTopicManager: PushTopicManager = PushTopicManager()
    val qrCodeEngine: QrCodeEngine = QrCodeEngine()
    val qrExportManager: QrExportManager = QrExportManager(application, qrCodeEngine)
    val qrDataTransferManager: QrDataTransferManager = QrDataTransferManager(application, qrExportManager)
    val mlKitProductAnalyzer: MlKitProductAnalyzer = MlKitProductAnalyzer()
    val productIntelligenceRepository: ProductIntelligenceRepository =
        ProductIntelligenceRepository(
            store = RoomProductStore(database.productDao()),
            cacheLifetimeProvider = { userPreferencesRepository.productRefreshMode.first().maxAgeMs }
        )
    init {
        // The person's own container prefixes (Container screen) apply to every detector, on this phone only.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default).launch {
            userPreferencesRepository.containerPrefixes.collect { com.example.domain.container.ContainerIdParser.setCustomPrefixes(it) }
        }
        // The person's own bin layout, if they set one (Smart Detectors screen).
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default).launch {
            userPreferencesRepository.binRules.collect { text ->
                com.example.domain.sku.BinLocations.setRules(text?.let(com.example.domain.sku.BinLocations::decodeRules) ?: emptyList())
            }
        }
        // What the Scan screen reads (default: barcodes only), applied app-wide.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default).launch {
            userPreferencesRepository.scanMode.collect { qrCodeEngine.scanMode = it }
        }
    }

    /** Smart Persistent Product Memory: saved search results, kept until the person deletes them. */
    val productMemoryRepository: com.example.data.product.ProductMemoryRepository =
        com.example.data.product.ProductMemoryRepository(
            dao = database.cachedProductDao(),
            productDao = database.productDao(),
            refreshMode = { userPreferencesRepository.productRefreshMode.first() },
            images = com.example.data.product.ProductImageCache(java.io.File(application.filesDir, "product_images"))
        )
    val productFinderRepository: ProductFinderRepository =
        ProductFinderRepository(intelligence = productIntelligenceRepository, memory = productMemoryRepository)
    private val skuStore = RoomSkuStore(database.skuDao())
    val skuSeedLoader: SkuSeedLoader = SkuSeedLoader(application, skuStore)
    val bigBasketCatalogLoader: com.example.data.sku.BigBasketCatalogLoader = com.example.data.sku.BigBasketCatalogLoader(
        application, skuStore,
        isLoaded = { userPreferencesRepository.bigBasketCatalogLoaded() },
        markLoaded = { userPreferencesRepository.markBigBasketCatalogLoaded() }
    )
    /** The two opt-in switches (usage insights, contribute learned links). Both off until the person turns them on. */
    val consentState: ConsentState = ConsentState()
    val skuLookupRepository: SkuLookupRepository = SkuLookupRepository(
        store = skuStore,
        eans = IntelligenceEanSource(productIntelligenceRepository, database.productDao()),
        contributeConsent = { consentState.contribute }
    )
    private val containerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val insightSink: FirestoreInsightSink = FirestoreInsightSink(application)
    val insightReporter: InsightReporter = InsightReporter(
        sink = insightSink, consent = consentState, scope = containerScope,
        profileProvider = { InsightProfile.current(application) }
    )
    val platformMarks: com.example.data.sku.PlatformMarkRepository = com.example.data.sku.PlatformMarkRepository(
        dao = database.platformMarkDao(),
        sink = com.example.data.sku.FirestorePlatformReportSink(application),
        contributeConsent = { consentState.contribute }
    )
    val sharedLearningSync: SharedLearningSync = SharedLearningSync(
        store = skuStore,
        gateway = FirestoreSharedLearningGateway(application),
        readLastPull = { userPreferencesRepository.learningLastPullMs() },
        writeLastPull = { userPreferencesRepository.setLearningLastPullMs(it) }
    )
    val assistantBridge: com.example.domain.assistant.AssistantBridge = com.example.domain.assistant.AssistantBridge()
    val assistantPreferences: com.example.data.assistant.AssistantPreferences =
        com.example.data.assistant.AssistantPreferences(application)
    val localLlm: com.example.domain.assistant.LocalLlm = com.example.domain.assistant.LocalLlm(application)
    val assistantEngine: com.example.domain.assistant.AssistantEngine = com.example.domain.assistant.AssistantEngine(
        analyzer = mlKitProductAnalyzer,
        labeler = com.example.domain.assistant.PhotoLabeler(),
        llm = localLlm,
        onlineLookup = com.example.data.product.OpenFactsProductLookup(productIntelligenceRepository)
    )
    val googleSheetsGateway: GoogleSheetsGateway = googleSheetsGatewayOverride ?: GoogleSheetsRepository()
    val websiteCredentialVault: WebsiteCredentialVault = WebsiteCredentialVault(application)
    val websiteAiGateway: WebsiteAiGateway = websiteAiGatewayOverride ?: FirebaseWebsiteAiEngine()
    val websiteHostingGateway: WebsiteHostingGateway = websiteHostingGatewayOverride ?: HostingOrchestrator()
    val websiteRepository: WebsiteRepository = WebsiteRepository(
        draftDao = database.websiteDraftDao(),
        cloudGateway = websiteCloudGatewayOverride ?: FirestoreWebsiteCloudGateway(application)
    )
    var authRepository: AuthRepository = authRepositoryOverride ?: FirebaseAuthRepository(application)
        internal set
}

class QrSwiftApplication : Application() {

    lateinit var container: QrSwiftContainer
        private set

    /** A failure in one background job must never take the whole app down. */
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.w("QrSwiftApp", "Background task failed", e) }
    )

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        container = QrSwiftContainer(this)
        appScope.launch { container.remoteConfigSource.start() }
        // Built-in SKU catalogue for the Smart Detectors hub (adds only missing rows; user edits are kept).
        appScope.launch {
            container.skuSeedLoader.ensureSeeded()
            container.bigBasketCatalogLoader.ensureLoaded()
        }
        // Keep the opt-in switches readable from anywhere without blocking.
        appScope.launch {
            container.userPreferencesRepository.insightsSharingEnabled.collect { container.consentState.insights = it }
        }
        appScope.launch {
            container.userPreferencesRepository.learningContributeEnabled.collect { container.consentState.contribute = it }
        }
        // Once the switches are known: refresh the shared product links and (only if opted in) the admin profile.
        appScope.launch {
            container.consentState.insights = container.userPreferencesRepository.insightsSharingEnabled.first()
            container.consentState.contribute = container.userPreferencesRepository.learningContributeEnabled.first()
            container.insightReporter.touchProfile()
            container.insightReporter.log(InsightEvent(InsightType.APP_OPEN))
            runCatching { container.sharedLearningSync.sync(container.consentState.contribute) }
        }
        // Daily release check runs only while the user keeps Tips & Updates notifications enabled.
        appScope.launch {
            container.userPreferencesRepository.notificationPreferences
                .map { it.isCategoryEnabled(NotificationCategory.TIPS_UPDATES) }
                .distinctUntilChanged()
                .collect { enabled -> UpdateScheduler.sync(this@QrSwiftApplication, enabled) }
        }
        // Keep the FCM topic subscription in sync with the Tips & Updates preferences
        appScope.launch {
            container.userPreferencesRepository.notificationPreferences
                .map { PushTopicManager.shouldSubscribe(it) }
                .distinctUntilChanged()
                .collect { wantsTopic -> container.pushTopicManager.sync(wantsTopic) }
        }
        // Clean stale temporary share/export/lens cache files and initialize notification channels off main thread
        appScope.launch {
            container.qrExportManager.cleanupStaleTempFiles()
            container.qrDataTransferManager.cleanupStaleTempFiles()
            GoogleLensLauncher.cleanupTempFiles(this@QrSwiftApplication)
            container.androidNotificationManager.ensureChannelsCreated()
            val lastSeenVersion = container.notificationRepository.getLastSeenVersionCode()
            if (lastSeenVersion != null && lastSeenVersion < BuildConfig.VERSION_CODE) {
                container.notificationEventHandler.onAppVersionUpdated(
                    versionName = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE
                )
            }
            if (lastSeenVersion == null || lastSeenVersion < BuildConfig.VERSION_CODE) {
                container.notificationRepository.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
            }
        }
    }
}
