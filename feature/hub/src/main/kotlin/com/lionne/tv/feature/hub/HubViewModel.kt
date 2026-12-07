package com.lionne.tv.feature.hub

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lionne.tv.core.apps.AppsRepository
import com.lionne.tv.core.apps.DeviceProfile
import com.lionne.tv.core.apps.GameControllers
import com.lionne.tv.core.apps.HomeLauncherToggle
import com.lionne.tv.core.apps.InstalledApp
import com.lionne.tv.core.assistant.ClaireApp
import com.lionne.tv.core.assistant.ClaireEngine
import com.lionne.tv.core.assistant.ClaireIntent
import com.lionne.tv.core.assistant.ClaireSection
import com.lionne.tv.core.data.CatalogRepository
import com.lionne.tv.core.data.FavoritesStore
import com.lionne.tv.core.data.GuideRepository
import com.lionne.tv.core.data.PerformanceMode
import com.lionne.tv.core.data.SourceFailure
import com.lionne.tv.core.data.UiPreferences
import com.lionne.tv.core.data.VisualQuality
import com.lionne.tv.core.data.visualQuality
import com.lionne.tv.core.designsystem.ClaireMood
import com.lionne.tv.core.model.MediaEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** État de Claire dans l'interface. */
data class ClaireUiState(
    val open: Boolean = false,
    val listening: Boolean = false,
    val request: String? = null,
    val reply: String = GREETING,
    val results: List<HubItem> = emptyList(),
    val suggestions: List<String> = emptyList(),
    /** Couleur de Claire : conversation, succès (action), alerte (rien trouvé), erreur. */
    val mood: ClaireMood = ClaireMood.Speaking,
) {
    companion object {
        const val GREETING = "Bonjour, je suis Claire. Que souhaites-tu regarder ?"
    }
}

/**
 * État de l'interface V4. [position] n'est pas bornée : l'orbite tourne sans fin,
 * la carte sélectionnée est [selectedItem].
 */
data class HubUiState(
    val loading: Boolean = true,
    val section: HubSection = HubSection.LIVE,
    val groups: List<HubGroup> = emptyList(),
    val groupIndex: Int = 0,
    val position: Int = 0,
    val appImages: Map<String, Bitmap> = emptyMap(),
    /**
     * Toutes les applications lançables (`null` tant qu'elles ne sont pas chargées) et leur icône
     * carrée : utilisées par Clairine sur téléphone (tiroir d'applications, dock du lanceur).
     */
    val apps: List<HubApp>? = null,
    val appIcons: Map<String, Bitmap> = emptyMap(),
    val controllers: List<String> = emptyList(),
    val failureCount: Int = 0,
    /** Rendu selon le profil d'affichage et la mémoire de l'appareil. */
    val visual: VisualQuality = VisualQuality(animated = true, lite = false, enhanced = false),
    /** Aperçu d'un état de Claire choisi dans Paramètres → Affichage. */
    val clairePreview: ClaireMood? = null,
    /** Fire TV : touche Menu pour Claire, pas de dictée ni de mode lanceur. */
    val fireTv: Boolean = false,
    val voiceAvailable: Boolean = false,
    val claire: ClaireUiState = ClaireUiState(),
    val notice: String? = null,
    val noticeId: Int = 0,
) {
    val group: HubGroup? get() = groups.getOrNull(groupIndex)
    val selectedItem: HubItem?
        get() = group?.items?.takeIf { it.isNotEmpty() }?.let { it[circularIndex(position, it.size)] }
}

/** Actions qui sortent de l'interface : lecture, autre écran, autre application. */
sealed interface HubEvent {
    data class Play(val entry: MediaEntry) : HubEvent
    data class Launch(val packageName: String) : HubEvent
    /** Page web dans le navigateur intégré (cloud gaming). */
    data class OpenWeb(val url: String, val title: String) : HubEvent
    data object OpenPlaylists : HubEvent
    data object OpenSystemSettings : HubEvent
    data object OpenHomeChooser : HubEvent
}

/** Résultat d'une demande à Claire : action éventuelle, et retour sur l'orbite si Claire se ferme. */
data class ClaireOutcome(val event: HubEvent?, val closed: Boolean)

