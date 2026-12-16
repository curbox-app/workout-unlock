package neth.iecal.curboxworkoutunlock.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import neth.iecal.curboxworkoutunlock.ui.theme.Gym
import neth.iecal.curboxworkoutunlock.workout.ExerciseType
import neth.iecal.curboxworkoutunlock.workout.Level
import neth.iecal.curboxworkoutunlock.workout.PlanStep
import neth.iecal.curboxworkoutunlock.workout.WorkoutPlan

private val Corner = RoundedCornerShape(6.dp)

/** Above this, a workout is likely to overrun Curbox's 10 minute limit. */
private const val MAX_SECONDS = 9 * 60
private const val TIGHT_SECONDS = 6 * 60

private val PRESETS: List<List<PlanStep>> = listOf(
    listOf(PlanStep(ExerciseType.SQUAT, 15)),
    listOf(PlanStep(ExerciseType.OVERHEAD_PRESS, 15)),
    listOf(PlanStep(ExerciseType.PUSH_UP, 10), PlanStep(ExerciseType.SQUAT, 15)),
    listOf(PlanStep(ExerciseType.JUMPING_JACK, 30), PlanStep(ExerciseType.HIGH_KNEES, 30)),
    listOf(PlanStep(ExerciseType.SIT_UP, 15), PlanStep(ExerciseType.PLANK, 45)),
    listOf(PlanStep(ExerciseType.BURPEE, 6), PlanStep(ExerciseType.PUSH_UP, 10), PlanStep(ExerciseType.SQUAT, 15)),
)

private val DEFAULT_POOL = setOf(
    ExerciseType.SQUAT, ExerciseType.PUSH_UP, ExerciseType.JUMPING_JACK,
    ExerciseType.LUNGE, ExerciseType.HIGH_KNEES, ExerciseType.PLANK,
)

