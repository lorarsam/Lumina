package cl.inacap.lumina.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.Conexion
import cl.inacap.lumina.LuminaUi
import cl.inacap.lumina.R
import cl.inacap.lumina.data.AccesoLocal
import cl.inacap.lumina.data.Apariencia

@Composable
internal fun AvatarCuenta(ui: LuminaUi, medida: Dp, modifier: Modifier = Modifier) {
    val semilla = ui.nombreCuenta.ifBlank { ui.usuario.orEmpty().substringBefore('@') }
    val iniciales = semilla.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull() }.joinToString("").uppercase()
    val colores = MaterialTheme.colorScheme
    Surface(modifier.size(medida), shape = CircleShape, color = colores.tertiaryContainer,
        contentColor = colores.onTertiaryContainer, border = BorderStroke(1.dp, colores.tertiary)) {
        Box(contentAlignment = Alignment.Center) {
            if (iniciales.isBlank()) IconoPanel(PanelGlyph.Account, modifier = Modifier.size(medida / 2))
            else Text(iniciales, fontWeight = FontWeight.Bold, style = if (medida < 48.dp)
                MaterialTheme.typography.labelLarge else MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
internal fun Perfil(ui: LuminaUi, volver: () -> Unit, persianas: () -> Unit, vincular: () -> Unit,
                    calibrar: () -> Unit, historial: () -> Unit, cuenta: () -> Unit, salir: () -> Unit,
                    apariencia: Apariencia, cambiarApariencia: (Apariencia) -> Unit) {
    val nombre = ui.nombreCuenta.ifBlank { ui.usuario.orEmpty() }
    var elegirApariencia by rememberSaveable { mutableStateOf(false) }
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        Cabecera(R.string.profile_title, volver)
        AvatarCuenta(ui, 80.dp, Modifier.align(Alignment.CenterHorizontally))
        Titulo(nombre, Modifier.align(Alignment.CenterHorizontally), centrado = true)
        if (ui.nombreCuenta.isNotBlank()) ui.usuario?.let {
            Subtexto(it, Modifier.align(Alignment.CenterHorizontally), centrado = true)
        }
        Spacer(Modifier.height(4.dp))
        OpcionPerfil(PanelGlyph.Blind, R.string.profile_blinds, R.string.profile_blinds_help, persianas)
        OpcionPerfil(PanelGlyph.Add, R.string.profile_add, R.string.profile_add_help, vincular)
        OpcionPerfil(PanelGlyph.Tune, R.string.calibration_title, R.string.profile_calibration_help, calibrar)
        OpcionPerfil(PanelGlyph.History, R.string.profile_activity, R.string.profile_activity_help, historial)
        OpcionPerfil(PanelGlyph.Account, R.string.profile_account, R.string.profile_account_help, cuenta)
        OpcionPerfil(PanelGlyph.Sun, R.string.profile_appearance, apariencia.etiqueta()) { elegirApariencia = true }
        Spacer(Modifier.weight(1f))
        val colores = MaterialTheme.colorScheme
        ui.mensaje?.let { Text(it, color = colores.error) }
        OutlinedButton(onClick = salir, enabled = !ui.ocupado, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colores.error.copy(alpha = .55f)),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = colores.errorContainer.copy(alpha = .48f), contentColor = colores.error)) {
            IconoPanel(PanelGlyph.Logout, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.profile_sign_out), textAlign = TextAlign.Center)
        }
    }
    if (elegirApariencia) AlertDialog(
        onDismissRequest = { elegirApariencia = false },
        title = { Text(stringResource(R.string.profile_appearance)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Apariencia.entries.forEach { opcion ->
                    val activa = opcion == apariencia
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(activa, role = Role.RadioButton) {
                        cambiarApariencia(opcion)
                        elegirApariencia = false
                    }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RadioButton(selected = activa, onClick = null)
                        Text(stringResource(opcion.etiqueta()))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { elegirApariencia = false }) { Text(stringResource(R.string.action_close)) } },
    )
}

@StringRes
private fun Apariencia.etiqueta() = when (this) {
    Apariencia.CLARA -> R.string.appearance_light
    Apariencia.OSCURA -> R.string.appearance_dark
    Apariencia.SISTEMA -> R.string.appearance_system
}

