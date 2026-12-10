package cl.inacap.lumina

import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cl.inacap.lumina.ui.LuminaContenido
import cl.inacap.lumina.ui.FormularioAcceso
import cl.inacap.lumina.ui.theme.LuminaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RegistroVistaTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalTestApi::class)
    @Test fun accesoConservaMayusculasAlEscribirYMostrarLaClave() {
        val ingresos = mutableListOf<Pair<String, String>>()
        compose.setContent {
            LuminaTheme {
                FormularioAcceso(LuminaUi(iniciando = false, nuevaCuenta = false), registro = false,
                    volver = {}, alternar = {}, recuperar = {},
                    enviar = { usuario, clave, _ -> ingresos.add(usuario to clave) })
            }
        }
        campo("Correo electrónico o usuario").performScrollTo().performTextInput("UsUaRio@example.com")
        val clave = campo("Contraseña").performScrollTo().performClick()
        clave.performKeyInput {
            pressKey(Key.A)
            keyDown(Key.ShiftLeft)
            pressKey(Key.B)
            keyUp(Key.ShiftLeft)
            pressKey(Key.C)
        }
        compose.onNodeWithContentDescription("Mostrar contraseña").performClick()
        clave.performTextInput("DeFg123")
        compose.onNodeWithText("Ingresar").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("UsUaRio@example.com" to "aBcDeFg123"), ingresos) }
    }

    @Test fun solicitaConfirmacionValidaAntesDeCrearLaCuenta() {
        val cuentas = mutableListOf<Pair<String, String?>>()
        compose.setContent {
            LuminaTheme {
                LuminaContenido(LuminaUi(iniciando = false, nuevaCuenta = true), emptyList(), emptyList(),
                    acceder = { usuario, _, nombre -> cuentas.add(usuario to nombre) }, salir = {},
                    configurarNodo = { _, _ -> }, ordenar = {}, pedirRed = {}, limpiarAlertas = {}, calibrar = { _, _ -> })
            }
        }
        compose.onNodeWithText("Crear cuenta").performScrollTo().performClick()
        campo("Nombre").performScrollTo().performTextInput("Cuenta de prueba")
        campo("Correo electrónico").performScrollTo().performTextInput("registro@example.com")
        campo("Contraseña").performScrollTo().performTextInput("validacion-local")
        campo("Confirmar contraseña").performScrollTo().performTextInput("no-coincide")
        val crear = compose.onNode(hasText("Crear cuenta") and hasClickAction())
        crear.performScrollTo().performClick()
        compose.onNodeWithText("Las contraseñas no coinciden.").assertExists()
        compose.runOnIdle { assertEquals(emptyList<Pair<String, String?>>(), cuentas) }
        campo("Confirmar contraseña").performScrollTo().performTextReplacement("validacion-local")
        crear.performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("registro@example.com" to "Cuenta de prueba"), cuentas) }
    }

    private fun campo(etiqueta: String) = compose.onNode(hasText(etiqueta) and hasSetTextAction())
}
