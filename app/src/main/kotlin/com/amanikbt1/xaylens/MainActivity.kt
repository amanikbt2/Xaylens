package com.amanikbt1.xaylens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mediapipe.framework.image.MediaImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import androidx.annotation.RequiresApi
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

data class LensOption(
    val id: String,
    val name: String,
    val accent: Color,
)

private val starterLenses = listOf(
    LensOption("cat-mask", "Cat Mask", Color(0xFFF472B6)),
    LensOption("big-nose", "Big Nose", Color(0xFFF59E0B)),
    LensOption("normal", "Normal", Color(0xFFEEF2F7)),
)

class MainActivity : ComponentActivity() {
    private var cameraPermissionGranted by mutableStateOf(false)

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            cameraPermissionGranted = results[Manifest.permission.CAMERA] == true
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val hasCamera = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        cameraPermissionGranted = hasCamera

        if (!cameraPermissionGranted) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
        }

        setContent {
            XaylenseTheme {
                if (cameraPermissionGranted) {
                    CameraScreen()
                } else {
                    PermissionScreen {
                        permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                    }
                }
            }
        }
    }
}

@Composable
private fun XaylenseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = androidx.compose.material3.darkColorScheme(
            primary = Color(0xFFFFC400),
            background = Color(0xFF09090B),
            surface = Color(0xFF18181B),
        ),
        content = content,
    )
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Camera access", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(
                "Xaylense needs camera access for its live lens preview.",
                modifier = Modifier.padding(top = 12.dp),
                color = Color(0xFFA1A1AA),
            )
            Button(onClick = onRequest, modifier = Modifier.padding(top = 24.dp)) {
                Text("Grant permissions")
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    // FaceLandmarker VIDEO mode keeps temporal tracking state between frames.
    // Serialize analysis so frames cannot enter the same landmarker concurrently.
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val faceLandmarker = remember {
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
            .setRunningMode(RunningMode.VIDEO)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(0.35f)
            .setMinFacePresenceConfidence(0.35f)
            .setMinTrackingConfidence(0.35f)
            .setOutputFacialTransformationMatrixes(true)
            .build()
        FaceLandmarker.createFromOptions(context, options)
    }
    val lastAnalysisTimestamp = remember { AtomicLong(0L) }

    DisposableEffect(cameraExecutor, faceLandmarker) {
        onDispose {
            faceLandmarker.close()
            cameraExecutor.shutdown()
        }
    }

    var facing by remember { mutableStateOf(CameraSelector.LENS_FACING_FRONT) }
    var activeLens by remember { mutableStateOf(starterLenses.first { it.id == "big-nose" }) }
    var noseWarp by remember { mutableStateOf<NoseWarp?>(null) }
    var catMask by remember { mutableStateOf<CatMask?>(null) }
    var statusText by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "Preparing live pixel lens"
            } else {
                "Pixel lens needs Android 13+"
            }
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    previewView.scaleType = PreviewView.ScaleType.FILL_CENTER

    LaunchedEffect(previewView, facing) {
        noseWarp = null
        statusText = "Loading live camera"
        Log.i("XaylenseCamera", "Requesting ProcessCameraProvider")
        try {
            val providerFuture = ProcessCameraProvider.getInstance(context.applicationContext)
            providerFuture.addListener({
                statusText = "Configuring camera"
                Log.i("XaylenseCamera", "ProcessCameraProvider ready")
                try {
                val provider = providerFuture.get()
                provider.unbindAll()

                val targetRotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                val preview = Preview.Builder()
                    .setTargetRotation(targetRotation)
                    .build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    // MediaPipe's MediaImage input path requires RGBA_8888.
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setTargetResolution(android.util.Size(640, 480))
                    .build()
                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    val now = android.os.SystemClock.uptimeMillis()
                    val previous = lastAnalysisTimestamp.get()
                    if (now - previous < 45L || !lastAnalysisTimestamp.compareAndSet(previous, now)) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    val mediaImage = imageProxy.image
                    if (mediaImage == null) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    try {
                        val mpImage = MediaImageBuilder(mediaImage).build()
                        val processingOptions = ImageProcessingOptions.builder()
                            .setRotationDegrees(imageProxy.imageInfo.rotationDegrees)
                            .build()
                        val result = faceLandmarker.detectForVideo(mpImage, processingOptions, now)
                        val face = result.faceLandmarks().firstOrNull()
                        val sourceWidth = if (imageProxy.imageInfo.rotationDegrees % 180 == 0) imageProxy.width else imageProxy.height
                        val sourceHeight = if (imageProxy.imageInfo.rotationDegrees % 180 == 0) imageProxy.height else imageProxy.width
                        val previewWidth = previewView.width.toFloat()
                        val previewHeight = previewView.height.toFloat()
                        if (face != null && previewWidth > 0f && previewHeight > 0f) {
                            val mapper = CameraPreviewMapper(
                                sourceWidth = sourceWidth,
                                sourceHeight = sourceHeight,
                                viewWidth = previewWidth,
                                viewHeight = previewHeight,
                                mirrored = facing == CameraSelector.LENS_FACING_FRONT,
                            )
                            val points = face.map { landmark ->
                                mapper.mapPoint(PreviewPoint(landmark.x() * sourceWidth, landmark.y() * sourceHeight))
                            }
                            catMask = CatMask(points)
                            val nose = points.getOrNull(1)
                            val left = points.getOrNull(234)
                            val right = points.getOrNull(454)
                            noseWarp = if (nose != null && left != null && right != null) {
                                // Keep the warp focused on the center of the nose instead of
                                // stretching most of the mid-face.
                                NoseWarp(nose.x, nose.y, kotlin.math.hypot(right.x - left.x, right.y - left.y) * 0.32f)
                            } else null
                            statusText = "Face mesh tracked · ${face.size} points"
                        } else {
                            catMask = null
                            noseWarp = null
                            statusText = "Searching face"
                        }
                    } catch (error: Exception) {
                        Log.w("XaylenseCamera", "Face mesh tracking failed", error)
                        catMask = null
                        noseWarp = null
                        val detail = error.localizedMessage
                            ?.takeIf { it.isNotBlank() }
                            ?: error.javaClass.simpleName
                        statusText = "Face tracking error: $detail"
                    } finally {
                        imageProxy.close()
                    }
                }

                val selector = CameraSelector.Builder()
                    .requireLensFacing(facing)
                    .build()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    analysis,
                )
                statusText = "Live camera ready"
                errorText = null
                Log.i("XaylenseCamera", "Camera bound successfully")
                } catch (error: Exception) {
                    Log.e("XaylenseCamera", "Camera binding failed", error)
                    errorText = error.message ?: "Unable to start camera"
                    statusText = "Camera unavailable"
                }
            }, ContextCompat.getMainExecutor(context))
        } catch (error: Exception) {
            Log.e("XaylenseCamera", "Camera provider initialization failed", error)
            errorText = error.message ?: "Unable to initialize camera"
            statusText = "Camera unavailable"
        }
    }

    Scaffold(
        containerColor = Color.Black,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize(),
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                BigNoseLiveEffect(
                    previewView = previewView,
                    warp = noseWarp.takeIf { activeLens.id == "big-nose" },
                )
            }
            if (activeLens.id == "big-nose") {
                NoseTrackingDebugOverlay(noseWarp)
            }
            if (activeLens.id == "cat-mask") {
                CatMaskOverlay(catMask)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (
                        activeLens.id == "big-nose" &&
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                    ) {
                        "Pixel lens needs Android 13+"
                    } else {
                        statusText
                    },
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .background(Color(0x9909090B), RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                IconButton(onClick = {
                    facing = if (facing == CameraSelector.LENS_FACING_FRONT) {
                        CameraSelector.LENS_FACING_BACK
                    } else {
                        CameraSelector.LENS_FACING_FRONT
                    }
                }) {
                    Text("↻", color = Color.White, fontSize = 24.sp)
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item { Box(modifier = Modifier.size(8.dp)) }
                    items(starterLenses) { lens ->
                        LensChip(
                            lens = lens,
                            selected = lens.id == activeLens.id,
                            onSelected = { activeLens = lens },
                        )
                    }
                }

            }

            errorText?.let { message ->
                Text(
                    text = message,
                    color = Color(0xFFFCA5A5),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color(0xCC09090B), RoundedCornerShape(12.dp))
                        .padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun LensChip(lens: LensOption, selected: Boolean, onSelected: () -> Unit) {
    Surface(
        onClick = onSelected,
        shape = CircleShape,
        color = if (selected) lens.accent else Color(0xCC09090B),
        border = if (selected) null else androidx.compose.foundation.BorderStroke(
            1.dp,
            lens.accent.copy(alpha = 0.8f),
        ),
    ) {
        Text(
            text = lens.name,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            color = if (selected) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

private data class NoseWarp(
    val centerX: Float,
    val centerY: Float,
    val radius: Float,
)

private data class CatMask(val points: List<PreviewPoint>)

@Composable
private fun CatMaskOverlay(mask: CatMask?) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val points = mask?.points ?: return@Canvas
        fun point(index: Int): PreviewPoint? = points.getOrNull(index)
        fun midpoint(a: Int, b: Int): PreviewPoint? {
            val first = point(a) ?: return null
            val second = point(b) ?: return null
            return PreviewPoint((first.x + second.x) / 2f, (first.y + second.y) / 2f)
        }
        val left = point(234) ?: return@Canvas
        val right = point(454) ?: return@Canvas
        val forehead = point(10) ?: return@Canvas
        val nose = point(1) ?: return@Canvas
        val faceWidth = kotlin.math.hypot(right.x - left.x, right.y - left.y)
        if (faceWidth < 1f) return@Canvas
        val axisX = (right.x - left.x) / faceWidth
        val axisY = (right.y - left.y) / faceWidth
        val normalX = axisY
        val normalY = -axisX
        fun local(origin: PreviewPoint, along: Float, up: Float) =
            androidx.compose.ui.geometry.Offset(
                origin.x + axisX * along + normalX * up,
                origin.y + axisY * along + normalY * up,
            )

        val ovalIndices = listOf(10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288, 397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136, 172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109)
        val facePath = Path()
        ovalIndices.mapNotNull(::point).forEachIndexed { index, p ->
            val x = p.x
            val y = p.y
            if (index == 0) facePath.moveTo(x, y) else facePath.lineTo(x, y)
        }
        facePath.close()
        drawPath(
            facePath,
            brush = Brush.radialGradient(
                colors = listOf(Color(0x66FFE6C7), Color(0x779C6A56), Color(0x88332231)),
                center = androidx.compose.ui.geometry.Offset(nose.x, nose.y),
                radius = faceWidth * 0.72f,
            ),
        )
        drawPath(facePath, Color(0xCCFFD9B5), style = Stroke(width = faceWidth * 0.018f))

        // Triangular ears are positioned from the tracked face width and forehead.
        listOf(-1f, 1f).forEach { side ->
            val base = local(forehead, side * faceWidth * 0.28f, faceWidth * 0.04f)
            val tip = local(forehead, side * faceWidth * 0.40f, faceWidth * 0.43f)
            val outer = local(forehead, side * faceWidth * 0.08f, faceWidth * 0.12f)
            val inner = local(forehead, side * faceWidth * 0.27f, faceWidth * 0.29f)
            val ear = Path().apply { moveTo(base.x, base.y); lineTo(tip.x, tip.y); lineTo(outer.x, outer.y); close() }
            drawPath(ear, Color(0xFF5B3A3A))
            drawPath(ear, Color(0xFFFFD8B5), style = Stroke(width = faceWidth * 0.018f))
            val innerEar = Path().apply { moveTo(outer.x, outer.y); lineTo(tip.x, tip.y); lineTo(inner.x, inner.y); close() }
            drawPath(innerEar, Color(0xFFE9899B))
        }

        listOf(midpoint(33, 133), midpoint(362, 263)).forEach { eye ->
            if (eye != null) {
                val radius = faceWidth * 0.045f
                drawCircle(Color(0xFF38252A), radius, androidx.compose.ui.geometry.Offset(eye.x, eye.y))
                drawCircle(Color.White, radius * 0.30f, androidx.compose.ui.geometry.Offset(eye.x - radius * 0.25f, eye.y - radius * 0.28f))
            }
        }
        val noseTip = local(nose, 0f, -faceWidth * 0.012f)
        val nosePath = Path().apply {
            moveTo(noseTip.x, noseTip.y)
            lineTo(noseTip.x - faceWidth * 0.035f, noseTip.y - faceWidth * 0.025f)
            lineTo(noseTip.x + faceWidth * 0.035f, noseTip.y - faceWidth * 0.025f)
            close()
        }
        drawPath(nosePath, Color(0xFFE87991))
        listOf(-1f, 1f).forEach { side ->
            val cheek = local(nose, side * faceWidth * 0.12f, -faceWidth * 0.015f)
            val end = local(nose, side * faceWidth * 0.34f, faceWidth * 0.015f)
            drawLine(Color(0xFF60434A), androidx.compose.ui.geometry.Offset(cheek.x, cheek.y), androidx.compose.ui.geometry.Offset(end.x, end.y), faceWidth * 0.009f)
            val lower = local(nose, side * faceWidth * 0.12f, -faceWidth * 0.055f)
            val lowerEnd = local(nose, side * faceWidth * 0.32f, -faceWidth * 0.11f)
            drawLine(Color(0xFF60434A), androidx.compose.ui.geometry.Offset(lower.x, lower.y), androidx.compose.ui.geometry.Offset(lowerEnd.x, lowerEnd.y), faceWidth * 0.009f)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class BigNoseLensRenderer(private val previewView: PreviewView) {
    private val shader = RuntimeShader(
        """
        uniform shader camera;
        uniform float2 center;
        uniform float radius;
        uniform float strength;

        half4 main(float2 p) {
            float2 delta = p - center;
            float distanceFromCenter = length(delta);
            if (distanceFromCenter >= radius || radius <= 0.0 || strength <= 0.0) {
                return camera.eval(p);
            }
            float normalizedDistance = distanceFromCenter / radius;
            float falloff = 1.0 - normalizedDistance * normalizedDistance;
            float scale = 1.0 - strength * falloff * falloff;
            return camera.eval(center + delta * scale);
        }
        """.trimIndent(),
    )

    private val renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "camera")
    private var effectTarget: View? = null
    private val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        attachEffectToPreviewTexture()
    }

    init {
        shader.setFloatUniform("center", 0f, 0f)
        shader.setFloatUniform("radius", 1f)
        shader.setFloatUniform("strength", 0f)
        previewView.addOnLayoutChangeListener(layoutListener)
        previewView.post { attachEffectToPreviewTexture() }
    }

    fun update(warp: NoseWarp?) {
        if (warp == null) {
            shader.setFloatUniform("strength", 0f)
        } else {
            shader.setFloatUniform("center", warp.centerX, warp.centerY)
            shader.setFloatUniform("radius", warp.radius.coerceAtLeast(1f))
            // A higher strength samples much closer to the nose center, creating
            // a noticeably stronger magnification while the radial falloff blends it out.
            shader.setFloatUniform("strength", 0.985f)
        }
        attachEffectToPreviewTexture()
        effectTarget?.invalidate()
    }

    fun clear() {
        previewView.removeOnLayoutChangeListener(layoutListener)
        effectTarget?.setRenderEffect(null)
        effectTarget = null
    }

    private fun attachEffectToPreviewTexture() {
        // COMPATIBLE mode renders through a TextureView. Applying the effect to
        // that child ensures the shader processes the camera pixels themselves.
        val target = findTextureView(previewView) ?: previewView
        if (target !== effectTarget) {
            effectTarget?.setRenderEffect(null)
            effectTarget = target
        }
        target.setRenderEffect(renderEffect)
    }

    private fun findTextureView(view: View): TextureView? {
        if (view is TextureView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findTextureView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }
}

@Composable
private fun NoseTrackingDebugOverlay(warp: NoseWarp?) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val nose = warp ?: return@Canvas
        val center = androidx.compose.ui.geometry.Offset(nose.centerX, nose.centerY)
        drawCircle(Color.Cyan, radius = 18f, center = center, style = Stroke(width = 3f))
        drawLine(Color.Cyan, androidx.compose.ui.geometry.Offset(center.x - 25f, center.y), androidx.compose.ui.geometry.Offset(center.x + 25f, center.y), 2f)
        drawLine(Color.Cyan, androidx.compose.ui.geometry.Offset(center.x, center.y - 25f), androidx.compose.ui.geometry.Offset(center.x, center.y + 25f), 2f)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun BigNoseLiveEffect(previewView: PreviewView, warp: NoseWarp?) {
    val renderer = remember(previewView) { BigNoseLensRenderer(previewView) }
    LaunchedEffect(renderer, warp) {
        renderer.update(warp)
    }
    DisposableEffect(renderer) {
        onDispose { renderer.clear() }
    }
}


