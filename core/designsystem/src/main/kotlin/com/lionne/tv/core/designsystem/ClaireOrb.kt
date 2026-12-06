package com.lionne.tv.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * États de Claire et leur couleur (repris de la préversion de ChatGPT) : la sphère passe d'une
 * couleur à l'autre en 400 ms et pulse plus ou moins vite selon l'état. « Privé » est figé.
 */
enum class ClaireMood(val label: String, val color: Color, val periodMillis: Int) {
    Idle("Repos", Color(0xFF3675FF), 5_200),
    Listening("Écoute", Color(0xFF00DFFF), 2_200),
    Thinking("Réflexion", Color(0xFFA855F7), 3_000),
    Speaking("Conversation", Color(0xFFFFFFFF), 2_200),
    Success("Succès", Color(0xFF22C55E), 2_400),
    Alert("Alerte", Color(0xFFFF9900), 2_400),
    Error("Erreur", Color(0xFFFF304F), 2_400),
    Private("Privé", Color(0xFF8492A6), 0),
    ;

    /** État suivant, pour l'aperçu des états dans les Paramètres. */
    fun next(): ClaireMood = entries[(ordinal + 1) % entries.size]
}

/**
 * Sphère de Claire : globe lumineux à facettes (icosaèdre en rotation, vraie 3D projetée),
 * halo qui respire, deux anneaux d'orbite et ondes sonores quand elle écoute.
 * La sphère occupe le tiers central du composant ; le reste accueille halo et anneaux.
 *
 * @param focused halo renforcé (l'orbite ou la fenêtre de Claire a le focus).
 * @param enhanced profil « Ultra graphique » : particules en orbite autour du globe.
 */
@Composable
fun ClaireOrb(
    modifier: Modifier = Modifier,
    mood: ClaireMood = ClaireMood.Idle,
    focused: Boolean = false,
    animated: Boolean = true,
    enhanced: Boolean = false,
) {
    val moving = animated && mood != ClaireMood.Private
    val clock = rememberLoopClock(moving, periodMillis = LOOP_MILLIS, label = "Claire")
    val tint by animateColorAsState(
        targetValue = mood.color,
        animationSpec = tween(if (animated) MOOD_FADE_MILLIS else 0),
        label = "Couleur de Claire",
    )
    val mesh = remember { Icosahedron() }
    Canvas(modifier = modifier) {
        val t = clock.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) * 0.27f
        // Nombre entier de pulsations par boucle : l'animation se raccorde sans saut.
        val beats = if (mood.periodMillis > 0) (LOOP_MILLIS / mood.periodMillis).coerceAtLeast(1) else 0
        val wave = if (moving) sin(2f * PI.toFloat() * beats * t) else 0f
        val pulseAmplitude = if (mood == ClaireMood.Listening) 0.08f else 0.035f
        val r = radius * (1f + pulseAmplitude * wave)

        val haloStrength = when {
            mood == ClaireMood.Listening || mood == ClaireMood.Thinking -> 0.75f
            focused || mood != ClaireMood.Idle -> 0.6f
            else -> 0.38f
        } * (0.9f + 0.1f * wave)
        val haloColor = lerp(ClairineColors.Violet, tint, if (mood == ClaireMood.Idle) 0f else 0.75f)
        drawCircle(
            Brush.radialGradient(
                0f to haloColor.copy(alpha = haloStrength),
                0.45f to ClairineColors.Blue.copy(alpha = haloStrength * 0.35f),
                1f to Color.Transparent,
                center = center,
                radius = r * 2.4f,
            ),
            radius = r * 2.4f,
            center = center,
        )

        if (mood == ClaireMood.Listening && moving) soundRings(center, r, t)

        val blend = if (mood == ClaireMood.Idle) 0f else 0.55f
        val ringColor = lerp(ClairineColors.CyanSoft, tint, blend)
        val ringColor2 = lerp(ClairineColors.Violet, tint, blend)
        orbitRing(center, r, tilt = -12f, ringColor.copy(alpha = 0.45f), front = false)
        orbitRing(center, r * 1.12f, tilt = 18f, ringColor2.copy(alpha = 0.35f), front = false)

        // Globe, teinté par l'état de Claire
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFD8F8FF),
                0.16f to lerp(Color(0xFF6FD3F5), tint, blend),
                0.42f to lerp(Color(0xFF5A6CF0), tint, blend * 0.8f),
                0.70f to lerp(Color(0xFFB745DC), tint, blend * 0.6f),
                1f to lerp(Color(0xFF3B1670), tint, blend * 0.4f),
                center = center + Offset(-r * 0.32f, -r * 0.36f),
                radius = r * 1.75f,
            ),
            radius = r,
            center = center,
        )
        mesh.draw(this, center, r * 0.97f, angle = 2f * PI.toFloat() * 3f * t)
        drawCircle(Color.White.copy(alpha = 0.22f), radius = r, center = center, style = Stroke(width = 1.5f * density))
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                center = center + Offset(-r * 0.38f, -r * 0.42f),
                radius = r * 0.45f,
            ),
            radius = r * 0.45f,
            center = center + Offset(-r * 0.38f, -r * 0.42f),
        )

        orbitRing(center, r, tilt = -12f, ringColor.copy(alpha = 0.85f), front = true)
        orbitRing(center, r * 1.12f, tilt = 18f, ringColor2.copy(alpha = 0.6f), front = true)
        if (moving) {
            orbitSpark(center, r, tilt = -12f, phase = t * 6f)
            orbitSpark(center, r * 1.12f, tilt = 18f, phase = -t * 4f + 0.5f)
        }
        if (enhanced && moving) {
            repeat(ENHANCED_PARTICLES) { i ->
                val angle = 2f * PI.toFloat() * (t * 8f + i / ENHANCED_PARTICLES.toFloat())
                drawCircle(
                    tint.copy(alpha = 0.9f),
                    radius = 2f * density,
                    center = center + Offset(cos(angle) * r * 1.28f, sin(angle) * r * 1.28f),
                )
            }
        }
    }
}

