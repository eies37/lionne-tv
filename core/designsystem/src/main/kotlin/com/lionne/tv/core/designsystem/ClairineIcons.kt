package com.lionne.tv.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Pictogrammes de Clairine, dessinés au trait (aucune bibliothèque d'icônes à embarquer). */
enum class ClairineIcon { Live, Vod, Gaming, Apps, Settings, Claire, Search, Mic, Star, Play }

/** Pictogramme seul, à la couleur [color]. */
@Composable
fun ClairineIconView(icon: ClairineIcon, modifier: Modifier = Modifier, color: Color = ClairineColors.Cyan) {
    Canvas(modifier = modifier) { drawClairineIcon(icon, color) }
}

/** Dessine [icon] dans une grille de 24 × 24 ramenée à la taille du DrawScope. */
fun DrawScope.drawClairineIcon(icon: ClairineIcon, color: Color, topLeft: Offset = Offset.Zero, box: Size = size) {
    val unit = min(box.width, box.height) / 24f
    val origin = topLeft + Offset((box.width - unit * 24f) / 2f, (box.height - unit * 24f) / 2f)
    val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x, y)
    translate(origin.x, origin.y) {
        scale(unit, unit, pivot = Offset.Zero) {
            when (icon) {
                ClairineIcon.Live -> {
                    drawRoundRect(color, p(3f, 7f), Size(18f, 12f), CornerRadius(2.5f), style = stroke)
                    drawLine(color, p(8.5f, 2.5f), p(12f, 7f), 1.8f, StrokeCap.Round)
                    drawLine(color, p(15.5f, 2.5f), p(12f, 7f), 1.8f, StrokeCap.Round)
                    drawLine(color, p(9f, 22f), p(15f, 22f), 1.8f, StrokeCap.Round)
                }
                ClairineIcon.Vod -> {
                    drawRoundRect(color, p(3f, 4f), Size(18f, 16f), CornerRadius(2.5f), style = stroke)
                    drawPath(Path().apply { moveTo(10f, 8.5f); lineTo(16f, 12f); lineTo(10f, 15.5f); close() }, color)
                }
                ClairineIcon.Gaming -> {
                    val body = Path().apply {
                        moveTo(7f, 7.5f)
                        lineTo(17f, 7.5f)
                        cubicTo(20.5f, 7.5f, 22.5f, 12f, 22f, 16f)
                        cubicTo(21.6f, 19.2f, 18.8f, 19.6f, 17.3f, 17.6f)
                        lineTo(15.8f, 15.5f)
                        lineTo(8.2f, 15.5f)
                        lineTo(6.7f, 17.6f)
                        cubicTo(5.2f, 19.6f, 2.4f, 19.2f, 2f, 16f)
                        cubicTo(1.5f, 12f, 3.5f, 7.5f, 7f, 7.5f)
                        close()
                    }
                    drawPath(body, color, style = stroke)
                    drawLine(color, p(7f, 10f), p(7f, 14f), 1.6f, StrokeCap.Round)
                    drawLine(color, p(5f, 12f), p(9f, 12f), 1.6f, StrokeCap.Round)
                    drawCircle(color, 1.1f, p(16f, 10.6f))
                    drawCircle(color, 1.1f, p(18.4f, 13f))
                }
                ClairineIcon.Apps -> {
                    listOf(p(3f, 3f), p(14f, 3f), p(3f, 14f), p(14f, 14f)).forEach {
                        drawRoundRect(color, it, Size(7f, 7f), CornerRadius(2f), style = stroke)
                    }
                }
                ClairineIcon.Settings -> {
                    drawCircle(color, 3.2f, p(12f, 12f), style = stroke)
                    drawCircle(color, 6.4f, p(12f, 12f), style = stroke)
                    repeat(8) { i ->
                        val a = i * PI.toFloat() / 4f
                        drawLine(
                            color,
                            p(12f + cos(a) * 6.4f, 12f + sin(a) * 6.4f),
                            p(12f + cos(a) * 9.4f, 12f + sin(a) * 9.4f),
                            2.4f,
                            StrokeCap.Round,
                        )
                    }
                }
                ClairineIcon.Claire -> {
                    drawPath(sparkle(12f, 12f, 10f), color)
                    drawPath(sparkle(19.5f, 4.5f, 3f), color)
                }
                ClairineIcon.Search -> {
                    drawCircle(color, 6.2f, p(10.5f, 10.5f), style = stroke)
                    drawLine(color, p(15f, 15f), p(21f, 21f), 2f, StrokeCap.Round)
                }
                ClairineIcon.Mic -> {
                    drawRoundRect(color, p(9f, 2.5f), Size(6f, 11.5f), CornerRadius(3f), style = stroke)
                    drawPath(
                        Path().apply {
                            moveTo(5.5f, 10.5f)
                            cubicTo(5.5f, 14.5f, 8.5f, 17f, 12f, 17f)
                            cubicTo(15.5f, 17f, 18.5f, 14.5f, 18.5f, 10.5f)
                        },
                        color,
                        style = stroke,
                    )
                    drawLine(color, p(12f, 17f), p(12f, 21.5f), 1.8f, StrokeCap.Round)
                }
                ClairineIcon.Star -> {
                    val star = Path()
                    repeat(10) { i ->
                        val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
                        val r = if (i % 2 == 0) 10f else 4.2f
                        val point = p(12f + cos(a) * r, 12.5f + sin(a) * r)
                        if (i == 0) star.moveTo(point.x, point.y) else star.lineTo(point.x, point.y)
                    }
                    star.close()
                    drawPath(star, color)
                }
                ClairineIcon.Play -> {
                    drawPath(Path().apply { moveTo(7f, 4f); lineTo(20f, 12f); lineTo(7f, 20f); close() }, color)
                }
            }
        }
    }
}

private fun sparkle(cx: Float, cy: Float, r: Float): Path = Path().apply {
    val k = r * 0.18f
    moveTo(cx, cy - r)
    lineTo(cx + k, cy - k)
    lineTo(cx + r, cy)
    lineTo(cx + k, cy + k)
    lineTo(cx, cy + r)
    lineTo(cx - k, cy + k)
    lineTo(cx - r, cy)
    lineTo(cx - k, cy - k)
    close()
}
