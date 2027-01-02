package com.chronoccd.studio.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.get
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chronoccd.studio.data.LocationCaptureHelper
import com.chronoccd.studio.data.NostalgicDigicamCatalog
import com.chronoccd.studio.isp.DigicamAgslShader
import com.chronoccd.studio.ui.ChronoCCDUiState
import com.chronoccd.studio.ui.ChronoCCDViewModel
import com.chronoccd.studio.ui.components.AdjacentModePeekStrip
import com.chronoccd.studio.ui.components.CameraLookPill
import com.chronoccd.studio.ui.components.ExpressiveHeroActionButton
import com.chronoccd.studio.ui.components.ExpressiveSideActionTile
import com.chronoccd.studio.ui.components.ExpressiveTimestampPill
import com.chronoccd.studio.ui.components.ResolutionModeToggleBadge
import com.chronoccd.studio.ui.components.ViewfinderQuartzTimestampOverlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class AfReticleState { FOCUSING, LOCKED, FAILED }

private data class AfReticleUi(
    val position: Offset,
    val state: AfReticleState,
    val seq: Long
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CameraScreen(
    uiState: ChronoCCDUiState,
    contentPadding: PaddingValues,
    captureDecodeExecutor: Executor,
    onSwipeNextLook: () -> Unit,
    onSwipePrevLook: () -> Unit,
    onToggleXenonFlash: () -> Unit,
    onToggleTimestamp: () -> Unit,
    onCycleTimestampFormat: () -> Unit,
    onToggleCameraLens: () -> Unit,
    onSetZoom: (Float) -> Unit,
    onCapturePhoto: (Bitmap?, String, Boolean) -> Unit,
    onPickGalleryUri: (android.net.Uri) -> Unit,
    onOpenEditor: () -> Unit,
    modifier: Modifier = Modifier,
    onCaptureError: (String) -> Unit = {},
    onToggleFullSensorResolution: () -> Unit = {},
    volumeShutterSeq: Long = 0L,
    onFrontScreenFlashVisibleChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val motion = motionScheme
    val density = LocalDensity.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(LocationCaptureHelper.hasLocationPermission(context))
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (Manifest.permission.CAMERA in grants) {
            hasCameraPermission = grants[Manifest.permission.CAMERA] == true
        }
        hasLocationPermission = LocationCaptureHelper.hasLocationPermission(context)
    }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("chronoccd_prefs", Context.MODE_PRIVATE)
        val locationAsked = prefs.getBoolean("location_permission_asked", false)
        val toRequest = buildList {
            if (!hasCameraPermission) {
                add(Manifest.permission.CAMERA)
            }
            if (!hasLocationPermission && !locationAsked) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        if (toRequest.isNotEmpty()) {
            if (Manifest.permission.ACCESS_FINE_LOCATION in toRequest) {
                prefs.edit { putBoolean("location_permission_asked", true) }
            }
            permissionsLauncher.launch(toRequest.toTypedArray())
        }
    }

    val latestXenonFlashEnabled by rememberUpdatedState(uiState.ispTuning.xenonFlashEnabled)

    DisposableEffect(context, lifecycleOwner, hasLocationPermission) {
        if (!hasLocationPermission) {
            LocationCaptureHelper.clearCachedFix()
            return@DisposableEffect onDispose {}
        }
        var stopLocationUpdates: (() -> Unit)? = null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (stopLocationUpdates == null) {
                        stopLocationUpdates = LocationCaptureHelper.startActiveUpdates(context)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    stopLocationUpdates?.invoke()
                    stopLocationUpdates = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopLocationUpdates?.invoke()
            stopLocationUpdates = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickGalleryUri(uri)
        }
    }

    var viewfinderSize by remember { mutableStateOf(IntSize(1080, 1440)) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraControlRef by remember { mutableStateOf<androidx.camera.core.CameraControl?>(null) }
    var cameraInfoRef by remember { mutableStateOf<CameraInfo?>(null) }
    var linearTonemapActive by remember { mutableStateOf(false) }
    var minZoomRatio by remember { mutableFloatStateOf(1.0f) }
    var maxZoomRatio by remember { mutableFloatStateOf(5.0f) }
    var isTakingPicture by remember { mutableStateOf(false) }
    var lastFlashCaptureDoneAtMs by remember { mutableLongStateOf(0L) }
    var flashMissStreak by remember { mutableIntStateOf(0) }
    var useTorchFlashFallback by remember { mutableStateOf(false) }

    // Tap-to-focus AF reticle & pinch-to-zoom state
    var afReticle by remember { mutableStateOf<AfReticleUi?>(null) }
    var afSeq by remember { mutableLongStateOf(0L) }
    var isPinchingZoom by remember { mutableStateOf(false) }

    val latestHasCameraPermission by rememberUpdatedState(hasCameraPermission)
    val latestDigitalZoom by rememberUpdatedState(uiState.digitalZoom)
    val latestMinZoom by rememberUpdatedState(minZoomRatio)
    val latestMaxZoom by rememberUpdatedState(maxZoomRatio)
    val latestIsFrontCamera by rememberUpdatedState(uiState.isFrontCamera)
    val latestLinearTonemapActive by rememberUpdatedState(linearTonemapActive)
    val latestCameraControl by rememberUpdatedState(cameraControlRef)
    val latestCameraInfo by rememberUpdatedState(cameraInfoRef)
    val latestImageCapture by rememberUpdatedState(imageCaptureRef)
    val latestPreviewView by rememberUpdatedState(previewViewRef)
    val latestOnSwipeNextLook by rememberUpdatedState(onSwipeNextLook)
    val latestOnSwipePrevLook by rememberUpdatedState(onSwipePrevLook)
    val latestOnSetZoom by rememberUpdatedState(onSetZoom)
    val latestOnCapturePhoto by rememberUpdatedState(onCapturePhoto)
    val latestOnCaptureError by rememberUpdatedState(onCaptureError)
    val latestOnFrontScreenFlashVisibleChanged by rememberUpdatedState(onFrontScreenFlashVisibleChanged)
    val latestPendingCapturesCount by rememberUpdatedState(uiState.pendingCapturesCount)

    LaunchedEffect(afReticle?.seq, afReticle?.state) {
        val current = afReticle ?: return@LaunchedEffect
        val timeoutMs = if (current.state == AfReticleState.FOCUSING) 3500L else 1400L
        delay(timeoutMs)
        if (afReticle?.seq == current.seq && afReticle?.state == current.state) {
            afReticle = null
        }
    }

    // Live smoothed accelerometer roll-angle horizon indicator (gated against flat-lay jitter)
    var rollAngleDeg by remember { mutableFloatStateOf(0f) }
    var isFlatLay by remember { mutableStateOf(false) }
    DisposableEffect(context, lifecycleOwner) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = if (sensorManager != null && accelerometer != null) {
            object : SensorEventListener {
                private var smoothedDeg = 0f
                override fun onSensorChanged(event: SensorEvent) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val inPlaneMag = hypot(ax.toDouble(), ay.toDouble()).toFloat()
                    if (inPlaneMag < 2.5f) {
                        isFlatLay = true
                        return
                    }
                    isFlatLay = false
                    val rawDeg = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                    var delta = rawDeg - smoothedDeg
                    while (delta > 180f) delta -= 360f
                    while (delta < -180f) delta += 360f
                    smoothedDeg += delta * 0.18f
                    val relativeToLevel = ((smoothedDeg + 45f) % 90f + 90f) % 90f - 45f
                    rollAngleDeg = relativeToLevel
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
        } else {
            null
        }
        var isSensorRegistered = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasCameraPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    hasLocationPermission = LocationCaptureHelper.hasLocationPermission(context)
                    if (!isSensorRegistered && sensorManager != null && accelerometer != null && listener != null) {
                        sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
                        isSensorRegistered = true
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (isSensorRegistered && listener != null) {
                        sensorManager?.unregisterListener(listener)
                        isSensorRegistered = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (isSensorRegistered && listener != null) {
                sensorManager?.unregisterListener(listener)
                isSensorRegistered = false
            }
        }
    }

    // Xenon flash screen burst state triggered on rear shutter press only
    var flashBurstVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isTakingPicture) {
        if (isTakingPicture && uiState.ispTuning.xenonFlashEnabled && !uiState.isFrontCamera) {
            flashBurstVisible = true
            delay(160)
            flashBurstVisible = false
        }
    }

    val flashAlpha by animateFloatAsState(
        targetValue = if (flashBurstVisible) 0.90f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "xenonBurstAlpha"
    )

    // Bind CameraX lifecycle with disposal guard, matching 4:3 preview selector, and zoom range clamp
    DisposableEffect(hasCameraPermission, uiState.isFrontCamera, previewViewRef) {
        var isDisposed = false
        var boundProvider: ProcessCameraProvider? = null
        flashMissStreak = 0
        useTorchFlashFallback = false
        afReticle = null
        val pv = previewViewRef
        if (hasCameraPermission && pv != null) {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            val executor = ContextCompat.getMainExecutor(context)
            val listener = Runnable {
                if (isDisposed) return@Runnable
                runCatching {
                    val provider = cameraProviderFuture.get()
                    if (isDisposed) return@runCatching
                    boundProvider = provider

                    val previewSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build()
                    // STEP 1: Never attach NOISE_REDUCTION_MODE / EDGE_MODE to Preview
                    val preview = Preview.Builder()
                        .setResolutionSelector(previewSelector)
                        .build()
                        .also {
                            it.surfaceProvider = pv.surfaceProvider
                        }
                    val highResSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                        .build()
                    val captureBuilder = ImageCapture.Builder()
                        .setResolutionSelector(highResSelector)
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setFlashMode(
                            if (uiState.ispTuning.xenonFlashEnabled && !uiState.isFrontCamera) {
                                ImageCapture.FLASH_MODE_ON
                            } else {
                                ImageCapture.FLASH_MODE_OFF
                            }
                        )
                    // STEP 1: Read CameraCharacteristics and attach available keys ONLY to ImageCapture
                    linearTonemapActive = configureImageCaptureWithCharacteristics(
                        context = context,
                        isFrontCamera = uiState.isFrontCamera,
                        captureBuilder = captureBuilder
                    )
                    val capture = captureBuilder.build()
                    imageCaptureRef = capture

                    val selector = if (uiState.isFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }

                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    cameraControlRef = camera.cameraControl
                    cameraInfoRef = camera.cameraInfo

                    val zoomState = camera.cameraInfo.zoomState.value
                    val minZ = (zoomState?.minZoomRatio ?: 1.0f).coerceAtLeast(0.5f)
                    val maxZ = (zoomState?.maxZoomRatio ?: 5.0f).coerceAtLeast(minZ)
                    minZoomRatio = minZ
                    maxZoomRatio = maxZ

                    val clampedZoom = uiState.digitalZoom.coerceIn(minZ, maxZ)
                    if (abs(clampedZoom - uiState.digitalZoom) > 0.01f) {
                        onSetZoom(clampedZoom)
                    }
                    camera.cameraControl.setZoomRatio(clampedZoom)
                    computeTargetExposureIndex(
                        camera.cameraInfo,
                        uiState.ispTuning.xenonFlashEnabled && !uiState.isFrontCamera
                    )?.let { evIndex ->
                        camera.cameraControl.setExposureCompensationIndex(evIndex)
                    }
                }.onFailure { err ->
                    Log.e("ChronoCCD_Step1", "CameraX bind failed: ${err.message}", err)
                    onCaptureError("Camera error: ${err.message ?: "unable to start viewfinder"}")
                }
            }
            cameraProviderFuture.addListener(listener, executor)
        }
        onDispose {
            isDisposed = true
            latestOnFrontScreenFlashVisibleChanged(false)
            runCatching { cameraControlRef?.enableTorch(false) }
            runCatching { boundProvider?.unbindAll() }
            imageCaptureRef = null
            cameraControlRef = null
            cameraInfoRef = null
        }
    }

    LaunchedEffect(uiState.digitalZoom, cameraControlRef, minZoomRatio, maxZoomRatio) {
        runCatching {
            cameraControlRef?.setZoomRatio(uiState.digitalZoom.coerceIn(minZoomRatio, maxZoomRatio))
        }
    }

    LaunchedEffect(
        uiState.ispTuning.xenonFlashEnabled,
        uiState.isFrontCamera,
        imageCaptureRef,
        cameraControlRef,
        cameraInfoRef
    ) {
        runCatching {
            val useHardwareFlash = uiState.ispTuning.xenonFlashEnabled && !uiState.isFrontCamera
            imageCaptureRef?.flashMode = if (useHardwareFlash) {
                ImageCapture.FLASH_MODE_ON
            } else {
                ImageCapture.FLASH_MODE_OFF
            }
            val info = cameraInfoRef
            val control = cameraControlRef
            if (info != null && control != null) {
                computeTargetExposureIndex(info, useHardwareFlash)?.let { evIndex ->
                    control.setExposureCompensationIndex(evIndex)
                }
            }
        }
    }

    val liveShaderEffect = remember(
        uiState.selectedPersona,
        uiState.ispTuning,
        viewfinderSize
    ) {
        DigicamAgslShader.createComposeRenderEffect(
            persona = uiState.selectedPersona,
            tuning = uiState.ispTuning,
            widthPx = viewfinderSize.width.toFloat(),
            heightPx = viewfinderSize.height.toFloat()
        )
    }

    val zoomStops = remember(minZoomRatio, maxZoomRatio) {
        buildList {
            if (minZoomRatio <= 0.75f) {
                val wide = if (minZoomRatio <= 0.55f) 0.5f else minZoomRatio
                add(wide to ".5")
            }
            add(1.0f.coerceIn(minZoomRatio, maxZoomRatio) to "1×")
            if (maxZoomRatio >= 2.0f) add(2.0f to "2")
            if (maxZoomRatio >= 5.0f) add(5.0f to "5")
            if (maxZoomRatio >= 10.0f) add(10.0f to "10")
        }
    }

    val currentIndex = NostalgicDigicamCatalog.indexOfFirst {
        it.id == uiState.selectedPersona.id
    }.coerceAtLeast(0)
    val prevPersona = NostalgicDigicamCatalog[(currentIndex - 1 + NostalgicDigicamCatalog.size) % NostalgicDigicamCatalog.size]
    val nextPersona = NostalgicDigicamCatalog[(currentIndex + 1) % NostalgicDigicamCatalog.size]

    val dragOffsetX = remember { Animatable(0f) }
    var swipeDirection by remember { mutableIntStateOf(1) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.surface)
            .padding(
                top = contentPadding.calculateTopPadding() + 4.dp,
                bottom = contentPadding.calculateBottomPadding() + 68.dp
            )
    ) {
        // 1. M3 Expressive Top Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "CCD",
                    style = typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    letterSpacing = 0.8.sp
                )

                ResolutionModeToggleBadge(
                    modeLabel = uiState.selectedPersona.megapixelLabel,
                    isFullSensorRes = uiState.ispTuning.useFullSensorResolution,
                    onToggle = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleFullSensorResolution()
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExpressiveTimestampPill(
                    timestampConfig = uiState.timestampConfig,
                    icon = Icons.Rounded.AccessTime,
                    onToggle = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleTimestamp()
                    },
                    onCycleFormat = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCycleTimestampFormat()
                    }
                )

                FilledTonalIconToggleButton(
                    checked = uiState.ispTuning.xenonFlashEnabled,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleXenonFlash()
                    },
                    shapes = IconButtonDefaults.toggleableShapes(),
                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant,
                        checkedContainerColor = colorScheme.primaryContainer,
                        checkedContentColor = colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = if (uiState.ispTuning.xenonFlashEnabled) {
                            Icons.Rounded.FlashOn
                        } else {
                            Icons.Rounded.FlashOff
                        },
                        contentDescription = "Toggle Xenon Flash",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2. Rounded Camera Preview + Adjacent M3 Expressive Mode Peek Strips
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AdjacentModePeekStrip(
                isLeft = true,
                adjacentPersona = prevPersona,
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Previous Look (${prevPersona.displayName})",
                onClick = {
                    swipeDirection = -1
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSwipePrevLook()
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )

            AdjacentModePeekStrip(
                isLeft = false,
                adjacentPersona = nextPersona,
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Next Look (${nextPersona.displayName})",
                onClick = {
                    swipeDirection = 1
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSwipeNextLook()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )

            // Main Rounded Camera Preview Card
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 4.dp)
                    .offset { IntOffset((dragOffsetX.value * 0.28f).roundToInt(), 0) }
                    .clip(RoundedCornerShape(34.dp))
                    .background(colorScheme.surfaceContainerLowest)
                    .onSizeChanged { viewfinderSize = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val touchSlop = viewConfiguration.touchSlop
                            var totalMoved = 0f
                            var totalHorizontalDrag = 0f
                            var isDraggingLook = false
                            var isPinching = false
                            var activePinchZoom = latestDigitalZoom
                            var lastPointerPos = down.position
                            var releaseConsumed = false
                            var gestureEnded = false

                            while (!gestureEnded) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                when {
                                    pressed.size >= 2 -> {
                                        if (!isPinching) {
                                            isPinching = true
                                            isPinchingZoom = true
                                            isDraggingLook = false
                                            activePinchZoom = latestDigitalZoom
                                            coroutineScope.launch { dragOffsetX.snapTo(0f) }
                                        }
                                        val zoomDelta = event.calculateZoom()
                                        if (zoomDelta != 1f) {
                                            val nextZoom = (activePinchZoom * zoomDelta)
                                                .coerceIn(latestMinZoom, latestMaxZoom)
                                            activePinchZoom = nextZoom
                                            runCatching { latestCameraControl?.setZoomRatio(nextZoom) }
                                            latestOnSetZoom(nextZoom)
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                    pressed.size == 1 && !isPinching -> {
                                        val change = pressed.first()
                                        val dx = change.position.x - change.previousPosition.x
                                        val dy = change.position.y - change.previousPosition.y
                                        totalMoved += hypot(dx.toDouble(), dy.toDouble()).toFloat()
                                        lastPointerPos = change.position

                                        if (!isDraggingLook && !change.isConsumed) {
                                            val startDx = change.position.x - down.position.x
                                            val startDy = change.position.y - down.position.y
                                            if (abs(startDx) > touchSlop && abs(startDx) >= abs(startDy)) {
                                                isDraggingLook = true
                                            }
                                        }
                                        if (isDraggingLook) {
                                            change.consume()
                                            totalHorizontalDrag = change.position.x - down.position.x
                                            coroutineScope.launch {
                                                dragOffsetX.snapTo(totalHorizontalDrag.coerceIn(-220f, 220f))
                                            }
                                        }
                                    }
                                    pressed.isEmpty() -> {
                                        releaseConsumed = event.changes.any { it.isConsumed }
                                        event.changes.firstOrNull()?.let { lastPointerPos = it.position }
                                        gestureEnded = true
                                    }
                                    else -> {
                                        // Still pinching with one finger lifted momentarily; consume to prevent look swipe
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }

                            when {
                                isPinching -> {
                                    isPinchingZoom = false
                                }
                                isDraggingLook -> {
                                    when {
                                        totalHorizontalDrag < -75f -> {
                                            swipeDirection = 1
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnSwipeNextLook()
                                        }
                                        totalHorizontalDrag > 75f -> {
                                            swipeDirection = -1
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnSwipePrevLook()
                                        }
                                    }
                                    coroutineScope.launch {
                                        dragOffsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    }
                                }
                                !releaseConsumed && totalMoved <= touchSlop && latestHasCameraPermission -> {
                                    val pv = latestPreviewView
                                    val ctrl = latestCameraControl
                                    if (pv != null && ctrl != null) {
                                        val seq = afSeq + 1L
                                        afSeq = seq
                                        val tapPos = lastPointerPos
                                        afReticle = AfReticleUi(tapPos, AfReticleState.FOCUSING, seq)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                        runCatching {
                                            val point = pv.meteringPointFactory.createPoint(tapPos.x, tapPos.y)
                                            val action = FocusMeteringAction.Builder(
                                                point,
                                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                            ).setAutoCancelDuration(4, TimeUnit.SECONDS).build()
                                            val future = ctrl.startFocusAndMetering(action)
                                            future.addListener(
                                                {
                                                    val focused = runCatching {
                                                        future.get().isFocusSuccessful
                                                    }.getOrDefault(false)
                                                    if (afReticle?.seq == seq) {
                                                        afReticle = AfReticleUi(
                                                            position = tapPos,
                                                            state = if (focused) AfReticleState.LOCKED else AfReticleState.FAILED,
                                                            seq = seq
                                                        )
                                                        if (focused) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                },
                                                ContextCompat.getMainExecutor(context)
                                            )
                                        }.onFailure {
                                            if (afReticle?.seq == seq) {
                                                afReticle = AfReticleUi(tapPos, AfReticleState.FAILED, seq)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                if (hasCameraPermission) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                renderEffect = liveShaderEffect
                                clip = true
                            }
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                    previewViewRef = this
                                }
                            },
                            onRelease = {
                                previewViewRef = null
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                permissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                            }
                            .padding(32.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.secondaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    tint = colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Camera access required",
                            style = typography.titleMedium,
                            color = colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Grant camera permission to use the live 2000s CCD viewfinder and shutter.",
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        FilledTonalButton(
                            onClick = { permissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Text("Grant Camera Permission")
                        }
                    }
                }

                // Classic 7-Segment Quartz Timestamp Overlay in the Bottom Corner
                if (hasCameraPermission) {
                    ViewfinderQuartzTimestampOverlay(
                        timestampConfig = uiState.timestampConfig,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 58.dp)
                    )
                }

                // Top-Center Camera Look Pill
                CameraLookPill(
                    persona = uiState.selectedPersona,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp),
                    swipeDirection = swipeDirection
                )

                // Live Smoothed Accelerometer Roll-Angle Horizon Indicator (fades out in flat-lay)
                if (hasCameraPermission) {
                    val roundedDeg = rollAngleDeg.roundToInt()
                    val isLevel = abs(roundedDeg) <= 1
                    val levelAlpha by animateFloatAsState(
                        targetValue = if (isFlatLay) 0f else 1f,
                        animationSpec = motion.defaultEffectsSpec(),
                        label = "horizonVisibilityAlpha"
                    )
                    val levelColor by animateColorAsState(
                        targetValue = if (isLevel) colorScheme.tertiary else Color.White.copy(alpha = 0.72f),
                        animationSpec = motion.fastEffectsSpec(),
                        label = "horizonLevelColor"
                    )
                    if (levelAlpha > 0.02f) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(width = 160.dp, height = 28.dp)
                                .graphicsLayer { alpha = levelAlpha }
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationZ = -rollAngleDeg }
                            ) {
                                val cy = size.height / 2f
                                drawLine(
                                    color = levelColor,
                                    start = Offset(0f, cy),
                                    end = Offset(size.width * 0.38f, cy),
                                    strokeWidth = (if (isLevel) 2.dp else 1.5.dp).toPx()
                                )
                                drawLine(
                                    color = levelColor,
                                    start = Offset(size.width * 0.62f, cy),
                                    end = Offset(size.width, cy),
                                    strokeWidth = (if (isLevel) 2.dp else 1.5.dp).toPx()
                                )
                            }
                            Text(
                                text = "${roundedDeg}°",
                                style = typography.labelSmall.copy(
                                    fontWeight = if (isLevel) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = levelColor
                            )
                        }
                    }
                }

                // Retro 2000s Corner-Bracket AF Box Reticle
                afReticle?.let { reticle ->
                    val reticleSizeDp = 68.dp
                    val halfReticlePx = with(density) { (reticleSizeDp / 2).toPx() }
                    val reticleScale = remember(reticle.seq) { Animatable(1.18f) }
                    LaunchedEffect(reticle.seq) {
                        reticleScale.animateTo(1.0f, animationSpec = motion.fastSpatialSpec())
                    }
                    val reticleColor by animateColorAsState(
                        targetValue = when (reticle.state) {
                            AfReticleState.FOCUSING -> Color.White.copy(alpha = 0.92f)
                            AfReticleState.LOCKED -> Color(0xFF2EE648)
                            AfReticleState.FAILED -> Color(0xFFFF5252)
                        },
                        animationSpec = motion.fastEffectsSpec(),
                        label = "afReticleColor"
                    )
                    Canvas(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (reticle.position.x - halfReticlePx).roundToInt(),
                                    (reticle.position.y - halfReticlePx).roundToInt()
                                )
                            }
                            .size(reticleSizeDp)
                            .graphicsLayer {
                                scaleX = reticleScale.value
                                scaleY = reticleScale.value
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val corner = 15.dp.toPx()
                        val stroke = 2.dp.toPx()
                        val tickStroke = 1.5.dp.toPx()
                        val tickLen = 4.dp.toPx()
                        val cx = w / 2f
                        val cy = h / 2f

                        // Top-left bracket
                        drawLine(reticleColor, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Square)
                        drawLine(reticleColor, Offset(0f, 0f), Offset(0f, corner), stroke, StrokeCap.Square)
                        // Top-right bracket
                        drawLine(reticleColor, Offset(w, 0f), Offset(w - corner, 0f), stroke, StrokeCap.Square)
                        drawLine(reticleColor, Offset(w, 0f), Offset(w, corner), stroke, StrokeCap.Square)
                        // Bottom-left bracket
                        drawLine(reticleColor, Offset(0f, h), Offset(corner, h), stroke, StrokeCap.Square)
                        drawLine(reticleColor, Offset(0f, h), Offset(0f, h - corner), stroke, StrokeCap.Square)
                        // Bottom-right bracket
                        drawLine(reticleColor, Offset(w, h), Offset(w - corner, h), stroke, StrokeCap.Square)
                        drawLine(reticleColor, Offset(w, h), Offset(w, h - corner), stroke, StrokeCap.Square)

                        // Center crosshair ticks
                        drawLine(reticleColor, Offset(cx - tickLen, cy), Offset(cx + tickLen, cy), tickStroke, StrokeCap.Square)
                        drawLine(reticleColor, Offset(cx, cy - tickLen), Offset(cx, cy + tickLen), tickStroke, StrokeCap.Square)
                    }
                }

                // Live Pinch Zoom Readout Pill (shown while pinching or between preset stops)
                val matchesPresetStop = zoomStops.any { abs(uiState.digitalZoom - it.first) < 0.2f }
                if (hasCameraPermission && (isPinchingZoom || !matchesPresetStop)) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.50f)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 72.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f×", uiState.digitalZoom),
                            style = typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                // Bottom-Center Dynamic Supported Zoom Pill
                if (hasCameraPermission && zoomStops.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            zoomStops.forEach { (zoomVal, label) ->
                                val isSelected = abs(uiState.digitalZoom - zoomVal) < 0.25f
                                val chipBg by animateColorAsState(
                                    targetValue = if (isSelected) colorScheme.primary else Color.Transparent,
                                    animationSpec = motion.fastEffectsSpec(),
                                    label = "zoomChipBg"
                                )
                                val chipFg by animateColorAsState(
                                    targetValue = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface,
                                    animationSpec = motion.fastEffectsSpec(),
                                    label = "zoomChipFg"
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(chipBg)
                                        .semantics { selected = isSelected }
                                        .clickable(role = Role.Button) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSetZoom(zoomVal)
                                        }
                                ) {
                                    Text(
                                        text = if (isSelected && !label.endsWith("×")) "${label}×" else label,
                                        style = typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = chipFg
                                    )
                                }
                            }
                        }
                    }
                }

                // Xenon Strobe Discharge Flash Overlay
                if (flashAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFFF2FAFF).copy(alpha = flashAlpha))
                    )
                }
            }
        }

        // 3. Bottom Shutter Row (Thumbnail + Queue Badge on Left, Hero Shutter in Center, Flip Camera on Right)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 42.dp, vertical = 14.dp)
        ) {
            // Left: Expressive Squircle Thumbnail with Background Processing Indicator
            val thumbBitmap = uiState.processedBitmap ?: uiState.sourceBitmap ?: uiState.lastThumbnailBitmap
            val hasEditablePhoto = uiState.sourceBitmap != null || uiState.processedBitmap != null
            ExpressiveSideActionTile(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (hasEditablePhoto) {
                        onOpenEditor()
                    } else {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                }
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = if (hasEditablePhoto) "Open in Editor" else "Choose photo from Gallery",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Open Gallery",
                        tint = colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                if (uiState.pendingCapturesCount > 0) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.52f))
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = uiState.pendingCapturesCount.toString(),
                            style = typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White
                        )
                    }
                }
            }

            // Center: M3 Expressive Hero Shutter Button (supports continuous background capture & volume shutter)
            val shutterBusy = isTakingPicture || uiState.pendingCapturesCount >= ChronoCCDViewModel.MAX_PENDING_CAPTURES
            val triggerShutter = {
                if (latestHasCameraPermission &&
                    !isTakingPicture &&
                    latestPendingCapturesCount < ChronoCCDViewModel.MAX_PENDING_CAPTURES
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val capture = latestImageCapture
                    val control = latestCameraControl
                    val info = latestCameraInfo
                    val isFront = latestIsFrontCamera
                    val isLinearTonemap = latestLinearTonemapActive
                    val wantFrontScreenFlash = latestXenonFlashEnabled && isFront
                    val wantHardwareFlash = latestXenonFlashEnabled &&
                        !isFront &&
                        (info?.hasFlashUnit() == true)
                    if (capture != null) {
                        isTakingPicture = true
                        coroutineScope.launch {
                            try {
                                if (wantHardwareFlash) {
                                    // Allow LED driver & Camera2 3A state >= 380ms to reset between consecutive flash shots
                                    val elapsed = SystemClock.elapsedRealtime() - lastFlashCaptureDoneAtMs
                                    if (elapsed in 0L until 380L) {
                                        delay(380L - elapsed)
                                    }
                                }

                                // STEP 1: Strictly use the ImageCapture still, never the preview stream
                                val result: Result<Bitmap> = when {
                                    wantFrontScreenFlash -> {
                                        captureWithFrontScreenFlash(
                                            context = context,
                                            capture = capture,
                                            decodeExecutor = captureDecodeExecutor,
                                            onScreenFlashVisibleChanged = latestOnFrontScreenFlashVisibleChanged
                                        )
                                    }
                                    wantHardwareFlash &&
                                        useTorchFlashFallback &&
                                        control != null -> {
                                        captureWithTorchAsFlash(
                                            capture = capture,
                                            control = control,
                                            info = info,
                                            decodeExecutor = captureDecodeExecutor,
                                            isFrontCamera = isFront,
                                            isFlashCurrentlyEnabled = {
                                                latestXenonFlashEnabled && !latestIsFrontCamera
                                            }
                                        )
                                    }
                                    else -> {
                                        val primary = captureStillBitmap(capture, captureDecodeExecutor, isFront)
                                        val primaryBmp = primary.getOrNull()
                                        val missedFlash = wantHardwareFlash &&
                                            primaryBmp != null &&
                                            control != null &&
                                            withContext(Dispatchers.Default) {
                                                isMissedFlashBlackBitmap(primaryBmp, isLinearTonemap)
                                            }
                                        if (missedFlash) {
                                            Log.w(
                                                "ChronoCCD_Flash",
                                                "Detected missed-flash black frame from FLASH_MODE_ON; retrying with continuous torch fallback"
                                            )
                                            if (!primaryBmp.isRecycled) primaryBmp.recycle()
                                            flashMissStreak += 1
                                            if (flashMissStreak >= 2) {
                                                useTorchFlashFallback = true
                                            }
                                            captureWithTorchAsFlash(
                                                capture = capture,
                                                control = control,
                                                info = info,
                                                decodeExecutor = captureDecodeExecutor,
                                                isFrontCamera = isFront,
                                                isFlashCurrentlyEnabled = {
                                                    latestXenonFlashEnabled && !latestIsFrontCamera
                                                }
                                            )
                                        } else {
                                            if (wantHardwareFlash && primaryBmp != null) {
                                                flashMissStreak = 0
                                            }
                                            primary
                                        }
                                    }
                                }

                                if (wantHardwareFlash) {
                                    lastFlashCaptureDoneAtMs = SystemClock.elapsedRealtime()
                                }

                                result.onSuccess { bmp ->
                                    latestOnCapturePhoto(bmp, "Camera", isLinearTonemap)
                                }.onFailure { err ->
                                    Log.e("ChronoCCD_Step1", "ImageCapture failed: ${err.message}", err)
                                    latestOnCaptureError("Capture failed: ${err.message ?: "camera error"}")
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                Log.e("ChronoCCD_Step1", "Shutter capture error: ${e.message}", e)
                                latestOnCaptureError("Capture failed: ${e.message ?: "camera error"}")
                            } finally {
                                isTakingPicture = false
                            }
                        }
                    } else {
                        latestOnCaptureError("Camera is still initializing…")
                    }
                }
            }

            var lastHandledVolumeSeq by remember { mutableLongStateOf(volumeShutterSeq) }
            LaunchedEffect(volumeShutterSeq) {
                if (volumeShutterSeq != lastHandledVolumeSeq) {
                    lastHandledVolumeSeq = volumeShutterSeq
                    triggerShutter()
                }
            }

            ExpressiveHeroActionButton(
                enabled = hasCameraPermission && !shutterBusy,
                busy = shutterBusy,
                onClick = triggerShutter
            )

            // Right: Expressive Squircle Flip Camera Tile
            ExpressiveSideActionTile(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleCameraLens()
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = "Switch Camera",
                    tint = colorScheme.onSurface,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun configureImageCaptureWithCharacteristics(
    context: Context,
    isFrontCamera: Boolean,
    captureBuilder: ImageCapture.Builder
): Boolean {
    val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
    val targetLensFacing = if (isFrontCamera) {
        CameraCharacteristics.LENS_FACING_FRONT
    } else {
        CameraCharacteristics.LENS_FACING_BACK
    }

    val characteristics = runCatching {
        val camId = cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == targetLensFacing
        } ?: cameraManager.cameraIdList.firstOrNull()
        camId?.let { cameraManager.getCameraCharacteristics(it) }
    }.getOrNull() ?: return false

    val availableKeys = runCatching {
        characteristics.availableCaptureRequestKeys.toSet()
    }.getOrNull() ?: emptySet()

    val extender = Camera2Interop.Extender(captureBuilder)
    val appliedSummary = mutableListOf<String>()
    var linearTonemapActive = false

    // 1. NOISE_REDUCTION_MODE (OFF or MINIMAL, fallback to FAST) — attached ONLY to ImageCapture
    if (CaptureRequest.NOISE_REDUCTION_MODE in availableKeys) {
        val nrModes = characteristics.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES) ?: intArrayOf()
        val chosenNr = when {
            CaptureRequest.NOISE_REDUCTION_MODE_OFF in nrModes -> CaptureRequest.NOISE_REDUCTION_MODE_OFF
            CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL in nrModes -> CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL
            CaptureRequest.NOISE_REDUCTION_MODE_FAST in nrModes -> CaptureRequest.NOISE_REDUCTION_MODE_FAST
            else -> null
        }
        if (chosenNr != null) {
            extender.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, chosenNr)
            appliedSummary.add("NR=$chosenNr")
        }
    }

    // 2. EDGE_MODE (OFF, fallback to FAST) — attached ONLY to ImageCapture
    if (CaptureRequest.EDGE_MODE in availableKeys) {
        val edgeModes = characteristics.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES) ?: intArrayOf()
        val chosenEdge = when {
            CaptureRequest.EDGE_MODE_OFF in edgeModes -> CaptureRequest.EDGE_MODE_OFF
            CaptureRequest.EDGE_MODE_FAST in edgeModes -> CaptureRequest.EDGE_MODE_FAST
            else -> null
        }
        if (chosenEdge != null) {
            extender.setCaptureRequestOption(CaptureRequest.EDGE_MODE, chosenEdge)
            appliedSummary.add("EDGE=$chosenEdge")
        }
    }

    // 3. Linear Tonemap: only use TONEMAP_MODE_GAMMA_VALUE if explicitly listed
    if (CaptureRequest.TONEMAP_MODE in availableKeys) {
        val tonemapModes = characteristics.get(CameraCharacteristics.TONEMAP_AVAILABLE_TONE_MAP_MODES) ?: intArrayOf()
        if (CaptureRequest.TONEMAP_MODE_GAMMA_VALUE in tonemapModes && CaptureRequest.TONEMAP_GAMMA in availableKeys) {
            extender.setCaptureRequestOption(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_GAMMA_VALUE)
            extender.setCaptureRequestOption(CaptureRequest.TONEMAP_GAMMA, 1.0f)
            linearTonemapActive = true
            appliedSummary.add("TONEMAP=GAMMA_1.0")
        }
    }

    // 4. COLOR_CORRECTION_ABERRATION_MODE_OFF if supported
    if (CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE in availableKeys) {
        val abModes = characteristics.get(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES) ?: intArrayOf()
        if (CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_OFF in abModes) {
            extender.setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_OFF
            )
            appliedSummary.add("ABERRATION=OFF")
        }
    }

    // 5. DISTORTION_CORRECTION_MODE_OFF if supported
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
        CaptureRequest.DISTORTION_CORRECTION_MODE in availableKeys
    ) {
        val distModes = characteristics.get(CameraCharacteristics.DISTORTION_CORRECTION_AVAILABLE_MODES) ?: intArrayOf()
        if (CaptureRequest.DISTORTION_CORRECTION_MODE_OFF in distModes) {
            extender.setCaptureRequestOption(
                CaptureRequest.DISTORTION_CORRECTION_MODE,
                CaptureRequest.DISTORTION_CORRECTION_MODE_OFF
            )
            appliedSummary.add("DISTORTION=OFF")
        }
    }

    Log.i(
        "ChronoCCD_Step1",
        "Configured ImageCapture from CameraCharacteristics: ${appliedSummary.joinToString(", ")}, linearTonemapActive=$linearTonemapActive"
    )
    return linearTonemapActive
}

