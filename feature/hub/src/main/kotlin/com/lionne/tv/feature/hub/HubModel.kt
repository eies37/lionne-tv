package com.lionne.tv.feature.hub

import com.lionne.tv.core.data.CatalogSnapshot
import com.lionne.tv.core.data.PerformanceMode
import com.lionne.tv.core.data.SourceFailure
import com.lionne.tv.core.data.UiSettings
import com.lionne.tv.core.designsystem.ClaireMood
import com.lionne.tv.core.designsystem.ClairineIcon
import com.lionne.tv.core.model.ContentType
import com.lionne.tv.core.model.MediaEntry

/** Les espaces de Clairine, dans l'ordre du menu latéral. */
enum class HubSection(val title: String, val icon: ClairineIcon) {
    LIVE("TV en direct", ClairineIcon.Live),
    VOD("Vidéo à la demande", ClairineIcon.Vod),
    GAMING("Gaming Hub", ClairineIcon.Gaming),
    APPS("Applications", ClairineIcon.Apps),
    SETTINGS("Paramètres", ClairineIcon.Settings),
}

/** Ce qui se passe quand on valide une carte. */
sealed interface HubAction {
    data class Play(val entryId: String) : HubAction
    data class Launch(val packageName: String) : HubAction
    /**
     * Service en ligne : son application si l'une de [packages] est installée, sinon [url] dans le
     * navigateur intégré ([url] nul : application obligatoire, Steam Link par exemple).
     */
    data class OpenService(val title: String, val url: String?, val packages: List<String> = emptyList()) : HubAction
    data object OpenPlaylists : HubAction
    data class SetPerformance(val mode: PerformanceMode) : HubAction
    data object ToggleCustomMotion : HubAction
    data object PreviewClaire : HubAction
    data object ToggleLauncher : HubAction
    data object UseClassicHome : HubAction
    data object OpenSystemSettings : HubAction
    data object OpenClaire : HubAction
    data object None : HubAction
}

/**
 * Une carte de l'orbite et le contenu du panneau d'information associé.
 * [appPackage] : bannière d'application à afficher (chargée à part, voir [HubUiState.appImages]).
 */
data class HubItem(
    val key: String,
    val title: String,
    val kicker: String,
    val description: String? = null,
    val detail: String? = null,
    val badge: String? = null,
    val imageUrl: String? = null,
    val appPackage: String? = null,
    val icon: ClairineIcon? = null,
    val fitImage: Boolean = false,
    val isFavorite: Boolean = false,
    val actionLabel: String = "Ouvrir",
    val action: HubAction = HubAction.None,
)

/** Une catégorie de l'orbite (▲ ▼ pour en changer). */
data class HubGroup(
    val key: String,
    val title: String,
    val items: List<HubItem>,
    val emptyMessage: String = "Rien à afficher pour l'instant.",
)

/** Application telle que l'interface la présente (sans image : voir [HubUiState.appImages]). */
data class HubApp(val packageName: String, val label: String, val isGame: Boolean, val isTvApp: Boolean)

/** Indice dans une liste circulaire de taille [size] pour une position qui peut dépasser les bornes. */
fun circularIndex(position: Int, size: Int): Int = if (size == 0) 0 else Math.floorMod(position, size)

internal fun mediaItem(entry: MediaEntry, isFavorite: Boolean, nowPlaying: String?): HubItem {
    val live = entry.type == ContentType.LIVE
    return HubItem(
        key = "media:${entry.id}",
        title = entry.title,
        kicker = (if (live) "En direct · " else "À la demande · ") + entry.category,
        description = entry.description,
        detail = nowPlaying?.let { "Maintenant · $it" },
        badge = if (live) "DIRECT" else null,
        imageUrl = entry.posterUrl ?: entry.logoUrl,
        fitImage = entry.posterUrl == null && entry.logoUrl != null,
        isFavorite = isFavorite,
        actionLabel = "Regarder",
        action = HubAction.Play(entry.id),
    )
}

