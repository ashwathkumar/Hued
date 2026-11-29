package com.example.hued.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.hued.utils.ColorMath
import com.example.hued.utils.ColorNaming
import com.example.hued.utils.ColorSampler
import com.example.hued.utils.SamplingGeometry
import com.example.hued.utils.WhiteBalance
import com.example.hued.utils.sampleCenterSquare
import com.example.hued.viewmodel.CalibrationOutcome
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

private const val TAG = "CameraScreen"

/** Captures are sampled, never displayed, so this is ample — and keeps peak memory sane. */
private val CAPTURE_TARGET = Size(1080, 1440)

/** The live preview sample only needs enough pixels to read a patch of fabric. */
private val ANALYSIS_TARGET = Size(480, 640)

@Composable
fun CameraScreen(
    calibration: WhiteBalance.Calibration?,
    onCalibrate: (Int) -> CalibrationOutcome,
    onClearCalibration: () -> Unit,
    onCapture: (Bitmap, Float) -> Unit,
) {
    val context = LocalContext.current
    // Check first rather than starting at false: launching the request unconditionally flashes
    // the UI even when permission was granted long ago.
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    // Distinguishes "not asked yet" from "asked and refused", so the dead end below only appears
    // once the user has actually said no.
    var asked by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { result ->
        granted = result
        asked = true
    }

    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    when {
        granted -> CameraContent(
            calibration = calibration,
            onCalibrate = onCalibrate,
            onClearCalibration = onClearCalibration,
            onCapture = onCapture,
        )
        asked -> PermissionDenied(
            onRetry = { launcher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = { context.openAppSettings() },
        )
        // Waiting on the system dialog; a message here would flash and vanish.
        else -> Surface(modifier = Modifier.fillMaxSize()) {}
    }
}

/**
 * What the user sees after refusing the permission.
 *
 * Android stops showing the system dialog after two refusals, so a bare "permission required"
 * line would be a dead end with no way out but reinstalling. Offer the retry, the route to
 * Settings, and the reminder that the picker still works without a camera.
 */
@Composable
private fun PermissionDenied(onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Camera access is off",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Hued needs the camera to read a colour off a real object. " +
                    "You can still pick a colour by hand instead.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Ask again") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Open app settings")
            }
        }
    }
}

private fun Context.openAppSettings() {
    runCatching {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure { Log.w(TAG, "Could not open app settings", it) }
}

@Composable
private fun CameraContent(
    calibration: WhiteBalance.Calibration?,
    onCalibrate: (Int) -> CalibrationOutcome,
    onClearCalibration: () -> Unit,
    onCapture: (Bitmap, Float) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    val geometry = remember { SamplingGeometry() }
    var liveSample by remember { mutableStateOf<ColorSampler.Sample?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var exposureIndex by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }

    // Built once and reused: recreating the view on recomposition would tear down the surface.
    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(resolutionSelector(CAPTURE_TARGET))
            .build()
    }
    val analysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            // Same aspect-ratio strategy as the preview, so the reticle and the sampled region
            // describe the same patch without reconciling two different crops.
            .setResolutionSelector(resolutionSelector(ANALYSIS_TARGET))
            .build()
    }

    DisposableEffect(analysis) {
        val executor = Executors.newSingleThreadExecutor()
        analysis.setAnalyzer(executor, CentreColorAnalyzer(geometry) { liveSample = it })
        onDispose {
            analysis.clearAnalyzer()
            executor.shutdown()
        }
    }

    LaunchedEffect(previewView) {
        val provider = try {
            context.cameraProvider()
        } catch (e: Exception) {
            Log.e(TAG, "Camera provider unavailable", e)
            notice = "Could not start the camera."
            return@LaunchedEffect
        }
        val preview = Preview.Builder()
            .setResolutionSelector(resolutionSelector(null))
            .build()
            .also { it.setSurfaceProvider(previewView.surfaceProvider) }
        try {
            provider.unbindAll()
            val bound = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture,
                analysis,
            )
            exposureIndex = bound.cameraInfo.exposureState.exposureCompensationIndex
            // Hold auto-exposure and auto-white-balance steady. Left to itself the camera keeps
            // re-judging the scene, so the same shirt reads differently frame to frame and any
            // calibration is stale the moment it is taken.
            bound.setAutoLocks(locked = true)
            camera = bound
        } catch (e: Exception) {
            Log.e(TAG, "Binding failed", e)
            notice = "Could not start the camera."
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = with(density) { maxWidth.roundToPx() }
            val heightPx = with(density) { maxHeight.roundToPx() }
            LaunchedEffect(widthPx, heightPx) { geometry.onViewSized(widthPx, heightPx) }

            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(camera) {
                        // Tap to focus and meter. Fabric that is out of focus blurs threads into
                        // exactly the muddied average the LAB histogram exists to avoid.
                        detectTapGestures { offset ->
                            val control = camera?.cameraControl ?: return@detectTapGestures
                            val point = previewView.meteringPointFactory
                                .createPoint(offset.x, offset.y)
                            runCatching {
                                control.startFocusAndMetering(
                                    FocusMeteringAction.Builder(point).build()
                                )
                            }
                        }
                    },
            )

            Reticle(sample = liveSample, fraction = geometry.reticleFractionOfView)
        }

        Controls(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding(),
            exposureState = camera?.cameraInfo?.exposureState,
            calibration = calibration,
            liveSample = liveSample,
            exposureIndex = exposureIndex,
            capturing = capturing,
            notice = notice,
            onExposureChange = { index ->
                exposureIndex = index
                runCatching { camera?.cameraControl?.setExposureCompensationIndex(index) }
            },
            onCalibrate = {
                val sample = liveSample
                notice = if (sample == null) {
                    "Hold steady — no reading yet."
                } else {
                    when (val outcome = onCalibrate(sample.color)) {
                        // Just the confirmation: the status line below already carries the
                        // measurement, and saying it twice reads like a bug.
                        is CalibrationOutcome.Success -> "Calibrated."
                        is CalibrationOutcome.Failed -> outcome.reason.explain()
                    }
                }
            },
            onClearCalibration = {
                onClearCalibration()
                notice = "Calibration cleared."
            },
            onCapture = {
                if (!capturing) {
                    capturing = true
                    takePhoto(imageCapture, context, geometry) { bitmap, region ->
                        capturing = false
                        if (bitmap == null) notice = "That shot did not come through."
                        else onCapture(bitmap, region)
                    }
                }
            },
        )
    }
}

