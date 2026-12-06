package com.lionne.tv.feature.home

import android.app.ActivityManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.webkit.CookieManager
import android.view.View
import androidx.compose.ui.viewinterop.AndroidView
import android.content.Intent
import android.content.ComponentName
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Context
import android.os.Build
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.math.PI
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.rotate
import android.os.SystemClock
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import com.lionne.tv.core.designsystem.MediaHeroArtwork
import androidx.compose.ui.draw.clip
import com.lionne.tv.core.model.ContentType
import com.lionne.tv.core.model.MediaEntry

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onPlay: (MediaEntry) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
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
) {
    val brand = LocalBrand.current
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("clairine_display", Context.MODE_PRIVATE) }
    val manager = remember(context) { context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager }
    val lowMemory = remember(manager) { manager.isLowRamDevice || ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }.totalMem < 1500L * 1024 * 1024 }
    var modeIndex by rememberSaveable { mutableStateOf(preferences.getInt("mode", 3).coerceIn(0, 4)) }
    var customMotion by rememberSaveable { mutableStateOf(preferences.getBoolean("motion", false)) }
    var memoryPressure by remember { mutableStateOf(false) }
    var gamingUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val activeGamingUrl = gamingUrl
    if (activeGamingUrl != null) {
        GamingBrowser(activeGamingUrl) { gamingUrl = null }
        return
    }
    var gamingPanel by rememberSaveable { mutableStateOf(false) }
    var appsPanel by rememberSaveable { mutableStateOf(false) }
    var displayPanel by rememberSaveable { mutableStateOf(false) }
    var previewState by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(modeIndex) {
        while (modeIndex == 3) {
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            memoryPressure = info.lowMemory
            delay(5000)
        }
    }
    val animate = when (modeIndex) {
        0 -> false
        1, 2 -> true
        3 -> !memoryPressure
        else -> customMotion
    }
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

    val sceneColor = when {
        gamingPanel -> Color(0xFF6950CE)
        appsPanel -> Color(0xFF21A6A1)
        displayPanel -> Color(0xFF6498E8)
        focusedEntry?.type == ContentType.VOD -> Color(0xFF7756D9)
        else -> brand.primary
    }
    val motionAllowed = animate && !lowMemory && !memoryPressure
    var ambientColor by remember { mutableStateOf(sceneColor) }
    LaunchedEffect(sceneColor, motionAllowed) {
        if (!motionAllowed) {
            ambientColor = sceneColor
        } else {
            val initial = ambientColor
            repeat(10) { step ->
                ambientColor = lerp(initial, sceneColor, (step + 1) / 10f)
                delay(22)
            }
        }
    }

    val panelKey = when {
        gamingPanel -> 1
        appsPanel -> 2
        displayPanel -> 3
        else -> 0
    }
    var panelProgress by remember { mutableStateOf(1f) }
    LaunchedEffect(panelKey, motionAllowed) {
        if (!motionAllowed) {
            panelProgress = 1f
        } else {
            panelProgress = 0f
            repeat(8) { step ->
                withFrameNanos { }
                val t = (step + 1) / 8f
                panelProgress = 1f - (1f - t) * (1f - t)
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(brand.background)) {
    val compact = maxWidth < 600.dp || maxHeight < 330.dp
    val inset = if (compact) 16.dp else 40.dp
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.radialGradient(listOf(ambientColor.copy(alpha = 0.23f), Color.Transparent), center = Offset(size.width * 0.18f, size.height * 0.08f), radius = size.width * 0.70f))
        drawRect(Brush.radialGradient(listOf(ambientColor.copy(alpha = 0.12f), Color.Transparent), center = Offset(size.width * 0.90f, size.height * 0.45f), radius = size.width * 0.45f))
        if (modeIndex != 0) {
            val w = size.width
            val h = size.height
            val ribbonCount = if (lowMemory || memoryPressure) 1 else 3
            repeat(ribbonCount) { index ->
                val shift = index * h * 0.035f
                val ribbon = Path().apply {
                    moveTo(-w * 0.08f, h * 0.55f + shift)
                    cubicTo(w * 0.22f, -h * 0.28f + shift, w * 0.62f, h * 0.60f + shift, w * 1.08f, -h * 0.08f + shift)
                    lineTo(w * 1.08f, h * 0.08f + shift)
                    cubicTo(w * 0.62f, h * 0.79f + shift, w * 0.22f, -h * 0.10f + shift, -w * 0.08f, h * 0.72f + shift)
                    close()
                }
                drawPath(ribbon, Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF40D9E7).copy(alpha = 0.12f), Color(0xFF8068ED).copy(alpha = 0.18f), Color.Transparent)))
            }
            if (!lowMemory && !memoryPressure) {
                repeat(44) { i ->
                    val x = ((i * 137 + 41) % 997) / 997f * w
                    val y = ((i * 193 + 17) % 991) / 991f * h
                    drawCircle(Color(0xFFAFDFFF).copy(alpha = if (i % 5 == 0) 0.42f else 0.16f), if (i % 5 == 0) 1.3.dp.toPx() else 0.65.dp.toPx(), Offset(x, y))
                }
            }
        }
        if (modeIndex != 0 && !lowMemory && !memoryPressure) {
            drawCircle(ambientColor.copy(alpha = 0.09f), size.minDimension * 0.58f, Offset(size.width * 0.86f, size.height * 0.25f), style = Stroke(1.dp.toPx()))
            drawCircle(ambientColor.copy(alpha = 0.06f), size.minDimension * 0.65f, Offset(size.width * 0.86f, size.height * 0.25f), style = Stroke(1.dp.toPx()))
            for (i in 0..5) {
                val y = size.height * (0.25f + i * 0.12f)
                drawLine(ambientColor.copy(alpha = 0.045f), Offset(0f, y), Offset(size.width, y - size.height * 0.13f), strokeWidth = 1.dp.toPx())
            }
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ClaireOrb(previewState, animate, modeIndex == 2 && !lowMemory, modeIndex == 3 && lowMemory, if (compact) 40 else 60)
                Column {
                    Text(brand.appName, style = MaterialTheme.typography.titleLarge, color = brand.primary)
                    Text(if (previewState == 0) "Claire · non connectée" else "Claire · aperçu visuel", style = MaterialTheme.typography.labelMedium, color = brand.onSurfaceMuted)
                }
            }
            AuroraSystemStatus(PERFORMANCE_MODES[modeIndex], compact)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 4.dp)
                .background(Brush.horizontalGradient(listOf(Color(0xFF173558).copy(alpha = 0.85f), Color(0xFF28245A).copy(alpha = 0.75f))), RoundedCornerShape(24.dp))
                .border(1.dp, Color(0xFF87B5FF).copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavTile("Média", "● Média", 0, !gamingPanel && !appsPanel && !displayPanel, Modifier.weight(1f)) { gamingPanel = false; appsPanel = false; displayPanel = false }
            NavTile("Gaming", "● Gaming", 1, gamingPanel, Modifier.weight(1f)) { gamingPanel = true; appsPanel = false; displayPanel = false }
            NavTile("Applications", "● Applications", 2, appsPanel, Modifier.weight(1.25f)) { appsPanel = true; gamingPanel = false; displayPanel = false }
            NavTile("Affichage", "● Affichage", 3, displayPanel, Modifier.weight(1f)) { displayPanel = true; appsPanel = false; gamingPanel = false }
            NavTile("Paramètres", "Paramètres", 4, false, Modifier.weight(1.2f), onSettings)
        }
        Column(Modifier.weight(1f).fillMaxWidth().graphicsLayer {
            alpha = 0.65f + 0.35f * panelProgress
            translationX = (1f - panelProgress) * 12.dp.toPx()
        }) {
        if (displayPanel) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = inset)
                    .background(brand.surface, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Performances · " + Build.MODEL, style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PERFORMANCE_MODES.size) { index ->
                        Button(onClick = {
                            modeIndex = index
                            preferences.edit().putInt("mode", index).apply()
                        }) { Text((if (modeIndex == index) "✓ " else "") + PERFORMANCE_MODES[index]) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (modeIndex == 4) {
                        Button(onClick = {
                            customMotion = !customMotion
                            preferences.edit().putBoolean("motion", customMotion).apply()
                        }) { Text(if (customMotion) "Animations : oui" else "Animations : non") }
                    }
                    Button(onClick = { previewState = (previewState + 1) % CLAIRE_STATES.size }) {
                        Text("Tester Claire : " + CLAIRE_STATES[previewState])
                    }
                    Button(onClick = { previewState = 0; displayPanel = false }) { Text("Fermer") }
                }
            }
        }
        if (gamingPanel) {
            GamingHub(onOpenWeb = { gamingUrl = it }, onClose = { gamingPanel = false })
        } else if (appsPanel) {
            InstalledAppsPanel { appsPanel = false }
        } else if (!displayPanel) {
            AuroraDashboard(
                state, focusedEntry, targetId, focusTarget, viewModel,
                previewState, animate, lowMemory || memoryPressure,
                onPlay = onPlay,
                onGaming = { gamingPanel = true },
                onApps = { appsPanel = true },
                onGamingService = { gamingPanel = true; gamingUrl = it },
                onFocused = { entry, isTarget -> focusedEntry = entry; if (isTarget) targetFocused = true },
            )
        }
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
private fun AuroraDashboard(
    state: HomeUiState.Ready, focused: MediaEntry?, targetId: String?,
    focusTarget: FocusRequester, viewModel: HomeViewModel,
    claireState: Int, animate: Boolean, lightweight: Boolean,
    onPlay: (MediaEntry) -> Unit, onGaming: () -> Unit, onApps: () -> Unit,
    onGamingService: (String) -> Unit, onFocused: (MediaEntry, Boolean) -> Unit,
) {
    val brand = LocalBrand.current
    val entries = state.rows.flatMap { it.items }.distinctBy { it.entry.id }
    val selected = focused?.let { e -> entries.firstOrNull { it.entry.id == e.id } }
        ?: entries.firstOrNull { it.entry.id == targetId } ?: entries.firstOrNull()
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp)) {
        val dashboardWidth = maxWidth.value
        val heroHeight = (maxHeight.value * 0.39f).toInt().coerceAtLeast(66)
        val cardHeight = (maxHeight.value * 0.19f).coerceAtLeast(48f).dp
        val tileWidth = ((maxWidth.value - 40f) / 5f).coerceAtLeast(85f).dp
        val bandHeight = (maxHeight.value * 0.15f).coerceAtLeast(44f).dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            Row(Modifier.fillMaxWidth().height(heroHeight.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuroraClairePanel(claireState, animate, lightweight, Modifier.width((dashboardWidth * 0.16f).dp), heroHeight)
                Box(Modifier.weight(1f)) {
                    if (selected != null) SelectionPreview(selected.entry, heroHeight < 120, 0, heroHeight)
                    else Text("Aucun contenu disponible")
                }
            }
            Text("Médiathèque", style = MaterialTheme.typography.titleSmall, color = Color.White)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 3.dp, vertical = 3.dp)) {
                items(entries, key = { it.entry.id }) { item ->
                    val entry = item.entry
                    val target = entry.id == targetId
                    var active by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(12.dp)
                    androidx.tv.material3.Surface(
                        onClick = { viewModel.rememberPosition(entry.id, 0, 0); onPlay(entry) },
                        onLongClick = { viewModel.toggleFavorite(entry.id) },
                        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape = shape),
                        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color(0xFF174B79)),
                        modifier = Modifier.width(tileWidth).height(cardHeight)
                            .onFocusChanged { active = it.isFocused; if (active) onFocused(entry, target) }
                            .then(if (target) Modifier.focusRequester(focusTarget) else Modifier)
                            .border(if (active) 2.dp else 1.dp, Color(0xFF77E7FF).copy(alpha = if (active) 1f else 0.35f), shape),
                    ) {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF17325F), Color(0xFF14162F))))) {
                            MediaHeroArtwork(entry.posterUrl ?: entry.logoUrl, Modifier.matchParentSize())
                            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE061020)))))
                            Text((if (item.isFavorite) "★ " else "") + entry.title, Modifier.align(Alignment.BottomStart).padding(6.dp), style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(bandHeight).background(Brush.horizontalGradient(listOf(Color(0xAA253571), Color(0xAA101F45))), RoundedCornerShape(14.dp)).border(1.dp, Color(0xFF8074D2).copy(alpha = 0.65f), RoundedCornerShape(14.dp)).padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Button(onClick = onGaming, modifier = Modifier.weight(1.25f)) { Text("Gaming Hub", style = MaterialTheme.typography.labelMedium) }
                Button(onClick = { onGamingService("https://www.xbox.com/play") }, modifier = Modifier.weight(1f)) { Text("Xbox Cloud", style = MaterialTheme.typography.labelSmall) }
                Button(onClick = { onGamingService("https://play.geforcenow.com/") }, modifier = Modifier.weight(1f)) { Text("GeForce NOW", style = MaterialTheme.typography.labelSmall) }
                Button(onClick = { onGamingService("https://luna.amazon.com/") }, modifier = Modifier.weight(1f)) { Text("Amazon Luna", style = MaterialTheme.typography.labelSmall) }
                Button(onClick = onGaming, modifier = Modifier.weight(0.8f)) { Text("Steam Link", style = MaterialTheme.typography.labelSmall) }
            }
            AuroraDashboardApps(onApps, bandHeight)
        }
    }
}

