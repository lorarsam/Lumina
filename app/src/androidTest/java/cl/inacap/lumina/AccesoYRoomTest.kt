package cl.inacap.lumina

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cl.inacap.lumina.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AccesoYRoomTest {
    @Test fun accesoYDatosPersistenAlReabrirSinRed() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "prueba-${UUID.randomUUID()}.db"
        val usuario = UUID.randomUUID().toString()
        val password = UUID.randomUUID().toString()
        try {
            val primera = Room.databaseBuilder(ctx, LuminaDb::class.java, name).build()
            try {
                assertEquals(usuario, AccesoLocal(primera.dao()).iniciar(usuario, password, crear = true))
                primera.dao().guardar(LecturaGuardada(nodo = "nodo-prueba", timestamp = 123, adc = 25, alto = 40, bajo = 10,
                    modo = "AUTO", porcentaje = 50, angulo = 45, simulada = true))
                primera.dao().guardar(Alerta(timestamp = 124, tipo = "Conexión", texto = "Lectura de prueba"))
            } finally { primera.close() }
            val reabierta = Room.databaseBuilder(ctx, LuminaDb::class.java, name).build()
            try {
                val auth = AccesoLocal(reabierta.dao())
                assertNull(auth.iniciar(usuario, UUID.randomUUID().toString(), crear = false))
                assertEquals(usuario, auth.iniciar(usuario, password, crear = false))
                assertFalse(reabierta.dao().cuenta()!!.verificador.contentEquals(password.encodeToByteArray()))
                assertEquals(25, reabierta.dao().historial().first().single().adc)
                assertEquals("Conexión", reabierta.dao().alertas().first().single().tipo)
            } finally { reabierta.close() }
        } finally { ctx.deleteDatabase(name) }
        Unit
    }
}
