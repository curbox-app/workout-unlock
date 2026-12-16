package neth.iecal.curboxworkoutunlock.pose

import kotlin.math.max
import kotlin.math.min

/**
 * What an exercise analyzer reads from one camera frame.
 *
 * Rep exercises express the movement as [progress]: 0 at the start position (standing tall,
 * arms locked out) and 1 at the far end (squat depth, chest near the floor).
 */
data class Frame(
    /** Required joints are in view and the body is in a usable orientation. */
    val tracked: Boolean,
    /** Why the frame is not tracked, or the current blocking form problem. */
    val hint: String? = null,
    val progress: Float = 0f,
    /** Used to decide that a rep has returned to the start; defaults to [progress]. */
    val returnProgress: Float = progress,
    /**
     * How far any part of the movement got, for "not far enough" feedback; defaults to
     * [progress]. Jumping jacks need arms AND legs out, so a legs-only jack has zero progress
     * but a high attempt, which lets the coach say what was missing.
     */
    val attempt: Float = progress,
    /** Per-leg progress for alternating exercises. */
    val left: Float = 0f,
    val right: Float = 0f,
    /** False while the body is moving with bad form; a rep with too much of it is rejected. */
    val formOk: Boolean = true,
    /** Must be true at least once at the bottom of a rep (for example: a lunge, not a squat). */
    val bottomGate: Boolean = true,
    val bottomHint: String? = null,
    /** Must be true when the rep returns to the start (for example: arms overhead in a burpee). */
    val topGate: Boolean = true,
    val topHint: String? = null,
    /** Shown when a rep was started but did not go far enough. */
    val partialHint: String? = null,
    /** Hold exercises: the position is currently correct. */
    val holdOk: Boolean = false,
    /** Non-blocking coaching. */
    val tip: String? = null,
) {
    companion object {
        fun lost(hint: String) = Frame(tracked = false, hint = hint)
    }
}

data class RepSpec(
    /** Progress that counts as reaching the bottom of the rep. */
    val high: Float,
    /** Progress below which the body is back at the start position. */
    val low: Float,
    /** A rep that peaks above this but never reaches [high] is reported as too shallow. */
    val partial: Float,
    /** Faster reps are rejected; jitter cannot produce a rep this way. */
    val minRepMs: Long,
    val partialHint: String,
    /** How long to wait at the top for [Frame.topGate]. */
    val topWindowMs: Long = 1_800,
)

sealed interface RepEvent {
    data object Counted : RepEvent
    data class Rejected(val reason: String) : RepEvent
}

/**
 * Counts reps from a progress signal using hysteresis, so noise near a threshold cannot double
 * count. A rep only counts when it starts and ends at the start position, reaches full depth,
 * passes the exercise's gates, keeps mostly good form, and takes a plausible amount of time.
 */
class RepCounter(private val spec: RepSpec) {
    enum class Phase { WAIT_START, TOP, BOTTOM, AWAIT_TOP }

    var phase = Phase.WAIT_START
        private set

    /** Deepest progress of the current attempt, for the UI. */
    var peak = 0f
        private set

    private var repStartMs = -1L
    private var lastTrackedMs = -1L
    private var awaitStartMs = -1L
    private var bottomGateSeen = false
    private var bottomHint: String? = null
    private var topHint: String? = null
    private var partialHint: String? = null
    private var frames = 0
    private var badFrames = 0
    private var formHint: String? = null

    val atStart get() = phase != Phase.WAIT_START

    fun update(
        f: Frame,
        progress: Float,
        returnProgress: Float,
        attempt: Float,
        tMs: Long,
    ): RepEvent? {
        if (!f.tracked) {
            val midRep = phase == Phase.BOTTOM || phase == Phase.AWAIT_TOP ||
                (phase == Phase.TOP && repStartMs >= 0)
            if (midRep && lastTrackedMs >= 0 && tMs - lastTrackedMs > LOST_RESET_MS) {
                phase = Phase.WAIT_START
                clearAttempt()
                return RepEvent.Rejected("Lost sight of you. That rep didn't count.")
            }
            return null
        }
        lastTrackedMs = tMs

        when (phase) {
            Phase.WAIT_START -> if (progress < spec.low) {
                phase = Phase.TOP
                clearAttempt()
            }

            Phase.TOP -> {
                if (attempt < spec.low) {
                    val shallow = peak >= spec.partial
                    val hint = partialHint ?: spec.partialHint
                    clearAttempt()
                    return if (shallow) RepEvent.Rejected(hint) else null
                }
                if (repStartMs < 0) repStartMs = tMs
                track(f, attempt)
                if (progress >= spec.high) {
                    phase = Phase.BOTTOM
                    bottomGateSeen = f.bottomGate
                }
            }

            Phase.BOTTOM -> {
                track(f, attempt)
                if (f.bottomGate) bottomGateSeen = true
                if (returnProgress < spec.low) {
                    if (f.topGate) return finish(tMs)
                    phase = Phase.AWAIT_TOP
                    awaitStartMs = tMs
                }
            }

            Phase.AWAIT_TOP -> {
                if (f.topGate) return finish(tMs)
                if (progress >= spec.high) {
                    phase = Phase.BOTTOM
                } else if (tMs - awaitStartMs > spec.topWindowMs) {
                    phase = Phase.TOP
                    val hint = topHint ?: "Finish the rep."
                    clearAttempt()
                    return RepEvent.Rejected(hint)
                }
            }
        }
        return null
    }

