package com.lionne.tv.core.storage

import android.content.Context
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
            reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
            classicHome = prefs.getBoolean(KEY_CLASSIC_HOME, false),
        ),
    )
    override val settings: StateFlow<UiSettings> = state.asStateFlow()

    @Synchronized
    override fun update(transform: (UiSettings) -> UiSettings) {
        val updated = transform(state.value)
        prefs.edit()
            .putBoolean(KEY_REDUCED_MOTION, updated.reducedMotion)
            .putBoolean(KEY_CLASSIC_HOME, updated.classicHome)
            .apply()
        state.value = updated
    }

    private companion object {
        const val KEY_REDUCED_MOTION = "reduced_motion"
        const val KEY_CLASSIC_HOME = "classic_home"
    }
}
