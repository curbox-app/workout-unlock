package neth.iecal.curboxworkoutunlock

import neth.iecal.curboxworkoutunlock.pose.Body
import neth.iecal.curboxworkoutunlock.pose.Lm
import neth.iecal.curboxworkoutunlock.workout.Cue
import neth.iecal.curboxworkoutunlock.workout.ExerciseType
import neth.iecal.curboxworkoutunlock.workout.Phase
import neth.iecal.curboxworkoutunlock.workout.PlanStep
import neth.iecal.curboxworkoutunlock.workout.WorkoutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Drives the real analyzers, counters and engine with synthetic people moving at 30 fps.
 * Coordinates are screen pixels (y down) with realistic limb proportions; side views face right.
 */
class ExerciseSimulationTest {

    private class Pose(val pts: Map<Int, Pair<Float, Float>>) {
        fun body() = Body().also { b ->
            pts.forEach { (i, p) -> b.x[i] = p.first; b.y[i] = p.second; b.v[i] = 0.99f }
        }

        fun lerp(o: Pose, t: Float) = Pose(pts.mapValues { (k, a) ->
            val b = o.pts.getValue(k)
            (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)
        })

        fun with(vararg changes: Pair<Int, Pair<Number, Number>>) =
            Pose(pts + changes.map { (k, v) -> k to (v.first.toFloat() to v.second.toFloat()) })
    }

    private fun p(x: Number, y: Number) = x.toFloat() to y.toFloat()

    /** Side view: both sides of the body overlap. */
    private fun side(
        head: Pair<Float, Float>, sh: Pair<Float, Float>, el: Pair<Float, Float>, wr: Pair<Float, Float>,
        hip: Pair<Float, Float>, kn: Pair<Float, Float>, an: Pair<Float, Float>,
    ) = Pose(
        mapOf(
            Lm.NOSE to head, Lm.L_SHOULDER to sh, Lm.R_SHOULDER to sh, Lm.L_ELBOW to el, Lm.R_ELBOW to el,
            Lm.L_WRIST to wr, Lm.R_WRIST to wr, Lm.L_HIP to hip, Lm.R_HIP to hip,
            Lm.L_KNEE to kn, Lm.R_KNEE to kn, Lm.L_ANKLE to an, Lm.R_ANKLE to an,
        )
    )

    private val standFront = Pose(
        mapOf(
            Lm.NOSE to p(500, 120), Lm.L_SHOULDER to p(410, 250), Lm.R_SHOULDER to p(590, 250),
            Lm.L_ELBOW to p(390, 390), Lm.R_ELBOW to p(610, 390), Lm.L_WRIST to p(390, 520), Lm.R_WRIST to p(610, 520),
            Lm.L_HIP to p(450, 530), Lm.R_HIP to p(550, 530), Lm.L_KNEE to p(450, 710), Lm.R_KNEE to p(550, 710),
            Lm.L_ANKLE to p(450, 890), Lm.R_ANKLE to p(550, 890),
        )
    )
    private val standSide = side(p(500, 120), p(500, 250), p(500, 390), p(510, 520), p(500, 530), p(500, 710), p(500, 890))

    private class Sim(exercise: ExerciseType, target: Int) {
        val engine = WorkoutEngine(listOf(PlanStep(exercise, target)))
        var t = 10_000L
        val said = mutableListOf<String>()

        init {
            engine.begin(t)
        }

        val count get() = engine.snapshot.count

        fun feed(pose: Pose) {
            engine.onFrame(pose.body(), t).forEach { if (it is Cue.Say) said += it.text }
            t += 33
        }

        fun hold(pose: Pose, ms: Int) = repeat(ms / 33) { feed(pose) }

        fun move(a: Pose, b: Pose, ms: Int) {
            val n = ms / 33
            for (i in 1..n) feed(a.lerp(b, i / n.toFloat()))
        }

        fun reps(top: Pose, bottom: Pose, n: Int, downMs: Int = 900, upMs: Int = 900) = repeat(n) {
            move(top, bottom, downMs); hold(bottom, 200); move(bottom, top, upMs); hold(top, 300)
        }
    }

    // --- Squats -------------------------------------------------------------------------------

    private val squatSide = side(p(660, 380), p(600, 490), p(730, 500), p(860, 500), p(420, 700), p(610, 730), p(500, 890))
    private val squatFront = standFront.with(
        Lm.NOSE to p(500, 330), Lm.L_SHOULDER to p(410, 460), Lm.R_SHOULDER to p(590, 460),
        Lm.L_ELBOW to p(400, 560), Lm.R_ELBOW to p(600, 560), Lm.L_WRIST to p(420, 600), Lm.R_WRIST to p(580, 600),
        Lm.L_HIP to p(450, 690), Lm.R_HIP to p(550, 690), Lm.L_KNEE to p(420, 720), Lm.R_KNEE to p(580, 720),
    )