private fun computeTargetExposureIndex(cameraInfo: CameraInfo, flashEnabled: Boolean): Int? {
    val state = cameraInfo.exposureState
    if (!state.isExposureCompensationSupported) return null
    val range = state.exposureCompensationRange
    if (!flashEnabled || !cameraInfo.hasFlashUnit()) {
        return 0.coerceIn(range.lower, range.upper)
    }
    val step = state.exposureCompensationStep.toFloat()
    if (step <= 0f) return null
    val maxFlashIndex = minOf(0, range.upper).coerceAtLeast(range.lower)
    // Pull hardware AE down by -0.6 EV for single-frame Xenon flash so close subjects retain highlight detail
    return (-0.6f / step).roundToInt().coerceIn(range.lower, maxFlashIndex)
}

private suspend fun captureStillBitmap(
    capture: ImageCapture,
    decodeExecutor: Executor,
    isFrontCamera: Boolean
): Result<Bitmap> = suspendCancellableCoroutine { cont ->
    capture.takePicture(
        decodeExecutor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bmp = try {
                    imageProxyToBitmap(image, isFrontCamera)
                } finally {
                    image.close()
                }
                if (bmp == null) {
                    if (cont.isActive) {
                        cont.resume(Result.failure(IllegalStateException("Capture decode failed")))
                    }
                } else if (cont.isActive) {
                    cont.resume(Result.success(bmp))
                } else {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                if (cont.isActive) {
                    cont.resume(Result.failure(exception))
                }
            }
        }
    )
}

