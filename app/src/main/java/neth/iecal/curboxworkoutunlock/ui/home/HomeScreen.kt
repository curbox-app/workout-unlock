package neth.iecal.curboxworkoutunlock.ui.home

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import neth.iecal.curboxworkoutunlock.curbox.Curbox
import neth.iecal.curboxworkoutunlock.curbox.CurboxState
import neth.iecal.curboxworkoutunlock.ui.components.ExerciseDemo
import neth.iecal.curboxworkoutunlock.ui.components.SegmentDisplay
import neth.iecal.curboxworkoutunlock.ui.theme.Gym
import neth.iecal.curboxworkoutunlock.ui.workout.PracticeActivity
import neth.iecal.curboxworkoutunlock.workout.ExerciseType
import neth.iecal.curboxworkoutunlock.workout.PlanStep
import neth.iecal.curboxworkoutunlock.workout.WorkoutPlan

private val Corner = RoundedCornerShape(6.dp)

@Composable
fun HomeScreen(vm: HomeViewModel) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var building by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<WorkoutRow?>(null) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }
    // Launched for a result so Curbox can verify which app is asking.
    val approval = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.onPermissionResult()
    }
    val ready = (state as? CurboxState.Connected)?.ready == true
    fun practise(plan: WorkoutPlan) = context.startActivity(PracticeActivity.intent(context, plan))

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { insets ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp,
                top = insets.calculateTopPadding() + 28.dp,
                bottom = insets.calculateBottomPadding() + 40.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item { Header() }
            item {
                Spacer(Modifier.height(24.dp))
                ConnectionPanel(
                    state = state,
                    onChoose = vm::choose,
                    onChooseAgain = vm::chooseAgain,
                    onRetry = vm::onResume,
                    onAllow = {
                        val pkg = vm.curboxPackage ?: return@ConnectionPanel
                        try {
                            approval.launch(Intent(Curbox.ACTION_REQUEST_PERMISSION).setPackage(pkg))
                        } catch (e: ActivityNotFoundException) {
                            vm.onResume()
                        }
                    },
                )
            }
            item {
                Spacer(Modifier.height(36.dp))
                SectionTitle("Your workouts") {
                    TextButton(onClick = { building = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New workout")
                    }
                }
            }
            if (vm.workouts.isEmpty()) {
                item { EmptyWorkouts(onCreate = { building = true }) }
            } else {
                items(vm.workouts, key = { it.saved.id }) { row ->
                    WorkoutCard(
                        row = row,
                        ready = ready,
                        busy = vm.busy,
                        onTry = { row.plan?.let(::practise) },
                        onRemove = { removing = row },
                        onReRegister = { vm.reRegister(row) },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
            item {
                Spacer(Modifier.height(30.dp))
                HowTo()
            }
            item {
                Spacer(Modifier.height(36.dp))
                SectionTitle("Try an exercise")
                Text(
                    "Practise here first to find a good camera spot. Practice never unlocks anything.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.contentWidth(),
                )
                Spacer(Modifier.height(12.dp))
            }
            items(ExerciseType.entries.chunked(2)) { pair ->
                Row(Modifier.contentWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { e ->
                        ExerciseTile(e, Modifier.weight(1f)) {
                            practise(WorkoutPlan.Fixed(listOf(PlanStep(e, e.defaultTarget))))
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
            item {
                Spacer(Modifier.height(26.dp))
                Stats(vm.stats)
            }
        }
    }

    if (building) {
        WorkoutBuilderSheet(
            ready = ready,
            busy = vm.busy,
            exists = vm::exists,
            onDismiss = { building = false },
            onSave = { plan -> vm.create(plan) { building = false } },
        )
    }

    removing?.let { row ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove this workout?") },
            text = {
                Text(
                    "Curbox groups that use \"${row.saved.label}\" will stay locked until you choose " +
                        "another requirement for them in Curbox."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.remove(row); removing = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Keep it") } },
        )
    }
}

/** Keeps content to a readable column on tablets and in landscape. */
private fun Modifier.contentWidth() = widthIn(max = 640.dp).fillMaxWidth()

@Composable
private fun Header() {
    Column(Modifier.contentWidth()) {
        Text(
            "Workout Unlock",
            style = MaterialTheme.typography.displayLarge,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Curbox opens your blocked apps only after you've done the reps. The camera counts them, on this phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionTitle(title: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.contentWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        action()
    }
}

// --- Curbox connection --------------------------------------------------------------------

@Composable
private fun ConnectionPanel(
    state: CurboxState,
    onChoose: (neth.iecal.curboxworkoutunlock.curbox.CurboxInstall) -> Unit,
    onChooseAgain: () -> Unit,
    onRetry: () -> Unit,
    onAllow: () -> Unit,
) {
    val lamp: Color
    val title: String
    val body: String?
    when (state) {
        CurboxState.NotInstalled -> {
            lamp = Gym.Led; title = "Curbox isn't installed"
            body = "This app adds workouts to Curbox's unlock options. Install Curbox, then come back."
        }
        is CurboxState.ChooseInstall -> {
            lamp = Gym.PlateYellow; title = "Choose your Curbox"
            body = "More than one Curbox is installed. Pick the one whose blockers you use."
        }
        is CurboxState.Connecting -> {
            lamp = Gym.PlateYellow; title = "Connecting to ${state.install.label}"; body = null
        }
        is CurboxState.Unavailable -> {
            lamp = Gym.Led; title = "Can't reach ${state.install.label}"; body = state.reason
        }
        is CurboxState.Connected -> when {
            !state.supported -> {
                lamp = Gym.Led; title = "Update Curbox"
                body = "This Curbox uses API version ${state.version}. Workouts need version ${Curbox.MIN_VERSION} or newer."
            }
            !state.granted -> {
                lamp = Gym.PlateYellow; title = "Allow access in Curbox"
                body = "Curbox will ask you to approve this app. Approved apps can use all of Curbox's API, " +
                    "including turning blockers on and off. This app only adds and removes workouts."
            }
            else -> {
                lamp = Gym.PlateGreen; title = "Connected to ${state.install.label}"
                body = "Your workouts show up in Curbox as unlock requirements."
            }
        }
    }

    Column(
        Modifier
            .contentWidth()
            .clip(Corner)
            .background(Gym.Rubber)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(lamp))
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Gym.Chalk, modifier = Modifier.weight(1f))
            if (state is CurboxState.Connecting) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Gym.Chalk, strokeWidth = 2.dp)
            }
        }
        if (body != null) {
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Gym.Chalk.copy(alpha = 0.78f))
        }

        val darkButton = ButtonDefaults.buttonColors(containerColor = Gym.Chalk, contentColor = Gym.Rubber)
        when (state) {
            is CurboxState.ChooseInstall -> {
                Spacer(Modifier.height(12.dp))
                state.installs.forEach { install ->
                    Button(
                        onClick = { onChoose(install) },
                        colors = darkButton,
                        shape = Corner,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    ) { Text("${install.label} (${install.packageName})") }
                }
            }
            CurboxState.NotInstalled, is CurboxState.Unavailable -> {
                Spacer(Modifier.height(12.dp))
                Button(onClick = onRetry, colors = darkButton, shape = Corner) { Text("Check again") }
            }
            is CurboxState.Connected -> {
                if (state.supported && !state.granted) {
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onAllow, colors = darkButton, shape = Corner) { Text("Allow access") }
                }
                if (state.canChooseAnother) {
                    TextButton(onClick = onChooseAgain, contentPadding = PaddingValues(0.dp)) {
                        Text("Use a different Curbox", color = Gym.Chalk)
                    }
                }
            }
            is CurboxState.Connecting -> Unit
        }
    }
}

// --- Workouts -----------------------------------------------------------------------------

@Composable
private fun EmptyWorkouts(onCreate: () -> Unit) {
    Column(
        Modifier
            .contentWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, Corner)
            .padding(18.dp)
    ) {
        Text("No workouts yet", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Make one, say 15 squats, and Curbox can ask for it before opening a blocked app.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Button(onClick = onCreate, shape = Corner) { Text("Make a workout") }
    }
}

@Composable
private fun WorkoutCard(
    row: WorkoutRow,
    ready: Boolean,
    busy: Boolean,
    onTry: () -> Unit,
    onRemove: () -> Unit,
    onReRegister: () -> Unit,
) {
    val plan = row.plan
    val regions = when (plan) {
        is WorkoutPlan.Fixed -> plan.steps.map { it.exercise.region }
        is WorkoutPlan.Surprise -> plan.pool.map { it.region }.distinct()
        null -> emptyList()
    }
    Row(
        Modifier
            .contentWidth()
            .clip(Corner)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, Corner)
            .height(IntrinsicSize.Min)
    ) {
        // One plate-coloured band per exercise, like plates stacked on a bar.
        Column(Modifier.width(8.dp).fillMaxHeight()) {
            regions.forEach { Box(Modifier.weight(1f).fillMaxWidth().background(Gym.plate(it))) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                row.saved.label.removePrefix("Workout: ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(2.dp))
            val minutes = plan?.estimateSeconds()?.let { ((it + 59) / 60).coerceAtLeast(1) }
            val parts = buildList {
                if (plan is WorkoutPlan.Surprise) add("${plan.level.title}, new exercises every time")
                if (minutes != null) add("about $minutes min")
            }
            Text(
                parts.joinToString(", ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (row.inCurbox == false) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Not in Curbox right now. Groups that use it stay locked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onTry, shape = Corner, enabled = plan != null) { Text("Try it") }
                if (row.inCurbox == false && ready) {
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onReRegister, shape = Corner, enabled = !busy) { Text("Add back to Curbox") }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onRemove, enabled = !busy) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun HowTo() {
    Column(Modifier.contentWidth()) {
        SectionTitle("Turn it on in Curbox")
        val steps = listOf(
            "Open the blocker group you want to guard, such as an app blocker group.",
            "Open Warning Screen Configuration.",
            "Choose Require effort to unlock, then Require another app.",
            "Pick one of your workouts and save the group.",
        )
        steps.forEachIndexed { i, text ->
            Row(Modifier.padding(vertical = 5.dp)) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
                }
                Spacer(Modifier.width(12.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Don't add this app to a blocker, or Curbox won't be able to open the workout.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ExerciseTile(e: ExerciseType, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(Corner)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, Corner)
            .clickable(role = Role.Button, onClickLabel = "Try ${e.title.lowercase()}", onClick = onClick)
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(Gym.plate(e.region)))
        ExerciseDemo(
            e,
            MaterialTheme.colorScheme.onSurface,
            Modifier.fillMaxWidth().height(92.dp).padding(top = 8.dp),
            animate = false,
        )
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium)
            Text(
                e.region.title + if (e.quiet) ", quiet" else ", some jumping",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// --- Stats --------------------------------------------------------------------------------

@Composable
private fun Stats(stats: WeekStats) {
    Column(Modifier.contentWidth()) {
        SectionTitle("Last 7 days")
        if (stats.sessions == 0) {
            Text(
                "Nothing yet. Finished workouts show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().clip(Corner).background(Gym.Rubber).padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Counter(stats.unlocks, "unlocks")
            Counter(stats.sessions, "workouts")
            Counter(stats.minutes, "minutes")
        }
        Spacer(Modifier.height(12.dp))
        stats.byExercise.forEach { (e, n) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 4.dp, height = 18.dp).background(Gym.plate(e.region)))
                Spacer(Modifier.width(10.dp))
                Text(e.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (e.isHold) "${n}s" else "$n",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

@Composable
private fun Counter(value: Int, label: String) {
    Column(horizontalAlignment = Alignment.Start) {
        SegmentDisplay(value.coerceAtMost(999).toString().padStart(2, ' '), digitHeight = 34.dp, spokenAs = "$value $label")
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Gym.Chalk.copy(alpha = 0.75f))
    }
}
