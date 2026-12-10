package cl.inacap.lumina

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.data.Lectura
import cl.inacap.lumina.ui.GeometriaDial
import cl.inacap.lumina.ui.Inicio
import cl.inacap.lumina.ui.theme.LuminaPanelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class InicioTest {
    @get:Rule val compose = createComposeRule()

    @Test fun sinConfigurarOfreceConexionSinInventarApertura() {
        var configurar = 0
        mostrar(LuminaUi(iniciando = false), configurar = { configurar++ })
        compose.onNodeWithText("Sin dispositivos vinculados").assertIsDisplayed()
        compose.onNodeWithText("Apertura ordenada").assertDoesNotExist()
        compose.onNodeWithText("50 %").assertDoesNotExist()
        compose.onNodeWithText("Vincular persiana").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, configurar) }
    }

    @Test fun conectadaConservaLasOrdenesYLaAperturaDelNodo() {
        val ordenes = mutableListOf<String>()
        mostrar(estado(Conexion.EN_LINEA), ordenar = { ordenes.add(it) })
        compose.onNodeWithText("Apertura parcial").assertIsDisplayed()
        compose.onAllNodesWithText("50 %").assertCountEquals(1)
        compose.onNodeWithText("Abierta").assertIsEnabled().performClick()
        compose.onNodeWithText("Mitad").assertIsEnabled().performClick()
        compose.onNodeWithText("Cerrada").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("ACT:ON", "POS:50", "ACT:OFF"), ordenes) }
    }

    @Test fun reconectandoMuestraUltimoDatoBloqueaOrdenesYAbreAlertas() {
        var alertas = 0
        mostrar(estado(Conexion.RECONECTANDO), verAlertas = { alertas++ })
        compose.onNodeWithText("Desconectada").assertIsDisplayed()
        compose.onNodeWithText("50 %").assertIsDisplayed()
        compose.onNodeWithText("Abierta").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Apertura manual").assertIsNotEnabled()
        compose.onNodeWithText("Desconectada").performClick()
        compose.onNodeWithText("Muestra guardada:", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Ver detalles").performClick()
        compose.runOnIdle { assertEquals(1, alertas) }
    }

    @Test fun enLineaSinClaveNoEludeLaGuardaDeControl() {
        mostrar(estado(Conexion.EN_LINEA).copy(claveLista = false))
        compose.onNodeWithText("Solo lectura").assertIsDisplayed()
        compose.onNodeWithText("Abierta").assertIsNotEnabled()
        compose.onNodeWithText("Apertura parcial").performClick()
        compose.onNode(hasText("Configurar conexión") and hasClickAction()).assertIsEnabled()
    }

    @Test fun automaticoNoAceptaGestosManualesPeroPermiteCambiarElModo() {
        val ordenes = mutableListOf<String>()
        val modos = mutableListOf<Boolean>()
        val estado = estado(Conexion.EN_LINEA)
        mostrar(estado.copy(lectura = estado.lectura!!.copy(modo = "AUTO")), ordenar = { ordenes.add(it) },
            cambiarModo = { modos.add(it) })
        compose.onNodeWithText("Abierta").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Apertura manual").assertIsNotEnabled().performTouchInput { click(topCenter) }
        compose.runOnIdle { assertEquals(emptyList<String>(), ordenes) }
        compose.onNodeWithContentDescription("Modo automático").assertIsOn().performClick()
        compose.runOnIdle {
            assertEquals(listOf(false), modos)
            assertEquals(emptyList<String>(), ordenes)
        }
    }

    @Test fun cambioDeModoSeMuestraAntesDeConfirmarYRevierteAnteRechazo() {
        val inicial = estado(Conexion.EN_LINEA).let { it.copy(lectura = it.lectura!!.copy(modo = "AUTO")) }
        val ui = mutableStateOf(inicial)
        compose.setContent {
            LuminaPanelTheme {
                Surface {
                    Inicio(Modifier.fillMaxSize(), ui.value, emptyList(), ordenar = { orden ->
                        val porcentaje = if (orden == "ACT:ON") 100 else 0
                        ui.value = ui.value.copy(aperturaEnEspera = porcentaje)
                    }, configurar = {}, pedirRed = {}, verAlertas = {}, cambiarModo = { automatico ->
                        ui.value = ui.value.copy(automaticoSolicitado = automatico, ocupado = true)
                    })
                }
            }
        }
        val interruptor = compose.onNodeWithContentDescription("Modo automático")
        val dial = compose.onNodeWithContentDescription("Apertura manual")
        interruptor.assertIsOn().performClick()
        interruptor.assertIsOff().assertIsNotEnabled()
        dial.assertIsEnabled()
        compose.onNodeWithText("Confirmando cambio de modo…").assertExists()
        compose.onNodeWithText("Abierta").performClick()
        compose.onNodeWithText("100 %").assertExists()
        compose.runOnIdle {
            assertEquals("AUTO", ui.value.lectura?.modo)
            ui.value = inicial.copy(mensaje = "No se pudo confirmar el cambio de modo.")
        }
        interruptor.assertIsOn()
        dial.assertIsNotEnabled()
        compose.onNodeWithText("50 %").assertExists()
        compose.onNodeWithText("No se pudo confirmar el cambio de modo.").assertExists()

        compose.runOnIdle { ui.value = estado(Conexion.EN_LINEA) }
        interruptor.assertIsOff().performClick()
        interruptor.assertIsOn()
        dial.assertIsNotEnabled()
        compose.onNodeWithText("Confirmando cambio de modo…").assertExists()
    }

    @Test fun elDialPrevisualizaDuranteElGestoYConservaLaOrdenPendiente() {
        val ui = mutableStateOf(estado(Conexion.EN_LINEA))
        val ordenes = mutableListOf<String>()
        compose.setContent {
            LuminaPanelTheme {
                Surface {
                    Inicio(Modifier.fillMaxSize().padding(horizontal = 20.dp), ui.value, emptyList(), { orden ->
                        ordenes.add(orden)
                        ui.value = ui.value.copy(ocupado = true, aperturaSolicitada = orden.substringAfter(':').toInt())
                    }, {}, {}, {})
                }
            }
        }
        val dial = compose.onNodeWithContentDescription("Apertura manual").assertIsDisplayed()
        val margen = with(compose.density) { 14.dp.toPx() }
        dial.performTouchInput {
            val g = GeometriaDial(width.toFloat(), height.toFloat(), margen)
            down(g.punto(50f))
            up()
        }
        compose.runOnIdle { assertEquals(emptyList<String>(), ordenes) }
        dial.performTouchInput {
            val g = GeometriaDial(width.toFloat(), height.toFloat(), margen)
            down(g.punto(50f))
            moveTo(g.punto(74f))
        }
        compose.onNodeWithText("Vista previa").assertExists()
        compose.runOnIdle { assertEquals(emptyList<String>(), ordenes) }
        dial.performTouchInput { up() }
        compose.onNodeWithText("Esperando confirmación").assertExists()
        val solicitado = compose.runOnIdle {
            assertEquals(listOf("POS:74"), ordenes)
            ui.value.aperturaSolicitada!!
        }
        dial.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$solicitado %"))
        compose.runOnIdle { ui.value = ui.value.copy(aperturaAceptada = true, ocupado = false) }
        compose.onNodeWithText("Orden aceptada · Actualizando").assertExists()
        dial.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$solicitado %"))
        compose.runOnIdle { ui.value = ui.value.copy(aperturaSolicitada = null, aperturaAceptada = false, conexion = Conexion.RECONECTANDO) }
        dial.assertIsNotEnabled().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "50 %"))
    }

    @Test fun losControlesCabenSinScrollYSeMantienenEnOrden() {
        mostrar(estado(Conexion.EN_LINEA))
        val boton = compose.onNodeWithText("Mitad").assertIsDisplayed()
        val modo = compose.onNodeWithContentDescription("Modo automático").assertIsDisplayed()
        val dial = compose.onNodeWithContentDescription("Apertura manual").assertIsDisplayed()
        boton.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.ScrollBy))
        val b = boton.fetchSemanticsNode().boundsInRoot
        val m = modo.fetchSemanticsNode().boundsInRoot
        val d = dial.fetchSemanticsNode().boundsInRoot
        check(b.bottom <= m.top && m.bottom < d.top) { "Los controles se superponen" }
    }

    private fun estado(conexion: Conexion) = LuminaUi(iniciando = false, conexion = conexion, claveLista = true,
        recibida = 1_765_100_000_000L, lectura = Lectura(adc = 25, alto = 40, bajo = 10, modo = "MANUAL",
            porcentaje = 50, angulo = 45, edadMs = 0, siguiente = 1, simulada = true))

    private fun mostrar(ui: LuminaUi, ordenar: (String) -> Unit = {}, configurar: () -> Unit = {},
                        verAlertas: () -> Unit = {}, cambiarModo: (Boolean) -> Unit = {}) {
        compose.setContent {
            LuminaPanelTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Inicio(Modifier.fillMaxSize().padding(horizontal = 20.dp), ui, emptyList(), ordenar, configurar, {}, verAlertas, cambiarModo)
                }
            }
        }
    }
}
