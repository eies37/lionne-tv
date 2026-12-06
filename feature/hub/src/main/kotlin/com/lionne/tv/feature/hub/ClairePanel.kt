package com.lionne.tv.feature.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lionne.tv.core.designsystem.ClaireMood
import com.lionne.tv.core.designsystem.ClaireOrb
import com.lionne.tv.core.designsystem.ClairineClickable
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.ClairineIcon
import com.lionne.tv.core.designsystem.ClairineIconView
import com.lionne.tv.core.designsystem.HoloPanel
import com.lionne.tv.core.designsystem.glowing
import com.lionne.tv.core.designsystem.holoGlass

/**
 * Fenêtre de Claire : sa sphère, sa réponse, un champ pour écrire, le micro
 * et des suggestions. Tout se fait à la télécommande ; Retour la ferme.
 */
@Composable
internal fun ClairePanel(
    state: ClaireUiState,
    animated: Boolean,
    voiceAvailable: Boolean,
    onSubmit: (String) -> Unit,
    onVoice: () -> Unit,
    onResult: (HubItem) -> Unit,
    onClose: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val fieldFocus = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }

    fun submit() {
        val request = text.trim()
        if (request.isEmpty()) return
        text = ""
        onSubmit(request)
    }

    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f)),
    ) {
        // En haut de l'écran : le clavier de la TV (Fire TV, Android TV) occupe la moitié basse.
        HoloPanel(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp).width(640.dp),
            emphasis = 1f,
            padding = 24.dp,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                ClaireOrb(
                    mood = if (state.listening) ClaireMood.Listening else state.mood,
                    focused = true,
                    animated = animated,
                    modifier = Modifier.size(170.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Claire", style = MaterialTheme.typography.headlineSmall.glowing(), color = Color.White)
                        Text(
                            text = if (state.listening) "● À TON ÉCOUTE" else "● DISPONIBLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.listening) ClairineColors.Ember else Color(0xFF8DFBD9),
                        )
                    }
                    state.request?.let {
                        Text(
                            text = "« $it »",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = ClairineColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(state.reply, style = MaterialTheme.typography.bodyLarge, color = ClairineColors.Text)
                    if (state.results.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.results.take(4).forEach { item ->
                                ClaireChip(label = item.title, icon = ClairineIcon.Play, onClick = { onResult(item) })
                            }
                        }
                    }
                    if (state.suggestions.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.suggestions.forEach { suggestion ->
                                ClaireChip(label = suggestion, onClick = { onSubmit(suggestion) })
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                            cursorBrush = SolidColor(ClairineColors.Cyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submit() }, onDone = { submit() }),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(fieldFocus)
                                .onFocusChanged { fieldFocused = it.isFocused }
                                // Touche Entrée d'un clavier ou d'une télécommande à clavier : envoie la demande.
                                .onPreviewKeyEvent { event ->
                                    val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
                                    if (enter && event.type == KeyEventType.KeyUp) submit()
                                    enter
                                }
                                .semantics { contentDescription = "Demande à Claire" },
                            decorationBox = { inner ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .holoGlass(RoundedCornerShape(12.dp), emphasis = if (fieldFocused) 1f else 0f)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    if (text.isEmpty()) {
                                        Text("Écris ta demande…", color = ClairineColors.TextMuted, fontSize = 16.sp)
                                    }
                                    inner()
                                }
                            },
                        )
                        // Pas de dictée sur Fire TV (le micro de la télécommande est réservé à Alexa).
                        if (voiceAvailable) RoundButton(icon = ClairineIcon.Mic, label = "Parler à Claire", onClick = onVoice)
                        RoundButton(icon = ClairineIcon.Play, label = "Envoyer", onClick = { submit() })
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        repeat(FOCUS_ATTEMPTS) {
            withFrameNanos { }
            if (fieldFocused) return@LaunchedEffect
            runCatching { fieldFocus.requestFocus() }
        }
    }
}

@Composable
private fun ClaireChip(label: String, onClick: () -> Unit, icon: ClairineIcon? = null) {
    ClairineClickable(onClick = onClick, shape = RoundedCornerShape(50)) { focused ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .holoGlass(RoundedCornerShape(50), emphasis = if (focused) 1f else 0f)
                .background(if (focused) ClairineColors.Cyan.copy(alpha = 0.22f) else Color.Transparent, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            icon?.let { ClairineIconView(it, color = ClairineColors.Cyan, modifier = Modifier.size(12.dp)) }
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
        }
    }
}

@Composable
private fun RoundButton(icon: ClairineIcon, label: String, onClick: () -> Unit) {
    ClairineClickable(
        onClick = onClick,
        shape = CircleShape,
        modifier = Modifier.semantics { contentDescription = label },
    ) { focused ->
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .holoGlass(CircleShape, emphasis = if (focused) 1f else 0f)
                .background(if (focused) ClairineColors.Cyan.copy(alpha = 0.35f) else Color.Transparent, CircleShape),
        ) {
            ClairineIconView(icon, color = if (focused) Color.White else ClairineColors.Cyan, modifier = Modifier.size(20.dp))
        }
    }
}

internal const val FOCUS_ATTEMPTS = 30
