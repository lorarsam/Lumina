package cl.inacap.lumina

import cl.inacap.lumina.data.LecturaInvalida
import cl.inacap.lumina.data.Protocolo
import cl.inacap.lumina.data.Respuesta
import org.junit.Assert.*
import org.junit.Test

class ProtocoloTest {
    private val cabeceras = mapOf(
        "X-Lumina-Bajo" to "10", "X-Lumina-Modo" to "AUTO",
        "X-Lumina-Posicion" to "0", "X-Lumina-Angulo" to "0",
        "X-Lumina-Edad-Ms" to "42", "X-Lumina-Siguiente" to "1000000001", "X-Lumina-Simulado" to "0",
    )

    @Test fun lecturaEInspeccionDeCorrupcion() {
        assertEquals(30, Protocolo.checksum("18;40;OFF"))
        assertEquals(108, Protocolo.checksum("é"))
        val lectura = Protocolo.lectura("LEC;18;40;OFF;30\n", cabeceras::get)
        assertEquals(18, lectura.adc)
        assertEquals(1_000_000_001L, lectura.siguiente)
        assertThrows(LecturaInvalida::class.java) { Protocolo.lectura("LEC;19;40;OFF;30\n", cabeceras::get) }
        assertThrows(LecturaInvalida::class.java) {
            Protocolo.lectura("LEC;18;40;OFF;30\n", (cabeceras + ("X-Lumina-Bajo" to "40"))::get)
        }
    }

    @Test fun hmacCoincideConVectorIndependiente() {
        val vectorKey = ByteArray(32) { it.toByte() }
        assertEquals("ce5d14c845f81778df36f661fe17d8394797fa68e7f08383539b6a077b9dc91b",
            Protocolo.firma(vectorKey, "POS:50", 123456))
        assertNotEquals(Protocolo.firma(vectorKey, "POS:50", 123456), Protocolo.firma(vectorKey, "POS:50", 123457))
    }

    @Test fun ackCorrelacionaAccionYRechazaDuplicado() {
        assertTrue(Respuesta(200, "ACK;POS:50;OK\n").confirma("POS:50"))
        assertFalse(Respuesta(200, "ACK;POS:50;OK\n").confirma("ACT:ON"))
        assertFalse(Respuesta(409, "ACK;POS:50;OK\n").confirma("POS:50"))
    }

    @Test fun urlAceptaSoloDestinoIpLocalSinCredenciales() {
        assertEquals("http://192.168.4.11/", Protocolo.base("http://192.168.4.11:80"))
        assertEquals("http://10.0.2.2:8080/", Protocolo.base("http://10.0.2.2:8080/"))
        for (address in listOf("http://8.8.8.8/", "http://usuario@192.168.4.11/", "http://192.168.4.11/cmd")) {
            assertThrows(IllegalArgumentException::class.java) { Protocolo.base(address) }
        }
    }
}
