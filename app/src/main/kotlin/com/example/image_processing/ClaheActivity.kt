package com.example.image_processing

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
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
import org.opencv.core.Size as CvSize
import org.opencv.imgproc.Imgproc
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import androidx.compose.material3.Button
import java.io.OutputStream

class ClaheActivity : ComponentActivity() {

    private lateinit var cameraExecutor:
            ExecutorService

    private var previewViewRef:
            PreviewView? = null

    private val detectionText =
        mutableStateOf("Detecting...")

    private val processedBitmapState =
        mutableStateOf<Bitmap?>(null)

    private var lastMouthStatus =
        "Detecting"

    private var lastMouthUpdateTime = 0L

    private var lastFaceSeenTime = 0L

    private val FACE_TIMEOUT = 400L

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
                        .CLASSIFICATION_MODE_ALL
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

            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                                .background(
                                    Color.Black
                                )
                                .padding(8.dp)
                        )
                    }

                    // CLAHE FACE
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                Color.Black
                            ),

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
                            text = "CLAHE FACE",

                            color = Color.White,

                            modifier = Modifier
                                .align(
                                    Alignment.TopCenter
                                )
                                .background(
                                    Color.Black
                                )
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
                                    context = this@ClaheActivity,
                                    bitmap = it,
                                    folderName = "YourFolderName"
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
                        .background(
                            Color.Black
                        )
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
                            15.sp,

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
                        Size(480, 360)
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

                    // FACE FOUND
                    if (faces.isNotEmpty()) {

                        lastFaceSeenTime =
                            SystemClock.elapsedRealtime()

                        val face =
                            faces[0]

                        if (previewBitmap != null) {

                            val processed =
                                applyCLAHEToFace(
                                    previewBitmap,
                                    face,
                                    imageProxy
                                )

                            processedBitmapState.value =
                                processed
                        }

                        val result =
                            getFaceGuidance(
                                face,
                                faces.size,
                                imageProxy
                            )

                        runOnUiThread {

                            detectionText.value =
                                result
                        }

                    } else {

                        val now =
                            SystemClock.elapsedRealtime()

                        if (
                            now - lastFaceSeenTime >
                            FACE_TIMEOUT
                        ) {

                            processedBitmapState.value =
                                null

                            runOnUiThread {

                                detectionText.value =
                                    "No Face Found"
                            }
                        }
                    }
                }

                .addOnFailureListener {

                    runOnUiThread {

                        detectionText.value =
                            "Detection Failed"
                    }
                }

                .addOnCompleteListener {

                    imageProxy.close()
                }
        }
    }

    private fun applyCLAHEToFace(
        bitmap: Bitmap,
        face: Face,
        imageProxy: ImageProxy
    ): Bitmap {

        return try {

            val outputBitmap =
                bitmap.copy(
                    Bitmap.Config.ARGB_8888,
                    true
                )

            val scaleX =
                bitmap.width.toFloat() /
                        imageProxy.height.toFloat()

            val scaleY =
                bitmap.height.toFloat() /
                        imageProxy.width.toFloat()

            val mappedLeft =
                (
                        (
                                imageProxy.height -
                                        face.boundingBox.right
                                ) * scaleX
                        ).toInt()

            val mappedTop =
                (
                        face.boundingBox.top *
                                scaleY
                        ).toInt()

            val mappedRight =
                (
                        (
                                imageProxy.height -
                                        face.boundingBox.left
                                ) * scaleX
                        ).toInt()

            val mappedBottom =
                (
                        face.boundingBox.bottom *
                                scaleY
                        ).toInt()

            val padding = 40

            val left =
                (mappedLeft - padding)
                    .coerceAtLeast(0)

            val top =
                (mappedTop - padding)
                    .coerceAtLeast(0)

            val right =
                (mappedRight + padding)
                    .coerceAtMost(bitmap.width)

            val bottom =
                (mappedBottom + padding)
                    .coerceAtMost(bitmap.height)

            val width =
                right - left

            val height =
                bottom - top

            if (
                width <= 0 ||
                height <= 0
            ) {

                return bitmap
            }

            val faceBitmap =
                Bitmap.createBitmap(
                    bitmap,
                    left,
                    top,
                    width,
                    height
                )

            val src = Mat()

            Utils.bitmapToMat(
                faceBitmap,
                src
            )

            val lab = Mat()

            Imgproc.cvtColor(
                src,
                lab,
                Imgproc.COLOR_RGB2Lab
            )

            val channels =
                ArrayList<Mat>()

            Core.split(
                lab,
                channels
            )

            val clahe =
                Imgproc.createCLAHE()

            clahe.clipLimit = 0.5 // 0.5, 0.7, 1.0, 1.5, 2.0

            clahe.tilesGridSize =
                CvSize(8.0, 8.0)

            clahe.apply(
                channels[0],
                channels[0]
            )

            Core.merge(
                channels,
                lab
            )

            val result = Mat()

            Imgproc.cvtColor(
                lab,
                result,
                Imgproc.COLOR_Lab2RGB
            )

            val processedFace =
                Bitmap.createBitmap(
                    result.cols(),
                    result.rows(),
                    Bitmap.Config.ARGB_8888
                )

            Utils.matToBitmap(
                result,
                processedFace
            )

            val canvas =
                Canvas(outputBitmap)

            canvas.drawBitmap(
                processedFace,
                left.toFloat(),
                top.toFloat(),
                null
            )

            src.release()
            lab.release()
            result.release()

            channels.forEach {
                it.release()
            }

            outputBitmap

        } catch (e: Exception) {

            e.printStackTrace()

            bitmap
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
            abs(
                face.headEulerAngleY
            )

        val pitch =
            abs(
                face.headEulerAngleX
            )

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

            yaw > 20f ||
                    pitch > 20f -> {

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

        val finalMouthStatus =
            if (
                SystemClock.elapsedRealtime() -
                lastMouthUpdateTime < 500
            ) {

                lastMouthStatus

            } else {

                lastMouthStatus =
                    mouthStatus

                lastMouthUpdateTime =
                    SystemClock.elapsedRealtime()

                mouthStatus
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
            $finalMouthStatus
            
            Face Position:
            $facePosition
            
            Head Yaw:
            ${face.headEulerAngleY}
            
            Head Pitch:
            ${face.headEulerAngleX}
            
            Left Eye Open:
            ${face.leftEyeOpenProbability ?: 0f}
            
            Right Eye Open:
            ${face.rightEyeOpenProbability ?: 0f}
            
            Smile:
            ${face.smilingProbability ?: 0f}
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
    bitmap: Bitmap,
    folderName: String = "ProcessedImages"
) {

    try {

        val filename =
            "IMG_${System.currentTimeMillis()}.jpg"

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
                        "Pictures/$folderName"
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