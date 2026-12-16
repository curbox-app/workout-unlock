package neth.iecal.curboxworkoutunlock.workout

import neth.iecal.curboxworkoutunlock.pose.AlternatingCounter
import neth.iecal.curboxworkoutunlock.pose.Body
import neth.iecal.curboxworkoutunlock.pose.ExerciseAnalyzer
import neth.iecal.curboxworkoutunlock.pose.Frame
import neth.iecal.curboxworkoutunlock.pose.HoldEvent
import neth.iecal.curboxworkoutunlock.pose.HoldTimer
import neth.iecal.curboxworkoutunlock.pose.RepCounter
import neth.iecal.curboxworkoutunlock.pose.RepEvent

/** Something the coach should say or play. */
sealed interface Cue {
    data class Count(val n: Int) : Cue
    data class Say(val text: String) : Cue
}

enum class Phase { INTRO, ACTIVE, REST, DONE }

enum class StatusKind { INFO, WARN, REJECT }

data class Status(val text: String, val kind: StatusKind)

data class WorkoutSnapshot(
    val phase: Phase,
    val stepIndex: Int,
    val steps: List<PlanStep>,
    /** Reps done, or whole seconds held. */
    val count: Int,
    val heldMs: Long,
    /** Live movement position, 0 = start, 1 = full range. */
    val progress: Float,
    val high: Float,
    val tracked: Boolean,
    val inPosition: Boolean,
    val status: Status?,
    /** Increments on every counted rep, for one-shot animations. */
    val repPulse: Int,
    val rejectPulse: Int,
    val restLeftMs: Long,
    val formOk: Boolean,
) {
    val step get() = steps[stepIndex]
    val next get() = steps.getOrNull(stepIndex + 1)
}

/**
 * Runs a list of exercises: waits for the user, counts each one against its target, rests
 * between them, and reports what to say. Feed it every camera frame through [onFrame] and
 * call [tick] regularly so the rest countdown advances even without frames.
 */
class WorkoutEngine(val steps: List<PlanStep>) {
    init {
        require(steps.isNotEmpty())
    }

    var phase = Phase.INTRO
        private set
    private var index = 0
    private var count = 0
    private var restEndsAt = 0L
    var startedAt = -1L
        private set
    var finishedAt = -1L
        private set

    private lateinit var analyzer: ExerciseAnalyzer
    private var reps: RepCounter? = null
    private var alternating: AlternatingCounter? = null
    private var hold: HoldTimer? = null

    private var lastFrame = Frame.lost("Step into view.")
    private var inPosition = false
    private var repPulse = 0
    private var rejectPulse = 0
    private var lastReject: String? = null
    private var lastRejectAt = -1L
    private var lostSince = -1L
    private var lastLostSpokenAt = -1L
    private var lastSpokenSecondsLeft = -1

    var snapshot: WorkoutSnapshot = snapshot(0L)
        private set

    private val step get() = steps[index]

    /** Leave the intro and start counting the first exercise. */
    fun begin(tMs: Long): List<Cue> {
        if (phase != Phase.INTRO) return emptyList()
        startedAt = tMs
        return startStep(tMs)
    }

    /** End a rest early. */
    fun skipRest(tMs: Long): List<Cue> {
        if (phase != Phase.REST) return emptyList()
        return startStep(tMs)
    }

    fun tick(tMs: Long): List<Cue> {
        val cues = if (phase == Phase.REST && tMs >= restEndsAt) startStep(tMs) else emptyList()
        snapshot = snapshot(tMs)
        return cues
    }

    fun onFrame(body: Body?, tMs: Long): List<Cue> {
        if (phase != Phase.ACTIVE) {
            snapshot = snapshot(tMs)
            return emptyList()
        }
        val cues = mutableListOf<Cue>()
        val frame = body?.let { analyzer.analyze(it, tMs) } ?: Frame.lost("Step into view.")
        lastFrame = frame

        val wasInPosition = inPosition
        val counter = reps
        val alt = alternating
        val timer = hold
        when {
            counter != null -> {
                val ev = counter.update(frame, frame.progress, frame.returnProgress, frame.attempt, tMs)
                inPosition = counter.atStart
                handleRep(ev, tMs, cues)
            }
            alt != null -> {
                val ev = alt.update(frame, tMs)
                inPosition = alt.atStart
                handleRep(ev, tMs, cues)
            }
            timer != null -> {
                when (val ev = timer.update(frame, tMs)) {
                    HoldEvent.Started -> cues += Cue.Say("Hold.")
                    is HoldEvent.Broken -> reject(ev.reason, tMs, cues)
                    null -> Unit
                }
                inPosition = timer.holding
                count = (timer.heldMs / 1000).toInt()
                val left = step.target - count
                if (timer.holding && left in SPOKEN_SECONDS_LEFT && left != lastSpokenSecondsLeft) {
                    lastSpokenSecondsLeft = left
                    cues += Cue.Say("$left seconds left.")
                }
                if (timer.heldMs >= step.target * 1000L) completeStep(tMs, cues)
            }
        }
        // Confirm that the start position was recognised, once per exercise.
        if (!wasInPosition && inPosition && timer == null && count == 0) cues += Cue.Say("Go.")

        // Repeat a "can't see you" hint if it persists, without nagging every frame.
        if (!frame.tracked) {
            if (lostSince < 0) lostSince = tMs
            if (tMs - lostSince > LOST_SPEAK_AFTER_MS && tMs - lastLostSpokenAt > LOST_SPEAK_EVERY_MS) {
                lastLostSpokenAt = tMs
                frame.hint?.let { cues += Cue.Say(it) }
            }
        } else {
            lostSince = -1L
        }

        snapshot = snapshot(tMs)
        return cues
    }

