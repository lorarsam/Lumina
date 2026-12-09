package cl.inacap.lumina.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.Conexion
import cl.inacap.lumina.LuminaUi
import cl.inacap.lumina.R
import cl.inacap.lumina.data.AccesoLocal
import cl.inacap.lumina.data.Protocolo

internal enum class PasoVinculo(@get:StringRes val titulo: Int) {
    CONECTAR(R.string.setup_connect), CALIBRAR(R.string.setup_calibration), PERSONALIZAR(R.string.setup_personalize),
}

@Composable
internal fun BienvenidaPersiana(empezar: () -> Unit, omitir: () -> Unit) {
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        Cabecera(volver = omitir)
        val colores = MaterialTheme.colorScheme
        Box(Modifier.fillMaxWidth().heightIn(min = 244.dp).clip(MaterialTheme.shapes.large)
            .background(Brush.radialGradient(listOf(colores.tertiaryContainer, colores.surfaceContainerLow))),
            contentAlignment = Alignment.Center) {
            Persiana(OrdenRapida.MITAD.apertura, Modifier.size(208.dp))
        }
        Titulo(stringResource(R.string.setup_intro))
        Subtexto(stringResource(R.string.setup_intro_help))
        Spacer(Modifier.weight(1f))
        Accion(R.string.action_start, tocar = empezar)
        Accion(R.string.action_skip, contorno = true, tocar = omitir)
    }
}