@Composable
private fun AuroraDashboardApps(onApps: () -> Unit, bandHeight: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val pm = context.packageManager
    var apps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    LaunchedEffect(context) {
        apps = withContext(Dispatchers.IO) {
            val favorites = context.getSharedPreferences("clairine_apps", Context.MODE_PRIVATE).getStringSet("favorites", emptySet()).orEmpty()
            listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
                .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
                .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
                .distinctBy { it.activityInfo.packageName }
                .map { LaunchableApp(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
                .sortedWith(compareByDescending<LaunchableApp> { it.component.packageName in favorites }.thenBy { it.label.lowercase() }).take(5)
        }
    }
    Row(Modifier.fillMaxWidth().height(bandHeight).background(Color(0xAA152A50), RoundedCornerShape(14.dp)).border(1.dp, Color(0xFF74BBEA).copy(alpha = 0.45f), RoundedCornerShape(14.dp)).padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("Applications", Modifier.weight(1.15f), style = MaterialTheme.typography.labelMedium, color = Color.White)
        apps.forEach { app ->
            Button(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_MAIN).setComponent(app.component).addCategory(Intent.CATEGORY_LAUNCHER)) }
                    .onFailure { Toast.makeText(context, "Impossible de lancer " + app.label, Toast.LENGTH_SHORT).show() }
            }, modifier = Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Button(onClick = onApps, modifier = Modifier.weight(1f)) { Text("Toutes les apps", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
    }
}

@Composable
private fun AuroraSystemStatus(performanceMode: String, compact: Boolean) {
    val context = LocalContext.current
    val brand = LocalBrand.current
    val connectivity = remember(context) { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager }
    var clock by remember { mutableStateOf(android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date())) }
    var network by remember { mutableStateOf("Réseau…") }
    LaunchedEffect(context) {
        while (true) {
            clock = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date())
            network = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val caps = connectivity?.let { it.getNetworkCapabilities(it.activeNetwork) }
                    when {
                        caps == null -> "Hors ligne"
                        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
                        else -> "Réseau"
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val info = connectivity?.activeNetworkInfo
                    @Suppress("DEPRECATION")
                    when {
                        info?.isConnected != true -> "Hors ligne"
                        info.type == android.net.ConnectivityManager.TYPE_WIFI -> "Wi-Fi"
                        info.type == android.net.ConnectivityManager.TYPE_ETHERNET -> "Ethernet"
                        info.type == android.net.ConnectivityManager.TYPE_MOBILE -> "Mobile"
                        else -> "Réseau"
                    }
                }
            }.getOrDefault("Réseau inconnu")
            delay(15000)
        }
    }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(clock, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Canvas(Modifier.size(16.dp)) {
                val ink = if (network == "Hors ligne" || network == "Réseau inconnu") brand.onSurfaceMuted else Color(0xFF80E7FF)
                if (network == "Wi-Fi") {
                    for (n in 1..3) {
                        val span = size.width * n / 3f
                        drawArc(ink, 220f, 100f, false, topLeft = Offset(center.x - span / 2f, size.height * 0.8f - span / 2f), size = Size(span, span), style = Stroke(1.2.dp.toPx()))
                    }
                    drawCircle(ink, 1.4.dp.toPx(), Offset(center.x, size.height * 0.8f))
                } else {
                    drawCircle(ink, size.minDimension * 0.25f, style = Stroke(1.5.dp.toPx()))
                    if (network != "Hors ligne" && network != "Réseau inconnu") drawCircle(ink, size.minDimension * 0.13f)
                }
            }
            Text(network, style = MaterialTheme.typography.labelSmall, color = brand.onSurfaceMuted)
        }
        Text("AURORA FUSION · " + performanceMode, style = MaterialTheme.typography.labelSmall, color = brand.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!compact) Text(Build.MODEL, style = MaterialTheme.typography.labelSmall, color = brand.onSurfaceMuted)
    }
}

