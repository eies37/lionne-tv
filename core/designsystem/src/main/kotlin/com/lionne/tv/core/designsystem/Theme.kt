package com.lionne.tv.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/**
 * Identité visuelle de l'application. Changer de marque (couleurs, nom) se fait ici,
 * sans toucher aux écrans : ils lisent tous [LocalBrand] et le thème Material.
 */
@Immutable
data class BrandConfig(
    val appName: String,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val background: Color,
    val surface: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
) {
    companion object {
        /** Palette Clairine : cyan et violet sur fond nuit. */
        val Lionne = BrandConfig(
            appName = "Clairine TV",
            primary = Color(0xFF63DFFF),
            onPrimary = Color(0xFF061525),
            accent = Color(0xFFA78BFA),
            background = Color(0xFF060B18),
            surface = Color(0xFF14233D),
            onSurface = Color(0xFFF1F6FF),
            onSurfaceMuted = Color(0xFFA9BBD3),
        )
    }
}

val LocalBrand = staticCompositionLocalOf { BrandConfig.Lionne }

@Composable
fun LionneTheme(
    brand: BrandConfig = BrandConfig.Lionne,
    content: @Composable () -> Unit,
) {
    val colors = darkColorScheme(
        primary = brand.primary,
        onPrimary = brand.onPrimary,
        background = brand.background,
        onBackground = brand.onSurface,
        surface = brand.surface,
        onSurface = brand.onSurface,
        onSurfaceVariant = brand.onSurfaceMuted,
    )
    CompositionLocalProvider(LocalBrand provides brand) {
        MaterialTheme(colorScheme = colors) {
            CompositionLocalProvider(LocalContentColor provides brand.onSurface, content = content)
        }
    }
}
