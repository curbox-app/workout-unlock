package neth.iecal.curboxworkoutunlock.pose

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Turns poses into a [Frame] for one exercise. Analyzers keep adaptive body-size references,
 * so use a fresh instance per exercise attempt.
 *
 * Screen y grows downward, so "a is above b" is `y[a] < y[b]`.
 */
interface ExerciseAnalyzer {
    fun analyze(b: Body, tMs: Long): Frame
}

private const val FEET = "Step back so I can see your feet."
private const val LEGS = "Step back so I can see your legs."
private const val HANDS = "Keep both hands in view."
private const val WHOLE = "Move so your whole body is in view."
private const val TURN_SIDE = "Turn side-on to the camera."
private const val FACE = "Face the camera."

private val ANKLES = intArrayOf(Lm.L_ANKLE, Lm.R_ANKLE)
private val KNEES = intArrayOf(Lm.L_KNEE, Lm.R_KNEE)
private val WRISTS = intArrayOf(Lm.L_WRIST, Lm.R_WRIST)

/** The most useful thing to say when some of [needed] are out of frame. */
private fun missingHint(b: Body, needed: IntArray): String {
    val missing = needed.filterNot { b.visible(it) }
    return when {
        missing.any { it in ANKLES } -> FEET
        missing.any { it in KNEES } -> LEGS
        missing.any { it in WRISTS } -> HANDS
        else -> WHOLE
    }
}

/** Shoulder width relative to torso length: about 0.7 facing the camera, under 0.35 side-on. */
private fun facingRatio(b: Body): Float {
    val torso = Body.distance(
        b.midX(Lm.L_SHOULDER, Lm.R_SHOULDER), b.midY(Lm.L_SHOULDER, Lm.R_SHOULDER),
        b.midX(Lm.L_HIP, Lm.R_HIP), b.midY(Lm.L_HIP, Lm.R_HIP),
    )
    if (torso < 1f) return 1f
    return b.dist(Lm.L_SHOULDER, Lm.R_SHOULDER) / torso
}

private fun isSideOn(b: Body) = facingRatio(b) < 0.6f
private fun isFacing(b: Body) = facingRatio(b) > 0.42f

private fun progress(value: Float, start: Float, end: Float) =
    ((value - start) / (end - start)).coerceIn(0f, 1.2f)

/** Where the hip sits relative to the shoulder→ankle line. */
private fun hipLineHint(b: Body, s: Side): String {
    val sx = b.x[s.shoulder]; val sy = b.y[s.shoulder]
    val ax = b.x[s.ankle]; val ay = b.y[s.ankle]
    val t = if (ax != sx) (b.x[s.hip] - sx) / (ax - sx) else 0.5f
    val lineY = sy + (ay - sy) * t
    return if (b.y[s.hip] > lineY) "Lift your hips into a straight line." else "Lower your hips into a straight line."
}

/** True when the shoulder is held up by the arm (plank, push-up) rather than lying on the floor. */
private fun armSupported(b: Body, s: Side): Boolean {
    val upper = b.dist(s.shoulder, s.elbow)
    if (upper < 1f) return false
    return (b.y[s.elbow] - b.y[s.shoulder]) / upper > 0.6f
}

// --- Squats -------------------------------------------------------------------------------

/**
 * Depth is how far the hip has dropped toward knee height, relative to the thigh's length.
 * That works facing the camera (where the knee angle barely changes on screen) and side-on;
 * the knee angle is used as well, which is exact side-on.
 */
class SquatAnalyzer : ExerciseAnalyzer {
    private val thigh = arrayOf(DecayingMax(), DecayingMax())

    override fun analyze(b: Body, tMs: Long): Frame {
        val sides = listOf(Side.LEFT, Side.RIGHT)
        val usable = sides.filter { b.allVisible(it.hip, it.knee, it.ankle) }
        if (usable.isEmpty()) return Frame.lost(missingHint(b, intArrayOf(Lm.L_HIP, Lm.L_KNEE, Lm.L_ANKLE)))

        var drop = 0f
        var bend = 0f
        for (s in usable) {
            val ref = thigh[sides.indexOf(s)].update(b.dist(s.hip, s.knee), tMs)
            if (ref < 1f) return Frame.lost(WHOLE)
            drop += (1f - (b.y[s.knee] - b.y[s.hip]) / ref).coerceIn(0f, 1.2f)
            bend += progress(b.angle(s.hip, s.knee, s.ankle), 165f, 90f)
        }
        val p = max(drop, bend) / usable.size

        // Both feet planted: knees stay at a similar height (a raised knee isn't a squat).
        val ref = max(thigh[0].value, thigh[1].value)
        val level = usable.size < 2 || abs(b.y[Lm.L_KNEE] - b.y[Lm.R_KNEE]) < 0.35f * ref

        val shouldersVisible = b.visible(Lm.L_SHOULDER) || b.visible(Lm.R_SHOULDER)
        val lean = if (shouldersVisible) {
            90f - Body.elevationOf(
                b.midX(Lm.L_HIP, Lm.R_HIP), b.midY(Lm.L_HIP, Lm.R_HIP),
                b.midX(Lm.L_SHOULDER, Lm.R_SHOULDER), b.midY(Lm.L_SHOULDER, Lm.R_SHOULDER),
            )
        } else 0f
        val chestUp = p < 0.3f || lean < 60f

        return Frame(
            tracked = true,
            progress = p,
            formOk = chestUp,
            hint = if (!chestUp) "Keep your chest up." else null,
            bottomGate = level,
            bottomHint = "Keep both feet on the floor.",
            partialHint = "Go lower: hips toward knee height.",
        )
    }
}

