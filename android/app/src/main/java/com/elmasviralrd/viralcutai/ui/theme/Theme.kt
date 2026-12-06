package com.elmasviralrd.viralcutai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Identidad visual propia de ViralCut AI: fondo negro grafito, violeta
// eléctrico y azul. No copia la identidad de OpusClip ni CapCut.
val GraphiteBlack = Color(0xFF121216)
val GraphiteSurface = Color(0xFF1C1C22)
val GraphiteCard = Color(0xFF232329)
val ElectricViolet = Color(0xFF8B5CF6)
val ElectricVioletDark = Color(0xFF7C3AED)
val ElectricBlue = Color(0xFF38BDF8)
val ViralText = Color(0xFFF4F4F5)
val ViralMuted = Color(0xFFA1A1AA)
val ViralSuccess = Color(0xFF22C55E)
val ViralWarning = Color(0xFFF59E0B)
val ViralError = Color(0xFFEF4444)

private val DarkColors = darkColorScheme(
    primary = ElectricViolet,
    secondary = ElectricBlue,
    tertiary = ElectricBlue,
    background = GraphiteBlack,
    surface = GraphiteSurface,
    surfaceVariant = GraphiteCard,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = ViralText,
    onSurface = ViralText,
    error = ViralError
)

private val LightColors = lightColorScheme(
    primary = ElectricVioletDark,
    secondary = ElectricBlue,
    background = Color(0xFFF4F4F5),
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF18181B),
    onSurface = Color(0xFF18181B)
)

@Composable
fun ViralCutAITheme(
    darkTheme: Boolean = true, // modo oscuro por defecto, como pide el diseño
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MaterialTheme.typography.copy(
            headlineLarge = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp
            ),
            titleLarge = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        ),
        content = content
    )
}