private const val LOOP_MILLIS = 60_000
private const val MOOD_FADE_MILLIS = 400
private const val ENHANCED_PARTICLES = 6

/** Demi-anneau d'orbite : la moitié arrière est dessinée avant le globe, l'avant après. */
private fun DrawScope.orbitRing(center: Offset, r: Float, tilt: Float, color: Color, front: Boolean) {
    val ring = Size(r * 2.9f, r * 0.72f)
    rotate(tilt, pivot = center) {
        drawArc(
            color = color,
            startAngle = if (front) 0f else 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(center.x - ring.width / 2f, center.y - ring.height / 2f),
            size = ring,
            style = Stroke(width = 1.4f * density, cap = StrokeCap.Round),
        )
    }
}

/** Point lumineux qui parcourt un anneau (visible à l'avant du globe). */
private fun DrawScope.orbitSpark(center: Offset, r: Float, tilt: Float, phase: Float) {
    val angle = 2f * PI.toFloat() * phase
    if (sin(angle) < 0f) return
    val local = Offset(cos(angle) * r * 1.45f, sin(angle) * r * 0.36f)
    val rad = tilt * PI.toFloat() / 180f
    val point = center + Offset(
        local.x * cos(rad) - local.y * sin(rad),
        local.x * sin(rad) + local.y * cos(rad),
    )
    drawCircle(
        Brush.radialGradient(listOf(Color.White, ClairineColors.Cyan.copy(alpha = 0.4f), Color.Transparent), center = point, radius = 9f * density),
        radius = 9f * density,
        center = point,
    )
}

/** Ondes concentriques quand Claire écoute. */
private fun DrawScope.soundRings(center: Offset, r: Float, t: Float) {
    repeat(3) { i ->
        val phase = ((t * 30f) + i / 3f) % 1f
        drawCircle(
            color = ClairineColors.Cyan.copy(alpha = (1f - phase) * 0.55f),
            radius = r * (1.1f + phase * 1.1f),
            center = center,
            style = Stroke(width = 2f * density),
        )
    }
}

/**
 * Icosaèdre (12 sommets, 30 arêtes) qui tourne autour de l'axe vertical.
 * Les arêtes à l'avant sont plus lumineuses que celles de l'arrière : effet de profondeur.
 */
private class Icosahedron {
    private val vertices: List<FloatArray>
    private val edges: List<Pair<Int, Int>>

    init {
        val phi = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
        val raw = listOf(
            floatArrayOf(-1f, phi, 0f), floatArrayOf(1f, phi, 0f), floatArrayOf(-1f, -phi, 0f), floatArrayOf(1f, -phi, 0f),
            floatArrayOf(0f, -1f, phi), floatArrayOf(0f, 1f, phi), floatArrayOf(0f, -1f, -phi), floatArrayOf(0f, 1f, -phi),
            floatArrayOf(phi, 0f, -1f), floatArrayOf(phi, 0f, 1f), floatArrayOf(-phi, 0f, -1f), floatArrayOf(-phi, 0f, 1f),
        )
        val list = mutableListOf<Pair<Int, Int>>()
        for (i in raw.indices) for (j in i + 1 until raw.size) {
            val d = (0..2).sumOf { k -> ((raw[i][k] - raw[j][k]) * (raw[i][k] - raw[j][k])).toDouble() }
            if (d < 4.1) list += i to j
        }
        edges = list
        val norm = sqrt(1f + phi * phi)
        vertices = raw.map { v -> floatArrayOf(v[0] / norm, v[1] / norm, v[2] / norm) }
    }

    fun draw(scope: DrawScope, center: Offset, r: Float, angle: Float) = with(scope) {
        val tilt = 0.42f
        val projected = vertices.map { v ->
            // Rotation autour de Y, puis légère inclinaison autour de X.
            val x1 = v[0] * cos(angle) + v[2] * sin(angle)
            val z1 = -v[0] * sin(angle) + v[2] * cos(angle)
            val y2 = v[1] * cos(tilt) - z1 * sin(tilt)
            val z2 = v[1] * sin(tilt) + z1 * cos(tilt)
            floatArrayOf(center.x + x1 * r, center.y + y2 * r, z2)
        }
        edges.forEach { (a, b) ->
            val depth = (projected[a][2] + projected[b][2]) / 2f
            drawLine(
                color = Color.White.copy(alpha = 0.10f + 0.42f * ((depth + 1f) / 2f)),
                start = Offset(projected[a][0], projected[a][1]),
                end = Offset(projected[b][0], projected[b][1]),
                strokeWidth = 1.1f * density,
            )
        }
        projected.filter { it[2] > 0f }.forEach { p ->
            drawCircle(Color.White.copy(alpha = 0.5f + 0.4f * p[2]), radius = 1.8f * density, center = Offset(p[0], p[1]))
        }
    }
}
