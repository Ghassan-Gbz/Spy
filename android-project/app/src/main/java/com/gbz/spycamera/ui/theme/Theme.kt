package com.gbz.spycamera.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.gbz.spycamera.domain.ThemeMode

object GbzColors {
    val DeepBlack = Color(0xFF06070B)
    val CharcoalSurface = Color(0xFF10131E)
    val CharcoalElevated = Color(0xFF171C2B)
    val GlassBorder = Color(0x3360A5FA)
    val ElectricBlue = Color(0xFF2979FF)
    val VioletAccent = Color(0xFF8B5CF6)
    val CyanGlow = Color(0xFF22D3EE)
    val LiveGreen = Color(0xFF10B981)
    val ActiveCameraCrimson = Color(0xFFEF4444)
    val WarningAmber = Color(0xFFF59E0B)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
}

private val GbzDarkScheme = darkColorScheme(
    primary = GbzColors.ElectricBlue,
    secondary = GbzColors.VioletAccent,
    tertiary = GbzColors.CyanGlow,
    background = GbzColors.DeepBlack,
    surface = GbzColors.CharcoalSurface,
    surfaceVariant = GbzColors.CharcoalElevated,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = GbzColors.TextPrimary,
    onSurface = GbzColors.TextPrimary,
    onSurfaceVariant = GbzColors.TextSecondary,
    error = GbzColors.ActiveCameraCrimson
)

private val GbzLightScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    secondary = Color(0xFF7C3AED),
    tertiary = Color(0xFF0891B2),
    background = Color(0xFFF1F5F9),
    surface = Color.White,
    surfaceVariant = Color(0xFFE2E8F0),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    error = Color(0xFFDC2626)
)

private val GbzTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp
    )
)

@Composable
fun GbzSpyCameraTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (isDark) GbzDarkScheme else GbzLightScheme,
        typography = GbzTypography,
        content = content
    )
}
