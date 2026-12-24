package com.imjeex.masar.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imjeex.masar.R

/** Warm paper by day: the same family as iRead, so the two can become one app. */
private val Day = lightColorScheme(
    primary = Color(0xFFF2C95F), onPrimary = Color(0xFF3B2A1C), primaryContainer = Color(0xFFFBE8B8), onPrimaryContainer = Color(0xFF4A3524),
    secondary = Color(0xFF4A3524), onSecondary = Color(0xFFFFFBF3), secondaryContainer = Color(0xFFE6EBD6), onSecondaryContainer = Color(0xFF33451F),
    tertiary = Color(0xFF5B7740), onTertiary = Color.White, tertiaryContainer = Color(0xFFE6EBD6), onTertiaryContainer = Color(0xFF33451F),
    background = Color(0xFFF6EEE1), onBackground = Color(0xFF3B2A1C), surface = Color(0xFFF6EEE1), onSurface = Color(0xFF3B2A1C), onSurfaceVariant = Color(0xFF665040),
    surfaceContainerLowest = Color(0xFFFFFBF3), surfaceContainerLow = Color(0xFFF6EEE1), surfaceContainer = Color(0xFFFFFBF3), surfaceContainerHigh = Color(0xFFF1E6D3), surfaceContainerHighest = Color(0xFFE9DBC4),
    outline = Color(0xFF85705B), outlineVariant = Color(0xFFE5D8C3), error = Color(0xFFA33B2A), onError = Color.White,
    inverseSurface = Color(0xFF3B2A1C), inverseOnSurface = Color(0xFFF6EEE1), inversePrimary = Color(0xFFF2C95F),
)

/** The paper takes a little of the view he chose: 1 dawn, 3 golden afternoon, 5 rain. */
private fun paper(back: Long, card: Long, high: Long, highest: Long, line: Long, green: Long, greenBox: Long, onBox: Long) = Day.copy(
    background = Color(back), surface = Color(back), surfaceContainerLow = Color(back), inverseOnSurface = Color(back), surfaceContainer = Color(card), surfaceContainerLowest = Color(card), surfaceContainerHigh = Color(high), surfaceContainerHighest = Color(highest), outlineVariant = Color(line),
    tertiary = Color(green), secondaryContainer = Color(greenBox), tertiaryContainer = Color(greenBox), onSecondaryContainer = Color(onBox), onTertiaryContainer = Color(onBox))
private val Dawn = paper(0xFFF4E9EA, 0xFFFFFAF9, 0xFFEFDFE0, 0xFFE6D2D4, 0xFFE4D3D4, 0xFF7A5F86, 0xFFEADFEE, 0xFF463353)
private val Gold = paper(0xFFFAEBD2, 0xFFFFFAEE, 0xFFF6E1BD, 0xFFEFD5A8, 0xFFEBD6B2, 0xFF8A5A1E, 0xFFF9E3B4, 0xFF55350D)
private val Rain = paper(0xFFE8EDEC, 0xFFFAFCFB, 0xFFDDE6E4, 0xFFCDD9D6, 0xFFD1DBD9, 0xFF2F6A62, 0xFFD3E6E0, 0xFF16423C)

