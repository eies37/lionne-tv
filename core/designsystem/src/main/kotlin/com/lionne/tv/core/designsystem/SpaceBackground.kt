package com.lionne.tv.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Fond spatial animé : dégradé profond, nébuleuses cyan et violettes, étoiles qui scintillent
 * et éclats de verre qui dérivent lentement.
 *
 * Tout est dessiné dans un seul Canvas, à partir d'une horloge lue au moment du dessin :
 * aucune recomposition par image, ce qui reste léger pour les processeurs des TV.
 * Si [animated] est faux, le décor est figé ; [lite] divise par deux étoiles et éclats (Sticks peu puissantes).
 */
@Composable
fun SpaceBackground(modifier: Modifier = Modifier, animated: Boolean = true, lite: Boolean = false) {
    val clock = rememberLoopClock(animated, periodMillis = LOOP_MILLIS, label = "Espace")
    val stars = remember(lite) { stars(if (lite) STAR_COUNT / 2 else STAR_COUNT, seed = 7) }
    val shards = remember(lite) { shards(if (lite) SHARD_COUNT / 2 else SHARD_COUNT, seed = 11) }
    Canvas(modifier = modifier) {
        val t = clock.value
        drawRect(
            Brush.verticalGradient(
                listOf(ClairineColors.SpaceMid, ClairineColors.SpaceDeep, Color(0xFF070C22)),
            ),
        )
        nebula(Offset(size.width * 0.18f, size.height * 0.22f), size.width * 0.55f, ClairineColors.Cyan, 0.16f, t, 0f)
        nebula(Offset(size.width * 0.86f, size.height * 0.30f), size.width * 0.50f, ClairineColors.Violet, 0.20f, t, 0.33f)
        nebula(Offset(size.width * 0.55f, size.height * 0.62f), size.width * 0.62f, ClairineColors.Blue, 0.18f, t, 0.66f)

        stars.forEach { star ->
            val twinkle = 0.55f + 0.45f * sin(2f * PI.toFloat() * (star.cycles * t + star.phase))
            drawCircle(
                color = star.color.copy(alpha = (star.alpha * twinkle).coerceIn(0f, 1f)),
                radius = star.radius * density,
                center = Offset(star.x * size.width, star.y * size.height),
            )
        }
        shards.forEach { shard -> drawShard(shard, t) }
    }
}

private const val LOOP_MILLIS = 120_000
private const val STAR_COUNT = 150
private const val SHARD_COUNT = 34

private class Star(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
    val cycles: Int,
    val phase: Float,
    val color: Color,
)

private class Shard(
    val x: Float,
    val y: Float,
    val size: Float,
    val color: Color,
    val drift: Int,
    val spin: Int,
    val sway: Float,
    val phase: Float,
    val rotation: Float,
)

private fun stars(count: Int, seed: Int): List<Star> {
    val random = Random(seed)
    return List(count) {
        Star(
            x = random.nextFloat(),
            y = random.nextFloat(),
            radius = 0.5f + random.nextFloat() * 1.3f,
            alpha = 0.25f + random.nextFloat() * 0.65f,
            // Nombre entier de scintillements par boucle : la boucle se raccorde sans saut.
            cycles = 12 + random.nextInt(40),
            phase = random.nextFloat(),
            color = if (random.nextFloat() < 0.75f) Color(0xFFDDF4FF) else ClairineColors.CyanSoft,
        )
    }
}

private fun shards(count: Int, seed: Int): List<Shard> {
    val random = Random(seed)
    return List(count) {
        val roll = random.nextFloat()
        val color = when {
            roll < 0.55f -> ClairineColors.Cyan.copy(alpha = 0.18f + random.nextFloat() * 0.35f)
            roll < 0.75f -> ClairineColors.Violet.copy(alpha = 0.2f + random.nextFloat() * 0.3f)
            else -> ClairineColors.Ember.copy(alpha = 0.35f + random.nextFloat() * 0.45f)
        }
        Shard(
            x = random.nextFloat(),
            y = random.nextFloat(),
            size = if (roll < 0.75f) 5f + random.nextFloat() * 17f else 2f + random.nextFloat() * 3f,
            color = color,
            drift = 1 + random.nextInt(3),
            spin = random.nextInt(-3, 4),
            sway = 0.006f + random.nextFloat() * 0.02f,
            phase = random.nextFloat(),
            rotation = random.nextFloat() * 360f,
        )
    }
}

/** Nébuleuse : grand halo coloré qui respire lentement. */
private fun DrawScope.nebula(center: Offset, radius: Float, color: Color, alpha: Float, t: Float, phase: Float) {
    val breathing = 0.8f + 0.2f * sin(2f * PI.toFloat() * (2 * t + phase))
    drawCircle(
        brush = Brush.radialGradient(
            listOf(color.copy(alpha = alpha * breathing), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/** Éclat triangulaire (cyan, violet) ou braise ronde (orange) qui monte en tournant. */
private fun DrawScope.drawShard(shard: Shard, t: Float) {
    val y = Math.floorMod(((shard.y - shard.drift * t) * 10_000).toInt(), 10_000) / 10_000f
    val x = shard.x + shard.sway * sin(2f * PI.toFloat() * (3 * t + shard.phase))
    val center = Offset(x * size.width, y * size.height)
    val px = shard.size * density
    if (shard.color.red > shard.color.blue) {
        // Braise : point lumineux avec halo.
        drawCircle(
            Brush.radialGradient(listOf(shard.color, Color.Transparent), center = center, radius = px * 3f),
            radius = px * 3f,
            center = center,
        )
        drawCircle(shard.color, radius = px * 0.6f, center = center)
        return
    }
    rotate(shard.rotation + 360f * shard.spin * t, pivot = center) {
        val path = Path().apply {
            moveTo(center.x, center.y - px * 0.6f)
            lineTo(center.x + px * 0.5f, center.y + px * 0.45f)
            lineTo(center.x - px * 0.55f, center.y + px * 0.3f)
            close()
        }
        drawPath(path, shard.color)
    }
}
