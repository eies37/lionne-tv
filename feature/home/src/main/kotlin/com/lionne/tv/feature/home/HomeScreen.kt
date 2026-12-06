package com.lionne.tv.feature.home

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.random.Random
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lionne.tv.core.data.SourceFailure
import com.lionne.tv.core.designsystem.LocalBrand
import com.lionne.tv.core.designsystem.MediaCard
import com.lionne.tv.core.model.ContentType
import com.lionne.tv.core.model.MediaEntry

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onPlay: (MediaEntry) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onModernUi: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF080D29), Color(0xFF123B61), Color(0xFF25154D), Color(0xFF071A32)))),
    ) {
        SpaceBackdrop(Modifier.fillMaxSize())
        when (val current = state) {
            HomeUiState.Loading -> Text(
                text = "Chargement des chaînes…",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.align(Alignment.Center),
            )
            is HomeUiState.Ready -> HomeContent(
                state = current,
                viewModel = viewModel,
                onPlay = onPlay,
                onSettings = onSettings,
                onModernUi = onModernUi,
            )
        }
    }
}

@Composable
private fun HomeContent(
    state: HomeUiState.Ready,
    viewModel: HomeViewModel,
    onPlay: (MediaEntry) -> Unit,
    onSettings: () -> Unit,
    onModernUi: (() -> Unit)?,
) {
    val brand = LocalBrand.current
    val orbTransition = rememberInfiniteTransition(label = "Claire")
    val orbPulse by orbTransition.animateFloat(initialValue = 0.55f, targetValue = 1f, animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "Claire glow")
    var section by remember { mutableStateOf("Media") }
    val context = LocalContext.current
    var launchError by remember { mutableStateOf<String?>(null) }
    fun openLink(url: String) {
        launchError = null
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { launchError = "Aucune application compatible installée." }
    }
    val featured = state.rows.flatMap { row -> row.items.map { it.entry } }
        .distinctBy { it.id }.sortedBy { it.type == ContentType.LIVE }.take(8)
    var featuredIndex by remember { mutableStateOf(0) }
    var focusedEntry by remember { mutableStateOf<MediaEntry?>(null) }
    val focusTarget = remember { FocusRequester() }
    var targetFocused by remember { mutableStateOf(false) }
    val listState = rememberLazyListState(viewModel.scrollIndex, viewModel.scrollOffset)

    // Au retour du lecteur, le focus revient sur le contenu lancé ; sinon sur la première vignette.
    val targetId = viewModel.lastPlayedId
        ?.takeIf { id -> state.rows.any { row -> row.items.any { it.entry.id == id } } }
        ?: state.rows.firstOrNull()?.items?.firstOrNull()?.entry?.id
    val targetRowKey = state.rows.firstOrNull { row -> row.items.any { it.entry.id == targetId } }?.key

    DisposableEffect(listState) {
        onDispose {
            viewModel.rememberPosition(null, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
    }

    Column(modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
        if (event.key == Key.Menu && event.type == KeyEventType.KeyUp) {
            onSettings()
            true
        } else false
    }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Clairine TV", style = MaterialTheme.typography.titleLarge, color = Color(0xFF8DEEFF))
                Text("Powered by Claire", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB8D7F5))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Media", "Gaming", "Applications", "Display", "Settings").forEach { tab ->
                    Button(onClick = {
                        if (tab == "Settings") onSettings() else section = tab
                    }, modifier = Modifier.onFocusChanged { if (it.isFocused) focusedEntry = null }) { Text(tab, color = if (section == tab) Color(0xFF8DEEFF) else Color.White) }
                }
            }
        }
        if (section == "Media") {
        if (targetId != null) {
            val preview = focusedEntry ?: featured.getOrNull(featuredIndex) ?: state.rows.first { it.key == targetRowKey }
                .items.first { it.entry.id == targetId }.entry
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.width(124.dp)
                        .background(Brush.radialGradient(listOf(Color(0xFF4156B8), Color(0xFF101D40))), RoundedCornerShape(18.dp))
                        .border(1.dp, Color(0xFF7BE8FF), RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.width(58.dp).height(58.dp)
                            .background(Brush.radialGradient(listOf(Color.White, Color(0xFF48DFFF).copy(alpha = orbPulse), Color(0xFF6550D8), Color(0xFF18254B))), RoundedCornerShape(50)),
                    )
                    Text("Claire", color = Color(0xFF8DEEFF), style = MaterialTheme.typography.titleMedium)
                    Text("Que regarder ?", style = MaterialTheme.typography.labelSmall)
                }
                Box(modifier = Modifier.weight(1f)) { SelectionPreview(preview, onPlay = {
                    viewModel.rememberPosition(preview.id, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                    onPlay(preview)
                }) }
            }
            if (featured.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(onClick = {
                        featuredIndex = (featuredIndex + featured.size - 1) % featured.size
                        focusedEntry = featured[featuredIndex]
                    }) { Text("‹") }
                    Text("À la une  ${featuredIndex + 1} / ${featured.size}", modifier = Modifier.padding(horizontal = 16.dp), color = Color(0xFF8DEEFF))
                    Button(onClick = {
                        featuredIndex = (featuredIndex + 1) % featured.size
                        focusedEntry = featured[featuredIndex]
                    }) { Text("›") }
                }
            }
        }
        Box(Modifier.weight(1f)) {
        CatalogRows(state, listState, targetId, targetRowKey, focusTarget, viewModel, onPlay) { entry, isTarget ->
            focusedEntry = entry
            if (isTarget) targetFocused = true
        }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Gaming Hub", color = Color(0xFF8DEEFF))
            Button(onClick = { openLink("https://www.xbox.com/play") }) { Text("Xbox") }
            Button(onClick = { openLink("https://play.geforcenow.com/") }) { Text("GeForce NOW") }
            Button(onClick = { openLink("https://luna.amazon.com/") }) { Text("Luna") }
            Button(onClick = { section = "Applications" }) { Text("Applications") }
        }
        launchError?.let { Text(it, color = Color(0xFFFFB4AB)) }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(if (section == "Gaming") "Gaming Hub" else section, style = MaterialTheme.typography.headlineMedium, color = Color(0xFF8DEEFF))
                when (section) {
                    "Gaming" -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { openLink("https://www.xbox.com/play") }) { Text("Xbox Cloud Gaming") }
                        Button(onClick = { openLink("https://play.geforcenow.com/") }) { Text("GeForce NOW") }
                        Button(onClick = { openLink("https://luna.amazon.com/") }) { Text("Amazon Luna") }
                    }
                    "Applications" -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { openLink("https://www.youtube.com/") }) { Text("Vidéo") }
                        Button(onClick = { openLink("https://music.youtube.com/") }) { Text("Musique") }
                        Button(onClick = { openLink("https://play.google.com/store") }) { Text("Store") }
                        Button(onClick = { openLink("https://www.google.com/") }) { Text("Navigateur") }
                    }
                    "Display" -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = onSettings) { Text("Ouvrir les paramètres") }
                        // Retour à l'interface Clairine V4 (quand l'accueil classique a été choisi).
                        if (onModernUi != null) Button(onClick = onModernUi) { Text("Interface Clairine V4") }
                    }
                }
                launchError?.let { Text(it, color = Color(0xFFFFB4AB)) }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshNowPlaying()
        if (targetId == null) return@LaunchedEffect
        repeat(FOCUS_ATTEMPTS) {
            withFrameNanos { }
            if (targetFocused) return@LaunchedEffect
            runCatching { focusTarget.requestFocus() }
        }
    }
}

