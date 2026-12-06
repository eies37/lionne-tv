package com.lionne.tv.core.storage

import android.content.Context
import com.lionne.tv.core.data.PerformanceMode
import com.lionne.tv.core.data.UiPreferences
import com.lionne.tv.core.data.UiSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Préférences d'interface stockées dans les préférences Android. */
class PreferencesUiPreferences(context: Context) : UiPreferences {
    private val prefs = context.applicationContext.getSharedPreferences("clairine_ui", Context.MODE_PRIVATE)

    private val state = MutableStateFlow(
        UiSettings(
            performance = readPerformance(),
            customMotion = prefs.getBoolean(KEY_CUSTOM_MOTION, true),
            classicHome = prefs.getBoolean(KEY_CLASSIC_HOME, false),
        ),
    )
    override val settings: StateFlow<UiSettings> = state.asStateFlow()

    /** Profil enregistré ; l'ancien réglage « animations réduites » devient « Ultra léger ». */
    private fun readPerformance(): PerformanceMode {
        val saved = prefs.getString(KEY_PERFORMANCE, null)
        PerformanceMode.entries.firstOrNull { it.name == saved }?.let { return it }
        return if (prefs.getBoolean(KEY_REDUCED_MOTION_V40, false)) PerformanceMode.ULTRA_LIGHT else PerformanceMode.SMART
    }

    @Synchronized
    override fun update(transform: (UiSettings) -> UiSettings) {
        val updated = transform(state.value)
        prefs.edit()
            .putString(KEY_PERFORMANCE, updated.performance.name)
            .putBoolean(KEY_CUSTOM_MOTION, updated.customMotion)
            .putBoolean(KEY_CLASSIC_HOME, updated.classicHome)
            .remove(KEY_REDUCED_MOTION_V40)
            .apply()
        state.value = updated
    }

    private companion object {
        const val KEY_PERFORMANCE = "performance"
        const val KEY_CUSTOM_MOTION = "custom_motion"
        const val KEY_CLASSIC_HOME = "classic_home"
        const val KEY_REDUCED_MOTION_V40 = "reduced_motion"
    }
}