/**
 * A square aiming box showing the colour currently being read.
 *
 * The old build cropped the centre of the frame with nothing on screen to say so, leaving the
 * user to guess what was being measured. Aim and see, rather than shoot and hope.
 */
@Composable
private fun Reticle(sample: ColorSampler.Sample?, fraction: Float) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight) * fraction
        val reading = sample
        val description = if (reading == null) {
            "Aiming box. Point it at the colour you want to match."
        } else {
            "Aiming box, reading ${ColorNaming.describe(reading.color)}, " +
                ColorMath.toHex(reading.color)
        }
        Box(
            modifier = Modifier
                .size(side)
                .border(2.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            if (reading != null) {
                Box(
                    modifier = Modifier
                        .size(side * 0.34f)
                        .background(Color(reading.color), CircleShape)
                        .border(3.dp, Color.White, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun Controls(
    modifier: Modifier,
    exposureState: androidx.camera.core.ExposureState?,
    calibration: WhiteBalance.Calibration?,
    liveSample: ColorSampler.Sample?,
    exposureIndex: Int,
    capturing: Boolean,
    notice: String?,
    onExposureChange: (Int) -> Unit,
    onCalibrate: () -> Unit,
    onClearCalibration: () -> Unit,
    onCapture: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            // A scrim under the controls. Without it the white labels disappear the moment the
            // camera is pointed at anything pale — which, for a colour-matching app, is often.
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                )
            )
            .padding(horizontal = 16.dp)
            .padding(top = 20.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        notice?.let {
            Pill(it)
            Spacer(Modifier.height(8.dp))
        }

        // Lighting status. Nobody can tell by eye that a room is 2700 K, and it is the single
        // thing most likely to make a match wrong.
        Pill(
            calibration?.describeLighting()
                ?: "Not calibrated — aim at something white and tap Calibrate for true colour."
        )
        Spacer(Modifier.height(10.dp))

        val range = exposureState?.exposureCompensationRange
        if (exposureState != null && range != null && range.lower < range.upper) {
            val step = exposureState.exposureCompensationStep
            val ev = exposureIndex * step.numerator.toFloat() / step.denominator.toFloat()
            Pill("Exposure %+.1f EV".format(ev))
            Slider(
                value = exposureIndex.toFloat(),
                onValueChange = { onExposureChange(it.toInt()) },
                valueRange = range.lower.toFloat()..range.upper.toFloat(),
                steps = (range.upper - range.lower - 1).coerceAtLeast(0),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Exposure compensation" },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCalibrate, enabled = liveSample != null) {
                Text(
                    text = "Calibrate",
                    color = if (liveSample != null) Color.White else Color.White.copy(alpha = 0.4f),
                )
            }

            // The shutter is coloured explicitly rather than from the theme: the theme's accent
            // is near-black, which on the dark scrim over the viewfinder would be invisible.
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(
                        if (capturing) Color.White.copy(alpha = 0.45f) else Color.White,
                        CircleShape,
                    )
                    .border(3.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
                    .clickable(enabled = !capturing, onClick = onCapture)
                    .semantics { contentDescription = "Capture the colour in the aiming box" },
            )

            if (calibration != null) {
                TextButton(onClick = onClearCalibration) { Text("Reset", color = Color.White) }
            } else {
                Spacer(Modifier.width(72.dp))
            }
        }
    }
}

@Composable
private fun Pill(text: String) {
    Text(
        text = text,
        color = Color.White,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

// ---------------------------------------------------------------------- camera plumbing

private fun resolutionSelector(target: Size?): ResolutionSelector =
    ResolutionSelector.Builder()
        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        .apply {
            if (target != null) {
                setResolutionStrategy(
                    ResolutionStrategy(
                        target,
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                    )
                )
            }
        }
        .build()

// AndroidX's OptIn, not Kotlin's: the marker is declared with androidx.annotation.RequiresOptIn,
// which the Kotlin compiler does not recognise, so kotlin.OptIn here would be a no-op.
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
private fun Camera.setAutoLocks(locked: Boolean) {
    runCatching {
        Camera2CameraControl.from(cameraControl).setCaptureRequestOptions(
            CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, locked)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, locked)
                .build()
        )
    }.onFailure { Log.w(TAG, "Could not set AE/AWB lock", it) }
}

private suspend fun Context.cameraProvider(): ProcessCameraProvider =
    suspendCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                continuation.resume(future.get())
            } catch (e: Exception) {
                continuation.resumeWithException(e)
            }
        }, ContextCompat.getMainExecutor(this))
    }