/**
 * Full-window warm-ivory screen strobe for front-camera flash. Temporarily boosts window
 * brightness to maximum while illuminating the subject, then unconditionally restores both
 * brightness and overlay visibility inside [NonCancellable] cleanup.
 */
private suspend fun captureWithFrontScreenFlash(
    context: Context,
    capture: ImageCapture,
    decodeExecutor: Executor,
    onScreenFlashVisibleChanged: (Boolean) -> Unit
): Result<Bitmap> {
    val window = context.findActivity()?.window
    val originalBrightness = window?.attributes?.screenBrightness
        ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    return try {
        withContext(Dispatchers.Main.immediate) {
            window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                }
            }
            onScreenFlashVisibleChanged(true)
        }
        // Allow OLED peak-brightness ramp and front AE/AWB convergence on lit face
        delay(320L)
        captureStillBitmap(capture, decodeExecutor, isFrontCamera = true)
    } finally {
        withContext(NonCancellable + Dispatchers.Main.immediate) {
            onScreenFlashVisibleChanged(false)
            window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = originalBrightness
                }
            }
        }
    }
}

/**
 * Torch-as-Flash fallback for Camera2 HALs whose single-pulse FLASH_MODE_ON strobe desyncs from
 * sensor readout and yields a pitch-black frame. Keeps the LED steadily lit across AE convergence
 * and shutter readout, and unconditionally disables the torch in [NonCancellable] cleanup.
 */
