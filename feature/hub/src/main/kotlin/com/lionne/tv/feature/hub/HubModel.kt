package com.lionne.tv.feature.hub

import com.lionne.tv.core.data.CatalogSnapshot
import com.lionne.tv.core.data.SourceFailure
import com.lionne.tv.core.data.UiSettings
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
    data class OpenService(val url: String, val packages: List<String> = emptyList()) : HubAction
    data object OpenPlaylists : HubAction
    data object ToggleReducedMotion : HubAction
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

/** Services de jeu en streaming, ouverts dans leur application si elle est installée. */
internal val cloudGamingItems = listOf(
    HubItem(
        key = "cloud:xbox",
        title = "Xbox Cloud Gaming",
        kicker = "Cloud gaming",
        description = "Des centaines de jeux en streaming avec une manette.",
        icon = ClairineIcon.Gaming,
        actionLabel = "Jouer",
        action = HubAction.OpenService("https://www.xbox.com/play"),
    ),
    HubItem(
        key = "cloud:geforcenow",
        title = "GeForce NOW",
        kicker = "Cloud gaming",
        description = "Tes jeux PC en streaming, depuis l'application ou le navigateur.",
        icon = ClairineIcon.Gaming,
        actionLabel = "Jouer",
        action = HubAction.OpenService("https://play.geforcenow.com/", listOf("com.nvidia.geforcenow")),
    ),
    HubItem(
        key = "cloud:luna",
        title = "Amazon Luna",
        kicker = "Cloud gaming",
        description = "Le cloud gaming d'Amazon.",
        icon = ClairineIcon.Gaming,
        actionLabel = "Jouer",
        action = HubAction.OpenService("https://luna.amazon.com/"),
    ),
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
    }.ifEmpty { listOf(HubGroup("apps:none", "Applications", emptyList(), "Aucune application à afficher.")) }
}

/** Paramètres de Clairine, et sources en échec s'il y en a. */
fun settingsGroups(
    settings: UiSettings,
    launcherEnabled: Boolean,
    failures: List<SourceFailure>,
    versionName: String,
    launcherAvailable: Boolean = true,
): List<HubGroup> {
    val items = listOfNotNull(
        HubItem(
            key = "settings:playlists",
            title = "Listes M3U",
            kicker = "Sources",
            description = "Ajoute, active ou retire tes listes de chaînes.",
            icon = ClairineIcon.Live,
            action = HubAction.OpenPlaylists,
        ),
        HubItem(
            key = "settings:motion",
            title = "Animations",
            kicker = "Affichage",
            description = "Réduis les animations sur les TV peu puissantes ou pour plus de confort.",
            detail = if (settings.reducedMotion) "Réduites" else "Complètes",
            icon = ClairineIcon.Star,
            actionLabel = "Changer",
            action = HubAction.ToggleReducedMotion,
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
            description = "Parle-lui ou écris-lui : « mets une chaîne », « ouvre une application », « cherche un film ».",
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
    return buildList {
        add(HubGroup("settings:main", "Réglages", items))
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
