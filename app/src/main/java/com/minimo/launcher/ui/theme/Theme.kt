package com.minimo.launcher.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.minimo.launcher.ui.theme.LcdMetroColors.Background
import com.minimo.launcher.ui.theme.LcdMetroColors.Ink
import com.minimo.launcher.ui.theme.LcdMetroColors.OnTile
import com.minimo.launcher.ui.theme.LcdMetroColors.Tile
import com.minimo.launcher.ui.theme.LcdMetroColors.TileHover

private val MetroColorScheme = lightColorScheme(
    primary = Tile,
    onPrimary = OnTile,
    primaryContainer = TileHover,
    onPrimaryContainer = OnTile,
    background = Background,
    onBackground = Ink,
    surface = Background,
    onSurface = Ink,
    surfaceVariant = TileHover,
    onSurfaceVariant = Ink
)

/** Applies the design palette and lets Android draw the system bars. */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Background.toArgb()
            window.navigationBarColor = Background.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = true
            controller.isAppearanceLightNavigationBars = true
        }
    }
    MaterialTheme(
        colorScheme = MetroColorScheme,
        typography = MetroTypography,
        content = content
    )
}