    private fun track(f: Frame, attempt: Float) {
        peak = max(peak, attempt)
        frames++
        if (!f.formOk) {
            badFrames++
            f.hint?.let { formHint = it }
        }
        f.bottomHint?.let { bottomHint = it }
        f.topHint?.let { topHint = it }
        if (attempt >= peak) f.partialHint?.let { partialHint = it }
    }

    private fun finish(tMs: Long): RepEvent {
        val duration = tMs - repStartMs
        val event = when {
            !bottomGateSeen -> RepEvent.Rejected(bottomHint ?: "Not a full rep.")
            badFrames >= MIN_BAD_FRAMES && badFrames > frames * BAD_FORM_RATIO ->
                RepEvent.Rejected(formHint ?: "Watch your form.")
            repStartMs < 0 || duration < spec.minRepMs ->
                RepEvent.Rejected("Too fast. Control the movement.")
            else -> RepEvent.Counted
        }
        phase = Phase.TOP
        clearAttempt()
        return event
    }

    private fun clearAttempt() {
        peak = 0f
        repStartMs = -1L
        awaitStartMs = -1L
        bottomGateSeen = false
        bottomHint = null; topHint = null; partialHint = null; formHint = null
        frames = 0; badFrames = 0
    }

    private companion object {
        const val LOST_RESET_MS = 1_500L
        const val BAD_FORM_RATIO = 0.4f
        const val MIN_BAD_FRAMES = 4
    }
}

/**
 * Alternating exercises (high knees) count each side separately. Doing the same side over and
 * over stops counting after [MAX_SAME_SIDE] in a row; a single miss on the other side is tolerated.
 */
class AlternatingCounter(spec: RepSpec) {
    private val leftCounter = RepCounter(spec)
    private val rightCounter = RepCounter(spec)
    private var lastSide = 0
    private var streak = 0

    val atStart get() = leftCounter.atStart || rightCounter.atStart
    val peak get() = max(leftCounter.peak, rightCounter.peak)

    fun update(f: Frame, tMs: Long): RepEvent? {
        val l = leftCounter.update(f, f.left, f.left, f.left, tMs)
        val r = rightCounter.update(f, f.right, f.right, f.right, tMs)
        return when {
            l == RepEvent.Counted -> side(-1)
            r == RepEvent.Counted -> side(1)
            else -> l ?: r
        }
    }

    private fun side(s: Int): RepEvent {
        streak = if (s == lastSide) streak + 1 else 1
        lastSide = s
        return if (streak > MAX_SAME_SIDE) RepEvent.Rejected("Switch legs.") else RepEvent.Counted
    }

    private companion object {
        const val MAX_SAME_SIDE = 2
    }
}

sealed interface HoldEvent {
    data object Started : HoldEvent
    data class Broken(val reason: String) : HoldEvent
}

/** Accumulates time while a position is held; short wobbles inside [graceMs] don't break it. */
class HoldTimer(private val graceMs: Long = 700) {
    var heldMs = 0L
        private set
    var holding = false
        private set
    private var lastMs = -1L
    private var lastOkMs = -1L

    fun update(f: Frame, tMs: Long): HoldEvent? {
        val dt = if (lastMs < 0) 0L else min(tMs - lastMs, MAX_STEP_MS).coerceAtLeast(0)
        lastMs = tMs
        val ok = f.tracked && f.holdOk
        if (ok) {
            lastOkMs = tMs
            if (!holding) {
                holding = true
                return HoldEvent.Started
            }
            heldMs += dt
            return null
        }
        if (holding) {
            if (tMs - lastOkMs <= graceMs) {
                heldMs += dt
            } else {
                holding = false
                return HoldEvent.Broken(f.hint ?: "Get back into position.")
            }
        }
        return null
    }

    private companion object {
        /** Frame gaps (a stalled camera) never add more than this. */
        const val MAX_STEP_MS = 250L
    }
}
