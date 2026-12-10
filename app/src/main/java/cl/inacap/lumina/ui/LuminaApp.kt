package cl.inacap.lumina.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import cl.inacap.lumina.LuminaModel
import cl.inacap.lumina.LuminaUi
import cl.inacap.lumina.R
import cl.inacap.lumina.data.Alerta
import cl.inacap.lumina.data.Apariencia
import cl.inacap.lumina.data.LecturaGuardada
import cl.inacap.lumina.data.TipoEvento
import cl.inacap.lumina.ui.theme.LuminaTheme
import cl.inacap.lumina.ui.theme.LocalLuminaOscuro
import cl.inacap.lumina.ui.theme.naranjaLumina
import cl.inacap.lumina.ui.theme.tintaSobreNaranja
import java.text.DateFormat
import java.util.Date

private enum class Acceso { PORTADA, LOGIN, REGISTRO, RECUPERACION }
private enum class Pantalla { PANEL, CONECTAR, DIAGNOSTICO, PERSONALIZAR, HISTORIAL, DETALLE, PERFIL, PERSIANAS, CONEXION, EDITAR_PERSIANA, CALIBRAR, CUENTA }

@Composable
fun LuminaApp(model: LuminaModel, pedirRed: () -> Unit) {
    val ui by model.ui.collectAsState()
    val historial by model.historial.collectAsState()
    val alertas by model.alertas.collectAsState()
    val apariencia by model.apariencia.collectAsState()
    LuminaTheme(apariencia) {
        LuminaContenido(ui, historial, alertas, model::acceso, model::salir, model::configurar, model::ordenar,
            pedirRed, model::limpiarAlertas, model::calibrar, model::completarBienvenida, model::probarMovimiento,
            model::personalizar, model::editarCuenta, model::limpiarMensaje, apariencia, model::cambiarApariencia,
            model::cambiarModo)
    }
}

