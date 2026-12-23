package com.example.oculus.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.oculus.data.ImageUtils
import com.example.oculus.data.ScanQuota
import com.example.oculus.ui.components.NavActions
import com.example.oculus.ui.components.OculusTopBar
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Darker
import com.example.oculus.ui.theme.Emphasis
import com.example.oculus.ui.theme.Lighter
import kotlin.math.max

@Composable
fun CameraScreen(remaining: Int, nav: NavActions, onImage: (Bitmap) -> Unit, onError: (String) -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runCatching { ImageUtils.fromUri(ctx, uri) }
            .onSuccess(onImage)
            .onFailure { onError("Couldn't open that image") }
    }

    // Preview and photo both use the full 4:3 sensor, so the frame maps onto the photo exactly
    val selector = remember {
        ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(selector)
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    LaunchedEffect(torchOn, camera) { camera?.cameraControl?.enableTorch(torchOn) }
    DisposableEffect(Unit) {
        onDispose { runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } }
    }
//    val canScan = remaining > 0 UNCOMMENT AFTER TESTING
    val canScan = true

    // Resizable scan frame (view pixels)
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var frame by remember { mutableStateOf<Rect?>(null) }
    val bounds = remember(viewSize) {
        with(density) {
            Rect(16.dp.toPx(), 150.dp.toPx(), viewSize.width - 16.dp.toPx(), viewSize.height - 190.dp.toPx())
        }
    }
    LaunchedEffect(bounds) {
        if (frame == null && bounds.width > 0 && bounds.height > 0) {
            val w = viewSize.width * 0.75f
            val h = minOf(w / 0.72f, bounds.height)
            val cx = viewSize.width / 2f
            val cy = bounds.center.y
            frame = Rect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Emphasis).onSizeChanged { viewSize = it }
    ) {
        if (hasPermission) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }.also { previewView ->
                    val future = ProcessCameraProvider.getInstance(c)
                    future.addListener({
                        val provider = future.get()
                        val preview = Preview.Builder().setResolutionSelector(selector).build()
                            .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                        provider.unbindAll()
                        camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                    }, ContextCompat.getMainExecutor(c))
                }
            })
        } else {
            Text(
                "Camera permission is off.\nYou can still pick a photo from the gallery.",
                color = Lighter, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(32.dp)
            )
        }

        // Frame: dims the area outside, corners can be dragged. Swipes elsewhere still change pages.
        frame?.let { f ->
            val handlePx = with(density) { 40.dp.toPx() }
            val minPx = with(density) { 120.dp.toPx() }
            ScanFrame(
                f,
                Modifier.fillMaxSize().pointerInput(bounds) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cur = frame ?: return@awaitEachGesture
                        val corner = when {
                            (down.position - cur.topLeft).getDistance() < handlePx -> 1
                            (down.position - cur.topRight).getDistance() < handlePx -> 2
                            (down.position - cur.bottomLeft).getDistance() < handlePx -> 3
                            (down.position - cur.bottomRight).getDistance() < handlePx -> 4
                            else -> 0
                        }
                        if (corner == 0) return@awaitEachGesture
                        down.consume()
                        drag(down.id) { change ->
                            frame?.let { frame = resizeFrame(it, corner, change.position, bounds, minPx) }
                            change.consume()
                        }
                    }
                }
            )
        }

        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            OculusTopBar(nav, tint = Color.White)
            Text(
                if (canScan) "$remaining of ${ScanQuota.MAX} scans left today" else "No scans left today",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
            Text(
                "‹ History   ·   Type notes ›",
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Drag the corners to fit the music",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Icon(Icons.Rounded.Image, "Gallery", tint = Color.White) }

                ShutterButton(enabled = hasPermission && canScan) {
                    capture(ctx, imageCapture, onError) { bmp ->
                        val f = frame
                        onImage(if (f != null) cropToFrame(bmp, viewSize, f) else bmp)
                    }
                }

                IconButton(onClick = { torchOn = !torchOn }) {
                    Icon(if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, "Flash", tint = Color.White)
                }
            }
        }
    }
}

/** coerceIn that never throws: if the range is empty it returns [lo]. */
private fun Float.clampSafe(lo: Float, hi: Float): Float = if (lo > hi) lo else coerceIn(lo, hi)

/** Moves only the dragged corner; the opposite edges stay put, so the range can never be empty (no crash). */
private fun resizeFrame(f: Rect, corner: Int, p: Offset, b: Rect, min: Float): Rect {
    var l = f.left
    var t = f.top
    var r = f.right
    var bt = f.bottom
    if (corner == 1 || corner == 3) l = p.x.clampSafe(b.left, r - min)
    if (corner == 2 || corner == 4) r = p.x.clampSafe(l + min, b.right)
    if (corner == 1 || corner == 2) t = p.y.clampSafe(b.top, bt - min)
    if (corner == 3 || corner == 4) bt = p.y.clampSafe(t + min, b.bottom)
    return Rect(l, t, r, bt)
}

/** Maps the on-screen frame onto the photo (PreviewView FILL_CENTER) and crops to it. */
private fun cropToFrame(bmp: Bitmap, view: IntSize, f: Rect): Bitmap {
    if (view.width == 0 || view.height == 0) return bmp
    val scale = max(view.width.toFloat() / bmp.width, view.height.toFloat() / bmp.height)
    val ox = (view.width - bmp.width * scale) / 2
    val oy = (view.height - bmp.height * scale) / 2
    val l = ((f.left - ox) / scale).toInt().coerceIn(0, bmp.width - 1)
    val t = ((f.top - oy) / scale).toInt().coerceIn(0, bmp.height - 1)
    val r = ((f.right - ox) / scale).toInt().coerceIn(l + 1, bmp.width)
    val b = ((f.bottom - oy) / scale).toInt().coerceIn(t + 1, bmp.height)
    if (r - l < 50 || b - t < 50) return bmp
    return Bitmap.createBitmap(bmp, l, t, r - l, b - t)
}

@Composable
private fun ScanFrame(f: Rect, modifier: Modifier) {
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val arm = 30.dp.toPx()
        val sw = 4.dp.toPx()
        // Dim everything outside the frame
        drawRect(Color.Black.copy(alpha = 0.35f))
        drawRect(Color.Transparent, topLeft = f.topLeft, size = Size(f.width, f.height), blendMode = BlendMode.Clear)
        drawRect(Color.White.copy(alpha = 0.06f), topLeft = f.topLeft, size = Size(f.width, f.height))
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(Color.White, Offset(x, y), Offset(x + dx * arm, y), sw, StrokeCap.Round)
            drawLine(Color.White, Offset(x, y), Offset(x, y + dy * arm), sw, StrokeCap.Round)
        }
        corner(f.left, f.top, 1f, 1f)
        corner(f.right, f.top, -1f, 1f)
        corner(f.left, f.bottom, 1f, -1f)
        corner(f.right, f.bottom, -1f, -1f)
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(76.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Lighter, Base, Darker)))
            .border(3.dp, Color.White.copy(alpha = 0.6f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    )
}

private fun capture(ctx: Context, ic: ImageCapture, onError: (String) -> Unit, onImage: (Bitmap) -> Unit) {
    ic.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            val bmp = ImageUtils.rotate(image.toBitmap(), image.imageInfo.rotationDegrees)
            image.close()
            onImage(bmp)
        }

        override fun onError(exception: ImageCaptureException) {
            onError(exception.message ?: "Capture failed")
        }
    })
}
