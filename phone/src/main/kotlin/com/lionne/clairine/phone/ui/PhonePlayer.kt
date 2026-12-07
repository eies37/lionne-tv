package com.lionne.clairine.phone.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.PlayerView
import com.lionne.tv.core.data.NowNext
import com.lionne.tv.core.data.PlaybackPositionStore
import com.lionne.tv.core.data.ResumePolicy
import com.lionne.tv.core.data.TimeFormat
import com.lionne.tv.core.data.Zapping
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.model.ContentType
import com.lionne.tv.core.model.MediaEntry
import com.lionne.tv.core.playback.LionnePlayer
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Lecteur plein écran au doigt (même moteur que la TV : [LionnePlayer]).
 * - Un appui affiche ou masque les commandes.
 * - Vidéo à la demande : double appui à gauche / à droite pour reculer / avancer de 10 s, barre de progression.
 * - Direct : glisser vers le haut ou le bas pour changer de chaîne, boutons chaîne précédente / suivante.
 * Sur téléphone, la vidéo passe en paysage ; la position des vidéos est reprise comme sur la TV.
 */
@Composable
fun PhonePlayer(
    entry: MediaEntry,
    liveChannels: List<MediaEntry>,
    positions: PlaybackPositionStore,
    nowNext: (MediaEntry) -> NowNext?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lionnePlayer = remember { LionnePlayer(context) }
    var current by remember { mutableStateOf(entry) }
    var error by remember { mutableStateOf<String?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(-1L) }
    var playing by remember { mutableStateOf(true) }
    val latest by rememberUpdatedState(current)
    val isPhone = LocalConfiguration.current.smallestScreenWidthDp < TABLET_DP
    val zapThreshold = with(LocalDensity.current) { ZAP_DISTANCE.toPx() }

    fun saveVodPosition() {
        val item = latest
        if (item.type != ContentType.VOD) return
        val toStore = ResumePolicy.positionToStore(lionnePlayer.positionMs, lionnePlayer.durationMs)
        if (toStore == null) positions.clear(item.id) else positions.save(item.id, toStore)
    }

    fun zap(step: Int) {
        if (current.type != ContentType.LIVE) return
        Zapping.move(liveChannels, current.id, step)?.let { current = it }
    }

    fun seekBy(deltaMs: Long) {
        lionnePlayer.seekBy(deltaMs)
        interaction++
    }

    DisposableEffect(Unit) {
        val listener = lionnePlayer.onError { message -> error = message }
        onDispose {
            lionnePlayer.exoPlayer.removeListener(listener)
            saveVodPosition()
            lionnePlayer.release()
        }
    }

    // Plein écran : barres du système masquées, paysage sur téléphone. Tout est rétabli en sortant.
    DisposableEffect(isPhone) {
        val activity = context.findActivity()
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (isPhone) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = previousOrientation
        }
    }

    LaunchedEffect(current.id) {
        // Journal lu par le test sur émulateur (.github/scripts/smoke-phone.sh).
        Log.i(LOG_TAG, "lecture : ${current.id}")
        error = null
        val start = if (current.type == ContentType.VOD) positions.get(current.id) else 0L
        lionnePlayer.play(current, start)
        interaction++
    }

    // Les commandes se masquent seules après quelques secondes sans geste.
    LaunchedEffect(interaction, controlsVisible) {
        if (!controlsVisible) return@LaunchedEffect
        delay(CONTROLS_TIMEOUT_MS)
        if (lionnePlayer.exoPlayer.isPlaying) controlsVisible = false
    }

    // Position et état de lecture, rafraîchis tant que les commandes sont affichées.
    LaunchedEffect(controlsVisible, current.id) {
        while (controlsVisible) {
            positionMs = lionnePlayer.positionMs
            durationMs = lionnePlayer.durationMs
            playing = lionnePlayer.exoPlayer.playWhenReady
            delay(PROGRESS_REFRESH_MS)
        }
    }

    BackHandler {
        saveVodPosition()
        onBack()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = lionnePlayer.exoPlayer
                    useController = false
                    keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Gestes sur la vidéo.
        Box(
            Modifier.fillMaxSize()
                .pointerInput(current.type) {
                    detectTapGestures(
                        onTap = {
                            controlsVisible = !controlsVisible
                            interaction++
                        },
                        onDoubleTap = { offset ->
                            if (current.type == ContentType.VOD) {
                                seekBy(if (offset.x < size.width / 2f) -SEEK_STEP_MS else SEEK_STEP_MS)
                                controlsVisible = true
                            }
                        },
                    )
                }
                .pointerInput(current.type, liveChannels.size) {
                    if (current.type != ContentType.LIVE || liveChannels.size < 2) return@pointerInput
                    var dragged = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = {
                            if (abs(dragged) > zapThreshold) zap(if (dragged < 0f) +1 else -1)
                            dragged = 0f
                        },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            dragged += amount
                        },
                    )
                },
        )

        val message = error
        if (controlsVisible || message != null) {
            Controls(
                entry = current,
                guide = remember(current.id, interaction) { nowNext(current) },
                positionMs = positionMs,
                durationMs = durationMs,
                playing = playing,
                error = message,
                canZap = current.type == ContentType.LIVE && liveChannels.size > 1,
                onBack = {
                    saveVodPosition()
                    onBack()
                },
                onTogglePlay = {
                    lionnePlayer.togglePlayPause()
                    playing = lionnePlayer.exoPlayer.playWhenReady
                    interaction++
                },
                onSeekBy = ::seekBy,
                onSeekTo = { fraction ->
                    if (durationMs > 0) {
                        lionnePlayer.exoPlayer.seekTo((durationMs * fraction).toLong())
                        positionMs = (durationMs * fraction).toLong()
                    }
                    interaction++
                },
                onZap = { step ->
                    zap(step)
                    interaction++
                },
            )
        }
    }
}

