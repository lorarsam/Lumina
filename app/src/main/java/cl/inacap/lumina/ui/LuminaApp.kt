package cl.inacap.lumina.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.Conexion
import cl.inacap.lumina.LuminaModel
import cl.inacap.lumina.LuminaUi
import cl.inacap.lumina.R
import cl.inacap.lumina.data.Alerta
import cl.inacap.lumina.data.LecturaGuardada
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private enum class Pantalla(val titulo: String, val simbolo: String) {
    INICIO("Inicio", "▤"), ALERTAS("Alertas", "◇"), CALIBRACION("Calibración", "☷"),
}

@Composable
fun LuminaApp(model: LuminaModel, pedirRed: () -> Unit) {
    val ui by model.ui.collectAsState()
    val historial by model.historial.collectAsState()
    val alertas by model.alertas.collectAsState()
    var tab by rememberSaveable(ui.usuario) { mutableStateOf(Pantalla.INICIO) }
    var configurar by rememberSaveable(ui.usuario) { mutableStateOf(false) }
    val nombre = stringResource(R.string.app_name)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        when {
            ui.iniciando -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            ui.usuario == null -> Acceso(nombre, ui, model::acceso)
            else -> Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = { Encabezado(nombre, tab.titulo, ui, { configurar = true }, model::salir) },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        Pantalla.entries.forEach { item ->
                            NavigationBarItem(selected = tab == item, onClick = { tab = item },
                                icon = { Text(item.simbolo, style = MaterialTheme.typography.titleLarge) },
                                label = { Text(item.titulo) })
                        }
                    }
                },
            ) { padding ->
                val body = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)
                when (tab) {
                    Pantalla.INICIO -> Inicio(body, ui, historial, model::ordenar, { configurar = true }, pedirRed)
                    Pantalla.ALERTAS -> Alertas(body, ui, alertas, model::limpiarAlertas)
                    Pantalla.CALIBRACION -> Calibracion(body, ui, model::calibrar)
                }
            }
        }
        if (configurar && ui.usuario != null) Configurar(ui, { configurar = false }) { url, key ->
            model.configurar(url, key)
            configurar = false
        }
    }
}

@Composable
private fun Logo(nombre: String, size: Int) {
    Image(painterResource(R.drawable.ic_lumina), nombre, Modifier.size(size.dp))
}

@Composable
private fun Acceso(nombre: String, ui: LuminaUi, entrar: (String, String, Boolean) -> Unit) {
    var usuario by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mostrar by remember { mutableStateOf(false) }
    var recordar by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Spacer(Modifier.height(18.dp))
        Logo(nombre, 82)
        Text("CONTROL LOCAL DE PERSIANAS", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
        Text("Bienvenido a $nombre", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(if (ui.nuevaCuenta) "Crea tu cuenta local para empezar." else "Inicia sesión para controlar tu persiana.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Tarjeta {
            OutlinedTextField(usuario, { usuario = it }, label = { Text("Usuario") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text("Contraseña") }, singleLine = true,
                visualTransformation = if (mostrar) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = { TextButton(onClick = { mostrar = !mostrar }) { Text(if (mostrar) "Ocultar" else "Ver") } },
                modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Recordar sesión por 24 h", Modifier.weight(1f))
                Switch(recordar, { recordar = it })
            }
            Button(onClick = { entrar(usuario, password, recordar); password = "" }, enabled = !ui.ocupado && usuario.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()) { Text(if (ui.nuevaCuenta) "Crear cuenta de Lumina" else "Iniciar sesión") }
            ui.mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Tarjeta(tono = true) {
            Text("Nodo A · ESP32", style = MaterialTheme.typography.titleMedium)
            Text("Control por Wi-Fi. Configura la conexión después de iniciar sesión.")
        }
    }
}

@Composable
private fun Encabezado(nombre: String, titulo: String, ui: LuminaUi, configurar: () -> Unit, salir: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Logo(nombre, 40)
            Column(Modifier.weight(1f)) {
                Text("$nombre · $titulo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Estado(ui.conexion)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("Cuenta") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Conexión del Nodo A") }, onClick = { menu = false; configurar() })
                    DropdownMenuItem(text = { Text("Cerrar sesión") }, onClick = { menu = false; salir() })
                }
            }
        }
    }
}

