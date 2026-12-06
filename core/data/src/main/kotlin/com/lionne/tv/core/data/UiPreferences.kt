package com.lionne.tv.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Préférences d'interface de Clairine TV.
 *
 * [reducedMotion] : animations réduites (TV peu puissantes, confort visuel).
 * [classicHome] : accueil en rangées de la version précédente au lieu de l'interface V4.
 */
data class UiSettings(
    val reducedMotion: Boolean = false,
    val classicHome: Boolean = false,
)

/** Contrat de stockage des préférences d'interface, indépendant d'Android. */
interface UiPreferences {
    val settings: StateFlow<UiSettings>
    fun update(transform: (UiSettings) -> UiSettings)
}

class InMemoryUiPreferences(initial: UiSettings = UiSettings()) : UiPreferences {
    private val state = MutableStateFlow(initial)
    override val settings: StateFlow<UiSettings> = state.asStateFlow()
    override fun update(transform: (UiSettings) -> UiSettings) = state.update(transform)
}
