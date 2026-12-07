package com.lionne.clairine.phone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lionne.clairine.phone.PhoneActions
import com.lionne.tv.core.designsystem.ClaireMood
import com.lionne.tv.core.designsystem.ClaireOrb
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.ClairineIcon
import com.lionne.tv.core.designsystem.ClairineIconView
import com.lionne.tv.core.designsystem.holoGlass
import com.lionne.tv.feature.hub.HubUiState

/**
 * Conversation avec Claire, en bas de l'écran : sa sphère, sa réponse, ses suggestions,
 * les résultats trouvés, et la saisie au clavier ou à la voix. Même moteur que sur la TV.
 */
@Composable
fun ClaireSheet(
    state: HubUiState,
    voiceEnabled: Boolean,
    actions: PhoneActions,
    modifier: Modifier = Modifier,
) {
    val claire = state.claire
    var text by rememberSaveable { mutableStateOf("") }
    fun send() {
        val request = text
        text = ""
        actions.ask(request)
    }

    BackHandler { actions.closeClaire() }

    Box(
        modifier
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { actions.closeClaire() },
    ) {
        val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(ClairineColors.SpaceMid.copy(alpha = 0.97f))
                .holoGlass(shape, emphasis = 0.6f)
                // La feuille garde ses appuis : on ne ferme pas Claire en touchant son contenu.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(88.dp)) {
                    ClaireOrb(
                        modifier = Modifier.fillMaxWidth().size(88.dp),
                        mood = if (claire.listening) ClaireMood.Listening else claire.mood,
                        focused = true,
                        animated = state.visual.animated,
                        enhanced = state.visual.enhanced,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PText("Claire", size = 18.sp, weight = FontWeight.Bold, color = ClairineColors.CyanSoft, glow = true)
                    claire.request?.let { PText("« $it »", size = 13.sp, color = ClairineColors.TextMuted, maxLines = 1) }
                    PText(if (claire.listening) "Je t'écoute…" else claire.reply, size = 16.sp)
                }
                GlyphButton(Glyph.Close, "Fermer Claire", actions::closeClaire, size = 40.dp)
            }

            if (claire.results.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                    items(claire.results, key = { it.key }) { item ->
                        MediaTile(
                            title = item.title,
                            subtitle = item.kicker,
                            colorKey = item.key,
                            imageUrl = item.imageUrl,
                            fitImage = item.fitImage,
                            badge = item.badge,
                            isFavorite = item.isFavorite,
                            onClick = { actions.activate(item) },
                            onLongClick = null,
                            width = 124.dp,
                            imageHeight = 80.dp,
                        )
                    }
                }
            }

            if (claire.suggestions.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(claire.suggestions) { suggestion ->
                        HoloButton(suggestion, onClick = { actions.ask(suggestion) })
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HoloField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "Écris à Claire…",
                    modifier = Modifier.weight(1f),
                    imeAction = ImeAction.Send,
                    onSubmit = ::send,
                )
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(50))
                        .background(ClairineColors.Cyan.copy(alpha = 0.18f))
                        .clickable(onClick = actions::listen)
                        .semantics { contentDescription = "Parler à Claire" },
                    contentAlignment = Alignment.Center,
                ) {
                    ClairineIconView(ClairineIcon.Mic, Modifier.size(22.dp), ClairineColors.Cyan)
                }
                GlyphButton(Glyph.Send, "Envoyer à Claire", ::send, size = 44.dp, tint = ClairineColors.Cyan)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlyphView(Glyph.Speaker, Modifier.size(18.dp), if (voiceEnabled) ClairineColors.Cyan else ClairineColors.TextMuted)
                PText(
                    if (voiceEnabled) "Claire te répond à voix haute" else "Réponses à voix haute désactivées",
                    Modifier.weight(1f),
                    size = 13.sp,
                    color = ClairineColors.TextMuted,
                )
                HoloButton(if (voiceEnabled) "Couper" else "Activer", onClick = { actions.setVoice(!voiceEnabled) })
            }
        }
    }
}