@Composable
private fun CatalogRows(
    state: HomeUiState.Ready,
    listState: LazyListState,
    targetId: String?,
    targetRowKey: String?,
    focusTarget: FocusRequester,
    viewModel: HomeViewModel,
    onPlay: (MediaEntry) -> Unit,
    onFocused: (MediaEntry, Boolean) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (state.failures.isNotEmpty()) {
            item(key = "failures") { FailuresBanner(state.failures) }
        }
        if (state.rows.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "Aucun contenu. Ajoutez une source dans sources.json.",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        items(state.rows, key = { row -> row.key }) { row ->
            val isTargetRow = row.key == targetRowKey
            val rowState = rememberLazyListState(
                initialFirstVisibleItemIndex = if (isTargetRow) {
                    row.items.indexOfFirst { it.entry.id == targetId }.coerceAtLeast(0)
                } else {
                    0
                },
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = row.title, style = MaterialTheme.typography.titleMedium)
                LazyRow(
                    state = rowState,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(row.items, key = { item -> item.entry.id }) { item ->
                        val isFocusTarget = isTargetRow && item.entry.id == targetId
                        val focusModifier = Modifier.onFocusChanged {
                            if (it.isFocused) onFocused(item.entry, isFocusTarget)
                        }.then(if (isFocusTarget) Modifier.focusRequester(focusTarget) else Modifier)
                        MediaCard(
                            title = item.entry.title,
                            subtitle = item.nowPlaying ?: item.entry.description ?: item.entry.category,
                            badge = if (item.entry.type == ContentType.LIVE) "DIRECT" else null,
                            isFavorite = item.isFavorite,
                            onClick = {
                                viewModel.rememberPosition(
                                    item.entry.id,
                                    listState.firstVisibleItemIndex,
                                    listState.firstVisibleItemScrollOffset,
                                )
                                onPlay(item.entry)
                            },
                            onLongClick = { viewModel.toggleFavorite(item.entry.id) },
                            modifier = focusModifier,
                            imageUrl = item.entry.posterUrl ?: item.entry.logoUrl,
                        )
                    }
                }
            }
        }
    }

}

