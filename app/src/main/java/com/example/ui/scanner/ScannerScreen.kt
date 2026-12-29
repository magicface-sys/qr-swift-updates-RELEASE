package com.example.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.HistorySource
import com.example.domain.qr.QrCodeEngine
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconBadge
import com.example.ui.components.QrResultSheet
import com.example.ui.components.SwiftTopHeader
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.theme.PrimaryButtonBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    viewModel: ScannerViewModel,
    qrEngine: QrCodeEngine,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    onLoadInGenerator: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    scanMode: com.example.domain.qr.ScanMode = com.example.domain.qr.ScanMode.DEFAULT,
    onScanModeChange: (com.example.domain.qr.ScanMode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    // Zero-permission Android Photo Picker for Gallery QR scanning
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.decodeGalleryImage(context, uri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.setFlashOff()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            onShowMessage(msg)
            viewModel.consumeSnackbar()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
    ) {
        SwiftTopHeader(
            title = stringResource(R.string.scanner_title),
            subtitle = stringResource(R.string.scanner_subtitle),
            onOpenSettings = onOpenSettings
        )
        HorizontalDivider(color = colors.border.copy(alpha = 0.45f))

        // Scan settings live here, on the Scan screen: what to read. Saved on this phone.
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Read:", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            com.example.domain.qr.ScanMode.entries.forEach { m ->
                val on = m == scanMode
                Surface(
                    onClick = { onScanModeChange(m) },
                    shape = RoundedCornerShape(50),
                    color = if (on) colors.accent else colors.accentSoft,
                    modifier = Modifier.testTag("scan_mode_${m.name.lowercase()}")
                ) {
                    Text(
                        m.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (on) colors.primaryButtonText else colors.accentOnSoft,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            if (hasCameraPermission) {
                val isScanPaused = uiState.activeResult != null || uiState.isDecodingGallery

                // Clean dark camera viewport — NEVER apply 3D transforms to PreviewView
                LiveCameraScannerViewport(
                    qrEngine = qrEngine,
                    isFlashEnabled = uiState.isFlashEnabled,
                    isPaused = isScanPaused,
                    onFlashAvailability = viewModel::onFlashUnitAvailabilityChanged,
                    onQrDetected = viewModel::onCameraQrDetected,
                    onCameraError = { onShowMessage(it) },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(22.dp))
                        .testTag("camera_preview_container")
                )

                // Sharp scan frame with subtle blue scanning indicator
                ScannerViewfinderOverlay(
                    accentColor = colors.secondaryAccent,
                    isScanning = !isScanPaused,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(22.dp))
                )

                // Top bar: scanning instruction pill + accessible close button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.size(48.dp))

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = Color(0xCC0E1117),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = stringResource(R.string.scanner_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = onClose)
                            .testTag("scanner_close_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xCC0E1117),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = PureWhite,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Duplicate scan notice pill
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.duplicateSuppressedNotice && uiState.activeResult == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 86.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = PrimaryButtonBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .clickable { viewModel.reopenLastDetected() }
                            .testTag("duplicate_notice_pill")
                    ) {
                        Text(
                            text = stringResource(R.string.scanner_duplicate_notice),
                            style = MaterialTheme.typography.labelMedium,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp)
                        )
                    }
                }

                // Bottom floating controls: Gallery + Flash
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp, start = 16.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScannerFloatingControl(
                        icon = Icons.Outlined.PhotoLibrary,
                        label = stringResource(R.string.scanner_gallery),
                        active = false,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        testTag = "scanner_gallery_button"
                    )

                    ScannerFloatingControl(
                        icon = if (uiState.isFlashEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                        label = stringResource(
                            if (uiState.isFlashEnabled) R.string.scanner_flash_on else R.string.scanner_flash_off
                        ),
                        active = uiState.isFlashEnabled,
                        enabled = uiState.hasFlashUnit,
                        onClick = viewModel::toggleFlash,
                        testTag = "scanner_flash_button"
                    )
                }
            } else {
                // Scrollable Premium 3D Camera Permission + Gallery Scanner cards
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Premium3DCard(
                        cornerRadius = 22.dp,
                        elevation = 7.dp,
                        contentPadding = PaddingValues(22.dp),
                        testTag = "camera_permission_card"
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Premium3DIconBadge(
                                icon = Icons.Outlined.CameraAlt,
                                contentDescription = null,
                                size = 60.dp,
                                iconSize = 28.dp,
                                prominent = true
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.scanner_permission_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.scanner_permission_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Premium3DButton(
                            text = stringResource(R.string.scanner_permission_grant),
                            icon = Icons.Outlined.CameraAlt,
                            style = Premium3DButtonStyle.PRIMARY,
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            testTag = "grant_camera_permission_button",
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (permissionRequestedOnce) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Premium3DButton(
                                text = stringResource(R.string.scanner_permission_settings),
                                icon = Icons.Outlined.Settings,
                                style = Premium3DButtonStyle.SECONDARY,
                                onClick = { AndroidIntentHelper.openAppSettings(context) },
                                testTag = "open_camera_settings_button",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Premium3DButton(
                            text = "Scan from Gallery",
                            icon = Icons.Outlined.PhotoLibrary,
                            style = Premium3DButtonStyle.SECONDARY,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            testTag = "permission_fallback_gallery_button",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Gallery decoding overlay
            if (uiState.isDecodingGallery) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                color = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.scanner_decoding_gallery),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    val activeResult = uiState.activeResult
    if (activeResult != null) {
        val timeText = remember(activeResult.scannedAtMillis) {
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(activeResult.scannedAtMillis))
        }
        val sourceLabel = when (activeResult.source) {
            HistorySource.SCANNED_CAMERA -> "Camera Scan"
            HistorySource.SCANNED_GALLERY -> "Gallery Scan"
            HistorySource.GENERATED -> "Generated"
        }
        QrResultSheet(
            content = activeResult.content,
            sourceLabel = sourceLabel,
            timestampLabel = timeText,
            onDismiss = viewModel::dismissResult,
            onLoadInGenerator = onLoadInGenerator,
            onFeedbackMessage = onShowMessage
        )
    }
}

@Composable
private fun ScannerFloatingControl(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    val colors = QrSwiftTokens.colors
    val contentTint = when {
        !enabled -> PureWhite.copy(alpha = 0.5f)
        active -> colors.obsidianDeep
        else -> PureWhite
    }
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = when {
            !enabled -> colors.obsidianDeep.copy(alpha = 0.65f)
            active -> colors.amberAccent
            else -> colors.obsidianSurface.copy(alpha = 0.88f)
        },
        border = BorderStroke(
            1.dp,
            if (active) colors.amberGlow else PureWhite.copy(alpha = 0.22f)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentTint
            )
        }
    }
}

@Composable
private fun LiveCameraScannerViewport(
    qrEngine: QrCodeEngine,
    isFlashEnabled: Boolean,
    isPaused: Boolean,
    onFlashAvailability: (Boolean) -> Unit,
    onQrDetected: (String) -> Unit,
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    val pausedRef = remember { mutableStateOf(isPaused) }
    pausedRef.value = isPaused

    LaunchedEffect(boundCamera, isFlashEnabled) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(isFlashEnabled)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var providerRef: ProcessCameraProvider? = null
        var disposed = false

        val listener = Runnable {
            if (disposed || analysisExecutor.isShutdown) return@Runnable
            try {
                val cameraProvider = cameraProviderFuture.get()
                if (disposed || analysisExecutor.isShutdown) return@Runnable
                providerRef = cameraProvider

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    analyzeCameraFrame(
                        imageProxy = imageProxy,
                        isPaused = pausedRef.value,
                        qrEngine = qrEngine,
                        onDecoded = { decoded ->
                            mainExecutor.execute { onQrDetected(decoded) }
                        }
                    )
                }

                val cameraSelector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    imageAnalysis
                )
                boundCamera = camera
                onFlashAvailability(camera.cameraInfo.hasFlashUnit())
            } catch (e: Exception) {
                onCameraError("Camera unavailable on this device: ${e.message ?: "unknown error"}")
            }
        }

        cameraProviderFuture.addListener(listener, mainExecutor)

        onDispose {
            disposed = true
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            runCatching { providerRef?.unbindAll() }
            boundCamera = null
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

private fun analyzeCameraFrame(
    imageProxy: ImageProxy,
    isPaused: Boolean,
    qrEngine: QrCodeEngine,
    onDecoded: (String) -> Unit
) {
    try {
        if (isPaused) return
        val yPlane = imageProxy.planes.firstOrNull() ?: return
        val width = imageProxy.width
        val height = imageProxy.height
        val rowStride = yPlane.rowStride
        val buffer = yPlane.buffer
        buffer.rewind()

        val yBytes = if (rowStride == width && buffer.remaining() >= width * height) {
            ByteArray(width * height).also { buffer.get(it) }
        } else {
            val tight = ByteArray(width * height)
            val rowBuffer = ByteArray(rowStride)
            for (row in 0 until height) {
                val remaining = buffer.remaining()
                if (remaining <= 0) break
                val toRead = minOf(rowStride, remaining)
                buffer.get(rowBuffer, 0, toRead)
                System.arraycopy(rowBuffer, 0, tight, row * width, minOf(width, toRead))
            }
            tight
        }

        val decoded = qrEngine.decodeFromYuv(yBytes, width, height)
        if (!decoded.isNullOrEmpty()) {
            onDecoded(decoded)
        }
    } finally {
        imageProxy.close()
    }
}

@Composable
private fun ScannerViewfinderOverlay(
    accentColor: Color,
    isScanning: Boolean,
    modifier: Modifier = Modifier
) {
    val scanLineProgress = if (isScanning) {
        val transition = rememberInfiniteTransition(label = "scan_line_transition")
        transition.animateFloat(
            initialValue = 0.08f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scan_line_progress"
        ).value
    } else {
        0.5f
    }

    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val frameSize = minOf(size.width, size.height) * 0.64f
        val left = (size.width - frameSize) / 2f
        val top = (size.height - frameSize) / 2f
        val rect = Rect(left, top, left + frameSize, top + frameSize)
        val cornerRadius = 22.dp.toPx()

        drawRect(color = Color.Black.copy(alpha = 0.45f))

        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(rect.left, rect.top),
            size = androidx.compose.ui.geometry.Size(rect.width, rect.height),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            blendMode = BlendMode.Clear
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.3f),
            topLeft = Offset(rect.left, rect.top),
            size = androidx.compose.ui.geometry.Size(rect.width, rect.height),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = 1.dp.toPx())
        )

        // Subtle blue scanning line indicator inside the clear viewfinder box
        if (isScanning) {
            val lineY = rect.top + rect.height * scanLineProgress
            val lineInset = 14.dp.toPx()
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentColor.copy(alpha = 0.85f),
                        Color.Transparent
                    ),
                    startX = rect.left + lineInset,
                    endX = rect.right - lineInset
                ),
                start = Offset(rect.left + lineInset, lineY),
                end = Offset(rect.right - lineInset, lineY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        val bracketLen = 28.dp.toPx()
        val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        val inset = 2.dp.toPx()

        drawPath(
            Path().apply {
                moveTo(rect.left - inset, rect.top + bracketLen)
                lineTo(rect.left - inset, rect.top + cornerRadius * 0.45f)
                quadraticTo(rect.left - inset, rect.top - inset, rect.left + cornerRadius * 0.45f, rect.top - inset)
                lineTo(rect.left + bracketLen, rect.top - inset)
            },
            color = accentColor,
            style = stroke
        )
        drawPath(
            Path().apply {
                moveTo(rect.right - bracketLen, rect.top - inset)
                lineTo(rect.right - cornerRadius * 0.45f, rect.top - inset)
                quadraticTo(rect.right + inset, rect.top - inset, rect.right + inset, rect.top + cornerRadius * 0.45f)
                lineTo(rect.right + inset, rect.top + bracketLen)
            },
            color = accentColor,
            style = stroke
        )
        drawPath(
            Path().apply {
                moveTo(rect.left - inset, rect.bottom - bracketLen)
                lineTo(rect.left - inset, rect.bottom - cornerRadius * 0.45f)
                quadraticTo(rect.left - inset, rect.bottom + inset, rect.left + cornerRadius * 0.45f, rect.bottom + inset)
                lineTo(rect.left + bracketLen, rect.bottom + inset)
            },
            color = accentColor,
            style = stroke
        )
        drawPath(
            Path().apply {
                moveTo(rect.right - bracketLen, rect.bottom + inset)
                lineTo(rect.right - cornerRadius * 0.45f, rect.bottom + inset)
                quadraticTo(rect.right + inset, rect.bottom + inset, rect.right + inset, rect.bottom - cornerRadius * 0.45f)
                lineTo(rect.right + inset, rect.bottom - bracketLen)
            },
            color = accentColor,
            style = stroke
        )
    }
}
