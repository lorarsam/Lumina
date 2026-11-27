package cl.inacap.lumina

import android.content.Intent
import cl.inacap.lumina.data.EnlaceHttp

internal class HertzbenchRequest private constructor(val url: String, val clave: ByteArray) {
    @Suppress("UNUSED_PARAMETER")
    suspend fun ejecutar(model: LuminaModel, enlace: EnlaceHttp) = Unit

    companion object {
        @Suppress("UNUSED_PARAMETER")
        fun from(intent: Intent): HertzbenchRequest? = null
    }
}
