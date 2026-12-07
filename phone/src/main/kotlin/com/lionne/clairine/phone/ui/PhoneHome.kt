package com.lionne.clairine.phone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lionne.clairine.phone.PhoneActions
import com.lionne.clairine.phone.PhoneTab
import com.lionne.clairine.phone.launcher.Dock
import com.lionne.tv.core.data.CatalogSnapshot
import com.lionne.tv.core.designsystem.ClaireMood
import com.lionne.tv.core.designsystem.ClaireOrb
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.ClairineIcon
import com.lionne.tv.core.designsystem.ClairineIconView
import com.lionne.tv.core.designsystem.SpaceBackground
import com.lionne.tv.core.designsystem.holoGlass
import com.lionne.tv.core.model.ContentType
import com.lionne.tv.core.model.MediaEntry
import com.lionne.tv.feature.hub.HubUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Ce que l'accueil du téléphone affiche en plus de l'état de l'interface V4. */
data class HomeData(
    val snapshot: CatalogSnapshot?,
    val favoriteIds: Set<String>,
    /** Paquets épinglés par l'utilisateur, `null` s'il n'a encore rien choisi. */
    val pinned: List<String>?,
    val launcherMode: Boolean,
    val launcherEnabled: Boolean,
    val voiceEnabled: Boolean,
)

/**
 * Écran principal de Clairine sur téléphone et tablette.
 * Téléphone : barre d'onglets en bas. Tablette (600 dp et plus) : rail à gauche.
 */
@Composable
fun PhoneHome(
    state: HubUiState,
    tab: PhoneTab,
    home: HomeData,
    actions: PhoneActions,
    nowPlaying: (MediaEntry) -> String?,
    onClearNotice: (Int) -> Unit,
) {
    // Retour : d'un espace vers l'accueil ; sur l'accueil en mode lanceur, on reste (c'est l'écran d'accueil).
    BackHandler(enabled = !state.claire.open && tab != PhoneTab.HOME) { actions.selectTab(PhoneTab.HOME) }
    BackHandler(enabled = !state.claire.open && tab == PhoneTab.HOME && home.launcherMode) { }

    Box(Modifier.fillMaxSize()) {
        // Décor fixe par défaut : un lanceur reste affiché longtemps, la batterie compte.
        SpaceBackground(Modifier.fillMaxSize(), animated = state.visual.enhanced, lite = state.visual.lite)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            if (wide) {
                Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Horizontal))) {
                    NavRail(tab, actions)
                    TabContent(state, tab, home, actions, nowPlaying, wide = true, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    TabContent(
                        state, tab, home, actions, nowPlaying, wide = false,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                    )
                    BottomBar(tab, actions)
                }
            }
        }

        state.claire.takeIf { it.open }?.let {
            ClaireSheet(
                state = state,
                voiceEnabled = home.voiceEnabled,
                actions = actions,
                modifier = Modifier.fillMaxSize(),
            )
        }

        val notice = state.notice
        if (notice != null && !state.claire.open) {
            NoticeToast(
                notice,
                Modifier.align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(bottom = 84.dp),
            )
            LaunchedEffect(state.noticeId) {
                delay(NOTICE_MILLIS)
                onClearNotice(state.noticeId)
            }
        }
    }
}

@Composable
private fun TabContent(
    state: HubUiState,
    tab: PhoneTab,
    home: HomeData,
    actions: PhoneActions,
    nowPlaying: (MediaEntry) -> String?,
    wide: Boolean,
    modifier: Modifier,
) {
    Column(modifier) {
        Header(
            title = if (tab == PhoneTab.HOME) "CLAIRINE" else tab.label,
            subtitle = if (tab == PhoneTab.HOME) "Powered by Claire" else null,
            state = state,
            onClaire = actions::openClaire,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                PhoneTab.HOME -> HomeTab(state, home, actions, nowPlaying, wide)
                PhoneTab.LIVE, PhoneTab.VOD -> MediaTab(state, actions, wide)
                PhoneTab.GAMING -> GamingTab(state, actions)
                PhoneTab.APPS -> AppsTab(state, home, actions)
                PhoneTab.SETTINGS -> SettingsTab(state, home, actions)
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String?, state: HubUiState, onClaire: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            PText(title, size = 24.sp, weight = FontWeight.Bold, color = ClairineColors.CyanSoft, glow = true, spacing = 2.sp, maxLines = 1)
            if (subtitle != null) PText(subtitle, size = 12.sp, color = ClairineColors.TextMuted, spacing = 1.sp)
        }
        ClaireButton(state, onClaire, 56.dp)
    }
}

