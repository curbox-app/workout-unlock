package neth.iecal.curboxworkoutunlock.data

import android.content.Context
import androidx.core.content.edit
import neth.iecal.curboxworkoutunlock.workout.ExerciseType
import org.json.JSONArray
import org.json.JSONObject

/** A workout the user created and registered with Curbox. The label is stored as registered. */
data class SavedWorkout(val id: String, val label: String, val createdAt: Long)

data class HistoryEntry(
    val time: Long,
    /** True when it unlocked something in Curbox; false for practice. */
    val unlock: Boolean,
    val reps: Map<ExerciseType, Int>,
    val durationMs: Long,
)

/** Small key-value storage. Everything stays on the device. */
class Store(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("workout_unlock", Context.MODE_PRIVATE)

    /** The Curbox installation used for approval, registration and checking callers. */
    var curboxPackage: String?
        get() = prefs.getString(KEY_CURBOX, null)
        set(value) = prefs.edit { putString(KEY_CURBOX, value) }

    var voice: Boolean
        get() = prefs.getBoolean(KEY_VOICE, true)
        set(value) = prefs.edit { putBoolean(KEY_VOICE, value) }

    var frontCamera: Boolean
        get() = prefs.getBoolean(KEY_FRONT, true)
        set(value) = prefs.edit { putBoolean(KEY_FRONT, value) }

    fun workouts(): List<SavedWorkout> = readArray(KEY_WORKOUTS).map {
        SavedWorkout(it.getString("id"), it.getString("label"), it.optLong("created"))
    }

    fun workout(id: String) = workouts().firstOrNull { it.id == id }

    fun saveWorkout(w: SavedWorkout) {
        val list = workouts().filterNot { it.id == w.id } + w
        writeArray(KEY_WORKOUTS, list.map {
            JSONObject().put("id", it.id).put("label", it.label).put("created", it.createdAt)
        })
    }

    fun removeWorkout(id: String) {
        writeArray(KEY_WORKOUTS, workouts().filterNot { it.id == id }.map {
            JSONObject().put("id", it.id).put("label", it.label).put("created", it.createdAt)
        })
    }

    fun history(): List<HistoryEntry> = readArray(KEY_HISTORY).mapNotNull { o ->
        runCatching {
            val reps = o.getJSONObject("reps")
            HistoryEntry(
                time = o.getLong("time"),
                unlock = o.getBoolean("unlock"),
                reps = reps.keys().asSequence().mapNotNull { code ->
                    ExerciseType.byCode(code)?.let { it to reps.getInt(code) }
                }.toMap(),
                durationMs = o.optLong("duration"),
            )
        }.getOrNull()
    }

    fun addHistory(e: HistoryEntry) {
        val o = JSONObject()
            .put("time", e.time)
            .put("unlock", e.unlock)
            .put("duration", e.durationMs)
            .put("reps", JSONObject().apply { e.reps.forEach { (k, v) -> put(k.code, v) } })
        writeArray(KEY_HISTORY, (readArray(KEY_HISTORY) + o).takeLast(MAX_HISTORY))
    }

    private fun readArray(key: String): List<JSONObject> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            List(a.length()) { a.getJSONObject(it) }
        }.getOrDefault(emptyList())
    }

    private fun writeArray(key: String, items: List<JSONObject>) {
        prefs.edit { putString(key, JSONArray(items).toString()) }
    }

    private companion object {
        const val KEY_CURBOX = "curbox_package"
        const val KEY_VOICE = "voice"
        const val KEY_FRONT = "front_camera"
        const val KEY_WORKOUTS = "workouts"
        const val KEY_HISTORY = "history"
        const val MAX_HISTORY = 500
    }
}
