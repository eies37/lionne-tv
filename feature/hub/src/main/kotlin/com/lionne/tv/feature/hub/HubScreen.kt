package com.lionne.tv.feature.hub

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.speech.RecognizerIntent
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lionne.tv.core.designsystem.ClaireMood
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.ClairineIcon
import com.lionne.tv.core.designsystem.ClairineIconView
import com.lionne.tv.core.designsystem.HexRailButton
import com.lionne.tv.core.designsystem.HoloPanel
import com.lionne.tv.core.designsystem.SpaceBackground
import com.lionne.tv.core.designsystem.glowing
import com.lionne.tv.core.designsystem.holoGlass
import com.lionne.tv.core.model.MediaEntry
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** Dimensions de conception : l'interface est dessinée pour 960 × 540 dp puis mise à l'échelle de l'écran. */
private const val STAGE_WIDTH = 960f
private const val STAGE_HEIGHT = 540f

private enum class Zone { Rail, Orbit }

/**
 * Accueil Clairine V4 : menu hexagonal, panneau des catégories, orbite de cartes autour de Claire
 * et panneau d'information. Pilotage complet à la télécommande.
 *
 * @param launcherMode vrai quand Clairine est l'écran d'accueil de la TV : Retour ne quitte jamais.
 */
@Composable
fun HubScreen(
    viewModel: HubViewModel,
    onPlay: (MediaEntry) -> Unit,
    onOpenPlaylists: () -> Unit,
    launcherMode: Boolean,
    pairingPin: String = "",
    registerClaireHandler: (((String) -> String)?) -> Unit = {},
    modifier: Modifier = Modifier,
    onOpenWeb: (url: String, title: String) -> Unit = { _, _ -> },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // « Supprimer les animations » d'Android est aussi respecté.
    val systemAnimationsOff = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val animated = state.visual.animated && !systemAnimationsOff
    val appImages = remember(state.appImages) { state.appImages.mapValues { it.value.asImageBitmap() } }

    val orbitFocus = remember { FocusRequester() }
    val railFocus = remember { HubSection.entries.associateWith { FocusRequester() } }
    val claireRailFocus = remember { FocusRequester() }
    var zone by remember { mutableStateOf(if (viewModel.focusOnOrbit) Zone.Orbit else Zone.Rail) }
    var orbitFocused by remember { mutableStateOf(false) }
    val windowFocused = LocalWindowInfo.current.isWindowFocused

    /** Mémorise où est l'utilisateur (orbite ou menu) pour l'y ramener au retour du lecteur. */
    fun enter(newZone: Zone) {
        if (zone != newZone) Log.d(TAG, "focus : $newZone")
        zone = newZone
        viewModel.focusOnOrbit = newZone == Zone.Orbit
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshDevice() }

    fun handle(event: HubEvent?) {
        when (event) {
            null -> Unit
            is HubEvent.Play -> {
                Log.d(TAG, "lecture : ${event.entry.id}")
                onPlay(event.entry)
            }
            HubEvent.OpenPlaylists -> onOpenPlaylists()
            is HubEvent.OpenWeb -> {
                Log.d(TAG, "navigateur : ${event.url}")
                onOpenWeb(event.url, event.title)
            }
            else -> viewModel.runExternal(context, event)
        }
    }

    fun askClaire(request: String) {
        val outcome = viewModel.askClaire(request)
        if (outcome.closed) viewModel.focusOnOrbit = true
        handle(outcome.event)
    }

    DisposableEffect(viewModel) {
        registerClaireHandler { request ->
            askClaire(request)
            viewModel.state.value.claire.reply
        }
        onDispose { registerClaireHandler(null) }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.setListening(false)
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) askClaire(spoken)
    }

    fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Parle à Claire")
        try {
            viewModel.setListening(true)
            voice.launch(intent)
        } catch (e: ActivityNotFoundException) {
            viewModel.claireSays("La reconnaissance vocale n'est pas disponible sur cette TV. Écris ta demande.")
        }
    }

    // Retour depuis l'orbite : menu. Fondé sur le focus réel de l'orbite, pas sur une supposition.
    BackHandler(enabled = !state.claire.open && orbitFocused) {
        railFocus.getValue(state.section).requestFocus()
    }
    // En mode lanceur, Retour depuis le menu revient à l'orbite au lieu de quitter.
    BackHandler(enabled = !state.claire.open && !orbitFocused && launcherMode) {
        orbitFocus.requestFocus()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ClairineColors.SpaceDeep)
            .onPreviewKeyEvent { event ->
                // Claire : touche Menu (≡) de la télécommande Fire TV, ou Recherche sur Android TV.
                if (event.key == Key.Menu || event.key == Key.Search || event.key == Key.VoiceAssist) {
                    if (event.type == KeyEventType.KeyUp && !state.claire.open) viewModel.openClaire()
                    true
                } else {
                    false
                }
            },
    ) {
        val density = LocalDensity.current
        val scale = min(maxWidth.value / STAGE_WIDTH, maxHeight.value / STAGE_HEIGHT)
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            Box(Modifier.fillMaxSize()) {
                SpaceBackground(Modifier.fillMaxSize(), animated = animated, lite = state.visual.lite)
                Column(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 18.dp)) {
                    TopBar(state, pairingPin)
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.onPreviewKeyEvent { event ->
                                if (event.key == Key.DirectionRight && event.type == KeyEventType.KeyDown) {
                                    orbitFocus.requestFocus()
                                    true
                                } else {
                                    false
                                }
                            },
                        ) {
                            HubSection.entries.forEach { section ->
                                HexRailButton(
                                    icon = section.icon,
                                    label = section.title,
                                    active = state.section == section,
                                    onClick = {
                                        viewModel.selectSection(section)
                                        orbitFocus.requestFocus()
                                    },
                                    modifier = Modifier
                                        .focusRequester(railFocus.getValue(section))
                                        .onFocusChanged {
                                            if (it.isFocused) {
                                                enter(Zone.Rail)
                                                viewModel.selectSection(section)
                                            }
                                        },
                                )
                            }
                            HexRailButton(
                                icon = ClairineIcon.Claire,
                                label = "Claire",
                                active = state.claire.open,
                                onClick = viewModel::openClaire,
                                modifier = Modifier
                                    .focusRequester(claireRailFocus)
                                    .onFocusChanged { if (it.isFocused) enter(Zone.Rail) },
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        SectionPanel(state, Modifier.width(160.dp).fillMaxHeight(0.89f))
                        OrbitCarousel(
                            group = state.group,
                            position = state.position,
                            appImages = appImages,
                            animated = animated,
                            focused = orbitFocused,
                            mood = when {
                                state.claire.listening -> ClaireMood.Listening
                                else -> state.clairePreview ?: ClaireMood.Idle
                            },
                            enhanced = state.visual.enhanced,
                            focusRequester = orbitFocus,
                            onFocusChanged = { focused ->
                                orbitFocused = focused
                                if (focused) enter(Zone.Orbit)
                            },
                            onMove = viewModel::move,
                            onChangeGroup = viewModel::changeGroup,
                            onActivate = {
                                Log.d(TAG, "OK : ${it.key}")
                                handle(viewModel.activate(it))
                            },
                            onLongPress = viewModel::toggleFavorite,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        InfoPanel(state, animated, Modifier.width(226.dp).fillMaxHeight(0.89f))
                    }
                    HintBar(zone)
                }
                state.notice?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 50.dp)
                            .holoGlass(RoundedCornerShape(14.dp), emphasis = 0.6f)
                            .background(ClairineColors.SpaceMid.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
                if (state.claire.open) {
                    ClairePanel(
                        state = state.claire,
                        animated = animated,
                        voiceAvailable = state.voiceAvailable,
                        onSubmit = { askClaire(it) },
                        onVoice = { startVoice() },
                        onResult = { item ->
                            viewModel.closeClaire()
                            viewModel.focusOnOrbit = true
                            handle(viewModel.activate(item))
                        },
                        onClose = viewModel::closeClaire,
                    )
                }
            }
        }
    }

    LaunchedEffect(state.noticeId) {
        if (state.notice != null) {
            delay(NOTICE_MILLIS)
            viewModel.clearNotice(state.noticeId)
        }
    }

    // Focus initial, retour du lecteur ou de Claire : orbite, ou menu si on y était.
    // On insiste jusqu'à ce que le focus soit stable : au démarrage, la fenêtre peut ne le recevoir
    // qu'après les premières images, et Android le redonne alors au premier élément venu.
    LaunchedEffect(state.claire.open, windowFocused) {
        if (state.claire.open || !windowFocused) return@LaunchedEffect
        var stableFrames = 0
        repeat(FOCUS_GUARD_FRAMES) {
            withFrameNanos { }
            val wantOrbit = viewModel.focusOnOrbit
            val settled = if (wantOrbit) orbitFocused else zone == Zone.Rail
            if (settled) {
                if (++stableFrames >= STABLE_FRAMES) return@LaunchedEffect
            } else {
                stableFrames = 0
                runCatching { (if (wantOrbit) orbitFocus else railFocus.getValue(state.section)).requestFocus() }
            }
        }
    }
}