/** TV en direct : chaînes favorites, puis une catégorie par groupe. */
fun liveGroups(
    snapshot: CatalogSnapshot?,
    favoriteIds: Set<String>,
    nowPlaying: (MediaEntry) -> String? = { null },
): List<HubGroup> = mediaGroups(
    snapshot = snapshot,
    type = ContentType.LIVE,
    favoriteIds = favoriteIds,
    nowPlaying = nowPlaying,
    favoritesTitle = "Chaînes favorites",
    prefix = "En direct · ",
    empty = HubGroup(
        key = "live:empty",
        title = "En direct",
        items = emptyList(),
        emptyMessage = "Aucune chaîne. Ajoute une liste M3U dans Paramètres.",
    ),
)

/** Vidéo à la demande : films favoris, puis une catégorie par groupe. */
fun vodGroups(snapshot: CatalogSnapshot?, favoriteIds: Set<String>): List<HubGroup> = mediaGroups(
    snapshot = snapshot,
    type = ContentType.VOD,
    favoriteIds = favoriteIds,
    nowPlaying = { null },
    favoritesTitle = "Mes favoris",
    prefix = "À la demande · ",
    empty = HubGroup(
        key = "vod:empty",
        title = "À la demande",
        items = emptyList(),
        emptyMessage = "Aucune vidéo à la demande dans tes sources.",
    ),
)

private fun mediaGroups(
    snapshot: CatalogSnapshot?,
    type: ContentType,
    favoriteIds: Set<String>,
    nowPlaying: (MediaEntry) -> String?,
    favoritesTitle: String,
    prefix: String,
    empty: HubGroup,
): List<HubGroup> {
    if (snapshot == null) return listOf(empty.copy(emptyMessage = "Chargement…"))
    val key = type.name.lowercase()
    fun item(entry: MediaEntry) = mediaItem(entry, entry.id in favoriteIds, nowPlaying(entry))
    val groups = mutableListOf<HubGroup>()
    val favorites = snapshot.entries.filter { it.type == type && it.id in favoriteIds }
    if (favorites.isNotEmpty()) groups += HubGroup("$key:favorites", favoritesTitle, favorites.map(::item))
    snapshot.byCategory(type).forEach { (category, entries) ->
        groups += HubGroup("$key:$category", prefix + category, entries.map(::item))
    }
    return groups.ifEmpty { listOf(empty) }
}

/**
 * Services de jeu en streaming (liste et applications reprises du Gaming Hub de ChatGPT) :
 * ouverts dans leur application si elle est installée, sinon dans le navigateur intégré.
 */
internal val cloudGamingItems = listOf(
    cloudItem(
        key = "cloud:xbox",
        title = "Xbox Cloud Gaming",
        description = "Des centaines de jeux en streaming avec une manette. Compte Game Pass requis.",
        url = "https://www.xbox.com/play",
        packages = listOf("com.microsoft.xboxcloudgaming", "com.gamepass"),
    ),
    cloudItem(
        key = "cloud:geforcenow",
        title = "GeForce NOW",
        description = "Tes jeux PC en streaming, depuis l'application ou le navigateur.",
        url = "https://play.geforcenow.com/",
        packages = listOf("com.nvidia.geforcenow"),
    ),
    cloudItem(
        key = "cloud:luna",
        title = "Amazon Luna",
        description = "Le cloud gaming d'Amazon, pensé pour la Fire TV.",
        url = "https://luna.amazon.com/",
        packages = listOf("com.amazon.luna"),
    ),
    cloudItem(
        key = "cloud:steamlink",
        title = "Steam Link",
        description = "Joue aux jeux de ton PC sur la TV, en réseau local. Application Steam Link requise.",
        url = null,
        packages = listOf("com.valvesoftware.steamlink"),
    ),
)

private fun cloudItem(key: String, title: String, description: String, url: String?, packages: List<String>) = HubItem(
    key = key,
    title = title,
    kicker = if (url != null) "Cloud gaming" else "Streaming local",
    description = description,
    icon = ClairineIcon.Gaming,
    actionLabel = "Jouer",
    action = HubAction.OpenService(title, url, packages),
)

