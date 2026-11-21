package com.ayan.agent.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val LocalAppDarkTheme = staticCompositionLocalOf { false }

data class AccentPreset(
    val id: String,
    val label: String,
    val previewColor: Color
)

val AppAccentPresets = listOf(
    AccentPreset("dynamic", "Phone Color", PurplePrimary),
    AccentPreset("purple", "Purple", Color(0xFF7C3AED)),
    AccentPreset("blue", "Ocean", Color(0xFF2563EB)),
    AccentPreset("teal", "Teal", Color(0xFF0D9488)),
    AccentPreset("rose", "Rose", Color(0xFFE11D48)),
    AccentPreset("amber", "Amber", Color(0xFFD97706))
)

private fun presetColors(accentTheme: String, isDark: Boolean): ColorScheme {
    val (primary, primaryContainer, onPrimaryContainer, secondary) = when (accentTheme) {
        "blue" -> if (isDark) {
            listOf(Color(0xFF60A5FA), Color(0xFF1E3A8A), Color(0xFFDBEAFE), Color(0xFF38BDF8))
        } else {
            listOf(Color(0xFF2563EB), Color(0xFFDBEAFE), Color(0xFF1E3A8A), Color(0xFF0284C7))
        }
        "teal" -> if (isDark) {
            listOf(Color(0xFF2DD4BF), Color(0xFF134E4A), Color(0xFFCCFBF1), Color(0xFF38BDF8))
        } else {
            listOf(Color(0xFF0D9488), Color(0xFFCCFBF1), Color(0xFF134E4A), Color(0xFF0891B2))
        }
        "rose" -> if (isDark) {
            listOf(Color(0xFFFB7185), Color(0xFF881337), Color(0xFFFFE4E6), Color(0xFFF472B6))
        } else {
            listOf(Color(0xFFE11D48), Color(0xFFFFE4E6), Color(0xFF881337), Color(0xFFDB2777))
        }
        "amber" -> if (isDark) {
            listOf(Color(0xFFFBBF24), Color(0xFF78350F), Color(0xFFFEF3C7), Color(0xFFF59E0B))
        } else {
            listOf(Color(0xFFD97706), Color(0xFFFEF3C7), Color(0xFF78350F), Color(0xFFEA580C))
        }
        else -> if (isDark) {
            listOf(Color(0xFFA78BFA), Color(0xFF3B1D7A), Color(0xFFEDE9FE), Color(0xFF38BDF8))
        } else {
            listOf(PurplePrimary, PurpleContainer, PurpleDeep, Color(0xFF0284C7))
        }
    }

    return if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF090D16),
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = Color(0xFF090D16),
            tertiary = Color(0xFF38BDF8),
            background = DarkBackground,
            onBackground = DarkOnSurface,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceMuted,
            surfaceContainerLowest = Color(0xFF070A0F),
            surfaceContainerLow = Color(0xFF0F141E),
            surfaceContainer = DarkSurface,
            surfaceContainerHigh = Color(0xFF182030),
            surfaceContainerHighest = Color(0xFF212B3F),
            outlineVariant = DarkOutline,
            error = Color(0xFFF87171)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = Color.White,
            tertiary = Color(0xFF0284C7),
            background = WhiteBase,
            onBackground = OnSurfaceDark,
            surface = SurfaceWhite,
            onSurface = OnSurfaceDark,
            surfaceVariant = Color(0xFFEEF2F7),
            onSurfaceVariant = OnSurfaceMuted,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF8FAFC),
            surfaceContainer = Color(0xFFF1F5F9),
            surfaceContainerHigh = Color(0xFFE2E8F0),
            surfaceContainerHighest = Color(0xFFCBD5E1),
            outlineVariant = DividerLight,
            error = ErrorRed
        )
    }
}

@Composable
fun resolveAppDarkTheme(themeMode: String): Boolean = when (themeMode) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun AyanAgentTheme(
    themeMode: String = "system",
    accentTheme: String = "dynamic",
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isDark = resolveAppDarkTheme(themeMode)
    val colorScheme = remember(accentTheme, isDark, context) {
        if (accentTheme == "dynamic" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            presetColors(accentTheme, isDark)
        }
    }

    CompositionLocalProvider(LocalAppDarkTheme provides isDark) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
