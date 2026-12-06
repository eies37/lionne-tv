package com.lionne.tv.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface

/** Hexagone « pointe en haut », la forme des vignettes et des boutons de Clairine. */
object HexagonShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(hexagonPath(size))
}

/** Contour d'hexagone inscrit dans [size], réutilisable dans un Canvas. */
fun hexagonPath(size: Size, origin: Offset = Offset.Zero): Path = Path().apply {
    val w = size.width
    val h = size.height
    moveTo(origin.x + w / 2f, origin.y)
    lineTo(origin.x + w, origin.y + h * 0.25f)
    lineTo(origin.x + w, origin.y + h * 0.75f)
    lineTo(origin.x + w / 2f, origin.y + h)
    lineTo(origin.x, origin.y + h * 0.75f)
    lineTo(origin.x, origin.y + h * 0.25f)
    close()
}

/**
 * Verre holographique : fond translucide bleuté et liseré lumineux en dégradé.
 * [emphasis] de 0 à 1 renforce le liseré (panneau actif).
 */
fun Modifier.holoGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    glow: Color = ClairineColors.Cyan,
    emphasis: Float = 0f,
): Modifier = this
    .background(
        Brush.linearGradient(
            listOf(
                Color(0xFF6EAAFF).copy(alpha = 0.13f + 0.05f * emphasis),
                Color(0xFF3C64BE).copy(alpha = 0.06f),
                Color(0xFF6EAAFF).copy(alpha = 0.10f),
            ),
        ),
        shape,
    )
    .border(
        width = (1f + emphasis).dp,
        brush = Brush.linearGradient(
            listOf(
                glow.copy(alpha = 0.55f + 0.4f * emphasis),
                glow.copy(alpha = 0.12f),
                ClairineColors.Violet.copy(alpha = 0.45f),
            ),
        ),
        shape = shape,
    )

/** Panneau holographique prêt à l'emploi. */
@Composable
fun HoloPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    emphasis: Float = 0f,
    padding: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.holoGlass(shape, emphasis = emphasis).padding(padding), content = content)
}

/** Texte lumineux (halo cyan), pour les titres holographiques. */
fun TextStyle.glowing(color: Color = ClairineColors.Cyan, radius: Float = 18f): TextStyle =
    copy(shadow = Shadow(color = color.copy(alpha = 0.7f), offset = Offset.Zero, blurRadius = radius))

/**
 * Élément cliquable à la télécommande, sans habillage : le contenu reçoit l'état de focus
 * et dessine lui-même son halo. OK déclenche [onClick], un appui long [onLongClick].
 */
@Composable
fun ClairineClickable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = RectangleShape,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = ClairineColors.Text,
            focusedContainerColor = Color.Transparent,
            focusedContentColor = ClairineColors.Text,
            pressedContainerColor = Color.Transparent,
            pressedContentColor = ClairineColors.Text,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        interactionSource = interaction,
    ) {
        content(focused)
    }
}
