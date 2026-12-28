package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.auth.PendingFeatureIntent
import com.example.data.auth.ProtectedFeature
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.theme.FeatureSkyStart
import com.example.ui.theme.FeatureVioletEnd
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftTokens

@Composable
fun AuthGateScreen(
    authState: AuthUiState,
    pendingIntent: PendingFeatureIntent?,
    onGoogleSignIn: (Activity) -> Unit,
    onContinueAsGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val feature = pendingIntent?.feature

    BackHandler(onBack = onContinueAsGuest)

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("auth_gate_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar with Back / Continue as Guest
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Premium3DIconButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.auth_continue_guest),
                    onClick = onContinueAsGuest,
                    containerColor = colors.elevatedSurface,
                    testTag = "auth_back_button"
                )

                StatusPillBadge(
                    text = stringResource(R.string.auth_account_required_badge),
                    containerColor = colors.accentSoft,
                    contentColor = colors.accentOnSoft,
                    borderColor = colors.accent.copy(alpha = 0.35f),
                    icon = Icons.Outlined.Lock
                )

                Spacer(modifier = Modifier.size(44.dp))
            }

            // Hero Lock / Feature Card
            Premium3DCard(
                cornerRadius = 24.dp,
                elevation = 8.dp,
                contentPadding = PaddingValues(22.dp),
                testTag = "auth_gate_hero_card"
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.obsidianSurface,
                        border = BorderStroke(1.2.dp, colors.amberGlow.copy(alpha = 0.45f)),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = feature?.let { iconForFeature(it) } ?: Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = colors.amberAccent,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (feature != null) {
                            "Sign in to use ${feature.title}"
                        } else {
                            stringResource(R.string.auth_welcome_title)
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("auth_gate_title")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = feature?.benefitSummary
                            ?: stringResource(R.string.auth_welcome_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    if (authState.isLoading) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = colors.accent,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.auth_signing_in),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                        }
                    } else {
                        Premium3DButton(
                            text = stringResource(R.string.auth_sign_in_google),
                            onClick = {
                                val activity = context.findActivity()
                                if (activity != null) {
                                    onGoogleSignIn(activity)
                                }
                            },
                            style = Premium3DButtonStyle.PRIMARY,
                            icon = Icons.Outlined.VerifiedUser,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "auth_google_sign_in_button"
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Premium3DButton(
                        text = stringResource(R.string.auth_continue_guest),
                        onClick = onContinueAsGuest,
                        style = Premium3DButtonStyle.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "auth_continue_guest_button"
                    )

                    if (!authState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.destructiveSoft,
                            border = BorderStroke(1.dp, colors.destructive.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_error_banner")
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
            }

            // What Sign-In Unlocks Card
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(18.dp)
            ) {
                Text(
                    text = stringResource(R.string.auth_unlocks_heading),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                ProtectedFeature.entries.forEachIndexed { idx, item ->
                    val highlighted = item == feature
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (highlighted) colors.accentSoft.copy(alpha = 0.65f) else colors.elevatedSurface
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (highlighted) colors.accent else colors.secondarySurface,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = iconForFeature(item),
                                    contentDescription = null,
                                    tint = if (highlighted) PureWhite else colors.accent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    if (idx < ProtectedFeature.entries.lastIndex) {
                        HorizontalDivider(
                            color = colors.border,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }

            // Guest Access & Privacy Assurance Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.successSoft,
                border = BorderStroke(1.dp, colors.success.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = colors.success,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.auth_guest_privacy_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.auth_guest_privacy_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private fun iconForFeature(feature: ProtectedFeature): ImageVector = when (feature) {
    ProtectedFeature.BULK_QR -> Icons.Outlined.GridView
    ProtectedFeature.IMPORT_EXPORT -> Icons.Outlined.ImportExport
    ProtectedFeature.CUSTOMIZE_THEMES -> Icons.Outlined.Palette
    ProtectedFeature.PRODUCT_FINDER -> Icons.Outlined.CenterFocusStrong
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
