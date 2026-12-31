package com.shizq.bika.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.shizq.bika.core.designsystem.theme.BikaTheme

internal data class ThemeAccent(val name: String, val argb: Int)

internal val ThemeAccentPresets = listOf(
    ThemeAccent("蓝", 0xFF356DFF.toInt()),
    ThemeAccent("青", 0xFF0EA5A5.toInt()),
    ThemeAccent("绿", 0xFF2E9E62.toInt()),
    ThemeAccent("黄", 0xFFC7920A.toInt()),
    ThemeAccent("橙", 0xFFFF7A2F.toInt()),
    ThemeAccent("红", 0xFFE5484D.toInt()),
    ThemeAccent("紫", 0xFF7C5CFC.toInt()),
    ThemeAccent("粉", 0xFFE05A8A.toInt()),
)

@Composable
fun SanyuanseTheme(
    darkTheme: Boolean,
    accentArgb: Int,
    content: @Composable () -> Unit,
) {
    // Build on Bika's typography/error colors, but replace its pink-tinted
    // Material scheme with neutral surfaces and one app-level accent.
    BikaTheme(darkTheme = darkTheme, dynamicColor = false) {
        val base = MaterialTheme.colorScheme
        val scheme = remember(darkTheme, accentArgb) {
            sanyuanseColorScheme(base, darkTheme, Color(accentArgb))
        }
        MaterialTheme(
            colorScheme = scheme,
            typography = MaterialTheme.typography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(2.dp),
                small = RoundedCornerShape(4.dp),
                medium = RoundedCornerShape(6.dp),
                large = RoundedCornerShape(8.dp),
                extraLarge = RoundedCornerShape(10.dp),
            ),
            content = content,
        )
    }
}

private fun sanyuanseColorScheme(
    base: androidx.compose.material3.ColorScheme,
    dark: Boolean,
    accent: Color,
): androidx.compose.material3.ColorScheme {
    val effectiveAccent = if (dark) lerp(accent, Color.White, 0.22f) else accent
    val onAccent = if (effectiveAccent.luminance() > 0.5f) Color(0xFF15171A) else Color.White
    val primaryContainer = if (dark) {
        lerp(Color(0xFF16181B), effectiveAccent, 0.28f)
    } else {
        lerp(Color.White, effectiveAccent, 0.14f)
    }
    val onPrimaryContainer = if (dark) {
        lerp(Color.White, effectiveAccent, 0.22f)
    } else {
        lerp(Color.Black, effectiveAccent, 0.45f)
    }
    val background = if (dark) Color(0xFF0F1012) else Color(0xFFFAFAFB)
    val onBackground = if (dark) Color(0xFFF1F2F4) else Color(0xFF17181A)
    val surfaceVariant = if (dark) Color(0xFF2C2F35) else Color(0xFFE9EAEE)
    val onSurfaceVariant = if (dark) Color(0xFFA5A8B0) else Color(0xFF5C6068)
    val outline = if (dark) Color(0xFF7A7E87) else Color(0xFF8A8D94)
    val outlineVariant = if (dark) Color(0xFF383B42) else Color(0xFFD8DADF)
    val secondary = if (dark) Color(0xFFC4C7CE) else Color(0xFF5E636B)
    val onSecondary = if (dark) Color(0xFF2A2D32) else Color.White
    val secondaryContainer = if (dark) Color(0xFF3D4148) else Color(0xFFE8EAEE)
    val onSecondaryContainer = if (dark) Color(0xFFE3E6EB) else Color(0xFF1E2125)

    return base.copy(
        primary = effectiveAccent,
        onPrimary = onAccent,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = secondary,
        onTertiary = onSecondary,
        tertiaryContainer = secondaryContainer,
        onTertiaryContainer = onSecondaryContainer,
        background = background,
        onBackground = onBackground,
        surface = background,
        onSurface = onBackground,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = outlineVariant,
        surfaceDim = if (dark) Color(0xFF0B0C0E) else Color(0xFFE5E6EA),
        surfaceBright = if (dark) Color(0xFF2C2F35) else Color.White,
        surfaceContainerLowest = if (dark) Color(0xFF090A0C) else Color.White,
        surfaceContainerLow = if (dark) Color(0xFF141518) else Color(0xFFF5F5F7),
        surfaceContainer = if (dark) Color(0xFF191B1F) else Color(0xFFEFF0F3),
        surfaceContainerHigh = if (dark) Color(0xFF22242A) else Color(0xFFE7E8EC),
        surfaceContainerHighest = if (dark) Color(0xFF2B2E35) else Color(0xFFDFE1E6),
        inverseSurface = if (dark) Color(0xFFE6E8EC) else Color(0xFF2A2C30),
        inverseOnSurface = if (dark) Color(0xFF202226) else Color(0xFFF4F5F7),
        inversePrimary = effectiveAccent,
        surfaceTint = effectiveAccent,
    )
}
