package com.lionne.tv.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage

/**
 * Bouton hexagonal du menu latéral (TV en direct, VOD, Gaming…).
 * Halo cyan au focus ; point orange quand l'espace est ouvert ([active]).
 */
@Composable
fun HexRailButton(
    icon: ClairineIcon,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ClairineClickable(
        onClick = onClick,
        shape = HexagonShape,
        modifier = modifier
            .size(width = 60.dp, height = 68.dp)
            .semantics { contentDescription = label },
    ) { focused ->
        Canvas(Modifier.fillMaxSize()) {
            val inset = 4.dp.toPx()
            val box = Size(size.width - inset * 2, size.height - inset * 2)
            val hex = hexagonPath(box, Offset(inset, inset))
            val fill = when {
                focused -> ClairineColors.Cyan.copy(alpha = 0.28f)
                active -> ClairineColors.Cyan.copy(alpha = 0.14f)
                else -> Color(0xFF14325A).copy(alpha = 0.45f)
            }
            drawPath(hex, fill)
            if (focused) {
                drawPath(hex, ClairineColors.Cyan.copy(alpha = 0.35f), style = Stroke(width = 7.dp.toPx()))
            }
            drawPath(
                hex,
                if (focused || active) ClairineColors.Cyan else ClairineColors.Cyan.copy(alpha = 0.55f),
                style = Stroke(width = if (focused) 2.2.dp.toPx() else 1.5.dp.toPx()),
            )
            val iconSize = 24.dp.toPx()
            drawClairineIcon(
                icon,
                if (focused) Color.White else ClairineColors.Cyan,
                topLeft = Offset((size.width - iconSize) / 2f, (size.height - iconSize) / 2f),
                box = Size(iconSize, iconSize),
            )
            if (active) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(ClairineColors.Ember, ClairineColors.Ember.copy(alpha = 0f)),
                        center = Offset(size.width - inset, size.height / 2f),
                        radius = 7.dp.toPx(),
                    ),
                    radius = 7.dp.toPx(),
                    center = Offset(size.width - inset, size.height / 2f),
                )
                drawCircle(Color(0xFFFFE0C4), radius = 2.5.dp.toPx(), center = Offset(size.width - inset, size.height / 2f))
            }
        }
    }
}

/**
 * Vignette hexagonale d'un contenu (affiche, logo de chaîne, bannière d'application).
 * Sans image, ou si elle ne charge pas : initiales sur un dégradé propre au titre.
 * Non focalisable : c'est l'orbite qui gère la télécommande.
 *
 * @param fitImage réserve davantage d'espace pour un logo ; affiches et logos gardent
 * leurs proportions dans l'hexagone (pas de découpe des personnages ni du texte).
 * @param hideTitleWhenImageLoaded évite d'imprimer le titre par-dessus une vraie affiche VOD :
 * son titre reste visible dans le panneau d'information et dans l'état sans image.
 */
@Composable
fun HexMediaTile(
    title: String,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    bitmap: ImageBitmap? = null,
    badge: String? = null,
    isFavorite: Boolean = false,
    highlighted: Boolean = false,
    fitImage: Boolean = false,
    hideTitleWhenImageLoaded: Boolean = false,
    colorKey: String = title,
    icon: ClairineIcon? = null,
) {
    val (base, tint) = remember(colorKey) { ClairineColors.tileColors(colorKey) }
    var urlLoaded by remember(imageUrl) { mutableStateOf(false) }
    val hasImage = bitmap != null || urlLoaded
    Box(
        modifier = modifier.drawBehind {
            if (highlighted) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(ClairineColors.Cyan.copy(alpha = 0.45f), Color.Transparent),
                        center = center,
                        radius = size.maxDimension * 0.75f,
                    ),
                    radius = size.maxDimension * 0.75f,
                )
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(HexagonShape)
                .background(
                    Brush.radialGradient(
                        listOf(tint.copy(alpha = 0.75f), base, Color(0xFF0B1026)),
                        center = Offset.Unspecified,
                    ),
                ),
        ) {
            // Les affiches sont souvent verticales : Crop coupait les visages dans
            // l'hexagone. Conserver l'affiche entière avec un fond dégradé derrière.
            // Le bas reste libre pour le titre, et les logos gardent une marge supérieure.
            val imageModifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (fitImage) 18.dp else 7.dp,
                    top = if (fitImage) 18.dp else 7.dp,
                    end = if (fitImage) 18.dp else 7.dp,
                    bottom = when {
                        fitImage -> 24.dp
                        hideTitleWhenImageLoaded && hasImage -> 11.dp
                        else -> 32.dp
                    },
                )
            val scale = ContentScale.Fit
            if (bitmap != null) {
                Image(bitmap = bitmap, contentDescription = null, contentScale = scale, modifier = imageModifier)
            } else if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = scale,
                    onSuccess = { urlLoaded = true },
                    onError = { urlLoaded = false },
                    modifier = imageModifier,
                )
            }
            if (!hasImage && icon != null) {
                ClairineIconView(
                    icon,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.Center).padding(bottom = 16.dp).size(34.dp),
                )
            } else if (!hasImage) {
                Text(
                    text = initials(title),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.align(Alignment.Center).padding(bottom = 14.dp),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = if (hasImage && hideTitleWhenImageLoaded) 0.20f else 0.78f),
                        ),
                    ),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val hex = hexagonPath(size)
            if (highlighted) drawPath(hex, ClairineColors.Cyan.copy(alpha = 0.4f), style = Stroke(width = 6.dp.toPx()))
            drawPath(
                hex,
                if (highlighted) Color.White else ClairineColors.Cyan.copy(alpha = 0.7f),
                style = Stroke(width = if (highlighted) 2.dp.toPx() else 1.4.dp.toPx()),
            )
        }
        // L'affiche VOD possède souvent son propre titre. Conserver le nom en secours
        // pendant le chargement, et toujours pour les logos et les cartes sans affiche.
        if (!hideTitleWhenImageLoaded || !hasImage) {
            Text(
                text = title,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 24.dp),
            )
        }
        if (badge != null) {
            Text(
                text = badge,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = ClairineColors.SpaceDeep,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 20.dp)
                    .background(ClairineColors.Cyan, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        if (isFavorite) {
            ClairineIconView(
                ClairineIcon.Star,
                color = ClairineColors.Ember,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(14.dp),
            )
        }
    }
}
