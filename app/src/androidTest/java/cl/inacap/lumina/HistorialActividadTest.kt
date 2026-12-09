package cl.inacap.lumina

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cl.inacap.lumina.data.Alerta
import cl.inacap.lumina.data.TipoEvento
import cl.inacap.lumina.ui.LuminaContenido
import cl.inacap.lumina.ui.theme.LuminaTheme
import org.junit.Rule
import org.junit.Test

class HistorialActividadTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun filtraEventosYAbreElDetalleConLaAperturaGuardada() {
        val ui = LuminaUi(iniciando = false, usuario = "prueba", nombrePersiana = "Ventanal", url = "http://192.168.4.11/")
        val eventos = listOf(
            Alerta(2, 1_765_100_100_000L, TipoEvento.CONEXION, "Sin respuesta", ui.url),
            Alerta(1, 1_765_100_000_000L, TipoEvento.MANUAL, "Apertura de prueba", ui.url, 18, 73),
        )
        compose.setContent {
            LuminaTheme {
                LuminaContenido(ui, emptyList(), eventos, acceder = { _, _, _, _ -> }, salir = {},
                    configurarNodo = { _, _ -> }, ordenar = {}, pedirRed = {}, limpiarAlertas = {}, calibrar = { _, _ -> })
            }
        }
        compose.onNodeWithContentDescription("Historial").performClick()
        compose.onNodeWithText("Actividad").performClick()
        compose.onNodeWithText("Sin respuesta").assertDoesNotExist()
        compose.onNodeWithText("Apertura de prueba").performClick()
        compose.onNodeWithText("Detalle de actividad").assertIsDisplayed()
        compose.onNodeWithText("Ventanal").assertIsDisplayed()
        compose.onNodeWithText("18 %").assertExists()
        compose.onNodeWithText("73 %").assertExists()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Actividad").assertIsSelected()
        compose.onNodeWithText("Sin respuesta").assertDoesNotExist()
    }
}
