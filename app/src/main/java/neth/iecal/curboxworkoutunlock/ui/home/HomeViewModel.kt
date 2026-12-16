package neth.iecal.curboxworkoutunlock.ui.home

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import neth.iecal.curboxworkoutunlock.curbox.Curbox
import neth.iecal.curboxworkoutunlock.curbox.CurboxClient
import neth.iecal.curboxworkoutunlock.curbox.CurboxInstall
import neth.iecal.curboxworkoutunlock.curbox.CurboxState
import neth.iecal.curboxworkoutunlock.data.SavedWorkout
import neth.iecal.curboxworkoutunlock.data.Store
import neth.iecal.curboxworkoutunlock.ui.workout.CheckWorkoutActivity
import neth.iecal.curboxworkoutunlock.workout.ExerciseType
import neth.iecal.curboxworkoutunlock.workout.WorkoutPlan

data class WorkoutRow(
    val saved: SavedWorkout,
    val plan: WorkoutPlan?,
    /** Whether Curbox currently offers it; null when that couldn't be checked. */
    val inCurbox: Boolean?,
)

data class WeekStats(
    val unlocks: Int,
    val sessions: Int,
    val minutes: Int,
    val byExercise: List<Pair<ExerciseType, Int>>,
)

class HomeViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    val curbox = CurboxClient(app, viewModelScope, { store.curboxPackage }, { store.curboxPackage = it })
    val state: StateFlow<CurboxState> = curbox.state

    var workouts by mutableStateOf<List<WorkoutRow>>(emptyList())
        private set
    var stats by mutableStateOf(WeekStats(0, 0, 0, emptyList()))
        private set
    var busy by mutableStateOf(false)
        private set

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private var registered: Set<String>? = null

    init {
        viewModelScope.launch {
            curbox.state.collect { if (it is CurboxState.Connected && it.ready) syncRegistrations() }
        }
    }

    /** Called when the screen becomes visible. */
    fun onResume() {
        curbox.start()
        viewModelScope.launch { curbox.refresh() }
        reload()
    }

    fun choose(install: CurboxInstall) = curbox.choose(install)
    fun chooseAgain() = curbox.chooseAgain()
    val curboxPackage get() = curbox.selectedPackage

    fun onPermissionResult() {
        viewModelScope.launch { curbox.refresh() }
    }

    private fun reload() {
        val saved = store.workouts().sortedBy { it.createdAt }
        workouts = saved.map { WorkoutRow(it, WorkoutPlan.parse(it.id), registered?.contains(it.id)) }
        stats = weekStats()
    }

    private suspend fun syncRegistrations() {
        registered = curbox.registeredIds(app.packageName)
        reload()
    }

    fun exists(plan: WorkoutPlan) = store.workout(plan.id) != null

    /** Registers [plan] with Curbox and keeps it. Returns true when it was saved. */
    fun create(plan: WorkoutPlan, onSaved: () -> Unit) {
        if (busy) return
        if (exists(plan)) {
            say("You already have this workout.")
            return
        }
        viewModelScope.launch {
            busy = true
            val ok = register(plan.id, plan.label)
            if (ok) {
                store.saveWorkout(SavedWorkout(plan.id, plan.label, System.currentTimeMillis()))
                syncRegistrations()
                say("Saved. Now choose it in Curbox.")
                onSaved()
            }
            busy = false
        }
    }

    /** Register a saved workout again, for example after Curbox's data was reset. */
    fun reRegister(row: WorkoutRow) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            if (register(row.saved.id, row.saved.label)) {
                syncRegistrations()
                say("Added back to Curbox.")
            }
            busy = false
        }
    }

    fun remove(row: WorkoutRow) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            val connected = (state.value as? CurboxState.Connected)?.ready == true
            val result = if (connected) curbox.unregister(row.saved.id) else null
            store.removeWorkout(row.saved.id)
            if (connected) syncRegistrations() else reload()
            say(
                when (result) {
                    Curbox.OK -> "Removed."
                    null -> "Removed from this app. Connect to Curbox to remove it there too."
                    else -> "Removed from this app, but Curbox didn't confirm (${result.lowercase()})."
                }
            )
            busy = false
        }
    }

    private suspend fun register(id: String, label: String): Boolean {
        val st = state.value
        if (st !is CurboxState.Connected || !st.ready) {
            say("Connect to Curbox and allow access first.")
            return false
        }
        val result = curbox.register(id, label, CheckWorkoutActivity::class.java.name)
        when (result) {
            Curbox.OK -> return true
            Curbox.DENIED -> {
                curbox.refresh()
                say("Curbox no longer allows this app. Allow access again.")
            }
            Curbox.UNKNOWN_COMMAND -> say("This Curbox version can't use workouts. Update Curbox.")
            Curbox.FAILED -> say("Curbox couldn't add it. Each app can add up to 50 workouts.")
            else -> say("Lost the connection to Curbox. Try again.")
        }
        return false
    }

    private fun weekStats(): WeekStats {
        val since = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        val recent = store.history().filter { it.time >= since }
        val totals = mutableMapOf<ExerciseType, Int>()
        recent.forEach { e -> e.reps.forEach { (k, v) -> totals[k] = (totals[k] ?: 0) + v } }
        return WeekStats(
            unlocks = recent.count { it.unlock },
            sessions = recent.size,
            minutes = (recent.sumOf { it.durationMs } / 60_000).toInt(),
            byExercise = totals.entries.sortedByDescending { it.value }.map { it.key to it.value },
        )
    }

    private fun say(text: String) {
        _messages.tryEmit(text)
    }

    override fun onCleared() {
        curbox.disconnect()
    }
}
