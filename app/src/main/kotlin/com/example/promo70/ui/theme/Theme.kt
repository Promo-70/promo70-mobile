package com.example.promo70.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val KarsysLightColorScheme = lightColorScheme(
    primary = KarsysTurquoise,
    onPrimary = KarsysWhite,
    primaryContainer = KarsysSurfacePrimarySoft,
    onPrimaryContainer = KarsysTurquoise,
    secondary = KarsysBurgundy,
    onSecondary = KarsysWhite,
    secondaryContainer = KarsysSurfaceSecondarySoft,
    onSecondaryContainer = KarsysBurgundy,
    tertiary = KarsysSilverGray,
    onTertiary = KarsysBlack,
    background = KarsysSurfaceApp,
    onBackground = KarsysBlack,
    surface = KarsysWhite,
    onSurface = KarsysBlack,
    surfaceVariant = KarsysSurfaceSubtle,
    onSurfaceVariant = KarsysTextSecondary,
    outline = KarsysBorderDefault,
    outlineVariant = KarsysBorderHairline,
    error = KarsysBurgundy,
    onError = KarsysWhite,
    errorContainer = KarsysSurfaceSecondarySoft,
    onErrorContainer = KarsysBurgundy
)

private val KarsysDarkColorScheme = darkColorScheme(
    primary = KarsysDarkPrimary,
    onPrimary = KarsysBlack,
    primaryContainer = KarsysTurquoise,
    onPrimaryContainer = KarsysWhite,
    secondary = KarsysDarkSecondary,
    onSecondary = KarsysWhite,
    secondaryContainer = KarsysBurgundy,
    onSecondaryContainer = KarsysWhite,
    tertiary = KarsysSilverGray,
    onTertiary = KarsysBlack,
    background = KarsysDarkBackground,
    onBackground = KarsysWhite,
    surface = KarsysDarkSurface,
    onSurface = KarsysWhite,
    surfaceVariant = KarsysDarkSurfaceSubtle,
    onSurfaceVariant = KarsysSilverGray,
    outline = KarsysSilverGray,
    outlineVariant = KarsysDarkSurfaceSubtle,
    error = KarsysDarkSecondary,
    onError = KarsysWhite
)

/**
 * Tema principal de Karsys Motriz basado estrictamente en los tokens oficiales de marca
 * y la familia tipográfica `gg sans`.
 */
@Composable
fun Promo70Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme && !dynamicColor) {
        KarsysDarkColorScheme
    } else {
        KarsysLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
