package neth.iecal.curboxworkoutunlock.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import neth.iecal.curboxworkoutunlock.workout.ExerciseType

/**
 * A looping stick-figure demo of an exercise, drawn from a few keyframes. Side-view exercises
 * draw the far limbs fainter so the figure reads in depth.
 */
@Composable
fun ExerciseDemo(
    exercise: ExerciseType,
    color: Color,
    modifier: Modifier = Modifier,
    floor: Color = color.copy(alpha = 0.25f),
    animate: Boolean = true,
) {
    val demo = DEMOS.getValue(exercise)
    val n = demo.frames.size
    val phase by if (animate) {
        rememberInfiniteTransition(label = "demo").animateFloat(
            initialValue = 0f,
            targetValue = n.toFloat(),
            animationSpec = infiniteRepeatable(tween(demo.msPerFrame * n, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        )
    } else {
        rememberStatic(demo.still.toFloat())
    }

    Canvas(modifier) {
        val i = phase.toInt().coerceIn(0, n - 1)
        // Hold briefly on each keyframe, then ease to the next one.
        val local = (phase - i).coerceIn(0f, 1f)
        val t = FastOutSlowInEasing.transform(((local - 0.25f) / 0.75f).coerceIn(0f, 1f))
        val a = demo.frames[i]
        val b = demo.frames[(i + 1) % n]
        val s = minOf(size.width, size.height) / 100f
        val ox = (size.width - 100f * s) / 2f
        val oy = (size.height - 100f * s) / 2f
        fun p(j: Int): Offset {
            val x = a[j * 2] + (b[j * 2] - a[j * 2]) * t
            val y = a[j * 2 + 1] + (b[j * 2 + 1] - a[j * 2 + 1]) * t
            return Offset(ox + x * s, oy + y * s)
        }
        val stroke = 4.2f * s
        val far = if (demo.side) color.copy(alpha = color.alpha * 0.45f) else color

        drawLine(floor, Offset(ox + 4 * s, oy + 92 * s), Offset(ox + 96 * s, oy + 92 * s), 1.4f * s, StrokeCap.Round)
        fun limb(c: Color, vararg j: Int) {
            for (k in 0 until j.size - 1) drawLine(c, p(j[k]), p(j[k + 1]), stroke, StrokeCap.Round)
        }
        // Far side first, then the near side on top.
        limb(far, SL, EL, WL); limb(far, HL, KL, AL)
        limb(color, SL, SR); limb(color, HL, HR); limb(color, SL, HL); limb(color, SR, HR)
        limb(color, SR, ER, WR); limb(color, HR, KR, AR)
        drawCircle(color, 5.6f * s, p(HEAD), style = Stroke(stroke * 0.9f))
    }
}

@Composable
private fun rememberStatic(value: Float) = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(value) }

// Joint order inside each keyframe array (x, y pairs on a 100x100 canvas, y down).
private const val HEAD = 0
private const val SL = 1
private const val SR = 2
private const val EL = 3
private const val ER = 4
private const val WL = 5
private const val WR = 6
private const val HL = 7
private const val HR = 8
private const val KL = 9
private const val KR = 10
private const val AL = 11
private const val AR = 12

private class Demo(val side: Boolean, val msPerFrame: Int, val still: Int, val frames: List<FloatArray>)

/** Side view, both sides of the body in the same place. */
private fun side(head: Pt, sh: Pt, el: Pt, wr: Pt, hip: Pt, kn: Pt, an: Pt) =
    split(head, sh, sh, el, el, wr, wr, hip, hip, kn, kn, an, an)

private fun split(vararg p: Pt) = FloatArray(p.size * 2).also { a ->
    p.forEachIndexed { i, pt -> a[i * 2] = pt.x; a[i * 2 + 1] = pt.y }
}

private data class Pt(val x: Float, val y: Float)
private fun pt(x: Number, y: Number) = Pt(x.toFloat(), y.toFloat())

private val STAND_SIDE = side(pt(50, 12), pt(50, 25), pt(50, 39), pt(51, 52), pt(50, 53), pt(50, 71), pt(50, 89))
private val STAND_FRONT = split(
    pt(50, 12), pt(41, 25), pt(59, 25), pt(39, 39), pt(61, 39), pt(39, 52), pt(61, 52),
    pt(45, 53), pt(55, 53), pt(45, 71), pt(55, 71), pt(45, 89), pt(55, 89),
)

private val DEMOS: Map<ExerciseType, Demo> = mapOf(
    ExerciseType.SQUAT to Demo(
        side = true, msPerFrame = 1100, still = 1,
        frames = listOf(
            STAND_SIDE,
            side(pt(66, 38), pt(60, 49), pt(73, 50), pt(86, 50), pt(42, 70), pt(61, 73), pt(50, 89)),
        ),
    ),
    ExerciseType.PUSH_UP to Demo(
        side = true, msPerFrame = 1000, still = 1,
        frames = listOf(
            side(pt(85, 55), pt(74, 60), pt(74, 72), pt(74, 85), pt(44, 72), pt(29, 78), pt(14, 84)),
            side(pt(85, 73), pt(74, 77), pt(65, 74), pt(74, 85), pt(44, 80.5f), pt(29, 82.3f), pt(14, 84)),
        ),
    ),
    ExerciseType.JUMPING_JACK to Demo(
        side = false, msPerFrame = 600, still = 1,
        frames = listOf(
            STAND_FRONT,
            split(
                pt(50, 10), pt(41, 23), pt(59, 23), pt(33, 12), pt(67, 12), pt(30, 1), pt(70, 1),
                pt(45, 51), pt(55, 51), pt(39, 70), pt(61, 70), pt(31, 89), pt(69, 89),
            ),
        ),
    ),
    ExerciseType.LUNGE to run {
        val down = { near: Boolean ->
            val front = arrayOf(pt(64, 68), pt(64, 89)) // knee, ankle
            val back = arrayOf(pt(40, 86), pt(26, 88))
            val (kl, al) = if (near) back else front
            val (kr, ar) = if (near) front else back
            split(
                pt(48, 27), pt(48, 40), pt(48, 40), pt(49, 54), pt(49, 54), pt(50, 66), pt(50, 66),
                pt(48, 68), pt(48, 68), kl, kr, al, ar,
            )
        }
        Demo(side = true, msPerFrame = 1100, still = 1, frames = listOf(STAND_SIDE, down(true), STAND_SIDE, down(false)))
    },
    ExerciseType.HIGH_KNEES to run {
        val up = { left: Boolean ->
            val raised = arrayOf(pt(0, 55), pt(0, 72))
            val down = arrayOf(pt(0, 71), pt(0, 89))
            val l = if (left) raised else down
            val r = if (left) down else raised
            split(
                pt(50, 12), pt(41, 25), pt(59, 25), pt(37, 37), pt(63, 37), pt(41, 45), pt(59, 45),
                pt(45, 53), pt(55, 53), pt(45, l[0].y), pt(55, r[0].y), pt(45, l[1].y), pt(55, r[1].y),
            )
        }
        val stand = up(true).copyOf().also { it[KL * 2 + 1] = 71f; it[AL * 2 + 1] = 89f }
        Demo(side = false, msPerFrame = 320, still = 1, frames = listOf(stand, up(true), stand, up(false)))
    },
    ExerciseType.SIT_UP to Demo(
        side = true, msPerFrame = 1200, still = 1,
        frames = listOf(
            side(pt(13, 80), pt(24, 82), pt(27, 75), pt(16, 76), pt(50, 84), pt(64, 68), pt(78, 86)),
            side(pt(37, 47), pt(41, 59), pt(48, 54), pt(38, 48), pt(50, 84), pt(64, 68), pt(78, 86)),
        ),
    ),
    ExerciseType.BURPEE to run {
        val crouch = side(pt(68, 48), pt(60, 55), pt(64, 70), pt(66, 86), pt(44, 70), pt(60, 74), pt(50, 89))
        val plank = side(pt(82, 57), pt(72, 62), pt(72, 74), pt(72, 86), pt(45, 73), pt(31, 79), pt(16, 84))
        val jump = side(pt(50, 8), pt(50, 21), pt(51, 9), pt(52, 0), pt(50, 49), pt(50, 67), pt(51, 85))
        Demo(side = true, msPerFrame = 700, still = 2, frames = listOf(STAND_SIDE, crouch, plank, crouch, jump))
    },
    ExerciseType.OVERHEAD_PRESS to Demo(
        side = false, msPerFrame = 1000, still = 1,
        frames = listOf(
            split(
                pt(50, 12), pt(41, 25), pt(59, 25), pt(33, 33), pt(67, 33), pt(34, 21), pt(66, 21),
                pt(45, 53), pt(55, 53), pt(45, 71), pt(55, 71), pt(45, 89), pt(55, 89),
            ),
            split(
                pt(50, 12), pt(41, 25), pt(59, 25), pt(37, 12), pt(63, 12), pt(38, 0), pt(62, 0),
                pt(45, 53), pt(55, 53), pt(45, 71), pt(55, 71), pt(45, 89), pt(55, 89),
            ),
        ),
    ),
    ExerciseType.MOUNTAIN_CLIMBER to run {
        val pose = { leftIn: Boolean ->
            val inK = pt(60, 75); val inA = pt(48, 84)
            val backK = pt(31, 77); val backA = pt(16, 84)
            split(
                pt(82, 55), pt(72, 60), pt(72, 60), pt(72, 73), pt(72, 73), pt(72, 86), pt(72, 86),
                pt(45, 70), pt(45, 70),
                if (leftIn) inK else backK, if (leftIn) backK else inK,
                if (leftIn) inA else backA, if (leftIn) backA else inA,
            )
        }
        Demo(side = true, msPerFrame = 420, still = 0, frames = listOf(pose(true), pose(false)))
    },
    ExerciseType.PLANK to Demo(
        side = true, msPerFrame = 1600, still = 0,
        frames = listOf(
            side(pt(85, 66), pt(74, 70), pt(74, 86), pt(88, 86), pt(45, 76), pt(30, 80), pt(14, 84)),
            side(pt(85, 65.5f), pt(74, 69.5f), pt(74, 86), pt(88, 86), pt(45, 75.2f), pt(30, 79.6f), pt(14, 84)),
        ),
    ),
)
