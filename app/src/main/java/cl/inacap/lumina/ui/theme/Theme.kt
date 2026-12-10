package cl.inacap.lumina.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.R
import cl.inacap.lumina.data.Apariencia

internal val LocalLuminaOscuro = staticCompositionLocalOf { true }

internal val tintaSobreNaranja = Color(0xFF202020)
internal val naranjaLumina: Color
    @Composable get() = colorResource(R.color.lumina_logo_naranja)

private fun paletaOscura(naranja: Color) = darkColorScheme(
    primary = naranja, onPrimary = tintaSobreNaranja,
    primaryContainer = Color(0xFF693000), onPrimaryContainer = Color(0xFFFFDEC4),
    secondary = Color(0xFF91D77D), onSecondary = Color(0xFF102518),
    secondaryContainer = Color(0xFF20392A), onSecondaryContainer = Color(0xFFABE5BC),
    tertiary = naranja, onTertiary = tintaSobreNaranja,
    tertiaryContainer = Color(0xFF572700), onTertiaryContainer = Color(0xFFFFDEC4),
    background = Color(0xFF101010), onBackground = Color(0xFFF7F3ED),
    surface = Color(0xFF1D1D1D), onSurface = Color(0xFFF7F3ED),
    surfaceContainerLow = Color(0xFF191919), surfaceContainerLowest = Color(0xFF121212),
    surfaceVariant = Color(0xFF2A2928), onSurfaceVariant = Color(0xFFBEB9B3),
    surfaceContainer = Color(0xFF232222), surfaceContainerHigh = Color(0xFF303030),
    outline = Color(0xFF909090), outlineVariant = Color(0xFF494949),
    error = Color(0xFFFFB4AA), onError = Color(0xFF421414),
    errorContainer = Color(0xFF452423), onErrorContainer = Color(0xFFFFDAD6),
)

private fun paletaClara(naranja: Color) = lightColorScheme(
    // El texto naranja necesita más contraste sobre superficies claras.
    primary = Color(0xFFAD4300), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD1AF), onPrimaryContainer = Color(0xFF482100),
    secondary = Color(0xFF306524), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCF3D3), onSecondaryContainer = Color(0xFF14380A),
    tertiary = naranja, onTertiary = tintaSobreNaranja,
    tertiaryContainer = Color(0xFFFFDBBF), onTertiaryContainer = Color(0xFF482100),
    background = Color(0xFFFFF9F4), onBackground = tintaSobreNaranja,
    surface = Color(0xFFFFF1E6), onSurface = tintaSobreNaranja,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF5ED),
    surfaceContainer = Color(0xFFFFEBDC), surfaceContainerHigh = Color(0xFFFFE4CF),
    surfaceContainerHighest = Color(0xFFFFDCC1),
    surfaceVariant = Color(0xFFFFE5D2), onSurfaceVariant = Color(0xFF51453D),
    outline = Color(0xFF776E68), outlineVariant = Color(0xFFD1C2B7),
    error = Color(0xFFA12923), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF420806),
)

private val LuminaShapes = Shapes(
    small = RoundedCornerShape(9.dp), medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun LuminaTheme(apariencia: Apariencia = Apariencia.OSCURA, content: @Composable () -> Unit) {
    val oscuro = when (apariencia) {
        Apariencia.CLARA -> false
        Apariencia.OSCURA -> true
        Apariencia.SISTEMA -> isSystemInDarkTheme()
    }
    val naranja = naranjaLumina
    val paleta = remember(oscuro, naranja) { if (oscuro) paletaOscura(naranja) else paletaClara(naranja) }
    CompositionLocalProvider(LocalLuminaOscuro provides oscuro) {
        MaterialTheme(colorScheme = paleta,
            typography = Typography, shapes = LuminaShapes, content = content)
    }
}

@Composable
internal fun LuminaPanelTheme(content: @Composable () -> Unit) = LuminaTheme(content = content)
