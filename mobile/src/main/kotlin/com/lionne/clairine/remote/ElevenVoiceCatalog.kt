package com.lionne.clairine.remote

import android.app.Activity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Liste de voix disponibles dans le compte ElevenLabs, jamais de Voice ID à recopier. */
internal class ElevenVoiceCatalog(private val activity: Activity) {
    data class Choice(
        val id: String,
        val name: String,
        val description: String,
        val preview: String?
    ) {
        val label: String get() = if (description.isBlank()) name else "$name · $description"
    }

    /** Réseau en arrière-plan. Uniquement les voix féminines avec indications de français. */
    fun load(apiKey: String, onResult: (List<Choice>, String?) -> Unit) {
        if (apiKey.isBlank()) {
            onResult(emptyList(), "Configure d'abord ta clé API ElevenLabs.")
            return
        }
        thread(name = "ClaireVoiceCatalog") {
            val voices = mutableListOf<Choice>()
            var next: String? = null
            var error: String? = null
            try {
                repeat(5) {
                    val endpoint = "https://api.elevenlabs.io/v2/voices?page_size=100" +
                        (next?.let { "&next_page_token=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")
                    val c = URL(endpoint).openConnection() as HttpURLConnection
                    try {
                        c.connectTimeout = 8000
                        c.readTimeout = 12000
                        c.setRequestProperty("xi-api-key", apiKey)
                        c.setRequestProperty("Accept", "application/json")
                        val status = c.responseCode
                        if (status !in 200..299) {
                            throw IllegalStateException(
                                if (status == 401 || status == 403)
                                    "Clé API invalide ou accès aux voix refusé."
                                else "Impossible de charger les voix ($status)."
                            )
                        }
                        val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                        val arr = json.optJSONArray("voices")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val voice = arr.optJSONObject(i) ?: continue
                                val labels = voice.optJSONObject("labels") ?: JSONObject()
                                val gender = labels.optString("gender").lowercase()
                                val accent = labels.optString("accent").lowercase()
                                val language = labels.optString("language").lowercase()
                                val name = voice.optString("name")
                                val description = voice.optString("description")
                                val information = "$name $description $accent $language".lowercase()
                                // Ne pas inventer le français. Une voix féminine multilingue est
                                // également proposée, mais seulement lorsque ce fait est indiqué.
                                val feminine = gender in setOf("female", "woman", "feminine") ||
                                    (gender.isBlank() && Regex("female|woman|femme|féminine|feminine").containsMatchIn(information))
                                val french = information.contains("french") || information.contains("français") ||
                                    information.contains("francais") || language == "fr" ||
                                    information.contains("multilingual") || information.contains("multilingue")
                                val id = voice.optString("voice_id")
                                if (feminine && french && id.isNotBlank()) {
                                    val preview = voice.optString("preview_url").takeIf { it.startsWith("https://") }
                                    voices += Choice(id, name, description.take(45), preview)
                                }
                            }
                        }
                        next = json.optString("next_page_token").takeIf { it.isNotBlank() && it != "null" }
                        if (!json.optBoolean("has_more", false) || next == null) return@repeat
                    } finally { c.disconnect() }
                }
            } catch (e: Exception) {
                error = e.message ?: "Erreur de connexion ElevenLabs."
            }
            activity.runOnUiThread {
                onResult(voices.distinctBy { it.id }.sortedBy { it.name }, error)
            }
        }
    }
}
