package cl.inacap.lumina.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.Conexion
import cl.inacap.lumina.LuminaUi
import cl.inacap.lumina.R
import cl.inacap.lumina.data.Lectura
import cl.inacap.lumina.data.LecturaGuardada
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Inicio(modifier: Modifier, ui: LuminaUi, historial: List<LecturaGuardada>, ordenar: (String) -> Unit,
                    configurar: () -> Unit, pedirRed: () -> Unit, verAlertas: () -> Unit) {
    val lectura = ui.lectura
    val listo = ui.controla && !ui.ocupado
    val nodo = remember(historial, ui.url) { historial.filter { it.nodo == ui.url } }
    val ultima = nodo.firstOrNull()
    val posicion = lectura?.porcentaje ?: ultima?.porcentaje
    val angulo = lectura?.angulo ?: ultima?.angulo
    val momento = ui.recibida ?: ultima?.timestamp
    val actualizada = ui.conexion == Conexion.EN_LINEA && lectura != null
    var borrador by remember(ui.url) { mutableStateOf<Float?>(null) }
    LaunchedEffect(listo) { if (!listo) borrador = null }
    val edicion = borrador.takeIf { listo }
    val colores = MaterialTheme.colorScheme

    Column(modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (ui.conexion == Conexion.CONFIGURAR) {
            Spacer(Modifier.height(36.dp))
            PanelVacio(configurar)
        } else {
            NodoPanel(ui, configurar)
            when (ui.conexion) {
                Conexion.RECONECTANDO -> PanelAviso(R.string.panel_disconnected, R.string.panel_disconnected_help,
                    colores.errorContainer, colores.onErrorContainer) {
                    momento?.let { Text(stringResource(R.string.panel_last_contact, hora(it)), style = MaterialTheme.typography.bodySmall) }
                    OutlinedButton(onClick = verAlertas, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colores.onErrorContainer)) {
                        Text(stringResource(R.string.panel_view_alerts))
                    }
                }
                Conexion.PERMISO -> PanelAviso(R.string.panel_link_permission, R.string.panel_permission_help,
                    colores.tertiaryContainer, colores.onTertiaryContainer) {
                    Button(onClick = pedirRed) { Text(stringResource(R.string.panel_allow_network)) }
                }
                Conexion.EN_LINEA -> if (!ui.claveLista) {
                    PanelAviso(R.string.panel_configure, R.string.panel_key_required, colores.tertiaryContainer, colores.onTertiaryContainer) {
                        Button(onClick = configurar) { Text(stringResource(R.string.panel_configure)) }
                    }
                } else if (lectura?.siguiente == 0L) {
                    PanelAviso(R.string.panel_control_unavailable, null, colores.tertiaryContainer, colores.onTertiaryContainer) {}
                }
                else -> Unit
            }
            AperturaPanel(posicion, actualizada, edicion?.roundToInt())
            ControlesRapidos(listo, posicion.takeIf { actualizada }, ordenar)
            if (posicion != null) {
                val porcentaje = stringResource(R.string.panel_percent, edicion?.roundToInt() ?: posicion)
                val nombreControl = stringResource(R.string.panel_manual_opening)
                PanelTarjeta {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(nombreControl, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text(porcentaje, color = if (listo) colores.primary else colores.onSurfaceVariant,
                            style = MaterialTheme.typography.titleSmall)
                    }
                    val sliderColors = SliderDefaults.colors(inactiveTrackColor = colores.outline)
                    Slider(value = edicion ?: posicion.toFloat(), enabled = listo, valueRange = 0f..100f,
                        modifier = Modifier.semantics { contentDescription = nombreControl; stateDescription = porcentaje },
                        colors = sliderColors,
                        thumb = { Box(Modifier.size(18.dp).background(if (listo) colores.primary else colores.outline, CircleShape)) },
                        track = {
                            SliderDefaults.Track(it, Modifier.height(6.dp), colors = sliderColors, enabled = listo,
                                thumbTrackGapSize = 0.dp, drawStopIndicator = null)
                        },
                        onValueChange = { borrador = it },
                        onValueChangeFinished = {
                            val valor = borrador
                            borrador = null
                            if (listo && valor != null) ordenar("POS:${valor.roundToInt()}")
                        })
                }
            }
            PanelModo(lectura?.modo.takeIf { actualizada }, listo) { activar ->
                if (activar) ordenar("ACT:AUTO") else posicion?.let { ordenar("POS:$it") }
            }
        }
        ui.mensaje?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colores.onSurfaceVariant) }
        if (ui.conexion != Conexion.CONFIGURAR) {
            val adc = lectura?.adc ?: ultima?.adc
            val simulada = lectura?.simulada ?: ultima?.simulada ?: false
            PanelTarjeta {
                Text(stringResource(R.string.panel_light), style = MaterialTheme.typography.titleMedium)
                Text(adc?.let { stringResource(if (simulada) R.string.panel_adc_simulated else R.string.panel_adc, it) }
                    ?: stringResource(R.string.panel_no_reading), color = colores.onSurfaceVariant)
                angulo?.let { Text(stringResource(R.string.panel_angle, it), style = MaterialTheme.typography.bodySmall) }
                momento?.let {
                    Text(stringResource(if (actualizada) R.string.panel_sample else R.string.panel_sample_stale, hora(it)),
                        style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
                }
            }
        }
        if (ui.conexion != Conexion.CONFIGURAR) {
            PanelTarjeta {
                Text(stringResource(R.string.panel_light_history), style = MaterialTheme.typography.titleMedium)
                if (nodo.isEmpty()) Text(stringResource(R.string.panel_light_history_empty),
                    style = MaterialTheme.typography.bodyMedium, color = colores.onSurfaceVariant) else Grafico(nodo)
            }
        }
    }
}

