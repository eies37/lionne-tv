package com.lionne.clairine.phone

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lionne.clairine.phone.launcher.Dock
import com.lionne.tv.core.designsystem.ClairineIcon
import com.lionne.tv.core.model.MediaEntry
import com.lionne.tv.feature.hub.HubAction
import com.lionne.tv.feature.hub.HubEvent
import com.lionne.tv.feature.hub.HubItem
import com.lionne.tv.feature.hub.HubSection
import com.lionne.tv.feature.hub.HubViewModel

/** Onglets de Clairine sur téléphone : l'accueil (lanceur) puis les espaces de la TV. */
enum class PhoneTab(val label: String, val icon: ClairineIcon?, val section: HubSection?) {
    HOME("Accueil", null, null),
    LIVE("TV", ClairineIcon.Live, HubSection.LIVE),
    VOD("Films", ClairineIcon.Vod, HubSection.VOD),
    GAMING("Jeux", ClairineIcon.Gaming, HubSection.GAMING),
    APPS("Applis", ClairineIcon.Apps, HubSection.APPS),
    SETTINGS("Réglages", ClairineIcon.Settings, HubSection.SETTINGS),
    ;

    companion object {
        fun of(section: HubSection): PhoneTab = entries.first { it.section == section }
    }
}

/** Ce que l'interface du téléphone peut demander. */
interface PhoneActions {
    fun selectTab(tab: PhoneTab)
    fun activate(item: HubItem)
    fun toggleFavorite(item: HubItem)
    fun play(entry: MediaEntry)
    fun toggleFavorite(entry: MediaEntry)
    fun launchApp(packageName: String)
    fun togglePin(packageName: String)
    fun openClaire()
    fun closeClaire()
    fun listen()
    fun ask(request: String)
    fun setVoice(enabled: Boolean)
    fun openRemote()
    fun enableLauncher()
    fun openPlaylists()
}

/**
 * Chef d'orchestre de l'application téléphone : navigation (onglet, lecture, listes M3U) et
 * exécution des actions de l'interface V4 ([HubViewModel], partagé avec la TV).
 */
class PhoneController(
    private val context: Context,
    private val container: PhoneContainer,
    private val viewModel: HubViewModel,
) : PhoneActions {

    var tab by mutableStateOf(PhoneTab.HOME)
        private set

    /** Contenu en cours de lecture (identifiant du catalogue), ou `null`. */
    var playingId by mutableStateOf<String?>(null)

    var playlistsOpen by mutableStateOf(false)

    /** Lance la dictée (branchée par l'écran). Renvoie `false` si aucune dictée n'est installée. */
    var startDictation: () -> Boolean = { false }

    private val voice = ClaireVoice(context)

    override fun selectTab(tab: PhoneTab) {
        this.tab = tab
        tab.section?.let(viewModel::selectSection)
        Log.i(TAG, "onglet : ${tab.label}")
    }

    /** Touche Accueil (mode lanceur) : retour à l'accueil, quoi qu'on fasse. */
    fun goHome() {
        playingId = null
        playlistsOpen = false
        viewModel.closeClaire()
        selectTab(PhoneTab.HOME)
    }

    override fun activate(item: HubItem) = handle(viewModel.activate(item))

    override fun toggleFavorite(item: HubItem) = viewModel.toggleFavorite(item)

    override fun play(entry: MediaEntry) = handle(HubEvent.Play(entry))

    override fun toggleFavorite(entry: MediaEntry) = viewModel.toggleFavorite(entry.id, entry.title)

    override fun launchApp(packageName: String) = viewModel.runExternal(context, HubEvent.Launch(packageName))

    override fun togglePin(packageName: String) {
        val apps = viewModel.state.value.apps.orEmpty()
        val current = Dock.resolve(container.phoneSettings.dock.value, apps.map { it.packageName })
        val pinned = container.phoneSettings.togglePin(packageName, current)
        val label = apps.firstOrNull { it.packageName == packageName }?.label ?: packageName
        viewModel.notice(if (pinned) "$label épinglé à l'accueil." else "$label retiré de l'accueil.")
    }

    override fun openClaire() = viewModel.openClaire()

    override fun closeClaire() = viewModel.closeClaire()

    override fun listen() {
        viewModel.openClaire()
        viewModel.setListening(true)
        if (!startDictation()) {
            viewModel.claireSays("La dictée vocale n'est pas disponible sur ce téléphone : écris ta demande.")
        }
    }

    /** Texte reconnu par la dictée (`null` : annulée). */
    fun onDictation(text: String?) {
        viewModel.setListening(false)
        if (!text.isNullOrBlank()) ask(text)
    }

    override fun ask(request: String) {
        val text = request.trim()
        if (text.isEmpty()) return
        val outcome = viewModel.askClaire(text)
        val state = viewModel.state.value
        if (container.phoneSettings.claireVoice.value) voice.speak(state.claire.reply)
        // Claire s'est fermée sans action : elle a ouvert un espace (« montre-moi les films »).
        if (outcome.closed && outcome.event == null) tab = PhoneTab.of(state.section)
        handle(outcome.event)
    }

    override fun setVoice(enabled: Boolean) {
        container.phoneSettings.setClaireVoice(enabled)
        if (enabled) voice.speak("D'accord, je te réponds à voix haute.") else voice.stop()
    }

    override fun openRemote() {
        if (!container.apps.launch(context, REMOTE_PACKAGE)) {
            viewModel.notice("Installe Clairine Télécommande (publiée avec la TV) pour piloter ta TV depuis ce téléphone.")
        }
    }

    override fun enableLauncher() = activate(
        HubItem(key = "phone:launcher", title = "Lanceur", kicker = "Écran d'accueil", action = HubAction.ToggleLauncher),
    )

    override fun openPlaylists() {
        viewModel.closeClaire()
        playlistsOpen = true
    }

    /** Exécute une action qui sort de l'écran courant. */
    fun handle(event: HubEvent?) {
        when (event) {
            null -> Unit
            is HubEvent.Play -> {
                viewModel.closeClaire()
                playingId = event.entry.id
            }
            is HubEvent.OpenWeb -> openWeb(event.url)
            HubEvent.OpenPlaylists -> openPlaylists()
            else -> viewModel.runExternal(context, event)
        }
    }

    /** Sur téléphone, le cloud gaming s'ouvre dans le navigateur (Chrome gère manettes et plein écran). */
    private fun openWeb(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            viewModel.notice("Aucun navigateur installé pour ouvrir ce service.")
        }
    }

    fun release() = voice.shutdown()

    companion object {
        const val TAG = "Clairine"
        const val REMOTE_PACKAGE = "com.lionne.clairine.remote"
    }
}
