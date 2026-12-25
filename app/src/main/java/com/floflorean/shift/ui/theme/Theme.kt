package com.floflorean.shift.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

object ShiftType {
    val DisplayHero = TextStyle(
        fontSize = 52.sp,
        lineHeight = 46.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-1.8).sp,
        fontFeatureSettings = "tnum",
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both
        )
    )
    val TitleNav = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    )
    val SectionTitle = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    )
    val RowTitle = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    )
    val Body = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    )
    val Caption = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum"
    )
    val Micro = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum"
    )
}

private val AppTypography = Typography(
    titleLarge = ShiftType.TitleNav,
    titleMedium = ShiftType.SectionTitle,
    bodyLarge = ShiftType.RowTitle,
    bodyMedium = ShiftType.Body,
    bodySmall = ShiftType.Caption,
    labelSmall = ShiftType.Micro
)

@Immutable
data class ShiftColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceLow: Color,
    val surfaceCard: Color,
    val surfaceHigh: Color,
    val floatingPillBg: Color,
    val navIndicator: Color,
    val navIcon: Color,
    val divider: Color,
    val dividerStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSolid: Color,
    val onAccentSolid: Color,
    val accentSoft: Color,
    val accentOnSoft: Color,
    val neutralBadgeBg: Color,
    val neutralBadgeFg: Color,
    val amber: Color,
    val amberSoft: Color,
    val coral: Color,
    val coralSoft: Color
)

private val AmoledPalette = ShiftColors(
    isDark = true,
    bg = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceLow = Color(0xFF080A0C),
    surfaceCard = Color(0xFF0F1215),
    surfaceHigh = Color(0xFF171B20),
    floatingPillBg = Color(0xFF1A1D21).copy(alpha = 0.96f),
    navIndicator = Color.White.copy(alpha = 0.14f),
    navIcon = Color(0xFFFFFFFF),
    divider = Color.White.copy(alpha = 0.08f),
    dividerStrong = Color.White.copy(alpha = 0.16f),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF949BA3),
    textTertiary = Color(0xFF6E7680),
    accent = Color(0xFFA78BFA),
    accentSolid = Color(0xFF7C3AED),
    onAccentSolid = Color(0xFFFFFFFF),
    accentSoft = Color(0xFF1E1635),
    accentOnSoft = Color(0xFFDDD6FE),
    neutralBadgeBg = Color(0xFF1D2228),
    neutralBadgeFg = Color(0xFFB6BDC6),
    amber = Color(0xFFF59E0B),
    amberSoft = Color(0xFF291D06),
    coral = Color(0xFFFB7185),
    coralSoft = Color(0xFF2D0F16)
)

private val LightPalette = ShiftColors(
    isDark = false,
    bg = Color(0xFFF5F5F7),
    surface = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFFBFBFC),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFEFEFF3),
    floatingPillBg = Color(0xFFFFFFFF).copy(alpha = 0.96f),
    navIndicator = Color.Black.copy(alpha = 0.08f),
    navIcon = Color(0xFF111113),
    divider = Color.Black.copy(alpha = 0.08f),
    dividerStrong = Color.Black.copy(alpha = 0.16f),
    textPrimary = Color(0xFF111113),
    textSecondary = Color(0xFF63636A),
    textTertiary = Color(0xFF76767D),
    accent = Color(0xFF7C3AED),
    accentSolid = Color(0xFF7C3AED),
    onAccentSolid = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFEDE9FE),
    accentOnSoft = Color(0xFF5B21B6),
    neutralBadgeBg = Color(0xFFEAEAEE),
    neutralBadgeFg = Color(0xFF4F4F56),
    amber = Color(0xFFD97706),
    amberSoft = Color(0xFFFEF3C7),
    coral = Color(0xFFE11D48),
    coralSoft = Color(0xFFFFE4E6)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFA78BFA),
    onPrimary = Color(0xFF1E1042),
    primaryContainer = Color(0xFF1E1635),
    onPrimaryContainer = Color(0xFFDDD6FE),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF171B20),
    onSurfaceVariant = Color(0xFF949BA3),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF080A0C),
    surfaceContainer = Color(0xFF0F1215),
    surfaceContainerHigh = Color(0xFF171B20),
    surfaceContainerHighest = Color(0xFF20252C),
    outline = Color(0x29FFFFFF),
    outlineVariant = Color(0x14FFFFFF),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3B080A)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF7C3AED),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF5B21B6),
    background = Color(0xFFF5F5F7),
    onBackground = Color(0xFF111113),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111113),
    surfaceVariant = Color(0xFFEFEFF3),
    onSurfaceVariant = Color(0xFF63636A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFBFC),
    surfaceContainer = Color(0xFFF5F5F7),
    surfaceContainerHigh = Color(0xFFEFEFF3),
    surfaceContainerHighest = Color(0xFFE5E5EA),
    outline = Color(0x29000000),
    outlineVariant = Color(0x14000000),
    error = Color(0xFFE11D48),
    onError = Color(0xFFFFFFFF)
)

val LocalShiftColors = staticCompositionLocalOf { AmoledPalette }

object ShiftTheme {
    val colors: ShiftColors
        @Composable
        @ReadOnlyComposable
        get() = LocalShiftColors.current
}

@Composable
fun ShiftTheme(
    darkAmoled: Boolean,
    content: @Composable () -> Unit
) {
    val customColors = if (darkAmoled) AmoledPalette else LightPalette
    val scheme = if (darkAmoled) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalShiftColors provides customColors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            content = content
        )
    }
}
