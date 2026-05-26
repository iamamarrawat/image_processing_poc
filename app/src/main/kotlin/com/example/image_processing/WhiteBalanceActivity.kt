package com.example.image_processing

import android.Manifest
import android.graphics.*
import android.os.Bundle
import android.os.SystemClock
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import org.opencv.core.CvType
import org.opencv.core.Scalar
import java.io.OutputStream

class WhiteBalanceActivity : ComponentActivity() {

    private lateinit var cameraExecutor:
            ExecutorService

    private var previewViewRef:
            PreviewView? = null

    private val detectionText =
        mutableStateOf("Detecting...")

    private val processedBitmapState =
        mutableStateOf<Bitmap?>(null)

    private var lastFaceDetectedTime = 0L

    private var lastStableText =
        "Detecting..."

    private val detector by lazy {

        val options =
            FaceDetectorOptions.Builder()

                .setPerformanceMode(
                    FaceDetectorOptions
                        .PERFORMANCE_MODE_FAST
                )

                .setLandmarkMode(
                    FaceDetectorOptions
                        .LANDMARK_MODE_ALL
                )

                .setClassificationMode(
                    FaceDetectorOptions
                        .CLASSIFICATION_MODE_NONE
                )

                .setMinFaceSize(0.15f)

                .enableTracking()

                .build()

        FaceDetection.getClient(options)
    }

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts
                .RequestPermission()
        ) { granted ->

            if (granted) {

                setCameraContent()

            } else {

                Toast.makeText(
                    this,
                    "Camera Permission Denied",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {

        super.onCreate(savedInstanceState)

        OpenCVLoader.initDebug()

        cameraExecutor =
            Executors.newSingleThreadExecutor()

        permissionLauncher.launch(
            Manifest.permission.CAMERA
        )
    }

    private fun setCameraContent() {

        setContent {

            val context = this

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {

                Row(
                    modifier = Modifier
                        .weight(1f)
                ) {

                    // RAW CAMERA
                    Box(
                        modifier = Modifier
                            .weight(1f)
                    ) {

                        CameraPreview {

                            previewViewRef = it

                            startCamera(it)
                        }

                        Text(
                            text = "RAW",

                            color = Color.White,

                            modifier = Modifier
                                .align(
                                    Alignment.TopCenter
                                )
                                .background(Color.Black)
                                .padding(8.dp)
                        )
                    }

                    // WHITE BALANCE
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(Color.Black),

                        contentAlignment =
                            Alignment.Center
                    ) {

                        processedBitmapState.value?.let {

                            Image(
                                bitmap =
                                    it.asImageBitmap(),

                                contentDescription =
                                    null,

                                modifier =
                                    Modifier.fillMaxSize()
                            )
                        }

                        Text(
                            text = "WHITE BALANCE",

                            color = Color.White,

                            modifier = Modifier
                                .align(
                                    Alignment.TopCenter
                                )
                                .background(Color.Black)
                                .padding(8.dp)
                        )
                    }
                }

                // SAVE BUTTON
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .padding(12.dp),

                    horizontalArrangement =
                        Arrangement.Center
                ) {

                    Button(
                        onClick = {

                            processedBitmapState.value?.let {

                                saveBitmapToGallery(
                                    context,
                                    it
                                )
                            }
                        }
                    ) {

                        Text("Save Processed Image")
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .padding(12.dp)
                ) {

                    val scrollState =
                        rememberScrollState()

                    Text(
                        text =
                            detectionText.value,

                        color =
                            Color.White,

                        fontSize =
                            14.sp,

                        modifier = Modifier
                            .height(220.dp)
                            .verticalScroll(
                                scrollState
                            )
                    )
                }
            }
        }
    }

    private fun startCamera(
        previewView: PreviewView
    ) {

        val cameraProviderFuture =
            ProcessCameraProvider
                .getInstance(this)

        cameraProviderFuture.addListener({

            val cameraProvider =
                cameraProviderFuture.get()

            val preview =
                Preview.Builder()
                    .build()
                    .also {

                        it.setSurfaceProvider(
                            previewView.surfaceProvider
                        )
                    }

            val imageAnalysis =
                ImageAnalysis.Builder()

                    .setTargetResolution(
                        Size(320, 240)
                    )

                    .setBackpressureStrategy(
                        ImageAnalysis
                            .STRATEGY_KEEP_ONLY_LATEST
                    )

                    .build()

            imageAnalysis.setAnalyzer(
                cameraExecutor,
                FaceAnalyzer()
            )

            try {

                cameraProvider.unbindAll()

                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview,
                    imageAnalysis
                )

            } catch (e: Exception) {

                e.printStackTrace()
            }

        }, ContextCompat.getMainExecutor(this))
    }

    inner class FaceAnalyzer :
        ImageAnalysis.Analyzer {

        override fun analyze(
            imageProxy: ImageProxy
        ) {

            val mediaImage =
                imageProxy.image

            if (mediaImage == null) {

                imageProxy.close()
                return
            }

            val image =
                InputImage.fromMediaImage(
                    mediaImage,
                    imageProxy.imageInfo.rotationDegrees
                )

            detector.process(image)

                .addOnSuccessListener { faces ->

                    val previewBitmap =
                        previewViewRef?.bitmap

                    if (
                        faces.isNotEmpty() &&
                        previewBitmap != null
                    ) {

                        lastFaceDetectedTime =
                            SystemClock.elapsedRealtime()

                        val face =
                            faces[0]

                        val processed =
                            applyWhiteBalanceToFace(
                                previewBitmap,
                                face,
                                imageProxy
                            )

                        processedBitmapState.value =
                            mirrorBitmap(processed)

                        val result =
                            getFaceGuidance(
                                face,
                                faces.size,
                                imageProxy
                            )

                        lastStableText =
                            result

                        runOnUiThread {

                            detectionText.value =
                                result
                        }

                    } else {

                        val current =
                            SystemClock.elapsedRealtime()

                        processedBitmapState.value =
                            previewBitmap?.let {
                                mirrorBitmap(it)
                            }

                        runOnUiThread {

                            if (
                                current -
                                lastFaceDetectedTime < 1200
                            ) {

                                detectionText.value =
                                    lastStableText

                            } else {

                                detectionText.value =
                                    "No Face Found"
                            }
                        }
                    }
                }

                .addOnFailureListener {

                    it.printStackTrace()
                }

                .addOnCompleteListener {

                    imageProxy.close()
                }
        }
    }

    private fun getFaceGuidance(
        face: Face,
        totalFaces: Int,
        imageProxy: ImageProxy
    ): String {

        val bounds =
            face.boundingBox

        val frameCenterX =
            imageProxy.width / 2

        val faceCenterX =
            bounds.centerX()

        val yaw =
            abs(face.headEulerAngleY)

        val pitch =
            abs(face.headEulerAngleX)

        val noseBase =
            face.getLandmark(
                FaceLandmark.NOSE_BASE
            )?.position

        val mouthBottom =
            face.getLandmark(
                FaceLandmark.MOUTH_BOTTOM
            )?.position

        val mouthLeft =
            face.getLandmark(
                FaceLandmark.MOUTH_LEFT
            )?.position

        val mouthRight =
            face.getLandmark(
                FaceLandmark.MOUTH_RIGHT
            )?.position

        val mouthStatus = when {

            yaw > 20f || pitch > 20f -> {

                "Face Not Straight"
            }

            noseBase == null -> {

                "Face Not Clear"
            }

            mouthBottom == null ||
                    mouthLeft == null ||
                    mouthRight == null -> {

                "Mouth Covered"
            }

            else -> {

                val mouthWidth =
                    abs(
                        mouthRight.x -
                                mouthLeft.x
                    )

                val mouthHeight =
                    abs(
                        mouthBottom.y -
                                noseBase.y
                    )

                if (
                    mouthWidth < 35f ||
                    mouthHeight < 25f
                ) {

                    "Mouth Possibly Covered"

                } else {

                    "Mouth Visible"
                }
            }
        }

        val facePosition = when {

            faceCenterX <
                    frameCenterX - 60 -> {

                "Move Face Right"
            }

            faceCenterX >
                    frameCenterX + 60 -> {

                "Move Face Left"
            }

            else -> {

                "Face Centered"
            }
        }

        return """
            Persons In Frame:
            $totalFaces
            
            Mouth Status:
            $mouthStatus
            
            Face Position:
            $facePosition
            
            Head Yaw:
            ${face.headEulerAngleY}
            
            Head Pitch:
            ${face.headEulerAngleX}
        """.trimIndent()
    }

    override fun onDestroy() {

        super.onDestroy()

        cameraExecutor.shutdown()

        detector.close()
    }
}

