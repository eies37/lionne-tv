package com.lionne.tv.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** État visuel de Claire. */
enum class ClaireMood { Idle, Focused, Listening, Thinking }

/**
 * Sphère de Claire : globe lumineux à facettes (icosaèdre en rotation, vraie 3D projetée),
 * halo qui respire, deux anneaux d'orbite et ondes sonores quand elle écoute.
 * La sphère occupe le tiers central du composant ; le reste accueille halo et anneaux.
 */
@Composable
fun ClaireOrb(
    modifier: Modifier = Modifier,
    mood: ClaireMood = ClaireMood.Idle,
    animated: Boolean = true,
) {
    val clock = rememberLoopClock(animated, periodMillis = 60_000, label = "Claire")
    val mesh = remember { Icosahedron() }
    Canvas(modifier = modifier) {
        val t = clock.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) * 0.27f
        val pulseAmplitude = if (mood == ClaireMood.Listening) 0.08f else 0.035f
        val pulse = 1f + pulseAmplitude * sin(2f * PI.toFloat() * 40f * t)
        val r = radius * pulse

        val haloStrength = when (mood) {
            ClaireMood.Idle -> 0.38f
            ClaireMood.Focused -> 0.6f
            ClaireMood.Listening, ClaireMood.Thinking -> 0.75f
        }
        drawCircle(
            Brush.radialGradient(
                0f to ClairineColors.Violet.copy(alpha = haloStrength),
                0.45f to ClairineColors.Blue.copy(alpha = haloStrength * 0.35f),
                1f to Color.Transparent,
                center = center,
                radius = r * 2.4f,
            ),
            radius = r * 2.4f,
            center = center,
        )

        if (mood == ClaireMood.Listening) soundRings(center, r, t)

        val ringColor = ClairineColors.CyanSoft
        orbitRing(center, r, tilt = -12f, ringColor.copy(alpha = 0.45f), front = false)
        orbitRing(center, r * 1.12f, tilt = 18f, ClairineColors.Violet.copy(alpha = 0.35f), front = false)

        // Globe
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFD8F8FF),
                0.16f to Color(0xFF6FD3F5),
                0.42f to Color(0xFF5A6CF0),
                0.70f to Color(0xFFB745DC),
                1f to Color(0xFF3B1670),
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
        orbitRing(center, r * 1.12f, tilt = 18f, ClairineColors.Violet.copy(alpha = 0.6f), front = true)
        orbitSpark(center, r, tilt = -12f, phase = t * 6f)
        orbitSpark(center, r * 1.12f, tilt = 18f, phase = -t * 4f + 0.5f)
    }
}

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
