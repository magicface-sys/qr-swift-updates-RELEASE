package com.example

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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationSettings
import com.example.ui.auth.AuthGateScreen
import com.example.ui.auth.AuthUiState
import com.example.ui.auth.AuthViewModel
import com.example.ui.auth.UserProfileScreen
import com.example.ui.bulk.BulkScreen
import com.example.ui.bulk.BulkViewModel
import com.example.ui.components.Premium3DBottomBar
import com.example.ui.generator.GeneratorMode
import com.example.ui.generator.GeneratorScreen
import com.example.ui.generator.GeneratorViewModel
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.notifications.NotificationCenterSheet
import com.example.ui.notifications.NotificationSettingsSheet
import com.example.ui.navigation.QrSwiftDestination
import com.example.ui.product.ProductFinderScreen
import com.example.ui.product.ProductFinderViewModel
import com.example.ui.scanner.ScannerScreen
import com.example.ui.scanner.ScannerViewModel
import com.example.ui.settings.SettingsSheet
import com.example.ui.settings.SettingsTab
import com.example.ui.theme.QrSwiftTheme
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.ThemeCustomization
import com.example.ui.theme.ThemeCustomizationScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.transfer.ImportExportScreen
import com.example.ui.transfer.ImportExportViewModel
import com.example.ui.transfer.TransferTab
import kotlinx.coroutines.launch

private enum class ActiveOverlayScreen {
    NONE,
    PRODUCT_FINDER,
    IMPORT_EXPORT,
    CUSTOMIZE_THEMES
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val container = (application as QrSwiftApplication).container

        setContent {
            val themeCustomization by container.userPreferencesRepository.themeCustomization
                .collectAsStateWithLifecycle(initialValue = ThemeCustomization())
            val skipBulkDuplicates by container.userPreferencesRepository.skipBulkDuplicates
                .collectAsStateWithLifecycle(initialValue = true)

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
                interfaceStyle = themeCustomization.interfaceStyle
            ) {
                QrSwiftApp(
                    container = container,
                    themeCustomization = themeCustomization,
                    skipBulkDuplicates = skipBulkDuplicates
                )
            }
        }
    }
}