/** Gaming Hub : jeux installés (s'il y en a), puis le cloud gaming. */
fun gamingGroups(apps: List<HubApp>, controllers: List<String>): List<HubGroup> {
    val pad = if (controllers.isEmpty()) "Aucune manette détectée" else "Manette : ${controllers.first()}"
    val games = apps.filter { it.isGame }.map { app ->
        HubItem(
            key = "game:${app.packageName}",
            title = app.label,
            kicker = "Jeu installé",
            detail = pad,
            appPackage = app.packageName,
            icon = ClairineIcon.Gaming,
            actionLabel = "Jouer",
            action = HubAction.Launch(app.packageName),
        )
    }
    return buildList {
        if (games.isNotEmpty()) add(HubGroup("gaming:installed", "Mes jeux", games))
        add(HubGroup("gaming:cloud", "Cloud gaming", cloudGamingItems.map { it.copy(detail = pad) }))
    }
}

/** Applications : celles conçues pour la TV, puis les autres. */
fun appGroups(apps: List<HubApp>?): List<HubGroup> {
    if (apps == null) return listOf(HubGroup("apps:loading", "Applications", emptyList(), "Recherche des applications…"))
    fun item(app: HubApp) = HubItem(
        key = "app:${app.packageName}",
        title = app.label,
        kicker = if (app.isTvApp) "Application TV" else "Application",
        description = app.packageName,
        appPackage = app.packageName,
        icon = ClairineIcon.Apps,
        actionLabel = "Ouvrir",
        action = HubAction.Launch(app.packageName),
    )
    val tv = apps.filter { it.isTvApp }
    val others = apps.filterNot { it.isTvApp }
    return buildList {
        if (tv.isNotEmpty()) add(HubGroup("apps:tv", "Applications TV", tv.map(::item)))
        if (others.isNotEmpty()) add(HubGroup("apps:other", "Autres applications", others.map(::item)))
        add(HubGroup("apps:web", "Sites web", listOf(
            HubItem(
                key = "web:freeonlinek",
                title = "FreeOnlineK",
                kicker = "Site web",
                icon = ClairineIcon.Apps,
                actionLabel = "Ouvrir",
                action = HubAction.OpenService("FreeOnlineK", "https://freeonlinek.top/"),
            ),
        )))
    }.ifEmpty { listOf(HubGroup("apps:none", "Applications", emptyList(), "Aucune application à afficher.")) }
}

/** Ce que les Paramètres affichent de l'appareil. */
data class DeviceSummary(
    val model: String,
    val memoryMb: Long,
    val lowMemory: Boolean,
    val memoryPressure: Boolean,
    val fireTv: Boolean,
)

