package com.lionne.clairine.phone

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Voix de Claire sur téléphone : synthèse vocale du système, en français.
 * Le moteur n'est démarré qu'à la première phrase (option désactivée par défaut).
 */
class ClaireVoice(context: Context) {
    private val appContext = context.applicationContext
    private var engine: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun speak(text: String) {
        if (text.isBlank()) return
        if (engine == null) {
            pending = text
            engine = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    engine?.setLanguage(Locale.FRANCE)
                    pending?.let(::say)
                }
                pending = null
            }
            return
        }
        if (ready) say(text) else pending = text
    }

    fun stop() {
        engine?.stop()
    }

    fun shutdown() {
        engine?.stop()
        engine?.shutdown()
        engine = null
        ready = false
        pending = null
    }

    private fun say(text: String) {
        engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
    }

    private companion object {
        const val UTTERANCE_ID = "claire"
    }
}
