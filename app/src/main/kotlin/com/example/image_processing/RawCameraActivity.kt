package com.example.image_processing

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.PointF
import android.os.Bundle
import android.os.SystemClock
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class RawCameraActivity : ComponentActivity() {

    private lateinit var cameraExecutor:
            ExecutorService

    private var lastAnalysisTime = 0L

    private var lastFaceDetectedTime = 0L

    private var lastStableText =
        "Detecting..."

    private val detectionText =
        mutableStateOf("Detecting...")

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

                .setContourMode(
                    FaceDetectorOptions
                        .CONTOUR_MODE_ALL
                )

                .setClassificationMode(
                    FaceDetectorOptions
                        .CLASSIFICATION_MODE_ALL
                )

                .enableTracking()

                .setMinFaceSize(0.15f)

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

        cameraExecutor =
            Executors.newSingleThreadExecutor()

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {

            setCameraContent()

        } else {

            permissionLauncher.launch(
                Manifest.permission.CAMERA
            )
        }
    }

    private fun setCameraContent() {

        setContent {

            Column(
                modifier = Modifier
                    .fillMaxSize()
            ) {

                Box(
                    modifier = Modifier
                        .weight(1f)
                ) {

                    CameraPreview {

                        startCamera(it)
                    }

                    Text(
                        text = "RAW CAMERA",

                        color = Color.White,

                        modifier = Modifier
                            .align(
                                Alignment.TopCenter
                            )
                            .background(Color.Black)
                            .padding(8.dp)
                    )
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
                            .height(260.dp)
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
                        Size(640, 480)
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

                detectionText.value =
                    "Camera Start Failed"
            }

        }, ContextCompat.getMainExecutor(this))
    }

    inner class FaceAnalyzer :
        ImageAnalysis.Analyzer {

        override fun analyze(
            imageProxy: ImageProxy
        ) {

            val currentTime =
                SystemClock.elapsedRealtime()

            if (
                currentTime -
                lastAnalysisTime < 80
            ) {

                imageProxy.close()
                return
            }

            lastAnalysisTime =
                currentTime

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

                    if (faces.isNotEmpty()) {

                        lastFaceDetectedTime =
                            SystemClock.elapsedRealtime()

                        val face =
                            faces[0]

                        val info =
                            getFaceDetails(
                                face,
                                faces.size,
                                imageProxy
                            )

                        lastStableText =
                            info

                        runOnUiThread {

                            detectionText.value =
                                info
                        }

                    } else {

                        val now =
                            SystemClock.elapsedRealtime()

                        runOnUiThread {

                            if (
                                now -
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

    private fun getFaceDetails(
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

        val leftEye =
            face.getLandmark(
                FaceLandmark.LEFT_EYE
            )?.position

        val rightEye =
            face.getLandmark(
                FaceLandmark.RIGHT_EYE
            )?.position

        val nose =
            face.getLandmark(
                FaceLandmark.NOSE_BASE
            )?.position

        val mouthLeft =
            face.getLandmark(
                FaceLandmark.MOUTH_LEFT
            )?.position

        val mouthRight =
            face.getLandmark(
                FaceLandmark.MOUTH_RIGHT
            )?.position

        val mouthBottom =
            face.getLandmark(
                FaceLandmark.MOUTH_BOTTOM
            )?.position

        val faceContourSize =
            face.getContour(
                FaceContour.FACE
            )?.points?.size ?: 0

        return """
            Persons In Frame:
            $totalFaces
            
            Tracking ID:
            ${face.trackingId}
            
            Face Position:
            $facePosition
            
            Bounding Box:
            ${face.boundingBox}
            
            Head Euler X:
            ${face.headEulerAngleX}
            
            Head Euler Y:
            ${face.headEulerAngleY}
            
            Head Euler Z:
            ${face.headEulerAngleZ}
            
            Left Eye Open:
            ${face.leftEyeOpenProbability ?: 0f}
            
            Right Eye Open:
            ${face.rightEyeOpenProbability ?: 0f}
            
            Smile Probability:
            ${face.smilingProbability ?: 0f}
            
            Left Eye:
            ${pointToText(leftEye)}
            
            Right Eye:
            ${pointToText(rightEye)}
            
            Nose Base:
            ${pointToText(nose)}
            
            Mouth Left:
            ${pointToText(mouthLeft)}
            
            Mouth Right:
            ${pointToText(mouthRight)}
            
            Mouth Bottom:
            ${pointToText(mouthBottom)}
            
            Face Contour Points:
            $faceContourSize
        """.trimIndent()
    }

    private fun pointToText(
        point: PointF?
    ): String {

        return if (point != null) {

            "x=${point.x}, y=${point.y}"

        } else {

            "Not Detected"
        }
    }

    override fun onDestroy() {

        super.onDestroy()

        cameraExecutor.shutdown()

        detector.close()
    }
}

@Composable
fun CameraPreview(
    onPreviewReady:
        (PreviewView) -> Unit
) {

    val context =
        LocalContext.current

    AndroidView(

        modifier =
            Modifier.fillMaxSize(),

        factory = {

            PreviewView(context).apply {

                scaleType =
                    PreviewView
                        .ScaleType
                        .FILL_CENTER

                onPreviewReady(this)
            }
        }
    )
}