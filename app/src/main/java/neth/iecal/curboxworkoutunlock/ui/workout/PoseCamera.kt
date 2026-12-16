package neth.iecal.curboxworkoutunlock.ui.workout

import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import neth.iecal.curboxworkoutunlock.pose.Body
import neth.iecal.curboxworkoutunlock.pose.Lm

/**
 * Camera preview with live pose detection. Poses arrive on the main thread in the preview's own
 * pixel coordinates (mirrored for the front camera, rotated with the screen), so they can be
 * drawn over the preview and measured directly. [onPose] gets null when nobody is in view, and
 * the preview's longer side, which is used to normalise smoothing.
 */
@Composable
fun PoseCamera(
    frontCamera: Boolean,
    onPose: (body: Body?, tMs: Long, scale: Float) -> Unit,
    onCameraMissing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnPose = rememberUpdatedState(onPose)
    val latestOnMissing = rememberUpdatedState(onCameraMissing)

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val detector = remember {
        PoseDetection.getClient(
            PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                .build()
        )
    }
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }

    DisposableEffect(lifecycleOwner, frontCamera) {
        val main = ContextCompat.getMainExecutor(context)
        val wanted = if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        runCatching { controller.cameraSelector = wanted }
        controller.setImageAnalysisAnalyzer(
            main,
            MlKitAnalyzer(listOf(detector), CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED, main) { result ->
                val pose = result.getValue(detector)
                val scale = maxOf(previewView.width, previewView.height).toFloat()
                latestOnPose.value(pose?.toBody(), SystemClock.elapsedRealtime(), scale)
            },
        )
        // CameraX throws on the main thread when the selected camera can't be opened (missing,
        // in use by another app, or blocked by policy). Report it instead of crashing.
        val bound = runCatching { controller.bindToLifecycle(lifecycleOwner) }.isSuccess
        previewView.controller = controller
        var disposed = false
        if (!bound) {
            latestOnMissing.value()
        } else {
            controller.initializationFuture.addListener({
                if (!disposed && !controller.hasCamera(wanted)) latestOnMissing.value()
            }, main)
        }
        onDispose {
            disposed = true
            // Unbind first: with no lifecycle owner, clearing the analyzer can't restart the camera.
            controller.unbind()
            runCatching { controller.clearImageAnalysisAnalyzer() }
        }
    }
    DisposableEffect(Unit) {
        onDispose { detector.close() }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

private fun Pose.toBody(): Body? {
    val landmarks = allPoseLandmarks
    if (landmarks.isEmpty()) return null
    val body = Body()
    for (lm in landmarks) {
        val i = lm.landmarkType
        if (i !in 0 until Lm.COUNT) continue
        body.x[i] = lm.position.x
        body.y[i] = lm.position.y
        body.v[i] = lm.inFrameLikelihood
    }
    return body
}