class HubViewModel(
    private val catalog: CatalogRepository,
    private val favorites: FavoritesStore,
    private val guide: GuideRepository?,
    private val apps: AppsRepository,
    private val preferences: UiPreferences,
    private val launcher: HomeLauncherToggle,
    private val device: DeviceProfile,
    private val versionName: String,
) : ViewModel() {

    private val claire = ClaireEngine()
    private val _state = MutableStateFlow(
        HubUiState(fireTv = device.isFireTv, voiceAvailable = device.voiceInputAvailable),
    )
    val state: StateFlow<HubUiState> = _state.asStateFlow()

    private var installed: List<InstalledApp>? = null
    private var controllers: List<String> = emptyList()
    private var memoryPressure = false
    private var guideFailures: List<SourceFailure> = emptyList()

    /** Catégorie et position mémorisées par espace, pour y revenir au même endroit. */
    private val memory = mutableMapOf<HubSection, Pair<String?, Int>>()

    /** Où était le focus avant de quitter l'accueil (lecture) : l'orbite ou le menu. */
    var focusOnOrbit: Boolean = true

    init {
        viewModelScope.launch { preferences.settings.collect { rebuild() } }
        // Toute actualisation du catalogue (Paramètres, ailleurs) met l'orbite à jour.
        viewModelScope.launch { catalog.snapshot.collect { rebuild() } }
        // Profil Intelligent : on surveille la mémoire toutes les 5 s et on coupe les animations si elle sature.
        viewModelScope.launch {
            while (true) {
                if (preferences.settings.value.performance == PerformanceMode.SMART) {
                    val pressure = device.memoryPressure()
                    if (pressure != memoryPressure) {
                        memoryPressure = pressure
                        rebuild()
                    }
                }
                delay(MEMORY_CHECK_MILLIS)
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            catalog.refresh()
            if (guide != null) {
                guideFailures = guide.refresh()
                rebuild()
            }
        }
    }

    /** Applications installées, manettes et mode lanceur : relus à chaque retour sur l'écran. */
    fun refreshDevice() {
        viewModelScope.launch {
            installed = apps.load()
            controllers = GameControllers.connected()
            rebuild()
        }
    }

    fun selectSection(section: HubSection) {
        val current = _state.value
        if (section == current.section) return
        memory[current.section] = current.group?.key to current.position
        val (key, position) = memory[section] ?: (null to 0)
        _state.value = current.copy(
            section = section,
            groups = emptyList(),
            groupIndex = 0,
            position = position,
            clairePreview = null,
        )
        rebuild(preferredGroup = key)
    }

    fun move(delta: Int) {
        _state.update { state ->
            if (state.group?.items.isNullOrEmpty()) state else state.copy(position = state.position + delta)
        }
    }

    fun changeGroup(delta: Int) {
        _state.update { state ->
            val index = (state.groupIndex + delta).coerceIn(0, (state.groups.size - 1).coerceAtLeast(0))
            if (index == state.groupIndex) state else state.copy(groupIndex = index, position = 0)
        }
    }

    fun toggleFavorite(item: HubItem) {
        val action = item.action as? HubAction.Play ?: return
        toggleFavorite(action.entryId, item.title)
    }

    /** Ajoute ou retire un contenu des favoris, depuis n'importe quel écran (accueil du téléphone…). */
    fun toggleFavorite(entryId: String, title: String) {
        val nowFavorite = favorites.toggle(entryId)
        rebuild()
        notice(if (nowFavorite) "$title ajouté aux favoris." else "$title retiré des favoris.")
    }

    /** Valide une carte. Renvoie l'action à exécuter par l'écran, ou `null` si tout s'est fait ici. */
    fun activate(item: HubItem): HubEvent? = when (val action = item.action) {
        is HubAction.Play -> catalog.snapshot.value?.find(action.entryId)?.let { HubEvent.Play(it) }
        is HubAction.Launch -> HubEvent.Launch(action.packageName)
        is HubAction.OpenService -> openService(action)
        HubAction.OpenPlaylists -> HubEvent.OpenPlaylists
        HubAction.OpenSystemSettings -> HubEvent.OpenSystemSettings
        is HubAction.SetPerformance -> {
            preferences.update { it.copy(performance = action.mode) }
            notice("Profil d'affichage : ${action.mode.label}.")
            null
        }
        HubAction.ToggleCustomMotion -> {
            preferences.update { it.copy(customMotion = !it.customMotion) }
            notice(if (preferences.settings.value.customMotion) "Animations activées." else "Animations désactivées.")
            null
        }
        HubAction.PreviewClaire -> {
            val next = (_state.value.clairePreview?.next()) ?: ClaireMood.Idle
            _state.update { it.copy(clairePreview = next) }
            rebuild()
            null
        }
        HubAction.ToggleLauncher -> toggleLauncher()
        HubAction.UseClassicHome -> {
            preferences.update { it.copy(classicHome = true) }
            null
        }
        HubAction.OpenClaire -> {
            openClaire()
            null
        }
        HubAction.None -> null
    }

    /** Service en ligne : application installée, sinon navigateur intégré, sinon message. */
    private fun openService(action: HubAction.OpenService): HubEvent? {
        action.packages.firstOrNull { apps.isInstalled(it) }?.let { return HubEvent.Launch(it) }
        if (action.url != null) return HubEvent.OpenWeb(action.url, action.title)
        notice("Installe l'application ${action.title} sur la TV pour l'utiliser.")
        return null
    }

    private fun toggleLauncher(): HubEvent? {
        val enable = !launcher.isEnabled
        launcher.setEnabled(enable)
        rebuild()
        return if (enable) {
            notice("Mode lanceur activé : appuie sur Accueil et choisis Clairine TV.")
            HubEvent.OpenHomeChooser
        } else {
            notice("Mode lanceur désactivé.")
            null
        }
    }

    /** Exécute une action qui a besoin d'Android (ouvrir une application, un lien, les paramètres). */
    fun runExternal(context: Context, event: HubEvent) {
        val done = when (event) {
            is HubEvent.Launch -> apps.launch(context, event.packageName)
            HubEvent.OpenSystemSettings -> apps.openSystemSettings(context)
            HubEvent.OpenHomeChooser -> {
                launcher.openHomeChooser(context)
                true
            }
            is HubEvent.Play, is HubEvent.OpenWeb, HubEvent.OpenPlaylists -> true
        }
        if (!done) notice("Impossible d'ouvrir : aucune application compatible sur cette TV.")
    }

    // --- Claire ---

    fun openClaire() {
        _state.update {
            it.copy(claire = it.claire.copy(open = true, mood = ClaireMood.Speaking, suggestions = claireSuggestions()))
        }
    }

    fun closeClaire() {
        _state.update { it.copy(claire = it.claire.copy(open = false, listening = false)) }
    }

    fun setListening(listening: Boolean) {
        _state.update { it.copy(claire = it.claire.copy(listening = listening)) }
    }

    /** Claire répond sans action (micro indisponible, par exemple). */
    fun claireSays(message: String) {
        _state.update {
            it.copy(claire = it.claire.copy(listening = false, reply = message, results = emptyList(), mood = ClaireMood.Error))
        }
    }

    fun askClaire(request: String): ClaireOutcome {
        val snapshot = catalog.snapshot.value
        val claireApps = installed.orEmpty().map { ClaireApp(it.packageName, it.label, it.isGame) }
        val reply = claire.interpret(request, snapshot?.entries.orEmpty(), claireApps)
        var event: HubEvent? = null
        var close = true
        var results = emptyList<HubItem>()
        var mood = ClaireMood.Success
        when (val intent = reply.intent) {
            is ClaireIntent.Play -> event = snapshot?.find(intent.entryId)?.let { HubEvent.Play(it) }
            is ClaireIntent.OpenApp -> event = HubEvent.Launch(intent.packageName)
            is ClaireIntent.ShowSection -> {
                selectSection(intent.section.toHubSection())
                focusOnOrbit = true
            }
            ClaireIntent.OpenPlaylists -> event = HubEvent.OpenPlaylists
            is ClaireIntent.Results -> {
                val ids = favorites.ids()
                results = intent.entryIds.mapNotNull { id -> snapshot?.find(id) }
                    .map { mediaItem(it, it.id in ids, nowPlaying = null) }
                close = false
                if (results.isEmpty()) mood = ClaireMood.Alert
            }
            ClaireIntent.None -> {
                close = false
                mood = if (reply.message.startsWith("Je n'ai rien trouvé")) ClaireMood.Alert else ClaireMood.Speaking
            }
        }
        _state.update {
            it.copy(
                claire = it.claire.copy(
                    open = !close,
                    listening = false,
                    request = request,
                    reply = reply.message,
                    results = results,
                    mood = mood,
                ),
            )
        }
        if (close) notice(reply.message)
        return ClaireOutcome(event, closed = close)
    }

    private fun claireSuggestions(): List<String> {
        val snapshot = catalog.snapshot.value
        return buildList {
            snapshot?.vod?.firstOrNull()?.let { add("Mets ${it.title}") }
            snapshot?.live?.firstOrNull()?.let { add("Lance ${it.title}") }
            add("Ouvre les jeux")
            snapshot?.entries?.firstOrNull()?.let { add("Cherche ${it.category}") }
            add("Aide")
        }.distinct().take(4)
    }

    // --- Messages ---

    fun notice(message: String) {
        _state.update { it.copy(notice = message, noticeId = it.noticeId + 1) }
    }

    fun clearNotice(id: Int) {
        _state.update { if (it.noticeId == id) it.copy(notice = null) else it }
    }

    // --- Construction des catégories ---

    private fun rebuild(preferredGroup: String? = null) {
        val snapshot = catalog.snapshot.value
        val settings = preferences.settings.value
        val favoriteIds = favorites.ids()
        val hubApps = installed?.map { HubApp(it.packageName, it.label, it.isGame, it.isTvApp) }
        val failures = snapshot?.failures.orEmpty() + guideFailures
        _state.update { current ->
            val groups = when (current.section) {
                HubSection.LIVE -> liveGroups(snapshot, favoriteIds) { entry -> guide?.nowNext(entry.epgId)?.now?.title }
                HubSection.VOD -> vodGroups(snapshot, favoriteIds)
                HubSection.GAMING -> gamingGroups(hubApps.orEmpty(), controllers)
                HubSection.APPS -> appGroups(hubApps)
                HubSection.SETTINGS -> settingsGroups(
                    settings,
                    launcher.isEnabled,
                    failures,
                    versionName,
                    launcherAvailable = device.launcherModeAvailable,
                    device = DeviceSummary(
                        model = device.modelName,
                        memoryMb = device.totalMemoryMb,
                        lowMemory = device.isLowMemory,
                        memoryPressure = memoryPressure,
                        fireTv = device.isFireTv,
                    ),
                    clairePreview = current.clairePreview,
                )
            }
            // On reste dans la même catégorie (repérée par sa clé) si elle existe toujours.
            val wanted = preferredGroup ?: current.group?.key
            val index = groups.indexOfFirst { it.key == wanted }.takeIf { it >= 0 }
                ?: current.groupIndex.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
            current.copy(
                loading = snapshot == null,
                groups = groups,
                groupIndex = index,
                appImages = installed.orEmpty()
                    .mapNotNull { app -> (app.banner ?: app.icon)?.let { app.packageName to it } }
                    .toMap(),
                apps = hubApps,
                appIcons = installed.orEmpty()
                    .mapNotNull { app -> (app.icon ?: app.banner)?.let { app.packageName to it } }
                    .toMap(),
                controllers = controllers,
                failureCount = failures.size,
                visual = settings.visualQuality(lowMemory = device.isLowMemory, memoryPressure = memoryPressure),
            )
        }
    }
}

private const val MEMORY_CHECK_MILLIS = 5_000L

private fun ClaireSection.toHubSection(): HubSection = when (this) {
    ClaireSection.LIVE -> HubSection.LIVE
    ClaireSection.VOD -> HubSection.VOD
    ClaireSection.GAMING -> HubSection.GAMING
    ClaireSection.APPS -> HubSection.APPS
    ClaireSection.SETTINGS -> HubSection.SETTINGS
}