@Composable
private fun Controls(
    entry: MediaEntry,
    guide: NowNext?,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    error: String?,
    canZap: Boolean,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Float) -> Unit,
    onZap: (Int) -> Unit,
) {
    val live = entry.type == ContentType.LIVE
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        // Haut : retour, titre, émission en cours.
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlyphButton(Glyph.Back, "Retour", onBack)
            Column(Modifier.weight(1f)) {
                PText(
                    if (live) "EN DIRECT · ${entry.category}" else entry.category,
                    size = 12.sp,
                    color = ClairineColors.Cyan,
                    weight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                PText(entry.title, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
                guide?.now?.let { now ->
                    PText("Maintenant · ${hhmm(now.startMs)}–${hhmm(now.endMs)} · ${now.title}", size = 13.sp, maxLines = 1)
                }
                guide?.next?.let { next ->
                    PText("Ensuite · ${hhmm(next.startMs)} · ${next.title}", size = 12.sp, color = ClairineColors.TextMuted, maxLines = 1)
                }
            }
        }

        // Centre : chaîne précédente / reculer, lecture-pause, chaîne suivante / avancer.
        Row(
            Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (live) {
                if (canZap) GlyphButton(Glyph.Prev, "Chaîne précédente", { onZap(-1) }, size = 56.dp)
            } else {
                GlyphButton(Glyph.Rewind, "Reculer de 10 secondes", { onSeekBy(-SEEK_STEP_MS) }, size = 56.dp)
            }
            GlyphButton(
                if (playing) Glyph.Pause else Glyph.Play,
                if (playing) "Pause" else "Lecture",
                onTogglePlay,
                size = 72.dp,
                tint = ClairineColors.Cyan,
            )
            if (live) {
                if (canZap) GlyphButton(Glyph.Next, "Chaîne suivante", { onZap(+1) }, size = 56.dp)
            } else {
                GlyphButton(Glyph.Forward, "Avancer de 10 secondes", { onSeekBy(SEEK_STEP_MS) }, size = 56.dp)
            }
        }

        // Bas : progression (vidéo) ou aide (direct), erreurs.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (error != null) PText(error, size = 14.sp, color = ClairineColors.Ember)
            if (live) {
                if (canZap) PText("Glisse vers le haut ou le bas pour changer de chaîne", size = 12.sp, color = ClairineColors.TextMuted)
            } else {
                val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                SeekBar(fraction, onSeekTo)
                Row {
                    PText(TimeFormat.format(positionMs), size = 13.sp)
                    PText(" / " + (durationMs.takeIf { it > 0 }?.let(TimeFormat::format) ?: "--:--"), size = 13.sp, color = ClairineColors.TextMuted)
                    if (!playing) PText(" · En pause", size = 13.sp, color = ClairineColors.TextMuted)
                }
            }
        }
    }
}

/** Barre de progression : toucher ou glisser pour se déplacer dans la vidéo. */
@Composable
private fun SeekBar(fraction: Float, onSeekTo: (Float) -> Unit) {
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val shown = if (dragFraction >= 0f) dragFraction else fraction
    Canvas(
        Modifier.fillMaxWidth().height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset -> onSeekTo((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> dragFraction = (offset.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        if (dragFraction >= 0f) onSeekTo(dragFraction)
                        dragFraction = -1f
                    },
                    onDragCancel = { dragFraction = -1f },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                )
            },
    ) {
        val y = size.height / 2f
        val track = 4.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), track)
        drawLine(ClairineColors.Cyan, Offset(0f, y), Offset(size.width * shown, y), track)
        drawCircle(Color.White, radius = 8.dp.toPx(), center = Offset(size.width * shown, y))
        drawCircle(ClairineColors.Cyan, radius = 4.dp.toPx(), center = Offset(size.width * shown, y))
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun hhmm(epochMs: Long): String = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(epochMs))

private const val LOG_TAG = "Clairine"
private const val TABLET_DP = 600
private const val SEEK_STEP_MS = 10_000L
private const val CONTROLS_TIMEOUT_MS = 3_500L
private const val PROGRESS_REFRESH_MS = 500L
private val ZAP_DISTANCE = 80.dp