@Composable
internal fun FormularioConexion(ui: LuminaUi, asistente: Boolean, volver: () -> Unit, guardar: (String, String) -> Unit) {
    var url by rememberSaveable(asistente, ui.url) { mutableStateOf(if (asistente) "" else ui.url) }
    var clave by remember { mutableStateOf("") }
    var ayuda by rememberSaveable { mutableStateOf(false) }
    var intento by rememberSaveable { mutableStateOf(false) }
    var confirmarReemplazo by remember { mutableStateOf(false) }
    val claveValida = clave.isBlank() || Protocolo.formatoClaveValido(clave.trim())
    val urlNormalizada = runCatching { Protocolo.base(url) }.getOrNull()
    val reemplaza = ui.url.isNotBlank() && urlNormalizada != null && urlNormalizada != ui.url
    val foco = LocalFocusManager.current
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (asistente) CabeceraPaso(PasoVinculo.CONECTAR, volver) else Cabecera(R.string.setup_connection_settings, volver)
        Spacer(Modifier.weight(.55f))
        Halo(PanelGlyph.Phone, Modifier.align(Alignment.CenterHorizontally), medida = 148.dp, anillos = true)
        Titulo(stringResource(R.string.setup_connect_heading), Modifier.align(Alignment.CenterHorizontally), centrado = true)
        Subtexto(stringResource(R.string.setup_connect_help), Modifier.align(Alignment.CenterHorizontally), centrado = true)
        if (asistente && ui.url.isNotBlank()) Subtexto(stringResource(R.string.setup_single_node))
        CampoLumina(url, { url = it }, R.string.setup_url, PanelGlyph.Phone, KeyboardType.Uri,
            error = intento && urlNormalizada == null, ayuda = if (intento && urlNormalizada == null) stringResource(R.string.setup_url_invalid) else null)
        CampoLumina(clave, { clave = it }, R.string.setup_key, PanelGlyph.Lock, KeyboardType.Password,
            secreto = true, error = !claveValida, ayuda = if (ui.claveLista && urlNormalizada == ui.url)
                stringResource(R.string.setup_key_saved) else stringResource(R.string.setup_key_hint, Protocolo.LONGITUD_CLAVE_HEX))
        ui.mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.weight(1f))
        Accion(if (asistente) R.string.setup_connect_action else R.string.action_save,
            habilitada = !ui.ocupado && url.isNotBlank() && claveValida) {
            intento = true
            if (urlNormalizada != null) {
                foco.clearFocus()
                if (reemplaza) confirmarReemplazo = true else guardar(url, clave)
            }
        }
        TextButton(onClick = { ayuda = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.setup_connection_help))
        }
    }
    if (confirmarReemplazo) AlertDialog(
        onDismissRequest = { confirmarReemplazo = false },
        title = { Text(stringResource(R.string.setup_replace_title)) },
        text = { Text(stringResource(R.string.setup_replace_help)) },
        confirmButton = {
            TextButton(enabled = reemplaza && claveValida && !ui.ocupado, onClick = {
                confirmarReemplazo = false
                guardar(url, clave)
            }) { Text(stringResource(R.string.setup_replace_action)) }
        },
        dismissButton = { TextButton(onClick = { confirmarReemplazo = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (ayuda) AvisoInformativo(R.string.setup_connection_help, R.string.setup_connection_info) { ayuda = false }
}

@Composable
internal fun CalibracionInicial(ui: LuminaUi, volver: () -> Unit, continuar: () -> Unit,
                                pedirRed: () -> Unit, mover: (String) -> Unit) {
    val lectura = ui.lectura.takeIf { ui.conexion == Conexion.EN_LINEA }
    val colores = MaterialTheme.colorScheme
    val orden = lectura?.let { if (it.porcentaje > 0) OrdenRapida.CERRAR else OrdenRapida.ABRIR }
    var confirmar by remember { mutableStateOf<OrdenRapida?>(null) }
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        CabeceraPaso(PasoVinculo.CALIBRAR, volver)
        Spacer(Modifier.height(10.dp))
        IconoPanel(PanelGlyph.Sun, colores.primary, modifier = Modifier.align(Alignment.CenterHorizontally).size(76.dp))
        Subtexto(stringResource(R.string.setup_check_sensor), Modifier.align(Alignment.CenterHorizontally), centrado = true)
        Titulo(stringResource(if (lectura != null) R.string.setup_light_detected else estadoConexion(ui.conexion)),
            Modifier.align(Alignment.CenterHorizontally), centrado = true)
        Spacer(Modifier.height(4.dp))
        EstadoComponente(R.string.setup_sensor, lectura?.let {
            stringResource(if (it.simulada) R.string.panel_adc_simulated else R.string.panel_adc, it.adc)
        } ?: stringResource(R.string.panel_no_reading), lectura != null)
        EstadoComponente(R.string.setup_servo,
            stringResource(if (ui.controla) R.string.setup_remote_ready else R.string.setup_remote_pending), ui.controla)
        if (ui.conexion == Conexion.PERMISO) Accion(R.string.panel_allow_network, tocar = pedirRed)
        if (ui.conexion == Conexion.RECONECTANDO) Subtexto(stringResource(R.string.setup_connect_help))
        Accion(R.string.setup_test_motion, contorno = true, icono = PanelGlyph.Play,
            habilitada = orden != null && ui.controla && !ui.ocupado) { confirmar = orden }
        ui.mensaje?.let { Subtexto(it) }
        Spacer(Modifier.weight(1f))
        Accion(R.string.action_continue, habilitada = lectura != null && !ui.ocupado, tocar = continuar)
    }
    confirmar?.let { accion ->
        AlertDialog(onDismissRequest = { confirmar = null }, title = { Text(stringResource(R.string.setup_test_motion)) },
            text = { Text(stringResource(R.string.setup_test_confirm, stringResource(accion.etiqueta))) },
            confirmButton = { TextButton(enabled = ui.controla && !ui.ocupado, onClick = { confirmar = null; mover(accion.orden) }) {
                Text(stringResource(R.string.action_continue))
            } }, dismissButton = { TextButton(onClick = { confirmar = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}

@Composable
internal fun PersonalizarPersiana(ui: LuminaUi, asistente: Boolean, volver: () -> Unit, guardar: (String, String) -> Unit) {
    var nombre by rememberSaveable(ui.url) { mutableStateOf(ui.nombrePersiana) }
    var lugar by rememberSaveable(ui.url) { mutableStateOf(ui.ubicacionPersiana) }
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (asistente) {
            CabeceraPaso(PasoVinculo.PERSONALIZAR, volver)
            Halo(PanelGlyph.Check, Modifier.align(Alignment.CenterHorizontally), medida = 86.dp)
            Titulo(stringResource(R.string.setup_success), Modifier.align(Alignment.CenterHorizontally), centrado = true)
        } else Cabecera(R.string.setup_personalize, volver)
        CampoLumina(nombre, { nombre = it.take(AccesoLocal.LIMITE_USUARIO) }, R.string.setup_name, PanelGlyph.Blind)
        CampoLumina(lugar, { lugar = it.take(AccesoLocal.LIMITE_USUARIO) }, R.string.setup_location, PanelGlyph.Home)
        Spacer(Modifier.weight(1f))
        Accion(if (asistente) R.string.setup_finish else R.string.action_save, habilitada = nombre.isNotBlank()) { guardar(nombre, lugar) }
    }
}

@Composable
private fun CabeceraPaso(paso: PasoVinculo, volver: () -> Unit) {
    Cabecera(paso.titulo, volver)
    Subtexto(stringResource(R.string.setup_step, paso.ordinal + 1, PasoVinculo.entries.size),
        Modifier.fillMaxWidth(), centrado = true)
}

@StringRes
internal fun estadoConexion(conexion: Conexion) = when (conexion) {
    Conexion.CONFIGURAR -> R.string.panel_link_unconfigured
    Conexion.PERMISO -> R.string.panel_link_permission
    Conexion.CONECTANDO -> R.string.panel_link_checking
    Conexion.EN_LINEA -> R.string.panel_link_online
    Conexion.RECONECTANDO -> R.string.panel_link_retrying
}

@Composable
private fun EstadoComponente(@StringRes etiqueta: Int, valor: String, disponible: Boolean) {
    TarjetaLumina {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(etiqueta), Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text(valor, style = MaterialTheme.typography.labelMedium,
                color = if (disponible) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun AvisoInformativo(@StringRes titulo: Int, @StringRes mensaje: Int, cerrar: () -> Unit) {
    AlertDialog(onDismissRequest = cerrar, title = { Text(stringResource(titulo)) }, text = { Text(stringResource(mensaje)) },
        confirmButton = { TextButton(onClick = cerrar) { Text(stringResource(R.string.action_close)) } })
}
