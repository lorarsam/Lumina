package cl.inacap.lumina.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.Conexion
import cl.inacap.lumina.LuminaUi
import cl.inacap.lumina.R
import cl.inacap.lumina.data.Lectura
import cl.inacap.lumina.data.LecturaGuardada

@Composable
internal fun Inicio(modifier: Modifier, ui: LuminaUi, historial: List<LecturaGuardada>, ordenar: (String) -> Unit,
                     configurar: () -> Unit, pedirRed: () -> Unit, verAlertas: () -> Unit,
                     cambiarModo: (Boolean) -> Unit = {}) {
    val muestras = remember(historial, ui.url) { historial.filter { it.nodo == ui.url } }
    val ultima = muestras.firstOrNull()
    val lectura = ui.lectura
    val conectado = ui.conexion == Conexion.EN_LINEA && lectura != null
    val posicion = lectura?.porcentaje ?: ultima?.porcentaje
    val modo = if (!conectado) null else when (ui.automaticoSolicitado) {
        true -> "AUTO"
        false -> "MANUAL"
        null -> lectura?.modo
    }
    val listo = ui.controla && !ui.ocupado
    val manual = ui.admiteApertura
    var borrador by remember(ui.url) { mutableStateOf<Float?>(null) }
    var detalles by remember(ui.url) { mutableStateOf(false) }
    val edicion = borrador.takeIf { manual }
    val solicitada = ui.aperturaSolicitada.takeIf { conectado }
    val destino = ui.aperturaEnEspera.takeIf { conectado } ?: solicitada ?: posicion
    val animada by animateFloatAsState((edicion ?: destino?.toFloat()) ?: 0f,
        animationSpec = if (edicion != null || !conectado) snap() else DialTransicion, label = "apertura")
    val visible = (edicion ?: animada).takeIf { destino != null || edicion != null }
    val colores = MaterialTheme.colorScheme
    val estado = stringResource(when (ui.conexion) {
        Conexion.RECONECTANDO -> R.string.panel_state_disconnected
        Conexion.EN_LINEA -> when (posicion.takeIf { conectado }) {
            0 -> R.string.panel_state_closed
            100 -> R.string.panel_state_open
            null -> R.string.panel_no_reading
            else -> R.string.panel_state_partial
        }
        else -> estadoConexion(ui.conexion)
    })
    val ordenAceptada = stringResource(R.string.history_order_accepted)
    val indicacion = when {
        ui.conexion == Conexion.CONFIGURAR -> stringResource(R.string.panel_link_device_empty)
        edicion != null -> stringResource(R.string.panel_preview_label)
        ui.automaticoSolicitado != null && conectado -> stringResource(R.string.panel_wait_mode)
        solicitada != null -> stringResource(if (ui.aperturaAceptada) R.string.panel_wait_reading else R.string.panel_wait_ack)
        ui.mensaje != null && ui.mensaje != ordenAceptada -> ui.mensaje
        ui.conexion == Conexion.RECONECTANDO -> stringResource(R.string.panel_link_retrying)
        conectado && !ui.claveLista -> stringResource(R.string.panel_read_only)
        conectado && !ui.controla -> stringResource(R.string.panel_control_unavailable)
        modo == "AUTO" -> stringResource(R.string.panel_auto_light)
        modo == "MANUAL" -> stringResource(R.string.panel_auto_manual)
        else -> null
    }
    val accionEstado: () -> Unit = when {
        ui.conexion == Conexion.CONFIGURAR -> configurar
        ui.conexion == Conexion.PERMISO -> pedirRed
        else -> { { detalles = true } }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val compacto = maxHeight < 500.dp
        val margen = (maxWidth * .045f).coerceIn(12.dp, 22.dp)
        val dial = (maxHeight * .255f).coerceIn(86.dp, 240.dp)
        val aire = (maxHeight * .10f).coerceIn(6.dp, 94.dp)
            .coerceAtMost((maxHeight - dial - 168.dp).coerceAtLeast(0.dp) * .30f)
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 600.dp).fillMaxSize()
            .padding(start = margen, end = margen, bottom = dial + aire),
            verticalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 9.dp)) {
            val detalle = stringResource(R.string.panel_view_alerts)
            Row(Modifier.fillMaxWidth().heightIn(min = if (compacto) 36.dp else 40.dp)
                .clickable(onClickLabel = detalle, onClick = accionEstado), verticalAlignment = Alignment.CenterVertically) {
                Text(estado, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (ui.conexion == Conexion.RECONECTANDO) colores.error else colores.onSurface)
            }
            if (ui.conexion == Conexion.CONFIGURAR) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    EscenaPersiana(null, Modifier.fillMaxSize().clip(MaterialTheme.shapes.large))
                }
                Accion(R.string.panel_link_device_action, tocar = configurar)
            } else {
                EscenaPersiana(visible, Modifier.fillMaxWidth().weight(1f).clip(MaterialTheme.shapes.large))
                ControlesRapidos(manual, posicion.takeIf { conectado && solicitada == null && ui.aperturaEnEspera == null }, compacto) { orden ->
                    if (manual) ordenar(orden)
                }
                PanelModo(modo, listo, cambiarModo)
            }
        }
        DialApertura(visible, manual, modo, indicacion, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dial),
            editar = { borrador = it }) { valor ->
            if (manual && valor != destino) ordenar("POS:$valor")
        }
    }
    if (detalles) DetallesNodo(ui, muestras, { detalles = false }, configurar) {
        detalles = false
        verAlertas()
    }
}

