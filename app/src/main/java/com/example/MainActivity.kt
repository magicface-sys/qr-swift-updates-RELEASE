package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.auth.PendingFeatureIntent
import com.example.data.firebase.configureAppCheck
import com.example.data.notifications.AndroidNotificationManager
import com.example.data.notifications.NotificationTarget
import com.example.data.remote.GateState
import com.example.data.remote.RemoteConfigPolicy
import com.example.data.remote.RemoteFeature
import com.example.ui.auth.AuthGateScreen
import com.example.ui.auth.AuthUiState
import com.example.ui.auth.AuthViewModel
import com.example.ui.auth.UserProfileScreen
import com.example.ui.bulk.BulkScreen
import com.example.ui.bulk.BulkViewModel
import com.example.domain.container.ContainerQrRenderer
import com.example.ui.assistant.AssistantLayer
import com.example.ui.assistant.AssistantViewModel
import com.example.ui.container.ContainerScreen
import com.example.ui.container.ContainerViewModel
import com.example.ui.detectors.SharedToDetectors
import com.example.ui.detectors.SmartDetectorsScreen
import com.example.ui.detectors.SmartDetectorsViewModel
import com.example.ui.components.Premium3DBottomBar
import com.example.ui.generator.GeneratorMode
import com.example.ui.generator.GeneratorScreen
import com.example.ui.generator.GeneratorViewModel
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.navigation.QrSwiftDestination
import com.example.ui.notifications.NotificationCenterSheet
import com.example.ui.notifications.NotificationSettingsScreen
import com.example.ui.notifications.NotificationViewModel
import com.example.ui.product.ProductFinderScreen
import com.example.ui.product.ProductFinderViewModel
import com.example.ui.remote.RemoteGateScreen
import com.example.ui.scanner.ScannerScreen
import com.example.ui.scanner.ScannerViewModel
import com.example.ui.settings.SettingsSheet
import com.example.ui.settings.SettingsTab
import com.example.ui.theme.AppWallpaper
import com.example.ui.theme.QrSwiftTheme
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.ThemeCustomization
import com.example.ui.theme.ThemeCustomizationScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.transfer.ImportExportScreen
import com.example.ui.transfer.ImportExportViewModel
import com.example.ui.transfer.TransferTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private enum class ActiveOverlayScreen {
    NONE,
    GENERATE_CONTAINER,
    SMART_DETECTORS,
    PRODUCT_FINDER,
    IMPORT_EXPORT,
    CUSTOMIZE_THEMES,
    NOTIFICATION_SETTINGS
}

data class NotificationLaunchRequest(
    val target: NotificationTarget,
    val notificationId: Long,
    val nonce: Long = System.nanoTime()
)

/** Master switch for the floating BigBee AI assistant. Off: the assistant is not shown or created. */
private const val AI_FEATURES_ENABLED = false

class MainActivity : ComponentActivity() {

    private val notificationLaunchFlow = MutableStateFlow<NotificationLaunchRequest?>(null)
    private val sharedInputFlow = MutableStateFlow<SharedToDetectors?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        parseNotificationIntent(intent)
        parseShareIntent(intent)

        enableEdgeToEdge()

        val container = (application as QrSwiftApplication).container

