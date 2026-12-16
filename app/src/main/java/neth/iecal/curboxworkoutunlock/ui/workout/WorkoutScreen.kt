package neth.iecal.curboxworkoutunlock.ui.workout

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import neth.iecal.curboxworkoutunlock.pose.Lm
import neth.iecal.curboxworkoutunlock.ui.components.AppIcons
import neth.iecal.curboxworkoutunlock.ui.components.ExerciseDemo
import neth.iecal.curboxworkoutunlock.ui.components.SegmentDisplay
import neth.iecal.curboxworkoutunlock.ui.theme.BarlowCondensed
import neth.iecal.curboxworkoutunlock.ui.theme.Gym
import neth.iecal.curboxworkoutunlock.workout.Phase
import neth.iecal.curboxworkoutunlock.workout.PlanStep
import neth.iecal.curboxworkoutunlock.workout.StatusKind
import neth.iecal.curboxworkoutunlock.workout.WorkoutSnapshot

@Composable
fun WorkoutScreen(vm: WorkoutViewModel, onGiveUp: () -> Unit, onDone: () -> Unit) {
    val snap = vm.snapshot ?: return
    var confirmStop by remember { mutableStateOf(false) }
    val running = snap.phase == Phase.ACTIVE || snap.phase == Phase.REST

    BackHandler(enabled = vm.outcome == Outcome.NONE) {
        if (running) confirmStop = true else onGiveUp()
    }

    CameraGate(onCancel = onGiveUp) {
        if (vm.noCamera) {
            CameraProblem(
                title = "Can't open the camera",
                body = "Close any other app that might be using it, then try again. " +
                    "Reps can only be counted while the camera can see you.",
                action = "Try again",
                onAction = vm::retryCamera,
                onCancel = onGiveUp,
            )
            return@CameraGate
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            key(vm.cameraAttempt) {
                PoseCamera(
                    frontCamera = vm.frontCamera,
                    onPose = vm::onPose,
                    onCameraMissing = vm::cameraMissing,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            SkeletonOverlay(vm.skeleton, Modifier.fillMaxSize())

            // Scrims keep text legible over any background.
            Box(
                Modifier.fillMaxWidth().height(140.dp).align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
            )

            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TopBar(
                    snap = snap,
                    voice = vm.voice,
                    windowLeftMs = vm.windowLeftMs,
                    onClose = { if (running) confirmStop = true else onGiveUp() },
                    onVoice = vm::toggleVoice,
                    onFlip = vm::flipCamera,
                )
                if (snap.phase == Phase.ACTIVE) StatusPill(snap)
            }

            if (snap.phase == Phase.ACTIVE && !snap.step.exercise.isHold) {
                RangeMeter(
                    progress = snap.progress,
                    high = snap.high,
                    tracked = snap.tracked,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp),
                )
            }

            if (snap.phase == Phase.ACTIVE) {
                Scoreboard(
                    snap,
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp),
                )
            }

            when {
                vm.outcome == Outcome.EXPIRED -> Panel { ExpiredPanel(onGiveUp) }
                snap.phase == Phase.DONE -> Panel { DonePanel(snap.steps, vm.unlockMode, vm.elapsedMs, onDone) }
                snap.phase == Phase.INTRO -> Panel {
                    StepPanel(snap, intro = true, windowLeftMs = vm.windowLeftMs, onStart = vm::begin)
                }
                snap.phase == Phase.REST -> Panel {
                    StepPanel(snap, intro = false, windowLeftMs = vm.windowLeftMs, onStart = vm::skipRest)
                }
            }
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Stop the workout?") },
            text = {
                Text(
                    if (vm.unlockMode) "Curbox stays locked. You can start again from the warning screen."
                    else "Your reps so far won't be saved."
                )
            },
            confirmButton = { TextButton(onClick = { confirmStop = false; onGiveUp() }) { Text("Stop") } },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep going") } },
        )
    }
}

// --- Camera permission --------------------------------------------------------------------

@Composable
private fun CameraGate(onCancel: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    fun hasCamera() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(hasCamera()) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        asked = true
    }
    LifecycleResumeEffect(Unit) {
        granted = hasCamera()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }
    if (granted) {
        content()
        return
    }
    val activity = context as? Activity
    val blocked = asked && activity != null &&
        !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
    CameraProblem(
        title = "Camera needed",
        body = "Your reps are counted by watching your movement through the camera. " +
            "Video is analysed on this phone and never saved or sent anywhere.",
        action = if (blocked) "Open settings" else "Allow camera",
        onAction = {
            if (blocked) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            } else {
                launcher.launch(Manifest.permission.CAMERA)
            }
        },
        onCancel = onCancel,
    )
}

@Composable
private fun CameraProblem(title: String, body: String, action: String, onAction: () -> Unit, onCancel: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(24.dp)) {
        Column(Modifier.align(Alignment.Center).widthIn(max = 480.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onAction,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(6.dp),
            ) { Text(action) }
            TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        }
    }
}

// --- Live overlay -------------------------------------------------------------------------