@Composable
private fun NavTile(label: String, selectedLabel: String, symbol: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val brand = LocalBrand.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    androidx.tv.material3.Surface(
        onClick = onClick,
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape = shape),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color(0xFF175A86)),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
            .background(Brush.verticalGradient(listOf(Color(0xFF4ABBEA).copy(alpha = if (selected || focused) 0.55f else 0.12f), Color(0xFF182A60).copy(alpha = 0.60f))), shape)
            .border(if (focused || selected) 2.dp else 1.dp, Color(0xFF80E7FF).copy(alpha = if (focused || selected) 1f else 0.18f), shape),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(15.dp)) {
                val ink = Color(0xFF67C9FF)
                val w = size.width
                val h = size.height
                val stroke = 1.5.dp.toPx()
                when (symbol) {
                    0 -> { drawRoundRect(ink, style = Stroke(stroke)); drawLine(ink, Offset(w*.4f,h*.3f), Offset(w*.7f,h*.5f), stroke); drawLine(ink, Offset(w*.7f,h*.5f), Offset(w*.4f,h*.7f), stroke) }
                    1 -> { drawOval(ink, style = Stroke(stroke)); drawLine(ink, Offset(w*.2f,h*.5f), Offset(w*.5f,h*.5f), stroke); drawLine(ink, Offset(w*.35f,h*.3f), Offset(w*.35f,h*.7f), stroke); drawCircle(ink, stroke, Offset(w*.75f,h*.5f)) }
                    2 -> { for (x in 0..1) for (y in 0..1) drawRect(ink, Offset(x*w*.55f,y*h*.55f), Size(w*.42f,h*.42f), style = Stroke(stroke)) }
                    3 -> { drawRect(ink, size = Size(w,h*.75f), style = Stroke(stroke)); drawLine(ink, Offset(w*.25f,h*.95f), Offset(w*.75f,h*.95f), stroke) }
                    else -> { drawCircle(ink, w*.38f, style = Stroke(stroke)); drawCircle(ink, w*.13f, style = Stroke(stroke)); repeat(8) { val a = it*PI.toFloat()/4; val d = Offset(kotlin.math.cos(a), sin(a)); drawLine(ink, center+d*w*.38f, center+d*w*.49f, stroke) } }
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(if (selected) selectedLabel else label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    onGaming: () -> Unit,
    onApps: () -> Unit,
    onGamingService: (String) -> Unit,
    compact: Boolean,
    onFocused: (MediaEntry, Boolean) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = if (compact) 16.dp else 40.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
        item(key = "aurora-gaming") {
            AuroraShortcutBand("Gaming Hub", "Jeux en streaming", Color(0xFF9A83FF), onGaming) {
                val services = listOf("Xbox Cloud Gaming", "GeForce NOW", "Amazon Luna")
                val urls = listOf("https://www.xbox.com/play", "https://play.geforcenow.com/", "https://luna.amazon.com/")
                items(services.size) { index ->
                    AuroraShortcutTile(services[index], "Cloud gaming", listOf(Color(0xFF45B86A), Color(0xFF8DC63F), Color(0xFFA78BFA))[index]) { onGamingService(urls[index]) }
                }
                item { AuroraShortcutTile("Steam Link", "Tous les services", Color(0xFF69C9FF), onGaming) }
            }
        }
        item(key = "aurora-apps") {
            AuroraInstalledAppsBand(onApps)
        }
    }
}

@Composable
private fun AuroraInstalledAppsBand(onApps: () -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    var shortcuts by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    LaunchedEffect(context) {
        shortcuts = withContext(Dispatchers.IO) {
            val favorites = context.getSharedPreferences("clairine_apps", Context.MODE_PRIVATE)
                .getStringSet("favorites", emptySet()).orEmpty()
            listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
                .flatMap { category -> pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0) }
                .filter { it.activityInfo.packageName != context.packageName && it.activityInfo.exported }
                .distinctBy { it.activityInfo.packageName }
                .map { LaunchableApp(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
                .sortedWith(compareByDescending<LaunchableApp> { it.component.packageName in favorites }.thenBy { it.label.lowercase() })
                .take(8)
        }
    }
    AuroraShortcutBand("Applications", "Vos applications installées", Color(0xFF72D7FF), onApps) {
        items(shortcuts, key = { it.component.flattenToString() }) { app ->
            var focused by remember { mutableStateOf(false) }
            val icon = remember(app.component) {
                runCatching {
                    val drawable = pm.getActivityIcon(app.component)
                    val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    drawable.setBounds(0, 0, 96, 96)
                    drawable.draw(android.graphics.Canvas(bitmap))
                    bitmap.asImageBitmap()
                }.getOrNull()
            }
            Button(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_MAIN).setComponent(app.component).addCategory(Intent.CATEGORY_LAUNCHER))
                }.onFailure { Toast.makeText(context, "Impossible de lancer " + app.label, Toast.LENGTH_SHORT).show() }
            }, modifier = Modifier.width(124.dp).onFocusChanged { focused = it.isFocused }
                .border(if (focused) 2.dp else 1.dp, Color(0xFF72D7FF).copy(alpha = if (focused) 1f else 0.35f), RoundedCornerShape(14.dp))) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(44.dp))
                    else Text(app.label.take(2).uppercase(), style = MaterialTheme.typography.titleLarge)
                    Text(app.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item { AuroraShortcutTile("Toutes les apps", "Ouvrir la grille", Color(0xFF72D7FF), onApps) }
    }
}

