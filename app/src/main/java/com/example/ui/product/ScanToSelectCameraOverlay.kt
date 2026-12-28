package com.example.ui.product

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.R
import com.example.domain.product.MlKitProductAnalyzer
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconBadge
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.theme.FeatureSkyStart
import com.example.ui.theme.HeroGradientEnd
import com.example.ui.theme.HeroGradientStart
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftTokens
import java.util.concurrent.Executors

private const val TAG = "ScanToSelectCamera"

/**
 * Full-screen CameraX product capture overlay for Scan to Select.
 * Captures strictly in-memory via ImageCapture.OnImageCapturedCallback so photos are never
 * stored unnecessarily on disk. Keeps QR Scanner completely separate and unaffected.
 */
@Composable
fun ScanToSelectCameraOverlay(
    onImageCaptured: (Bitmap) -> Unit,
    onGallerySelected: (android.net.Uri) -> Unit,
    onDismiss: () -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }
    var isFlashEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    BackHandler(onBack = onDismiss)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onGallerySelected(uri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                isFlashEnabled = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            captureExecutor.shutdown()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .testTag("product_camera_overlay")
    ) {
        if (hasCameraPermission) {
            ProductCaptureCameraViewport(
                isFlashEnabled = isFlashEnabled,
                onFlashAvailability = { hasFlashUnit = it },
                onImageCaptureReady = { imageCaptureRef = it },
                onCameraError = onError,
                modifier = Modifier.fillMaxSize()
            )

            LensStyleViewfinderOverlay(
                modifier = Modifier.fillMaxSize()
            )

            // Top bar: title badge + close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = Color(0xCC202B37),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                ) {
                    Text(
                        text = "Point at any product, label or barcode",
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
                        .clickable(onClick = onDismiss)
                        .testTag("product_camera_close_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC202B37),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.26f)),
                        modifier = Modifier.size(42.dp)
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

            // Bottom camera controls: Gallery | Capture Shutter | Flash
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 26.dp)
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraRoundPillControl(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = "Gallery",
                    active = false,
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    testTag = "product_camera_gallery_button"
                )

                // Prominent Solar Amber & Obsidian shutter capture button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    com.example.ui.theme.SolarAmberTop,
                                    com.example.ui.theme.SolarAmber
                                )
                            )
                        )
                        .clickable(enabled = !isCapturing) {
                            val capture = imageCaptureRef
                            if (capture == null) {
                                onError("Camera is still initializing. Please try again.")
                                return@clickable
                            }
                            isCapturing = true
                            val mainExecutor = ContextCompat.getMainExecutor(context)
                            capture.takePicture(
                                captureExecutor,
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val bmp = try {
                                            runCatching {
                                                val raw = image.toBitmap()
                                                val rotation = image.imageInfo.rotationDegrees
                                                val oriented = if (rotation != 0) {
                                                    val m = Matrix().apply { postRotate(rotation.toFloat()) }
                                                    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                                                        if (it !== raw) raw.recycle()
                                                    }
                                                } else raw
                                                MlKitProductAnalyzer.scaleBitmapIfNeeded(oriented, 1280)
                                            }.onFailure { e ->
                                                Log.e(TAG, "Failed to convert captured frame", e)
                                            }.getOrNull()
                                        } finally {
                                            image.close()
                                        }

                                        mainExecutor.execute {
                                            isCapturing = false
                                            if (bmp != null) {
                                                onImageCaptured(bmp)
                                            } else {
                                                onError("Could not capture photo. Please try again.")
                                            }
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        Log.e(TAG, "CameraX ImageCapture failed", exception)
                                        mainExecutor.execute {
                                            isCapturing = false
                                            onError("Capture failed: ${exception.localizedMessage ?: "unknown error"}")
                                        }
                                    }
                                }
                            )
                        }
                        .testTag("product_camera_capture_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PureWhite,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isCapturing) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.5.dp,
                                    color = HeroGradientStart,
                                    modifier = Modifier.size(24.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CameraAlt,
                                    contentDescription = stringResource(R.string.product_capture_action),
                                    tint = Color(0xFF14192E),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                CameraRoundPillControl(
                    icon = if (isFlashEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                    label = if (isFlashEnabled) "Flash On" else "Flash",
                    active = isFlashEnabled,
                    enabled = hasFlashUnit,
                    onClick = { isFlashEnabled = !isFlashEnabled },
                    testTag = "product_camera_flash_button"
                )
            }
        } else {
            // Permission request card with zero-permission Gallery Photo Picker fallback
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                            .testTag("product_camera_close_button")
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Premium3DCard(
                    cornerRadius = 22.dp,
                    elevation = 7.dp,
                    contentPadding = PaddingValues(22.dp),
                    testTag = "product_camera_permission_card"
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Premium3DIconBadge(
                            icon = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            size = 62.dp,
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
                        text = stringResource(R.string.product_permission_body),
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
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        testTag = "product_grant_camera_button",
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (permissionRequestedOnce) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Premium3DButton(
                            text = stringResource(R.string.scanner_permission_settings),
                            icon = Icons.Outlined.Settings,
                            style = Premium3DButtonStyle.SECONDARY,
                            onClick = { AndroidIntentHelper.openAppSettings(context) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Premium3DButton(
                        text = stringResource(R.string.product_gallery_search),
                        icon = Icons.Outlined.PhotoLibrary,
                        style = Premium3DButtonStyle.SECONDARY,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        testTag = "product_permission_gallery_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun CameraRoundPillControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = when {
            !enabled -> Color(0x770B0F19)
            active -> com.example.ui.theme.SolarAmber
            else -> Color(0xCC202B37)
        },
        border = BorderStroke(
            1.dp,
            if (active) com.example.ui.theme.SolarAmberGlow else PureWhite.copy(alpha = 0.24f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(100.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val contentTint = when {
                !enabled -> PureWhite.copy(alpha = 0.5f)
                active -> com.example.ui.theme.ObsidianDeep
                else -> PureWhite
            }
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentTint
            )
        }
    }
}

@Composable
private fun ProductCaptureCameraViewport(
    isFlashEnabled: Boolean,
    onFlashAvailability: (Boolean) -> Unit,
    onImageCaptureReady: (ImageCapture) -> Unit,
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(boundCamera, isFlashEnabled) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(isFlashEnabled)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var providerRef: ProcessCameraProvider? = null
        var disposed = false

        val listener = Runnable {
            if (disposed) return@Runnable
            try {
                val cameraProvider = providerFuture.get()
                if (disposed) return@Runnable
                providerRef = cameraProvider

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                val selector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageCapture
                )
                boundCamera = camera
                onFlashAvailability(camera.cameraInfo.hasFlashUnit())
                onImageCaptureReady(imageCapture)
            } catch (e: Exception) {
                onCameraError("Camera unavailable on this device: ${e.message ?: "unknown error"}")
            }
        }

        providerFuture.addListener(listener, mainExecutor)

        onDispose {
            disposed = true
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            runCatching { providerRef?.unbindAll() }
            boundCamera = null
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun LensStyleViewfinderOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "lens_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lens_pulse_alpha"
    )

    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val frameW = size.width * 0.78f
        val frameH = minOf(size.height * 0.46f, frameW * 1.15f)
        val left = (size.width - frameW) / 2f
        val top = (size.height - frameH) / 2f
        val rect = Rect(left, top, left + frameW, top + frameH)
        val radius = 26.dp.toPx()

        drawRect(color = Color.Black.copy(alpha = 0.48f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            cornerRadius = CornerRadius(radius, radius),
            blendMode = BlendMode.Clear
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = 1.dp.toPx())
        )

        val cornerLen = 34.dp.toPx()
        val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        val accentBrush = Brush.linearGradient(
            colors = listOf(
                com.example.ui.theme.SolarAmberTop.copy(alpha = pulse),
                com.example.ui.theme.SolarAmber.copy(alpha = pulse)
            )
        )

        // Four Lens-style rounded focus corners
        drawPath(
            Path().apply {
                moveTo(rect.left, rect.top + cornerLen)
                lineTo(rect.left, rect.top + radius * 0.5f)
                quadraticTo(rect.left, rect.top, rect.left + radius * 0.5f, rect.top)
                lineTo(rect.left + cornerLen, rect.top)
            },
            brush = accentBrush,
            style = stroke
        )
        drawPath(
            Path().apply {
                moveTo(rect.right - cornerLen, rect.top)
                lineTo(rect.right - radius * 0.5f, rect.top)
                quadraticTo(rect.right, rect.top, rect.right, rect.top + radius * 0.5f)
                lineTo(rect.right, rect.top + cornerLen)
            },
            brush = accentBrush,
            style = stroke
        )
        drawPath(
            Path().apply {
                moveTo(rect.left, rect.bottom - cornerLen)
                lineTo(rect.left, rect.bottom - radius * 0.5f)
                quadraticTo(rect.left, rect.bottom, rect.left + radius * 0.5f, rect.bottom)
                lineTo(rect.left + cornerLen, rect.bottom)
            },
            brush = accentBrush,
            style = stroke
        )
        drawPath(
            Path().apply {
                moveTo(rect.right - cornerLen, rect.bottom)
                lineTo(rect.right - radius * 0.5f, rect.bottom)
                quadraticTo(rect.right, rect.bottom, rect.right, rect.bottom - radius * 0.5f)
                lineTo(rect.right, rect.bottom - cornerLen)
            },
            brush = accentBrush,
            style = stroke
        )
    }
}
