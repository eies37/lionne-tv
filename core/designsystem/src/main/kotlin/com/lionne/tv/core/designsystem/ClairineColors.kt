package com.lionne.tv.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

/** Couleurs de l'univers Clairine V4 : espace profond, hologrammes cyan, reflets bleus et violets. */
object ClairineColors {
    val Cyan = Color(0xFF5EE6F0)
    val CyanSoft = Color(0xFF8DEEFF)
    val Blue = Color(0xFF4F8DFF)
    val Violet = Color(0xFF9B6BFF)
    val Magenta = Color(0xFFC44BE0)
    val Ember = Color(0xFFFFB377)

    val SpaceDeep = Color(0xFF050A18)
    val SpaceMid = Color(0xFF0B1736)
    val SpaceHigh = Color(0xFF15295A)

    val Text = Color(0xFFE6F4FF)
    val TextMuted = Color(0xFFA9C7E6)

    /** Teintes des vignettes sans image, choisies selon le titre pour varier l'orbite. */
    val TilePalette = listOf(
        Color(0xFF2A3D9C) to Color(0xFF5EE6F0),
        Color(0xFF3A2A7A) to Color(0xFFC44BE0),
        Color(0xFF1D4F7A) to Color(0xFF4F8DFF),
        Color(0xFF4A1F6E) to Color(0xFF9B6BFF),
        Color(0xFF0F4D5C) to Color(0xFF2FE0C8),
        Color(0xFF1F2F7A) to Color(0xFF8DEEFF),
    )

    fun tileColors(key: String): Pair<Color, Color> = TilePalette[Math.floorMod(key.hashCode(), TilePalette.size)]
}

/**
 * Horloge d'animation en boucle : renvoie une valeur de 0 à 1 qui parcourt [periodMillis].
 * Lire sa valeur uniquement pendant le dessin (Canvas, graphicsLayer) : l'écran est alors redessiné
 * sans recomposition. Si [enabled] est faux (animations réduites), la valeur reste fixe.
 */
@Composable
fun rememberLoopClock(enabled: Boolean, periodMillis: Int = 120_000, label: String = "Horloge"): State<Float> {
    if (!enabled) return remember { mutableFloatStateOf(0.2f) }
    val transition = rememberInfiniteTransition(label = label)
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMillis, easing = LinearEasing)),
        label = label,
    )
}