@Composable
private fun AuroraShortcutBand(title: String, subtitle: String, accent: Color, onOpen: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth()
        .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.18f), Color(0xFF101A35).copy(alpha = 0.85f))), shape)
        .border(1.dp, accent.copy(alpha = 0.45f), shape)
        .padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = accent)
            }
            Button(onClick = onOpen) { Text("Explorer") }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp), content = content)
    }
}

@Composable
private fun AuroraShortcutTile(title: String, subtitle: String, accent: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Button(onClick = onClick, modifier = Modifier.width(190.dp).onFocusChanged { focused = it.isFocused }
        .border(if (focused) 2.dp else 1.dp, accent.copy(alpha = if (focused) 1f else 0.45f), RoundedCornerShape(14.dp))) {
        Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.22f), Color.Transparent)), RoundedCornerShape(10.dp)).padding(8.dp)) {
            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                val radius = size.height * 0.40f
                drawCircle(accent.copy(alpha = 0.24f), radius * 2f, Offset(size.width * 0.85f, center.y))
                drawCircle(accent, radius, Offset(size.width * 0.85f, center.y), style = Stroke(1.5.dp.toPx()))
                drawLine(accent, Offset(0f, center.y), Offset(size.width * 0.58f, center.y), 1.dp.toPx())
                drawCircle(accent, 2.dp.toPx(), Offset(size.width * 0.58f, center.y))
            }
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AuroraClairePanel(state: Int, animate: Boolean, lightweight: Boolean, modifier: Modifier = Modifier, panelHeight: Int = 210) {
    val brand = LocalBrand.current
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.height(panelHeight.dp)
        .background(Brush.verticalGradient(listOf(Color(0xFF182B58).copy(alpha = 0.75f), Color(0xFF0B142D).copy(alpha = 0.9f))), shape)
        .border(1.dp, Color(0xFF83B9FF).copy(alpha = 0.45f), shape)
        .padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        ClaireOrb(state, animate, !lightweight, lightweight, if (panelHeight < 150) 48 else 110)
        Text("Claire", color = Color(0xFF80E7FF), style = MaterialTheme.typography.titleMedium)
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            for (i in 0 until 40) {
                val x = size.width * i / 40f
                val wave = sin(i * 0.48f) * sin(i * PI.toFloat() / 40f)
                drawLine(Color(0xFF75B9FF).copy(alpha = 0.60f), Offset(x, center.y - wave * size.height * 0.35f), Offset(x + size.width / 40f, center.y + wave * size.height * 0.35f), 1.dp.toPx())
            }
        }
        Text("Bienvenue", color = Color.White, style = MaterialTheme.typography.labelMedium)
        Text("Assistant non connecté", color = brand.onSurfaceMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SelectionPreview(entry: MediaEntry, compact: Boolean, horizontalInset: Int = if (compact) 16 else 40, heroHeight: Int = if (compact) 64 else 210) {
    val brand = LocalBrand.current
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = horizontalInset.dp)
            .height(heroHeight.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(brand.surface, brand.primary.copy(alpha = 0.18f))))
            .border(1.dp, Brush.horizontalGradient(listOf(Color(0xFF78DFFF).copy(alpha = 0.70f), Color(0xFFA48AFF).copy(alpha = 0.45f))), shape)
    ) {
        MediaHeroArtwork(entry.posterUrl ?: entry.logoUrl, Modifier.align(Alignment.CenterEnd).fillMaxWidth(if (compact) 0.40f else 0.68f).height(if (compact) 64.dp else 180.dp))
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(brand.background, brand.background.copy(alpha = 0.92f), brand.background.copy(alpha = 0.12f)))))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(if (compact) 0.85f else 0.65f).padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val type = if (entry.type == ContentType.LIVE) "En direct" else "À la demande"
            Text("$type · ${entry.category}", style = MaterialTheme.typography.labelMedium, color = brand.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.title, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!compact && heroHeight >= 150) {
                entry.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.80f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text("OK · Lire   •   Appui long · Favoris", style = MaterialTheme.typography.labelMedium, color = brand.primary)
            }
        }
    }
}

