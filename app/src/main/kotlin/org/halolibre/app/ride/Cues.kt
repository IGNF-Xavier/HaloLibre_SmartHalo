package org.halolibre.app.ride

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.halolibre.core.Buzz
import org.halolibre.core.Lang
import java.util.Locale

/** Ce par quoi le téléphone se fait entendre et sentir ; remplacé dans les tests. */
interface CueOutput {
    /** Vrai quand la synthèse vocale s'est révélée inutilisable. */
    val voiceMissing: StateFlow<Boolean>
    /** Prépare la voix à l'avance : la première annonce ne doit pas se perdre. */
    fun prepare()
    fun speak(text: String)
    fun vibrate(buzz: Buzz)
    fun silence()
}

/** Synthèse vocale et vibreur d'Android. La musique est baissée le temps d'une annonce. */
class PhoneCues(private val context: Context) : CueOutput {
    private val missing = MutableStateFlow(false)
    override val voiceMissing: StateFlow<Boolean> = missing

    private var engine: TextToSpeech? = null
    private var ready = false
    private var language: String? = null
    private val waiting = ArrayDeque<String>()
    private var utterance = 0

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes).build()

    override fun prepare() {
        if (engine != null) return
        ready = false
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) {
                missing.value = true
                // Le prochain guidage réessaiera : le moteur peut avoir été installé entre-temps.
                engine?.shutdown()
                engine = null
                waiting.clear()
                return@TextToSpeech
            }
            engine?.setAudioAttributes(attributes)
            engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) = release(id)
                @Deprecated("Ancienne forme, encore exigée")
                override fun onError(id: String?) = release(id)
                private fun release(id: String?) {
                    if (id == utterance.toString()) audio.abandonAudioFocusRequest(focus)
                }
            })
            ready = true
            language = null
            while (waiting.isNotEmpty()) say(waiting.removeFirst())
        }
    }

    override fun speak(text: String) {
        prepare()
        if (ready) say(text) else { waiting.addLast(text); while (waiting.size > 3) waiting.removeFirst() }
    }

    private fun say(text: String) {
        val tts = engine ?: return
        if (language != Lang.code) {
            val result = tts.setLanguage(if (Lang.english) Locale.UK else Locale.FRANCE)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                missing.value = true
                return
            }
            language = Lang.code
        }
        missing.value = false
        audio.requestAudioFocus(focus)
        tts.speak(text, TextToSpeech.QUEUE_ADD, null, (++utterance).toString())
    }

    @Suppress("DEPRECATION")
    override fun vibrate(buzz: Buzz) {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
        else context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(buzz.timings, -1)
        // Usage « notification » : admis même quand l'écran est éteint.
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION))
        } else {
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
        }
    }

    override fun silence() {
        waiting.clear()
        engine?.stop()
        audio.abandonAudioFocusRequest(focus)
    }
}