@Composable
private fun DetallesNodo(ui: LuminaUi, muestras: List<LecturaGuardada>, cerrar: () -> Unit,
                         configurar: () -> Unit, verAlertas: () -> Unit) {
    val ultima = muestras.firstOrNull()
    val actualizada = ui.conexion == Conexion.EN_LINEA && ui.lectura != null
    val adc = ui.lectura?.adc ?: ultima?.adc
    val simulada = ui.lectura?.simulada ?: ultima?.simulada ?: false
    AlertDialog(onDismissRequest = cerrar,
        title = { Text(ui.nombrePersiana.ifBlank { stringResource(R.string.panel_device) }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Subtexto(stringResource(estadoConexion(ui.conexion)))
                if (ui.conexion == Conexion.RECONECTANDO) Subtexto(stringResource(R.string.panel_disconnected_help))
                if (!ui.claveLista) Subtexto(stringResource(R.string.panel_key_required))
                Text(stringResource(R.string.panel_light), style = MaterialTheme.typography.titleSmall)
                Subtexto(adc?.let { stringResource(if (simulada) R.string.panel_adc_simulated else R.string.panel_adc, it) }
                    ?: stringResource(R.string.panel_no_reading))
                (ui.lectura?.angulo ?: ultima?.angulo)?.let { Subtexto(stringResource(R.string.panel_angle, it)) }
                (ui.recibida ?: ultima?.timestamp)?.let {
                    Subtexto(stringResource(if (actualizada) R.string.panel_sample else R.string.panel_sample_stale, hora(it)))
                }
                Text(stringResource(R.string.panel_light_history), style = MaterialTheme.typography.titleSmall)
                if (muestras.isEmpty()) Subtexto(stringResource(R.string.panel_light_history_empty)) else Grafico(muestras)
                TextButton(onClick = { cerrar(); configurar() }) { Text(stringResource(R.string.panel_configure)) }
            }
        },
        confirmButton = { TextButton(onClick = verAlertas) { Text(stringResource(R.string.panel_view_alerts)) } },
        dismissButton = { TextButton(onClick = cerrar) { Text(stringResource(R.string.action_close)) } },
    )
}

internal enum class OrdenRapida(@get:StringRes val etiqueta: Int, val apertura: Int, val orden: String, val simbolo: PanelGlyph) {
    ABRIR(R.string.panel_open, 100, "ACT:ON", PanelGlyph.Open),
    MITAD(R.string.panel_half, 50, "POS:50", PanelGlyph.Half),
    CERRAR(R.string.panel_close, 0, "ACT:OFF", PanelGlyph.Close),
}

@Composable
private fun ControlesRapidos(listo: Boolean, posicion: Int?, compacto: Boolean, ordenar: (String) -> Unit) {
    val colores = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OrdenRapida.entries.forEach { accion ->
            val activa = posicion == accion.apertura
            val etiqueta = when (accion) {
                OrdenRapida.ABRIR -> R.string.panel_state_open
                OrdenRapida.MITAD -> R.string.panel_half
                OrdenRapida.CERRAR -> R.string.panel_state_closed
            }
            Surface(onClick = { ordenar(accion.orden) }, enabled = listo,
                modifier = Modifier.weight(1f).fillMaxHeight().semantics { role = Role.Button; selected = activa },
                shape = MaterialTheme.shapes.medium,
                color = if (activa) colores.surfaceContainerHigh else colores.surface,
                contentColor = if (listo) colores.onSurface else colores.onSurfaceVariant) {
                Column(Modifier.heightIn(min = if (compacto) 48.dp else 56.dp).padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    IconoPanel(accion.simbolo, tint = if (listo) colores.primary else colores.outline,
                        modifier = Modifier.size(20.dp))
                    Text(stringResource(etiqueta), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PanelModo(modo: String?, listo: Boolean, cambiar: (Boolean) -> Unit) {
    val colores = MaterialTheme.colorScheme
    val titulo = stringResource(R.string.panel_auto_mode)
    Surface(shape = MaterialTheme.shapes.medium, color = colores.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconoPanel(PanelGlyph.Sun, tint = if (listo) colores.primary else colores.outline)
            Text(titulo, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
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
