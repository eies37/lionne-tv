package com.lionne.clairine.remote

import android.app.Activity
import android.media.MediaPlayer
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.concurrent.thread

/** Voix neuronale. La clé fournie par l'utilisateur reste chiffrée sur son téléphone. */
internal class NeuralClaireVoice(private val activity: Activity) {
    companion object {
        private const val ALIAS = "clairine_elevenlabs_aes_v1"
        private const val PREFS = "clairine_neural_voice"
        private const val MAX_BYTES = 5 * 1024 * 1024
    }
    private val prefs = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
    private var player: MediaPlayer? = null
    private var audioFile: File? = null

    fun configured() = prefs.contains("encrypted_key") && voiceId().isNotBlank()
    fun voiceId() = prefs.getString("voice_id", "").orEmpty()

    fun save(key: String, voice: String) {
        require(key.isNotBlank()) { "Clé API manquante" }
        require(voice.matches(Regex("[a-zA-Z0-9_-]{10,64}"))) { "Identifiant de voix invalide" }
        prefs.edit().putString("encrypted_key", encrypt(key.trim()))
            .putString("voice_id", voice.trim()).apply()
    }

    fun clear() {
        stop()
        prefs.edit().remove("encrypted_key").remove("voice_id").apply()
    }

    fun speak(text: String, feedback: (String) -> Unit) {
        if (!configured()) {
            feedback("Configure la clé API et l'identifiant de voix dans Claire Neurale.")
            return
        }
        val secret = try { decrypt(prefs.getString("encrypted_key", "").orEmpty()) }
            catch (_: Exception) {
                feedback("Clé illisible : reconfigure ElevenLabs.")
                return
            }
        val phrase = text.trim().take(1800)
        if (phrase.isEmpty()) return
        feedback("Claire prépare sa voix naturelle…")
        thread(name = "ClaireElevenLabs") {
            var connection: HttpURLConnection? = null
            var temporary: File? = null
            try {
                connection = (URL("https://api.elevenlabs.io/v1/text-to-speech/" +
                    voiceId() + "?output_format=mp3_44100_128").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 9000
                    readTimeout = 22000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "audio/mpeg")
                    setRequestProperty("xi-api-key", secret)
                }
                val bytes = JSONObject().put("text", phrase)
                    .put("model_id", "eleven_v4").toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    val reason = when (responseCode) {
                        401, 403 -> "Clé ElevenLabs invalide ou accès refusé"
                        402 -> "Crédits ElevenLabs insuffisants"
                        429 -> "Limite ElevenLabs atteinte"
                        else -> "Erreur vocale HTTP " + responseCode
                    }
                    throw IllegalStateException(reason)
                }
                if (connection.contentLengthLong > MAX_BYTES)
                    throw IllegalStateException("Audio trop volumineux")
                temporary = File.createTempFile("claire-neural-", ".mp3", activity.cacheDir)
                connection.inputStream.use { input ->
                    temporary!!.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > MAX_BYTES) throw IllegalStateException("Audio trop volumineux")
                            output.write(buffer, 0, count)
                        }
                    }
                }
                val file = temporary!!
                temporary = null
                activity.runOnUiThread {
                    try {
                        stop()
                        val mp = MediaPlayer().apply {
                            setDataSource(file.absolutePath)
                            setOnCompletionListener { stop() }
                            setOnErrorListener { _, _, _ ->
                                stop()
                                feedback("Lecture audio indisponible")
                                true
                            }
                            prepare()
                            start()
                        }
                        player = mp
                        audioFile = file
                        feedback("Claire parle avec sa voix neuronale.")
                    } catch (_: Exception) {
                        file.delete()
                        feedback("Impossible de lire la réponse audio")
                    }
                }
            } catch (e: Exception) {
                temporary?.delete()
                activity.runOnUiThread {
                    feedback(e.message ?: "Voix indisponible. Réponse écrite conservée.")
                }
            } finally { connection?.disconnect() }
        }
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        audioFile?.delete()
        audioFile = null
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(ALIAS, null)
        if (existing is SecretKey) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(data, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val data = Base64.decode(value, Base64.NO_WRAP)
        require(data.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
        return String(cipher.doFinal(data.copyOfRange(12, data.size)), Charsets.UTF_8)
    }
}