private suspend fun captureWithTorchAsFlash(
    capture: ImageCapture,
    control: androidx.camera.core.CameraControl,
    info: CameraInfo,
    decodeExecutor: Executor,
    isFrontCamera: Boolean,
    isFlashCurrentlyEnabled: () -> Boolean
): Result<Bitmap> {
    return try {
        capture.flashMode = ImageCapture.FLASH_MODE_OFF
        // Torch LEDs are ~1 EV dimmer than single-pulse flash strobes; capture at 0 EV while torch is lit
        computeTargetExposureIndex(info, flashEnabled = false)?.let { zeroEv ->
            runCatching { control.setExposureCompensationIndex(zeroEv) }
        }
        runCatching { control.enableTorch(true) }
        // Give LED + Camera2 AE/AWB time to settle on the continuously lit scene
        delay(320L)
        captureStillBitmap(capture, decodeExecutor, isFrontCamera)
    } finally {
        withContext(NonCancellable) {
            runCatching { control.enableTorch(false) }
            val restoreFlashOn = isFlashCurrentlyEnabled()
            runCatching {
                capture.flashMode = if (restoreFlashOn) {
                    ImageCapture.FLASH_MODE_ON
                } else {
                    ImageCapture.FLASH_MODE_OFF
                }
            }
            computeTargetExposureIndex(
                cameraInfo = info,
                flashEnabled = restoreFlashOn
            )?.let { restoreEv ->
                runCatching { control.setExposureCompensationIndex(restoreEv) }
            }
        }
    }
}