    @Test
    fun squatsCountedSideOn() {
        val sim = Sim(ExerciseType.SQUAT, 3)
        sim.hold(standSide, 600)
        sim.reps(standSide, squatSide, 3)
        assertEquals(3, sim.count)
        assertEquals(Phase.DONE, sim.engine.phase)
    }

    @Test
    fun squatsCountedFacingTheCamera() {
        // Facing the camera the knee angle barely changes on screen; hip depth still reads.
        val sim = Sim(ExerciseType.SQUAT, 5)
        sim.hold(standFront, 600)
        sim.reps(standFront, squatFront, 4)
        assertEquals(4, sim.count)
    }

    @Test
    fun halfSquatsAndKneeRaisesDontCount() {
        val sim = Sim(ExerciseType.SQUAT, 5)
        sim.hold(standFront, 600)
        sim.reps(standFront, standFront.lerp(squatFront, 0.35f), 2)
        val kneeUp = standFront.with(Lm.L_KNEE to p(450, 545), Lm.L_ANKLE to p(450, 720))
        sim.reps(standFront, kneeUp, 2)
        assertEquals(0, sim.count)
        assertTrue(sim.said.any { it.startsWith("Go lower") })
    }

    @Test
    fun squatNeedsFeetInView() {
        val sim = Sim(ExerciseType.SQUAT, 5)
        val noFeet = Pose(standFront.pts).body().also {
            it.v[Lm.L_ANKLE] = 0.1f; it.v[Lm.R_ANKLE] = 0.1f
        }
        repeat(30) { sim.engine.onFrame(noFeet, sim.t); sim.t += 33 }
        assertEquals("Step back so I can see your feet.", sim.engine.snapshot.status?.text)
    }

    // --- Push-ups -----------------------------------------------------------------------------

    // Arms are 130 + 130 px; at the bottom the elbow is at ~84 degrees.
    private val pushTop = side(p(850, 550), p(740, 590), p(740, 720), p(740, 850), p(440, 700), p(290, 770), p(140, 840))
    private val pushBottom = side(p(830, 650), p(720, 678), p(634, 775), p(740, 850), p(440, 760), p(290, 800), p(140, 840))

    @Test
    fun pushUpsCounted() {
        val sim = Sim(ExerciseType.PUSH_UP, 3)
        sim.hold(pushTop, 500)
        sim.reps(pushTop, pushBottom, 3, downMs = 700, upMs = 700)
        assertEquals(3, sim.count)
    }

    @Test
    fun saggingHipsDontCount() {
        val sim = Sim(ExerciseType.PUSH_UP, 3)
        sim.hold(pushTop, 500)
        val sagTop = pushTop.with(Lm.L_HIP to p(440, 830), Lm.R_HIP to p(440, 830))
        val sagBottom = pushBottom.with(Lm.L_HIP to p(440, 845), Lm.R_HIP to p(440, 845))
        sim.reps(sagTop, sagBottom, 2)
        assertEquals(0, sim.count)
        assertTrue(sim.said.contains("Lift your hips into a straight line."))
    }

    @Test
    fun bendingElbowsWhileLyingFlatDoesntCount() {
        val sim = Sim(ExerciseType.PUSH_UP, 3)
        val flatArmsOut = side(p(900, 820), p(740, 825), p(805, 835), p(870, 845), p(440, 832), p(290, 836), p(140, 840))
        val flatBent = flatArmsOut.with(
            Lm.L_ELBOW to p(700, 760), Lm.R_ELBOW to p(700, 760), Lm.L_WRIST to p(760, 845), Lm.R_WRIST to p(760, 845),
        )
        sim.hold(flatArmsOut, 500)
        sim.reps(flatArmsOut, flatBent, 2)
        sim.hold(flatArmsOut, 2000)
        assertEquals(0, sim.count)
    }

    @Test
    fun pushUpsNeedASideView() {
        val sim = Sim(ExerciseType.PUSH_UP, 3)
        // Camera on the floor in front of the head: the torso points at the lens, so it looks short.
        val facing = pushTop.with(
            Lm.L_SHOULDER to p(410, 600), Lm.R_SHOULDER to p(590, 600), Lm.L_HIP to p(460, 560), Lm.R_HIP to p(540, 560),
        )
        sim.hold(facing, 300)
        assertEquals("Turn side-on to the camera.", sim.engine.snapshot.status?.text)
    }

    // --- Jumping jacks ------------------------------------------------------------------------