@Composable
private fun Estado(conexion: Conexion) {
    val texto = when (conexion) {
        Conexion.CONFIGURAR -> "Sin configurar"
        Conexion.PERMISO -> "Permiso de red pendiente"
        Conexion.CONECTANDO -> "Conectando…"
        Conexion.EN_LINEA -> "Nodo A en línea"
        Conexion.RECONECTANDO -> "Reconectando…"
    }
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = if (conexion == Conexion.EN_LINEA) colors.secondaryContainer else colors.surfaceVariant) {
        Text("●  $texto", Modifier.padding(horizontal = 9.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium,
            color = if (conexion == Conexion.EN_LINEA) colors.onSecondaryContainer else colors.onSurfaceVariant)
    }
}

@Composable
private fun Tarjeta(tono: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = if (tono) colors.surfaceVariant else colors.surface),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun Inicio(modifier: Modifier, ui: LuminaUi, historial: List<LecturaGuardada>, ordenar: (String) -> Unit,
                   configurar: () -> Unit, pedirRed: () -> Unit) {
    val lectura = ui.lectura
    val listo = ui.controla && !ui.ocupado
    val nodo = historial.filter { it.nodo == ui.url }
    val ultimaGuardada = nodo.firstOrNull()
    val posicion = lectura?.porcentaje ?: ultimaGuardada?.porcentaje
    var borrador by remember { mutableFloatStateOf(0f) }
    var editando by remember { mutableStateOf(false) }
    LaunchedEffect(posicion) { if (!editando) borrador = posicion?.toFloat() ?: 0f }
    Column(modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("CONTROL DE LUZ NATURAL", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Text("Tu persiana", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Tarjeta(tono = true) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Modo automático", style = MaterialTheme.typography.titleLarge)
                    Text(when (lectura?.modo) { "AUTO" -> "El Nodo A responde a la luz del LDR"; "MANUAL" -> "Control manual temporal"; else -> "Esperando datos del Nodo A" })
                }
                Switch(checked = lectura?.modo == "AUTO", enabled = listo && lectura != null,
                    onCheckedChange = { activar ->
                        if (activar) ordenar("ACT:AUTO") else posicion?.let { ordenar("POS:$it") }
                    })
            }
        }
        Tarjeta {
            Text("Apertura de láminas", style = MaterialTheme.typography.titleLarge)
            Text(posicion?.let { "$it % abierta" } ?: "Sin lectura", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Persiana(if (editando) borrador.roundToInt() else posicion ?: 0)
            val angulo = lectura?.angulo ?: ultimaGuardada?.angulo
            Text(angulo?.let { "Ángulo ordenado: $it°" } ?: "Ángulo sin confirmar")
            Slider(value = if (editando) borrador else posicion?.toFloat() ?: 0f, enabled = listo,
                onValueChange = { borrador = it; editando = true }, valueRange = 0f..100f,
                onValueChangeFinished = { if (editando) { editando = false; ordenar("POS:${borrador.roundToInt()}") } })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Cerrar" to "ACT:OFF", "Mitad" to "POS:50", "Abrir" to "ACT:ON").forEach { (label, action) ->
                    FilledTonalButton(onClick = { ordenar(action) }, enabled = listo, modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 10.dp)) { Text(label) }
                }
            }
            ui.mensaje?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Tarjeta(tono = true) {
            Text("Nodo A · Sensor y servo", style = MaterialTheme.typography.titleMedium)
            val adc = lectura?.adc ?: ultimaGuardada?.adc
            val simulada = lectura?.simulada ?: ultimaGuardada?.simulada ?: false
            Text(adc?.let { "$it ADC${if (simulada) " · Simulado" else ""}" } ?: "ADC: —", style = MaterialTheme.typography.headlineSmall)
            (ui.recibida ?: ultimaGuardada?.timestamp)?.let { Text("Última muestra: ${hora(it)}${if (ui.conexion != Conexion.EN_LINEA) " · Sin actualizar" else ""}") }
            if (ui.conexion == Conexion.PERMISO) Button(onClick = pedirRed) { Text("Permitir acceso a la red local") }
            else if (!ui.claveLista || ui.conexion == Conexion.CONFIGURAR) Button(onClick = configurar) { Text("Configurar conexión") }
            else if (lectura?.siguiente == 0L) Text("Control remoto no disponible en el Nodo A")
            if (ui.url.isNotBlank()) Text(ui.url, style = MaterialTheme.typography.labelMedium)
        }
        Tarjeta {
            Text("Historial de luz", style = MaterialTheme.typography.titleMedium)
            if (nodo.isEmpty()) Text("Las lecturas válidas aparecerán aquí, incluso sin conexión.")
            else Grafico(nodo)
        }
    }
}

