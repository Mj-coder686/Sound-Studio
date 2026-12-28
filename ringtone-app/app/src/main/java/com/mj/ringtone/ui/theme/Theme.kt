// OWNER: frontend
package com.mj.ringtone.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalYinFangAccent = staticCompositionLocalOf { YinFangAccentPreset.DEEP_BLUE }

/** 超大圆角 squircle 风格圆角规范 */
val YinFangShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun YinFangTheme(
    accentPreset: YinFangAccentPreset = YinFangAccentPreset.DEEP_BLUE,
    content: @Composable () -> Unit
) {
    val colorScheme = lightColorScheme(
        primary = accentPreset.primaryDeep,
        onPrimary = YinFangColors.TextOnPrimary,
        primaryContainer = accentPreset.softTint,
        onPrimaryContainer = accentPreset.primaryDeep,
        secondary = YinFangColors.TextSecondary,
        onSecondary = YinFangColors.PureWhite,
        secondaryContainer = YinFangColors.GlassTrack,
        onSecondaryContainer = YinFangColors.TextPrimary,
        background = YinFangColors.CanvasWhite,
        onBackground = YinFangColors.TextPrimary,
        surface = YinFangColors.PureWhite,
        onSurface = YinFangColors.TextPrimary,
        surfaceVariant = YinFangColors.GlassTrack,
        onSurfaceVariant = YinFangColors.TextSecondary,
        error = YinFangColors.ErrorFg,
        onError = YinFangColors.PureWhite,
        errorContainer = YinFangColors.ErrorBg,
        onErrorContainer = YinFangColors.ErrorFg,
        outline = YinFangColors.GlassBorderSubtle
    )

    CompositionLocalProvider(LocalYinFangAccent provides accentPreset) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = YinFangTypography,
            shapes = YinFangShapes,
            content = content
        )
    }
}
