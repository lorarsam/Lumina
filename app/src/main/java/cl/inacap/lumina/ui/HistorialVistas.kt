package cl.inacap.lumina.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.LuminaUi
import cl.inacap.lumina.R
import cl.inacap.lumina.data.Alerta
import cl.inacap.lumina.data.TipoEvento
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

private enum class Filtro(@get:StringRes val titulo: Int, val tipos: Set<String>? = null) {
    TODOS(R.string.history_all),
    ALERTAS(R.string.history_alerts, setOf(TipoEvento.CONEXION, TipoEvento.RECUPERACION, TipoEvento.SEGURIDAD)),
    ACTIVIDAD(R.string.history_activity, setOf(TipoEvento.MANUAL, TipoEvento.AUTOMATICO)),
    CONFIG(R.string.history_config, setOf(TipoEvento.CALIBRACION)),
}

@Composable
internal fun HistorialActividad(ui: LuminaUi, eventos: List<Alerta>, volver: () -> Unit, detalle: (Long) -> Unit, limpiar: () -> Unit) {
    var filtro by rememberSaveable { mutableStateOf(Filtro.TODOS) }
    var nodo by rememberSaveable { mutableStateOf<String?>(null) }
    var desplegado by remember { mutableStateOf(false) }
    var confirmar by rememberSaveable { mutableStateOf(false) }
    val zona = ZoneId.systemDefault()
    val fechas = remember(eventos, nodo, filtro, zona) {
        eventos.asSequence().filter { (nodo == null || it.nodo == nodo) && (filtro.tipos?.contains(it.tipo) ?: true) }
            .sortedByDescending { it.timestamp }.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zona).toLocalDate() }
    }
    val nodos = remember(eventos, ui.url) { (listOf(ui.url).filter(String::isNotBlank) + eventos.mapNotNull { it.nodo }).distinct() }
    val todos = stringResource(R.string.history_all_devices)
    val colores = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp)) {
            Cabecera(R.string.history_title, volver)
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Surface(onClick = { desplegado = true }, shape = MaterialTheme.shapes.medium,
                    color = colores.surfaceContainer, border = BorderStroke(1.dp, colores.outlineVariant)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(nodo?.let { nombreNodo(ui, it) } ?: todos, Modifier.weight(1f))
                        IconoPanel(PanelGlyph.Down, modifier = Modifier.size(20.dp))
                    }
                }
                DropdownMenu(expanded = desplegado, onDismissRequest = { desplegado = false }) {
                    DropdownMenuItem(text = { Text(todos) }, onClick = { nodo = null; desplegado = false })
                    nodos.forEach { actual ->
                        DropdownMenuItem(text = { Text(nombreNodo(ui, actual)) }, onClick = { nodo = actual; desplegado = false })
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(Filtro.entries) { categoria ->
                    FilterChip(selected = filtro == categoria, onClick = { filtro = categoria }, shape = CircleShape,
                        label = { Text(stringResource(categoria.titulo)) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = colores.surfaceContainer,
                            selectedContainerColor = colores.primary, selectedLabelColor = colores.onPrimary))
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (fechas.isEmpty()) item { TarjetaLumina { Subtexto(stringResource(R.string.history_empty)) } }
                fechas.forEach { (dia, delDia) ->
                    item(key = dia.toString()) {
                        val texto = fecha(delDia.first().timestamp, DateFormat.LONG)
                        Text(if (dia == LocalDate.now(zona)) stringResource(R.string.history_today, texto) else texto,
                            style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                    }
                    items(delDia, key = { it.id }) { evento -> FilaEvento(ui, evento) { detalle(evento.id) } }
                }
                if (eventos.isNotEmpty()) item {
                    TextButton(onClick = { confirmar = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.history_clear)) }
                }
            }
        }
    }
    if (confirmar) AlertDialog(onDismissRequest = { confirmar = false }, title = { Text(stringResource(R.string.history_clear)) },
        text = { Text(stringResource(R.string.history_clear_help)) },
        confirmButton = { TextButton(onClick = { confirmar = false; nodo = null; limpiar() }) { Text(stringResource(R.string.history_clear_yes)) } },
        dismissButton = { TextButton(onClick = { confirmar = false }) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
private fun FilaEvento(ui: LuminaUi, evento: Alerta, tocar: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    val aviso = evento.tipo == TipoEvento.CONEXION || evento.tipo == TipoEvento.SEGURIDAD
    Surface(onClick = tocar, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = if (aviso) colores.errorContainer.copy(alpha = .55f) else colores.surface) {
        Row(Modifier.padding(9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val (icono, fondo, tinta) = when (evento.tipo) {
                TipoEvento.CONEXION, TipoEvento.SEGURIDAD -> Triple(PanelGlyph.Warning, colores.errorContainer, colores.error)
                TipoEvento.RECUPERACION -> Triple(PanelGlyph.Check, colores.secondaryContainer, colores.secondary)
                TipoEvento.AUTOMATICO -> Triple(PanelGlyph.Sun, colores.tertiaryContainer, colores.onTertiaryContainer)
                else -> Triple(PanelGlyph.Tune, colores.surfaceContainerHigh, colores.onSurface)
            }
            Surface(Modifier.size(42.dp), color = fondo, shape = MaterialTheme.shapes.medium) {
                Box(contentAlignment = Alignment.Center) { IconoPanel(icono, tinta) }
            }
            Column(Modifier.weight(1f)) {
                Text(evento.texto, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                evento.nodo?.let { Slug(nombreNodo(ui, it)) }
                Slug(hora(evento.timestamp))
            }
        }
    }
}

@Composable
internal fun DetalleActividad(ui: LuminaUi, evento: Alerta?, volver: () -> Unit) {
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        Cabecera(R.string.history_detail, volver)
        if (evento == null) {
            TarjetaLumina { Subtexto(stringResource(R.string.history_empty)) }
            return@ColumnaPantalla
        }
        val icono = when (evento.tipo) {
            TipoEvento.CONEXION, TipoEvento.SEGURIDAD -> PanelGlyph.Warning
            TipoEvento.RECUPERACION -> PanelGlyph.Check
            TipoEvento.AUTOMATICO -> PanelGlyph.Sun
            else -> PanelGlyph.Tune
        }
        Halo(icono, Modifier.align(Alignment.CenterHorizontally), 78.dp)
        Titulo(evento.texto, Modifier.align(Alignment.CenterHorizontally), centrado = true)
        evento.nodo?.let { Subtexto(nombreNodo(ui, it), Modifier.align(Alignment.CenterHorizontally), centrado = true) }
        if (evento.anterior != null && evento.apertura != null) TarjetaLumina {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EstadoPersiana(evento.anterior, R.string.history_previous, Modifier.weight(1f))
                IconoPanel(PanelGlyph.Arrow, MaterialTheme.colorScheme.onTertiaryContainer)
                EstadoPersiana(evento.apertura, R.string.history_new, Modifier.weight(1f))
            }
        }
        val origen = when (evento.tipo) {
            TipoEvento.MANUAL -> R.string.history_manual
            TipoEvento.AUTOMATICO -> R.string.history_automatic
            TipoEvento.CALIBRACION -> R.string.calibration_title
            else -> null
        }
        if (origen != null) Atributo(R.string.history_origin, stringResource(origen))
        Atributo(R.string.history_date, fecha(evento.timestamp, DateFormat.SHORT))
        Atributo(R.string.history_time, hora(evento.timestamp))
        if (evento.tipo == TipoEvento.MANUAL) Atributo(R.string.history_result, stringResource(R.string.history_order_accepted))
    }
}

@Composable
private fun EstadoPersiana(porcentaje: Int, @StringRes etiqueta: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Persiana(porcentaje, Modifier.fillMaxWidth().height(102.dp))
        Subtexto(stringResource(etiqueta), centrado = true)
        Text(stringResource(R.string.panel_percent, porcentaje), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Atributo(@StringRes etiqueta: Int, valor: String) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Subtexto(stringResource(etiqueta), Modifier.weight(1f))
        Text(valor, Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun nombreNodo(ui: LuminaUi, nodo: String) =
    if (nodo == ui.url) ui.nombrePersiana.ifBlank { stringResource(R.string.panel_device) } else nodo

private fun fecha(timestamp: Long, estilo: Int) = DateFormat.getDateInstance(estilo).format(Date(timestamp))
