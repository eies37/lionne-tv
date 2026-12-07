package com.lionne.clairine.remote

import android.speech.tts.TextToSpeech
import java.text.Normalizer
import java.util.Locale

/**
 * Adapte l'expressivité de la synthèse Android sans prétendre transformer
 * une voix artificielle en enregistrement humain.
 */
internal object AdaptiveClaireSpeech {
    enum class Mode(val label: String) {
        AUTO("Adaptation automatique"),
        SOFT("Douce et rassurante"),
        DYNAMIC("Enjouée et dynamique"),
        CALM("Calme et posée")
    }

    data class Style(val rate: Float, val pitch: Float, val name: String)

    fun style(text: String, request: String, mode: Mode): Style {
        if (mode == Mode.SOFT) return Style(0.86f, 0.96f, "Douce")
        if (mode == Mode.DYNAMIC) return Style(1.08f, 1.06f, "Dynamique")
        if (mode == Mode.CALM) return Style(0.91f, 0.98f, "Posée")

        val normalized = Normalizer.normalize("$text $request", Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.FRENCH)
        val reassurance = listOf(
            "desole", "inquiet", "peur", "triste", "probleme", "erreur",
            "impossible", "desolee", "pardon", "malheureusement", "calme", "aide-moi"
        )
        val excitement = listOf(
            "bravo", "super", "genial", "felicitations", "excellent",
            "youpi", "reussi", "parfait", "bonne nouvelle", "c'est parti"
        )
        val explanation = listOf(
            "comment", "pourquoi", "explique", "etape", "attention",
            "voici", "parametres", "instructions", "premierement"
        )
        return when {
            reassurance.any(normalized::contains) -> Style(0.88f, 0.95f, "Rassurante")
            excitement.any(normalized::contains) -> Style(1.06f, 1.05f, "Enjouée")
            explanation.any(normalized::contains) -> Style(0.93f, 0.98f, "Explicative")
            text.endsWith("?") -> Style(0.98f, 1.01f, "Conversation")
            else -> Style(0.96f, 1.0f, "Naturelle")
        }
    }

    fun speak(tts: TextToSpeech, response: String, userRequest: String, mode: Mode) {
        val style = style(response, userRequest, mode)
        tts.setSpeechRate(style.rate)
        tts.setPitch(style.pitch)
        tts.speak(response.take(1400), TextToSpeech.QUEUE_FLUSH, null, "claire-adaptive")
    }
}