private val PERFORMANCE_MODES = listOf("Ultra léger", "Équilibré", "Ultra graphique", "Intelligent", "Personnalisé")
private val CLAIRE_STATES = listOf("Repos", "Écoute", "Réflexion", "Conversation", "Succès", "Alerte", "Erreur", "Privé")
private val CLAIRE_COLORS = listOf(0xFF3675FF, 0xFF00DFFF, 0xFFA855F7, 0xFFFFFFFF, 0xFF22C55E, 0xFFFF9900, 0xFFFF304F, 0xFF8492A6)

/** Prévisualisation locale des états, sans simuler une connexion IA ou microphone. */
@Composable
private fun ClaireOrb(state: Int, animate: Boolean, enhanced: Boolean, lightweight: Boolean, diameter: Int = 80) {
    val target = Color(CLAIRE_COLORS[state])
    var color by remember { mutableStateOf(target) }
    var phase by remember { mutableStateOf(0f) }
    LaunchedEffect(animate, state, enhanced, lightweight) {
        if (!animate || state == 7) {
            color = target
            phase = 0f
        } else {
            val startColor = color
            val start = SystemClock.elapsedRealtime()
            val interval = when { lightweight -> 100L; enhanced -> 33L; else -> 66L }
            val period = when (state) {
                1, 3 -> 2200f
                2 -> 3000f
                4, 5, 6 -> 2400f
                else -> 5200f
            }
            while (true) {
                val elapsed = SystemClock.elapsedRealtime() - start
                color = lerp(startColor, target, (elapsed / 400f).coerceIn(0f, 1f))
                phase = (elapsed % period.toLong()) / period * 2f * PI.toFloat()
                delay(interval)
            }
        }
    }
    Canvas(Modifier.size(diameter.dp)) {
        val radius = size.minDimension / 2f
        val wave = if (animate && state != 7) sin(phase) else 0f
        val pulse = 0.72f + 0.045f * wave
        drawCircle(
            brush = Brush.radialGradient(listOf(color.copy(alpha = 0.55f + 0.10f * wave), Color.Transparent), center = center, radius = radius),
        )
        drawCircle(color, radius * pulse, style = Stroke(width = 1.5.dp.toPx()))
        drawCircle(color.copy(alpha = 0.35f), radius * (0.90f + 0.025f * wave), style = Stroke(width = 1.dp.toPx()))
        rotate(if (animate && state != 7) phase * 180f / PI.toFloat() else 0f) {
            drawOval(color.copy(alpha = 0.7f), topLeft = Offset(center.x - radius * 0.72f, center.y - radius * 0.27f),
                size = Size(radius * 1.44f, radius * 0.54f), style = Stroke(width = 1.dp.toPx()))
        }
        drawCircle(brush = Brush.radialGradient(listOf(Color.White, color, color.copy(alpha = 0.12f)), center = center, radius = radius * 0.43f), radius = radius * 0.43f)
        if (!lightweight) {
            val orbTint = if (state == 0) Color(0xFFB49CFF) else color
            rotate(if (animate && state != 7) -phase * 40f else -25f) {
                repeat(3) { index ->
                    val width = radius * (1.12f + index * 0.12f)
                    val height = radius * (0.32f + index * 0.13f)
                    drawOval(Brush.horizontalGradient(listOf(Color.Transparent, orbTint.copy(alpha = 0.80f), Color.White.copy(alpha = 0.65f), Color.Transparent)),
                        topLeft = Offset(center.x - width / 2f, center.y - height / 2f),
                        size = Size(width, height), style = Stroke((1.1f + index * 0.25f).dp.toPx()))
                }
            }
            repeat(24) { i ->
                val angle = i * PI.toFloat() / 12f
                val inner = radius * if (i % 6 == 0) 0.82f else 0.88f
                val outer = radius * 0.96f
                val direction = Offset(kotlin.math.cos(angle), sin(angle))
                drawLine(color.copy(alpha = if (i % 6 == 0) 0.85f else 0.32f), center + direction * inner, center + direction * outer, strokeWidth = 1.dp.toPx())
            }
        }
        if (enhanced && animate && state != 7) {
            repeat(6) { i ->
                val angle = phase + i * PI.toFloat() / 3
                drawCircle(color, 1.5.dp.toPx(), Offset(center.x + radius * 0.8f * kotlin.math.cos(angle), center.y + radius * 0.8f * sin(angle)))
            }
        }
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


private data class LaunchableApp(val label: String, val component: ComponentName)

@Composable
private fun InstalledAppsPanel(onClose: () -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    val prefs = remember(context) { context.getSharedPreferences("clairine_apps", Context.MODE_PRIVATE) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var editFavorites by rememberSaveable { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<LaunchableApp>?>(null) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(refresh) {
        apps = withContext(Dispatchers.IO) {
            listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
                .flatMap { category -> pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0) }
                .filter { it.activityInfo.packageName != context.packageName && it.activityInfo.exported }
                .distinctBy { it.activityInfo.packageName }
                .map { LaunchableApp(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
                .sortedBy { it.label.lowercase() }
        }
    }
    val brand = LocalBrand.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val compact = maxWidth < 800.dp
    val inset = if (compact) 16.dp else 40.dp
    val columns = if (compact) 3 else 5
    Column(Modifier.fillMaxSize().padding(horizontal = inset, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Mes applications", style = MaterialTheme.typography.titleLarge, color = brand.primary)
        }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Button(onClick = { favoritesOnly = !favoritesOnly; editFavorites = false }) { Text(if (favoritesOnly) "Toutes" else "Favoris") } }
                item { Button(onClick = { editFavorites = !editFavorites; favoritesOnly = false }) { Text(if (editFavorites) "Terminer" else "Modifier") } }
                item { Button(onClick = { refresh++ }) { Text("Actualiser") } }
                item { Button(onClick = onClose) { Text("Retour") } }
            }
        if (editFavorites) Text("Sélectionnez une application pour ajouter ou retirer son favori.")
        val current = apps?.filter { !favoritesOnly || it.component.packageName in favorites }
            ?.sortedWith(compareByDescending<LaunchableApp> { it.component.packageName in favorites }.thenBy { it.label.lowercase() })
        if (current == null) {
            Text("Recherche des applications…")
        } else if (current.isEmpty()) {
            Text(if (favoritesOnly) "Aucun favori. Utilisez Modifier pour en ajouter." else "Aucune application accessible.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(current.chunked(columns)) { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        group.forEach { app ->
                            androidx.compose.runtime.key(app.component) {
                            var focused by remember { mutableStateOf(false) }
                            Button(onClick = {
                                if (editFavorites) {
                                    val id = app.component.packageName
                                    favorites = if (id in favorites) favorites - id else favorites + id
                                    prefs.edit().putStringSet("favorites", favorites).apply()
                                } else {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_MAIN).setComponent(app.component).addCategory(Intent.CATEGORY_LAUNCHER))
                                    }.onFailure { Toast.makeText(context, "Impossible de lancer " + app.label, Toast.LENGTH_SHORT).show() }
                                }
                            }, modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }
                                .border(if (focused) 2.dp else 1.dp, brand.primary.copy(alpha = if (focused) 1f else 0.25f), RoundedCornerShape(14.dp))) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 4.dp else 12.dp)) {
                                    val icon = remember(app.component) {
                                        runCatching {
                                            val drawable = pm.getActivityIcon(app.component)
                                            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                                            drawable.setBounds(0, 0, 96, 96)
                                            drawable.draw(android.graphics.Canvas(bitmap))
                                            bitmap.asImageBitmap()
                                        }.getOrNull()
                                    }
                                    if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(if (compact) 40.dp else 64.dp))
                                    Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (app.component.packageName in favorites) "★ Favori" else if (editFavorites) "+ Favori" else "Ouvrir", style = MaterialTheme.typography.labelSmall, color = brand.primary)
                                }
                            }
                            }
                        }
                        repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    }
}