/**
 * Samples the centre of the preview a few times a second.
 *
 * Throttled rather than run per frame: nobody can read a swatch updating 30 times a second, and
 * `toBitmap` allocates on every call.
 */
private class CentreColorAnalyzer(
    private val geometry: SamplingGeometry,
    private val onSample: (ColorSampler.Sample) -> Unit,
) : ImageAnalysis.Analyzer {

    private var lastRunNanos = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = System.nanoTime()
            if (now - lastRunNanos < MIN_INTERVAL_NANOS) return
            lastRunNanos = now

            val quarterTurned = image.imageInfo.rotationDegrees % 180 != 0
            val displayWidth = if (quarterTurned) image.height else image.width
            val displayHeight = if (quarterTurned) image.width else image.height
            val region = geometry.regionFraction(displayWidth, displayHeight)

            val bitmap = image.toBitmap()
            try {
                // The sampled square is centred, so it covers the same patch whichever way the
                // frame is rotated. No need to rotate a bitmap just to read its middle.
                bitmap.sampleCenterSquare(region)?.let(onSample)
            } finally {
                bitmap.recycle()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Preview sample failed", t)
        } finally {
            image.close()
        }
    }

    private companion object {
        const val MIN_INTERVAL_NANOS = 150_000_000L
    }
}

private fun takePhoto(
    imageCapture: ImageCapture,
    context: Context,
    geometry: SamplingGeometry,
    onResult: (Bitmap?, Float) -> Unit,
) {
    imageCapture.takePicture(
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                // try/finally: if decoding throws, the ImageProxy must still be closed or the
                // capture pipeline stalls on every shot after this one.
                try {
                    val bitmap = image.toBitmap().orient(image.imageInfo.rotationDegrees)
                    onResult(bitmap, geometry.regionFraction(bitmap.width, bitmap.height))
                } catch (t: Throwable) {
                    Log.e(TAG, "Could not decode the capture", t)
                    onResult(null, ColorSampler.DEFAULT_REGION)
                } finally {
                    image.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e(TAG, "Capture failed", exception)
                onResult(null, ColorSampler.DEFAULT_REGION)
            }
        },
    )
}

/**
 * Rotate into display orientation, recycling the source.
 *
 * Returns early at zero degrees — the common case on a phone held upright — rather than
 * allocating a second full-size bitmap to copy the first one unchanged.
 */
private fun Bitmap.orient(degrees: Int): Bitmap {
    if (degrees % 360 == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    val rotated = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    if (rotated !== this) recycle()
    return rotated
}

// ---------------------------------------------------------------------- copy

private fun WhiteBalance.Calibration.describeLighting(): String {
    val tone = when (cast) {
        WhiteBalance.Cast.WARM -> "warm"
        WhiteBalance.Cast.COOL -> "cool"
        WhiteBalance.Cast.NEUTRAL -> "neutral"
    }
    val effect = if (significant) "correcting for it" else "close to daylight"
    return "Lighting ≈ ${cctKelvin}K, $tone — $effect."
}

private fun WhiteBalance.Rejection.explain(): String = when (this) {
    WhiteBalance.Rejection.TOO_DARK -> "Too dark to calibrate — find a brighter white surface."
    WhiteBalance.Rejection.TOO_BRIGHT -> "That is blown out — move out of the glare and retry."
    WhiteBalance.Rejection.NOT_NEUTRAL -> "That does not look white or grey. Try paper or a wall."
}
