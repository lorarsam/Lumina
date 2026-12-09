package cl.inacap.lumina.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val PanelColors = darkColorScheme(
    primary = Color(0xFFFF9B35), onPrimary = Color(0xFF221509),
    primaryContainer = Color(0xFF482B16), onPrimaryContainer = Color(0xFFFFD7AF),
    secondary = Color(0xFF91D77D), onSecondary = Color(0xFF102518),
    secondaryContainer = Color(0xFF20392A), onSecondaryContainer = Color(0xFFABE5BC),
    tertiary = Color(0xFFEBB875), onTertiary = Color(0xFF301D0D),
    tertiaryContainer = Color(0xFF42301F), onTertiaryContainer = Color(0xFFFFDEB2),
    background = Color(0xFF101010), onBackground = Color(0xFFF7F3ED),
    surface = Color(0xFF1D1D1D), onSurface = Color(0xFFF7F3ED),
    surfaceContainerLow = Color(0xFF191919), surfaceContainerLowest = Color(0xFF121212),
    surfaceVariant = Color(0xFF2A2928), onSurfaceVariant = Color(0xFFBEB9B3),
    surfaceContainer = Color(0xFF232222), surfaceContainerHigh = Color(0xFF303030),
    outline = Color(0xFF88817A), outlineVariant = Color(0xFF4C4742),
    error = Color(0xFFFFB4AA), onError = Color(0xFF421414),
    errorContainer = Color(0xFF452423), onErrorContainer = Color(0xFFFFDAD6),
)

private val LuminaShapes = Shapes(
    small = RoundedCornerShape(9.dp), medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun LuminaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PanelColors, typography = Typography, shapes = LuminaShapes, content = content)
}

@Composable
internal fun LuminaPanelTheme(content: @Composable () -> Unit) = LuminaTheme(content)