@Composable
private fun SelectionPreview(entry: MediaEntry, onPlay: () -> Unit) {
    val brand = LocalBrand.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .background(Brush.linearGradient(listOf(Color(0xFF142A50), Color(0xFF30346C), Color(0xFF123E58))), RoundedCornerShape(20.dp))
            .border(1.dp, Color(0xFF72CFEF), RoundedCornerShape(20.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val type = if (entry.type == ContentType.LIVE) "En direct" else "À la demande"
        Text(
            text = "$type · ${entry.category}",
            style = MaterialTheme.typography.labelMedium,
            color = brand.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = entry.title,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        entry.description?.takeIf { it.isNotBlank() }?.let { description ->
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = brand.onSurfaceMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Button(onClick = onPlay) { Text("Regarder") }
    }
}

private const val FOCUS_ATTEMPTS = 30

@Composable
private fun FailuresBanner(failures: List<SourceFailure>) {
    val brand = LocalBrand.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(brand.surface)
            .padding(12.dp),
    ) {
        Text(
            text = "Sources indisponibles",
            style = MaterialTheme.typography.titleSmall,
            color = brand.accent,
        )
        failures.forEach { failure ->
            Text(
                text = "${failure.sourceName} : ${failure.message}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SpaceBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.radialGradient(listOf(Color(0x88405BB8), Color.Transparent), center = Offset(w * .77f, h * .22f), radius = w * .55f))
        drawRect(Brush.radialGradient(listOf(Color(0x775D24A9), Color.Transparent), center = Offset(w * .12f, h * .7f), radius = w * .45f))
        val random = Random(42)
        repeat(220) {
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h
            drawCircle(Color(0xFFBDEAFF).copy(alpha = .15f + random.nextFloat() * .55f), radius = .6f + random.nextFloat() * 1.5f, center = Offset(x, y))
        }
        repeat(3) { i ->
            drawOval(
                color = Color(0xFF65DFFF).copy(alpha = .09f),
                topLeft = Offset(w * .35f - i * 18f, h * .15f - i * 12f),
                size = Size(w * .9f + i * 36f, h * .65f + i * 24f),
                style = Stroke(width = 1.2f),
            )
        }
    }
}
