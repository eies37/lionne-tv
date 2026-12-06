package com.lionne.tv.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Profils d'affichage (repris du panneau Affichage de ChatGPT) :
 * du plus économe au plus riche, plus un mode qui s'adapte à la mémoire disponible.
 */
enum class PerformanceMode(val label: String, val description: String) {
    ULTRA_LIGHT("Ultra léger", "Aucune animation, décor allégé. Pour les Sticks les plus modestes."),
    BALANCED("Équilibré", "Animations douces, décor allégé si la mémoire est faible."),
    ULTRA("Ultra graphique", "Toutes les animations et le décor complet. Pour les Fire TV Stick 4K Max et Cube."),
    SMART("Intelligent", "Animations tant que la mémoire le permet : elles se coupent seules quand la TV manque de mémoire."),
    CUSTOM("Personnalisé", "Tu choisis toi-même d'activer ou non les animations."),
}

/**
 * Préférences d'interface de Clairine TV.
 *
 * [performance] : profil d'affichage ; [customMotion] : animations du profil Personnalisé.
 * [classicHome] : accueil en rangées de la version précédente au lieu de l'interface V4.
 */
data class UiSettings(
    val performance: PerformanceMode = PerformanceMode.SMART,
    val customMotion: Boolean = true,
    val classicHome: Boolean = false,
)

/** Rendu à appliquer : animations, décor allégé, effets supplémentaires. */
data class VisualQuality(val animated: Boolean, val lite: Boolean, val enhanced: Boolean)

/**
 * Rendu selon le profil et l'état de l'appareil.
 * [lowMemory] : appareil peu doté (moins de 1,5 Go ou déclaré « faible mémoire ») ;
 * [memoryPressure] : le système manque de mémoire en ce moment.
 */
fun UiSettings.visualQuality(lowMemory: Boolean, memoryPressure: Boolean): VisualQuality = when (performance) {
    PerformanceMode.ULTRA_LIGHT -> VisualQuality(animated = false, lite = true, enhanced = false)
    PerformanceMode.BALANCED -> VisualQuality(animated = true, lite = lowMemory, enhanced = false)
    PerformanceMode.ULTRA -> VisualQuality(animated = true, lite = false, enhanced = !lowMemory)
    PerformanceMode.SMART -> VisualQuality(
        animated = !memoryPressure,
        lite = lowMemory || memoryPressure,
        enhanced = false,
    )
    PerformanceMode.CUSTOM -> VisualQuality(animated = customMotion, lite = lowMemory, enhanced = false)
}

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