private val BONES = listOf(
    Lm.L_SHOULDER to Lm.R_SHOULDER, Lm.L_HIP to Lm.R_HIP,
    Lm.L_SHOULDER to Lm.L_HIP, Lm.R_SHOULDER to Lm.R_HIP,
    Lm.L_SHOULDER to Lm.L_ELBOW, Lm.L_ELBOW to Lm.L_WRIST,
    Lm.R_SHOULDER to Lm.R_ELBOW, Lm.R_ELBOW to Lm.R_WRIST,
    Lm.L_HIP to Lm.L_KNEE, Lm.L_KNEE to Lm.L_ANKLE,
    Lm.R_HIP to Lm.R_KNEE, Lm.R_KNEE to Lm.R_ANKLE,
)
private val JOINTS = intArrayOf(
    Lm.NOSE, Lm.L_SHOULDER, Lm.R_SHOULDER, Lm.L_ELBOW, Lm.R_ELBOW, Lm.L_WRIST, Lm.R_WRIST,
    Lm.L_HIP, Lm.R_HIP, Lm.L_KNEE, Lm.R_KNEE, Lm.L_ANKLE, Lm.R_ANKLE,
)

@Composable
private fun SkeletonOverlay(skeleton: Skeleton?, modifier: Modifier) {
    Canvas(modifier) {
        val s = skeleton ?: return@Canvas
        val b = s.body
        val color = when {
            !s.tracked -> Color.White.copy(alpha = 0.6f)
            s.formOk -> Gym.VideoGood
            else -> Gym.VideoWarn
        }
        val width = 5.dp.toPx()
        val shadow = Color.Black.copy(alpha = 0.35f)
        for ((a, c) in BONES) {
            if (!b.visible(a) || !b.visible(c)) continue
            val p1 = Offset(b.x[a], b.y[a]); val p2 = Offset(b.x[c], b.y[c])
            drawLine(shadow, p1, p2, width + 4.dp.toPx(), StrokeCap.Round)
            drawLine(color, p1, p2, width, StrokeCap.Round)
        }
        for (j in JOINTS) {
            if (!b.visible(j)) continue
            val p = Offset(b.x[j], b.y[j])
            drawCircle(shadow, 7.dp.toPx(), p)
            drawCircle(Color.White, 5.dp.toPx(), p)
        }
    }
}

// --- HUD ----------------------------------------------------------------------------------

@Composable
private fun TopBar(
    snap: WorkoutSnapshot,
    voice: Boolean,
    windowLeftMs: Long?,
    onClose: () -> Unit,
    onVoice: () -> Unit,
    onFlip: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIcon(Icons.Rounded.Close, "Stop workout", onClose)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(
                snap.step.exercise.title,
                style = MaterialTheme.typography.titleLarge.copy(shadow = OverVideo),
                color = Color.White,
            )
            val detail = buildList {
                if (snap.steps.size > 1) add("Exercise ${snap.stepIndex + 1} of ${snap.steps.size}")
                windowLeftMs?.let { add("${clock(it)} left to unlock") }
            }
            if (detail.isNotEmpty()) {
                val urgent = windowLeftMs != null && windowLeftMs < 120_000
                Text(
                    detail.joinToString(". "),
                    style = MaterialTheme.typography.labelMedium.copy(shadow = OverVideo),
                    color = if (urgent) Gym.VideoWarn else Color.White.copy(alpha = 0.8f),
                )
            }
        }
        RoundIcon(if (voice) AppIcons.VolumeUp else AppIcons.VolumeOff, if (voice) "Mute coach" else "Unmute coach", onVoice)
        Spacer(Modifier.width(8.dp))
        RoundIcon(AppIcons.CameraSwitch, "Switch camera", onFlip)
    }
}

/** Keeps light text legible over bright rooms and windows behind the user. */
private val OverVideo = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), blurRadius = 8f)

@Composable
private fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.4f), contentColor = Color.White) {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
    }
}

