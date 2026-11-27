package cl.inacap.lumina.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LuminaColors = lightColorScheme(
    primary = Color(0xFF984404), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBC1), onPrimaryContainer = Color(0xFF572300),
    secondary = Color(0xFF436348), secondaryContainer = Color(0xFFCBE8CC),
    onSecondaryContainer = Color(0xFF23482D),
    background = Color(0xFFFFF8F1), onBackground = Color(0xFF251A13),
    surface = Color(0xFFFFFDFA), onSurface = Color(0xFF251A13),
    surfaceVariant = Color(0xFFF5EADC), onSurfaceVariant = Color(0xFF654E41),
    outline = Color(0xFF896F60), outlineVariant = Color(0xFFE5D5C7),
)

@Composable
fun LuminaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LuminaColors, typography = Typography, content = content)
}
