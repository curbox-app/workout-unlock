package neth.iecal.curboxworkoutunlock

import neth.iecal.curboxworkoutunlock.pose.Frame
import neth.iecal.curboxworkoutunlock.pose.HoldEvent
import neth.iecal.curboxworkoutunlock.pose.HoldTimer
import neth.iecal.curboxworkoutunlock.pose.RepCounter
import neth.iecal.curboxworkoutunlock.pose.RepEvent
import neth.iecal.curboxworkoutunlock.pose.RepSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepCounterTest {
    private val spec = RepSpec(high = 0.6f, low = 0.2f, partial = 0.3f, minRepMs = 600, partialHint = "Go lower.")
    private var t = 0L

    /** Feeds progress values at 30 fps and returns the events. */
    private fun RepCounter.feed(values: List<Float>, frame: (Float) -> Frame = { Frame(tracked = true, progress = it) }): List<RepEvent> =
        values.mapNotNull { p -> update(frame(p), p, p, p, t).also { t += 33 } }

    private fun ramp(from: Float, to: Float, frames: Int) = List(frames) { i -> from + (to - from) * (i + 1) / frames }
    private fun rep(depth: Float = 0.9f, frames: Int = 20) = ramp(0f, depth, frames) + ramp(depth, 0f, frames)

    @Test
    fun countsAFullRep() {
        val c = RepCounter(spec)
        val events = c.feed(List(5) { 0f } + rep())
        assertEquals(listOf(RepEvent.Counted), events)
    }

    @Test
    fun mustStartFromTheStartPosition() {
        val c = RepCounter(spec)
        // Already at the bottom when tracking begins: coming up must not count.
        val events = c.feed(List(5) { 0.9f } + ramp(0.9f, 0f, 20))
        assertTrue(events.isEmpty())
        assertEquals(listOf(RepEvent.Counted), c.feed(rep()))
    }

    @Test
    fun shallowRepIsRejectedWithHint() {
        val c = RepCounter(spec)
        val events = c.feed(List(5) { 0f } + rep(depth = 0.45f))
        assertEquals(listOf(RepEvent.Rejected("Go lower.")), events)
    }

    @Test
    fun jitterAroundThresholdsCountsOnce() {
        val c = RepCounter(spec)
        val bottom = List(30) { i -> if (i % 2 == 0) 0.58f else 0.63f }
        val top = List(30) { i -> if (i % 2 == 0) 0.18f else 0.24f }
        val events = c.feed(List(5) { 0f } + ramp(0f, 0.63f, 15) + bottom + ramp(0.6f, 0.18f, 15) + top)
        assertEquals(1, events.count { it == RepEvent.Counted })
    }

    @Test
    fun tooFastIsRejected() {
        val c = RepCounter(spec)
        val events = c.feed(List(5) { 0f } + rep(frames = 6))
        assertEquals(listOf(RepEvent.Rejected("Too fast. Control the movement.")), events)
    }

    @Test
    fun bottomGateMustBeSeen() {
        val c = RepCounter(spec)
        val events = c.feed(List(5) { 0f } + rep()) { Frame(tracked = true, progress = it, bottomGate = false, bottomHint = "Lunge.") }
        assertEquals(listOf(RepEvent.Rejected("Lunge.")), events)
    }

    @Test
    fun topGateWaitsThenRejects() {
        val c = RepCounter(spec)
        val events = c.feed(List(5) { 0f } + rep() + List(80) { 0f }) {
            Frame(tracked = true, progress = it, topGate = false, topHint = "Hands up.")
        }
        assertEquals(listOf(RepEvent.Rejected("Hands up.")), events)
    }

    @Test
    fun mostlyBadFormIsRejected() {
        val c = RepCounter(spec)
        val events = c.feed(List(5) { 0f } + rep()) { Frame(tracked = true, progress = it, formOk = it < 0.1f, hint = "Straight back.") }
        assertEquals(listOf(RepEvent.Rejected("Straight back.")), events)
    }

    @Test
    fun losingTrackingMidRepResets() {
        val c = RepCounter(spec)
        c.feed(List(5) { 0f } + ramp(0f, 0.9f, 20))
        val lost = c.feed(List(60) { 0.9f }) { Frame(tracked = false) }
        assertEquals(listOf(RepEvent.Rejected("Lost sight of you. That rep didn't count.")), lost)
        // Coming back up from the bottom doesn't count; a fresh rep does.
        assertTrue(c.feed(ramp(0.9f, 0f, 20)).none { it == RepEvent.Counted })
        assertEquals(listOf(RepEvent.Counted), c.feed(rep()))
    }

    @Test
    fun holdTimerCountsOnlyGoodFormWithGrace() {
        val h = HoldTimer(graceMs = 500)
        var now = 0L
        fun run(frames: Int, ok: Boolean): List<HoldEvent> = List(frames) {
            h.update(Frame(tracked = true, holdOk = ok, hint = "Hips up."), now).also { now += 100 }
        }.filterNotNull()

        assertEquals(listOf(HoldEvent.Started), run(31, ok = true))
        assertEquals(3000L, h.heldMs)
        run(3, ok = false) // a wobble inside the grace period
        assertTrue(h.holding)
        assertEquals(listOf(HoldEvent.Broken("Hips up.")), run(10, ok = false))
        val held = h.heldMs
        run(10, ok = false)
        assertEquals(held, h.heldMs)
    }
}