@Composable
internal fun LuminaContenido(ui: LuminaUi, historial: List<LecturaGuardada>, alertas: List<Alerta>,
                             acceder: (String, String, String?) -> Unit, salir: () -> Unit,
                             configurarNodo: (String, String) -> Unit, ordenar: (String) -> Unit,
                             pedirRed: () -> Unit, limpiarAlertas: () -> Unit, calibrar: (Int, Int) -> Unit,
                             completarBienvenida: () -> Unit = {}, probarMovimiento: (String) -> Unit = {},
                             personalizar: (String, String) -> Unit = { _, _ -> }, editarCuenta: (String) -> Unit = {},
                             limpiarMensaje: () -> Unit = {}, apariencia: Apariencia = Apariencia.SISTEMA,
                             cambiarApariencia: (Apariencia) -> Unit = {}, cambiarModo: (Boolean) -> Unit = {}) {
    val view = LocalView.current
    val oscuro = LocalLuminaOscuro.current
    var acceso by rememberSaveable { mutableStateOf(Acceso.PORTADA) }
    val esPortada = !ui.iniciando && ui.usuario == null && acceso == Acceso.PORTADA
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !oscuro && !esPortada
                isAppearanceLightNavigationBars = !oscuro
            }
        }
    }
    Surface(Modifier.fillMaxSize().imePadding(), color = MaterialTheme.colorScheme.background) {
        when {
            ui.iniciando -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            ui.usuario == null -> FlujoAcceso(ui, acceso, { acceso = it }, limpiarMensaje, acceder)
            else -> {
                LaunchedEffect(ui.usuario) { acceso = Acceso.PORTADA }
                var pantalla by rememberSaveable(ui.usuario) { mutableStateOf(Pantalla.PANEL) }
                var desdeVinculo by rememberSaveable { mutableStateOf(Pantalla.PANEL) }
                var desdeHistorial by rememberSaveable { mutableStateOf(Pantalla.PANEL) }
                var desdeDetalle by rememberSaveable { mutableStateOf(Pantalla.HISTORIAL) }
                var desdeConexion by rememberSaveable { mutableStateOf(Pantalla.PERSIANAS) }
                var eventoId by rememberSaveable { mutableStateOf<Long?>(null) }
                var revisionEnviada by rememberSaveable { mutableStateOf<Int?>(null) }
                val estadosPantalla = rememberSaveableStateHolder()
                val bienvenida = ui.bienvenidaPendiente && ui.url.isBlank() && pantalla == Pantalla.PANEL
                fun ir(destino: Pantalla) { limpiarMensaje(); pantalla = destino }
                fun vincular() { desdeVinculo = pantalla; ir(Pantalla.CONECTAR) }
                fun conexion() { desdeConexion = pantalla; ir(Pantalla.CONEXION) }
                fun abrirHistorial() { desdeHistorial = pantalla; ir(Pantalla.HISTORIAL) }
                fun detalle(id: Long) { eventoId = id; desdeDetalle = pantalla; ir(Pantalla.DETALLE) }
                val volver: () -> Unit = {
                    revisionEnviada = null
                    if (bienvenida) completarBienvenida() else ir(when (pantalla) {
                        Pantalla.CONECTAR -> desdeVinculo
                        Pantalla.DIAGNOSTICO -> Pantalla.CONECTAR
                        Pantalla.PERSONALIZAR -> Pantalla.DIAGNOSTICO
                        Pantalla.CONEXION -> desdeConexion
                        Pantalla.HISTORIAL -> desdeHistorial
                        Pantalla.DETALLE -> desdeDetalle
                        Pantalla.PERSIANAS, Pantalla.CALIBRAR, Pantalla.CUENTA -> Pantalla.PERFIL
                        Pantalla.EDITAR_PERSIANA -> Pantalla.PERSIANAS
                        else -> Pantalla.PANEL
                    })
                }
                BackHandler(enabled = bienvenida || pantalla != Pantalla.PANEL, onBack = volver)
                LaunchedEffect(ui.revisionConexion, revisionEnviada, pantalla) {
                    val anterior = revisionEnviada ?: return@LaunchedEffect
                    if (ui.revisionConexion > anterior) {
                        revisionEnviada = null
                        when (pantalla) {
                            Pantalla.CONECTAR -> ir(Pantalla.DIAGNOSTICO)
                            Pantalla.CONEXION -> ir(desdeConexion)
                            else -> Unit
                        }
                    }
                }
                if (bienvenida) BienvenidaPersiana({ completarBienvenida(); vincular() }, completarBienvenida)
                else when (pantalla) {
                    Pantalla.PANEL -> MarcoPanel(ui, ::abrirHistorial, ::vincular, { ir(Pantalla.PERFIL) }) { modifier ->
                        Inicio(modifier, ui, historial, ordenar, configurar = {
                            if (ui.url.isBlank()) vincular() else conexion()
                        }, pedirRed, verAlertas = {
                            val corte = alertas.firstOrNull {
                                it.nodo == ui.url && it.tipo in setOf(TipoEvento.CONEXION, TipoEvento.SEGURIDAD, TipoEvento.RECUPERACION)
                            }?.takeUnless { it.tipo == TipoEvento.RECUPERACION }
                            if (corte == null) abrirHistorial() else detalle(corte.id)
                        }, cambiarModo = cambiarModo)
                    }
                    Pantalla.CONECTAR, Pantalla.CONEXION -> FormularioConexion(ui, pantalla == Pantalla.CONECTAR, volver) { url, clave ->
                        revisionEnviada = ui.revisionConexion
                        configurarNodo(url, clave)
                    }
                    Pantalla.DIAGNOSTICO -> CalibracionInicial(ui, volver, { ir(Pantalla.PERSONALIZAR) }, pedirRed, probarMovimiento)
                    Pantalla.PERSONALIZAR, Pantalla.EDITAR_PERSIANA -> PersonalizarPersiana(ui, pantalla == Pantalla.PERSONALIZAR, volver) { nombre, lugar ->
                        personalizar(nombre, lugar)
                        ir(if (pantalla == Pantalla.PERSONALIZAR) Pantalla.PANEL else Pantalla.PERSIANAS)
                    }
                    Pantalla.HISTORIAL -> estadosPantalla.SaveableStateProvider(Pantalla.HISTORIAL.name) {
                        HistorialActividad(ui, alertas, volver, ::detalle, limpiarAlertas)
                    }
                    Pantalla.DETALLE -> DetalleActividad(ui, alertas.firstOrNull { it.id == eventoId }, volver)
                    Pantalla.PERFIL -> Perfil(ui, volver, { ir(Pantalla.PERSIANAS) }, ::vincular,
                        { ir(Pantalla.CALIBRAR) }, ::abrirHistorial, { ir(Pantalla.CUENTA) }, salir, apariencia, cambiarApariencia)
                    Pantalla.PERSIANAS -> MisPersianas(ui, volver, { ir(Pantalla.EDITAR_PERSIANA) }, ::conexion, ::vincular)
                    Pantalla.CALIBRAR -> CalibrarPersiana(ui, volver, calibrar)
                    Pantalla.CUENTA -> MiCuenta(ui, volver) { nombre -> editarCuenta(nombre); volver() }
                }
            }
        }
    }
}

