package com.vstechlabs.workshop.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vstechlabs.workshop.R
import com.vstechlabs.workshop.data.PHONE
import com.vstechlabs.workshop.data.Settings
import com.vstechlabs.workshop.logic.Palette
import com.vstechlabs.workshop.logic.Shades

fun rgb(c: Int) = Color(0xFF000000 or c.toLong())

/**
 * How the shades map to Material's names: tertiary = the accent of the main button, inverseSurface = the deep
 * coloured card. With the phone's colours those names give a matching pair too.
 */
private fun scheme(s: Shades, dark: Boolean): ColorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = rgb(s.main), onPrimary = rgb(s.onMain), primaryContainer = rgb(s.tint), onPrimaryContainer = rgb(s.ink),
    secondary = rgb(s.main), onSecondary = rgb(s.onMain), secondaryContainer = rgb(s.tint), onSecondaryContainer = rgb(s.ink),
    tertiary = rgb(s.accent), onTertiary = rgb(s.onAccent), inverseSurface = rgb(s.hero), inverseOnSurface = rgb(s.onHero), inversePrimary = rgb(s.accent),
    background = rgb(s.back), onBackground = rgb(s.ink), surface = rgb(s.back), onSurface = rgb(s.ink), surfaceVariant = rgb(s.tint), onSurfaceVariant = rgb(s.soft),
    surfaceTint = rgb(s.main), surfaceContainerLowest = rgb(s.back), surfaceContainerLow = rgb(s.card), surfaceContainer = rgb(s.card), surfaceContainerHigh = rgb(s.card),
    surfaceContainerHighest = rgb(s.tint), outline = rgb(s.soft), outlineVariant = rgb(s.line),
)

@OptIn(ExperimentalTextApi::class)
private val Jakarta = FontFamily(listOf(500, 600, 700, 800).map { w ->
    Font(R.font.jakarta, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
})

private val Type = Typography().run {
    fun TextStyle.face(w: Int) = copy(fontFamily = Jakarta, fontWeight = FontWeight(w), letterSpacing = letterSpacing * 0)
    copy(
        headlineMedium = headlineMedium.face(800), headlineSmall = headlineSmall.face(800), titleLarge = titleLarge.face(800),
        titleMedium = titleMedium.face(700), titleSmall = titleSmall.face(700), bodyLarge = bodyLarge.face(500), bodyMedium = bodyMedium.face(500),
        bodySmall = bodySmall.face(500), labelLarge = labelLarge.face(700), labelMedium = labelMedium.face(700), labelSmall = labelSmall.face(700),
    )
}

private val Round = Shapes(
    extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp), large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(28.dp),
)

val phoneColours get() = Build.VERSION.SDK_INT >= 31

@Composable
fun isDark(p: Settings) = when (p.dark) {
    "LIGHT" -> false
    "DARK" -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun AppTheme(p: Settings, content: @Composable () -> Unit) {
    val dark = isDark(p)
    val ctx = LocalContext.current
    val colours = remember(p.theme, dark, ctx) {
        if (p.theme == PHONE && phoneColours) (if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx))
        else scheme(Palette.find(p.theme).shades(dark), dark)
    }
    MaterialTheme(colours, shapes = Round, typography = Type, content = content)
}
