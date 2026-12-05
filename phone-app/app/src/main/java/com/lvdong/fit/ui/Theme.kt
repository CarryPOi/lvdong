package com.lvdong.fit.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun LvdongTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = AccentColor,
        onPrimary = Color.White,
        secondary = AccentColor,
        onSecondary = Color.White,
        background = BgColor,
        onBackground = TextPrimary,
        surface = CardColor,
        onSurface = TextPrimary,
        surfaceVariant = CardColor2,
        onSurfaceVariant = TextSecondary,
        outline = StrokeColor,
        error = DangerColor,
        onError = Color.White
    )
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}
