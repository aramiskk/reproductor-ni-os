package cl.aramiskk.juegos

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Efectos de sonido cortos. */
class Sfx(context: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()

    val beep = pool.load(context, R.raw.beep, 1)
    val go = pool.load(context, R.raw.go, 1)
    val gallop = pool.load(context, R.raw.gallop, 1)
    val cheer = pool.load(context, R.raw.cheer, 1)
    val pop = pool.load(context, R.raw.pop, 1)
    val win = pool.load(context, R.raw.win, 1)
    val wrong = pool.load(context, R.raw.wrong, 1)
    val bugle = pool.load(context, R.raw.bugle, 1)

    fun play(id: Int, volume: Float = 1f, loop: Boolean = false, rate: Float = 1f): Int =
        pool.play(id, volume, volume, 1, if (loop) -1 else 0, rate)

    fun setVolume(stream: Int, v: Float) = pool.setVolume(stream, v, v)
    fun setRate(stream: Int, r: Float) = pool.setRate(stream, r)
    fun stop(stream: Int) = pool.stop(stream)
    fun release() = pool.release()
}

/** Narrador con la voz del sistema (en español si está disponible). */
class Voice(context: Context) {
    private var ready = false
    private val enabled = GameSettings.voiceOn(context)
    private var tts: TextToSpeech? = null

    init {
        if (enabled) {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val t = tts ?: return@TextToSpeech
                    val r = t.setLanguage(Locale("es", "CL"))
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                        t.setLanguage(Locale("es", "ES"))
                    }
                    t.setSpeechRate(1.05f)
                    ready = true
                }
            }
        }
    }

    fun say(text: String, flush: Boolean = true) {
        val t = tts ?: return
        if (!ready) return
        t.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, text.hashCode().toString())
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
