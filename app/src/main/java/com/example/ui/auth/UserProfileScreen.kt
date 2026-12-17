package com.example.ui.auth

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.auth.AuthUser
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.components.swiftTextFieldColors
import com.example.ui.theme.FeatureSkyStart
import com.example.ui.theme.FeatureVioletEnd
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.ThemeCustomization

@Composable
fun UserProfileScreen(
    user: AuthUser,
    authState: AuthUiState,
    themeCustomization: ThemeCustomization,
    onBack: () -> Unit,
    onUpdateDisplayName: (String) -> Unit,
    onOpenBulk: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenGoogleSheets: () -> Unit,
    onOpenCustomizeThemes: () -> Unit,
    onOpenProductFinder: () -> Unit,
    onOpenWebsiteStudio: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    var isEditingName by remember { mutableStateOf(false) }
    var editedName by remember(user.displayName) { mutableStateOf(user.displayName) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("user_profile_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Premium3DIconButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onBack,
                    containerColor = colors.elevatedSurface,
                    testTag = "profile_back_button"
                )
                Text(
                    text = stringResource(R.string.profile_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.size(44.dp))
            }

            // Profile Identity Card
            Premium3DCard(
                cornerRadius = 24.dp,
                elevation = 8.dp,
                contentPadding = PaddingValues(20.dp),
                testTag = "profile_identity_card"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val initials = remember(user.displayName) {
                        user.displayName.split(" ")
                            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                            .take(2)
                            .joinToString("")
                            .ifEmpty { "QR" }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(FeatureSkyStart, FeatureVioletEnd)))
                    ) {
                        if (!user.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = user.photoUrl,
                                contentDescription = user.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        } else {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("profile_display_name")
                        )
                        if (!user.email.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = user.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("profile_email")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        StatusPillBadge(
                            text = "All Features Unlocked",
                            containerColor = colors.successSoft,
                            contentColor = colors.successOnSoft,
                            borderColor = colors.success.copy(alpha = 0.3f),
                            icon = Icons.Outlined.VerifiedUser
                        )
                    }

                    Premium3DIconButton(
                        icon = Icons.Outlined.Edit,
                        contentDescription = "Edit display name",
                        onClick = { isEditingName = !isEditingName },
                        containerColor = colors.secondarySurface,
                        testTag = "profile_edit_name_button"
                    )
                }

                if (isEditingName) {
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = { if (it.length <= 80) editedName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        colors = swiftTextFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Premium3DButton(
                            text = stringResource(R.string.action_cancel),
                            onClick = {
                                editedName = user.displayName
                                isEditingName = false
                            },
                            style = Premium3DButtonStyle.SECONDARY,
                            modifier = Modifier.weight(1f)
                        )
                        Premium3DButton(
                            text = "Save",
                            onClick = {
                                onUpdateDisplayName(editedName)
                                isEditingName = false
                            },
                            style = Premium3DButtonStyle.PRIMARY,
                            icon = Icons.Outlined.Check,
                            enabled = editedName.isNotBlank() && !authState.isLoading,
                            modifier = Modifier.weight(1f),
                            testTag = "profile_save_name_button"
                        )
                    }
                }

                if (!authState.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.destructiveSoft,
                        border = BorderStroke(1.dp, colors.destructive.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.destructiveOnSoft,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else if (!authState.statusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentSoft,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accentOnSoft,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Unlocked Account Features Shortcuts
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Unlocked Account Features",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))

                ProfileFeatureRow(
                    icon = Icons.Outlined.GridView,
                    title = "Bulk QR Generation",
                    subtitle = "Generate 500+ QR codes, ZIP & PDF batches",
                    onClick = onOpenBulk,
                    testTag = "profile_shortcut_bulk"
                )
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 6.dp))
                ProfileFeatureRow(
                    icon = Icons.Outlined.ImportExport,
                    title = "Import & Export QR Data",
                    subtitle = "CSV, Excel (.xlsx), PDF, PNG & Google Sheets",
                    onClick = onOpenImportExport,
                    testTag = "profile_shortcut_import_export"
                )
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 6.dp))
                ProfileFeatureRow(
                    icon = Icons.Outlined.TableChart,
                    title = stringResource(R.string.profile_shortcut_sheets_title),
                    subtitle = stringResource(R.string.profile_shortcut_sheets_subtitle),
                    onClick = onOpenGoogleSheets,
                    testTag = "profile_shortcut_google_sheets"
                )
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 6.dp))
                ProfileFeatureRow(
                    icon = Icons.Outlined.Palette,
                    title = "Customize Themes",
                    subtitle = "${themeCustomization.accentScheme.displayName} • ${themeCustomization.interfaceStyle.displayName}",
                    onClick = onOpenCustomizeThemes,
                    testTag = "profile_shortcut_themes"
                )
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 6.dp))
                ProfileFeatureRow(
                    icon = Icons.Outlined.CenterFocusStrong,
                    title = "Product Finder",
                    subtitle = "Barcode, name & Scan to Select visual search",
                    onClick = onOpenProductFinder,
                    testTag = "profile_shortcut_product_finder"
                )
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 6.dp))
                ProfileFeatureRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = stringResource(R.string.profile_shortcut_website_studio_title),
                    subtitle = stringResource(R.string.profile_shortcut_website_studio_subtitle),
                    onClick = onOpenWebsiteStudio,
                    testTag = "profile_shortcut_website_studio"
                )
            }

            // Privacy Notice
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.secondarySurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Only your profile and theme preferences sync to your account. Personal QR history stays strictly on your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            // Account Actions: Sign Out & Delete Account
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Account Security",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Premium3DButton(
                    text = stringResource(R.string.profile_sign_out),
                    onClick = onSignOut,
                    style = Premium3DButtonStyle.SECONDARY,
                    icon = Icons.AutoMirrored.Outlined.Logout,
                    enabled = !authState.isLoading && !authState.isDeletingAccount,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "profile_sign_out_button"
                )
                Spacer(modifier = Modifier.height(10.dp))
                Premium3DButton(
                    text = if (authState.isDeletingAccount) "Deleting Account…" else stringResource(R.string.profile_delete_account),
                    onClick = { showDeleteConfirmDialog = true },
                    style = Premium3DButtonStyle.DESTRUCTIVE,
                    icon = Icons.Outlined.DeleteForever,
                    enabled = !authState.isLoading && !authState.isDeletingAccount,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "profile_delete_account_button"
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = colors.elevatedSurface,
            title = {
                Text(
                    text = stringResource(R.string.profile_delete_confirm_title),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.profile_delete_confirm_body),
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteAccount()
                    },
                    modifier = Modifier.testTag("profile_delete_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = colors.destructive,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun ProfileFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = QrSwiftTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = colors.accentSoft,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textMuted
        )
    }
}