@Composable
private fun FlujoAcceso(ui: LuminaUi, ruta: Acceso, cambiarRuta: (Acceso) -> Unit, limpiarMensaje: () -> Unit,
                        acceder: (String, String, String?) -> Unit) {
    fun ir(destino: Acceso) { limpiarMensaje(); cambiarRuta(destino) }
    val volver: () -> Unit = { ir(if (ruta == Acceso.RECUPERACION) Acceso.LOGIN else Acceso.PORTADA) }
    BackHandler(ruta != Acceso.PORTADA, volver)
    when (ruta) {
        Acceso.PORTADA -> Portada({ ir(Acceso.LOGIN) }, { ir(Acceso.REGISTRO) })
        Acceso.LOGIN, Acceso.REGISTRO -> key(ruta) {
            val registro = ruta == Acceso.REGISTRO
            FormularioAcceso(ui, registro, volver, { ir(if (registro) Acceso.LOGIN else Acceso.REGISTRO) },
                { ir(Acceso.RECUPERACION) }, acceder)
        }
        Acceso.RECUPERACION -> RecuperarAcceso(volver)
    }
}

@Composable
private fun MarcoPanel(ui: LuminaUi, historial: () -> Unit, vincular: () -> Unit, perfil: () -> Unit,
                       content: @Composable (Modifier) -> Unit) {
    val colores = MaterialTheme.colorScheme
    Scaffold(containerColor = colores.background,
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp).heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                LogoLumina(Modifier.size(26.dp))
                Text(stringResource(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val etiqueta = stringResource(R.string.profile_title)
                IconButton(onClick = perfil, modifier = Modifier.semantics { contentDescription = etiqueta }) {
                    val inicial = ui.nombreCuenta.ifBlank { ui.usuario.orEmpty() }.trim().take(1).uppercase()
                    Surface(Modifier.size(34.dp), shape = CircleShape, color = colores.surfaceContainerHigh) {
                        Box(contentAlignment = Alignment.Center) {
                            if (inicial.isNotEmpty()) Text(inicial, style = MaterialTheme.typography.labelLarge)
                            else IconoPanel(PanelGlyph.Account, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = colores.surface) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val inicio = stringResource(R.string.panel_nav_home)
                    Box(Modifier.weight(1f).heightIn(min = 52.dp).selectable(true, role = Role.Tab, onClick = {}),
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(width = 55.dp, height = 36.dp).background(naranjaLumina, CircleShape), contentAlignment = Alignment.Center) {
                            IconoPanel(PanelGlyph.Home, tintaSobreNaranja, descripcion = inicio)
                        }
                    }
                    IconButton(onClick = historial, modifier = Modifier.weight(1f)) {
                        IconoPanel(PanelGlyph.History, descripcion = stringResource(R.string.history_title))
                    }
                    IconButton(onClick = vincular, modifier = Modifier.weight(1f)) {
                        IconoPanel(PanelGlyph.Add, descripcion = stringResource(R.string.panel_add_device))
                    }
                }
            }
        }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            content(Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun MarcoVistaPreviaInicio(ui: LuminaUi, content: @Composable (Modifier) -> Unit) {
    LuminaTheme { MarcoPanel(ui, {}, {}, {}, content) }
}

@Composable
internal fun Grafico(datos: List<LecturaGuardada>) {
    val muestras = datos.take(60).asReversed()
    if (muestras.isEmpty()) return
    val rango = maxOf(1, muestras.maxOf { maxOf(it.adc, it.alto) })
    val naranja = MaterialTheme.colorScheme.primary
    val cuadricula = MaterialTheme.colorScheme.outlineVariant
    val marca = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.fillMaxWidth().height(112.dp)) {
        for (i in 0..4) {
            val y = size.height * i / 4f
            drawLine(cuadricula, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        val umbral = size.height * (1f - muestras.last().alto.toFloat() / rango)
        drawLine(marca, Offset(0f, umbral), Offset(size.width, umbral), 1.dp.toPx())
        val dx = size.width / (muestras.size - 1).coerceAtLeast(1)
        val puntos = muestras.mapIndexed { index, muestra -> Offset(dx * index, size.height * (1f - muestra.adc.toFloat() / rango)) }
        if (puntos.size == 1) drawCircle(naranja, 3.dp.toPx(), puntos.first())
        else puntos.zipWithNext().forEach { (a, b) -> drawLine(naranja, a, b, 2.dp.toPx()) }
    }
    Text(stringResource(R.string.panel_time_range, hora(muestras.first().timestamp), hora(muestras.last().timestamp)),
        style = MaterialTheme.typography.labelSmall)
}

internal fun hora(timestamp: Long) = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(timestamp))