    private val jackOpen = Pose(
        mapOf(
            Lm.NOSE to p(500, 100), Lm.L_SHOULDER to p(410, 230), Lm.R_SHOULDER to p(590, 230),
            Lm.L_ELBOW to p(330, 120), Lm.R_ELBOW to p(670, 120), Lm.L_WRIST to p(300, 10), Lm.R_WRIST to p(700, 10),
            Lm.L_HIP to p(450, 510), Lm.R_HIP to p(550, 510), Lm.L_KNEE to p(390, 700), Lm.R_KNEE to p(610, 700),
            Lm.L_ANKLE to p(310, 890), Lm.R_ANKLE to p(690, 890),
        )
    )

    @Test
    fun jumpingJacksCounted() {
        val sim = Sim(ExerciseType.JUMPING_JACK, 10)
        sim.hold(standFront, 400)
        sim.reps(standFront, jackOpen, 6, downMs = 330, upMs = 330)
        assertEquals(6, sim.count)
    }

    @Test
    fun jacksWithoutArmsDontCount() {
        val sim = Sim(ExerciseType.JUMPING_JACK, 10)
        val legsOnly = standFront.with(
            Lm.L_KNEE to p(390, 700), Lm.R_KNEE to p(610, 700), Lm.L_ANKLE to p(310, 890), Lm.R_ANKLE to p(690, 890),
        )
        sim.hold(standFront, 400)
        sim.reps(standFront, legsOnly, 3, downMs = 330, upMs = 330)
        assertEquals(0, sim.count)
        assertTrue(sim.said.contains("Hands all the way overhead."))
    }

    // --- Lunges -------------------------------------------------------------------------------

    private val lunge = side(p(480, 270), p(480, 400), p(490, 540), p(500, 660), p(480, 680), p(640, 680), p(640, 890))
        .with(Lm.L_KNEE to p(400, 860), Lm.L_ANKLE to p(260, 880))

    @Test
    fun lungesCountedButSquatsDont() {
        val sim = Sim(ExerciseType.LUNGE, 5)
        sim.hold(standSide, 500)
        sim.reps(standSide, lunge, 2)
        assertEquals(2, sim.count)
        sim.reps(standSide, squatSide, 1)
        assertEquals(2, sim.count)
        assertTrue(sim.said.any { it.startsWith("Step one leg back") })
    }

    // --- High knees and mountain climbers -----------------------------------------------------

    @Test
    fun highKneesCountEachKneeAndWantAlternation() {
        val sim = Sim(ExerciseType.HIGH_KNEES, 20)
        val left = standFront.with(Lm.L_KNEE to p(450, 545), Lm.L_ANKLE to p(450, 720))
        val right = standFront.with(Lm.R_KNEE to p(550, 545), Lm.R_ANKLE to p(550, 720))
        sim.hold(standFront, 300)
        repeat(4) {
            sim.move(standFront, left, 200); sim.move(left, standFront, 200)
            sim.move(standFront, right, 200); sim.move(right, standFront, 200)
        }
        assertEquals(8, sim.count)
        repeat(3) { sim.move(standFront, left, 200); sim.move(left, standFront, 200) }
        // Left after right counts; one repeat is forgiven (a missed detection); the next isn't.
        assertEquals(10, sim.count)
        assertTrue(sim.said.contains("Switch legs."))
    }

    @Test
    fun mountainClimbersCounted() {
        val sim = Sim(ExerciseType.MOUNTAIN_CLIMBER, 10)
        val base = side(p(820, 550), p(720, 600), p(720, 730), p(720, 860), p(450, 700), p(310, 770), p(160, 840))
        val leftIn = base.with(Lm.L_KNEE to p(600, 750), Lm.L_ANKLE to p(480, 840))
        val rightIn = base.with(Lm.R_KNEE to p(600, 750), Lm.R_ANKLE to p(480, 840))
        sim.hold(base, 300)
        repeat(3) {
            sim.move(base, leftIn, 200); sim.move(leftIn, base, 200)
            sim.move(base, rightIn, 200); sim.move(rightIn, base, 200)
        }
        assertEquals(6, sim.count)
    }

    // --- Sit-ups, burpees, overhead press -----------------------------------------------------

    @Test
    fun sitUpsCounted() {
        val sim = Sim(ExerciseType.SIT_UP, 5)
        val lying = side(p(130, 800), p(240, 820), p(270, 750), p(160, 760), p(500, 840), p(640, 680), p(780, 860))
        val up = side(p(370, 470), p(410, 590), p(480, 540), p(380, 480), p(500, 840), p(640, 680), p(780, 860))
        sim.hold(lying, 400)
        sim.reps(lying, up, 3, downMs = 800, upMs = 800)
        assertEquals(3, sim.count)
    }

