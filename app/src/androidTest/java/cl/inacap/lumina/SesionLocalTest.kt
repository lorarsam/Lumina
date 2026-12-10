package cl.inacap.lumina

import android.content.Context
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cl.inacap.lumina.data.ConfigLocal
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey

@RunWith(AndroidJUnit4::class)
class SesionLocalTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val nombre = "sesion-prueba-${UUID.randomUUID()}"
    private val prefs = context.getSharedPreferences(nombre, Context.MODE_PRIVATE)
    private val usuario = "cuenta-prueba@example.com"

    @After fun limpiar() { context.deleteSharedPreferences(nombre) }

    @Test fun sesionPersisteYSalirConservaElVinculo() {
        val url = "http://nodo.invalid/"
        val hex = "19".repeat(32)
        val config = ConfigLocal(prefs)
        config.guardar(url, hex)
        assertFalse(config.restaurarSesion(usuario))
        assertTrue(config.guardarSesion(usuario))

        val reabierta = ConfigLocal(prefs)
        assertTrue(reabierta.restaurarSesion(usuario))
        assertFalse(reabierta.restaurarSesion("otra@example.com"))
        assertTrue(reabierta.cerrarSesion())
        assertFalse(ConfigLocal(prefs).restaurarSesion(usuario))
        assertEquals(url, reabierta.url)
        assertArrayEquals(ByteArray(32) { 0x19 }, reabierta.clave())
    }

    @Test fun migraSoloUnaSesionAnteriorVigente() {
        val config = ConfigLocal(prefs)
        // Crea la llave si aún no existe sin tocar las preferencias de la instalación de uso.
        config.guardar("http://nodo.invalid/", "19".repeat(32))
        val ahora = System.currentTimeMillis()
        val vencida = sesionAnterior(ahora - 60_000)
        assertTrue(prefs.edit().putString("sesion", vencida).commit())
        assertFalse(config.restaurarSesion(usuario))

        val vigente = sesionAnterior(ahora + 60_000)
        assertTrue(prefs.edit().putString("sesion", vigente).commit())
        assertTrue(config.restaurarSesion(usuario))
        assertNotEquals(vigente, prefs.getString("sesion", null))
        assertTrue(ConfigLocal(prefs).restaurarSesion(usuario))
        assertFalse(ConfigLocal(prefs).restaurarSesion("otra@example.com"))
    }

    private fun sesionAnterior(vencimiento: Long): String {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, store.getKey("lumina.config", null) as SecretKey)
        return Base64.encodeToString(cipher.iv + cipher.doFinal(vencimiento.toString().encodeToByteArray()), Base64.NO_WRAP)
    }
}
