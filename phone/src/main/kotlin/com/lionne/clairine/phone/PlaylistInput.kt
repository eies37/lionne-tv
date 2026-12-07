package com.lionne.clairine.phone

import com.lionne.tv.core.data.SourceDescriptor
import java.net.URI

/** Ajout d'une liste M3U depuis le téléphone : vérification de l'adresse et nom affiché. */
object PlaylistInput {

    sealed interface Result {
        data class Valid(val source: SourceDescriptor) : Result
        data class Invalid(val message: String) : Result
    }

    /**
     * Vérifie [address] (HTTP ou HTTPS, sans identifiants dans l'adresse, pas déjà ajoutée)
     * et prépare la source. Sans [name], la liste prend le nom du site, numéroté s'il existe déjà.
     */
    fun validate(address: String, name: String, existing: List<SourceDescriptor>, id: String): Result {
        val trimmed = address.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?.takeIf { it.scheme?.lowercase() in setOf("http", "https") && !it.host.isNullOrBlank() }
            ?: return Result.Invalid("Saisis une adresse qui commence par http:// ou https://.")
        if (uri.rawUserInfo != null) {
            return Result.Invalid("Retire l'identifiant et le mot de passe de l'adresse.")
        }
        if (existing.any { it.location == trimmed }) return Result.Invalid("Cette liste est déjà ajoutée.")
        val displayName = name.trim().ifEmpty { uniqueName(uri.host, existing) }
        return Result.Valid(SourceDescriptor(type = "m3u", id = id, name = displayName, location = trimmed))
    }

    /** « exemple.fr », puis « exemple.fr (2) »… pour distinguer deux listes du même site. */
    fun uniqueName(base: String, existing: List<SourceDescriptor>): String {
        val names = existing.map { it.name }.toSet()
        if (base !in names) return base
        var index = 2
        while ("$base ($index)" in names) index++
        return "$base ($index)"
    }

    /** Ce qu'on montre d'une adresse : le site seulement (une adresse IPTV contient souvent un jeton). */
    fun host(location: String): String = runCatching { URI(location).host }.getOrNull() ?: "Adresse locale"
}