@Composable
private fun PanelTarjeta(color: Color = MaterialTheme.colorScheme.surface,
                         contenido: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = color, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), content = contenido)
    }
}

@Composable
private fun NodoPanel(ui: LuminaUi, configurar: () -> Unit) {
    val conexion = ui.conexion
    val colores = MaterialTheme.colorScheme
    val tinta = when (conexion) {
        Conexion.EN_LINEA -> colores.secondary
        Conexion.RECONECTANDO -> colores.error
        Conexion.CONFIGURAR -> colores.onSurfaceVariant
        else -> colores.tertiary
    }
    Surface(onClick = configurar, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = colores.surfaceContainerHigh) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (conexion == Conexion.CONECTANDO) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            } else Canvas(Modifier.size(8.dp)) { drawCircle(tinta) }
            Column(Modifier.weight(1f)) {
                Text(ui.nombrePersiana.ifBlank { stringResource(R.string.panel_device) }, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(ui.ubicacionPersiana.ifBlank { stringResource(R.string.panel_node) }, style = MaterialTheme.typography.bodySmall,
                    color = colores.onSurfaceVariant)
            }
            if (conexion != Conexion.EN_LINEA) {
                Text(stringResource(estadoConexion(conexion)), style = MaterialTheme.typography.labelMedium, color = tinta,
                    textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 112.dp))
            }
            IconoPanel(PanelGlyph.Down)
        }
    }
}

@Composable
private fun PanelVacio(configurar: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    TarjetaLumina {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(width = 158.dp, height = 150.dp)) {
                Persiana(null, Modifier.fillMaxSize().padding(end = 12.dp, bottom = 6.dp))
                Box(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 6.dp).size(48.dp)
                    .background(colores.tertiaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    IconoPanel(PanelGlyph.Add, colores.onTertiaryContainer, modifier = Modifier.size(27.dp))
                }
            }
            Titulo(stringResource(R.string.panel_link_device_empty), Modifier.widthIn(max = 235.dp), centrado = true)
            Subtexto(stringResource(R.string.panel_link_device_help), Modifier.widthIn(max = 290.dp), centrado = true)
            Accion(R.string.panel_link_device_action, tocar = configurar)
        }
    }
}

@Composable
private fun PanelAviso(@StringRes titulo: Int, @StringRes descripcion: Int?, fondo: Color, tinta: Color,
                       acciones: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = fondo, contentColor = tinta, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconoPanel(PanelGlyph.Warning, tint = tinta)
                Text(stringResource(titulo), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            descripcion?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            acciones()
        }
    }
}

