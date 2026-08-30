package com.visionmate.edu.ui.home

import android.view.View
import android.view.ViewGroup
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.visionmate.edu.R
import com.visionmate.edu.ocr.PageImageLoader
import com.visionmate.edu.ui.theme.VisionMateCyan
import com.visionmate.edu.ui.theme.VisionMateGold
import java.io.File

@Composable
fun LiveCameraScreen(
    captureRequested: Boolean,
    isListening: Boolean,
    isBusy: Boolean,
    mathMode: Boolean,
    onCaptureConsumed: () -> Unit,
    onFrameCaptured: (android.graphics.Bitmap) -> Unit,
    onCaptureFailed: () -> Unit,
    onReadPage: () -> Unit,
    onExplainDiagram: () -> Unit,
    onSolveMath: () -> Unit,
    onSpeak: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        }
    }
    DisposableEffect(controller, lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }

    fun captureFrame() {
        val executor = ContextCompat.getMainExecutor(context)
        val file = File(context.cacheDir, "visionmate_capture_${System.nanoTime()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        controller.takePicture(
            options,
            executor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val bitmap = PageImageLoader.loadFromFile(file)
                    file.delete()
                    if (bitmap == null) {
                        onCaptureFailed()
                    } else {
                        onFrameCaptured(bitmap)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    file.delete()
                    onCaptureFailed()
                }
            }
        )
    }

    LaunchedEffect(captureRequested) {
        if (captureRequested) {
            onCaptureConsumed()
            captureFrame()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    this.controller = controller
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    contentDescription = null
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .semantics { hideFromAccessibility() }
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(
                    if (mathMode) R.string.live_camera_math_hint else R.string.live_camera_hint
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = VisionMateGold
            )
            FilledTonalButton(
                onClick = if (mathMode) onSolveMath else onExplainDiagram,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = VisionMateCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = stringResource(
                        if (mathMode) {
                            R.string.live_camera_math_button
                        } else {
                            R.string.live_camera_diagram_button
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalButton(
                    onClick = if (mathMode) onExplainDiagram else onSolveMath,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = VisionMateGold,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = stringResource(
                            if (mathMode) {
                                R.string.live_camera_diagram_button
                            } else {
                                R.string.live_camera_math_button
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                FilledTonalButton(
                    onClick = onReadPage,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = VisionMateGold,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = stringResource(R.string.live_camera_read_button),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onSpeak,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    border = BorderStroke(2.dp, VisionMateGold)
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = null,
                        tint = VisionMateGold
                    )
                    Text(
                        text = stringResource(
                            if (isListening) R.string.mic_label_listening else R.string.mic_label
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = VisionMateGold,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    border = BorderStroke(2.dp, VisionMateGold)
                ) {
                    Text(
                        text = stringResource(R.string.live_camera_close),
                        style = MaterialTheme.typography.labelLarge,
                        color = VisionMateGold
                    )
                }
            }
        }
    }
}
