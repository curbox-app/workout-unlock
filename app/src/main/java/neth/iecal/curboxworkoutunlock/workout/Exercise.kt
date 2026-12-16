package neth.iecal.curboxworkoutunlock.workout

import neth.iecal.curboxworkoutunlock.pose.BurpeeAnalyzer
import neth.iecal.curboxworkoutunlock.pose.ExerciseAnalyzer
import neth.iecal.curboxworkoutunlock.pose.HighKneesAnalyzer
import neth.iecal.curboxworkoutunlock.pose.JumpingJackAnalyzer
import neth.iecal.curboxworkoutunlock.pose.LungeAnalyzer
import neth.iecal.curboxworkoutunlock.pose.MountainClimberAnalyzer
import neth.iecal.curboxworkoutunlock.pose.OverheadPressAnalyzer
import neth.iecal.curboxworkoutunlock.pose.PlankAnalyzer
import neth.iecal.curboxworkoutunlock.pose.PushUpAnalyzer
import neth.iecal.curboxworkoutunlock.pose.RepSpec
import neth.iecal.curboxworkoutunlock.pose.SitUpAnalyzer
import neth.iecal.curboxworkoutunlock.pose.SquatAnalyzer

/** Body region; the UI colours exercises like bumper plates by region. */
enum class Region(val title: String) { LEGS("Legs"), UPPER("Upper body"), CORE("Core"), CARDIO("Cardio") }

enum class Counting {
    /** Count reps. */
    REPS,
    /** Count each side separately (each knee is one rep). */
    ALTERNATING,
    /** Hold a position; the target is seconds. */
    HOLD,
}

/**
 * Every exercise the app can verify. [code] is part of workout IDs registered with Curbox:
 * never change or reuse one.
 */
