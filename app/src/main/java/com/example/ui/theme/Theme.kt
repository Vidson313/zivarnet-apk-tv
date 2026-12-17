package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val ZivarnetDarkColorScheme = darkColorScheme(
    primary = CinemaGold,
    onPrimary = CinemaBackground,
    primaryContainer = CinemaGoldDark,
    onPrimaryContainer = CinemaTextPrimary,
    secondary = CinemaCyan,
    onSecondary = CinemaBackground,
    secondaryContainer = CinemaCyanDark,
    onSecondaryContainer = CinemaTextPrimary,
    background = CinemaBackground,
    onBackground = CinemaTextPrimary,
    surface = CinemaSurface,
    onSurface = CinemaTextPrimary,
    surfaceVariant = CinemaSurfaceElevated,
    onSurfaceVariant = CinemaTextSecondary,
    error = CinemaErrorRed,
    onError = CinemaBackground,
    outline = CinemaBorder,
)

@Composable
fun ZivarnetTvTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = ZivarnetDarkColorScheme,
            typography = TvTypography,
            content = content,
        )
    }
}