@Composable
private fun StatusPill(snap: WorkoutSnapshot) {
    val status = snap.status
    AnimatedContent(
        targetState = status,
        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
        label = "status",
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
    ) { s ->
        if (s == null) {
            Spacer(Modifier.height(1.dp))
            return@AnimatedContent
        }
        val (bg, fg) = when (s.kind) {
            StatusKind.INFO -> Gym.Rubber.copy(alpha = 0.88f) to Color.White
            StatusKind.WARN -> Gym.VideoWarn to Gym.Rubber
            StatusKind.REJECT -> Gym.Led to Color.White
        }
        Text(
            s.text,
            color = fg,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(bg)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** How far through the movement you are, with a notch at the depth that counts. */
@Composable
private fun RangeMeter(progress: Float, high: Float, tracked: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.width(16.dp).fillMaxHeight(0.38f)) {
            val r = CornerRadius(size.width / 2)
            drawRoundRect(Color.Black.copy(alpha = 0.35f), cornerRadius = r)
            val fill = size.height * progress.coerceIn(0f, 1f)
            if (tracked && fill > 0f) {
                drawRoundRect(
                    color = if (progress >= high) Gym.VideoGood else Color.White,
                    topLeft = Offset(0f, size.height - fill),
                    size = Size(size.width, fill),
                    cornerRadius = r,
                )
            }
            val y = size.height * (1f - high)
            val over = 5.dp.toPx()
            drawLine(Color.Black.copy(alpha = 0.4f), Offset(-over, y), Offset(size.width + over, y), 5.dp.toPx(), StrokeCap.Round)
            drawLine(Gym.VideoGood, Offset(-over, y), Offset(size.width + over, y), 3.dp.toPx(), StrokeCap.Round)
        }
        Spacer(Modifier.height(6.dp))
        Text("Range", style = MaterialTheme.typography.labelSmall.copy(shadow = OverVideo), color = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun Scoreboard(snap: WorkoutSnapshot, modifier: Modifier) {
    val ex = snap.step.exercise
    val target = snap.step.target
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(snap.repPulse) {
        if (snap.repPulse > 0) {
            pulse.snapTo(1.14f)
            pulse.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
    }
    var flash by remember { mutableStateOf(false) }
    LaunchedEffect(snap.rejectPulse) {
        if (snap.rejectPulse > 0) {
            flash = true
            delay(500)
            flash = false
        }
    }
    val edge by animateColorAsState(if (flash) Gym.Led else Color.White.copy(alpha = 0.08f), label = "edge")
    val digits = if (ex.isHold) clock(snap.heldMs) else snap.count.toString().padStart(target.toString().length.coerceAtLeast(2), ' ')
    val spoken = if (ex.isHold) "${snap.count} of $target seconds" else "${snap.count} of $target ${ex.unit(target)}"

    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Gym.Rubber.copy(alpha = 0.94f))
            .border(2.dp, edge, RoundedCornerShape(6.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SegmentDisplay(digits, digitHeight = 78.dp, modifier = Modifier.scale(pulse.value), spokenAs = spoken)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                if (ex.isHold) "of ${clock(target * 1000L)}" else "of $target",
                fontFamily = BarlowCondensed,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                color = Color.White,
            )
            Text(ex.unit(target), style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.height(8.dp))
            val fraction = if (ex.isHold) snap.heldMs / (target * 1000f) else snap.count / target.toFloat()
            Box(Modifier.width(96.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(Gym.Led))
            }
        }
    }
}

// --- Panels -------------------------------------------------------------------------------

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = true,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            ) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 22.dp)
                ) { content() }
            }
        }
    }
}

@Composable
private fun StepPanel(snap: WorkoutSnapshot, intro: Boolean, windowLeftMs: Long?, onStart: () -> Unit) {
    val step = if (intro) snap.step else snap.next ?: snap.step
    val index = if (intro) snap.stepIndex else snap.stepIndex + 1
    val plate = Gym.plate(step.exercise.region)

    Text(
        when {
            !intro -> "Next up"
            snap.steps.size > 1 -> "Exercise ${index + 1} of ${snap.steps.size}"
            else -> step.exercise.region.title
        },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(step.label.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.headlineLarge)
    Spacer(Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(112.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.background)
        ) {
            Box(Modifier.fillMaxWidth().height(5.dp).background(plate))
            ExerciseDemo(step.exercise, MaterialTheme.colorScheme.onSurface, Modifier.fillMaxSize().padding(10.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Set up", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(step.exercise.setup, style = MaterialTheme.typography.bodyMedium)
        }
    }

    val later = snap.steps.drop(index + 1)
    if (later.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text(
            "After that: " + later.joinToString(", ") { it.label },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (intro && windowLeftMs != null) {
        Spacer(Modifier.height(12.dp))
        Text(
            "Finish within ${clock(windowLeftMs)} and Curbox unlocks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(20.dp))
    Button(
        onClick = onStart,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            if (intro) "Start" else "Start now (${(snap.restLeftMs / 1000 + 1).coerceAtMost(10)})",
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun DonePanel(steps: List<PlanStep>, unlock: Boolean, elapsedMs: Long, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Gym.PlateGreen),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(if (unlock) "Unlocked" else "Workout complete", style = MaterialTheme.typography.headlineLarge)
    }
    Spacer(Modifier.height(12.dp))
    Text(
        steps.joinToString(", ") { it.label }.replaceFirstChar { it.uppercase() } +
            if (elapsedMs > 0) " in ${clock(elapsedMs)}." else ".",
        style = MaterialTheme.typography.bodyLarge,
    )
    Spacer(Modifier.height(20.dp))
    if (unlock) {
        Text("Returning to Curbox.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(6.dp)) {
            Text("Done", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ExpiredPanel(onClose: () -> Unit) {
    Text("Time's up", style = MaterialTheme.typography.headlineLarge)
    Spacer(Modifier.height(8.dp))
    Text(
        "Curbox only accepts a workout finished within 10 minutes of opening it. " +
            "Close this and start again from Curbox's warning screen.",
        style = MaterialTheme.typography.bodyLarge,
    )
    Spacer(Modifier.height(20.dp))
    OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(6.dp)) {
        Text("Close")
    }
}

/** 95_000 ms -> "1:35". */
fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
