package neth.iecal.curboxworkoutunlock

import neth.iecal.curboxworkoutunlock.workout.ExerciseType
import neth.iecal.curboxworkoutunlock.workout.Level
import neth.iecal.curboxworkoutunlock.workout.PlanStep
import neth.iecal.curboxworkoutunlock.workout.WorkoutPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WorkoutPlanTest {
    private val curboxId = Regex("[A-Za-z0-9_.]{1,100}")

    @Test
    fun fixedPlanIdAndLabel() {
        val plan = WorkoutPlan.Fixed(listOf(PlanStep(ExerciseType.SQUAT, 15), PlanStep(ExerciseType.PLANK, 45)))
        assertEquals("wk1.sq15.pl45", plan.id)
        assertEquals("Workout: 15 squats + 45-second plank", plan.label)
        assertEquals(plan, WorkoutPlan.parse(plan.id))
    }

    @Test
    fun surprisePlanRoundTripsInCanonicalOrder() {
        val plan = WorkoutPlan.Surprise(Level.MEDIUM, setOf(ExerciseType.PLANK, ExerciseType.SQUAT, ExerciseType.PUSH_UP))
        assertEquals("wk1.rnd.m.sq.pu.pl", plan.id)
        assertEquals(plan, WorkoutPlan.parse(plan.id))
        assertEquals("Workout: 2 random exercises from squats, push-ups, plank", plan.label)
    }

    @Test
    fun everyIdAndLabelFitsCurboxRules() {
        val all = WorkoutPlan.Surprise(Level.HARD, ExerciseType.entries.toSet())
        assertTrue(curboxId.matches(all.id))
        assertTrue(all.label.length <= 100)
        ExerciseType.entries.forEach { e ->
            val longest = WorkoutPlan.Fixed(List(4) { PlanStep(e, e.maxTarget) })
            assertTrue(curboxId.matches(longest.id))
            assertTrue(longest.label, longest.label.length <= 100)
            assertEquals(longest, WorkoutPlan.parse(longest.id))
        }
        ExerciseType.entries.forEach { assertTrue(it.code.matches(Regex("[a-z]{2}"))) }
        assertEquals(ExerciseType.entries.size, ExerciseType.entries.map { it.code }.toSet().size)
    }

    @Test
    fun rejectsIdsThatAreNotExactlyCanonical() {
        listOf(
            "", "wk1", "wk2.sq15", "wk1.sq015", "wk1.zz10", "wk1.sq0", "wk1.sq101", "wk1.sq15.",
            "wk1.sq15.pu10.jj30.lu12.hk30", // more than four exercises
            "wk1.rnd.m.pu.sq",              // pool out of order
            "wk1.rnd.m.sq",                 // a surprise needs two exercises
            "wk1.rnd.m.sq.sq", "wk1.rnd.x.sq.pu", "WK1.sq15",
        ).forEach { assertNull(it, WorkoutPlan.parse(it)) }
    }

    @Test
    fun surprisePicksFromPoolAtDefaultTargets() {
        val pool = setOf(ExerciseType.SQUAT, ExerciseType.LUNGE, ExerciseType.BURPEE)
        val plan = WorkoutPlan.Surprise(Level.HARD, pool)
        repeat(50) { seed ->
            val steps = plan.resolve(Random(seed))
            assertEquals(3, steps.size)
            assertEquals(3, steps.map { it.exercise }.toSet().size)
            steps.forEach {
                assertTrue(it.exercise in pool)
                assertEquals(it.exercise.defaultTarget, it.target)
            }
        }
    }

    @Test
    fun defaultWorkoutsFitCurboxTimeLimit() {
        ExerciseType.entries.forEach {
            val plan = WorkoutPlan.Fixed(listOf(PlanStep(it, it.defaultTarget)))
            assertTrue("${it.name} takes too long", plan.estimateSeconds() < 3 * 60)
        }
    }
}