        val lastCrash = if (android.os.Build.FINGERPRINT == "robolectric") null else CrashReporter.consume(this)
        setContent {
            var crashText by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(lastCrash) }
            crashText?.let { text ->
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { crashText = null },
                    title = { androidx.compose.material3.Text("App pichli baar crash hua tha") },
                    text = {
                        androidx.compose.material3.Text(
                            text.take(1200),
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                        )
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(text))
                            crashText = null
                        }) { androidx.compose.material3.Text("Copy karke band karein") }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = { crashText = null }) {
                            androidx.compose.material3.Text("Band karein")
                        }
                    }
                )
            }
            val themeCustomization by container.userPreferencesRepository.themeCustomization
                .collectAsStateWithLifecycle(initialValue = ThemeCustomization())
            val skipBulkDuplicates by container.userPreferencesRepository.skipBulkDuplicates
                .collectAsStateWithLifecycle(initialValue = true)
            val pendingNotificationLaunch by notificationLaunchFlow.collectAsStateWithLifecycle()
            val pendingShare by sharedInputFlow.collectAsStateWithLifecycle()
            val remoteConfig by container.remoteConfigSource.config.collectAsStateWithLifecycle()
            val gateState = RemoteConfigPolicy.evaluate(remoteConfig, BuildConfig.VERSION_CODE)

            val isDark = when (themeCustomization.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            QrSwiftTheme(
                themeMode = themeCustomization.themeMode,
                accentScheme = themeCustomization.accentScheme,
                interfaceStyle = themeCustomization.interfaceStyle,
                fontStyle = themeCustomization.fontStyle,
                textScalePercent = themeCustomization.textScalePercent,
                hasBackgroundImage = themeCustomization.hasBackgroundImage
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AppWallpaper(
                        store = container.backgroundImageStore,
                        customization = themeCustomization,
                        isDark = isDark
                    )
                    if (gateState is GateState.Open) {
                        QrSwiftApp(
                            container = container,
                            themeCustomization = themeCustomization,
                            skipBulkDuplicates = skipBulkDuplicates,
                            pendingNotificationLaunch = pendingNotificationLaunch,
                            onConsumeNotificationLaunch = { notificationLaunchFlow.value = null },
                            pendingShare = pendingShare,
                            onConsumeShare = { sharedInputFlow.value = null }
                        )
                        // Floating BigBee AI drop. Switched off: set AI_FEATURES_ENABLED to true to bring it back.
                        // (Also skipped under Robolectric so UI tests keep their layout.)
                        if (AI_FEATURES_ENABLED && android.os.Build.FINGERPRINT != "robolectric") {
                            val assistantViewModel: AssistantViewModel = viewModel(
                                factory = AssistantViewModel.Factory(
                                    application = application,
                                    engine = container.assistantEngine,
                                    llm = container.localLlm,
                                    analyzer = container.mlKitProductAnalyzer,
                                    renderer = ContainerQrRenderer(container.qrCodeEngine)
                                )
                            )
                            AssistantLayer(
                                viewModel = assistantViewModel,
                                preferences = container.assistantPreferences,
                                bridge = container.assistantBridge,
                                onShowMessage = { msg ->
                                    android.widget.Toast.makeText(this@MainActivity, msg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    } else {
                        // Maintenance / forced update: nothing else is composed, so no screen or
                        // back-stack entry exists to navigate past the gate.
                        RemoteGateScreen(state = gateState)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseNotificationIntent(intent)
        parseShareIntent(intent)
    }

    /** Text, links or pictures shared from another app open the Smart Detectors hub. Nothing is fetched here. */
    private fun parseShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        // A share that was already handled (for example after a screen rotation) is not handled twice.
        if (intent.getBooleanExtra(EXTRA_SHARE_HANDLED, false)) return
        val type = intent.type.orEmpty()
        val text = if (type.startsWith("text/")) intent.getStringExtra(Intent.EXTRA_TEXT)?.take(2000) else null
        @Suppress("DEPRECATION")
        val image = if (type.startsWith("image/")) intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM) else null
        if (text.isNullOrBlank() && image == null) return
        intent.putExtra(EXTRA_SHARE_HANDLED, true)
        sharedInputFlow.value = SharedToDetectors(text = text?.takeIf { it.isNotBlank() }, image = image)
    }

    private companion object {
        const val EXTRA_SHARE_HANDLED = "com.example.EXTRA_SHARE_HANDLED"
    }

    private fun parseNotificationIntent(intent: Intent?) {
        val targetName = intent?.getStringExtra(AndroidNotificationManager.EXTRA_NOTIFICATION_TARGET)
            ?: return
        val target = NotificationTarget.fromNameOrNull(targetName) ?: return
        val notificationId = intent.getLongExtra(AndroidNotificationManager.EXTRA_NOTIFICATION_ID, -1L)
        notificationLaunchFlow.value = NotificationLaunchRequest(
            target = target,
            notificationId = notificationId
        )
    }
}

@Composable
fun QrSwiftApp(
    container: QrSwiftContainer,
    themeCustomization: ThemeCustomization,
    skipBulkDuplicates: Boolean,
    pendingNotificationLaunch: NotificationLaunchRequest? = null,
    onConsumeNotificationLaunch: () -> Unit = {},
    pendingShare: SharedToDetectors? = null,
    onConsumeShare: () -> Unit = {}
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current

    var currentDestination by rememberSaveable { mutableStateOf(QrSwiftDestination.HOME) }
    var activeOverlay by rememberSaveable { mutableStateOf(ActiveOverlayScreen.NONE) }
    var importExportInitialTab by rememberSaveable { mutableStateOf(TransferTab.IMPORT) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var settingsInitialTab by rememberSaveable { mutableStateOf(SettingsTab.APPEARANCE) }
    var showNotificationsSheet by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Remote feature flags (fail-open: a feature is enabled unless the admin disabled it)
    val remoteConfigState = container.remoteConfigSource.config.collectAsStateWithLifecycle()
    val isFeatureEnabled: (RemoteFeature) -> Boolean = remember(remoteConfigState) {
        { feature: RemoteFeature -> RemoteConfigPolicy.isFeatureEnabled(remoteConfigState.value, feature) }
    }

    val notificationViewModel: NotificationViewModel = viewModel(
        factory = NotificationViewModel.Factory(
            store = container.notificationRepository,
            systemDispatcher = container.androidNotificationManager
        )
    )
    val notificationState by notificationViewModel.uiState.collectAsStateWithLifecycle()

    val authViewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.Factory(
            authRepository = container.authRepository,
            preferencesRepository = container.userPreferencesRepository,
            notificationEventHandler = container.notificationEventHandler
        )
    )
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

    val generatorViewModel: GeneratorViewModel = viewModel(
        factory = GeneratorViewModel.Factory(
            qrEngine = container.qrCodeEngine,
            exportManager = container.qrExportManager,
            historyRepository = container.historyRepository,
            notificationEventHandler = container.notificationEventHandler
        )
    )
    val scannerViewModel: ScannerViewModel = viewModel(
        factory = ScannerViewModel.Factory(
            qrEngine = container.qrCodeEngine,
            historyRepository = container.historyRepository,
            notificationEventHandler = container.notificationEventHandler
        )
    )
    val bulkViewModel: BulkViewModel = viewModel(
        factory = BulkViewModel.Factory(
            qrEngine = container.qrCodeEngine,
            exportManager = container.qrExportManager,
            preferencesRepository = container.userPreferencesRepository,
            notificationEventHandler = container.notificationEventHandler
        )
    )
    val containerViewModel: ContainerViewModel = viewModel(
        factory = ContainerViewModel.Factory(
            application = context.applicationContext as android.app.Application,
            qrEngine = container.qrCodeEngine
        )
    )
    val smartDetectorsViewModel: SmartDetectorsViewModel = viewModel(
        factory = SmartDetectorsViewModel.Factory(
            repository = container.skuLookupRepository,
            analyzer = container.mlKitProductAnalyzer,
            preferences = container.userPreferencesRepository,
            reporter = container.insightReporter,
            consent = container.consentState,
            sync = container.sharedLearningSync,
            isSignedIn = {
                runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
            },
            platforms = container.platformMarks
        )
    )
    val historyViewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModel.Factory(
            historyRepository = container.historyRepository
        )
    )
    val productFinderViewModel: ProductFinderViewModel = viewModel(
        factory = ProductFinderViewModel.Factory(
            repository = container.productFinderRepository,
            mlKitAnalyzer = container.mlKitProductAnalyzer,
            preferencesRepository = container.userPreferencesRepository,
            notificationEventHandler = container.notificationEventHandler
        )
    )
    val importExportViewModel: ImportExportViewModel = viewModel(
        factory = ImportExportViewModel.Factory(
            historyRepository = container.historyRepository,
            transferManager = container.qrDataTransferManager,
            userPreferencesRepository = container.userPreferencesRepository,
            googleSheetsGateway = container.googleSheetsGateway,
            notificationEventHandler = container.notificationEventHandler
        )
    )
    // Non-blocking silent session restore for returning Google users (never forces login)
    LaunchedEffect(Unit) {
        authViewModel.attemptSilentSignInOnce(context)
    }

    // Automatically open the exact feature the user tried to access once sign-in succeeds
    LaunchedEffect(authState.grantedIntent) {
        val intent = authState.grantedIntent ?: return@LaunchedEffect
        val blockedByAdmin = when (intent) {
            PendingFeatureIntent.OpenBulkQr -> !isFeatureEnabled(RemoteFeature.BULK_STUDIO)
            is PendingFeatureIntent.OpenProductFinder -> !isFeatureEnabled(RemoteFeature.PRODUCT_FINDER)
            else -> false
        }
        if (blockedByAdmin) {
            authViewModel.consumeGrantedIntent()
            return@LaunchedEffect
        }
        when (intent) {
            PendingFeatureIntent.OpenBulkQr -> {
                activeOverlay = ActiveOverlayScreen.NONE
                currentDestination = QrSwiftDestination.BULK
            }
            PendingFeatureIntent.OpenImportExport -> {
                activeOverlay = ActiveOverlayScreen.IMPORT_EXPORT
            }
            PendingFeatureIntent.OpenCustomizeThemes -> {
                activeOverlay = ActiveOverlayScreen.CUSTOMIZE_THEMES
            }
            is PendingFeatureIntent.OpenProductFinder -> {
                activeOverlay = ActiveOverlayScreen.PRODUCT_FINDER
                if (intent.launchCameraImmediately) {
                    productFinderViewModel.openCameraCapture()
                } else {
                    productFinderViewModel.closeCameraCapture()
                }
            }
        }
        authViewModel.consumeGrantedIntent()
    }

    // Immediately evict any active restricted screen if session ends (Generate Container & Notification Settings stay available in Guest Mode)
    LaunchedEffect(authState.isSignedIn) {
        if (!authState.isSignedIn) {
            if (activeOverlay != ActiveOverlayScreen.NONE &&
                activeOverlay != ActiveOverlayScreen.GENERATE_CONTAINER &&
                activeOverlay != ActiveOverlayScreen.SMART_DETECTORS &&
                activeOverlay != ActiveOverlayScreen.NOTIFICATION_SETTINGS
            ) {
                activeOverlay = ActiveOverlayScreen.NONE
            }
            if (currentDestination == QrSwiftDestination.BULK) {
                currentDestination = QrSwiftDestination.HOME
            }
        }
    }

    val showMessage: (String) -> Unit = remember(snackbarHostState, coroutineScope) {
        { message ->
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    // Strict navigation-level access control handlers for all 4 login-required features
    val requestOpenBulk: () -> Unit = remember(authViewModel, isFeatureEnabled, showMessage) {
        {
            if (!isFeatureEnabled(RemoteFeature.BULK_STUDIO)) {
                showMessage("This feature is temporarily unavailable.")
            } else if (authViewModel.requestFeatureAccess(PendingFeatureIntent.OpenBulkQr)) {
                authViewModel.closeProfileScreen()
                activeOverlay = ActiveOverlayScreen.NONE
                currentDestination = QrSwiftDestination.BULK
            }
        }
    }

    val requestOpenProductFinder: (Boolean) -> Unit = remember(
        authViewModel,
        productFinderViewModel,
        isFeatureEnabled,
        showMessage
    ) {
        { launchCameraImmediately ->
            if (!isFeatureEnabled(RemoteFeature.PRODUCT_FINDER)) {
                showMessage("This feature is temporarily unavailable.")
            } else if (authViewModel.requestFeatureAccess(
                    PendingFeatureIntent.OpenProductFinder(launchCameraImmediately)
                )
            ) {
                authViewModel.closeProfileScreen()
                activeOverlay = ActiveOverlayScreen.PRODUCT_FINDER
                if (launchCameraImmediately) {
                    productFinderViewModel.openCameraCapture()
                } else {
                    productFinderViewModel.closeCameraCapture()
                }
            }
        }
    }

    val requestOpenImportExport: () -> Unit = remember(authViewModel) {
        {
            importExportInitialTab = TransferTab.IMPORT
            if (authViewModel.requestFeatureAccess(PendingFeatureIntent.OpenImportExport)) {
                authViewModel.closeProfileScreen()
                activeOverlay = ActiveOverlayScreen.IMPORT_EXPORT
            }
        }
    }

    val requestOpenGoogleSheets: () -> Unit = remember(authViewModel, isFeatureEnabled, showMessage) {
        {
            importExportInitialTab = TransferTab.GOOGLE_SHEETS
            if (!isFeatureEnabled(RemoteFeature.GOOGLE_SHEETS)) {
                showMessage("This feature is temporarily unavailable.")
            } else if (authViewModel.requestFeatureAccess(PendingFeatureIntent.OpenImportExport)) {
                authViewModel.closeProfileScreen()
                activeOverlay = ActiveOverlayScreen.IMPORT_EXPORT
            }
        }
    }

    val requestOpenCustomizeThemes: () -> Unit = remember(authViewModel) {
        {
            if (authViewModel.requestFeatureAccess(PendingFeatureIntent.OpenCustomizeThemes)) {
                authViewModel.closeProfileScreen()
                activeOverlay = ActiveOverlayScreen.CUSTOMIZE_THEMES
            }
        }
    }

    val navigateToDestination: (QrSwiftDestination) -> Unit = remember(requestOpenBulk, authViewModel) {
        { dest ->
            if (dest == QrSwiftDestination.BULK) {
                requestOpenBulk()
            } else {
                authViewModel.dismissAuthGate()
                authViewModel.closeProfileScreen()
                activeOverlay = ActiveOverlayScreen.NONE
                currentDestination = dest
            }
        }
    }

    val openGeneratorWithMode: (GeneratorMode) -> Unit = remember(generatorViewModel, authViewModel) {
        { mode ->
            authViewModel.dismissAuthGate()
            authViewModel.closeProfileScreen()
            activeOverlay = ActiveOverlayScreen.NONE
            generatorViewModel.setMode(mode)
            currentDestination = QrSwiftDestination.GENERATE
        }
    }

    val openGenerateContainer: () -> Unit = remember(authViewModel, isFeatureEnabled, showMessage) {
        {
            if (!isFeatureEnabled(RemoteFeature.CONTAINER_GENERATOR)) {
                showMessage("This feature is temporarily unavailable.")
            } else {
                authViewModel.dismissAuthGate()
                authViewModel.closeProfileScreen()
                activeOverlay = ActiveOverlayScreen.GENERATE_CONTAINER
            }
        }
    }

    val openSmartDetectors: () -> Unit = remember(authViewModel) {
        {
            authViewModel.dismissAuthGate()
            authViewModel.closeProfileScreen()
            activeOverlay = ActiveOverlayScreen.SMART_DETECTORS
        }
    }

    // Container IDs found by a detector open in the Container Generator, ready to turn into QR codes.
    val openContainerWithIds: (List<String>) -> Unit = remember(authViewModel, containerViewModel) {
        { ids ->
            authViewModel.dismissAuthGate()
            authViewModel.closeProfileScreen()
            containerViewModel.onTextChanged(ids.joinToString("\n"))
            activeOverlay = ActiveOverlayScreen.GENERATE_CONTAINER
        }
    }

    // Something shared into the app from another app opens the hub.
    LaunchedEffect(pendingShare?.nonce) {
        if (pendingShare != null) {
            authViewModel.dismissAuthGate()
            authViewModel.closeProfileScreen()
            activeOverlay = ActiveOverlayScreen.SMART_DETECTORS
        }
    }

    val loadInGenerator: (String) -> Unit = remember(generatorViewModel, authViewModel) {
        { content ->
            authViewModel.dismissAuthGate()
            authViewModel.closeProfileScreen()
            activeOverlay = ActiveOverlayScreen.NONE
            generatorViewModel.loadExternalContent(content)
            currentDestination = QrSwiftDestination.GENERATE
        }
    }

    val loadBulkUrls: (List<String>) -> Unit = remember(bulkViewModel, requestOpenBulk) {
        { urls ->
            bulkViewModel.onRawInputChanged(urls.joinToString("\n"))
            requestOpenBulk()
        }
    }

    // Let the floating assistant open the generator / bulk screen with its results.
    SideEffect {
        container.assistantBridge.openGenerator = loadInGenerator
        container.assistantBridge.openBulk = loadBulkUrls
    }

    val openSettings: () -> Unit = remember {
        {
            settingsInitialTab = SettingsTab.APPEARANCE
            showSettingsSheet = true
        }
    }

    val openAbout: () -> Unit = remember {
        {
            settingsInitialTab = SettingsTab.ABOUT
            showSettingsSheet = true
        }
    }

    val openNotificationSettings: () -> Unit = remember(authViewModel, snackbarHostState) {
        {
            snackbarHostState.currentSnackbarData?.dismiss()
            authViewModel.dismissAuthGate()
            authViewModel.closeProfileScreen()
            activeOverlay = ActiveOverlayScreen.NOTIFICATION_SETTINGS
        }
    }

    val navigateNotificationTarget: (NotificationTarget) -> Unit = remember(
        navigateToDestination,
        openGeneratorWithMode,
        requestOpenBulk,
        requestOpenImportExport,
        requestOpenGoogleSheets,
        requestOpenProductFinder,
        openNotificationSettings,
        authViewModel
    ) {
        { target ->
            when (target) {
                NotificationTarget.HOME -> navigateToDestination(QrSwiftDestination.HOME)
                NotificationTarget.SCANNER -> navigateToDestination(QrSwiftDestination.SCAN)
                NotificationTarget.GENERATOR -> openGeneratorWithMode(GeneratorMode.TEXT)
                NotificationTarget.BULK_QR -> requestOpenBulk()
                NotificationTarget.HISTORY -> navigateToDestination(QrSwiftDestination.HISTORY)
                NotificationTarget.IMPORT_EXPORT -> requestOpenImportExport()
                NotificationTarget.GOOGLE_SHEETS -> requestOpenGoogleSheets()
                NotificationTarget.PRODUCT_FINDER -> requestOpenProductFinder(false)
                NotificationTarget.PROFILE -> authViewModel.openProfileOrSignIn()
                // Website Studio was discontinued; old backup notifications open Import/Export instead.
                NotificationTarget.WEBSITE_STUDIO -> requestOpenImportExport()
                NotificationTarget.NOTIFICATION_CENTER -> showNotificationsSheet = true
                NotificationTarget.NOTIFICATION_SETTINGS -> openNotificationSettings()
                NotificationTarget.NONE -> Unit
            }
        }
    }

    LaunchedEffect(pendingNotificationLaunch?.nonce) {
        val launch = pendingNotificationLaunch ?: return@LaunchedEffect
        if (launch.notificationId > 0L) {
            notificationViewModel.markAsRead(launch.notificationId)
        }
        navigateNotificationTarget(launch.target)
        onConsumeNotificationLaunch()
    }

    LaunchedEffect(notificationState.statusMessage) {
        val msg = notificationState.statusMessage ?: return@LaunchedEffect
        showMessage(msg)
        notificationViewModel.clearMessages()
    }

    // If the admin disables a feature while it is open, close it (also covers any other entry path)
    val bulkEnabled = isFeatureEnabled(RemoteFeature.BULK_STUDIO)
    val productFinderEnabled = isFeatureEnabled(RemoteFeature.PRODUCT_FINDER)
    val containerEnabled = isFeatureEnabled(RemoteFeature.CONTAINER_GENERATOR)
    LaunchedEffect(bulkEnabled, productFinderEnabled, containerEnabled) {
        if (!bulkEnabled && currentDestination == QrSwiftDestination.BULK) {
            currentDestination = QrSwiftDestination.HOME
        }
        if ((!productFinderEnabled && activeOverlay == ActiveOverlayScreen.PRODUCT_FINDER) ||
            (!containerEnabled && activeOverlay == ActiveOverlayScreen.GENERATE_CONTAINER)
        ) {
            activeOverlay = ActiveOverlayScreen.NONE
        }
    }

    val lockedNavDestinations = remember(authState.isSignedIn) {
        if (authState.isSignedIn) emptySet() else setOf(QrSwiftDestination.BULK)
    }

    // Proper Android back navigation across Auth Gate, Profile, Overlays, and secondary tabs
    val hasBackStack = authState.showAuthGate ||
        authState.showProfileScreen ||
        activeOverlay != ActiveOverlayScreen.NONE ||
        currentDestination != QrSwiftDestination.HOME

    BackHandler(enabled = hasBackStack) {
        when {
            authState.showAuthGate -> authViewModel.dismissAuthGate()
            authState.showProfileScreen -> authViewModel.closeProfileScreen()
            activeOverlay != ActiveOverlayScreen.NONE -> activeOverlay = ActiveOverlayScreen.NONE
            else -> currentDestination = QrSwiftDestination.HOME
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.primarySurface)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = colors.primarySurface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    QrSwiftDestination.entries.forEach { dest ->
                        val selected = !authState.showAuthGate &&
                            !authState.showProfileScreen &&
                            activeOverlay == ActiveOverlayScreen.NONE &&
                            dest == currentDestination
                        val isLocked = dest in lockedNavDestinations
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToDestination(dest) },
                            icon = {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                    if (isLocked) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = "Login required",
                                            tint = colors.accent,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(dest.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = colors.accent,
                                selectedTextColor = colors.accent,
                                indicatorColor = colors.accentSoft,
                                unselectedIconColor = colors.textSecondary,
                                unselectedTextColor = colors.textSecondary
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
                VerticalDivider(color = colors.border)
                Scaffold(
                    containerColor = if (colors.hasBackgroundImage) Color.Transparent else colors.canvasBackground,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                shape = RoundedCornerShape(14.dp),
                                containerColor = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { innerPadding ->
                    QrSwiftContentHost(
                        destination = currentDestination,
                        activeOverlay = activeOverlay,
                        importExportInitialTab = importExportInitialTab,
                        googleSheetsEnabled = isFeatureEnabled(RemoteFeature.GOOGLE_SHEETS),
                        authState = authState,
                        themeCustomization = themeCustomization,
                        authViewModel = authViewModel,
                        generatorViewModel = generatorViewModel,
                        scannerViewModel = scannerViewModel,
                        bulkViewModel = bulkViewModel,
                        historyViewModel = historyViewModel,
                        productFinderViewModel = productFinderViewModel,
                        importExportViewModel = importExportViewModel,
                        containerViewModel = containerViewModel,
                        smartDetectorsViewModel = smartDetectorsViewModel,
                        sharedInput = pendingShare,
                        onSharedHandled = onConsumeShare,
                        onOpenContainerWithIds = openContainerWithIds,
                        onOpenSmartDetectors = openSmartDetectors,
                        notificationViewModel = notificationViewModel,
                        unreadNotificationBadge = notificationState.badgeLabel,
                        container = container,
                        onOpenGenerator = openGeneratorWithMode,
                        onOpenScanner = { navigateToDestination(QrSwiftDestination.SCAN) },
                        onOpenBulk = requestOpenBulk,
                        onOpenHistory = { navigateToDestination(QrSwiftDestination.HISTORY) },
                        onOpenProductFinder = requestOpenProductFinder,
                        onOpenGenerateContainer = openGenerateContainer,
                        onOpenImportExport = requestOpenImportExport,
                        onOpenGoogleSheets = requestOpenGoogleSheets,
                        onOpenCustomizeThemes = requestOpenCustomizeThemes,
                        onOpenNotifications = { showNotificationsSheet = true },
                        onCloseOverlay = { activeOverlay = ActiveOverlayScreen.NONE },
                        onOpenSettings = openSettings,
                        onOpenAbout = openAbout,
                        onCloseScanner = { navigateToDestination(QrSwiftDestination.HOME) },
                        onLoadInGenerator = loadInGenerator,
                        onLoadBulkUrls = loadBulkUrls,
                        onShowMessage = showMessage,
                        onSignedOutReset = {
                            activeOverlay = ActiveOverlayScreen.NONE
                            currentDestination = QrSwiftDestination.HOME
                            showMessage("Signed out. Guest mode is active.")
                        },
                        onAccountDeletedReset = {
                            activeOverlay = ActiveOverlayScreen.NONE
                            currentDestination = QrSwiftDestination.HOME
                            showMessage("Account deleted successfully.")
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = if (colors.hasBackgroundImage) Color.Transparent else colors.canvasBackground,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface
                        )
                    }
                },
                bottomBar = {
                    Premium3DBottomBar(
                        destinations = QrSwiftDestination.entries,
                        currentDestination = currentDestination,
                        onSelect = navigateToDestination,
                        lockedDestinations = lockedNavDestinations
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (colors.hasBackgroundImage) Color.Transparent else colors.canvasBackground)
                        .padding(bottom = innerPadding.calculateBottomPadding())
                        .statusBarsPadding()
                ) {
                    QrSwiftContentHost(
                        destination = currentDestination,
                        activeOverlay = activeOverlay,
                        importExportInitialTab = importExportInitialTab,
                        googleSheetsEnabled = isFeatureEnabled(RemoteFeature.GOOGLE_SHEETS),
                        authState = authState,
                        themeCustomization = themeCustomization,
                        authViewModel = authViewModel,
                        generatorViewModel = generatorViewModel,
                        scannerViewModel = scannerViewModel,
                        bulkViewModel = bulkViewModel,
                        historyViewModel = historyViewModel,
                        productFinderViewModel = productFinderViewModel,
                        importExportViewModel = importExportViewModel,
                        containerViewModel = containerViewModel,
                        smartDetectorsViewModel = smartDetectorsViewModel,
                        sharedInput = pendingShare,
                        onSharedHandled = onConsumeShare,
                        onOpenContainerWithIds = openContainerWithIds,
                        onOpenSmartDetectors = openSmartDetectors,
                        notificationViewModel = notificationViewModel,
                        unreadNotificationBadge = notificationState.badgeLabel,
                        container = container,
                        onOpenGenerator = openGeneratorWithMode,
                        onOpenScanner = { navigateToDestination(QrSwiftDestination.SCAN) },
                        onOpenBulk = requestOpenBulk,
                        onOpenHistory = { navigateToDestination(QrSwiftDestination.HISTORY) },
                        onOpenProductFinder = requestOpenProductFinder,
                        onOpenGenerateContainer = openGenerateContainer,
                        onOpenImportExport = requestOpenImportExport,
                        onOpenGoogleSheets = requestOpenGoogleSheets,
                        onOpenCustomizeThemes = requestOpenCustomizeThemes,
                        onOpenNotifications = { showNotificationsSheet = true },
                        onCloseOverlay = { activeOverlay = ActiveOverlayScreen.NONE },
                        onOpenSettings = openSettings,
                        onOpenAbout = openAbout,
                        onCloseScanner = { navigateToDestination(QrSwiftDestination.HOME) },
                        onLoadInGenerator = loadInGenerator,
                        onLoadBulkUrls = loadBulkUrls,
                        onShowMessage = showMessage,
                        onSignedOutReset = {
                            activeOverlay = ActiveOverlayScreen.NONE
                            currentDestination = QrSwiftDestination.HOME
                            showMessage("Signed out. Guest mode is active.")
                        },
                        onAccountDeletedReset = {
                            activeOverlay = ActiveOverlayScreen.NONE
                            currentDestination = QrSwiftDestination.HOME
                            showMessage("Account deleted successfully.")
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showSettingsSheet) {
        val detectorFocus by container.userPreferencesRepository.detectorDefaultFocus
            .collectAsStateWithLifecycle(initialValue = com.example.domain.sku.DetectionFocus.ALL)
        val productRefreshMode by container.userPreferencesRepository.productRefreshMode
            .collectAsStateWithLifecycle(initialValue = com.example.data.product.ProductRefreshMode.PERMANENT)
        val containerPrefixes by container.userPreferencesRepository.containerPrefixes
            .collectAsStateWithLifecycle(initialValue = emptyList())
        SettingsSheet(
            themeMode = themeCustomization.themeMode,
            onThemeModeSelected = { selectedMode ->
                authViewModel.saveThemeCustomization(
                    customization = themeCustomization.copy(themeMode = selectedMode),
                    syncToCloud = authState.isSignedIn
                )
            },
            authUser = authState.user,
            themeCustomization = themeCustomization,
            onOpenProfileOrSignIn = { authViewModel.openProfileOrSignIn() },
            onOpenCustomizeThemes = requestOpenCustomizeThemes,
            onOpenImportExport = requestOpenImportExport,
            onOpenNotifications = openNotificationSettings,
            skipBulkDuplicates = skipBulkDuplicates,
            onSkipBulkDuplicatesChanged = { enabled ->
                coroutineScope.launch {
                    container.userPreferencesRepository.setSkipBulkDuplicates(enabled)
                }
            },
            detectorFocus = detectorFocus,
            onDetectorFocusChanged = { f -> coroutineScope.launch { container.userPreferencesRepository.setDetectorDefaultFocus(f) } },
            productRefreshMode = productRefreshMode,
            onProductRefreshModeChanged = { m -> coroutineScope.launch { container.userPreferencesRepository.setProductRefreshMode(m) } },
            containerPrefixes = containerPrefixes,
            onAddContainerPrefix = { raw ->
                coroutineScope.launch {
                    if (!container.userPreferencesRepository.addContainerPrefix(raw)) {
                        showMessage("Use 2 to 20 letters, digits or hyphens, with at least one letter.")
                    }
                }
            },
            onRemoveContainerPrefix = { p -> coroutineScope.launch { container.userPreferencesRepository.removeContainerPrefix(p) } },
            onOpenSmartDetectors = { showSettingsSheet = false; openSmartDetectors() },
            initialTab = settingsInitialTab,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showNotificationsSheet) {
        NotificationCenterSheet(
            uiState = notificationState,
            onSelectCategory = { notificationViewModel.selectCategoryFilter(it) },
            onMarkAsRead = { notificationViewModel.markAsRead(it) },
            onMarkAllAsRead = { notificationViewModel.markAllAsRead() },
            onDismissItem = { notificationViewModel.dismissNotification(it) },
            onClearAll = { notificationViewModel.clearAllNotifications() },
            onOpenSettings = openNotificationSettings,
            onNavigateTarget = navigateNotificationTarget,
            onDismissSheet = { showNotificationsSheet = false }
        )
    }
}

@Composable
private fun QrSwiftContentHost(
    destination: QrSwiftDestination,
    activeOverlay: ActiveOverlayScreen,
    importExportInitialTab: TransferTab,
    googleSheetsEnabled: Boolean,
    authState: AuthUiState,
    themeCustomization: ThemeCustomization,
    authViewModel: AuthViewModel,
    generatorViewModel: GeneratorViewModel,
    scannerViewModel: ScannerViewModel,
    bulkViewModel: BulkViewModel,
    historyViewModel: HistoryViewModel,
    productFinderViewModel: ProductFinderViewModel,
    importExportViewModel: ImportExportViewModel,
    containerViewModel: ContainerViewModel,
    smartDetectorsViewModel: SmartDetectorsViewModel,
    sharedInput: SharedToDetectors?,
    onSharedHandled: () -> Unit,
    onOpenContainerWithIds: (List<String>) -> Unit,
    onOpenSmartDetectors: () -> Unit,
    notificationViewModel: NotificationViewModel,
    unreadNotificationBadge: String?,
    container: QrSwiftContainer,
    onOpenGenerator: (GeneratorMode) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenBulk: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenProductFinder: (Boolean) -> Unit,
    onOpenGenerateContainer: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenGoogleSheets: () -> Unit,
    onOpenCustomizeThemes: () -> Unit,
    onOpenNotifications: () -> Unit,
    onCloseOverlay: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onCloseScanner: () -> Unit,
    onLoadInGenerator: (String) -> Unit,
    onLoadBulkUrls: (List<String>) -> Unit,
    onShowMessage: (String) -> Unit,
    onSignedOutReset: () -> Unit,
    onAccountDeletedReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // 1. Dedicated Auth Gate screen when explicitly opened OR when unauthenticated user attempts restricted screen
    // Note: GENERATE_CONTAINER and NOTIFICATION_SETTINGS are intentionally accessible in Guest Mode!
    val attemptedRestrictedDirectAccess = !authState.isSignedIn && (
        (activeOverlay != ActiveOverlayScreen.NONE &&
            activeOverlay != ActiveOverlayScreen.GENERATE_CONTAINER &&
            activeOverlay != ActiveOverlayScreen.SMART_DETECTORS &&
            activeOverlay != ActiveOverlayScreen.NOTIFICATION_SETTINGS) ||
            destination == QrSwiftDestination.BULK
        )

    if (authState.showAuthGate || attemptedRestrictedDirectAccess) {
        val fallbackPending = authState.pendingIntent ?: when {
            activeOverlay == ActiveOverlayScreen.PRODUCT_FINDER -> PendingFeatureIntent.OpenProductFinder(false)
            activeOverlay == ActiveOverlayScreen.IMPORT_EXPORT -> PendingFeatureIntent.OpenImportExport
            activeOverlay == ActiveOverlayScreen.CUSTOMIZE_THEMES -> PendingFeatureIntent.OpenCustomizeThemes
            destination == QrSwiftDestination.BULK -> PendingFeatureIntent.OpenBulkQr
            else -> null
        }
        AuthGateScreen(
            authState = authState,
            pendingIntent = fallbackPending,
            onGoogleSignIn = { activity -> authViewModel.signInWithGoogle(activity) },
            onContinueAsGuest = {
                authViewModel.dismissAuthGate()
                onCloseOverlay()
                if (destination == QrSwiftDestination.BULK) {
                    onCloseScanner()
                }
            },
            modifier = modifier
        )
        return
    }

    // 2. Authenticated User Profile Screen
    val signedInUser = authState.user
    if (authState.showProfileScreen && signedInUser != null) {
        UserProfileScreen(
            user = signedInUser,
            authState = authState,
            themeCustomization = themeCustomization,
            onBack = { authViewModel.closeProfileScreen() },
            onUpdateDisplayName = { newName -> authViewModel.updateDisplayName(newName) },
            onOpenBulk = onOpenBulk,
            onOpenImportExport = onOpenImportExport,
            onOpenGoogleSheets = onOpenGoogleSheets,
            onOpenCustomizeThemes = onOpenCustomizeThemes,
            onOpenProductFinder = { onOpenProductFinder(false) },
            onSignOut = { authViewModel.signOut(context, onComplete = onSignedOutReset) },
            onDeleteAccount = { authViewModel.deleteAccount(context, onDeleted = onAccountDeletedReset) },
            modifier = modifier
        )
        return
    }

    // 2B2. Generate Container Overlay (available to both Guests and Signed-In Users)
    if (activeOverlay == ActiveOverlayScreen.GENERATE_CONTAINER) {
        ContainerScreen(
            viewModel = containerViewModel,
            onBack = onCloseOverlay,
            onShowMessage = onShowMessage,
            modifier = modifier
        )
        return
    }

    // 2B3. Smart Detectors hub (available to both Guests and Signed-In Users)
    if (activeOverlay == ActiveOverlayScreen.SMART_DETECTORS) {
        SmartDetectorsScreen(
            viewModel = smartDetectorsViewModel,
            shared = sharedInput,
            onSharedHandled = onSharedHandled,
            onBack = onCloseOverlay,
            onCreateQr = onLoadInGenerator,
            onOpenContainerGenerator = onOpenContainerWithIds,
            onShowMessage = onShowMessage,
            modifier = modifier
        )
        return
    }

    // 2C. Notification Settings Overlay (available to both Guests and Signed-In Users)
    if (activeOverlay == ActiveOverlayScreen.NOTIFICATION_SETTINGS) {
        val notificationUiState by notificationViewModel.uiState.collectAsStateWithLifecycle()
        NotificationSettingsScreen(
            uiState = notificationUiState,
            onBack = onCloseOverlay,
            onSetMasterEnabled = { notificationViewModel.setMasterEnabled(it) },
            onSetCategoryEnabled = { cat, enabled -> notificationViewModel.setCategoryEnabled(cat, enabled) },
            onSetStatusBarEnabled = { notificationViewModel.setStatusBarEnabled(it) },
            onSetSoundEnabled = { notificationViewModel.setSoundEnabled(it) },
            onSetVibrationEnabled = { notificationViewModel.setVibrationEnabled(it) },
            onSetLockScreenPrivacy = { notificationViewModel.setLockScreenPrivacy(it) },
            onClearHistory = { notificationViewModel.clearAllNotifications() },
            onResetPreferences = { notificationViewModel.resetPreferences() },
            onRefreshPermission = { notificationViewModel.refreshSystemPermissionState() },
            onPermissionDenied = { notificationViewModel.reportPermissionDeniedNotice() },
            modifier = modifier
        )
        return
    }

    // 3. Authenticated Protected Feature Overlays (never composed for Guests)
    if (authState.isSignedIn) {
        when (activeOverlay) {
            ActiveOverlayScreen.PRODUCT_FINDER -> {
                ProductFinderScreen(
                    viewModel = productFinderViewModel,
                    onBack = onCloseOverlay,
                    onOpenSettings = onOpenSettings,
                    onCreateQrForProduct = onLoadInGenerator,
                    onShowMessage = onShowMessage,
                    modifier = modifier
                )
                return
            }
            ActiveOverlayScreen.IMPORT_EXPORT -> {
                ImportExportScreen(
                    viewModel = importExportViewModel,
                    authUser = authState.user,
                    themeCustomization = themeCustomization,
                    onBack = onCloseOverlay,
                    onShowMessage = onShowMessage,
                    initialTab = importExportInitialTab,
                    googleSheetsEnabled = googleSheetsEnabled,
                    modifier = modifier
                )
                return
            }
            ActiveOverlayScreen.CUSTOMIZE_THEMES -> {
                ThemeCustomizationScreen(
                    customization = themeCustomization,
                    isSyncing = authState.isSyncingTheme,
                    accountEmail = authState.user?.email,
                    onCustomizationChanged = { updated ->
                        // Only account-level fields go to the cloud; font/size/wallpaper are device-local.
                        val accountFieldsChanged = updated.themeMode != themeCustomization.themeMode ||
                            updated.accentScheme != themeCustomization.accentScheme ||
                            updated.interfaceStyle != themeCustomization.interfaceStyle
                        authViewModel.saveThemeCustomization(updated, syncToCloud = accountFieldsChanged)
                    },
                    onBackgroundPicked = { uri ->
                        coroutineScope.launch {
                            val version = container.backgroundImageStore.import(uri)
                            if (version != null) {
                                authViewModel.saveThemeCustomization(
                                    themeCustomization.copy(backgroundImageVersion = version),
                                    syncToCloud = false
                                )
                            }
                        }
                    },
                    onRemoveBackground = {
                        coroutineScope.launch {
                            container.backgroundImageStore.clear()
                            authViewModel.saveThemeCustomization(
                                themeCustomization.copy(backgroundImageVersion = 0L),
                                syncToCloud = false
                            )
                        }
                    },
                    onBack = onCloseOverlay,
                    modifier = modifier
                )
                return
            }
            ActiveOverlayScreen.GENERATE_CONTAINER,
            ActiveOverlayScreen.SMART_DETECTORS,
            ActiveOverlayScreen.NOTIFICATION_SETTINGS,
            ActiveOverlayScreen.NONE -> Unit
        }
    }

    // 4. Primary Navigation Destinations (Home, Create, Scan, History open to Guests; Bulk gated above)
    Crossfade(
        targetState = destination,
        animationSpec = tween(durationMillis = 160),
        label = "screen_crossfade",
        modifier = modifier
    ) { dest ->
        when (dest) {
            QrSwiftDestination.HOME -> HomeScreen(
                historyViewModel = historyViewModel,
                authUser = authState.user,
                onOpenGenerator = onOpenGenerator,
                onOpenScanner = onOpenScanner,
                onOpenBulk = onOpenBulk,
                onOpenHistory = onOpenHistory,
                onOpenProductFinder = onOpenProductFinder,
                onOpenGenerateContainer = onOpenGenerateContainer,
                onOpenSmartDetectors = onOpenSmartDetectors,
                onOpenImportExport = onOpenImportExport,
                onOpenCustomizeThemes = onOpenCustomizeThemes,
                onOpenProfileOrSignIn = { authViewModel.openProfileOrSignIn() },
                onOpenSettings = onOpenSettings,
                onOpenAbout = onOpenAbout,
                onLoadInGenerator = onLoadInGenerator,
                onShowMessage = onShowMessage,
                unreadNotificationBadge = unreadNotificationBadge,
                onOpenNotifications = onOpenNotifications
            )
            QrSwiftDestination.GENERATE -> GeneratorScreen(
                viewModel = generatorViewModel,
                onOpenSettings = onOpenSettings,
                onShowMessage = onShowMessage
            )
            QrSwiftDestination.SCAN -> ScannerScreen(
                viewModel = scannerViewModel,
                qrEngine = container.qrCodeEngine,
                onOpenSettings = onOpenSettings,
                onClose = onCloseScanner,
                onLoadInGenerator = onLoadInGenerator,
                onShowMessage = onShowMessage
            )
            QrSwiftDestination.BULK -> {
                // Defensive secondary guard: never compose BulkScreen unless authenticated
                if (authState.isSignedIn) {
                    BulkScreen(
                        viewModel = bulkViewModel,
                        onOpenSettings = onOpenSettings,
                        onShowMessage = onShowMessage
                    )
                }
            }
            QrSwiftDestination.HISTORY -> HistoryScreen(
                viewModel = historyViewModel,
                onOpenSettings = onOpenSettings,
                onLoadInGenerator = onLoadInGenerator,
                onShowMessage = onShowMessage
            )
        }
    }
}