/** Paramètres de Clairine : réglages, affichage (profils de ChatGPT) et sources en échec. */
fun settingsGroups(
    settings: UiSettings,
    launcherEnabled: Boolean,
    failures: List<SourceFailure>,
    versionName: String,
    launcherAvailable: Boolean = true,
    device: DeviceSummary? = null,
    clairePreview: ClaireMood? = null,
): List<HubGroup> {
    val main = listOfNotNull(
        HubItem(
            key = "settings:playlists",
            title = "Listes M3U",
            kicker = "Sources",
            description = "Ajoute, active ou retire tes listes de chaînes.",
            icon = ClairineIcon.Live,
            action = HubAction.OpenPlaylists,
        ),
        // Fire TV : Amazon bloque les écrans d'accueil tiers, l'option n'est pas proposée.
        if (!launcherAvailable) null else HubItem(
            key = "settings:launcher",
            title = "Lanceur par défaut",
            kicker = "Écran d'accueil",
            description = "Propose Clairine TV comme écran d'accueil : la touche Accueil de la télécommande y ramène.",
            detail = if (launcherEnabled) "Activé" else "Désactivé",
            icon = ClairineIcon.Apps,
            actionLabel = if (launcherEnabled) "Désactiver" else "Activer",
            action = HubAction.ToggleLauncher,
        ),
        HubItem(
            key = "settings:claire",
            title = "Claire",
            kicker = "Assistante",
            description = "Écris-lui (ou parle-lui si la TV le permet) : « mets une chaîne », « ouvre une application », « cherche un film ».",
            icon = ClairineIcon.Claire,
            actionLabel = "Parler à Claire",
            action = HubAction.OpenClaire,
        ),
        HubItem(
            key = "settings:classic",
            title = "Interface classique",
            kicker = "Affichage",
            description = "Revenir à l'accueil en rangées de la version précédente. Retour à la V4 depuis son onglet Display.",
            icon = ClairineIcon.Vod,
            actionLabel = "Basculer",
            action = HubAction.UseClassicHome,
        ),
        HubItem(
            key = "settings:system",
            title = "Paramètres Android",
            kicker = "Système",
            description = "Réseau, son, image et comptes de la TV.",
            icon = ClairineIcon.Settings,
            action = HubAction.OpenSystemSettings,
        ),
        HubItem(
            key = "settings:about",
            title = "À propos",
            kicker = "Clairine TV",
            description = "Version $versionName. Lionne TV ne fournit aucune chaîne : n'ajoute que des listes dont tu as les droits.",
            icon = ClairineIcon.Claire,
            actionLabel = "—",
        ),
    )
    val display = buildList {
        PerformanceMode.entries.forEach { mode ->
            val active = settings.performance == mode
            add(
                HubItem(
                    key = "display:${mode.name.lowercase()}",
                    title = mode.label,
                    kicker = "Profil d'affichage",
                    description = mode.description,
                    detail = if (active) "Profil actif" else null,
                    badge = if (active) "ACTIF" else null,
                    icon = ClairineIcon.Star,
                    actionLabel = if (active) "Déjà actif" else "Choisir",
                    action = HubAction.SetPerformance(mode),
                ),
            )
        }
        if (settings.performance == PerformanceMode.CUSTOM) {
            add(
                HubItem(
                    key = "display:custom-motion",
                    title = "Animations",
                    kicker = "Profil Personnalisé",
                    description = "Fond étoilé, sphère et orbite animés.",
                    detail = if (settings.customMotion) "Activées" else "Désactivées",
                    icon = ClairineIcon.Star,
                    actionLabel = if (settings.customMotion) "Désactiver" else "Activer",
                    action = HubAction.ToggleCustomMotion,
                ),
            )
        }
        add(
            HubItem(
                key = "display:claire-preview",
                title = "États de Claire",
                kicker = "Aperçu",
                description = "Fais défiler les couleurs de Claire : repos, écoute, réflexion, conversation, succès, alerte, erreur, privé.",
                detail = clairePreview?.let { "Aperçu : ${it.label}" },
                icon = ClairineIcon.Claire,
                actionLabel = "État suivant",
                action = HubAction.PreviewClaire,
            ),
        )
        if (device != null) {
            val memory = if (device.memoryMb > 0) " · ${device.memoryMb} Mo de mémoire" else ""
            add(
                HubItem(
                    key = "display:device",
                    title = "Cet appareil",
                    kicker = if (device.fireTv) "Fire TV" else "Android TV",
                    description = "${device.model}$memory." +
                        (if (device.lowMemory) " Mémoire limitée : décor allégé." else "") +
                        (if (device.memoryPressure) " Mémoire saturée en ce moment." else ""),
                    detail = "Profil ${settings.performance.label}",
                    icon = ClairineIcon.Settings,
                    actionLabel = "—",
                ),
            )
        }
    }
    return buildList {
        add(HubGroup("settings:main", "Réglages", main))
        add(HubGroup("settings:display", "Affichage", display))
        if (failures.isNotEmpty()) {
            add(
                HubGroup(
                    "settings:failures",
                    "Sources indisponibles",
                    failures.map { failure ->
                        HubItem(
                            key = "failure:${failure.sourceId}",
                            title = failure.sourceName,
                            kicker = "Source indisponible",
                            description = failure.message,
                            icon = ClairineIcon.Live,
                            actionLabel = "Gérer les listes",
                            action = HubAction.OpenPlaylists,
                        )
                    },
                ),
            )
        }
    }
}

