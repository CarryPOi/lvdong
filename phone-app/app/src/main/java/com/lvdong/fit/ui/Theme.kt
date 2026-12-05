package com.lvdong.fit.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun LvdongTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = AccentColor,
        onPrimary = Color(0xFF06121F),
        secondary = InfoColor,
        onSecondary = Color(0xFF06121F),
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
