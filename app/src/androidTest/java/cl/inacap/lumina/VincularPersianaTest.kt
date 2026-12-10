package cl.inacap.lumina

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cl.inacap.lumina.data.Lectura
import cl.inacap.lumina.data.Protocolo
import cl.inacap.lumina.ui.LuminaContenido
import cl.inacap.lumina.ui.theme.LuminaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.security.SecureRandom
import java.util.Locale

class VincularPersianaTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun elAsistenteEsperaUnaLecturaAntesDeFinalizar() {
        val ui = mutableStateOf(LuminaUi(iniciando = false, usuario = "prueba", bienvenidaPendiente = true))
        val nombres = mutableListOf<Pair<String, String>>()
        val url = "http://192.168.4.11/"
        compose.setContent {
            LuminaTheme {
                LuminaContenido(ui.value, emptyList(), emptyList(), acceder = { _, _, _ -> }, salir = {},
                    configurarNodo = { address, _ ->
                        assertEquals(url, address)
                        ui.value = ui.value.copy(url = address, conexion = Conexion.CONECTANDO, revisionConexion = 1)
                    }, ordenar = {}, pedirRed = {}, limpiarAlertas = {}, calibrar = { _, _ -> },
                    completarBienvenida = { ui.value = ui.value.copy(bienvenidaPendiente = false) },
                    personalizar = { nombre, lugar ->
                        nombres.add(nombre to lugar)
                        ui.value = ui.value.copy(nombrePersiana = nombre, ubicacionPersiana = lugar)
                    })
            }
        }
        compose.onNodeWithText("Comenzar").performScrollTo().performClick()
        compose.onNodeWithText("Paso 1 de 3").assertExists()
        campo("URL local").performScrollTo().performTextInput(url)
        compose.onNodeWithText("Conectar").performScrollTo().performClick()
        compose.onNodeWithText("Paso 2 de 3").assertExists()
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        compose.onNodeWithText("Probar movimiento").assertIsNotEnabled()
        compose.runOnIdle {
            ui.value = ui.value.copy(conexion = Conexion.EN_LINEA, lectura = Lectura(75, 40, 10, "AUTO", 73, 66, 0, 1, false))
        }
        compose.onNodeWithText("75 ADC").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Continuar").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("Paso 3 de 3").assertExists()
        campo("Nombre de la persiana").performScrollTo().performTextInput("Ventanal")
        campo("Ubicación (opcional)").performScrollTo().performTextInput("Estudio")
        compose.onNodeWithText("Finalizar configuración").performScrollTo().performClick()
        compose.onNodeWithText("Apertura parcial").assertIsDisplayed()
        compose.onAllNodesWithText("73 %").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Apertura parcial").performClick()
        compose.onNodeWithText("Ventanal").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("Ventanal" to "Estudio"), nombres) }
    }

    @Test fun cancelarElFormularioNoCambiaLaConexionExistente() {
        var llamadas = 0
        val ui = LuminaUi(iniciando = false, usuario = "prueba", url = "http://192.168.4.11/", conexion = Conexion.CONECTANDO)
        compose.setContent {
            LuminaTheme {
                LuminaContenido(ui, emptyList(), emptyList(), acceder = { _, _, _ -> }, salir = {},
                    configurarNodo = { _, _ -> llamadas++ }, ordenar = {}, pedirRed = {}, limpiarAlertas = {}, calibrar = { _, _ -> })
            }
        }
        compose.onNodeWithContentDescription("Añadir persiana").performClick()
        compose.onNodeWithText("Vincular dispositivo").assertIsDisplayed()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Vincular dispositivo").assertDoesNotExist()
        compose.onNodeWithContentDescription("Inicio").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, llamadas) }
    }

    @Test fun cambiarDeNodoConfirmaYEnviaSoloLaNuevaConfiguracion() {
        val configuraciones = mutableListOf<Pair<String, String>>()
        val inicial = LuminaUi(iniciando = false, usuario = "prueba", url = "http://192.168.4.11/",
            conexion = Conexion.CONECTANDO, claveLista = true)
        val nuevaUrl = "http://192.168.4.12:8080/"
        val nuevaClave = ByteArray(Protocolo.LONGITUD_CLAVE_HEX / 2).also { SecureRandom().nextBytes(it) }
            .joinToString("") { String.format(Locale.ROOT, "%02x", it) }
        compose.setContent {
            LuminaTheme {
                LuminaContenido(inicial, emptyList(), emptyList(), acceder = { _, _, _ -> }, salir = {},
                    configurarNodo = { url, clave -> configuraciones.add(url to clave) },
                    ordenar = {}, pedirRed = {}, limpiarAlertas = {}, calibrar = { _, _ -> })
            }
        }
        compose.onNodeWithContentDescription("Añadir persiana").performClick()
        compose.onNodeWithText(inicial.url).assertDoesNotExist()
        campo("URL local").performScrollTo().performTextInput(nuevaUrl)
        campo("Clave hexadecimal").performScrollTo().performTextInput(nuevaClave)
        compose.onNodeWithText("Conectar").performScrollTo().performClick()
        compose.onNodeWithText("Cancelar").performClick()
        compose.runOnIdle { assertEquals(emptyList<Pair<String, String>>(), configuraciones) }
        compose.onNodeWithText("Reemplazar conexión").assertDoesNotExist()
        compose.onNodeWithText("Conectar").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Reemplazar conexión").performClick()
        compose.runOnIdle {
            assertEquals(nuevaUrl, configuraciones.single().first)
            check(configuraciones.single().second == nuevaClave) { "No se entregó la clave del nuevo nodo" }
        }
    }

    private fun campo(etiqueta: String) = compose.onNode(hasText(etiqueta) and hasSetTextAction())
}
