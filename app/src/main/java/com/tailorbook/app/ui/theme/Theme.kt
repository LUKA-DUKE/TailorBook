package com.tailorbook.app.ui.theme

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
import com.tailorbook.app.data.ThemeMode

/*
 * Palette (hex) and why:
 *  Primary   #0B6E4F  deep green: calm, readable in sunlight, local feel. White text 6.4:1.
 *  Secondary #8A4B2A  terracotta brown: warm accent for money and secondary actions.
 *  Tertiary  #F2A541  gold: highlight for "Ready" and badges.
 *  Error     #B3261E  red: overdue and unpaid.
 *  Surface   #FBFAF7  warm off-white: less glare than pure white, saves eyes in a bright shop.
 */
private val Green = Color(0xFF0B6E4F)
private val GreenLight = Color(0xFF7FD8B3)
private val Terracotta = Color(0xFF8A4B2A)
private val Gold = Color(0xFFF2A541)

private val LightColors = lightColorScheme(
    primary = Green, onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFE0), onPrimaryContainer = Color(0xFF00382A),
    secondary = Terracotta, onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDCC9), onSecondaryContainer = Color(0xFF341100),
    tertiary = Color(0xFF7A5300), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDEA8), onTertiaryContainer = Color(0xFF271900),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFFBFAF7), onBackground = Color(0xFF1C1B1A),
    surface = Color(0xFFFBFAF7), onSurface = Color(0xFF1C1B1A),
    surfaceVariant = Color(0xFFE9E4DA), onSurfaceVariant = Color(0xFF4A4740),
    surfaceContainer = Color(0xFFF1EEE7),
    surfaceContainerHigh = Color(0xFFEBE7DF),
    outline = Color(0xFF7A766E),
)

private val DarkColors = darkColorScheme(
    primary = GreenLight, onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF005139), onPrimaryContainer = Color(0xFFCDEFE0),
    secondary = Color(0xFFFFB68F), onSecondary = Color(0xFF552000),
    secondaryContainer = Color(0xFF6E3516), onSecondaryContainer = Color(0xFFFFDCC9),
    tertiary = Gold, onTertiary = Color(0xFF412D00),
    tertiaryContainer = Color(0xFF5D4200), onTertiaryContainer = Color(0xFFFFDEA8),
    error = Color(0xFFF2B8B5), onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF121413), onBackground = Color(0xFFE4E2DD),
    surface = Color(0xFF121413), onSurface = Color(0xFFE4E2DD),
    surfaceVariant = Color(0xFF3F4943), onSurfaceVariant = Color(0xFFBFC9C2),
    surfaceContainer = Color(0xFF1E201F),
    surfaceContainerHigh = Color(0xFF282A29),
    outline = Color(0xFF89938C),
)

// Device system font (Roboto on Android): nothing downloaded, already on the phone.
// To use a custom font, drop .ttf files in res/font and replace FontFamily.Default.
private val AppFont = FontFamily.Default

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = AppFont, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = AppFont, fontSize = 16.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = AppFont, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    labelMedium = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp),
)

@Composable
fun TailorBookTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = AppTypography, content = content)
}