@Composable
private fun TopBar(state: HubUiState, pairingPin: String) {
    var clock by remember { mutableStateOf(currentTime()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_MILLIS)
            clock = currentTime()
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(46.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text(
                text = "Clairine TV",
                style = MaterialTheme.typography.titleLarge.glowing(),
                color = Color.White,
                letterSpacing = 2.sp,
            )
            Text(
                text = "V4.1 · POWERED BY CLAIRE",
                style = MaterialTheme.typography.labelSmall,
                color = ClairineColors.TextMuted,
                letterSpacing = 2.sp,
            )
        }
        Spacer(Modifier.weight(1f))
        if (state.failureCount > 0) {
            Text(
                text = if (state.failureCount == 1) "1 source indisponible" else "${state.failureCount} sources indisponibles",
                style = MaterialTheme.typography.labelMedium,
                color = ClairineColors.Ember,
            )
        }
        state.controllers.firstOrNull()?.let { pad ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClairineIconView(ClairineIcon.Gaming, color = ClairineColors.Cyan, modifier = Modifier.size(18.dp))
                Text(pad, style = MaterialTheme.typography.labelMedium, color = ClairineColors.TextMuted, maxLines = 1)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(7.dp).background(Color(0xFF8DFBD9), CircleShape))
            Text("CLAIRE", style = MaterialTheme.typography.labelSmall, color = ClairineColors.TextMuted, letterSpacing = 2.sp)
        }
        if (pairingPin.isNotBlank()) {
            Text("Mobile : $pairingPin", style = MaterialTheme.typography.labelSmall, color = ClairineColors.Cyan)
        }
        Text(clock, style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

@Composable
private fun SectionPanel(state: HubUiState, modifier: Modifier) {
    HoloPanel(modifier = modifier, padding = 13.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
            Text("ESPACE  /  NAVIGATION", style = MaterialTheme.typography.labelSmall, color = ClairineColors.Cyan, letterSpacing = 1.sp)
            Text(
                text = state.section.title,
                style = MaterialTheme.typography.titleLarge.glowing(),
                color = Color.White,
                maxLines = 2,
            )
            Spacer(Modifier.height(6.dp))
            state.groups.take(MAX_GROUPS_SHOWN).forEachIndexed { index, group ->
                val selected = index == state.groupIndex
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (selected) ClairineColors.Cyan.copy(alpha = 0.23f) else Color.Transparent,
                            RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Box(
                        Modifier
                            .size(if (selected) 8.dp else 5.dp)
                            .background(if (selected) ClairineColors.Ember else ClairineColors.Cyan.copy(alpha = 0.5f), CircleShape),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = group.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selected) Color.White else Color(0xFFBFD5E9),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = group.items.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) ClairineColors.Cyan else ClairineColors.TextMuted,
                    )
                }
            }
            if (state.groups.size > MAX_GROUPS_SHOWN) {
                Text(
                    "+ ${state.groups.size - MAX_GROUPS_SHOWN} catégories",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClairineColors.TextMuted,
                )
            }
            Spacer(Modifier.weight(1f))
            if (state.groups.size > 1) {
                Text("▲ ▼  changer de catégorie", style = MaterialTheme.typography.labelSmall, color = ClairineColors.TextMuted)
            }
        }
    }
}