@Composable
private fun Persiana(porcentaje: Int) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(145.dp).background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surfaceVariant)), RoundedCornerShape(14.dp))) {
        val margin = 16.dp.toPx()
        val step = (size.height - 2 * margin) / 9f
        val thickness = step * (0.96f - 0.70f * porcentaje / 100f)
        for (index in 0..8) {
            val y = margin + step * index + (step - thickness) / 2
            drawRoundRect(colors.primary.copy(alpha = 0.55f), Offset(margin, y), Size(size.width - 2 * margin, thickness), CornerRadius(4.dp.toPx()))
        }
    }
}

@Composable
private fun Grafico(datos: List<LecturaGuardada>) {
    val max = datos.maxOf { it.adc }.coerceAtLeast(1)
    val colores = MaterialTheme.colorScheme
    val muestras = datos.asReversed()
    Text("Escala: 0–$max ADC · ${muestras.size} muestras", style = MaterialTheme.typography.labelMedium)
    Canvas(Modifier.fillMaxWidth().height(96.dp)) {
        fun y(adc: Int) = size.height - size.height * adc / max.toFloat()
        drawLine(colores.outlineVariant, Offset(0f, size.height - 1), Offset(size.width, size.height - 1), 2f)
        val paso = size.width / (muestras.size - 1).coerceAtLeast(1)
        val path = Path().apply {
            moveTo(0f, y(muestras.first().adc))
            muestras.drop(1).forEachIndexed { index, lectura -> lineTo((index + 1) * paso, y(lectura.adc)) }
        }
        drawPath(path, colores.primary, style = Stroke(2.dp.toPx()))
        drawCircle(colores.primary, radius = 3.dp.toPx(), center = Offset((muestras.size - 1) * paso, y(muestras.last().adc)))
    }
    Text("${hora(muestras.first().timestamp)} – ${hora(muestras.last().timestamp)}", style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun Calibracion(modifier: Modifier, ui: LuminaUi, guardar: (Int, Int) -> Unit) {
    var alto by rememberSaveable(ui.url) { mutableStateOf<String?>(null) }
    var bajo by rememberSaveable(ui.url) { mutableStateOf<String?>(null) }
    val h = (alto ?: ui.lectura?.alto?.toString()).orEmpty()
    val l = (bajo ?: ui.lectura?.bajo?.toString()).orEmpty()
    Column(modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Calibración del Nodo A", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Tarjeta(tono = true) {
            Text("Automatización LDR", style = MaterialTheme.typography.titleLarge)
            Text("Entrada analógica · GPIO 34")
            Text(ui.lectura?.let { "${it.adc} ADC${if (it.simulada) " · Simulado" else ""}" } ?: "Sin lectura disponible", color = MaterialTheme.colorScheme.primary)
        }
        Tarjeta {
            Text("Umbrales de histéresis", style = MaterialTheme.typography.titleMedium)
            Text("A abre al alcanzar el umbral alto y cierra al llegar al bajo. Entre ambos conserva la última posición.")
            OutlinedTextField(h, { alto = it }, label = { Text("Apertura · ADC") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(l, { bajo = it }, label = { Text("Cierre · ADC") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            val hv = h.toIntOrNull()
            val lv = l.toIntOrNull()
            Button(onClick = { if (hv != null && lv != null) guardar(hv, lv) },
                enabled = ui.lectura != null && ui.claveLista && !ui.ocupado && hv != null && lv != null,
                modifier = Modifier.fillMaxWidth()) { Text("Guardar umbrales") }
            if (ui.pendiente) Text("Hay un ajuste pendiente de sincronizar")
            ui.mensaje?.let { Text(it) }
        }
        Tarjeta {
            Text("Servomotor PWM", style = MaterialTheme.typography.titleMedium)
            Text("GPIO 25 · 0° cerrada / 90° abierta")
        }
    }
}

@Composable
private fun Alertas(modifier: Modifier, ui: LuminaUi, alertas: List<Alerta>, limpiar: () -> Unit) {
    var filtro by rememberSaveable { mutableStateOf("Todas") }
    var confirmar by rememberSaveable { mutableStateOf(false) }
    val categorias = listOf("Todas", "Automatización", "Conexión", "Calibración", "Seguridad")
    val visibles = if (filtro == "Todas") alertas else alertas.filter { it.tipo == filtro }
    LazyColumn(modifier, contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Tarjeta(tono = true) {
                Text("Centro de alertas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Estado(ui.conexion)
                Text("${alertas.size} registros recientes")
            }
        }
        item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categorias) { categoria ->
                    FilterChip(selected = filtro == categoria, onClick = { filtro = categoria }, label = { Text(categoria) })
                }
            }
        }
        if (visibles.isEmpty()) item { Tarjeta { Text("Todavía no hay alertas en esta categoría.") } }
        items(visibles, key = { it.id }) { alerta ->
            Tarjeta {
                Text(alerta.tipo, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                Text(alerta.texto, style = MaterialTheme.typography.titleMedium)
                Text(fecha(alerta.timestamp), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (alertas.isNotEmpty()) item { TextButton(onClick = { confirmar = true }) { Text("Limpiar historial visual") } }
    }
    if (confirmar) AlertDialog(onDismissRequest = { confirmar = false }, title = { Text("Limpiar alertas") },
        text = { Text("Esto borra solo las alertas guardadas en Lumina.") },
        confirmButton = { TextButton(onClick = { confirmar = false; limpiar() }) { Text("Limpiar") } },
        dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } })
}

@Composable
private fun Configurar(ui: LuminaUi, cerrar: () -> Unit, guardar: (String, String) -> Unit) {
    var url by remember { mutableStateOf(ui.url) }
    var clave by remember { mutableStateOf("") }
    val valida = clave.isEmpty() || clave.trim().matches(Regex("[0-9a-fA-F]{64}"))
    AlertDialog(onDismissRequest = cerrar, title = { Text("Conexión del Nodo A") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Ingresa la URL HTTP local del ESP32 y la misma clave que configuraste en el firmware.")
            OutlinedTextField(url, { url = it }, label = { Text("URL local") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            OutlinedTextField(clave, { clave = it }, singleLine = true, label = { Text("Clave hexadecimal") },
                visualTransformation = PasswordVisualTransformation(), isError = !valida,
                supportingText = { Text(if (ui.claveLista) "Vacío: conservar si la URL no cambia" else "64 caracteres para habilitar el control") })
        }
    }, confirmButton = { TextButton(onClick = { guardar(url, clave) }, enabled = url.isNotBlank() && valida && !ui.ocupado) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } })
}

private fun hora(timestamp: Long) = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(timestamp))
private fun fecha(timestamp: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))
