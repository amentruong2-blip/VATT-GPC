package com.vatt.gpc.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VattColorScheme = darkColorScheme(
    primary = VattPrimary,
    secondary = VattSecondary,
    background = VattBackground,
    surface = VattSurface,
    surfaceVariant = VattCard,
    onPrimary = VattTextPrimary,
    onSecondary = VattBackground,
    onBackground = VattTextPrimary,
    onSurface = VattTextPrimary,
    onSurfaceVariant = VattTextSecondary,
    error = VattError
)

private val VattShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VattGpcTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VattColorScheme,
        typography = Typography(),
        shapes = VattShapes,
        content = content
    )
}
