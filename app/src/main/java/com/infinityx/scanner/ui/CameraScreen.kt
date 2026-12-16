package com.infinityx.scanner.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PointF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.infinityx.scanner.scan.CornerTracker
import com.infinityx.scanner.scan.DocumentDetector
import com.infinityx.scanner.scan.ScanPage
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import java.io.File
import java.util.concurrent.Executors

private val RATIO_43 = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()

private fun ImageProxy.toUprightGray(): Mat {
    val plane = planes[0]
    val buf = plane.buffer
    val stride = plane.rowStride
    val mat = Mat(height, width, CvType.CV_8UC1)
    if (stride == width) {
        val bytes = ByteArray(width * height); buf.get(bytes); mat.put(0, 0, bytes)
    } else {
        val row = ByteArray(width)
        for (r in 0 until height) { buf.position(r * stride); buf.get(row, 0, width); mat.put(r, 0, row) }
    }
    val rot = imageInfo.rotationDegrees
    if (rot == 0) return mat
    val out = Mat()
    Core.rotate(mat, out, when (rot) { 90 -> Core.ROTATE_90_CLOCKWISE; 180 -> Core.ROTATE_180; else -> Core.ROTATE_90_COUNTERCLOCKWISE })
    mat.release()
    return out
}

@Composable
fun CameraGate(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    if (granted) content() else Column(
        Modifier.fillMaxSize().background(IX.Bg).padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.CameraAlt, null, tint = IX.Purple, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(16.dp))
        Text("Precisamos da câmera", style = MaterialTheme.typography.headlineMedium, color = IX.TextHigh)
        Spacer(Modifier.height(8.dp))
        Text(
            "O InfinityX usa a câmera para detectar e digitalizar seus documentos. Tudo é processado no seu aparelho.",
            color = IX.TextLow, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        GradientButton("Permitir câmera", Icons.Rounded.CameraAlt, { launcher.launch(Manifest.permission.CAMERA) })
        Spacer(Modifier.height(12.dp))
        GhostButton("Abrir configurações", Icons.Rounded.Settings, {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        })
    }
}

@Composable
fun CameraScreen(
    pageCount: Int, lastPage: ScanPage?,
    onCapture: (File, List<PointF>?) -> Unit, onImport: (Uri) -> Unit,
    onPages: () -> Unit, onLibrary: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tracker = remember { CornerTracker() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var corners by remember { mutableStateOf<List<PointF>?>(null) }
    var shown by remember { mutableStateOf<List<PointF>?>(null) }
    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var capturing by remember { mutableStateOf(false) }
    val detected = corners != null
    if (corners != null) shown = corners

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(RATIO_43).build()
    }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().setResolutionSelector(RATIO_43).build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                        .build()
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            var last = 0L
            analysis.setAnalyzer(analysisExecutor) { proxy ->
                try {
                    val now = SystemClock.uptimeMillis()
                    if (now - last >= 70) { // ~14 fps de análise: equilíbrio entre fluidez e bateria
                        last = now
                        val gray = proxy.toUprightGray()
                        val det = DocumentDetector.detect(gray)
                        gray.release()
                        val smooth = tracker.update(det)
                        mainHandler.post { corners = smooth }
                    }
                } catch (_: Throwable) {
                } finally { proxy.close() }
            }
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { if (future.isDone) future.get().unbindAll() }
            analysisExecutor.shutdown()
        }
    }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }

    fun shoot() {
        if (capturing) return
        capturing = true
        val file = File.createTempFile("cap_", ".jpg", context.cacheDir)
        val live = tracker.last()
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(r: ImageCapture.OutputFileResults) { capturing = false; onCapture(file, live) }
                override fun onError(e: ImageCaptureException) {
                    capturing = false
                    Toast.makeText(context, "Erro ao capturar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let(onImport) }

    Column(Modifier.fillMaxSize().background(Color.Black), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(Icons.Rounded.FolderOpen, "Meus PDFs", onLibrary)
            Spacer(Modifier.weight(1f))
            val dot by animateColorAsState(if (detected) IX.Purple else Color(0xFF6B6080), label = "dot")
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x99000000)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(8.dp))
                Text(if (detected) "Documento detectado" else "Aponte para um documento", color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.weight(1f))
            RoundIconButton(if (torch) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, "Flash", { torch = !torch },
                tint = if (torch) IX.Lilac else Color.White)
        }

        Box(Modifier.weight(1f, fill = false).fillMaxWidth().aspectRatio(3f / 4f)) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            val alpha by animateFloatAsState(if (detected) 1f else 0f, tween(180), label = "overlay")
            Canvas(Modifier.fillMaxSize()) {
                val c = shown ?: return@Canvas
                if (alpha <= 0.01f) return@Canvas
                val pts = c.map { Offset(it.x * size.width, it.y * size.height) }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close()
                }
                drawPath(path, IX.Purple.copy(alpha = 0.20f * alpha))
                drawPath(path, IX.Purple.copy(alpha = alpha), style = Stroke(width = 3.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
                pts.forEach {
                    drawCircle(Color.White.copy(alpha = alpha), 7.dp.toPx(), it)
                    drawCircle(IX.Purple.copy(alpha = alpha), 4.5.dp.toPx(), it)
                }
            }
            val flash by animateFloatAsState(if (capturing) 0.35f else 0f, tween(120), label = "flash")
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash)))
        }

        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(Icons.Rounded.PhotoLibrary, "Galeria", { gallery.launch("image/*") },
                size = 52.dp, container = IX.SurfaceHigh, tint = IX.Lilac)
            Shutter(active = detected, onClick = ::shoot)
            if (lastPage != null) {
                Box(Modifier.size(52.dp).clickable(onClick = onPages)) {
                    PageThumb(lastPage, 200, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                        .border(2.dp, IX.Purple, RoundedCornerShape(12.dp)).background(IX.Surface), ContentScale.Crop)
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(22.dp).clip(CircleShape).background(IX.Gradient),
                        contentAlignment = Alignment.Center
                    ) { Text("$pageCount", color = IX.OnPurple, style = MaterialTheme.typography.labelLarge) }
                }
            } else Spacer(Modifier.size(52.dp))
        }
    }
}

@Composable
private fun Shutter(active: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "shutter")
    val ring by animateColorAsState(if (active) IX.Purple else Color.White, label = "ring")
    Box(
        Modifier.size(78.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .border(4.dp, ring, CircleShape).padding(7.dp).clip(CircleShape)
            .background(if (active) IX.Gradient else SolidColor(Color.White))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    )
}
