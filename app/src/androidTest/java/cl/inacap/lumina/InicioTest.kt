package cl.inacap.lumina

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.data.Lectura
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
        compose.onNodeWithText("Vincular persiana").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, configurar) }
    }

    @Test fun conectadaConservaLasOrdenesYLaAperturaDelNodo() {
        val ordenes = mutableListOf<String>()
        mostrar(estado(Conexion.EN_LINEA), ordenar = { ordenes.add(it) })
        compose.onNodeWithText("Apertura ordenada").assertIsDisplayed()
        compose.onNodeWithText("Conectada").assertIsDisplayed()
        compose.onNodeWithText("Abrir").assertIsEnabled().performClick()
        compose.onNodeWithText("Mitad").assertIsEnabled().performClick()
        compose.onNodeWithText("Cerrar").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("ACT:ON", "POS:50", "ACT:OFF"), ordenes) }
    }

    @Test fun reconectandoMuestraUltimoDatoBloqueaOrdenesYAbreAlertas() {
        var alertas = 0
        mostrar(estado(Conexion.RECONECTANDO), verAlertas = { alertas++ })
        compose.onNodeWithText("Sin comunicación con el Nodo A").assertIsDisplayed()
        compose.onNodeWithText("Última lectura:", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Última apertura ordenada").assertIsDisplayed()
        compose.onNodeWithText("Abrir").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Apertura manual").assertIsNotEnabled()
        compose.onNodeWithText("Ver detalles").performClick()
        compose.runOnIdle { assertEquals(1, alertas) }
    }

    @Test fun enLineaSinClaveNoEludeLaGuardaDeControl() {
        mostrar(estado(Conexion.EN_LINEA).copy(claveLista = false))
        compose.onNodeWithText("Conectada").assertIsDisplayed()
        compose.onNode(hasText("Configurar conexión") and hasClickAction()).assertIsEnabled()
        compose.onNodeWithText("Abrir").assertIsNotEnabled()
    }

    private fun estado(conexion: Conexion) = LuminaUi(iniciando = false, conexion = conexion, claveLista = true,
        recibida = 1_765_100_000_000L, lectura = Lectura(adc = 25, alto = 40, bajo = 10, modo = "MANUAL",
            porcentaje = 50, angulo = 45, edadMs = 0, siguiente = 1, simulada = true))

    private fun mostrar(ui: LuminaUi, ordenar: (String) -> Unit = {}, configurar: () -> Unit = {}, verAlertas: () -> Unit = {}) {
        compose.setContent {
            LuminaPanelTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Inicio(Modifier.fillMaxSize().padding(horizontal = 20.dp), ui, emptyList(), ordenar, configurar, {}, verAlertas)
                }
            }
        }
    }
}