    private fun handleRep(ev: RepEvent?, tMs: Long, cues: MutableList<Cue>) {
        when (ev) {
            RepEvent.Counted -> {
                count++
                repPulse++
                cues += Cue.Count(count)
                if (count >= step.target) completeStep(tMs, cues)
            }
            is RepEvent.Rejected -> reject(ev.reason, tMs, cues)
            null -> Unit
        }
    }

    private fun reject(reason: String, tMs: Long, cues: MutableList<Cue>) {
        val repeat = reason == lastReject && tMs - lastRejectAt < REJECT_SPEAK_GAP_MS
        lastReject = reason
        lastRejectAt = tMs
        rejectPulse++
        if (!repeat) cues += Cue.Say(reason)
    }

    private fun completeStep(tMs: Long, cues: MutableList<Cue>) {
        if (index == steps.lastIndex) {
            phase = Phase.DONE
            finishedAt = tMs
            cues += Cue.Say("Workout complete.")
        } else {
            phase = Phase.REST
            restEndsAt = tMs + REST_MS
            cues += Cue.Say("Nice. Next up: ${steps[index + 1].label}.")
        }
    }

    private fun startStep(tMs: Long): List<Cue> {
        if (phase == Phase.REST) index++
        phase = Phase.ACTIVE
        count = 0
        inPosition = false
        lastReject = null
        lastRejectAt = -1L
        lostSince = -1L
        lastSpokenSecondsLeft = -1
        analyzer = step.exercise.newAnalyzer()
        val spec = step.exercise.spec
        reps = null; alternating = null; hold = null
        when (step.exercise.counting) {
            Counting.REPS -> reps = RepCounter(requireNotNull(spec))
            Counting.ALTERNATING -> alternating = AlternatingCounter(requireNotNull(spec))
            Counting.HOLD -> hold = HoldTimer()
        }
        snapshot = snapshot(tMs)
        return listOf(Cue.Say("${step.label}. ${step.exercise.startCue}"))
    }

    private fun status(tMs: Long): Status? {
        if (phase != Phase.ACTIVE) return null
        val f = lastFrame
        val recentReject = lastReject?.takeIf { tMs - lastRejectAt < SHOW_REJECT_MS }
        return when {
            !f.tracked -> Status(f.hint ?: "Step into view.", StatusKind.WARN)
            recentReject != null -> Status(recentReject, StatusKind.REJECT)
            hold != null && !inPosition -> Status(f.hint ?: step.exercise.startCue, StatusKind.WARN)
            hold == null && !inPosition -> Status(step.exercise.startCue, StatusKind.INFO)
            !f.formOk -> Status(f.hint ?: "Watch your form.", StatusKind.WARN)
            f.tip != null -> Status(f.tip, StatusKind.INFO)
            else -> null
        }
    }

    private fun snapshot(tMs: Long): WorkoutSnapshot {
        val f = lastFrame
        val spec = if (phase == Phase.ACTIVE || phase == Phase.INTRO) step.exercise.spec else null
        return WorkoutSnapshot(
            phase = phase,
            stepIndex = index,
            steps = steps,
            count = count,
            heldMs = hold?.heldMs ?: 0L,
            progress = if (f.tracked) f.progress.coerceIn(0f, 1f) else 0f,
            high = spec?.high ?: 1f,
            tracked = f.tracked,
            inPosition = inPosition,
            status = status(tMs),
            repPulse = repPulse,
            rejectPulse = rejectPulse,
            restLeftMs = if (phase == Phase.REST) (restEndsAt - tMs).coerceAtLeast(0) else 0L,
            formOk = f.formOk && (hold == null || f.holdOk || !f.tracked),
        )
    }

    private companion object {
        const val REST_MS = 10_000L
        const val SHOW_REJECT_MS = 2_500L
        const val REJECT_SPEAK_GAP_MS = 4_000L
        const val LOST_SPEAK_AFTER_MS = 4_000L
        const val LOST_SPEAK_EVERY_MS = 9_000L
        val SPOKEN_SECONDS_LEFT = setOf(30, 20, 10, 5)
    }
}
