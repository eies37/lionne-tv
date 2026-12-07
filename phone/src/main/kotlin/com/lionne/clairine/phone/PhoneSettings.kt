package com.lionne.clairine.phone

import android.content.Context
import com.lionne.clairine.phone.launcher.Dock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Réglages propres au téléphone, conservés sur l'appareil :
 * applications épinglées dans le dock du lanceur et voix de Claire.
 */
class PhoneSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("clairine_phone", Context.MODE_PRIVATE)

    private val _dock = MutableStateFlow(readDock())

    /** Paquets épinglés, dans l'ordre du dock. `null` : jamais choisi (le dock propose alors des classiques). */
    val dock: StateFlow<List<String>?> = _dock.asStateFlow()

    private val _claireVoice = MutableStateFlow(prefs.getBoolean(KEY_VOICE, false))

    /** Claire lit ses réponses à voix haute. */
    val claireVoice: StateFlow<Boolean> = _claireVoice.asStateFlow()

    /** Épingle ou désépingle [packageName] ; renvoie `true` s'il est désormais dans le dock. */
    fun togglePin(packageName: String, current: List<String>): Boolean {
        val updated = Dock.toggle(current, packageName)
        prefs.edit().putString(KEY_DOCK, updated.joinToString(SEPARATOR)).apply()
        _dock.value = updated
        return packageName in updated
    }

    fun setClaireVoice(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE, enabled).apply()
        _claireVoice.value = enabled
    }

    private fun readDock(): List<String>? =
        prefs.getString(KEY_DOCK, null)?.split(SEPARATOR)?.filter { it.isNotBlank() }

    private companion object {
        const val KEY_DOCK = "dock"
        const val KEY_VOICE = "claire_voice"
        const val SEPARATOR = ","
    }
}
