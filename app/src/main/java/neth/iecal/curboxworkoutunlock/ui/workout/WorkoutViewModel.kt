package neth.iecal.curboxworkoutunlock.ui.workout

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import neth.iecal.curboxworkoutunlock.data.HistoryEntry
import neth.iecal.curboxworkoutunlock.data.Store
import neth.iecal.curboxworkoutunlock.pose.Body
import neth.iecal.curboxworkoutunlock.pose.BodySmoother
import neth.iecal.curboxworkoutunlock.workout.Cue
import neth.iecal.curboxworkoutunlock.workout.ExerciseType
import neth.iecal.curboxworkoutunlock.workout.Phase
import neth.iecal.curboxworkoutunlock.workout.PlanStep
import neth.iecal.curboxworkoutunlock.workout.WorkoutEngine
import neth.iecal.curboxworkoutunlock.workout.WorkoutSnapshot

/** What the live skeleton overlay draws. */
data class Skeleton(val body: Body, val tracked: Boolean, val formOk: Boolean)

enum class Outcome { NONE, COMPLETED, EXPIRED }

/**
 * Holds one workout attempt across rotation. In unlock mode it also tracks Curbox's time limit:
 * Curbox accepts a result only within 10 minutes of starting the check.
 */
class WorkoutViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val coach = Coach(app)
    private val smoother = BodySmoother()

    private var engine: WorkoutEngine? = null
    var unlockMode = false
        private set
    private var windowEndsAt = 0L
    private var recorded = false

    var snapshot by mutableStateOf<WorkoutSnapshot?>(null)
        private set
    var skeleton by mutableStateOf<Skeleton?>(null)
        private set
    var windowLeftMs by mutableStateOf<Long?>(null)
        private set
    var outcome by mutableStateOf(Outcome.NONE)
        private set
    var voice by mutableStateOf(store.voice)
        private set
    var frontCamera by mutableStateOf(store.frontCamera)
        private set

    /** Idempotent: the first call wins, so rotation keeps the same exercises and progress. */
    fun start(steps: List<PlanStep>, unlock: Boolean) {
        if (engine != null) return
        val e = WorkoutEngine(steps)
        engine = e
        unlockMode = unlock
        coach.voice = voice
        if (unlock) windowEndsAt = SystemClock.elapsedRealtime() + UNLOCK_WINDOW_MS
        snapshot = e.snapshot
        viewModelScope.launch {
            while (isActive) {
                tick()
                delay(200)
            }
        }
    }

    fun begin() = act { it.begin(SystemClock.elapsedRealtime()) }
    fun skipRest() = act { it.skipRest(SystemClock.elapsedRealtime()) }

    fun onPose(raw: Body?, tMs: Long, scale: Float) {
        val e = engine ?: return
        if (outcome != Outcome.NONE) return
        val body = raw?.let { smoother.smooth(it, tMs, scale) }
        if (raw == null) smoother.reset()
        val cues = e.onFrame(body, tMs)
        publish(e, cues)
        skeleton = body?.let { Skeleton(it, e.snapshot.tracked, e.snapshot.formOk) }
    }

    private fun tick() {
        val e = engine ?: return
        val now = SystemClock.elapsedRealtime()
        if (unlockMode && outcome == Outcome.NONE) {
            val left = windowEndsAt - now
            windowLeftMs = left.coerceAtLeast(0)
            if (left <= 0 && e.phase != Phase.DONE) {
                outcome = Outcome.EXPIRED
                coach.stop()
                return
            }
        }
        if (outcome != Outcome.NONE) return
        publish(e, e.tick(now))
    }

    private fun act(action: (WorkoutEngine) -> List<Cue>) {
        val e = engine ?: return
        publish(e, action(e))
    }

    private fun publish(e: WorkoutEngine, cues: List<Cue>) {
        coach.play(cues)
        snapshot = e.snapshot
        if (e.phase == Phase.DONE && !recorded) {
            recorded = true
            record(e)
            viewModelScope.launch {
                // Let the finish screen land before handing back to Curbox.
                delay(if (unlockMode) 1_600 else 0)
                outcome = Outcome.COMPLETED
            }
        }
    }

    private fun record(e: WorkoutEngine) {
        val reps = mutableMapOf<ExerciseType, Int>()
        e.steps.forEach { reps[it.exercise] = (reps[it.exercise] ?: 0) + it.target }
        store.addHistory(
            HistoryEntry(
                time = System.currentTimeMillis(),
                unlock = unlockMode,
                reps = reps,
                durationMs = (e.finishedAt - e.startedAt).coerceAtLeast(0),
            )
        )
    }

    fun toggleVoice() {
        voice = !voice
        store.voice = voice
        coach.voice = voice
        if (!voice) coach.stop()
    }

    fun flipCamera() {
        frontCamera = !frontCamera
        store.frontCamera = frontCamera
        smoother.reset()
    }

    private var flippedForMissingCamera = false

    /** Neither camera could be opened. */
    var noCamera by mutableStateOf(false)
        private set

    fun cameraMissing() {
        // Only one camera (common on tablets and emulators): switch to the other one, once.
        if (flippedForMissingCamera) {
            noCamera = true
            return
        }
        flippedForMissingCamera = true
        flipCamera()
    }

    /** Bumped to rebuild the camera from scratch, for instance after another app let go of it. */
    var cameraAttempt by mutableIntStateOf(0)
        private set

    fun retryCamera() {
        flippedForMissingCamera = false
        noCamera = false
        smoother.reset()
        cameraAttempt++
    }

    val elapsedMs get() = engine?.let { if (it.finishedAt > 0) it.finishedAt - it.startedAt else 0 } ?: 0

    override fun onCleared() {
        coach.release()
    }

    companion object {
        /** Curbox's limit is 10 minutes from the start of the attempt; keep a margin. */
        const val UNLOCK_WINDOW_MS = 9 * 60_000L + 30_000L
    }
}
