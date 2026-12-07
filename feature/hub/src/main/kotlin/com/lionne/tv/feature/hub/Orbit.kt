package com.lionne.tv.feature.hub

import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lionne.tv.core.designsystem.ClaireMood
import com.lionne.tv.core.designsystem.ClaireOrb
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.HexMediaTile
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Suivi de l'appui sur OK, pour distinguer l'appui court de l'appui long. */
private class PressTracker {
    var pressed = false
    var longFired = false
}

/**
 * Orbite de cartes hexagonales autour de la sphère de Claire.
 * Un seul élément focalisable : ◀ ▶ tournent l'anneau, ▲ ▼ changent de catégorie,
 * OK valide la carte de devant, un appui long l'ajoute aux favoris.
 */
@Composable
internal fun OrbitCarousel(
    group: HubGroup?,
    position: Int,
    appImages: Map<String, ImageBitmap>,
    animated: Boolean,
    focused: Boolean,
    mood: ClaireMood,
    enhanced: Boolean,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onMove: (Int) -> Unit,
    onChangeGroup: (Int) -> Unit,
    onActivate: (HubItem) -> Unit,
    onLongPress: (HubItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = group?.items.orEmpty()
    val count = items.size
    val selected = circularIndex(position, count)
    val rotation by animateFloatAsState(
        targetValue = position.toFloat(),
        animationSpec = if (animated) spring(dampingRatio = 0.8f, stiffness = 220f) else snap(),
        label = "Orbite",
    )
    val tracker = remember { PressTracker() }
    // Le gestionnaire de touches est conservé d'une composition à l'autre : il doit toujours lire
    // la carte et les actions à jour (sinon il garde la liste vide du chargement).
    val currentItem by rememberUpdatedState(items.getOrNull(selected))
    val activate by rememberUpdatedState(onActivate)
    val longPress by rememberUpdatedState(onLongPress)
    val move by rememberUpdatedState(onMove)
    val changeGroup by rememberUpdatedState(onChangeGroup)

    fun handleKey(event: KeyEvent): Boolean {
        val item = currentItem
        if (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter) {
            Log.d("Clairine", "orbite : OK ${event.type} (répétition ${event.nativeKeyEvent.repeatCount})")
            when (event.type) {
                KeyEventType.KeyDown -> if (event.nativeKeyEvent.repeatCount == 0) {
                    tracker.pressed = true
                    tracker.longFired = false
                } else if (tracker.pressed && !tracker.longFired) {
                    tracker.longFired = true
                    item?.let(longPress)
                }
                KeyEventType.KeyUp -> {
                    if (tracker.pressed && !tracker.longFired) item?.let(activate)
                    tracker.pressed = false
                }
            }
            return true
        }
        if (event.type != KeyEventType.KeyDown) return false
        return when (event.key) {
            Key.DirectionRight -> { move(1); true }
            Key.DirectionLeft -> { move(-1); true }
            Key.DirectionUp -> { changeGroup(-1); true }
            Key.DirectionDown -> { changeGroup(1); true }
            Key.MediaPlay, Key.MediaPlayPause -> { item?.let(activate); true }
            else -> false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .onKeyEvent { handleKey(it) }
            .focusable()
            .semantics {
                val selectedTitle = items.getOrNull(selected)?.title
                contentDescription = if (selectedTitle != null) {
                    "${group?.title ?: "Orbite"} : $selectedTitle, ${selected + 1} sur $count"
                } else {
                    group?.emptyMessage ?: "Orbite vide"
                }
            },
    ) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val center = Offset(width / 2f, height / 2f - with(density) { 6.dp.toPx() })
        val radiusX = width * 0.37f
        val radiusY = height * 0.28f
        val tileWidth = with(density) { TileWidth.toPx() }
        val tileHeight = with(density) { TileHeight.toPx() }
        val slots = OrbitGeometry.slots(count)
        val windowed = count > OrbitGeometry.MAX_SLOTS

        Canvas(Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 9.dp.toPx()))
            drawOval(
                color = ClairineColors.Cyan.copy(alpha = if (focused) 0.5f else 0.3f),
                topLeft = center - Offset(radiusX, radiusY),
                size = Size(radiusX * 2f, radiusY * 2f),
                style = Stroke(width = 2.dp.toPx(), pathEffect = dash),
            )
            drawOval(
                color = ClairineColors.Violet.copy(alpha = 0.22f),
                topLeft = center - Offset(radiusX * 1.12f, radiusY * 1.18f),
                size = Size(radiusX * 2.24f, radiusY * 2.36f),
                style = Stroke(width = 1.dp.toPx()),
            )
            // Avec un petit catalogue, garder une orbite vivante sans inventer
            // ni rendre focalisables de fausses cartes de films.
            if (count in 1..3) {
                repeat(8) { index ->
                    val angle = (index * (2.0 * PI / 8.0) - PI / 2.0).toFloat()
                    val point = center + Offset(
                        radiusX * cos(angle),
                        radiusY * sin(angle),
                    )
                    drawCircle(
                        color = ClairineColors.Cyan.copy(alpha = 0.18f),
                        radius = 5.dp.toPx(),
                        center = point,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawCircle(
                        color = ClairineColors.Cyan.copy(alpha = 0.34f),
                        radius = 1.6.dp.toPx(),
                        center = point,
                    )
                }
            }
        }

        ClaireOrb(
            mood = mood,
            focused = focused,
            animated = animated,
            enhanced = enhanced,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-6).dp)
                .size(if (count in 1..3) 242.dp else 220.dp)
                .zIndex(0f),
        )

        if (count == 0) {
            Text(
                text = group?.emptyMessage ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = ClairineColors.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp, start = 24.dp, end = 24.dp),
            )
        }

        items.forEachIndexed { index, item ->
            val offset = OrbitGeometry.delta(index, position, count)
            if (windowed && abs(offset) > OrbitGeometry.WINDOW_HALF + 1) return@forEachIndexed
            val targetDepth = OrbitGeometry.depth(OrbitGeometry.angle(offset.toFloat(), slots))
            val isSelected = index == selected
            key(item.key) {
                HexMediaTile(
                    title = item.title,
                    imageUrl = item.imageUrl,
                    bitmap = item.appPackage?.let { appImages[it] },
                    badge = item.badge,
                    isFavorite = item.isFavorite,
                    highlighted = focused && isSelected,
                    fitImage = item.fitImage,
                    hideTitleWhenImageLoaded = item.imageUrl != null && item.action is HubAction.Play,
                    colorKey = item.key,
                    icon = item.icon,
                    modifier = Modifier
                        .zIndex(targetDepth * 10f - 5f)
                        .offset {
                            val angle = OrbitGeometry.angle(offset + (position - rotation), slots)
                            IntOffset(
                                (center.x + radiusX * cos(angle) - tileWidth / 2f).roundToInt(),
                                (center.y + radiusY * sin(angle) - tileHeight / 2f).roundToInt(),
                            )
                        }
                        .size(TileWidth, TileHeight)
                        .graphicsLayer {
                            val live = offset + (position - rotation)
                            val depth = OrbitGeometry.depth(OrbitGeometry.angle(live, slots))
                            val lift = if (focused && isSelected) 1.14f else 1f
                            val scale = (0.72f + 0.28f * depth) * lift
                            scaleX = scale
                            scaleY = scale
                            val fade = if (windowed) (OrbitGeometry.WINDOW_HALF + 0.8f - abs(live)).coerceIn(0f, 1f) else 1f
                            alpha = (0.52f + 0.48f * depth) * fade
                        },
                )
            }
        }
    }
}

private val TileWidth = 104.dp
private val TileHeight = 120.dp