@Composable
private fun AperturaPanel(posicion: Int?, actualizada: Boolean, vistaPrevia: Int?) {
    val colores = MaterialTheme.colorScheme
    PanelTarjeta {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Persiana(vistaPrevia ?: posicion, Modifier.weight(0.85f).height(112.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(if (!actualizada && posicion != null) R.string.panel_previous_opening else R.string.panel_ordered_opening),
                    color = colores.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                Text(posicion?.let { stringResource(R.string.panel_percent, it) } ?: stringResource(R.string.panel_unknown),
                    style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                if (vistaPrevia != null) {
                    Text(stringResource(R.string.panel_position_preview, stringResource(R.string.panel_percent, vistaPrevia)),
                        color = colores.primary, style = MaterialTheme.typography.bodySmall)
                } else if (actualizada) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconoPanel(PanelGlyph.Check, tint = colores.secondary, modifier = Modifier.size(17.dp))
                        Text(stringResource(R.string.panel_link_online), color = colores.secondary,
                            style = MaterialTheme.typography.labelLarge)
                    }
                } else if (posicion == null) {
                    Text(stringResource(R.string.panel_no_reading), color = colores.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

internal enum class OrdenRapida(@get:StringRes val etiqueta: Int, val apertura: Int, val orden: String, val simbolo: PanelGlyph) {
    ABRIR(R.string.panel_open, 100, "ACT:ON", PanelGlyph.Open),
    MITAD(R.string.panel_half, 50, "POS:50", PanelGlyph.Half),
    CERRAR(R.string.panel_close, 0, "ACT:OFF", PanelGlyph.Close),
}

@Composable
private fun ControlesRapidos(listo: Boolean, posicion: Int?, ordenar: (String) -> Unit) {
    val colores = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OrdenRapida.entries.forEach { accion ->
            val activa = listo && posicion == accion.apertura
            Surface(onClick = { ordenar(accion.orden) }, enabled = listo,
                modifier = Modifier.weight(1f).fillMaxHeight().semantics { role = Role.Button; selected = activa },
                shape = MaterialTheme.shapes.medium,
                color = if (listo) colores.surfaceContainerHigh else colores.surface,
                contentColor = if (listo) colores.onSurface else colores.onSurfaceVariant) {
                Column(Modifier.heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    IconoPanel(accion.simbolo, tint = if (listo) colores.onPrimaryContainer else colores.outline)
                    Text(stringResource(accion.etiqueta), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.panel_percent, accion.apertura), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun PanelModo(modo: String?, listo: Boolean, cambiar: (Boolean) -> Unit) {
    val colores = MaterialTheme.colorScheme
    val titulo = stringResource(R.string.panel_auto_mode)
    PanelTarjeta(color = colores.surfaceContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconoPanel(PanelGlyph.Sun, tint = if (listo) colores.primary else colores.outline)
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(when (modo) {
                    "AUTO" -> R.string.panel_auto_light
                    "MANUAL" -> R.string.panel_auto_manual
                    else -> R.string.panel_auto_unknown
                }), style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
            }
            Switch(checked = modo == "AUTO", enabled = listo && modo != null, onCheckedChange = cambiar,
                colors = SwitchDefaults.colors(checkedThumbColor = colores.onSurface, checkedTrackColor = colores.primary),
                modifier = Modifier.semantics { contentDescription = titulo })
        }
    }
}

@Composable
internal fun Persiana(porcentaje: Int?, modifier: Modifier) {
    val colores = MaterialTheme.colorScheme
    val marco = if (porcentaje == null) colores.outline else colores.onPrimaryContainer
    val fondo = if (porcentaje == null) colores.background else colores.primaryContainer
    val lamas = if (porcentaje == null) colores.surfaceContainerHigh else colores.tertiary
    Canvas(modifier) {
        val unidad = minOf(size.width / 104f, size.height / 112f)
        val origen = Offset((size.width - 104 * unidad) / 2, (size.height - 112 * unidad) / 2)
        fun rect(color: Color, x: Float, y: Float, w: Float, h: Float, radio: Float = 0f) {
            drawRoundRect(color, origen + Offset(x * unidad, y * unidad), Size(w * unidad, h * unidad), CornerRadius(radio * unidad))
        }
        rect(marco, 13f, 8f, 78f, 94f, 3f)
        rect(fondo, 17f, 12f, 70f, 86f)
        rect(marco.copy(alpha = 0.55f), 50f, 12f, 3f, 86f)
        rect(marco.copy(alpha = 0.55f), 17f, 71f, 70f, 3f)
        val step = 2.5f + 8f * (1f - (porcentaje ?: 0) / 100f)
        val espesor = step - 1.35f
        for (index in 0..7) {
            val y = 13f + index * step
            if (porcentaje == null) rect(lamas, 17f, y, 70f, espesor, 0.8f)
            else {
                val inicio = origen + Offset(17f * unidad, y * unidad)
                drawRoundRect(Brush.verticalGradient(listOf(marco, lamas, fondo), inicio.y, inicio.y + espesor * unidad),
                    inicio, Size(70f * unidad, espesor * unidad), CornerRadius(0.8f * unidad))
            }
        }
        rect(marco, 9f, 6f, 86f, 7f, 2f)
        rect(marco, 8f, 99f, 88f, 6f, 2f)
    }
}

internal enum class PanelGlyph {
    Home, History, Tune, Account, Sun, Warning, Open, Half, Close, Sunrise, Add, Down, Check,
    Back, Next, Mail, Lock, Eye, EyeOff, Phone, Play, Blind, Logout, Arrow,
}

@Composable
internal fun IconoPanel(simbolo: PanelGlyph, tint: Color = LocalContentColor.current, descripcion: String? = null,
                       modifier: Modifier = Modifier.size(24.dp)) {
    val semantics = if (descripcion == null) Modifier else Modifier.semantics { contentDescription = descripcion }
    Canvas(modifier.then(semantics)) {
        val trazo = Stroke(width = 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun linea(vararg puntos: Pair<Float, Float>, cerrado: Boolean = false) {
            val path = Path().apply {
                moveTo(puntos[0].first, puntos[0].second)
                puntos.drop(1).forEach { (x, y) -> lineTo(x, y) }
                if (cerrado) close()
            }
            drawPath(path, tint, style = trazo)
        }
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            when (simbolo) {
                PanelGlyph.Home -> {
                    linea(3f to 10f, 12f to 3f, 21f to 10f)
                    linea(5f to 9f, 5f to 21f, 10f to 21f, 10f to 15f, 14f to 15f, 14f to 21f, 19f to 21f, 19f to 9f)
                }
                PanelGlyph.History -> {
                    drawArc(tint, -135f, 300f, false, Offset(4f, 4f), Size(16f, 16f), style = trazo)
                    linea(3f to 5f, 3f to 10f, 8f to 10f)
                    linea(12f to 8f, 12f to 12f, 15f to 14f)
                }
                PanelGlyph.Tune -> {
                    linea(4f to 6f, 10f to 6f); linea(14f to 6f, 20f to 6f)
                    linea(4f to 12f, 6f to 12f); linea(10f to 12f, 20f to 12f)
                    linea(4f to 18f, 15f to 18f); linea(19f to 18f, 20f to 18f)
                    drawCircle(tint, 2f, Offset(12f, 6f), style = trazo)
                    drawCircle(tint, 2f, Offset(8f, 12f), style = trazo)
                    drawCircle(tint, 2f, Offset(17f, 18f), style = trazo)
                }
                PanelGlyph.Account -> {
                    drawCircle(tint, 3.4f, Offset(12f, 8f), style = trazo)
                    drawArc(tint, 180f, 180f, false, Offset(5f, 13f), Size(14f, 13f), style = trazo)
                }
                PanelGlyph.Sun -> {
                    drawCircle(tint, 4.2f, Offset(12f, 12f), style = trazo)
                    linea(12f to 2.5f, 12f to 4.5f); linea(12f to 19.5f, 12f to 21.5f)
                    linea(2.5f to 12f, 4.5f to 12f); linea(19.5f to 12f, 21.5f to 12f)
                    linea(5f to 5f, 6.5f to 6.5f); linea(17.5f to 17.5f, 19f to 19f)
                    linea(5f to 19f, 6.5f to 17.5f); linea(17.5f to 6.5f, 19f to 5f)
                }
                PanelGlyph.Sunrise -> {
                    drawArc(tint, 180f, 180f, false, Offset(6f, 10f), Size(12f, 12f), style = trazo)
                    linea(2.5f to 18.5f, 7f to 18.5f, 9.5f to 17f, 14.5f to 17f, 17f to 18.5f, 21.5f to 18.5f)
                    linea(12f to 3f, 12f to 6f)
                    linea(5f to 6.5f, 7f to 8.5f); linea(17f to 8.5f, 19f to 6.5f)
                    linea(2.5f to 12f, 4.5f to 13f); linea(19.5f to 13f, 21.5f to 12f)
                }
                PanelGlyph.Add -> {
                    linea(4f to 12f, 20f to 12f); linea(12f to 4f, 12f to 20f)
                }
                PanelGlyph.Down -> linea(7f to 9.5f, 12f to 14.5f, 17f to 9.5f)
                PanelGlyph.Back -> linea(15f to 5f, 8f to 12f, 15f to 19f)
                PanelGlyph.Next -> linea(9f to 5f, 16f to 12f, 9f to 19f)
                PanelGlyph.Arrow -> {
                    linea(4f to 12f, 20f to 12f)
                    linea(14f to 6f, 20f to 12f, 14f to 18f)
                }
                PanelGlyph.Mail -> {
                    drawRoundRect(tint, Offset(3f, 6f), Size(18f, 13f), CornerRadius(2f), style = trazo)
                    linea(4f to 8f, 12f to 14f, 20f to 8f)
                }
                PanelGlyph.Lock -> {
                    drawRoundRect(tint, Offset(5f, 10f), Size(14f, 11f), CornerRadius(2f), style = trazo)
                    drawArc(tint, 180f, 180f, false, Offset(8f, 3f), Size(8f, 12f), style = trazo)
                    drawCircle(tint, 1.2f, Offset(12f, 15f))
                }
                PanelGlyph.Eye, PanelGlyph.EyeOff -> {
                    drawPath(Path().apply {
                        moveTo(2f, 12f); quadraticTo(12f, 0f, 22f, 12f)
                        quadraticTo(12f, 24f, 2f, 12f); close()
                    }, tint, style = trazo)
                    drawCircle(tint, 2.6f, Offset(12f, 12f), style = trazo)
                    if (simbolo == PanelGlyph.EyeOff) linea(3f to 3f, 21f to 21f)
                }
                PanelGlyph.Phone -> {
                    drawRoundRect(tint, Offset(5f, 2f), Size(14f, 20f), CornerRadius(2.5f), style = trazo)
                    linea(11f to 5f, 13f to 5f); linea(11f to 19f, 13f to 19f)
                }
                PanelGlyph.Play -> linea(7f to 4f, 20f to 12f, 7f to 20f, cerrado = true)
                PanelGlyph.Blind -> {
                    drawRoundRect(tint, Offset(4f, 4f), Size(16f, 16f), CornerRadius(1f), style = trazo)
                    linea(4f to 8f, 20f to 8f); linea(4f to 12f, 20f to 12f); linea(4f to 16f, 20f to 16f)
                }
                PanelGlyph.Logout -> {
                    linea(11f to 4f, 4f to 4f, 4f to 20f, 11f to 20f)
                    linea(9f to 12f, 21f to 12f); linea(17f to 8f, 21f to 12f, 17f to 16f)
                }
                PanelGlyph.Check -> {
                    drawCircle(tint, 10f, Offset(12f, 12f), style = trazo)
                    linea(7f to 12f, 10.5f to 15.5f, 17f to 8.5f)
                }
                PanelGlyph.Warning -> {
                    linea(12f to 3f, 22f to 20f, 2f to 20f, cerrado = true)
                    linea(12f to 9f, 12f to 13f)
                    drawCircle(tint, 0.9f, Offset(12f, 16.4f))
                }
                PanelGlyph.Open -> {
                    linea(6f to 11f, 12f to 5f, 18f to 11f)
                    linea(6f to 17f, 12f to 11f, 18f to 17f)
                }
                PanelGlyph.Half -> {
                    linea(6f to 17f, 12f to 11f, 18f to 17f)
                    linea(6f to 7f, 18f to 7f)
                }
                PanelGlyph.Close -> {
                    linea(6f to 7f, 12f to 13f, 18f to 7f)
                    linea(6f to 13f, 12f to 19f, 18f to 13f)
                }
            }
        }
    }
}

@Preview(name = "Sin configurar", widthDp = 380, heightDp = 730)
@Composable
private fun InicioSinConfigurar() = VistaPreviaPanel(Conexion.CONFIGURAR)

@Preview(name = "Conectada", widthDp = 380, heightDp = 730)
@Composable
private fun InicioConectado() = VistaPreviaPanel(Conexion.EN_LINEA)

@Preview(name = "Reconectando · texto ampliado", widthDp = 340, heightDp = 730, fontScale = 1.25f)
@Composable
private fun InicioReconectando() = VistaPreviaPanel(Conexion.RECONECTANDO)

@Composable
private fun VistaPreviaPanel(conexion: Conexion) {
    val lectura = if (conexion == Conexion.CONFIGURAR) null else Lectura(
        adc = 25, alto = 40, bajo = 10, modo = "AUTO", porcentaje = 50, angulo = 45, edadMs = 0,
        siguiente = 1, simulada = true,
    )
    val ui = LuminaUi(iniciando = false, conexion = conexion, lectura = lectura, claveLista = lectura != null,
        recibida = 1_765_100_000_000L.takeIf { lectura != null })
    MarcoVistaPreviaInicio(ui) { modifier -> Inicio(modifier, ui, emptyList(), {}, {}, {}, {}) }
}