// --- Push-ups -----------------------------------------------------------------------------

class PushUpAnalyzer : ExerciseAnalyzer {
    private val arm = DecayingMax()

    override fun analyze(b: Body, tMs: Long): Frame {
        val s = b.bestSide { intArrayOf(it.shoulder, it.elbow, it.wrist, it.hip, it.ankle) }
        val needed = intArrayOf(s.shoulder, s.elbow, s.wrist, s.hip, s.ankle)
        if (!b.allVisible(*needed)) return Frame.lost(missingHint(b, needed))
        if (!isSideOn(b)) return Frame.lost(TURN_SIDE)
        if (b.elevation(s.hip, s.shoulder) > 50f) return Frame.lost("Get down into a push-up position.")

        val armLen = arm.update(b.dist(s.shoulder, s.elbow) + b.dist(s.elbow, s.wrist), tMs)
        val p = progress(b.angle(s.shoulder, s.elbow, s.wrist), 160f, 90f)
        // How high the shoulder is above the hand, in arm lengths: ~0.97 locked out, ~0.7 with
        // elbows at 90 degrees (sin 45), less when the chest goes lower.
        val height = (b.y[s.wrist] - b.y[s.shoulder]) / max(armLen, 1f)
        val straight = b.angle(s.shoulder, s.hip, s.ankle) >= 150f

        return Frame(
            tracked = true,
            progress = p,
            formOk = straight,
            hint = if (!straight) hipLineHint(b, s) else null,
            bottomGate = height < 0.78f,
            bottomHint = "Lower your chest toward the floor.",
            // Arms locked out and holding the body up: rules out lying flat and bending the elbows.
            topGate = height > 0.85f,
            topHint = "Push all the way up.",
            partialHint = "Go lower: elbows to 90 degrees.",
        )
    }
}

// --- Jumping jacks ------------------------------------------------------------------------

class JumpingJackAnalyzer : ExerciseAnalyzer {
    private val armL = DecayingMax()
    private val armR = DecayingMax()
    private val shoulders = DecayingMax()

    override fun analyze(b: Body, tMs: Long): Frame {
        val needed = intArrayOf(
            Lm.L_SHOULDER, Lm.R_SHOULDER, Lm.L_ELBOW, Lm.R_ELBOW, Lm.L_WRIST, Lm.R_WRIST,
            Lm.L_HIP, Lm.R_HIP, Lm.L_ANKLE, Lm.R_ANKLE,
        )
        if (!b.allVisible(*needed)) return Frame.lost(missingHint(b, needed))
        if (!isFacing(b)) return Frame.lost(FACE)

        fun arm(s: Side, ref: DecayingMax): Float {
            val len = ref.update(b.dist(s.shoulder, s.elbow) + b.dist(s.elbow, s.wrist), tMs)
            val lift = (b.y[s.shoulder] - b.y[s.wrist]) / max(len, 1f) // -1 down .. +1 straight up
            return progress(lift, -0.4f, 0.5f).coerceAtMost(1f)
        }
        val arms = min(arm(Side.LEFT, armL), arm(Side.RIGHT, armR))
        val width = shoulders.update(b.dist(Lm.L_SHOULDER, Lm.R_SHOULDER), tMs)
        val stance = abs(b.x[Lm.L_ANKLE] - b.x[Lm.R_ANKLE]) / max(width, 1f)
        val legs = progress(stance, 0.75f, 1.5f).coerceAtMost(1f)

        return Frame(
            tracked = true,
            // Open only when arms AND legs are out; closed only when both are back in.
            progress = min(arms, legs),
            returnProgress = max(arms, legs),
            attempt = max(arms, legs),
            partialHint = if (arms < legs) "Hands all the way overhead." else "Jump your feet wider.",
        )
    }
}

