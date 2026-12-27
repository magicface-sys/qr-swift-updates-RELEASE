package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.auth.AuthUser
import com.example.data.local.HistoryEntity
import com.example.data.local.HistorySource
import com.example.domain.qr.QrContentClassifier
import com.example.domain.qr.QrContentType
import com.example.ui.components.Hero3DBannerCard
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.Premium3DSectionHeader
import com.example.ui.components.PremiumEntrance
import com.example.ui.components.QrResultSheet
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.VibrantFeatureTile
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.generator.GeneratorMode
import com.example.ui.history.HistoryViewModel
import com.example.ui.theme.FeatureCoralEnd
import com.example.ui.theme.FeatureCoralStart
import com.example.ui.theme.FeatureSkyEnd
import com.example.ui.theme.FeatureSkyStart
import com.example.ui.theme.FeatureVioletEnd
import com.example.ui.theme.FeatureVioletStart
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftMono
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.RecentTileEnd
import com.example.ui.theme.RecentTileStart
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    historyViewModel: HistoryViewModel,
    authUser: AuthUser?,
    onOpenGenerator: (GeneratorMode) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenBulk: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenProductFinder: (launchCamera: Boolean) -> Unit,
    onOpenGenerateContainer: () -> Unit,
    onOpenSmartDetectors: () -> Unit = {},
    onOpenImportExport: () -> Unit,
    onOpenCustomizeThemes: () -> Unit,
    onOpenProfileOrSignIn: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onLoadInGenerator: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    unreadNotificationBadge: String? = null,
    onOpenNotifications: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val historyState by historyViewModel.uiState.collectAsStateWithLifecycle()
    val recentItems = remember(historyState.items) { historyState.items.take(4) }
    var inspectedEntry by remember { mutableStateOf<HistoryEntity?>(null) }
    val isGuest = authUser == null

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // A. Clean Reference-Inspired Top Bar (Menu/Settings left + Status Pill + Account Avatar right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Premium3DIconButton(
                    icon = Icons.Outlined.Menu,
                    contentDescription = stringResource(R.string.action_settings),
                    onClick = onOpenSettings,
                    containerColor = colors.elevatedSurface,
                    testTag = "settings_button"
                )

                StatusPillBadge(
                    text = if (isGuest) "Guest • Offline QR" else "Account Active",
                    containerColor = if (isGuest) colors.accentSoft else colors.successSoft,
                    contentColor = if (isGuest) colors.accentOnSoft else colors.successOnSoft,
                    borderColor = if (isGuest) colors.accent.copy(alpha = 0.3f) else colors.success.copy(alpha = 0.35f),
                    icon = if (isGuest) Icons.Outlined.Shield else Icons.Outlined.VerifiedUser,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 6.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("home_notifications_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.elevatedSurface,
                                border = BorderStroke(1.dp, colors.borderStrong),
                                modifier = Modifier
                                    .size(40.dp)
                                    .shadow(
                                        elevation = 6.dp,
                                        shape = CircleShape,
                                        ambientColor = colors.ambientShadow,
                                        spotColor = colors.spotShadow,
                                        clip = false
                                    )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (unreadNotificationBadge != null) {
                                            Icons.Outlined.NotificationsActive
                                        } else {
                                            Icons.Outlined.Notifications
                                        },
                                        contentDescription = stringResource(R.string.notifications_open_center_desc),
                                        tint = if (unreadNotificationBadge != null) colors.accent else colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = unreadNotificationBadge != null,
                            enter = scaleIn() + fadeIn(),
                            exit = scaleOut() + fadeOut()
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.destructive,
                                border = BorderStroke(1.5.dp, colors.primarySurface),
                                modifier = Modifier.testTag("home_notifications_badge")
                            ) {
                                Text(
                                    text = unreadNotificationBadge.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = PureWhite,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(
                            width = 2.dp,
                            color = if (isGuest) colors.borderStrong else colors.accent.copy(alpha = 0.75f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .shadow(
                                elevation = 8.dp,
                                shape = CircleShape,
                                ambientColor = colors.ambientShadow,
                                spotColor = colors.accentShadow,
                                clip = false
                            )
                            .clip(CircleShape)
                            .clickable(onClick = onOpenProfileOrSignIn)
                            .testTag("home_account_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (authUser != null && !authUser.photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = authUser.photoUrl,
                                    contentDescription = stringResource(R.string.profile_title),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            } else if (authUser != null) {
                                val initials = remember(authUser.displayName) {
                                    authUser.displayName.split(" ")
                                        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                                        .take(2)
                                        .joinToString("")
                                        .ifEmpty { "QR" }
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.verticalGradient(listOf(colors.primaryButtonTop, colors.primaryButtonBg)))
                                ) {
                                    Text(
                                        text = initials,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = PureWhite
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = stringResource(R.string.auth_welcome_title),
                                    tint = colors.accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Greeting Title & Subtitle
            Column(modifier = Modifier.fillMaxWidth()) {
                val firstName = authUser?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() }
                Text(
                    text = if (firstName != null) "Hi, $firstName!" else "Hi, Welcome!",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${stringResource(R.string.app_name)} • ${stringResource(R.string.home_subtitle)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }

            // Search pill (navy, icon on the right): opens the Smart Detector, which looks up QR codes, SKUs, bins and names
            Surface(
                shape = RoundedCornerShape(50),
                color = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF0D1526) else androidx.compose.ui.graphics.Color(0xFF071A3B),
                shadowElevation = if (colors.isDark) 0.dp else 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenSmartDetectors)
                    .testTag("home_search_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Search Results, QR codes, SKUs...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF8B9BB4) else androidx.compose.ui.graphics.Color(0xFFE9F0F8),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Outlined.Search, contentDescription = "Search", tint = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFFF1F5F9) else androidx.compose.ui.graphics.Color.White)
                }
            }

            // B. Hero Gradient Banner Card (Always free for Guests & Signed-In Users)
            PremiumEntrance(0) {
                Hero3DBannerCard(
                    headline = "Create\nInstant QR\nCodes",
                    primaryCtaLabel = stringResource(R.string.home_text_shortcut),
                    secondaryCtaLabel = stringResource(R.string.home_url_shortcut),
                    onPrimaryClick = { onOpenGenerator(GeneratorMode.TEXT) },
                    onSecondaryClick = { onOpenGenerator(GeneratorMode.URL) },
                    cardTestTag = "home_create_card",
                    primaryButtonTestTag = "home_create_text_button",
                    secondaryButtonTestTag = "home_create_url_button"
                )
            }

            // B1a. Picking bags (Small | Medium | Large) directly under the hero
            PremiumEntrance(1) {
                PickingBagHomeCard()
            }

            // B1b. Feature grid: Container, Detectors, Finder, Scan, Bulk, History
            PremiumEntrance(2) {
                HomeFeatureGrid(
                    onContainer = onOpenGenerateContainer,
                    onDetectors = onOpenSmartDetectors,
                    onFinder = { onOpenProductFinder(false) },
                    onScan = onOpenScanner,
                    onBulk = onOpenBulk,
                    onHistory = onOpenHistory
                )
            }

            // B2. Product Finder & Scan to Select Card (Login-Required — Lock badge shown for Guests)
            PremiumEntrance(3) {
                ProductFinderHomeCard(
                    isLocked = isGuest,
                    onOpenScanToSelect = { onOpenProductFinder(true) },
                    onOpenProductFinder = { onOpenProductFinder(false) }
                )
            }

            // C. "Features" -> 3 Signature Vibrant Gradient Tiles (Create QR, Scan QR, Bulk QR [Locked for Guests])
            Premium3DSectionHeader(
                title = "Features",
                trailingAction = {
                    TextButton(
                        onClick = { onOpenGenerator(GeneratorMode.TEXT) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = "See all",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VibrantFeatureTile(
                    icon = Icons.Outlined.QrCode2,
                    title = "Create QR",
                    subtitle = "Text & Links",
                    gradientStart = FeatureCoralStart,
                    gradientEnd = FeatureCoralEnd,
                    onClick = { onOpenGenerator(GeneratorMode.TEXT) },
                    testTag = "home_feature_create",
                    modifier = Modifier.weight(1f)
                )
                VibrantFeatureTile(
                    icon = Icons.Outlined.QrCodeScanner,
                    title = "Scan QR",
                    subtitle = "Camera & Photo",
                    gradientStart = FeatureSkyStart,
                    gradientEnd = FeatureSkyEnd,
                    onClick = onOpenScanner,
                    testTag = "home_scan_card",
                    modifier = Modifier.weight(1f)
                )
                VibrantFeatureTile(
                    icon = Icons.Outlined.GridView,
                    title = "Bulk QR",
                    subtitle = if (isGuest) "Sign in to unlock" else "500+ ZIP & PDF",
                    gradientStart = FeatureVioletStart,
                    gradientEnd = FeatureVioletEnd,
                    onClick = onOpenBulk,
                    testTag = "home_bulk_card",
                    locked = isGuest,
                    modifier = Modifier.weight(1f)
                )
            }

            // C2. Account Pro Tools (Import & Export QR Data + Customize Themes)
            Premium3DSectionHeader(
                title = "Pro Studio",
                trailingAction = {
                    if (isGuest) {
                        StatusPillBadge(
                            text = stringResource(R.string.auth_account_required_badge),
                            containerColor = colors.accentSoft,
                            contentColor = colors.accentOnSoft,
                            icon = Icons.Outlined.Lock
                        )
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AccountFeatureCard(
                    icon = Icons.Outlined.ImportExport,
                    title = stringResource(R.string.transfer_title),
                    subtitle = "CSV, Excel, PDF & Sheets",
                    locked = isGuest,
                    onClick = onOpenImportExport,
                    testTag = "home_import_export_card",
                    modifier = Modifier.weight(1f)
                )
                AccountFeatureCard(
                    icon = Icons.Outlined.Palette,
                    title = stringResource(R.string.theme_studio_title),
                    subtitle = "Colors & 3D styles",
                    locked = isGuest,
                    onClick = onOpenCustomizeThemes,
                    testTag = "home_customize_themes_card",
                    modifier = Modifier.weight(1f)
                )
            }

            // D. "Recent Activity" -> Real Room History Cards
            Premium3DSectionHeader(
                title = stringResource(R.string.home_recent_title),
                trailingAction = {
                    TextButton(
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_view_all_history")
                    ) {
                        Text(
                            text = "See all",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                    }
                }
            )

            if (recentItems.isEmpty()) {
                Premium3DCard(
                    cornerRadius = 20.dp,
                    elevation = 5.dp,
                    contentPadding = PaddingValues(16.dp),
                    testTag = "home_recent_empty"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(listOf(RecentTileStart, RecentTileEnd))
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = PureWhite,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.history_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Scans and saved QR codes appear here automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("home_recent_list")
                ) {
                    recentItems.forEach { entry ->
                        RecentActivitySpotlightCard(
                            entry = entry,
                            onClick = { inspectedEntry = entry }
                        )
                    }
                }
            }

            // E. Quick Access Pills (History, Settings, About)
            Premium3DSectionHeader(title = stringResource(R.string.home_quick_access_title))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickAccessTile(
                    icon = Icons.Outlined.History,
                    label = stringResource(R.string.nav_history),
                    onClick = onOpenHistory,
                    testTag = "home_quick_history",
                    modifier = Modifier.weight(1f)
                )
                QuickAccessTile(
                    icon = Icons.Outlined.Settings,
                    label = stringResource(R.string.action_settings),
                    onClick = onOpenSettings,
                    testTag = "home_quick_settings",
                    modifier = Modifier.weight(1f)
                )
                QuickAccessTile(
                    icon = Icons.Outlined.Info,
                    label = stringResource(R.string.settings_tab_about),
                    onClick = onOpenAbout,
                    testTag = "home_quick_about",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    val entry = inspectedEntry
    if (entry != null) {
        val formatted = remember(entry.createdAt) {
            SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(entry.createdAt))
        }
        val sourceLabel = when (entry.source) {
            HistorySource.SCANNED_CAMERA.name -> "Camera Scan"
            HistorySource.SCANNED_GALLERY.name -> "Gallery Scan"
            else -> "Generated"
        }
        QrResultSheet(
            content = entry.content,
            sourceLabel = sourceLabel,
            timestampLabel = formatted,
            onDismiss = { inspectedEntry = null },
            onLoadInGenerator = onLoadInGenerator,
            onFeedbackMessage = onShowMessage
        )
    }
}

@Composable
private fun AccountFeatureCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    locked: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors

    Premium3DCard(
        modifier = modifier,
        cornerRadius = 18.dp,
        elevation = 5.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
        testTag = testTag
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.accentSoft,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (locked) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "Login required",
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecentActivitySpotlightCard(
    entry: HistoryEntity,
    onClick: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val dateLabel = remember(entry.createdAt) {
        SimpleDateFormat("MMM d • h:mm a", Locale.getDefault()).format(Date(entry.createdAt))
    }
    val sourceLabel = remember(entry.source) {
        when (entry.source) {
            HistorySource.SCANNED_CAMERA.name -> "Camera Scan"
            HistorySource.SCANNED_GALLERY.name -> "Gallery Scan"
            else -> "Generated"
        }
    }
    val utf8Bytes = remember(entry.content) { QrContentClassifier.utf8ByteLength(entry.content) }
    val fillFraction = remember(utf8Bytes) {
        (utf8Bytes.toFloat() / QrContentClassifier.MAX_QR_UTF8_BYTES.toFloat()).coerceIn(0.06f, 1f)
    }

    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 5.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
        testTag = "home_recent_item_${entry.id}"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .shadow(
                        elevation = 6.dp,
                        shape = RoundedCornerShape(14.dp),
                        ambientColor = RecentTileEnd.copy(alpha = 0.4f),
                        spotColor = RecentTileEnd.copy(alpha = 0.5f),
                        clip = false
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(RecentTileStart, RecentTileEnd)))
            ) {
                Icon(
                    imageVector = if (entry.contentType == QrContentType.URL.name) {
                        Icons.Outlined.Language
                    } else {
                        Icons.Outlined.QrCode2
                    },
                    contentDescription = entry.contentType,
                    tint = PureWhite,
                    modifier = Modifier.size(23.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.content.replace("\n", " "),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$sourceLabel • $dateLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(colors.secondarySurface)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fillFraction)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(FeatureSkyStart, colors.secondaryAccent)
                                    )
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "${utf8Bytes}B",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = QrSwiftMono),
                        color = colors.textMuted
                    )
                }
            }
        }
    }
}


@Composable
private fun ProductFinderHomeCard(
    isLocked: Boolean,
    onOpenScanToSelect: () -> Unit,
    onOpenProductFinder: () -> Unit
) {
    val colors = QrSwiftTokens.colors

    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 6.dp,
        contentPadding = PaddingValues(16.dp),
        testTag = "home_product_finder_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(listOf(FeatureSkyStart, FeatureVioletEnd))
                    )
            ) {
                Icon(
                    imageVector = Icons.Outlined.CenterFocusStrong,
                    contentDescription = stringResource(R.string.product_finder_title),
                    tint = PureWhite,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.product_finder_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    if (isLocked) {
                        StatusPillBadge(
                            text = stringResource(R.string.feature_locked_badge),
                            containerColor = colors.accentSoft,
                            contentColor = colors.accentOnSoft,
                            icon = Icons.Outlined.Lock
                        )
                    }
                }
                Text(
                    text = "Visual Scan to Select, barcode/EAN & name search",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = colors.primaryButtonBg,
                modifier = Modifier
                    .weight(1.25f)
                    .clip(RoundedCornerShape(100.dp))
                    .clickable(onClick = onOpenScanToSelect)
                    .testTag("home_scan_to_select_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.product_scan_to_select),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = PureWhite,
                        maxLines = 1
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(100.dp),
                color = colors.secondarySurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(100.dp))
                    .clickable(onClick = onOpenProductFinder)
                    .testTag("home_product_finder_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Search",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAccessTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors

    Premium3DCard(
        modifier = modifier,
        cornerRadius = 16.dp,
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
        onClick = onClick,
        testTag = testTag
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = colors.accentSoft,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = colors.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SmartDetectorsHomeCard(onOpen: () -> Unit) {
    val colors = QrSwiftTokens.colors
    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 6.dp,
        contentPadding = PaddingValues(16.dp),
        onClick = onOpen,
        testTag = "home_smart_detectors_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(FeatureSkyEnd, FeatureVioletStart)))
            ) {
                Icon(
                    imageVector = Icons.Outlined.CenterFocusStrong,
                    contentDescription = stringResource(R.string.smart_detectors_title),
                    tint = PureWhite,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.smart_detectors_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.smart_detectors_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GenerateContainerHomeCard(onOpen: () -> Unit) {
    val colors = QrSwiftTokens.colors
    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 6.dp,
        contentPadding = PaddingValues(16.dp),
        onClick = onOpen,
        testTag = "home_generate_container_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(FeatureVioletStart, FeatureSkyEnd)))
            ) {
                Icon(
                    imageVector = Icons.Outlined.QrCode2,
                    contentDescription = stringResource(R.string.generate_container_title),
                    tint = PureWhite,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.generate_container_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.generate_container_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The six main tools as a 3 x 2 grid of soft tiles, as in the design mockup. */
@Composable
private fun HomeFeatureGrid(
    onContainer: () -> Unit,
    onDetectors: () -> Unit,
    onFinder: () -> Unit,
    onScan: () -> Unit,
    onBulk: () -> Unit,
    onHistory: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    data class Tile(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val tag: String, val onClick: () -> Unit)
    val tiles = listOf(
        Tile("Container", Icons.Outlined.Inventory2, "home_generate_container_card", onContainer),
        Tile("Detectors", Icons.Outlined.CenterFocusWeak, "home_smart_detectors_card", onDetectors),
        Tile("Finder", Icons.Outlined.Search, "home_tile_finder", onFinder),
        Tile("Scan", Icons.Outlined.QrCodeScanner, "home_tile_scan", onScan),
        Tile("Bulk", Icons.Outlined.GridView, "home_tile_bulk", onBulk),
        Tile("History", Icons.Outlined.History, "home_tile_history", onHistory)
    )
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(3).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { t ->
                    Premium3DCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 20.dp,
                        contentPadding = PaddingValues(vertical = 18.dp, horizontal = 6.dp),
                        onClick = t.onClick,
                        testTag = t.tag
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(t.icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(32.dp))
                            Text(t.label, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