@Composable
private fun InfoPanel(state: HubUiState, animated: Boolean, modifier: Modifier) {
    HoloPanel(modifier = modifier, padding = 15.dp) {
        Crossfade(
            targetState = state.selectedItem,
            animationSpec = if (animated) tween(220) else snap(),
            label = "Information",
        ) { item ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                if (item == null) {
                    Text(
                        text = state.group?.emptyMessage ?: "Chargement…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClairineColors.TextMuted,
                    )
                    return@Column
                }
                Text(
                    text = item.kicker.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = ClairineColors.Cyan,
                    letterSpacing = 1.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineMedium.glowing(radius = 12f),
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                item.detail?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = ClairineColors.Ember, maxLines = 2)
                }
                item.description?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFE0EEFC),
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (item.action != HubAction.None) {
                    Text("ACTION DISPONIBLE", style = MaterialTheme.typography.labelSmall, color = ClairineColors.Cyan, letterSpacing = 1.sp)
                    KeyHint("OK", item.actionLabel)
                }
                if (item.action is HubAction.Play) {
                    KeyHint("OK long", if (item.isFavorite) "Retirer des favoris" else "Ajouter aux favoris")
                }
            }
        }
    }
}

@Composable
private fun HintBar(zone: Zone) {
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (zone == Zone.Orbit) {
            KeyHint("◀ ▶", "Parcourir")
            KeyHint("▲ ▼", "Catégorie")
            KeyHint("OK", "Ouvrir")
            KeyHint("Retour", "Menu")
        } else {
            KeyHint("▲ ▼", "Espaces")
            KeyHint("▶", "Entrer")
            KeyHint("OK", "Choisir")
        }
        KeyHint("≡", "Claire")
    }
}

@Composable
private fun KeyHint(key: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = key,
            style = MaterialTheme.typography.labelSmall,
            color = ClairineColors.SpaceDeep,
            modifier = Modifier
                .background(ClairineColors.Cyan.copy(alpha = 0.85f), RoundedCornerShape(5.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = ClairineColors.TextMuted)
    }
}

private fun currentTime(): String = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date())

private const val TAG = "Clairine"
private const val FOCUS_GUARD_FRAMES = 180
private const val STABLE_FRAMES = 10
private const val MAX_GROUPS_SHOWN = 7
private const val NOTICE_MILLIS = 4_000L
private const val CLOCK_TICK_MILLIS = 5_000L