// --- Lunges -------------------------------------------------------------------------------

/** Like a squat, measured against the front knee, but the knees must split: one drops to the floor. */
class LungeAnalyzer : ExerciseAnalyzer {
    private val thigh = DecayingMax()

    override fun analyze(b: Body, tMs: Long): Frame {
        val needed = intArrayOf(Lm.L_HIP, Lm.R_HIP, Lm.L_KNEE, Lm.R_KNEE, Lm.L_ANKLE, Lm.R_ANKLE)
        if (!b.allVisible(*needed)) return Frame.lost(missingHint(b, needed))

        val ref = thigh.update(max(b.dist(Lm.L_HIP, Lm.L_KNEE), b.dist(Lm.R_HIP, Lm.R_KNEE)), tMs)
        if (ref < 1f) return Frame.lost(WHOLE)
        val hipY = b.midY(Lm.L_HIP, Lm.R_HIP)
        val front = min(b.y[Lm.L_KNEE], b.y[Lm.R_KNEE])
        val back = max(b.y[Lm.L_KNEE], b.y[Lm.R_KNEE])
        val p = (1f - (front - hipY) / ref).coerceIn(0f, 1.2f)
        val split = (back - front) / ref

        return Frame(
            tracked = true,
            progress = p,
            bottomGate = split > 0.4f,
            bottomHint = "Step one leg back and drop that knee toward the floor.",
            partialHint = "Go lower: back knee toward the floor.",
        )
    }
}

// --- High knees ---------------------------------------------------------------------------

class HighKneesAnalyzer : ExerciseAnalyzer {
    private val thighL = DecayingMax()
    private val thighR = DecayingMax()

    override fun analyze(b: Body, tMs: Long): Frame {
        val needed = intArrayOf(Lm.L_HIP, Lm.R_HIP, Lm.L_KNEE, Lm.R_KNEE)
        if (!b.allVisible(*needed)) return Frame.lost(missingHint(b, needed))

        fun raise(s: Side, ref: DecayingMax): Float {
            val len = ref.update(b.dist(s.hip, s.knee), tMs)
            return (1f - (b.y[s.knee] - b.y[s.hip]) / max(len, 1f)).coerceIn(0f, 1.2f)
        }
        val l = raise(Side.LEFT, thighL)
        val r = raise(Side.RIGHT, thighR)
        return Frame(
            tracked = true,
            progress = max(l, r),
            left = l,
            right = r,
            partialHint = "Knees up to hip height.",
        )
    }
}

// --- Sit-ups ------------------------------------------------------------------------------

class SitUpAnalyzer : ExerciseAnalyzer {
    override fun analyze(b: Body, tMs: Long): Frame {
        val s = b.bestSide { intArrayOf(it.shoulder, it.hip, it.knee) }
        val needed = intArrayOf(s.shoulder, s.hip, s.knee)
        if (!b.allVisible(*needed)) return Frame.lost("Lie side-on with your head, hips and knees in view.")
        if (!isSideOn(b)) return Frame.lost(TURN_SIDE)

        // Torso angle above the floor: ~10 degrees lying down, 60+ sitting up.
        val p = progress(b.elevation(s.hip, s.shoulder), 20f, 60f)
        val kneesBent = !b.visible(s.ankle) || b.angle(s.hip, s.knee, s.ankle) < 150f
        return Frame(
            tracked = true,
            progress = p,
            partialHint = "Sit all the way up.",
            tip = if (!kneesBent) "Bend your knees, feet flat." else null,
        )
    }
}

// --- Burpees ------------------------------------------------------------------------------

/**
 * Down: shoulders drop to near the floor with the torso flat (or pointing at the camera) and hands
 * on the floor. Up: back on your feet with hands above your head.
 */
class BurpeeAnalyzer : ExerciseAnalyzer {
    private val standing = DecayingMax()
    private val torso = DecayingMax()

    override fun analyze(b: Body, tMs: Long): Frame {
        val s = b.bestSide { intArrayOf(it.shoulder, it.hip, it.ankle, it.wrist) }
        val needed = intArrayOf(s.shoulder, s.hip, s.ankle, s.wrist, Lm.NOSE)
        if (!b.allVisible(*needed)) return Frame.lost(missingHint(b, needed))

        val height = standing.update(b.y[s.ankle] - b.y[s.shoulder], tMs)
        if (height < 1f) return Frame.lost(WHOLE)
        val p = (1f - (b.y[s.ankle] - b.y[s.shoulder]) / height).coerceIn(0f, 1.2f)

        val torsoLen = b.dist(s.shoulder, s.hip)
        val torsoRef = torso.update(torsoLen, tMs)
        val flat = b.elevation(s.hip, s.shoulder) < 40f || torsoLen < 0.6f * torsoRef
        val handsDown = b.y[s.wrist] > b.y[s.hip]
        val wrists = WRISTS.filter { b.visible(it) }
        val handsUp = wrists.isNotEmpty() && wrists.all { b.y[it] < b.y[Lm.NOSE] }

        return Frame(
            tracked = true,
            progress = p,
            bottomGate = flat && handsDown,
            bottomHint = "Hands on the floor and kick back into a plank.",
            topGate = handsUp,
            topHint = "Finish with a jump, hands overhead.",
            partialHint = "Get all the way down to the floor.",
        )
    }
}

