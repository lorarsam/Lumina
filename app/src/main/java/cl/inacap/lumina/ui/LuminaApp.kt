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
import cl.inacap.lumina.data.LecturaGuardada
import cl.inacap.lumina.data.TipoEvento
import cl.inacap.lumina.ui.theme.LuminaTheme
import java.text.DateFormat
import java.util.Date

private enum class Acceso { PORTADA, LOGIN, REGISTRO, RECUPERACION }
private enum class Pantalla { PANEL, CONECTAR, DIAGNOSTICO, PERSONALIZAR, HISTORIAL, DETALLE, PERFIL, PERSIANAS, CONEXION, EDITAR_PERSIANA, CALIBRAR, CUENTA }

@Composable
fun LuminaApp(model: LuminaModel, pedirRed: () -> Unit) {
    val ui by model.ui.collectAsState()
    val historial by model.historial.collectAsState()
    val alertas by model.alertas.collectAsState()
    LuminaContenido(ui, historial, alertas, model::acceso, model::salir, model::configurar, model::ordenar,
        pedirRed, model::limpiarAlertas, model::calibrar, model::completarBienvenida, model::probarMovimiento,
        model::personalizar, model::editarCuenta, model::limpiarMensaje)
}

@Composable
internal fun LuminaContenido(ui: LuminaUi, historial: List<LecturaGuardada>, alertas: List<Alerta>,
                             acceder: (String, String, Boolean, String?) -> Unit, salir: () -> Unit,
                             configurarNodo: (String, String) -> Unit, ordenar: (String) -> Unit,
                             pedirRed: () -> Unit, limpiarAlertas: () -> Unit, calibrar: (Int, Int) -> Unit,
                             completarBienvenida: () -> Unit = {}, probarMovimiento: (String) -> Unit = {},
                             personalizar: (String, String) -> Unit = { _, _ -> }, editarCuenta: (String) -> Unit = {},
                             limpiarMensaje: () -> Unit = {}) {
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    Surface(Modifier.fillMaxSize().imePadding(), color = MaterialTheme.colorScheme.background) {
        when {
            ui.iniciando -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            ui.usuario == null -> FlujoAcceso(ui, limpiarMensaje, acceder)
            else -> {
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
                        })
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
                        { ir(Pantalla.CALIBRAR) }, ::abrirHistorial, { ir(Pantalla.CUENTA) }, salir)
                    Pantalla.PERSIANAS -> MisPersianas(ui, volver, { ir(Pantalla.EDITAR_PERSIANA) }, ::conexion, ::vincular)
                    Pantalla.CALIBRAR -> CalibrarPersiana(ui, volver, calibrar)
                    Pantalla.CUENTA -> MiCuenta(ui, volver) { nombre -> editarCuenta(nombre); volver() }
                }
            }
        }
    }
}

@Composable
private fun FlujoAcceso(ui: LuminaUi, limpiarMensaje: () -> Unit, acceder: (String, String, Boolean, String?) -> Unit) {
    var ruta by rememberSaveable { mutableStateOf(Acceso.PORTADA) }
    fun ir(destino: Acceso) { limpiarMensaje(); ruta = destino }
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
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp).heightIn(min = 54.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconoPanel(PanelGlyph.Sunrise, colores.primary, modifier = Modifier.size(30.dp))
                Text(stringResource(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val etiqueta = stringResource(R.string.profile_title)
                IconButton(onClick = perfil, modifier = Modifier.semantics { contentDescription = etiqueta }) { AvatarCuenta(ui, 36.dp) }
            }
        },
        bottomBar = {
            Surface(color = colores.surface) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val inicio = stringResource(R.string.panel_nav_home)
                    Box(Modifier.weight(1f).heightIn(min = 52.dp).selectable(true, role = Role.Tab, onClick = {}),
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(width = 55.dp, height = 36.dp).background(colores.primary, CircleShape), contentAlignment = Alignment.Center) {
                            IconoPanel(PanelGlyph.Home, colores.onPrimary, descripcion = inicio)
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
            content(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp))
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
