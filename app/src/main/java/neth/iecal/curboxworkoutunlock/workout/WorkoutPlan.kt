package neth.iecal.curboxworkoutunlock.workout

import kotlin.random.Random

data class PlanStep(val exercise: ExerciseType, val target: Int) {
    val label get() = exercise.describe(target)
}

enum class Level(val code: String, val count: Int, val title: String) {
    EASY("e", 1, "Easy"), MEDIUM("m", 2, "Medium"), HARD("h", 3, "Hard");

    companion object {
        fun byCode(code: String) = entries.firstOrNull { it.code == code }
    }
}

/**
 * A workout that can be registered with Curbox as an unlock requirement.
 *
 * The [id] encodes the entire workout ("wk1.sq15.pu10"), and [label] is derived from it. Curbox
 * asks providers to treat an ID as having one stable meaning and refuses to re-register an ID
 * with a different label. Deriving both from the content means that can't go wrong, and
 * recreating a deleted workout restores exactly the requirement a Curbox group points to.
 */
sealed class WorkoutPlan {
    abstract val id: String
    abstract val label: String

    /** The exercises to do, in order. A surprise picks new ones every time it's called. */
    abstract fun resolve(random: Random): List<PlanStep>

    /** Rough minutes for the whole thing, including setup between exercises. */
    abstract fun estimateSeconds(): Int

    data class Fixed(val steps: List<PlanStep>) : WorkoutPlan() {
        override val id = PREFIX + "." + steps.joinToString(".") { it.exercise.code + it.target }
        override val label: String = run {
            val list = steps.joinToString(" + ") { it.label }
            // Curbox caps labels at 100 characters; four long exercises fit without the prefix.
            if (LABEL_PREFIX.length + list.length <= MAX_LABEL) LABEL_PREFIX + list else list
        }

        override fun resolve(random: Random) = steps
        override fun estimateSeconds() = steps.sumOf { stepSeconds(it.exercise, it.target) }
    }

    /** [Level.count] random exercises from [pool], at their default targets. */
    data class Surprise(val level: Level, val pool: Set<ExerciseType>) : WorkoutPlan() {
        private val ordered = pool.sortedBy { it.ordinal }

        override val id = "$PREFIX.$SURPRISE.${level.code}." + ordered.joinToString(".") { it.code }
        override val label: String = run {
            val n = if (level.count == 1) "1 random exercise" else "${level.count} random exercises"
            val names = "Workout: $n from " + ordered.joinToString(", ") { it.title.lowercase() }
            when {
                names.length <= MAX_LABEL -> names
                ordered.size == ExerciseType.entries.size -> "Workout: $n from all exercises"
                else -> "Workout: $n from ${ordered.size} exercises"
            }
        }

        override fun resolve(random: Random): List<PlanStep> {
            val bag = ordered.shuffled(random)
            return List(level.count) { i -> bag[i % bag.size].let { PlanStep(it, it.defaultTarget) } }
        }

        override fun estimateSeconds(): Int {
            val avg = ordered.map { stepSeconds(it, it.defaultTarget) }.average()
            return (avg * level.count).toInt()
        }
    }

    companion object {
        const val PREFIX = "wk1"
        private const val SURPRISE = "rnd"
        const val MAX_STEPS = 4
        private const val MAX_LABEL = 100
        private const val LABEL_PREFIX = "Workout: "
        private val STEP = Regex("([a-z]{2})(\\d{1,3})")

        /** Seconds of setup and walking into position before each exercise. */
        private const val SETUP_SECONDS = 20

        fun stepSeconds(e: ExerciseType, target: Int) =
            SETUP_SECONDS + (e.secondsPerUnit * target).toInt()

        /**
         * Parses an ID created by this app. Returns null for anything that isn't the exact
         * canonical form, so one workout never has two IDs.
         */
        fun parse(id: String): WorkoutPlan? {
            val parts = id.split('.')
            if (parts.size < 2 || parts[0] != PREFIX) return null
            val plan = if (parts[1] == SURPRISE) {
                val level = parts.getOrNull(2)?.let(Level::byCode) ?: return null
                val pool = parts.drop(3).map { ExerciseType.byCode(it) ?: return null }
                if (pool.size < 2 || pool.toSet().size != pool.size) return null
                Surprise(level, pool.toSet())
            } else {
                val steps = parts.drop(1).map { token ->
                    val m = STEP.matchEntire(token) ?: return null
                    val e = ExerciseType.byCode(m.groupValues[1]) ?: return null
                    val target = m.groupValues[2].toInt()
                    if (target < e.minTarget || target > e.maxTarget) return null
                    PlanStep(e, target)
                }
                if (steps.isEmpty() || steps.size > MAX_STEPS) return null
                Fixed(steps)
            }
            return plan.takeIf { it.id == id }
        }
    }
}