/** Sphère de Claire, toujours à portée de doigt : un appui ouvre la conversation. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClaireButton(state: HubUiState, onClick: () -> Unit, size: Dp) {
    Box(
        Modifier.size(size)
            .clip(RoundedCornerShape(50))
            .combinedClickable(onClick = onClick)
            .semantics { contentDescription = "Claire" },
    ) {
        // Sphère figée hors profil « Ultra graphique » : l'accueil reste affiché longtemps (batterie).
        ClaireOrb(
            modifier = Modifier.fillMaxSize(),
            mood = state.clairePreview ?: ClaireMood.Idle,
            animated = state.visual.enhanced || state.clairePreview != null,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomBar(tab: PhoneTab, actions: PhoneActions) {
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, ClairineColors.SpaceDeep.copy(alpha = 0.92f))))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        PhoneTab.entries.forEach { item ->
            TabButton(item, selected = item == tab, onClick = { actions.selectTab(item) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun NavRail(tab: PhoneTab, actions: PhoneActions) {
    Column(
        Modifier.width(92.dp).fillMaxHeight().padding(vertical = 16.dp, horizontal = 6.dp)
            .holoGlass(RoundedCornerShape(24.dp)),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PhoneTab.entries.forEach { item ->
            TabButton(item, selected = item == tab, onClick = { actions.selectTab(item) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabButton(item: PhoneTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val color = if (selected) ClairineColors.Cyan else ClairineColors.TextMuted
    Column(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(if (selected) ClairineColors.Cyan.copy(alpha = 0.12f) else Color.Transparent)
            .combinedClickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (item.icon != null) {
            ClairineIconView(item.icon, Modifier.size(24.dp), color = color)
        } else {
            GlyphView(Glyph.Home, Modifier.size(22.dp), color)
        }
        PText(item.label, size = 11.sp, color = color, weight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, align = TextAlign.Center)
    }
}

// --- Accueil : le lanceur ---

@Composable
private fun HomeTab(
    state: HubUiState,
    home: HomeData,
    actions: PhoneActions,
    nowPlaying: (MediaEntry) -> String?,
    wide: Boolean,
) {
    val snapshot = home.snapshot
    val installed = state.apps
    val dock = installed?.let { apps ->
        val byPackage = apps.associateBy { it.packageName }
        Dock.resolve(home.pinned, byPackage.keys).mapNotNull { byPackage[it] }
    }
    val favorites = snapshot?.entries.orEmpty().filter { it.id in home.favoriteIds }
    val live = snapshot?.live.orEmpty().take(SHELF_SIZE)
    val vod = snapshot?.vod.orEmpty().take(SHELF_SIZE)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "clock") { Clock() }
        item(key = "claire") { ClaireBar(state, actions) }
        item(key = "dock") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ShelfTitle("Raccourcis")
                when {
                    dock == null -> PText("Recherche des applications…", Modifier.padding(horizontal = 20.dp), color = ClairineColors.TextMuted)
                    dock.isEmpty() -> PText(
                        "Appui long sur une application (onglet Applis) pour l'épingler ici.",
                        Modifier.padding(horizontal = 20.dp),
                        color = ClairineColors.TextMuted,
                        size = 13.sp,
                    )
                    else -> Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                            .holoGlass(RoundedCornerShape(22.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        dock.forEach { app ->
                            AppIcon(
                                label = app.label,
                                bitmap = state.appIcons[app.packageName],
                                onClick = { actions.launchApp(app.packageName) },
                                onLongClick = { actions.togglePin(app.packageName) },
                                modifier = Modifier.weight(1f),
                                iconSize = if (wide) 60.dp else 48.dp,
                            )
                        }
                    }
                }
            }
        }
        if (!home.launcherMode && !home.launcherEnabled) {
            item(key = "launcher") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        .holoGlass(RoundedCornerShape(20.dp), glow = ClairineColors.Violet)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlyphView(Glyph.Home, Modifier.size(26.dp), ClairineColors.Cyan)
                    Column(Modifier.weight(1f)) {
                        PText("Clairine comme écran d'accueil", weight = FontWeight.SemiBold)
                        PText("La touche Accueil du téléphone t'amène ici.", size = 12.sp, color = ClairineColors.TextMuted)
                    }
                    HoloButton("Activer", onClick = actions::enableLauncher, emphasis = true)
                }
            }
        }
        if (snapshot == null) {
            item(key = "loading") { PText("Chargement des chaînes…", Modifier.padding(horizontal = 20.dp), color = ClairineColors.TextMuted) }
        }
        if (favorites.isNotEmpty()) {
            item(key = "favorites") { EntryShelf("Mes favoris", favorites, home, actions, nowPlaying, wide) }
        }
        if (live.isNotEmpty()) {
            item(key = "live") { EntryShelf("En direct", live, home, actions, nowPlaying, wide) }
        }
        if (vod.isNotEmpty()) {
            item(key = "vod") { EntryShelf("À la une", vod, home, actions, nowPlaying, wide) }
        }
        if (state.failureCount > 0) {
            item(key = "failures") {
                PText(
                    "${state.failureCount} source(s) indisponible(s) : voir Réglages.",
                    Modifier.padding(horizontal = 20.dp),
                    size = 13.sp,
                    color = ClairineColors.Ember,
                )
            }
        }
    }
}

@Composable
private fun Clock() {
    val now = rememberNow()
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 5..11 -> "Bonjour"
        in 12..17 -> "Bon après-midi"
        else -> "Bonsoir"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        PText(
            SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(now)),
            size = 60.sp,
            weight = FontWeight.Light,
            glow = true,
        )
        PText(
            SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(Date(now)).replaceFirstChar { it.uppercase() },
            size = 16.sp,
            color = ClairineColors.TextMuted,
        )
        Spacer(Modifier.height(6.dp))
        PText("$greeting ✦", size = 18.sp, color = ClairineColors.CyanSoft, weight = FontWeight.SemiBold)
    }
}

/** Barre « Demande à Claire » : un appui ouvre la conversation, le micro lance la dictée. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClaireBar(state: HubUiState, actions: PhoneActions) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .clip(shape)
            .holoGlass(shape, emphasis = 0.6f)
            .combinedClickable(onClick = actions::openClaire)
            .padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(46.dp)) {
            ClaireOrb(Modifier.fillMaxSize(), mood = ClaireMood.Idle, animated = state.visual.enhanced)
        }
        PText("Demande à Claire…", Modifier.weight(1f), size = 16.sp, color = ClairineColors.TextMuted, maxLines = 1)
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(50))
                .background(ClairineColors.Cyan.copy(alpha = 0.18f))
                .combinedClickable(onClick = actions::listen)
                .semantics { contentDescription = "Parler à Claire" },
            contentAlignment = Alignment.Center,
        ) {
            ClairineIconView(ClairineIcon.Mic, Modifier.size(22.dp), ClairineColors.Cyan)
        }
    }
}

@Composable
private fun EntryShelf(
    title: String,
    entries: List<MediaEntry>,
    home: HomeData,
    actions: PhoneActions,
    nowPlaying: (MediaEntry) -> String?,
    wide: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ShelfTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries, key = { it.id }) { entry ->
                val isLive = entry.type == ContentType.LIVE
                MediaTile(
                    title = entry.title,
                    subtitle = if (isLive) nowPlaying(entry) ?: entry.category else entry.category,
                    colorKey = entry.id,
                    imageUrl = entry.posterUrl ?: entry.logoUrl,
                    fitImage = entry.posterUrl == null && entry.logoUrl != null,
                    badge = if (isLive) "DIRECT" else null,
                    isFavorite = entry.id in home.favoriteIds,
                    onClick = { actions.play(entry) },
                    onLongClick = { actions.toggleFavorite(entry) },
                    width = if (isLive) tileWidth(wide) else posterWidth(wide),
                    imageHeight = if (isLive) tileHeight(wide) else posterHeight(wide),
                )
            }
        }
    }
}

internal fun tileWidth(wide: Boolean) = if (wide) 180.dp else 140.dp
internal fun tileHeight(wide: Boolean) = if (wide) 112.dp else 88.dp
internal fun posterWidth(wide: Boolean) = if (wide) 150.dp else 116.dp
internal fun posterHeight(wide: Boolean) = if (wide) 220.dp else 170.dp

private const val SHELF_SIZE = 12
private const val NOTICE_MILLIS = 3_000L