@Composable
fun QrSwiftApp(
    container: QrSwiftContainer,
    themeCustomization: ThemeCustomization,
    skipBulkDuplicates: Boolean
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current

    var currentDestination by rememberSaveable { mutableStateOf(QrSwiftDestination.HOME) }
    var activeOverlay by rememberSaveable { mutableStateOf(ActiveOverlayScreen.NONE) }
    var importExportInitialTab by rememberSaveable { mutableStateOf(TransferTab.IMPORT) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var settingsInitialTab by rememberSaveable { mutableStateOf(SettingsTab.APPEARANCE) }
    var showNotificationCenter by rememberSaveable { mutableStateOf(false) }
    var showNotificationSettings by rememberSaveable { mutableStateOf(false) }

    val notificationRepository = container.notificationRepository
    val notificationItems by notificationRepository.notifications
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val unreadNotificationCount by notificationRepository.unreadCount
        .collectAsStateWithLifecycle(initialValue = 0)
    val notificationSettings by notificationRepository.settings
        .collectAsStateWithLifecycle(initialValue = NotificationSettings())

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val authViewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.Factory(
            authRepository = container.authRepository,
            preferencesRepository = container.userPreferencesRepository
        )
    )
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

    val generatorViewModel: GeneratorViewModel = viewModel(
        factory = GeneratorViewModel.Factory(
            qrEngine = container.qrCodeEngine,
            exportManager = container.qrExportManager,
            historyRepository = container.historyRepository
        )
    )
    val scannerViewModel: ScannerViewModel = viewModel(
        factory = ScannerViewModel.Factory(
            qrEngine = container.qrCodeEngine,
            historyRepository = container.historyRepository,
            notificationRepository = container.notificationRepository
        )
    )
    val bulkViewModel: BulkViewModel = viewModel(
        factory = BulkViewModel.Factory(
            qrEngine = container.qrCodeEngine,
            exportManager = container.qrExportManager,
            preferencesRepository = container.userPreferencesRepository,
            notificationRepository = container.notificationRepository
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
            preferencesRepository = container.userPreferencesRepository
        )
    )
    val importExportViewModel: ImportExportViewModel = viewModel(
        factory = ImportExportViewModel.Factory(
            historyRepository = container.historyRepository,
            transferManager = container.qrDataTransferManager,
            userPreferencesRepository = container.userPreferencesRepository,
            googleSheetsGateway = container.googleSheetsGateway,
            notificationRepository = container.notificationRepository
        )
    )

    // Non-blocking silent session restore for returning Google users (never forces login)
    LaunchedEffect(Unit) {
        authViewModel.attemptSilentSignInOnce(context)
    }

    // Automatically open the exact feature the user tried to access once sign-in succeeds
    LaunchedEffect(authState.grantedIntent) {
        val intent = authState.grantedIntent ?: return@LaunchedEffect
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

    // Immediately evict any active restricted screen if session ends (logout / account deletion)
    LaunchedEffect(authState.isSignedIn) {
        if (!authState.isSignedIn) {
            if (activeOverlay != ActiveOverlayScreen.NONE) {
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
    val requestOpenBulk: () -> Unit = remember(authViewModel) {
        {
            if (authViewModel.requestFeatureAccess(PendingFeatureIntent.OpenBulkQr)) {
                authViewModel.closeProfileScreen()
                activeOverlay = ActiveOverlayScreen.NONE
                currentDestination = QrSwiftDestination.BULK
            }
        }
    }

    val requestOpenProductFinder: (Boolean) -> Unit = remember(authViewModel, productFinderViewModel) {
        { launchCameraImmediately ->
            if (authViewModel.requestFeatureAccess(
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

    val requestOpenGoogleSheets: () -> Unit = remember(authViewModel) {
        {
            importExportInitialTab = TransferTab.GOOGLE_SHEETS
            if (authViewModel.requestFeatureAccess(PendingFeatureIntent.OpenImportExport)) {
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

    val loadInGenerator: (String) -> Unit = remember(generatorViewModel, authViewModel) {
        { content ->
            authViewModel.dismissAuthGate()
            authViewModel.closeProfileScreen()
            activeOverlay = ActiveOverlayScreen.NONE
            generatorViewModel.loadExternalContent(content)
            currentDestination = QrSwiftDestination.GENERATE
        }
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

    val openNotifications: () -> Unit = remember {
        { showNotificationCenter = true }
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
                    containerColor = colors.canvasBackground,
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
                        authState = authState,
                        themeCustomization = themeCustomization,
                        authViewModel = authViewModel,
                        generatorViewModel = generatorViewModel,
                        scannerViewModel = scannerViewModel,
                        bulkViewModel = bulkViewModel,
                        historyViewModel = historyViewModel,
                        productFinderViewModel = productFinderViewModel,
                        importExportViewModel = importExportViewModel,
                        container = container,
                        onOpenGenerator = openGeneratorWithMode,
                        onOpenScanner = { navigateToDestination(QrSwiftDestination.SCAN) },
                        onOpenBulk = requestOpenBulk,
                        onOpenHistory = { navigateToDestination(QrSwiftDestination.HISTORY) },
                        onOpenProductFinder = requestOpenProductFinder,
                        onOpenImportExport = requestOpenImportExport,
                        onOpenGoogleSheets = requestOpenGoogleSheets,
                        onOpenCustomizeThemes = requestOpenCustomizeThemes,
                        onCloseOverlay = { activeOverlay = ActiveOverlayScreen.NONE },
                        onOpenSettings = openSettings,
                        onOpenAbout = openAbout,
                        unreadNotificationCount = unreadNotificationCount,
                        onOpenNotifications = openNotifications,
                        onCloseScanner = { navigateToDestination(QrSwiftDestination.HOME) },
                        onLoadInGenerator = loadInGenerator,
                        onShowMessage = showMessage,
                        onSignedOutReset = {
                            activeOverlay = ActiveOverlayScreen.NONE
                            currentDestination = QrSwiftDestination.HOME
                            showMessage("Signed out. Guest mode is active.")
                            notificationRepository.notify(
                                NotificationCategory.ACCOUNT,
                                "Signed out",
                                "Guest mode is active. Bulk QR, Import/Export and Product Finder need you to sign in again."
                            )
                        },
                        onAccountDeletedReset = {
                            activeOverlay = ActiveOverlayScreen.NONE
                            currentDestination = QrSwiftDestination.HOME
                            showMessage("Account deleted successfully.")
                            notificationRepository.notify(
                                NotificationCategory.ACCOUNT,
                                "Account deleted",
                                "Your QR Swift account was deleted. Local QR history on this device is unchanged."
                            )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = colors.canvasBackground,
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
                        .background(colors.canvasBackground)
                        .padding(bottom = innerPadding.calculateBottomPadding())
                        .statusBarsPadding()
                ) {
                    QrSwiftContentHost(
                        destination = currentDestination,
                        activeOverlay = activeOverlay,
                        importExportInitialTab = importExportInitialTab,
                        authState = authState,
                        themeCustomization = themeCustomization,
                        authViewModel = authViewModel,
                        generatorViewModel = generatorViewModel,
                        scannerViewModel = scannerViewModel,
                        bulkViewModel = bulkViewModel,
                        historyViewModel = historyViewModel,
                        productFinderViewModel = productFinderViewModel,
                        importExportViewModel = importExportViewModel,
                        container = container,
                        onOpenGenerator = openGeneratorWithMode,
                        onOpenScanner = { navigateToDestination(QrSwiftDestination.SCAN) },
                        onOpenBulk = requestOpenBulk,
                        onOpenHistory = { navigateToDestination(QrSwiftDestination.HISTORY) },
                        onOpenProductFinder = requestOpenProductFinder,
                        onOpenImportExport = requestOpenImportExport,
                        onOpenGoogleSheets = requestOpenGoogleSheets,
                        onOpenCustomizeThemes = requestOpenCustomizeThemes,
                        onCloseOverlay = { activeOverlay = ActiveOverlayScreen.NONE },
                        onOpenSettings = openSettings,
                        onOpenAbout = openAbout,
                        unreadNotificationCount = unreadNotificationCount,
                        onOpenNotifications = openNotifications,
                        onCloseScanner = { navigateToDestination(QrSwiftDestination.HOME) },
                        onLoadInGenerator = loadInGenerator,
                        onShowMessage = showMessage,
                        onSignedOutReset = {
                            activeOverlay = ActiveOverlayScreen.NONE
                            currentDestination = QrSwiftDestination.HOME
                            showMessage("Signed out. Guest mode is active.")
                            notificationRepository.notify(
                                NotificationCategory.ACCOUNT,
                                "Signed out",
                                "Guest mode is active. Bulk QR, Import/Export and Product Finder need you to sign in again."
                            )
                        },
                        onAccountDeletedReset = {
                            activeOverlay = ActiveOverlayScreen.NONE
                            currentDestination = QrSwiftDestination.HOME
                            showMessage("Account deleted successfully.")
                            notificationRepository.notify(
                                NotificationCategory.ACCOUNT,
                                "Account deleted",
                                "Your QR Swift account was deleted. Local QR history on this device is unchanged."
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showSettingsSheet) {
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
            skipBulkDuplicates = skipBulkDuplicates,
            onSkipBulkDuplicatesChanged = { enabled ->
                coroutineScope.launch {
                    container.userPreferencesRepository.setSkipBulkDuplicates(enabled)
                }
            },
            onOpenNotificationSettings = {
                showSettingsSheet = false
                showNotificationSettings = true
            },
            initialTab = settingsInitialTab,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showNotificationCenter) {
        NotificationCenterSheet(
            notifications = notificationItems,
            onMarkRead = { id -> coroutineScope.launch { notificationRepository.markRead(id) } },
            onMarkAllRead = { coroutineScope.launch { notificationRepository.markAllRead() } },
            onDelete = { id -> coroutineScope.launch { notificationRepository.delete(id) } },
            onClearAll = { coroutineScope.launch { notificationRepository.clearAll() } },
            onOpenSettings = {
                showNotificationCenter = false
                showNotificationSettings = true
            },
            onDismiss = { showNotificationCenter = false }
        )
    }

    if (showNotificationSettings) {
        NotificationSettingsSheet(
            settings = notificationSettings,
            onEnabledChange = { enabled ->
                coroutineScope.launch {
                    container.userPreferencesRepository.setNotificationsEnabled(enabled)
                }
            },
            onSystemNotificationsChange = { enabled ->
                coroutineScope.launch {
                    container.userPreferencesRepository.setSystemNotificationsEnabled(enabled)
                }
            },
            onCategoryChange = { category, enabled ->
                coroutineScope.launch {
                    container.userPreferencesRepository.setNotificationCategoryEnabled(category, enabled)
                }
            },
            onDismiss = { showNotificationSettings = false }
        )
    }
}

@Composable
private fun QrSwiftContentHost(
    destination: QrSwiftDestination,
    activeOverlay: ActiveOverlayScreen,
    importExportInitialTab: TransferTab,
    authState: AuthUiState,
    themeCustomization: ThemeCustomization,
    authViewModel: AuthViewModel,
    generatorViewModel: GeneratorViewModel,
    scannerViewModel: ScannerViewModel,
    bulkViewModel: BulkViewModel,
    historyViewModel: HistoryViewModel,
    productFinderViewModel: ProductFinderViewModel,
    importExportViewModel: ImportExportViewModel,
    container: QrSwiftContainer,
    onOpenGenerator: (GeneratorMode) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenBulk: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenProductFinder: (Boolean) -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenGoogleSheets: () -> Unit,
    onOpenCustomizeThemes: () -> Unit,
    onCloseOverlay: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    unreadNotificationCount: Int,
    onOpenNotifications: () -> Unit,
    onCloseScanner: () -> Unit,
    onLoadInGenerator: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onSignedOutReset: () -> Unit,
    onAccountDeletedReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // 1. Dedicated Auth Gate screen when explicitly opened OR when unauthenticated user attempts restricted screen
    val attemptedRestrictedDirectAccess = !authState.isSignedIn && (
        activeOverlay != ActiveOverlayScreen.NONE ||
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
                        authViewModel.saveThemeCustomization(updated, syncToCloud = true)
                    },
                    onBack = onCloseOverlay,
                    modifier = modifier
                )
                return
            }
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
                onOpenImportExport = onOpenImportExport,
                onOpenCustomizeThemes = onOpenCustomizeThemes,
                onOpenProfileOrSignIn = { authViewModel.openProfileOrSignIn() },
                onOpenSettings = onOpenSettings,
                onOpenAbout = onOpenAbout,
                onLoadInGenerator = onLoadInGenerator,
                onShowMessage = onShowMessage,
                unreadNotificationCount = unreadNotificationCount,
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