private data class GamingService(val name: String, val url: String?, val packages: List<String>, val note: String)

@Composable
private fun GamingHub(onOpenWeb: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    val services = remember {
        listOf(
            GamingService("Xbox Cloud Gaming", "https://www.xbox.com/play", listOf("com.microsoft.xboxcloudgaming", "com.gamepass"), "Application compatible ou navigateur"),
            GamingService("GeForce NOW", "https://play.geforcenow.com/", listOf("com.nvidia.geforcenow"), "Application compatible ou navigateur"),
            GamingService("Amazon Luna", "https://luna.amazon.com/", listOf("com.amazon.luna"), "Application compatible ou navigateur"),
            GamingService("Steam Link", null, listOf("com.valvesoftware.steamlink"), "Application Steam Link requise")
        )
    }
    val brand = LocalBrand.current
    val accents = listOf(Color(0xFF49C66D), Color(0xFF9EDB28), Color(0xFFB18AFF), Color(0xFF70C5FF))
    var selected by remember { mutableStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 800.dp || maxHeight < 300.dp
        Column(Modifier.fillMaxSize().padding(horizontal = if (compact) 16.dp else 40.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("GAMING HUB", style = MaterialTheme.typography.titleLarge, color = accents[selected])
                    Text("Cloud gaming · Services externes", style = MaterialTheme.typography.labelSmall, color = brand.onSurfaceMuted)
                }
                Button(onClick = onClose) { Text("Retour") }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                items(services.size) { index ->
                    val service = services[index]
                    val accent = accents[index]
                    var focused by remember { mutableStateOf(false) }
                    Button(onClick = {
                        val launch = service.packages.firstNotNullOfOrNull { pkg ->
                            pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
                        }
                        val intent = launch?.apply { flags = 0 }
                        if (intent == null && service.url != null) {
                            onOpenWeb(service.url)
                        } else if (intent == null) {
                            Toast.makeText(context, "Installez " + service.name + " sur un appareil compatible.", Toast.LENGTH_LONG).show()
                        } else {
                            runCatching { context.startActivity(intent) }.onFailure {
                                Toast.makeText(context, "Aucune application compatible disponible.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }, modifier = Modifier.width(if (compact) 152.dp else 220.dp)
                        .onFocusChanged { focused = it.isFocused; if (it.isFocused) selected = index }
                        .border(if (focused) 2.dp else 1.dp, accent.copy(alpha = if (focused) 1f else 0.4f), RoundedCornerShape(16.dp))) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Canvas(Modifier.fillMaxWidth().height(if (compact) 40.dp else 90.dp)) {
                                val radius = size.minDimension * 0.45f
                                drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent), center = center, radius = radius * 2f), radius = radius * 2f)
                                drawCircle(accent, radius, style = Stroke(1.5.dp.toPx()))
                                drawCircle(accent.copy(alpha = 0.35f), radius * 0.76f, style = Stroke(1.dp.toPx()))
                                drawLine(accent, center + Offset(-radius*.48f,0f), center + Offset(-radius*.08f,0f), 2.dp.toPx())
                                drawLine(accent, center + Offset(-radius*.28f,-radius*.2f), center + Offset(-radius*.28f,radius*.2f), 2.dp.toPx())
                                drawCircle(accent, radius*.10f, center + Offset(radius*.30f,-radius*.12f))
                                drawCircle(accent, radius*.10f, center + Offset(radius*.48f,radius*.10f))
                            }
                            Text(service.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (service.url != null) "CLOUD" else "STREAMING LOCAL", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            Text(services[selected].name + " · " + services[selected].note, style = MaterialTheme.typography.bodyMedium, color = accents[selected])
            Text("Compte, manette et appareil compatibles requis.", style = MaterialTheme.typography.labelSmall, color = brand.onSurfaceMuted)
        }
    }
}

/** Navigateur expérimental : la compatibilité des services reste à tester sur Fire OS. */
@Composable
private fun GamingBrowser(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var cursorMode by rememberSaveable { mutableStateOf(false) }
    var cursorX by remember { mutableStateOf(0.5f) }
    var cursorY by remember { mutableStateOf(0.5f) }
    val toolbarFocus = remember { FocusRequester() }
    val web = remember(url) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptCookie(true)
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            isFocusable = true
            isFocusableInTouchMode = true
            loadUrl(url)
        }
    }
    DisposableEffect(web) {
        onDispose {
            CookieManager.getInstance().flush()
            web.stopLoading()
            web.destroy()
        }
    }
    LaunchedEffect(fullscreen, cursorMode) {
        if (!fullscreen && !cursorMode) {
            withFrameNanos { }
            runCatching { toolbarFocus.requestFocus() }
        }
    }
    DisposableEffect(web, fullscreen, cursorMode) {
        web.setOnKeyListener { _, key, event ->
            if (key == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                if (cursorMode || fullscreen) {
                    cursorMode = false
                    fullscreen = false
                } else {
                    runCatching { toolbarFocus.requestFocus() }
                }
                true
            } else if (key == android.view.KeyEvent.KEYCODE_BACK) {
                true
            } else if (cursorMode && key in listOf(
                android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER
            )) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                    val dx = 24f / web.width.coerceAtLeast(1)
                    val dy = 24f / web.height.coerceAtLeast(1)
                    when (key) {
                        android.view.KeyEvent.KEYCODE_DPAD_LEFT -> cursorX = (cursorX - dx).coerceIn(0.01f, 0.99f)
                        android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> cursorX = (cursorX + dx).coerceIn(0.01f, 0.99f)
                        android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                            if (cursorY <= 0.06f) web.scrollBy(0, -72)
                            cursorY = (cursorY - dy).coerceIn(0.01f, 0.99f)
                        }
                        android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (cursorY >= 0.94f) web.scrollBy(0, 72)
                            cursorY = (cursorY + dy).coerceIn(0.01f, 0.99f)
                        }
                        else -> if (event.repeatCount == 0) {
                            val now = SystemClock.uptimeMillis()
                            for (action in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
                                val touch = android.view.MotionEvent.obtain(now, SystemClock.uptimeMillis(), action, cursorX * web.width, cursorY * web.height, 0)
                                web.dispatchTouchEvent(touch)
                                touch.recycle()
                            }
                        }
                    }
                }
                true
            } else false
        }
        val activity = context as? android.app.Activity
        val decor = activity?.window?.decorView
        val previous = decor?.systemUiVisibility ?: 0
        if (fullscreen) decor?.systemUiVisibility = previous or 5894
        if (fullscreen || cursorMode) web.requestFocus()
        onDispose { web.setOnKeyListener(null); decor?.systemUiVisibility = previous }
    }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        if (!fullscreen) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onClose, modifier = Modifier.focusRequester(toolbarFocus)) { Text("Gaming Hub") }
            Button(onClick = { cursorMode = true; web.requestFocus() }) { Text("Curseur") }
            Button(onClick = { fullscreen = true }) { Text("Plein écran") }
            Button(onClick = { web.reload() }) { Text("Actualiser") }
            Button(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(web.url ?: url))) }
                    .onFailure { Toast.makeText(context, "Navigateur indisponible", Toast.LENGTH_SHORT).show() }
            }) { Text("Navigateur externe") }
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
            if (cursorMode) Canvas(Modifier.fillMaxSize()) {
                val point = Offset(size.width * cursorX, size.height * cursorY)
                drawCircle(Color.Black, 10.dp.toPx(), point)
                drawCircle(Color.White, 7.dp.toPx(), point)
                drawCircle(Color.Cyan, 3.dp.toPx(), point)
            }
        }
    }
}
