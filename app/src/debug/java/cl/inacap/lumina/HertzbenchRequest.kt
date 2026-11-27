package cl.inacap.lumina

import android.content.Intent
import android.util.Log
import cl.inacap.lumina.data.EnlaceHttp
import cl.inacap.lumina.data.Protocolo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout

internal class HertzbenchRequest(val url: String, val clave: ByteArray) {
    suspend fun ejecutar(model: LuminaModel, enlace: EnlaceHttp) {
        try {
            withTimeout(55_000) { model.ui.first { it.controla } }
            val actual = enlace.leer()
            val alto = if (actual.alto < 4000) actual.alto + 1 else actual.alto - 1
            val bajo = minOf(actual.bajo, alto - 1)
            model.pruebaOrden(enlace, "UMBRAL:$alto,$bajo")
            model.pruebaOrden(enlace, "ACT:OFF")
            delay(200)
            model.pruebaOrden(enlace, "ACT:ON")
            delay(200)
            val n = model.pruebaOrden(enlace, "POS:50")
            model.pruebaExclusiva {
                val next = enlace.leer().siguiente
                val real = Protocolo.firma(clave, "ACT:OFF", next)
                val bad = (if (real.first() == '0') "1" else "0") + real.substring(1)
                check(enlace.enviarFirmado("ACT:OFF", next, bad).codigo == 401)
                Log.i("HZB", "firma invalida -> 401")
                check(enlace.enviar("POS:50", n).codigo == 409)
                Log.i("HZB", "repeticion -> 409")
                check(enlace.leer().porcentaje == 50)
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.e("HZB", "prueba EVA2 fallida: ${e.javaClass.simpleName}") }
    }

    companion object {
        fun from(intent: Intent): HertzbenchRequest? {
            if (intent.getStringExtra("hzb_test") != "1") return null
            return runCatching {
                HertzbenchRequest(Protocolo.base(intent.getStringExtra("board_url").orEmpty()),
                    Protocolo.claveHex(intent.getStringExtra("hzb_key_hex").orEmpty()))
            }.getOrElse { Log.e("HZB", "Configurar URL y clave efímera en el escenario local"); null }
        }
    }
}
