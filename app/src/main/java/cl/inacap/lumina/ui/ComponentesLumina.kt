package cl.inacap.lumina.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.ui.theme.naranjaLumina
import cl.inacap.lumina.ui.theme.tintaSobreNaranja
import cl.inacap.lumina.R

@Composable
internal fun ColumnaPantalla(modifier: Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = contenido)
    }
}

@Composable
internal fun Cabecera(@StringRes titulo: Int? = null, volver: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        IconButton(onClick = volver, modifier = Modifier.align(Alignment.CenterStart)) {
            IconoPanel(PanelGlyph.Back, descripcion = stringResource(R.string.action_back))
        }
        titulo?.let {
            Text(stringResource(it), Modifier.align(Alignment.Center).padding(horizontal = 52.dp).semantics { heading() },
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun Titulo(texto: String, modifier: Modifier = Modifier, centrado: Boolean = false) {
    Text(texto, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold, textAlign = if (centrado) TextAlign.Center else TextAlign.Start)
}

@Composable
internal fun Subtexto(texto: String, modifier: Modifier = Modifier, centrado: Boolean = false) {
    Text(texto, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (centrado) TextAlign.Center else TextAlign.Start)
}

@Composable
internal fun Accion(@StringRes texto: Int, modifier: Modifier = Modifier, habilitada: Boolean = true,
                    contorno: Boolean = false, icono: PanelGlyph? = null, tocar: () -> Unit) {
    val forma = MaterialTheme.shapes.medium
    val contenido: @Composable RowScope.() -> Unit = {
        icono?.let { IconoPanel(it, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)) }
        Text(stringResource(texto), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
    }
    val medidas = modifier.fillMaxWidth().heightIn(min = 50.dp)
    if (contorno) OutlinedButton(tocar, medidas, enabled = habilitada, shape = forma,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface), content = contenido)
    else Button(tocar, medidas, enabled = habilitada, shape = forma,
        colors = ButtonDefaults.buttonColors(containerColor = naranjaLumina, contentColor = tintaSobreNaranja),
        content = contenido)
}

@Composable
internal fun CampoLumina(valor: String, cambiar: (String) -> Unit, @StringRes etiqueta: Int,
                        icono: PanelGlyph? = null, tipo: KeyboardType = KeyboardType.Text,
                        secreto: Boolean = false, error: Boolean = false, ayuda: String? = null,
                        opcionesTeclado: KeyboardOptions = KeyboardOptions(keyboardType = tipo)) {
    var visible by remember { mutableStateOf(false) }
    val esquema = MaterialTheme.colorScheme
    val texto = stringResource(etiqueta)
    OutlinedTextField(value = valor, onValueChange = cambiar, label = { Text(texto) }, singleLine = true,
        leadingIcon = icono?.let { { IconoPanel(it, modifier = Modifier.size(20.dp)) } },
        trailingIcon = if (!secreto) null else {{
            IconButton(onClick = { visible = !visible }) {
                IconoPanel(if (visible) PanelGlyph.EyeOff else PanelGlyph.Eye,
                    descripcion = stringResource(if (visible) R.string.auth_hide_password else R.string.auth_show_password),
                    modifier = Modifier.size(20.dp))
            }
        }}, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        keyboardOptions = opcionesTeclado, isError = error,
        supportingText = ayuda?.let { { Text(it) } }, visualTransformation =
            if (secreto && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = esquema.surfaceVariant,
            unfocusedContainerColor = esquema.surface, errorContainerColor = esquema.surface))
}

@Composable
internal fun Halo(icono: PanelGlyph, modifier: Modifier = Modifier, medida: Dp = 96.dp, anillos: Boolean = false) {
    val esquema = MaterialTheme.colorScheme
    Box(modifier.size(medida).background(Brush.radialGradient(listOf(esquema.tertiaryContainer, esquema.surfaceContainerLow)),
        CircleShape), contentAlignment = Alignment.Center) {
        if (anillos) {
            Surface(Modifier.fillMaxSize(), shape = CircleShape, color = Color.Transparent,
                border = BorderStroke(1.dp, esquema.primary.copy(alpha = .28f))) {}
            Surface(Modifier.fillMaxSize(.72f), shape = CircleShape, color = Color.Transparent,
                border = BorderStroke(1.dp, esquema.primary)) {}
        }
        IconoPanel(icono, tint = esquema.onTertiaryContainer, modifier = Modifier.size(medida * .42f))
    }
}

@Composable
internal fun TarjetaLumina(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surface,
                           content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = color,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
internal fun LogoLumina(modifier: Modifier = Modifier, monocromo: Boolean = false) {
    Image(painterResource(R.drawable.lumina_marca), contentDescription = null, modifier = modifier,
        colorFilter = if (monocromo) ColorFilter.tint(MaterialTheme.colorScheme.onBackground) else null)
}

@Composable
internal fun Marca(icono: Dp, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        LogoLumina(Modifier.size(icono))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    }
}
