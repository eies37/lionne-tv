package com.lionne.clairine.phone.ui

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lionne.clairine.phone.PhoneActions
import com.lionne.clairine.phone.launcher.AppDrawer
import com.lionne.clairine.phone.launcher.Dock
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.ClairineIcon
import com.lionne.tv.core.designsystem.ClairineIconView
import com.lionne.tv.core.designsystem.holoGlass
import com.lionne.tv.feature.hub.HubAction
import com.lionne.tv.feature.hub.HubApp
import com.lionne.tv.feature.hub.HubGroup
import com.lionne.tv.feature.hub.HubItem
import com.lionne.tv.feature.hub.HubSection
import com.lionne.tv.feature.hub.HubUiState

// --- TV en direct et vidéo à la demande ---

/** Espaces TV et Films : une rangée par catégorie, comme l'orbite de la TV. */
@Composable
internal fun MediaTab(state: HubUiState, actions: PhoneActions, wide: Boolean) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.section == HubSection.LIVE && state.failureCount > 0) {
            item(key = "failures") {
                PText(
                    "${state.failureCount} source(s) indisponible(s) : voir Réglages.",
                    Modifier.padding(horizontal = 20.dp),
                    size = 13.sp,
                    color = ClairineColors.Ember,
                )
            }
        }
        items(state.groups, key = { it.key }) { group ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ShelfTitle(group.title)
                if (group.items.isEmpty()) {
                    EmptyLine(group)
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(group.items, key = { it.key }) { item -> HubTile(item, state, actions, wide) }
                    }
                }
            }
        }
    }
}

/** Carte d'un contenu de l'interface V4 : appui pour lire, appui long pour les favoris. */
@Composable
private fun HubTile(item: HubItem, state: HubUiState, actions: PhoneActions, wide: Boolean) {
    val playable = item.action is HubAction.Play
    val poster = playable && state.section == HubSection.VOD && !item.fitImage
    MediaTile(
        title = item.title,
        subtitle = item.detail ?: item.kicker,
        colorKey = item.key,
        imageUrl = item.imageUrl,
        fitImage = item.fitImage,
        badge = item.badge,
        isFavorite = item.isFavorite,
        onClick = { actions.activate(item) },
        onLongClick = if (playable) { { actions.toggleFavorite(item) } } else null,
        width = if (poster) posterWidth(wide) else tileWidth(wide),
        imageHeight = if (poster) posterHeight(wide) else tileHeight(wide),
        bitmap = item.appPackage?.let { state.appIcons[it] },
        icon = item.icon,
    )
}

@Composable
private fun EmptyLine(group: HubGroup) {
    PText(group.emptyMessage, Modifier.padding(horizontal = 20.dp), color = ClairineColors.TextMuted, size = 14.sp)
}

// --- Gaming Hub ---

