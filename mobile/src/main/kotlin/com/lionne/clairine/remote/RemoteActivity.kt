package com.lionne.clairine.remote

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.animation.ValueAnimator
import android.graphics.Typeface
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URL
import java.util.Locale
import java.util.Collections
import kotlin.concurrent.thread

/** Application téléphone : association par PIN, télécommande et commandes Claire. */
class RemoteActivity : Activity() {
    private lateinit var connection: TextView
    private var discoveredAddress = ""
    private var discoveryBusy = false
    private lateinit var pin: EditText
    private lateinit var status: TextView
    private lateinit var request: EditText
    private lateinit var speak: CheckBox
    private lateinit var speechMode: Spinner
    private var selectedMode = AdaptiveClaireSpeech.Mode.AUTO
    private var pairedAddress = ""
    private var token = ""
    private var tts: TextToSpeech? = null
    private var voiceReady = false
    private var voiceSettingsOpened = false
    private var useOfflineVoice = true
    private lateinit var neuralVoice: NeuralClaireVoice

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        neuralVoice = NeuralClaireVoice(this)
        window.statusBarColor = Color.rgb(7, 16, 36)
        window.navigationBarColor = Color.rgb(7, 16, 36)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(22), px(22), px(22), px(22))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(5, 12, 31), Color.rgb(10, 26, 51), Color.rgb(15, 11, 34)))
        }
        val holder = FrameLayout(this)
        val scroll = ScrollView(this).apply { addView(root) }
        holder.addView(scroll)
        setContentView(holder)
        root.addView(text("✦  CLAIRINE", 34, true, Color.rgb(105, 227, 255)))
        root.addView(text("MOBILE  /  CONNECTÉ À CLAIRE", 13, true, Color.rgb(181, 169, 233)))
        root.addView(text("CONNEXION SANS FIL", 16, true, Color.rgb(105, 227, 255)))
        connection = text("Recherche de la télévision sur ton Wi-Fi…", 14)
        root.addView(connection)
        root.addView(button("↻  RECHERCHER CLAIRINE TV") { discover() })
        root.addView(text("Aucune adresse IP à saisir : la TV est détectée automatiquement.", 12))
        pin = field("Code à 6 chiffres affiché sur la TV", "").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
        }.also(root::addView)
        root.addView(button("ASSOCIER LA TÉLÉCOMMANDE") {
            val host = discoveredAddress.ifBlank { pairedAddress }
            val pass = pin.text.toString().trim()
            if (!validIp(host) || !pass.matches(Regex("[0-9]{6}"))) {
                show("Ouvre Clairine TV, lance la recherche, puis saisis son code à 6 chiffres.")
            } else {
                call(host, "/pair", JSONObject().put("pin", pass), false) { json ->
                    token = json.optString("token")
                    if (token.isNotBlank()) {
                        pairedAddress = host
                        getPreferences(MODE_PRIVATE).edit().putString("ip", host).putString("token", token).apply()
                        show("Associé à Clairine TV. Tu peux utiliser la télécommande.")
                    }
                }
            }
        })
        root.addView(text("TÉLÉCOMMANDE", 18, true, Color.rgb(105, 227, 255)))
        val up = row()
        up.addView(button("▲") { key("up") })
        root.addView(up)
        val middle = row()
        middle.addView(button("◀") { key("left") })
        middle.addView(button("OK") { key("ok") })
        middle.addView(button("▶") { key("right") })
        root.addView(middle)
        val down = row()
        down.addView(button("▼") { key("down") })
        root.addView(down)
        val bottom = row()
        bottom.addView(button("↩ RETOUR") { key("back") })
        bottom.addView(button("⌂ ACCUEIL") { key("home") })
        root.addView(bottom)

        root.addView(text("PARLER À CLAIRE", 18, true, Color.rgb(105, 227, 255)))
        request = field("Ex. : Mets Big Buck Bunny", "").also(root::addView)
        root.addView(button("🎙 MICROPHONE") { listen() })
        root.addView(button("ENVOYER À CLAIRE") { askClaire() })
        speak = CheckBox(this).apply {
            text = "Lire la réponse avec une voix française haute qualité"
            setTextColor(Color.WHITE)
            isChecked = false
        }
        root.addView(speak)
        root.addView(text("Intonation de Claire", 16, true, Color.rgb(105, 227, 255)))
        val options = AdaptiveClaireSpeech.Mode.entries
        speechMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@RemoteActivity,
                android.R.layout.simple_spinner_dropdown_item,
                options.map { it.label },
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    selectedMode = options[position]
                    getPreferences(MODE_PRIVATE).edit().putString("voice_mode", selectedMode.name).apply()
                }
            }
        }
        root.addView(speechMode)
        root.addView(text("VOIX GRATUITE · SANS CLÉ API", 17, true, Color.rgb(105, 227, 255)))
        root.addView(text("Choisis un moteur vocal neuronal local comme Marmalade TTS et sa voix française Kokoro. Aucun compte ni crédit requis.", 12))
        root.addView(button("INSTALLER UNE VOIX FRANÇAISE GRATUITE") {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                    "https://f-droid.org/packages/app.marmalade.tts/"
                )))
                voiceSettingsOpened = true
            } catch (_: Exception) {
                show("Ouvre F-Droid et recherche Marmalade TTS.")
            }
        })
        root.addView(button("CHOISIR LA VOIX DANS ANDROID") {
            voiceSettingsOpened = true
            try {
                startActivity(Intent("com.android.settings.TTS_SETTINGS"))
            } catch (_: Exception) {
                try { startActivity(Intent("android.settings.TTS_SETTINGS")) }
                catch (_: Exception) { show("Dans Paramètres Android, cherche Synthèse vocale.") }
            }
        })
        root.addView(button("RAFRAÎCHIR ET TESTER LA VOIX GRATUITE") {
            initOfflineVoice()
            show("Recherche d'une voix française locale de qualité…")
        })
        root.addView(text("VOIX NEURONALE · ELEVENLABS V4", 17, true, Color.rgb(105, 227, 255)))
        root.addView(text("Une voix française naturelle, produite en ligne. Nécessite ton compte ElevenLabs et peut consommer des crédits.", 12))
        root.addView(button("CONFIGURER LA VOIX NEURONALE") { configureNeural() })
        root.addView(button("TESTER CLAIRE NEURALE") {
            if (neuralVoice.configured()) neuralVoice.speak(
                "Bonjour ! Je suis Claire, ton assistante. Contente de te retrouver.",
                ::show
            ) else show("Configure d'abord ta clé et ta voix ElevenLabs.")
        })
        root.addView(button("ÉCOUTER UN EXEMPLE ANDROID") {
            if (!voiceReady) {
                show("Installe une voix française haute qualité dans les paramètres vocaux Android.")
            } else {
                val demo = "Bonjour ! Je suis Claire. Je m'adapte à ton humeur et à la conversation."
                tts?.let { AdaptiveClaireSpeech.speak(it, demo, "", selectedMode) }
            }
        })
        status = text("Associe d'abord le téléphone à la télévision.", 14)
        root.addView(status)

        val prefs = getPreferences(MODE_PRIVATE)
        val savedIp = prefs.getString("ip", "") ?: ""
        if (savedIp.isNotBlank()) connection.text = "Dernière télévision mémorisée"
        pairedAddress = savedIp
        token = prefs.getString("token", "") ?: ""
        val rememberedMode = prefs.getString("voice_mode", AdaptiveClaireSpeech.Mode.AUTO.name)
        val modeIndex = AdaptiveClaireSpeech.Mode.entries.indexOfFirst { it.name == rememberedMode }
        speechMode.setSelection(modeIndex.coerceAtLeast(0))

        initOfflineVoice()
        if (token.isNotBlank()) show("Association précédente restaurée. Recherche de la TV…")
        // Animation de lancement Clairine, sur le téléphone.
        val logo = TextView(this).apply {
            text = "✦\nCLAIRINE\nMOBILE"
            gravity = Gravity.CENTER
            textSize = 31f
            letterSpacing = 0.13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(105, 227, 255))
            setBackgroundColor(Color.rgb(5, 11, 29))
        }
        holder.addView(logo, FrameLayout.LayoutParams(-1, -1))
        logo.alpha = 0f
        logo.scaleX = 0.85f
        logo.scaleY = 0.85f
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(650).withEndAction {
            logo.postDelayed({
                logo.animate().alpha(0f).setDuration(420).withEndAction {
                    holder.removeView(logo)
                }.start()
            }, 550)
        }.start()
        discover()
    }

    /** Diffuse une requête locale et détecte la TV sans exposer son IP à l'écran. */
    private fun discover() {
        if (discoveryBusy) return
        discoveryBusy = true
        connection.text = "Recherche de Clairine TV…"
        thread(name = "ClairineDiscovery") {
            var host = ""
            try {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = 2400
                    val data = "CLAIRINE_DISCOVER_V1".toByteArray(Charsets.UTF_8)
                    val destinations = mutableSetOf("255.255.255.255")
                    Collections.list(NetworkInterface.getNetworkInterfaces()).forEach { network ->
                        if (network.isUp && !network.isLoopback) {
                            network.interfaceAddresses.mapNotNull { it.broadcast?.hostAddress }
                                .forEach { destinations.add(it) }
                        }
                    }
                    destinations.forEach { ip ->
                        runCatching {
                            socket.send(DatagramPacket(data, data.size, InetAddress.getByName(ip), 8878))
                        }
                    }
                    val result = ByteArray(128)
                    val response = DatagramPacket(result, result.size)
                    socket.receive(response)
                    if (String(response.data, 0, response.length, Charsets.UTF_8) == "CLAIRINE_TV_V1") {
                        host = response.address.hostAddress.orEmpty()
                    }
                }
            } catch (_: Exception) {
                // Une box peut bloquer le broadcast ; conserver l'association précédente.
            }
            runOnUiThread {
                discoveryBusy = false
                if (host.isNotBlank()) {
                    discoveredAddress = host
                    connection.text = "●  Clairine TV détectée"
                    show("TV détectée. Saisis le code affiché à l'écran pour l'associer.")
                } else if (pairedAddress.isNotBlank()) {
                    connection.text = "●  Dernière télévision enregistrée"
                    show("Détection automatique indisponible. Réessaie avec Clairine TV ouverte.")
                } else {
                    connection.text = "○  Télévision non détectée"
                    show("Vérifie que la Fire TV et le téléphone sont sur le même Wi-Fi.")
                }
            }
        }
    }

    private fun key(value: String) {
        call(pairedAddress, "/key", JSONObject().put("key", value), true) {}
    }
    private fun askClaire() {
        val phrase = request.text.toString().trim()
        if (phrase.isBlank()) return show("Écris ou dicte une demande pour Claire.")
        call(pairedAddress, "/claire", JSONObject().put("text", phrase), true) { json ->
            val reply = json.optString("reply", "Claire n'a pas répondu.")
            show("Claire : " + reply)
            if (speak.isChecked) {
                if (useOfflineVoice && voiceReady) {
                    tts?.let { AdaptiveClaireSpeech.speak(it, reply, phrase, selectedMode) }
                } else if (neuralVoice.configured()) {
                    neuralVoice.speak(reply, ::show)
                } else {
                    show("Claire : $reply\nInstalle une voix française haute qualité depuis l'option gratuite, ou configure ElevenLabs.")
                }
            }
        }
    }

    private fun configureNeural() {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(12), px(20), 0)
        }
        val secret = EditText(this).apply {
            hint = "Clé API ElevenLabs"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val voice = EditText(this).apply {
            hint = "Identifiant de voix française (Voice ID)"
            setSingleLine(true)
            setText(neuralVoice.voiceId())
        }
        fields.addView(secret)
        fields.addView(voice)
        AlertDialog.Builder(this)
            .setTitle("Voix naturelle de Claire")
            .setMessage("Tes textes sont envoyés à ElevenLabs pour créer l'audio. La clé est chiffrée sur ton téléphone, jamais intégrée à l'APK. Ne saisis pas une clé que tu souhaites partager.")
            .setView(fields)
            .setPositiveButton("Enregistrer") { _, _ ->
                try {
                    neuralVoice.save(secret.text.toString(), voice.text.toString())
                    speak.isChecked = true
                    show("Voix neuronale configurée. Teste Claire avec le bouton prévu.")
                } catch (e: Exception) {
                    show(e.message ?: "Configuration vocale impossible.")
                }
            }
            .setNeutralButton("Effacer la clé") { _, _ ->
                neuralVoice.clear()
                speak.isChecked = false
                show("Clé et choix vocal effacés de l'application.")
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    /** Relit le moteur de synthèse par défaut après installation ou changement de voix. */
    private fun initOfflineVoice() {
        voiceReady = false
        tts?.stop()
        tts?.shutdown()
        tts = null
        val engine = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                val current = tts
                val french = current?.voices?.filter {
                    it.locale.language == "fr" && it.quality >= Voice.QUALITY_HIGH
                }
                val best = french?.sortedWith(
                    compareByDescending<Voice> { it.quality }.thenBy { it.isNetworkConnectionRequired }
                )?.firstOrNull()
                voiceReady = best != null && current?.setVoice(best) == TextToSpeech.SUCCESS
            }
            runOnUiThread {
                if (voiceReady) {
                    speak.text = "Lire les réponses avec la voix française gratuite"
                    show("Voix française haute qualité détectée. Tu peux écouter Claire.")
                } else {
                    speak.text = "Lire les réponses (voix de qualité nécessaire)"
                    show("Aucune voix française haute qualité détectée. Installe Marmalade TTS, active Kokoro Français, puis rafraîchis.")
                }
            }
        }
        tts = engine
    }

    override fun onResume() {
        super.onResume()
        if (voiceSettingsOpened && ::speak.isInitialized) {
            voiceSettingsOpened = false
            initOfflineVoice()
        }
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Parle à Claire")
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 100)
        } catch (_: ActivityNotFoundException) {
            show("Reconnaissance vocale indisponible : utilise le clavier.")
        }
    }

    @Deprecated("Activity result API is kept for compatibility with API 24+.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val words = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!words.isNullOrBlank()) {
                request.setText(words)
                askClaire()
            }
        }
    }

    private fun call(host: String, path: String, body: JSONObject, authorized: Boolean, done: (JSONObject) -> Unit) {
        if (!validIp(host)) return show("Saisis l'adresse IP de ta Fire TV.")
        if (authorized && token.isBlank()) return show("Associe d'abord le téléphone.")
        show("Connexion à Clairine…")
        thread(name = "ClairineRemoteHttp") {
            try {
                val url = URL("http://" + host + ":8877" + path)
                val connection = url.openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 4000
                    connection.readTimeout = 5000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    if (authorized) connection.setRequestProperty("X-Clairine-Token", token)
                    connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
                    val response = JSONObject(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                    runOnUiThread {
                        if (connection.responseCode in 200..299) done(response)
                        else show(response.optString("error", "Erreur de connexion"))
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                runOnUiThread { show("Télévision injoignable : vérifie que Clairine TV est ouverte et sur le même Wi-Fi.") }
            }
        }
    }

    private fun validIp(value: String): Boolean {
        val parts = value.split('.')
        return parts.size == 4 && parts.all { (it.toIntOrNull() ?: -1) in 0..255 }
    }
    private fun show(message: String) { status.text = message }
    private fun px(v: Int) = (resources.displayMetrics.density * v).toInt()
    private fun text(value: String, size: Int, bold: Boolean = false, color: Int = Color.WHITE) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
            setPadding(0, px(10), 0, px(10))
        }
    private fun field(hint: String, value: String) = EditText(this).apply {
        setSingleLine(true)
        setText(value)
        this.hint = hint
        setTextColor(Color.WHITE)
        setHintTextColor(Color.LTGRAY)
    }
    private fun row() = LinearLayout(this).apply {
        gravity = Gravity.CENTER
        orientation = LinearLayout.HORIZONTAL
    }
    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setTypeface(null, Typeface.BOLD)
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(19, 84, 119), Color.rgb(38, 41, 101))
        ).apply {
            cornerRadius = px(16).toFloat()
            setStroke(px(1), Color.rgb(93, 197, 233))
        }
        minHeight = px(55)
        setOnClickListener {
            animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(100).start()
            }.start()
            action()
        }
    }

    override fun onDestroy() {
        neuralVoice.stop()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