private fun encode(steps: List<PlanStep>) = steps.joinToString(",") { "${it.exercise.name}:${it.target}" }
private fun decode(s: String) = s.split(",").mapNotNull { part ->
    val (name, n) = part.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
    val e = ExerciseType.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
    PlanStep(e, n.toIntOrNull() ?: e.defaultTarget)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorkoutBuilderSheet(
    ready: Boolean,
    busy: Boolean,
    exists: (WorkoutPlan) -> Boolean,
    onDismiss: () -> Unit,
    onSave: (WorkoutPlan) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var surprise by rememberSaveable { mutableStateOf(false) }
    var stepsCode by rememberSaveable { mutableStateOf(encode(listOf(PlanStep(ExerciseType.SQUAT, 15)))) }
    var levelName by rememberSaveable { mutableStateOf(Level.MEDIUM.name) }
    var poolCode by rememberSaveable { mutableStateOf(DEFAULT_POOL.joinToString(",") { it.name }) }

    val steps = decode(stepsCode)
    val level = Level.valueOf(levelName)
    val pool = poolCode.split(",").mapNotNull { n -> ExerciseType.entries.firstOrNull { it.name == n } }.toSet()
    fun setSteps(s: List<PlanStep>) { stepsCode = encode(s) }

    val plan: WorkoutPlan? = if (surprise) {
        if (pool.size >= 2) WorkoutPlan.Surprise(level, pool) else null
    } else {
        if (steps.isNotEmpty()) WorkoutPlan.Fixed(steps) else null
    }
    val seconds = plan?.estimateSeconds() ?: 0
    val duplicate = plan != null && exists(plan)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
        ) {
            Text("New workout", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(14.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !surprise, onClick = { surprise = false },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("Pick exercises") }
                SegmentedButton(
                    selected = surprise, onClick = { surprise = true },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Surprise me") }
            }
            Spacer(Modifier.height(18.dp))

            if (!surprise) {
                Text("Start from an idea", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRESETS.forEach { preset ->
                        SuggestionChip(
                            onClick = { setSteps(preset) },
                            label = { Text(preset.joinToString(" + ") { it.label }) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Exercises, in order", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                steps.forEachIndexed { i, step ->
                    StepEditor(
                        step = step,
                        canRemove = steps.size > 1,
                        onChange = { new -> setSteps(steps.toMutableList().also { it[i] = new }) },
                        onRemove = { setSteps(steps.filterIndexed { j, _ -> j != i }) },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (steps.size < WorkoutPlan.MAX_STEPS) {
                    OutlinedButton(
                        onClick = {
                            val next = ExerciseType.entries.firstOrNull { e -> steps.none { it.exercise == e } }
                                ?: ExerciseType.SQUAT
                            setSteps(steps + PlanStep(next, next.defaultTarget))
                        },
                        shape = Corner,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add an exercise")
                    }
                }
            } else {
                Text(
                    "Each time Curbox asks, you get different exercises from your list. Harder to dodge, and less boring.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Text("How many exercises", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Level.entries.forEachIndexed { i, l ->
                        SegmentedButton(
                            selected = level == l, onClick = { levelName = l.name },
                            shape = SegmentedButtonDefaults.itemShape(i, Level.entries.size),
                        ) { Text("${l.title}: ${l.count}") }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Pick from", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExerciseType.entries.forEach { e ->
                        val on = e in pool
                        FilterChip(
                            selected = on,
                            onClick = {
                                val next = if (on) pool - e else pool + e
                                poolCode = next.joinToString(",") { it.name }
                            },
                            label = { Text(e.describe(e.defaultTarget)) },
                            leadingIcon = {
                                Box(Modifier.size(width = 4.dp, height = 16.dp).background(Gym.plate(e.region)))
                            },
                        )
                    }
                }
                if (pool.size < 2) {
                    Text("Pick at least two.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(Modifier.height(20.dp))
            if (plan != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, Corner)
                        .padding(14.dp)
                ) {
                    Text("In Curbox it's called", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(plan.label, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "About ${((seconds + 59) / 60).coerceAtLeast(1)} min including setup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val problem = when {
                plan == null -> null
                seconds > MAX_SECONDS -> "Too long. Curbox gives you 10 minutes to finish, so cut some reps."
                duplicate -> "You already have this workout."
                !ready -> "Connect to Curbox and allow access to save it."
                else -> null
            }
            val caution = if (problem == null && seconds > TIGHT_SECONDS) {
                "That's cutting it close: Curbox gives you 10 minutes to finish."
            } else null
            (problem ?: caution)?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { plan?.let(onSave) },
                enabled = plan != null && problem == null && !busy,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = Corner,
            ) { Text("Save and add to Curbox", style = MaterialTheme.typography.titleSmall) }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        }
    }
}

@Composable
private fun StepEditor(step: PlanStep, canRemove: Boolean, onChange: (PlanStep) -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val e = step.exercise
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Corner)
            .border(1.dp, MaterialTheme.colorScheme.outline, Corner),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(6.dp).height(56.dp).background(Gym.plate(e.region)))
        Box(Modifier.weight(1f)) {
            TextButton(onClick = { menu = true }, modifier = Modifier.padding(start = 4.dp)) {
                Text(e.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Change exercise")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                ExerciseType.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.title) },
                        leadingIcon = { Box(Modifier.size(width = 4.dp, height = 18.dp).background(Gym.plate(option.region))) },
                        onClick = {
                            menu = false
                            onChange(PlanStep(option, option.defaultTarget))
                        },
                    )
                }
            }
        }
        Stepper(
            text = if (e.isHold) "${step.target}s" else "${step.target}",
            label = e.unit(step.target),
            onMinus = { onChange(step.copy(target = (step.target - e.step).coerceAtLeast(e.minTarget))) },
            onPlus = { onChange(step.copy(target = (step.target + e.step).coerceAtMost(e.maxTarget))) },
        )
        if (canRemove) {
            IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, contentDescription = "Remove ${e.title}") }
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
private fun Stepper(text: String, label: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onMinus, modifier = Modifier.semantics { contentDescription = "Fewer $label" }) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.widthIn(min = 36.dp))
        TextButton(onClick = onPlus, modifier = Modifier.semantics { contentDescription = "More $label" }) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}
