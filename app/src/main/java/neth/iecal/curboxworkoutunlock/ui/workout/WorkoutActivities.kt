package neth.iecal.curboxworkoutunlock.ui.workout

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import neth.iecal.curboxworkoutunlock.curbox.Curbox
import neth.iecal.curboxworkoutunlock.data.Store
import neth.iecal.curboxworkoutunlock.ui.theme.WorkoutUnlockTheme
import neth.iecal.curboxworkoutunlock.workout.PlanStep
import neth.iecal.curboxworkoutunlock.workout.WorkoutPlan
import java.security.SecureRandom
import kotlin.random.asKotlinRandom

/** Shared host for the camera workout screen. */
abstract class WorkoutHostActivity : ComponentActivity() {
    protected val vm: WorkoutViewModel by viewModels()

    /** Keeps rotation from discarding the workout (the manifest also handles rotation in place). */
    protected fun show(steps: List<PlanStep>, unlock: Boolean) {
        vm.start(steps, unlock)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            WorkoutUnlockTheme {
                WorkoutScreen(vm, onGiveUp = ::giveUp, onDone = ::completed)
                LaunchedEffect(vm.outcome) {
                    if (vm.outcome == Outcome.COMPLETED) completed()
                }
            }
        }
    }

    protected abstract fun completed()

    private fun giveUp() {
        setResult(RESULT_CANCELED)
        finish()
    }
}

/**
 * The screen Curbox opens from its warning screen (registered as this app's unlock requirement
 * activity). It answers with RESULT_OK and the request ID only after the workout has really
 * been completed on camera; every other path leaves RESULT_CANCELED, so Curbox stays locked.
 */
class CheckWorkoutActivity : WorkoutHostActivity() {
    private var requestId: String? = null
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        val store = Store(this)
        val conditionId = intent.getStringExtra(Curbox.EXTRA_CONDITION_ID)
        val request = intent.getStringExtra(Curbox.EXTRA_REQUEST_ID)
        // Only the Curbox installation the user connected may ask, verified by Android rather
        // than by anything in the intent. This activity is exported, so reject everything else.
        val expectedCaller = store.curboxPackage
        val plan = conditionId?.let(WorkoutPlan::parse)
        val valid = intent.action == Curbox.ACTION_CHECK &&
            expectedCaller != null && callingPackage == expectedCaller &&
            conditionId != null && Curbox.CONDITION_ID.matches(conditionId) &&
            request != null && request.isNotEmpty() && request.length <= 100 &&
            // A workout the user removed from this app is retired: it no longer unlocks.
            store.workout(conditionId) != null &&
            plan != null
        if (!valid) {
            finish()
            return
        }
        requestId = request
        // A surprise workout picks its exercises here, unpredictably, once per attempt.
        show(requireNotNull(plan).resolve(SecureRandom().asKotlinRandom()), unlock = true)
    }

    override fun completed() {
        if (answered) return
        answered = true
        setResult(RESULT_OK, Intent().putExtra(Curbox.EXTRA_REQUEST_ID, requestId))
        finish()
    }
}

/** Try a workout without Curbox. Not exported, and never returns an unlock result. */
class PracticeActivity : WorkoutHostActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val plan = intent.getStringExtra(EXTRA_PLAN)?.let(WorkoutPlan::parse)
        if (plan == null) {
            finish()
            return
        }
        show(plan.resolve(SecureRandom().asKotlinRandom()), unlock = false)
    }

    override fun completed() = finish()

    companion object {
        private const val EXTRA_PLAN = "plan"

        fun intent(context: Context, plan: WorkoutPlan): Intent =
            Intent(context, PracticeActivity::class.java).putExtra(EXTRA_PLAN, plan.id)
    }
}
