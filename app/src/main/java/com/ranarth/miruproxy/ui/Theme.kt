package com.ranarth.miruproxy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val SuccessColor = Color(0xFF4CAF7A)
val FailedColor = Color(0xFFE5737F)
val FallbackColor = Color(0xFFE0B332)
val TimeoutColor = Color(0xFFEF8A3C)

private val Light = lightColorScheme(
    primary = Color(0xFF7C5CDB), onPrimary = Color.White,
    primaryContainer = Color(0xFFE7DEFF), onPrimaryContainer = Color(0xFF2A1765),
    secondary = Color(0xFF9C86D9), secondaryContainer = Color(0xFFEDE7FF), onSecondaryContainer = Color(0xFF2E2460),
    background = Color(0xFFF7F4FF), onBackground = Color(0xFF29224A),
    surface = Color(0xFFFEFCFF), onSurface = Color(0xFF29224A),
    surfaceVariant = Color(0xFFF0EBFC), onSurfaceVariant = Color(0xFF655D85),
    surfaceContainer = Color(0xFFFEFCFF), surfaceContainerHigh = Color(0xFFF5F1FF), surfaceContainerHighest = Color(0xFFF0EBFC),
    outline = Color(0xFFBDB0E3), outlineVariant = Color(0xFFE3DBF7), error = Color(0xFFC9485B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB9A2FF), onPrimary = Color(0xFF2A1765),
    primaryContainer = Color(0xFF47367F), onPrimaryContainer = Color(0xFFEDE7FF),
    secondary = Color(0xFF9D8EC4), secondaryContainer = Color(0xFF3B3160), onSecondaryContainer = Color(0xFFEDE7FF),
    background = Color(0xFF17122B), onBackground = Color(0xFFF3F0FA),
    surface = Color(0xFF241D40), onSurface = Color(0xFFF3F0FA),
    surfaceVariant = Color(0xFF2E2650), onSurfaceVariant = Color(0xFFC5BCE0),
    surfaceContainer = Color(0xFF241D40), surfaceContainerHigh = Color(0xFF2B234A), surfaceContainerHighest = Color(0xFF332A56),
    outline = Color(0xFF6A5E94), outlineVariant = Color(0xFF3D3362), error = Color(0xFFFF9AA8),
)

@Composable
fun MiruTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)),
        content = content,
    )
}