    @Test
    fun burpeesNeedPlankAndJump() {
        val sim = Sim(ExerciseType.BURPEE, 5)
        val crouch = side(p(680, 480), p(600, 550), p(640, 700), p(660, 860), p(440, 700), p(600, 740), p(500, 890))
        val plank = side(p(820, 570), p(720, 620), p(720, 740), p(720, 860), p(450, 730), p(310, 790), p(160, 840))
        val jump = side(p(500, 80), p(500, 210), p(510, 90), p(520, 0), p(500, 490), p(500, 670), p(510, 850))
        fun burpee(finish: Pose) {
            sim.move(standSide, crouch, 400); sim.move(crouch, plank, 400); sim.hold(plank, 200)
            sim.move(plank, crouch, 400); sim.move(crouch, standSide, 400); sim.move(standSide, finish, 300)
            sim.move(finish, standSide, 300); sim.hold(standSide, 300)
        }
        sim.hold(standSide, 500)
        burpee(jump)
        burpee(jump)
        assertEquals(2, sim.count)
        burpee(standSide) // no jump, hands never go overhead
        sim.hold(standSide, 2000)
        assertEquals(2, sim.count)
        assertTrue(sim.said.contains("Finish with a jump, hands overhead."))
        // A squat isn't a burpee.
        sim.reps(standSide, squatSide, 1)
        assertEquals(2, sim.count)
    }

    @Test
    fun overheadPressNeedsLockout() {
        val sim = Sim(ExerciseType.OVERHEAD_PRESS, 5)
        val rack = standFront.with(
            Lm.L_ELBOW to p(330, 330), Lm.R_ELBOW to p(670, 330), Lm.L_WRIST to p(340, 210), Lm.R_WRIST to p(660, 210),
        )
        val top = standFront.with(
            Lm.L_ELBOW to p(370, 120), Lm.R_ELBOW to p(630, 120), Lm.L_WRIST to p(380, 0), Lm.R_WRIST to p(620, 0),
        )
        sim.hold(rack, 400)
        sim.reps(rack, top, 3, downMs = 600, upMs = 600)
        assertEquals(3, sim.count)
        val oneArm = rack.with(Lm.L_ELBOW to p(370, 120), Lm.L_WRIST to p(380, 0))
        sim.reps(rack, oneArm, 2, downMs = 600, upMs = 600)
        assertEquals(3, sim.count)
        assertTrue(sim.said.contains("Press with both arms."))
    }

    // --- Plank --------------------------------------------------------------------------------

    private val plank = side(p(850, 660), p(740, 700), p(740, 860), p(880, 860), p(450, 760), p(300, 800), p(140, 840))

    @Test
    fun plankClockRunsOnlyInPosition() {
        val sim = Sim(ExerciseType.PLANK, 10)
        val lyingFlat = side(p(860, 825), p(740, 830), p(800, 840), p(870, 845), p(450, 835), p(300, 838), p(140, 840))
        sim.hold(lyingFlat, 3000)
        assertEquals(0, sim.count)
        sim.hold(plank, 6000)
        assertTrue(sim.count in 5..6)
        val piked = plank.with(
            Lm.L_HIP to p(450, 640), Lm.R_HIP to p(450, 640), Lm.L_KNEE to p(295, 740), Lm.R_KNEE to p(295, 740),
        )
        sim.hold(piked, 3000)
        val afterPike = sim.count
        assertTrue(afterPike <= 7)
        assertTrue(sim.said.contains("Lower your hips into a straight line."))
        sim.hold(plank, 6000)
        assertEquals(Phase.DONE, sim.engine.phase)
    }

    // --- Engine flow --------------------------------------------------------------------------

    @Test
    fun circuitRestsThenMovesOn() {
        val engine = WorkoutEngine(listOf(PlanStep(ExerciseType.SQUAT, 1), PlanStep(ExerciseType.PUSH_UP, 1)))
        var t = 0L
        engine.begin(t)
        fun feed(p: Pose, ms: Int) = repeat(ms / 33) { engine.onFrame(p.body(), t); t += 33 }
        fun move(a: Pose, b: Pose) = repeat(27) { i -> engine.onFrame(a.lerp(b, (i + 1) / 27f).body(), t); t += 33 }
        feed(standSide, 500); move(standSide, squatSide); move(squatSide, standSide)
        assertEquals(Phase.REST, engine.phase)
        assertEquals(1, engine.snapshot.next?.target)
        // Reps during the rest don't count toward the next exercise.
        feed(pushTop, 500); move(pushTop, pushBottom); move(pushBottom, pushTop)
        engine.tick(t + 10_000)
        assertEquals(Phase.ACTIVE, engine.phase)
        assertEquals(ExerciseType.PUSH_UP, engine.snapshot.step.exercise)
        assertEquals(0, engine.snapshot.count)
    }
}
