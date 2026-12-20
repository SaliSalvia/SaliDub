package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val SalviaDarkColorScheme = darkColorScheme(
    primary = WaveOriginalTeal,
    onPrimary = StudioObsidian,
    primaryContainer = WaveOriginalTealDim,
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = WaveRecordCoral,
    onSecondary = Color(0xFF1F060A),
    secondaryContainer = Color(0xFF4C1120),
    onSecondaryContainer = Color(0xFFFFE4E6),
    tertiary = TrackMusicAmber,
    onTertiary = Color(0xFF1F1402),
    tertiaryContainer = TrackMusicAmberDim,
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = StudioObsidian,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighest,
    surfaceContainerHighest = Color(0xFF28374E),
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = StudioDanger,
    onError = Color(0xFF2D0A0A),
)

val SalviaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SalviaDubTheme(
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    // Enforce full Persian RTL layout direction across the studio UI
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = SalviaDarkColorScheme,
            typography = Typography,
            shapes = SalviaShapes,
            content = content,
        )
    }
}
