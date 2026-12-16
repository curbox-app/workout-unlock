package neth.iecal.curboxworkoutunlock.ui.workout

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import neth.iecal.curboxworkoutunlock.workout.Cue
import java.util.Locale

/**
 * Speaks rep counts and corrections, because during push-ups nobody is looking at the screen.
 * Falls back to a beep per rep when voice is off or no speech engine is installed.
 */
class Coach(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()

    var voice = true

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val result = tts.setLanguage(Locale.getDefault())
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.US)
        }
        tts.setSpeechRate(1.1f)
        ready = true
    }

    fun play(cues: List<Cue>) {
        for (cue in cues) {
            when (cue) {
                // Counts interrupt whatever was being said so they never lag behind the reps.
                is Cue.Count -> if (canSpeak) speak(cue.n.toString(), flush = true) else beep()
                is Cue.Say -> if (canSpeak) speak(cue.text, flush = false)
            }
        }
    }

    private val canSpeak get() = voice && ready

    private fun speak(text: String, flush: Boolean) {
        tts.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, text)
    }

    private fun beep() {
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
    }

    fun stop() {
        if (ready) tts.stop()
    }

    fun release() {
        tts.shutdown()
        tone?.release()
    }
}
