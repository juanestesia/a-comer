@file:OptIn(ExperimentalTextApi::class)

package com.casa.alacomida.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.casa.alacomida.R

/** Paleta: noche oscura + pasteles vibrantes. */
object Pal {
    val Night = Color(0xFF15121F)
    val Surface = Color(0xFF221D33)
    val Surface2 = Color(0xFF2E2645)
    val Ink = Color(0xFFF7F3FF)
    val Muted = Color(0xFFC3BADB)
    val Dark = Color(0xFF231A2E)   // texto sobre pasteles
    val Peach = Color(0xFFFFB38A)
    val Coral = Color(0xFFFF8A7A)
    val Pink = Color(0xFFFF9EC7)
    val Lavender = Color(0xFFB9A4FF)
    val Violet = Color(0xFF8B6CF6)
    val Mint = Color(0xFF8EF0C9)
    val Sky = Color(0xFF8FD3FF)
    val Butter = Color(0xFFFFE08A)
    val Teal = Color(0xFF5FD8C8)
    val Cream = Color(0xFFFFF4E8)
}

private fun vf(res: Int, w: Int) =
    Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Fredoka = FontFamily(vf(R.font.fredoka, 500), vf(R.font.fredoka, 600), vf(R.font.fredoka, 700))
val Nunito = FontFamily(vf(R.font.nunito, 400), vf(R.font.nunito, 600), vf(R.font.nunito, 700), vf(R.font.nunito, 800))

private fun TextStyle.n() = copy(fontFamily = Nunito)
private fun TextStyle.f() = copy(fontFamily = Fredoka)

private val base = Typography()
private val AppTypography = Typography(
    displayLarge = base.displayLarge.f(), displayMedium = base.displayMedium.f(), displaySmall = base.displaySmall.f(),
    headlineLarge = base.headlineLarge.f(), headlineMedium = base.headlineMedium.f(), headlineSmall = base.headlineSmall.f(),
    titleLarge = base.titleLarge.f(), titleMedium = base.titleMedium.f(), titleSmall = base.titleSmall.f(),
    bodyLarge = base.bodyLarge.n(), bodyMedium = base.bodyMedium.n(), bodySmall = base.bodySmall.n(),
    labelLarge = base.labelLarge.f(), labelMedium = base.labelMedium.n(), labelSmall = base.labelSmall.n(),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Pal.Peach, onPrimary = Pal.Dark,
            secondary = Pal.Lavender, onSecondary = Pal.Dark,
            background = Pal.Night, onBackground = Pal.Ink,
            surface = Pal.Surface, onSurface = Pal.Ink,
            surfaceVariant = Pal.Surface2, onSurfaceVariant = Pal.Muted,
            error = Color(0xFFFF8A9A), errorContainer = Color(0xFF45203A), onErrorContainer = Color(0xFFFFD9E2),
        ),
        typography = AppTypography,
        content = content,
    )
}