// --- Overhead press -----------------------------------------------------------------------

class OverheadPressAnalyzer : ExerciseAnalyzer {
    private val armL = DecayingMax()
    private val armR = DecayingMax()

    override fun analyze(b: Body, tMs: Long): Frame {
        val needed = intArrayOf(Lm.L_SHOULDER, Lm.R_SHOULDER, Lm.L_ELBOW, Lm.R_ELBOW, Lm.L_WRIST, Lm.R_WRIST)
        if (!b.allVisible(*needed)) return Frame.lost(missingHint(b, needed))
        if (!isFacing(b)) return Frame.lost(FACE)

        fun press(s: Side, ref: DecayingMax): Float {
            val len = ref.update(b.dist(s.shoulder, s.elbow) + b.dist(s.elbow, s.wrist), tMs)
            return progress((b.y[s.shoulder] - b.y[s.wrist]) / max(len, 1f), 0.1f, 0.85f)
        }
        val l = press(Side.LEFT, armL)
        val r = press(Side.RIGHT, armR)
        val locked = b.angle(Lm.L_SHOULDER, Lm.L_ELBOW, Lm.L_WRIST) > 150f &&
            b.angle(Lm.R_SHOULDER, Lm.R_ELBOW, Lm.R_WRIST) > 150f

        return Frame(
            tracked = true,
            progress = min(l, r),
            returnProgress = max(l, r),
            attempt = max(l, r),
            bottomGate = locked,
            bottomHint = "Straighten both arms at the top.",
            partialHint = if (abs(l - r) > 0.4f) "Press with both arms." else "Press all the way up.",
        )
    }
}

// --- Mountain climbers --------------------------------------------------------------------

class MountainClimberAnalyzer : ExerciseAnalyzer {
    override fun analyze(b: Body, tMs: Long): Frame {
        val s = b.bestSide { intArrayOf(it.shoulder, it.elbow, it.wrist, it.hip) }
        val needed = intArrayOf(s.shoulder, s.elbow, s.wrist, s.hip, Lm.L_KNEE, Lm.R_KNEE)
        if (!b.allVisible(*needed)) return Frame.lost(missingHint(b, needed))
        if (!isSideOn(b)) return Frame.lost(TURN_SIDE)
        if (b.elevation(s.hip, s.shoulder) > 45f) return Frame.lost("Get into a high plank.")
        if (!armSupported(b, s)) return Frame.lost("Push up onto your hands.")

        // Hip angle closes from ~170 (leg back) to ~100 (knee at chest).
        val l = progress(b.angle(s.shoulder, Lm.L_HIP, Lm.L_KNEE), 165f, 105f)
        val r = progress(b.angle(s.shoulder, Lm.R_HIP, Lm.R_KNEE), 165f, 105f)
        return Frame(
            tracked = true,
            progress = max(l, r),
            left = l,
            right = r,
            partialHint = "Drive your knee toward your chest.",
        )
    }
}

// --- Plank (hold) -------------------------------------------------------------------------

class PlankAnalyzer : ExerciseAnalyzer {
    override fun analyze(b: Body, tMs: Long): Frame {
        val s = b.bestSide { intArrayOf(it.shoulder, it.elbow, it.hip, it.knee, it.ankle) }
        val needed = intArrayOf(s.shoulder, s.elbow, s.hip, s.knee, s.ankle)
        if (!b.allVisible(*needed)) return Frame.lost(missingHint(b, needed))
        if (!isSideOn(b)) return Frame.lost(TURN_SIDE)

        val problem = when {
            b.elevation(s.hip, s.shoulder) > 40f -> "Get down into a plank."
            !armSupported(b, s) -> "Push up onto your forearms or hands."
            b.angle(s.hip, s.knee, s.ankle) < 150f -> "Straighten your legs."
            b.angle(s.shoulder, s.hip, s.ankle) < 155f -> hipLineHint(b, s)
            else -> null
        }
        return Frame(tracked = true, holdOk = problem == null, hint = problem)
    }
}