internal fun isMissedFlashFrameStats(
    meanLuma: Float,
    p95MaxChannel: Float,
    linearTonemapActive: Boolean
): Boolean {
    return if (linearTonemapActive) {
        meanLuma < 0.018f && p95MaxChannel < 0.045f
    } else {
        meanLuma < 0.045f && p95MaxChannel < 0.10f
    }
}

private fun isMissedFlashBlackBitmap(bitmap: Bitmap, linearTonemapActive: Boolean): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 8 || bitmap.isRecycled) return false

    val grid = 16
    val maxChannels = FloatArray(grid * grid)
    var lumaSum = 0.0
    var count = 0
    val startX = (w * 0.10f).toInt()
    val spanX = (w * 0.80f).toInt().coerceAtLeast(1)
    val startY = (h * 0.10f).toInt()
    val spanY = (h * 0.80f).toInt().coerceAtLeast(1)

    for (gy in 0 until grid) {
        val py = (startY + (gy * spanY) / grid).coerceIn(0, h - 1)
        for (gx in 0 until grid) {
            val px = (startX + (gx * spanX) / grid).coerceIn(0, w - 1)
            val c = bitmap[px, py]
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            lumaSum += 0.299 * r + 0.587 * g + 0.114 * b
            maxChannels[count++] = maxOf(r, g, b)
        }
    }
    if (count == 0) return false
    maxChannels.sort(0, count)
    val meanLuma = (lumaSum / count).toFloat()
    val p95Max = maxChannels[((count - 1) * 0.95f).toInt()]
    return isMissedFlashFrameStats(meanLuma, p95Max, linearTonemapActive)
}

private fun imageProxyToBitmap(image: ImageProxy, isFrontCamera: Boolean = false): Bitmap? {
    return runCatching {
        val raw: Bitmap = if (image.format == ImageFormat.JPEG && image.planes.isNotEmpty()) {
            val buffer = image.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            var sampleSize = 1
            if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                while (boundsOpts.outWidth / sampleSize > 4096 ||
                    boundsOpts.outHeight / sampleSize > 4096
                ) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: image.toBitmap()
        } else {
            image.toBitmap()
        }

        val rotation = image.imageInfo.rotationDegrees.toFloat()
        if (rotation != 0f || isFrontCamera) {
            val matrix = Matrix().apply {
                if (rotation != 0f) postRotate(rotation)
                if (isFrontCamera) postScale(-1f, 1f)
            }
            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed !== raw) {
                raw.recycle()
            }
            transformed
        } else {
            raw
        }
    }.getOrNull()
}
