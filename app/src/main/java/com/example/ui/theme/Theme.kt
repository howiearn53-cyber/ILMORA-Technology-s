package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme =
  darkColorScheme(
    primary = AasaniOrangeBright,
    onPrimary = AasaniBlueDeep,
    secondary = AasaniBlueMid,
    onSecondary = IlmoraWhite,
    tertiary = AasaniBluePrimary,
    background = IlmoraDarkBg,
    onBackground = IlmoraWhite,
    surface = IlmoraDarkSurface,
    onSurface = IlmoraWhite,
    surfaceVariant = AasaniBlueDeep,
    onSurfaceVariant = ColorTokens.DarkMutedText,
    outline = AasaniBlueMid,
    error = IlmoraErrorRed,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = AasaniBluePrimary,
    onPrimary = IlmoraWhite,
    secondary = AasaniOrangePrimary,
    onSecondary = IlmoraWhite,
    tertiary = AasaniBlueMid,
    background = AasaniBgSoftBlue,
    onBackground = IlmoraSlateText,
    surface = IlmoraWhite,
    onSurface = IlmoraSlateText,
    surfaceVariant = AasaniSurfaceFrost,
    onSurfaceVariant = IlmoraMutedText,
    outline = AasaniBorderBlue,
    error = IlmoraErrorRed,
  )

private object ColorTokens {
  val DarkMutedText = Color(0xFFCBD5E1)
}

@Composable
fun IlmoraTheme(
  darkTheme: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
