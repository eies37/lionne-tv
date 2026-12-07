package com.lionne.clairine.phone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lionne.clairine.phone.PlaylistInput
import com.lionne.tv.core.data.SourceDescriptor
import com.lionne.tv.core.data.UserPlaylistStore
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.SpaceBackground
import com.lionne.tv.core.designsystem.holoGlass
import java.util.UUID

/** Listes M3U personnelles : ajouter (adresse et nom), activer, désactiver, retirer. */
@Composable
fun PhonePlaylists(store: UserPlaylistStore, onChanged: () -> Unit, onBack: () -> Unit) {
    var sources by remember(store) { mutableStateOf(store.read()) }
    var address by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    fun save(updated: List<SourceDescriptor>) {
        store.save(updated)
        sources = updated
        onChanged()
    }

    fun add() {
        when (val result = PlaylistInput.validate(address, name, sources, "user-${UUID.randomUUID()}")) {
            is PlaylistInput.Result.Invalid -> message = result.message
            is PlaylistInput.Result.Valid -> {
                save(sources + result.source)
                message = "Liste « ${result.source.name} » ajoutée. Ses chaînes arrivent dans l'onglet TV."
                address = ""
                name = ""
            }
        }
    }

    BackHandler(onBack = onBack)

    Box(Modifier.fillMaxSize()) {
        SpaceBackground(Modifier.fillMaxSize(), animated = false, lite = true)
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlyphButton(Glyph.Back, "Retour", onBack)
                    PText("Listes M3U", size = 24.sp, weight = FontWeight.Bold, color = ClairineColors.CyanSoft, glow = true)
                }
            }
            item(key = "form") {
                Column(
                    Modifier.fillMaxWidth().holoGlass(RoundedCornerShape(20.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PText("Ajouter une liste", weight = FontWeight.SemiBold)
                    HoloField(
                        value = address,
                        onValueChange = { address = it },
                        placeholder = "https://exemple.fr/liste.m3u",
                        modifier = Modifier.fillMaxWidth(),
                        imeAction = ImeAction.Next,
                        keyboardType = KeyboardType.Uri,
                    )
                    HoloField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = "Nom (facultatif)",
                        modifier = Modifier.fillMaxWidth(),
                        imeAction = ImeAction.Done,
                        onSubmit = ::add,
                    )
                    HoloButton("Ajouter", onClick = ::add, emphasis = true)
                    message?.let { PText(it, size = 13.sp, color = ClairineColors.CyanSoft) }
                    PText(
                        "Clairine ne fournit aucune chaîne : n'ajoute que des listes dont tu as les droits.",
                        size = 12.sp,
                        color = ClairineColors.TextMuted,
                    )
                }
            }
            if (sources.isEmpty()) {
                item(key = "empty") { PText("Aucune liste personnelle pour l'instant.", color = ClairineColors.TextMuted) }
            }
            items(sources, key = { it.id }) { source ->
                Row(
                    Modifier.fillMaxWidth().holoGlass(RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        PText(source.name, weight = FontWeight.SemiBold, maxLines = 1)
                        PText(
                            PlaylistInput.host(source.location) + if (source.enabled) " · active" else " · désactivée",
                            size = 12.sp,
                            color = ClairineColors.TextMuted,
                            maxLines = 1,
                        )
                    }
                    HoloButton(if (source.enabled) "Désactiver" else "Activer", onClick = {
                        save(sources.map { if (it.id == source.id) it.copy(enabled = !it.enabled) else it })
                    })
                    HoloButton("Retirer", onClick = { save(sources.filterNot { it.id == source.id }) })
                }
            }
        }
    }
}
