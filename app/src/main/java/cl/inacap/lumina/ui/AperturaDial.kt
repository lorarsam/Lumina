package cl.inacap.lumina.ui

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.R
import cl.inacap.lumina.ui.theme.naranjaLumina
import kotlin.math.*

@Composable
internal fun VentanaLumina(apertura: Float, modifier: Modifier, portada: Boolean = false) {
    val colores = MaterialTheme.colorScheme
    Box(modifier) {
        Image(painterResource(R.drawable.lumina_atardecer), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Canvas(Modifier.matchParentSize()) {
            val alto = size.height
            val ancho = size.width
            val cubierto = alto * (1f - apertura.coerceIn(0f, 100f) / 100f)
            val paso = alto / (if (portada) 15 else 11)
            val base = colores.primaryContainer
            val filo = colores.tertiary
            val espesor = paso * if (portada) .46f else .88f
            var y = 0f
            while (y < cubierto) {
                val esp = min(espesor, cubierto - y)
                drawRect(Brush.verticalGradient(listOf(filo.copy(alpha = .85f), base, colores.background), y, y + esp),
                    Offset(0f, y), Size(ancho, esp))
                y += paso
            }
            val borde = 3.dp.toPx()
            listOf(.18f, .82f).forEach { x ->
                drawLine(base, Offset(ancho * x, 0f), Offset(ancho * x, cubierto), borde / 2)
            }
            drawRect(base, Offset(0f, 0f), Size(ancho, borde * 2))
            if (cubierto > borde && !portada) drawRect(filo, Offset(0f, cubierto - borde), Size(ancho, borde))
        }
    }
}

internal val DialTransicion = tween<Float>(220)

@Composable
internal fun EscenaPersiana(apertura: Float?, modifier: Modifier) {
    val naranja = naranjaLumina
    val tonosLama = remember(naranja) { listOf(lerp(naranja, Color.White, .43f), naranja, lerp(naranja, Color.Black, .35f)) }
    Box(modifier) {
        Image(painterResource(R.drawable.lumina_ventana_panel), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Canvas(Modifier.matchParentSize()) {
            val valor = apertura ?: return@Canvas
            // Misma transformación de recorte que la ilustración de 800 × 560.
            val escala = max(size.width / 800f, size.height / 560f)
            val origen = Offset((size.width - 800 * escala) / 2, (size.height - 560 * escala) / 2)
            val marco = origen + Offset(192f, 79f) * escala
            val ancho = 454 * escala
            val alto = 330 * escala
            val cantidadLamas = 15
            val pasoExtendido = alto / cantidadLamas
            val alturaRecogida = pasoExtendido
            val fraccionCerrada = 1f - valor.coerceIn(0f, 100f) / 100f
            val alturaPersiana = alturaRecogida + (alto - alturaRecogida) * fraccionCerrada
            val paso = alturaPersiana / cantidadLamas
            val espesor = pasoExtendido * .94f

            clipRect(marco.x, marco.y, marco.x + ancho, marco.y + alturaPersiana) {
                repeat(cantidadLamas) { i ->
                    val top = marco.y + i * paso
                    drawRect(Brush.verticalGradient(tonosLama, top, top + espesor),
                        Offset(marco.x, top), Size(ancho, espesor))
                }
                listOf(.12f, .88f).forEach { x ->
                    val inicio = marco + Offset(ancho * x, 0f)
                    drawLine(tonosLama.last(), inicio, inicio + Offset(0f, alturaPersiana), 1.5f * escala)
                }
                val altoRiel = 4f * escala
                val riel = marco.y + alturaPersiana - altoRiel
                drawRect(Brush.verticalGradient(tonosLama, riel, riel + altoRiel),
                    Offset(marco.x, riel), Size(ancho, altoRiel))
            }
        }
    }
}

internal class GeometriaDial(ancho: Float, alto: Float, margen: Float) {
    val radio = max(ancho * .63f, alto * 1.23f).coerceAtLeast(1f)
    val centro = Offset(ancho / 2, radio)
    private val margenSeguro = margen.coerceAtMost(radio * .2f)
    val pista = radio - margenSeguro
    private val lateral = asin(((ancho / 2 - margenSeguro / 2) / pista).coerceIn(0f, 1f))
    private val inferior = acos(((radio - alto + margenSeguro / 2) / pista).coerceIn(0f, 1f))
    private val amplitud = min(lateral, inferior).coerceAtLeast(.01f)

    fun punto(porcentaje: Float, radioMarca: Float = pista): Offset {
        val rad = (porcentaje / 50f - 1f) * amplitud
        return centro + Offset(sin(rad) * radioMarca, -cos(rad) * radioMarca)
    }

    fun porcentaje(punto: Offset): Float {
        val delta = punto - centro
        return ((atan2(delta.x, -delta.y) / amplitud + 1f) * 50f).coerceIn(0f, 100f)
    }
}

@Composable
internal fun DialApertura(valor: Float?, habilitado: Boolean, modo: String?, indicacion: String?, modifier: Modifier,
                          editar: (Float?) -> Unit, aplicar: (Int) -> Unit) {
    val colores = MaterialTheme.colorScheme
    val titulo = stringResource(R.string.panel_manual_opening)
    val etiqueta = valor?.let { stringResource(R.string.panel_percent, it.roundToInt()) }
        ?: stringResource(R.string.panel_unknown)
    val cambiar by rememberUpdatedState(editar)
    val confirmar by rememberUpdatedState(aplicar)
    fun ajustar(valorNuevo: Float): Boolean {
        if (!habilitado) return false
        confirmar(valorNuevo.coerceIn(0f, 100f).roundToInt())
        return true
    }
    BoxWithConstraints(modifier.clipToBounds()
        .semantics {
            contentDescription = titulo
            stateDescription = etiqueta
            if (valor != null) progressBarRangeInfo = ProgressBarRangeInfo(valor, 0f..100f)
            if (habilitado) setProgress { ajustar(it) } else disabled()
        }
        .onKeyEvent { key ->
            if (key.type != KeyEventType.KeyDown) false else when (key.key) {
                Key.DirectionLeft, Key.DirectionDown -> ajustar((valor ?: 0f) - 1f)
                Key.DirectionRight, Key.DirectionUp -> ajustar((valor ?: 0f) + 1f)
                else -> false
            }
        }
        .focusable(habilitado)
        .pointerInput(habilitado) {
            if (!habilitado) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                val geometria = GeometriaDial(size.width.toFloat(), size.height.toFloat(), 14.dp.toPx())
                val distancia = (down.position - geometria.centro).getDistance()
                if (abs(distancia - geometria.pista) > 26.dp.toPx()) return@awaitEachGesture
                down.consume()
                var elegido = geometria.porcentaje(down.position)
                cambiar(elegido)
                try {
                    while (true) {
                        val cambio = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (cambio.isConsumed) break
                        if (!cambio.pressed) {
                            cambio.consume()
                            confirmar(elegido.roundToInt())
                            break
                        }
                        if (cambio.position != cambio.previousPosition) {
                            elegido = geometria.porcentaje(cambio.position)
                            cambiar(elegido)
                            cambio.consume()
                        }
                    }
                } finally { cambiar(null) }
            }
        }) {
        val bloqueadoPorAuto = modo == "AUTO"
        val fondoDial = if (bloqueadoPorAuto) lerp(colores.surfaceContainer, Color.Black, .10f) else colores.surfaceContainer
        val marcasPrincipales = if (bloqueadoPorAuto) lerp(colores.outline, fondoDial, .24f) else colores.outline
        val marcasSecundarias = if (bloqueadoPorAuto) lerp(colores.onSurfaceVariant, fondoDial, .24f) else colores.onSurfaceVariant
        val tintaPuntero = if (modo == "MANUAL") naranjaLumina else colores.outline
        Canvas(Modifier.matchParentSize()) {
            val g = GeometriaDial(size.width, size.height, 14.dp.toPx())
            drawCircle(fondoDial, g.radio, g.centro)
            for (tick in 0..20) {
                val p = tick * 5f
                val principal = tick % 5 == 0
                val punto = g.punto(p)
                if (principal) drawLine(marcasPrincipales, punto, g.punto(p, g.pista - 12.dp.toPx()),
                    2.dp.toPx(), StrokeCap.Round)
                else drawCircle(marcasSecundarias, 1.dp.toPx(), punto)
            }
            if (valor != null) {
                val centroPuntero = g.punto(valor)
                drawCircle(fondoDial, 8.dp.toPx(), centroPuntero)
                drawCircle(tintaPuntero, 6.dp.toPx(), centroPuntero)
            }
        }
        val alturaDial = maxHeight
        val compacto = alturaDial < 116.dp
        Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 340.dp).fillMaxWidth(.68f)
            .padding(bottom = if (compacto) 5.dp else alturaDial * .15f),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (indicacion != null) Text(indicacion, color = colores.onSurfaceVariant, maxLines = 2,
                overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.labelSmall)
            Text(etiqueta, color = colores.primary, fontWeight = FontWeight.SemiBold, maxLines = 1,
                style = if (compacto) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall)
        }
    }
}