@Composable
internal fun GamingTab(state: HubUiState, actions: PhoneActions) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "pad") {
            val pad = state.controllers.firstOrNull()
            PText(
                if (pad != null) "Manette connectée : $pad" else "Astuce : connecte une manette Bluetooth pour jouer confortablement.",
                Modifier.padding(horizontal = 20.dp),
                size = 13.sp,
                color = if (pad != null) ClairineColors.CyanSoft else ClairineColors.TextMuted,
            )
        }
        state.groups.forEach { group ->
            item(key = "title:${group.key}") { ShelfTitle(group.title) }
            if (group.items.isEmpty()) {
                item(key = "empty:${group.key}") { EmptyLine(group) }
            }
            items(group.items, key = { it.key }) { item ->
                ItemCard(
                    item = item,
                    bitmap = item.appPackage?.let { state.appIcons[it] },
                    onAction = { actions.activate(item) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

/**
 * Carte détaillée (jeux, services, réglages) : pictogramme, titre, description et bouton d'action.
 * Toute la carte réagit au doigt, le bouton rend l'action visible.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ItemCard(
    item: HubItem,
    bitmap: Bitmap?,
    onAction: (() -> Unit)?,
    modifier: Modifier = Modifier,
    description: String? = item.description,
    kicker: String = item.kicker,
) {
    val shape = RoundedCornerShape(20.dp)
    val actionable = onAction != null && item.actionLabel != "—"
    Row(
        modifier.fillMaxWidth()
            .clip(shape)
            .holoGlass(shape, emphasis = if (item.badge != null) 0.8f else 0f)
            .then(if (actionable && onAction != null) Modifier.combinedClickable(onClick = onAction) else Modifier)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            when {
                bitmap != null -> {
                    val image = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(bitmap = image, contentDescription = null, modifier = Modifier.fillMaxSize())
                }
                item.icon != null -> ClairineIconView(item.icon ?: ClairineIcon.Star, Modifier.size(30.dp), ClairineColors.Cyan)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PText(kicker.uppercase(), size = 11.sp, color = ClairineColors.Cyan, weight = FontWeight.SemiBold, maxLines = 1, spacing = 1.sp)
            PText(item.title, size = 16.sp, weight = FontWeight.SemiBold, maxLines = 2)
            if (!description.isNullOrBlank()) PText(description, size = 13.sp, color = ClairineColors.TextMuted, maxLines = 4)
            item.detail?.let { PText(it, size = 12.sp, color = ClairineColors.CyanSoft, maxLines = 1) }
        }
        if (actionable && onAction != null) {
            HoloButton(item.actionLabel, onClick = onAction, emphasis = item.badge == null)
        }
    }
}

// --- Applications (tiroir du lanceur) ---

@Composable
internal fun AppsTab(state: HubUiState, home: HomeData, actions: PhoneActions) {
    var query by rememberSaveable { mutableStateOf("") }
    val apps = state.apps
    Column(Modifier.fillMaxSize()) {
        HoloField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Rechercher une application",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            imeAction = ImeAction.Search,
            onSubmit = {
                if (apps != null) AppDrawer.search(apps, query).firstOrNull()?.let { actions.launchApp(it.packageName) }
            },
            leading = { ClairineIconView(ClairineIcon.Search, Modifier.size(20.dp), ClairineColors.Cyan) },
        )
        if (apps == null) {
            PText("Recherche des applications…", Modifier.padding(20.dp), color = ClairineColors.TextMuted)
        } else {
            AppGrid(apps, query, state, home, actions)
        }
    }
}

@Composable
private fun AppGrid(apps: List<HubApp>, query: String, state: HubUiState, home: HomeData, actions: PhoneActions) {
    val pinned = remember(apps, home.pinned) { Dock.resolve(home.pinned, apps.map { it.packageName }).toSet() }
    val sections = remember(apps, query) {
        if (query.isBlank()) AppDrawer.sections(apps) else listOf("Résultats" to AppDrawer.search(apps, query))
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(84.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 24.dp),
    ) {
        item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
            PText(
                "${apps.size} applications · appui long pour épingler à l'accueil",
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                size = 12.sp,
                color = ClairineColors.TextMuted,
            )
        }
        if (sections.all { it.second.isEmpty() }) {
            item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                PText("Aucune application ne correspond à « $query ».", Modifier.padding(10.dp), color = ClairineColors.TextMuted)
            }
        }
        sections.forEach { (letter, list) ->
            if (list.isNotEmpty()) {
                item(key = "letter:$letter", span = { GridItemSpan(maxLineSpan) }) {
                    PText(letter, Modifier.padding(start = 10.dp, top = 10.dp), size = 15.sp, weight = FontWeight.Bold, color = ClairineColors.Cyan)
                }
            }
            items(list, key = { "app:${it.packageName}" }) { app ->
                AppIcon(
                    label = app.label,
                    bitmap = state.appIcons[app.packageName],
                    onClick = { actions.launchApp(app.packageName) },
                    onLongClick = { actions.togglePin(app.packageName) },
                    pinned = app.packageName in pinned,
                )
            }
        }
    }
}

// --- Réglages ---

@Composable
internal fun SettingsTab(state: HubUiState, home: HomeData, actions: PhoneActions) {
    val groups = state.groups.map { group -> group.copy(items = group.items.filterNot { it.key in TV_ONLY }) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "phone:title") { ShelfTitle("Ce téléphone") }
        item(key = "phone:voice") {
            ItemCard(
                item = HubItem(
                    key = "phone:voice",
                    title = "Voix de Claire",
                    kicker = "Assistante",
                    description = "Claire lit ses réponses à voix haute, avec la synthèse vocale du téléphone.",
                    detail = if (home.voiceEnabled) "Activée" else "Désactivée",
                    icon = ClairineIcon.Mic,
                    actionLabel = if (home.voiceEnabled) "Désactiver" else "Activer",
                ),
                bitmap = null,
                onAction = { actions.setVoice(!home.voiceEnabled) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item(key = "phone:remote") {
            ItemCard(
                item = HubItem(
                    key = "phone:remote",
                    title = "Télécommande Clairine TV",
                    kicker = "Télévision",
                    description = "Pilote Clairine TV depuis ce téléphone avec l'application Clairine Télécommande.",
                    icon = ClairineIcon.Live,
                    actionLabel = "Ouvrir",
                ),
                bitmap = null,
                onAction = actions::openRemote,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        groups.forEach { group ->
            if (group.items.isEmpty()) return@forEach
            item(key = "title:${group.key}") { ShelfTitle(group.title) }
            items(group.items, key = { it.key }) { item ->
                ItemCard(
                    item = item,
                    bitmap = null,
                    onAction = { actions.activate(item) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    description = PHONE_DESCRIPTIONS[item.key] ?: item.description,
                    kicker = if (item.key == "display:device") "Cet appareil" else item.kicker,
                )
            }
        }
    }
}

/** Réglages qui n'existent que sur la TV (l'accueil classique en rangées). */
private val TV_ONLY = setOf("settings:classic")

/** Textes adaptés au téléphone pour les réglages partagés avec la TV. */
private val PHONE_DESCRIPTIONS = mapOf(
    "settings:launcher" to "Fais de Clairine l'écran d'accueil du téléphone : la touche Accueil y ramène, tes applications sont dans l'onglet Applis.",
    "settings:system" to "Réseau, son, affichage et comptes du téléphone.",
    "settings:claire" to "Écris-lui ou parle-lui : « mets une chaîne », « ouvre YouTube », « cherche un film ».",
)
