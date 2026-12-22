package co.rutaband.app.ui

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
import androidx.compose.ui.unit.sp
import co.rutaband.app.R

/** Solo para lo conectado, lo completado y la flecha del logo. */
val Connected = Color(0xFF00FF78)

private val Colors = darkColorScheme(
    primary = Color.White, onPrimary = Color.Black,
    background = Color.Black, onBackground = Color.White,
    surface = Color.Black, onSurface = Color.White, onSurfaceVariant = Color(0xFFC4C7CB),
    surfaceContainer = Color(0xFF1D1F21), surfaceContainerHighest = Color.Black,
    outline = Color(0xFF8B9096), outlineVariant = Color(0xFF2B2D30),
)

@OptIn(ExperimentalTextApi::class)
private fun overpass(weight: Int) =
    Font(R.font.overpass, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Overpass viene de la letra de las señales de tránsito. */
private val Overpass = FontFamily(overpass(400), overpass(600), overpass(800))

private fun style(size: Int, line: Int, weight: Int) =
    TextStyle(fontFamily = Overpass, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

private val Type = Typography(
    headlineLarge = style(31, 36, 800),
    titleLarge = style(22, 28, 800),
    titleMedium = style(19, 25, 800),
    bodyLarge = style(18, 25, 400),
    bodyMedium = style(15, 20, 400),
    labelLarge = style(17, 22, 800),
    labelMedium = style(15, 19, 600),
)

@Composable
fun RutaBandTheme(content: @Composable () -> Unit) = MaterialTheme(Colors, typography = Type, content = content)