@Composable
private fun OpcionPerfil(icono: PanelGlyph, @StringRes titulo: Int, @StringRes descripcion: Int, tocar: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    Surface(onClick = tocar, modifier = Modifier.fillMaxWidth(), color = colores.surfaceContainer,
        shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colores.outlineVariant)) {
        Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconoPanel(icono)
            Column(Modifier.weight(1f)) {
                Text(stringResource(titulo), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Slug(stringResource(descripcion))
            }
            IconoPanel(PanelGlyph.Next, colores.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun MisPersianas(ui: LuminaUi, volver: () -> Unit, editar: () -> Unit, configurar: () -> Unit, vincular: () -> Unit) {
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        Cabecera(R.string.profile_blinds, volver)
        if (ui.url.isNotBlank()) {
            TarjetaLumina {
                Titulo(ui.nombrePersiana.ifBlank { stringResource(R.string.panel_device) })
                if (ui.ubicacionPersiana.isNotBlank()) Subtexto(ui.ubicacionPersiana)
                Subtexto(ui.url)
                Subtexto(stringResource(estadoConexion(ui.conexion)))
            }
            Accion(R.string.setup_personalize, icono = PanelGlyph.Blind, tocar = editar)
            Accion(R.string.panel_link_device_change, contorno = true, icono = PanelGlyph.Phone, tocar = configurar)
        } else {
            TarjetaLumina { Subtexto(stringResource(R.string.panel_link_device_empty)) }
            Accion(R.string.panel_link_device_action, tocar = vincular)
        }
    }
}

@Composable
internal fun MiCuenta(ui: LuminaUi, volver: () -> Unit, guardar: (String) -> Unit) {
    var nombre by rememberSaveable(ui.usuario) { mutableStateOf(ui.nombreCuenta) }
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        Cabecera(R.string.profile_account, volver)
        AvatarCuenta(ui, 80.dp, Modifier.align(Alignment.CenterHorizontally))
        ui.usuario?.let { Subtexto(it, Modifier.align(Alignment.CenterHorizontally), centrado = true) }
        CampoLumina(nombre, { nombre = it.take(AccesoLocal.LIMITE_USUARIO) }, R.string.auth_name, PanelGlyph.Account)
        Subtexto(stringResource(R.string.auth_local_notice))
        Accion(R.string.action_save, habilitada = nombre.isNotBlank()) { guardar(nombre) }
    }
}

@Composable
internal fun CalibrarPersiana(ui: LuminaUi, volver: () -> Unit, guardar: (Int, Int) -> Unit) {
    var alto by rememberSaveable(ui.url) { mutableStateOf<String?>(null) }
    var bajo by rememberSaveable(ui.url) { mutableStateOf<String?>(null) }
    val h = (alto ?: ui.lectura?.alto?.toString()).orEmpty()
    val l = (bajo ?: ui.lectura?.bajo?.toString()).orEmpty()
    val hv = h.toIntOrNull()
    val lv = l.toIntOrNull()
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        Cabecera(R.string.calibration_title, volver)
        TarjetaLumina {
            IconoPanel(PanelGlyph.Sun, MaterialTheme.colorScheme.primary)
            Titulo(stringResource(R.string.panel_light))
            val muestra = ui.lectura
            Subtexto(if (muestra == null || ui.conexion != Conexion.EN_LINEA) stringResource(R.string.panel_no_reading)
                else stringResource(if (muestra.simulada) R.string.panel_adc_simulated else R.string.panel_adc, muestra.adc))
        }
        TarjetaLumina {
            Titulo(stringResource(R.string.calibration_thresholds))
            Subtexto(stringResource(R.string.calibration_thresholds_help))
            CampoLumina(h, { alto = it }, R.string.calibration_open_adc, tipo = KeyboardType.Number)
            CampoLumina(l, { bajo = it }, R.string.calibration_close_adc, tipo = KeyboardType.Number)
            Accion(R.string.calibration_save, habilitada = ui.lectura != null && ui.claveLista && !ui.ocupado && hv != null && lv != null) {
                if (hv != null && lv != null) guardar(hv, lv)
            }
            if (ui.pendiente) Subtexto(stringResource(R.string.calibration_pending))
            ui.mensaje?.let { Subtexto(it) }
        }
    }
}

@Composable
internal fun Slug(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
