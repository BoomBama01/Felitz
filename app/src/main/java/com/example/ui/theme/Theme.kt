package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = SlateInk,
    primaryContainer = CyanDarkContainer,
    onPrimaryContainer = CyanSoftContainer,
    secondary = AmberAccent,
    onSecondary = SlateInk,
    secondaryContainer = AmberDarkContainer,
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = EmeraldValid,
    background = SlateInk,
    onBackground = DarkOnSurface,
    surface = SlateSurfaceDark,
    onSurface = DarkOnSurface,
    surfaceVariant = SlateCardDark,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = SlateBorderDark
)

private val LightColorScheme = lightColorScheme(
    primary = CyanDeep,
    onPrimary = Color.White,
    primaryContainer = CyanSoftContainer,
    onPrimaryContainer = Color(0xFF083344),
    secondary = AmberDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = EmeraldValid,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = Color(0xFFCBD5E1)
)

@Composable
fun FelikTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