enum class ExerciseType(
    val code: String,
    val title: String,
    private val one: String,
    private val many: String,
    val region: Region,
    val counting: Counting,
    val defaultTarget: Int,
    val step: Int,
    val maxTarget: Int,
    /** Rough seconds per rep (or per held second), for time estimates. */
    val secondsPerUnit: Float,
    val setup: String,
    val startCue: String,
    /** Fits a small room without jumping or floor work. */
    val quiet: Boolean,
    val spec: RepSpec?,
) {
    SQUAT(
        "sq", "Squats", "squat", "squats", Region.LEGS, Counting.REPS, 15, 5, 100, 2.5f,
        setup = "Prop your phone about waist high, 2 to 3 m away, so your whole body is in view, feet included. Facing the camera or side-on both work.",
        startCue = "Stand tall to start.",
        quiet = true,
        spec = RepSpec(high = 0.55f, low = 0.2f, partial = 0.3f, minRepMs = 800, partialHint = "Go lower."),
    ),
    PUSH_UP(
        "pu", "Push-ups", "push-up", "push-ups", Region.UPPER, Counting.REPS, 10, 5, 100, 2.5f,
        setup = "Put your phone on the floor 2 m to your side, turned sideways. The camera needs a side view of you from head to feet.",
        startCue = "Start at the top of a push-up.",
        quiet = true,
        spec = RepSpec(high = 0.75f, low = 0.25f, partial = 0.35f, minRepMs = 700, partialHint = "Go lower."),
    ),
    JUMPING_JACK(
        "jj", "Jumping jacks", "jumping jack", "jumping jacks", Region.CARDIO, Counting.REPS, 30, 10, 200, 1.2f,
        setup = "Face the camera from 2 to 3 m away with your whole body in view, hands and feet included.",
        startCue = "Feet together, arms down to start.",
        quiet = false,
        spec = RepSpec(high = 0.75f, low = 0.3f, partial = 0.4f, minRepMs = 400, partialHint = "Go wider."),
    ),
    LUNGE(
        "lu", "Lunges", "lunge", "lunges", Region.LEGS, Counting.REPS, 12, 2, 100, 3f,
        setup = "Stand 2 to 3 m away, facing the camera or side-on, with your whole body in view. Alternate legs or not; every lunge counts.",
        startCue = "Stand tall to start.",
        quiet = true,
        spec = RepSpec(high = 0.5f, low = 0.2f, partial = 0.3f, minRepMs = 900, partialHint = "Go lower."),
    ),
    HIGH_KNEES(
        "hk", "High knees", "high knee", "high knees", Region.CARDIO, Counting.ALTERNATING, 30, 10, 200, 0.7f,
        setup = "Face the camera from 2 to 3 m away with your hips and knees in view. Each knee counts as one.",
        startCue = "Stand tall to start.",
        quiet = false,
        spec = RepSpec(high = 0.55f, low = 0.2f, partial = 0.35f, minRepMs = 150, partialHint = "Knees higher."),
    ),
    SIT_UP(
        "su", "Sit-ups", "sit-up", "sit-ups", Region.CORE, Counting.REPS, 15, 5, 100, 3f,
        setup = "Put your phone on the floor about 2 m to your side. Lie side-on to it with your knees bent, head to knees in view.",
        startCue = "Lie back with your knees bent to start.",
        quiet = true,
        spec = RepSpec(high = 0.8f, low = 0.2f, partial = 0.4f, minRepMs = 1000, partialHint = "Sit all the way up."),
    ),
    BURPEE(
        "bp", "Burpees", "burpee", "burpees", Region.CARDIO, Counting.REPS, 6, 2, 50, 5f,
        setup = "Stand side-on, 2 to 3 m from the camera, whole body in view. Drop to a plank, come back up, and finish with your hands overhead.",
        startCue = "Stand tall to start.",
        quiet = false,
        spec = RepSpec(high = 0.5f, low = 0.2f, partial = 0.3f, minRepMs = 1500, partialHint = "All the way to the floor.", topWindowMs = 2_000),
    ),
    OVERHEAD_PRESS(
        "op", "Overhead press", "overhead press", "overhead presses", Region.UPPER, Counting.REPS, 15, 5, 100, 2.2f,
        setup = "Face the camera. Only your upper body has to be in view, so this works sitting at a desk. Hold water bottles to make it harder.",
        startCue = "Hands at your shoulders to start.",
        quiet = true,
        spec = RepSpec(high = 0.8f, low = 0.25f, partial = 0.45f, minRepMs = 600, partialHint = "Press all the way up."),
    ),
    MOUNTAIN_CLIMBER(
        "mc", "Mountain climbers", "mountain climber", "mountain climbers", Region.CARDIO, Counting.ALTERNATING, 30, 10, 200, 0.8f,
        setup = "Put your phone on the floor 2 m to your side, turned sideways. Start in a high plank, side-on, and drive your knees in one at a time. Each knee counts.",
        startCue = "Start in a high plank.",
        quiet = true,
        spec = RepSpec(high = 0.65f, low = 0.25f, partial = 0.4f, minRepMs = 150, partialHint = "Knee to chest."),
    ),
    PLANK(
        "pl", "Plank", "plank", "plank", Region.CORE, Counting.HOLD, 45, 15, 300, 1f,
        setup = "Put your phone on the floor 2 m to your side, turned sideways. Hold a straight line on your forearms or hands. The clock only runs while your form is right.",
        startCue = "Get into a plank. The clock starts when your form is right.",
        quiet = true,
        spec = null,
    );

    val isHold get() = counting == Counting.HOLD

    /** "15 squats", "1 burpee", "45-second plank". */
    fun describe(target: Int): String = when {
        isHold -> "$target-second $one"
        target == 1 -> "1 $one"
        else -> "$target $many"
    }

    /** Short unit for counters: "squats", "seconds". */
    fun unit(target: Int): String = if (isHold) "seconds" else if (target == 1) one else many

    val minTarget get() = step

    fun newAnalyzer(): ExerciseAnalyzer = when (this) {
        SQUAT -> SquatAnalyzer()
        PUSH_UP -> PushUpAnalyzer()
        JUMPING_JACK -> JumpingJackAnalyzer()
        LUNGE -> LungeAnalyzer()
        HIGH_KNEES -> HighKneesAnalyzer()
        SIT_UP -> SitUpAnalyzer()
        BURPEE -> BurpeeAnalyzer()
        OVERHEAD_PRESS -> OverheadPressAnalyzer()
        MOUNTAIN_CLIMBER -> MountainClimberAnalyzer()
        PLANK -> PlankAnalyzer()
    }

    companion object {
        fun byCode(code: String) = entries.firstOrNull { it.code == code }
    }
}
