package com.lionne.clairine.phone.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.ClairineIcon
import com.lionne.tv.core.designsystem.ClairineIconView
import com.lionne.tv.core.designsystem.glowing
import com.lionne.tv.core.designsystem.holoGlass
import kotlinx.coroutines.delay

/** Texte de Clairine sur téléphone (pas de thème Material : tout est dessiné à la main). */
@Composable
fun PText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 15.sp,
    color: Color = ClairineColors.Text,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
    glow: Boolean = false,
    spacing: TextUnit = TextUnit.Unspecified,
) {
    val style = TextStyle(
        color = color,
        fontSize = size,
        fontWeight = weight,
        textAlign = align,
        letterSpacing = spacing,
        lineHeight = size * 1.3f,
    )
    BasicText(
        text = text,
        modifier = modifier,
        style = if (glow) style.glowing(color) else style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Titre de rangée : « En direct · Info ». */
@Composable
fun ShelfTitle(text: String, modifier: Modifier = Modifier) {
    PText(
        text = text,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        size = 17.sp,
        weight = FontWeight.SemiBold,
        color = ClairineColors.CyanSoft,
        maxLines = 1,
    )
}

/** Bouton holographique en pilule, utilisable au doigt. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HoloButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ClairineIcon? = null,
    emphasis: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .holoGlass(shape, glow = if (emphasis) ClairineColors.Cyan else ClairineColors.Blue, emphasis = if (emphasis) 1f else 0f)
            .combinedClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) ClairineIconView(icon, Modifier.size(18.dp), color = ClairineColors.Cyan)
        PText(
            text = label,
            size = 14.sp,
            weight = FontWeight.SemiBold,
            color = if (enabled) ClairineColors.Text else ClairineColors.TextMuted,
            maxLines = 1,
        )
    }
}

/** Bouton rond à pictogramme (retour, fermer, micro…). [description] : lu par TalkBack. */
@Composable
fun GlyphButton(
    glyph: Glyph,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = ClairineColors.Text,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .holoGlass(CircleShape)
            .combinedClickableCompat(onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphView(glyph, Modifier.size(size * 0.45f), tint)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier = combinedClickable(onClick = onClick)

/** Pictogrammes propres au téléphone (ceux de la TV sont dans `ClairineIcon`). */
enum class Glyph { Home, Back, Close, Send, Prev, Next, Pause, Play, Rewind, Forward, Plus, Pin, Speaker }

@Composable
fun GlyphView(glyph: Glyph, modifier: Modifier = Modifier, color: Color = ClairineColors.Text) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = (w / 10f).coerceAtLeast(2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun path(vararg points: Pair<Float, Float>, close: Boolean = false) = Path().apply {
            points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * w, y * h) else lineTo(x * w, y * h) }
            if (close) close()
        }
        when (glyph) {
            Glyph.Home -> {
                drawPath(path(0.1f to 0.5f, 0.5f to 0.12f, 0.9f to 0.5f), color, style = stroke)
                drawPath(path(0.22f to 0.4f, 0.22f to 0.9f, 0.78f to 0.9f, 0.78f to 0.4f), color, style = stroke)
            }
            Glyph.Back -> {
                drawPath(path(0.55f to 0.15f, 0.2f to 0.5f, 0.55f to 0.85f), color, style = stroke)
                drawLine(color, Offset(0.2f * w, 0.5f * h), Offset(0.9f * w, 0.5f * h), stroke.width, StrokeCap.Round)
            }
            Glyph.Close -> {
                drawLine(color, Offset(0.15f * w, 0.15f * h), Offset(0.85f * w, 0.85f * h), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(0.85f * w, 0.15f * h), Offset(0.15f * w, 0.85f * h), stroke.width, StrokeCap.Round)
            }
            Glyph.Send -> drawPath(path(0.1f to 0.15f, 0.92f to 0.5f, 0.1f to 0.85f, 0.25f to 0.5f, close = true), color)
            Glyph.Prev -> {
                drawPath(path(0.85f to 0.15f, 0.3f to 0.5f, 0.85f to 0.85f, close = true), color)
                drawLine(color, Offset(0.18f * w, 0.15f * h), Offset(0.18f * w, 0.85f * h), stroke.width, StrokeCap.Round)
            }
            Glyph.Next -> {
                drawPath(path(0.15f to 0.15f, 0.7f to 0.5f, 0.15f to 0.85f, close = true), color)
                drawLine(color, Offset(0.82f * w, 0.15f * h), Offset(0.82f * w, 0.85f * h), stroke.width, StrokeCap.Round)
            }
            Glyph.Pause -> {
                drawRect(color, Offset(0.2f * w, 0.12f * h), androidx.compose.ui.geometry.Size(0.2f * w, 0.76f * h))
                drawRect(color, Offset(0.6f * w, 0.12f * h), androidx.compose.ui.geometry.Size(0.2f * w, 0.76f * h))
            }
            Glyph.Play -> drawPath(path(0.22f to 0.1f, 0.9f to 0.5f, 0.22f to 0.9f, close = true), color)
            Glyph.Rewind -> {
                drawPath(path(0.5f to 0.2f, 0.1f to 0.5f, 0.5f to 0.8f, close = true), color)
                drawPath(path(0.9f to 0.2f, 0.5f to 0.5f, 0.9f to 0.8f, close = true), color)
            }
            Glyph.Forward -> {
                drawPath(path(0.1f to 0.2f, 0.5f to 0.5f, 0.1f to 0.8f, close = true), color)
                drawPath(path(0.5f to 0.2f, 0.9f to 0.5f, 0.5f to 0.8f, close = true), color)
            }
            Glyph.Plus -> {
                drawLine(color, Offset(0.5f * w, 0.12f * h), Offset(0.5f * w, 0.88f * h), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(0.12f * w, 0.5f * h), Offset(0.88f * w, 0.5f * h), stroke.width, StrokeCap.Round)
            }
            Glyph.Pin -> {
                drawCircle(color, radius = 0.22f * w, center = Offset(0.5f * w, 0.32f * h))
                drawLine(color, Offset(0.5f * w, 0.5f * h), Offset(0.5f * w, 0.92f * h), stroke.width, StrokeCap.Round)
            }
            Glyph.Speaker -> {
                drawPath(path(0.1f to 0.38f, 0.3f to 0.38f, 0.55f to 0.15f, 0.55f to 0.85f, 0.3f to 0.62f, 0.1f to 0.62f, close = true), color)
                drawArc(color, -45f, 90f, false, Offset(0.45f * w, 0.3f * h), androidx.compose.ui.geometry.Size(0.4f * w, 0.4f * h), style = stroke)
            }
        }
    }
}

/**
 * Vignette d'un contenu : affiche, logo de chaîne ou, à défaut, initiales sur un dégradé Clairine.
 * Appui : lecture ; appui long : favoris.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaTile(
    title: String,
    subtitle: String?,
    colorKey: String,
    imageUrl: String?,
    fitImage: Boolean,
    badge: String?,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    width: Dp = 132.dp,
    imageHeight: Dp = 92.dp,
    bitmap: Bitmap? = null,
    icon: ClairineIcon? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .width(width)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(imageHeight)
                .clip(shape)
                .holoGlass(shape),
        ) {
            val (dark, light) = ClairineColors.tileColors(colorKey)
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(dark, light.copy(alpha = 0.55f)))))
            when {
                bitmap != null -> {
                    val image = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
                imageUrl != null -> {
                    // Une image d'une autre forme que la vignette (affiche paysage dans un cadre
                    // portrait…) est montrée en entier plutôt que coupée.
                    var mismatched by remember(imageUrl) { mutableStateOf(false) }
                    val portraitFrame = imageHeight > width
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().padding(if (fitImage) 14.dp else 0.dp),
                        contentScale = if (fitImage || mismatched) ContentScale.Fit else ContentScale.Crop,
                        onSuccess = { success ->
                            val size = success.painter.intrinsicSize
                            if (size.isSpecified && size.height > 0f) {
                                val landscapeImage = size.width > size.height * ASPECT_TOLERANCE
                                val portraitImage = size.height > size.width * ASPECT_TOLERANCE
                                mismatched = if (portraitFrame) landscapeImage else portraitImage
                            }
                        },
                    )
                }
                icon != null -> ClairineIconView(icon, Modifier.align(Alignment.Center).size(34.dp), ClairineColors.Text)
                else -> PText(
                    text = initials(title),
                    modifier = Modifier.align(Alignment.Center),
                    size = 26.sp,
                    weight = FontWeight.Bold,
                    glow = true,
                )
            }
            if (badge != null) {
                PText(
                    text = badge,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(ClairineColors.Magenta.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    size = 10.sp,
                    weight = FontWeight.Bold,
                )
            }
            if (isFavorite) {
                ClairineIconView(
                    ClairineIcon.Star,
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp),
                    color = ClairineColors.Ember,
                )
            }
        }
        PText(text = title, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 2)
        if (!subtitle.isNullOrBlank()) {
            PText(text = subtitle, size = 12.sp, color = ClairineColors.TextMuted, maxLines = 1)
        }
        Spacer(Modifier.height(2.dp))
    }
}

/** Icône d'application et son nom (tiroir, dock). Appui : ouvrir ; appui long : épingler. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    label: String,
    bitmap: Bitmap?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    iconSize: Dp = 54.dp,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(iconSize)) {
            if (bitmap != null) {
                val image = remember(bitmap) { bitmap.asImageBitmap() }
                Image(bitmap = image, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                val (dark, light) = ClairineColors.tileColors(label)
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(dark, light))),
                    contentAlignment = Alignment.Center,
                ) { PText(initials(label), size = 18.sp, weight = FontWeight.Bold) }
            }
            if (pinned) {
                GlyphView(
                    Glyph.Pin,
                    Modifier.align(Alignment.TopEnd).size(14.dp)
                        .background(ClairineColors.SpaceDeep, CircleShape).padding(2.dp),
                    ClairineColors.Cyan,
                )
            }
        }
        PText(text = label, size = 12.sp, maxLines = 1, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/** Champ de saisie holographique sur une ligne. */
@Composable
fun HoloField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    keyboardType: KeyboardType = KeyboardType.Text,
    onSubmit: () -> Unit = {},
    leading: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(50)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = ClairineColors.Text, fontSize = 16.sp),
        cursorBrush = SolidColor(ClairineColors.Cyan),
        keyboardOptions = KeyboardOptions(imeAction = imeAction, keyboardType = keyboardType),
        keyboardActions = KeyboardActions(onAny = { onSubmit() }),
        modifier = modifier,
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .clip(shape)
                    .holoGlass(shape)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                leading?.invoke()
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) PText(placeholder, color = ClairineColors.TextMuted, size = 16.sp, maxLines = 1)
                    inner()
                }
            }
        },
    )
}

/** Message bref en bas de l'écran (favoris, erreurs d'ouverture…). */
@Composable
fun NoticeToast(message: String, modifier: Modifier = Modifier) {
    PText(
        text = message,
        modifier = modifier
            .padding(horizontal = 24.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ClairineColors.SpaceHigh.copy(alpha = 0.95f))
            .holoGlass(RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        size = 14.sp,
        align = TextAlign.Center,
    )
}

/** Heure courante, mise à jour à chaque minute. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(MINUTE_MILLIS - now % MINUTE_MILLIS + 50L)
        }
    }
    return now
}

private const val MINUTE_MILLIS = 60_000L

/** Écart toléré entre la forme d'une image et celle de sa vignette avant de la montrer en entier. */
private const val ASPECT_TOLERANCE = 1.15f

/** Initiales d'un titre : « Big Buck Bunny » → « BB ». */
fun initials(title: String): String =
    title.split(' ', '-', '_').filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "?" }
