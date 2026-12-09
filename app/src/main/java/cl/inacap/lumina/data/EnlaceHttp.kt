package cl.inacap.lumina.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URI
import java.net.URLEncoder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class Lectura(
    val adc: Int, val alto: Int, val bajo: Int, val modo: String, val porcentaje: Int,
    val angulo: Int, val edadMs: Long, val siguiente: Long, val simulada: Boolean,
)

class LecturaInvalida : IOException("Lectura inválida: revisar formato o checksum")
data class Respuesta(val codigo: Int, val cuerpo: String) {
    fun confirma(accion: String) = codigo == 200 && cuerpo == "ACK;$accion;OK\n"
}

object Protocolo {
    const val LONGITUD_CLAVE_HEX = 64
    private val formatoClave = Regex("[0-9a-fA-F]{$LONGITUD_CLAVE_HEX}")
    fun formatoClaveValido(hex: String) = formatoClave.matches(hex)
    fun checksum(datos: String): Int = datos.encodeToByteArray().sumOf { it.toInt() and 0xff } and 0xff

    fun claveHex(hex: String): ByteArray {
        require(formatoClaveValido(hex)) { "La clave debe tener $LONGITUD_CLAVE_HEX caracteres hexadecimales" }
        return ByteArray(LONGITUD_CLAVE_HEX / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    fun firma(clave: ByteArray, accion: String, n: Long): String {
        val bytes = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(clave, "HmacSHA256"))
            doFinal("CMD;$accion;$n".encodeToByteArray())
        }
        val hex = "0123456789abcdef"
        return buildString(64) {
            bytes.forEach { value ->
                val b = value.toInt() and 255
                append(hex[b shr 4]); append(hex[b and 15])
            }
        }
    }

    fun base(input: String): String {
        val uri = runCatching { URI(input.trim()) }.getOrNull()
        val ip = uri?.host?.split('.')?.map { it.toIntOrNull() ?: -1 }.orEmpty()
        val local = ip.size == 4 && ip.all { it in 0..255 } && (
            ip[0] == 10 || (ip[0] == 172 && ip[1] in 16..31) ||
                (ip[0] == 192 && ip[1] == 168) || (ip[0] == 169 && ip[1] == 254))
        require(uri != null && local && uri.scheme == "http" && uri.rawUserInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null && uri.rawPath in listOf("", "/") &&
            (uri.port == -1 || uri.port in 1..65535)) { "Indica una URL HTTP con la IP local del Nodo A" }
        return "http://${ip.joinToString(".")}${if (uri.port != -1 && uri.port != 80) ":${uri.port}" else ""}/"
    }

    fun lectura(body: String, cabecera: (String) -> String?): Lectura {
        val parts = body.removeSuffix("\n").split(';')
        if (parts.size != 5 || parts[0] != "LEC") throw LecturaInvalida()
        fun entero(s: String?, min: Int, max: Int) = s?.toIntOrNull()?.takeIf { it in min..max } ?: throw LecturaInvalida()
        if (checksum(parts.subList(1, 4).joinToString(";")) != entero(parts[4], 0, 255)) throw LecturaInvalida()
        val adc = entero(parts[1], 0, 4095)
        val alto = entero(parts[2], 2, 4000)
        val bajo = entero(cabecera("X-Lumina-Bajo"), 1, alto - 1)
        val modo = cabecera("X-Lumina-Modo")?.takeIf { it == "AUTO" || it == "MANUAL" } ?: throw LecturaInvalida()
        val pos = entero(cabecera("X-Lumina-Posicion"), 0, 100)
        val angle = entero(cabecera("X-Lumina-Angulo"), 0, 90)
        val edad = cabecera("X-Lumina-Edad-Ms")?.toLongOrNull()?.takeIf { it in 0..5000 } ?: throw LecturaInvalida()
        val sig = cabecera("X-Lumina-Siguiente")?.toLongOrNull()?.takeIf { it >= 0 } ?: throw LecturaInvalida()
        val simulated = entero(cabecera("X-Lumina-Simulado"), 0, 1) == 1
        if (parts[3] != (if (pos == 0) "OFF" else "ON")) throw LecturaInvalida()
        return Lectura(adc, alto, bajo, modo, pos, angle, edad, sig, simulated)
    }
}

interface Enlace {
    suspend fun leer(): Lectura
    suspend fun enviar(accion: String, contador: Long): Respuesta
}

class EnlaceHttp(context: Context, val base: String, private val clave: ByteArray?) : Enlace {
    private val networkManager = context.getSystemService(ConnectivityManager::class.java)

    override suspend fun leer(): Lectura = request("lectura", null) { con, body ->
        if (con.responseCode != 200) throw IOException("Lectura HTTP ${con.responseCode}")
        Protocolo.lectura(body, con::getHeaderField)
    }

    override suspend fun enviar(accion: String, contador: Long): Respuesta =
        enviarFirmado(accion, contador, Protocolo.firma(checkNotNull(clave) { "Configura la clave del Nodo A" }, accion, contador))

    internal suspend fun enviarFirmado(accion: String, contador: Long, firma: String): Respuesta {
        val form = "accion=${URLEncoder.encode(accion, "UTF-8")}&n=$contador&sig=$firma"
        return request("cmd", form) { con, body -> Respuesta(con.responseCode, body) }
    }

    private suspend fun <T> request(path: String, form: String?, parse: (HttpURLConnection, String) -> T): T =
        withContext(Dispatchers.IO) {
            val url = URI(base + path).toURL()
            val wifi = networkManager?.allNetworks?.firstOrNull {
                networkManager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            val con = (wifi?.openConnection(url, Proxy.NO_PROXY) ?: url.openConnection(Proxy.NO_PROXY)) as HttpURLConnection
            try {
                con.connectTimeout = 1500
                con.readTimeout = 1500
                con.useCaches = false
                con.instanceFollowRedirects = false
                if (form != null) {
                    con.requestMethod = "POST"
                    con.doOutput = true
                    con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    val bytes = form.encodeToByteArray()
                    con.setFixedLengthStreamingMode(bytes.size)
                    con.outputStream.use { it.write(bytes) }
                }
                val stream = if (con.responseCode in 200..299) con.inputStream else con.errorStream
                val payload = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    val buffer = CharArray(513)
                    var count = 0
                    while (count < buffer.size) {
                        val read = reader.read(buffer, count, buffer.size - count)
                        if (read == -1) break
                        count += read
                    }
                    if (count == buffer.size) throw IOException("Respuesta demasiado grande")
                    String(buffer, 0, count)
                }.orEmpty()
                parse(con, payload)
            } finally { con.disconnect() }
        }
}
