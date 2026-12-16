package neth.iecal.curboxworkoutunlock.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import neth.iecal.curboxworkoutunlock.ui.theme.Gym

/**
 * Seven-segment digits, like the LED interval clock on a gym wall. Unlit segments stay faintly
 * visible, the way they do on the real thing. Supports 0-9, ':' and ' '.
 */
@Composable
fun SegmentDisplay(
    text: String,
    digitHeight: Dp,
    modifier: Modifier = Modifier,
    lit: Color = Gym.Led,
    unlit: Color = Gym.LedOff,
    spokenAs: String = text,
) {
    val digitWidth = digitHeight * DIGIT_ASPECT
    val gap = digitHeight * GAP
    val colonWidth = digitHeight * COLON_ASPECT
    val totalWidth = text.fold(digitWidth * 0) { acc, c ->
        acc + (if (c == ':') colonWidth else digitWidth) + gap
    } - gap + digitHeight * SLANT

    Canvas(
        modifier
            .width(totalWidth)
            .height(digitHeight)
            .semantics { contentDescription = spokenAs }
    ) {
        val h = size.height
        val w = digitWidth.toPx()
        val t = h * THICKNESS
        val slant = SLANT
        var x = 0f
        for (c in text) {
            if (c == ':') {
                val cw = colonWidth.toPx()
                val r = t * 0.55f
                for (fy in floatArrayOf(0.32f, 0.68f)) {
                    val cy = h * fy
                    drawCircle(lit, r, Offset(x + cw / 2 + (h - cy) * slant, cy))
                }
                x += cw + gap.toPx()
                continue
            }
            val mask = SEGMENTS[c] ?: 0
            for (seg in 0 until 7) {
                val on = mask and (1 shl seg) != 0
                drawPath(segmentPath(seg, x, w, h, t, slant), if (on) lit else unlit)
            }
            x += w + gap.toPx()
        }
    }
}

/** Hexagonal bar for segment [seg] (a..g = 0..6) of a digit at [x0], skewed by [slant]. */
private fun segmentPath(seg: Int, x0: Float, w: Float, h: Float, t: Float, slant: Float): Path {
    val half = t / 2f
    val inset = t * 0.12f // hairline gap between neighbouring segments
    val mid = h / 2f
    fun skew(x: Float, y: Float) = Offset(x0 + x + (h - y) * slant, y)

    val points: List<Offset> = when (seg) {
        0, 3, 6 -> { // horizontal: top, bottom, middle
            val cy = when (seg) { 0 -> half; 3 -> h - half; else -> mid }
            val l = half + inset
            val r = w - half - inset
            listOf(
                skew(l, cy), skew(l + half, cy - half), skew(r - half, cy - half),
                skew(r, cy), skew(r - half, cy + half), skew(l + half, cy + half),
            )
        }
        else -> { // vertical: b top-right, c bottom-right, e bottom-left, f top-left
            val cx = if (seg == 1 || seg == 2) w - half else half
            val (top, bottom) = if (seg == 1 || seg == 5) half to mid else mid to h - half
            val tp = top + inset
            val bt = bottom - inset
            listOf(
                skew(cx, tp), skew(cx + half, tp + half), skew(cx + half, bt - half),
                skew(cx, bt), skew(cx - half, bt - half), skew(cx - half, tp + half),
            )
        }
    }
    return Path().apply {
        moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
        close()
    }
}

private const val DIGIT_ASPECT = 0.56f
private const val COLON_ASPECT = 0.22f
private const val GAP = 0.12f
private const val THICKNESS = 0.12f
private const val SLANT = 0.08f

// Bits: a=0 top, b=1 top-right, c=2 bottom-right, d=3 bottom, e=4 bottom-left, f=5 top-left, g=6 middle.
private val SEGMENTS = mapOf(
    '0' to 0b0111111, '1' to 0b0000110, '2' to 0b1011011, '3' to 0b1001111, '4' to 0b1100110,
    '5' to 0b1101101, '6' to 0b1111101, '7' to 0b0000111, '8' to 0b1111111, '9' to 0b1101111,
    ' ' to 0,
)