private fun mirrorBitmap(
    bitmap: Bitmap
): Bitmap {

    val matrix = Matrix()

    matrix.preScale(
        -1f,
        1f
    )

    return Bitmap.createBitmap(
        bitmap,
        0,
        0,
        bitmap.width,
        bitmap.height,
        matrix,
        true
    )
}

private fun saveBitmapToGallery(
    context: android.content.Context,
    bitmap: Bitmap
) {

    try {

        val filename =
            "WB_${System.currentTimeMillis()}.jpg"

        val resolver =
            context.contentResolver

        val contentValues =
            ContentValues().apply {

                put(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    filename
                )

                put(
                    MediaStore.MediaColumns.MIME_TYPE,
                    "image/jpeg"
                )

                if (
                    Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.Q
                ) {

                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "Pictures/WhiteBalance"
                    )
                }
            }

        val imageUri =
            resolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )

        imageUri?.let { uri ->

            val outputStream:
                    OutputStream? =
                resolver.openOutputStream(uri)

            outputStream?.use {

                bitmap.compress(
                    Bitmap.CompressFormat.JPEG,
                    95,
                    it
                )
            }

            Toast.makeText(
                context,
                "Image Saved",
                Toast.LENGTH_SHORT
            ).show()

        } ?: run {

            Toast.makeText(
                context,
                "Failed To Save",
                Toast.LENGTH_SHORT
            ).show()
        }

    } catch (e: Exception) {

        e.printStackTrace()

        Toast.makeText(
            context,
            "Save Failed",
            Toast.LENGTH_SHORT
        ).show()
    }
}
private fun applyWhiteBalanceToFace(
    bitmap: Bitmap,
    face: Face,
    imageProxy: ImageProxy
): Bitmap {

    var faceBitmap: Bitmap? = null
    var processedFace: Bitmap? = null
    val src = Mat()
    val rgb = Mat()
    val rgbFloat = Mat()
    val channels = ArrayList<Mat>()

    return try {
        val outputBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true)

        // --- Coordinate mapping (unchanged, just compacted) ---
        val scaleX = bitmap.width.toFloat() / imageProxy.height.toFloat()
        val scaleY = bitmap.height.toFloat() / imageProxy.width.toFloat()
        val mappedLeft = ((imageProxy.height - face.boundingBox.right) * scaleX).toInt()
        val mappedTop = (face.boundingBox.top * scaleY).toInt()
        val mappedRight = ((imageProxy.height - face.boundingBox.left) * scaleX).toInt()
        val mappedBottom = (face.boundingBox.bottom * scaleY).toInt()

        val padding = 20
        val left = (mappedLeft - padding).coerceAtLeast(0)
        val top = (mappedTop - padding).coerceAtLeast(0)
        val right = (mappedRight + padding).coerceAtMost(bitmap.width)
        val bottom = (mappedBottom + padding).coerceAtMost(bitmap.height)
        val width = right - left
        val height = bottom - top
        if (width <= 0 || height <= 0) return bitmap

        faceBitmap = Bitmap.createBitmap(bitmap, left, top, width, height)
        Utils.bitmapToMat(faceBitmap, src)
        Imgproc.cvtColor(src, rgb, Imgproc.COLOR_RGBA2RGB)

        // Work in float to avoid clipping during gain.
        rgb.convertTo(rgbFloat, CvType.CV_32FC3)

        // --- Sample a tight central patch (forehead + cheeks region) ---
        // Take the middle 40% horizontally and the upper-middle 40% vertically.
        // This excludes hair, neckline, ears, and most of the background.
        val patchX = (width * 0.30).toInt()
        val patchY = (height * 0.25).toInt()
        val patchW = (width * 0.40).toInt().coerceAtLeast(1)
        val patchH = (height * 0.40).toInt().coerceAtLeast(1)
        val patch = Mat(rgbFloat, org.opencv.core.Rect(patchX, patchY, patchW, patchH))

        // --- Shades of Gray (Minkowski p-norm), p = 6 ---
        // For p=1 this is Gray World; p=∞ is Max-RGB (white patch).
        // p=6 is the Finlayson/Trezzi sweet spot for real-world scenes.
        val p = 6.0 // 2.0, 4.0, 6.0, 8.0
        val patchChannels = ArrayList<Mat>()
        Core.split(patch, patchChannels)

        fun pNormMean(m: Mat): Double {
            val powered = Mat()
            Core.pow(m, p, powered)
            val mean = Core.mean(powered).`val`[0]
            powered.release()
            return Math.pow(mean, 1.0 / p)
        }

        val rNorm = pNormMean(patchChannels[0])
        val gNorm = pNormMean(patchChannels[1])
        val bNorm = pNormMean(patchChannels[2])
        patchChannels.forEach { it.release() }

        // Normalize gains so the brightest channel stays put (prevents global brightening/clipping).
        val maxNorm = maxOf(rNorm, gNorm, bNorm).coerceAtLeast(1e-6)
        var rGain = maxNorm / rNorm.coerceAtLeast(1e-6)
        var gGain = maxNorm / gNorm.coerceAtLeast(1e-6)
        var bGain = maxNorm / bNorm.coerceAtLeast(1e-6)

        // Clamp gains so a single bad frame can't produce a cartoon cast.
        val gainMin = 0.7
        val gainMax = 1.4
        rGain = rGain.coerceIn(gainMin, gainMax)
        gGain = gGain.coerceIn(gainMin, gainMax)
        bGain = bGain.coerceIn(gainMin, gainMax)

        // Apply gains in float space, then clip to [0, 255] and convert back to 8-bit.
        Core.split(rgbFloat, channels)
        Core.multiply(channels[0], Scalar(rGain), channels[0])
        Core.multiply(channels[1], Scalar(gGain), channels[1])
        Core.multiply(channels[2], Scalar(bGain), channels[2])
        Core.merge(channels, rgbFloat)
        Core.min(rgbFloat, Scalar(255.0, 255.0, 255.0), rgbFloat)
        Core.max(rgbFloat, Scalar(0.0, 0.0, 0.0), rgbFloat)
        rgbFloat.convertTo(rgb, CvType.CV_8UC3)

        processedFace = Bitmap.createBitmap(rgb.cols(), rgb.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(rgb, processedFace)

        // --- Feathered blend back into the original ---
        // Build a soft elliptical alpha mask so the corrected region fades into the rest.
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(mask)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            maskFilter = BlurMaskFilter(
                (minOf(width, height) * 0.15f).coerceAtLeast(4f),
                BlurMaskFilter.Blur.NORMAL
            )
        }
        maskCanvas.drawOval(
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            maskPaint
        )

        // Composite: processed face masked by the soft ellipse, drawn over original.
        val layer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val layerCanvas = Canvas(layer)
        layerCanvas.drawBitmap(processedFace, 0f, 0f, null)
        val maskingPaint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        layerCanvas.drawBitmap(mask, 0f, 0f, maskingPaint)

        Canvas(outputBitmap).drawBitmap(layer, left.toFloat(), top.toFloat(), null)

        mask.recycle()
        layer.recycle()

        outputBitmap
    } catch (e: Exception) {
        e.printStackTrace()
        bitmap
    } finally {
        src.release()
        rgb.release()
        rgbFloat.release()
        channels.forEach { it.release() }
        faceBitmap?.recycle()
        processedFace?.recycle()
    }
}