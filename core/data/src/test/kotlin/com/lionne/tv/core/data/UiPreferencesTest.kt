package com.lionne.tv.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UiPreferencesTest {

    private fun quality(mode: PerformanceMode, low: Boolean = false, pressure: Boolean = false, custom: Boolean = true) =
        UiSettings(performance = mode, customMotion = custom).visualQuality(low, pressure)

    @Test
    fun `ultra leger coupe tout`() {
        assertEquals(VisualQuality(animated = false, lite = true, enhanced = false), quality(PerformanceMode.ULTRA_LIGHT))
    }

    @Test
    fun `intelligent suit la memoire`() {
        assertEquals(VisualQuality(animated = true, lite = false, enhanced = false), quality(PerformanceMode.SMART))
        assertEquals(VisualQuality(animated = false, lite = true, enhanced = false), quality(PerformanceMode.SMART, pressure = true))
        assertEquals(VisualQuality(animated = true, lite = true, enhanced = false), quality(PerformanceMode.SMART, low = true))
    }

    @Test
    fun `ultra graphique et personnalise`() {
        assertEquals(VisualQuality(animated = true, lite = false, enhanced = true), quality(PerformanceMode.ULTRA))
        assertEquals(false, quality(PerformanceMode.ULTRA, low = true).enhanced)
        assertEquals(false, quality(PerformanceMode.CUSTOM, custom = false).animated)
        assertEquals(true, quality(PerformanceMode.BALANCED, low = true).lite)
    }

    @Test
    fun `profil par defaut intelligent`() {
        assertEquals(PerformanceMode.SMART, UiSettings().performance)
        val prefs = InMemoryUiPreferences()
        prefs.update { it.copy(performance = PerformanceMode.ULTRA) }
        assertEquals(PerformanceMode.ULTRA, prefs.settings.value.performance)
    }
}