/** The navy of the village at night. */
private val Night = darkColorScheme(
    primary = Color(0xFFF2C95F), onPrimary = Color(0xFF2A2012), primaryContainer = Color(0xFF4A3E22), onPrimaryContainer = Color(0xFFFBE8B8),
    secondary = Color(0xFFF7E8CB), onSecondary = Color(0xFF162236), secondaryContainer = Color(0xFF2C4238), onSecondaryContainer = Color(0xFFCFE3BC),
    tertiary = Color(0xFFA5C287), onTertiary = Color(0xFF16210F), tertiaryContainer = Color(0xFF2C4238), onTertiaryContainer = Color(0xFFCFE3BC),
    background = Color(0xFF111B2C), onBackground = Color(0xFFF3EADB), surface = Color(0xFF111B2C), onSurface = Color(0xFFF3EADB), onSurfaceVariant = Color(0xFFBEC5D2),
    surfaceContainerLowest = Color(0xFF1B283D), surfaceContainerLow = Color(0xFF111B2C), surfaceContainer = Color(0xFF1B283D), surfaceContainerHigh = Color(0xFF26364F), surfaceContainerHighest = Color(0xFF31445F),
    outline = Color(0xFF8C99AE), outlineVariant = Color(0xFF2C3B53), error = Color(0xFFF0A595), onError = Color(0xFF3B120A),
    inverseSurface = Color(0xFFF3EADB), inverseOnSurface = Color(0xFF111B2C), inversePrimary = Color(0xFF6B5416),
)

private fun between(a: ColorScheme, b: ColorScheme, u: Float): ColorScheme = if (u <= 0f) a else if (u >= 1f) b else a.copy(
    primaryContainer = lerp(a.primaryContainer, b.primaryContainer, u), onPrimaryContainer = lerp(a.onPrimaryContainer, b.onPrimaryContainer, u),
    secondary = lerp(a.secondary, b.secondary, u), secondaryContainer = lerp(a.secondaryContainer, b.secondaryContainer, u), onSecondaryContainer = lerp(a.onSecondaryContainer, b.onSecondaryContainer, u),
    tertiary = lerp(a.tertiary, b.tertiary, u), onTertiary = lerp(a.onTertiary, b.onTertiary, u),
    background = lerp(a.background, b.background, u), onBackground = lerp(a.onBackground, b.onBackground, u), surface = lerp(a.surface, b.surface, u), onSurface = lerp(a.onSurface, b.onSurface, u), onSurfaceVariant = lerp(a.onSurfaceVariant, b.onSurfaceVariant, u),
    surfaceContainer = lerp(a.surfaceContainer, b.surfaceContainer, u), surfaceContainerHigh = lerp(a.surfaceContainerHigh, b.surfaceContainerHigh, u), surfaceContainerHighest = lerp(a.surfaceContainerHighest, b.surfaceContainerHighest, u),
    outline = lerp(a.outline, b.outline, u), outlineVariant = lerp(a.outlineVariant, b.outlineVariant, u),
)

@OptIn(ExperimentalTextApi::class)
private fun face(res: Int, vararg weights: Int) = FontFamily(weights.map { Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
private val TitleFont = face(R.font.markazi_text, 700)
private val UiFont = face(R.font.vazirmatn, 400, 500, 600)

// Arabic letters are joined: spacing is always 0
private fun title(size: Int, line: Int) = TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)
private fun ui(size: Int, line: Int, weight: Int = 400) = TextStyle(fontFamily = UiFont, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)
private val Type = Typography(
    displayLarge = ui(64, 76, 600), displayMedium = title(38, 44), displaySmall = title(36, 42),
    headlineLarge = title(32, 38), headlineMedium = title(28, 34), headlineSmall = title(25, 30),
    titleLarge = title(25, 30), titleMedium = ui(16, 24, 500), titleSmall = ui(14, 22, 500),
    bodyLarge = ui(16, 26), bodyMedium = ui(14, 22), bodySmall = ui(13, 20),
    labelLarge = ui(16, 24, 600), labelMedium = ui(13, 20, 500), labelSmall = ui(12, 18, 500),
)
private val Corners = Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), RoundedCornerShape(16.dp), RoundedCornerShape(24.dp), RoundedCornerShape(28.dp))

@Composable
fun MasarTheme(night: Boolean, scene: Int = 0, content: @Composable () -> Unit) {
    val u by animateFloatAsState(if (night) 1f else 0f, tween(900), label = "night")
    MaterialTheme(between(when (scene) { 1 -> Dawn; 3 -> Gold; 5 -> Rain; else -> Day }, Night, u), Corners, Type, content)
}
