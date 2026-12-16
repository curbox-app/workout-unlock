package neth.iecal.curboxworkoutunlock.pose

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Landmark indices. They match ML Kit's `PoseLandmark` constants (BlazePose topology) so a
 * detected pose can be copied straight in, but this file has no ML Kit dependency so the rep
 * logic stays testable on the JVM.
 */
object Lm {
    const val NOSE = 0
    const val L_SHOULDER = 11
    const val R_SHOULDER = 12
    const val L_ELBOW = 13
    const val R_ELBOW = 14
    const val L_WRIST = 15
    const val R_WRIST = 16
    const val L_HIP = 23
    const val R_HIP = 24
    const val L_KNEE = 25
    const val R_KNEE = 26
    const val L_ANKLE = 27
    const val R_ANKLE = 28
    const val COUNT = 33
}

/** One body side's joints, so side-view exercises can use whichever side faces the camera. */
data class Side(
    val shoulder: Int, val elbow: Int, val wrist: Int,
    val hip: Int, val knee: Int, val ankle: Int,
) {
    companion object {
        val LEFT = Side(Lm.L_SHOULDER, Lm.L_ELBOW, Lm.L_WRIST, Lm.L_HIP, Lm.L_KNEE, Lm.L_ANKLE)
        val RIGHT = Side(Lm.R_SHOULDER, Lm.R_ELBOW, Lm.R_WRIST, Lm.R_HIP, Lm.R_KNEE, Lm.R_ANKLE)
    }
}

/**
 * A pose in screen coordinates: x to the right, y downward, in pixels of the camera preview.
 * [v] is the landmark's in-frame likelihood (0..1).
 */
class Body(
    val x: FloatArray = FloatArray(Lm.COUNT),
    val y: FloatArray = FloatArray(Lm.COUNT),
    val v: FloatArray = FloatArray(Lm.COUNT),
) {
    fun visible(i: Int, min: Float = MIN_VISIBILITY) = v[i] >= min

    fun allVisible(vararg idx: Int) = idx.all { visible(it) }

    fun dist(a: Int, b: Int) = hypot(x[a] - x[b], y[a] - y[b])

    fun midX(a: Int, b: Int) = (x[a] + x[b]) / 2f
    fun midY(a: Int, b: Int) = (y[a] + y[b]) / 2f

    /** Interior angle at [b] in degrees (180 = straight). */
    fun angle(a: Int, b: Int, c: Int): Float {
        val abx = x[a] - x[b]; val aby = y[a] - y[b]
        val cbx = x[c] - x[b]; val cby = y[c] - y[b]
        val den = sqrt((abx * abx + aby * aby) * (cbx * cbx + cby * cby))
        if (den < 1e-6f) return 180f
        val cos = ((abx * cbx + aby * cby) / den).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(cos).toDouble()).toFloat()
    }

    /** Elevation of the segment a→b above the horizontal, 0..90 degrees, ignoring direction. */
    fun elevation(a: Int, b: Int): Float = elevationOf(x[a], y[a], x[b], y[b])

    /** The side whose joints (from [pick]) are most confidently in frame. */
    fun bestSide(pick: (Side) -> IntArray): Side {
        val l = pick(Side.LEFT).minOf { v[it] }
        val r = pick(Side.RIGHT).minOf { v[it] }
        return if (l >= r) Side.LEFT else Side.RIGHT
    }

    companion object {
        const val MIN_VISIBILITY = 0.5f

        fun distance(ax: Float, ay: Float, bx: Float, by: Float) = hypot(ax - bx, ay - by)

        /** Elevation of a segment above the horizontal, 0..90 degrees, ignoring direction. */
        fun elevationOf(ax: Float, ay: Float, bx: Float, by: Float): Float =
            Math.toDegrees(atan2(abs(ay - by), abs(bx - ax)).toDouble()).toFloat()
    }
}

/** The One Euro filter: smooths jitter when still, keeps lag low when moving fast. */
class OneEuroFilter(
    private val minCutoff: Float,
    private val beta: Float,
    private val dCutoff: Float = 1f,
) {
    private var prev = 0f
    private var dPrev = 0f
    private var tPrev = -1.0

    fun reset() {
        tPrev = -1.0
    }

    fun filter(value: Float, tSec: Double): Float {
        if (tPrev < 0) {
            tPrev = tSec; prev = value; dPrev = 0f
            return value
        }
        val dt = (tSec - tPrev).toFloat()
        if (dt <= 0f) return prev
        tPrev = tSec
        val dx = (value - prev) / dt
        val dHat = lerp(dPrev, dx, alpha(dt, dCutoff))
        val cutoff = minCutoff + beta * abs(dHat)
        val out = lerp(prev, value, alpha(dt, cutoff))
        prev = out; dPrev = dHat
        return out
    }

    private fun alpha(dt: Float, cutoff: Float): Float {
        val tau = 1f / (2f * Math.PI.toFloat() * cutoff)
        return 1f / (1f + tau / dt)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}

/** Smooths every landmark. Coordinates are normalised by [scale] so the tuning is resolution-free. */
class BodySmoother {
    private val fx = Array(Lm.COUNT) { OneEuroFilter(MIN_CUTOFF, BETA) }
    private val fy = Array(Lm.COUNT) { OneEuroFilter(MIN_CUTOFF, BETA) }
    private var lastMs = -1L

    fun smooth(raw: Body, tMs: Long, scale: Float): Body {
        if (lastMs >= 0 && tMs - lastMs > GAP_RESET_MS) reset()
        lastMs = tMs
        val s = if (scale > 0f) scale else 1f
        val t = tMs / 1000.0
        val out = Body()
        for (i in 0 until Lm.COUNT) {
            out.x[i] = fx[i].filter(raw.x[i] / s, t) * s
            out.y[i] = fy[i].filter(raw.y[i] / s, t) * s
            out.v[i] = raw.v[i]
        }
        return out
    }

    fun reset() {
        fx.forEach { it.reset() }
        fy.forEach { it.reset() }
    }

    private companion object {
        const val MIN_CUTOFF = 1.7f
        const val BETA = 1.2f
        const val GAP_RESET_MS = 600L
    }
}

/**
 * A body-size reference (such as a thigh's on-screen length) that follows the largest recent
 * value and slowly decays, so it adapts when the person steps closer or further away.
 * Using the max matters: limbs look shorter, never longer, when they point at the camera.
 */
class DecayingMax(private val decayPerSec: Float = 0.03f) {
    var value = 0f
        private set
    private var lastMs = -1L

    fun update(sample: Float, tMs: Long): Float {
        if (lastMs >= 0) {
            val dt = (tMs - lastMs).coerceAtLeast(0) / 1000f
            value *= exp(-decayPerSec * dt)
        }
        lastMs = tMs
        value = max(value, sample)
        return value
    }

    fun reset() {
        value = 0f; lastMs = -1L
    }
}
