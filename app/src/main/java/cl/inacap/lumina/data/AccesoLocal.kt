package cl.inacap.lumina.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

class AccesoLocal(private val dao: LuminaDao) {
    companion object {
        const val LIMITE_USUARIO = 100
        val RANGO_CLAVE = 8..256
    }

    suspend fun iniciar(usuario: String, password: String, crear: Boolean): String? = withContext(Dispatchers.Default) {
        val canonical = usuario.trim()
        if (canonical.length !in 1..LIMITE_USUARIO || password.length !in RANGO_CLAVE) return@withContext null
        val existente = dao.cuenta()
        if (crear && existente == null) {
            val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
            dao.crear(Cuenta(usuario = canonical, sal = salt, verificador = derivar(password, salt)))
            canonical
        } else if (!crear && existente != null &&
            MessageDigest.isEqual(derivar(password, existente.sal), existente.verificador) && canonical == existente.usuario
        ) existente.usuario else null
    }

    private fun derivar(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
}

class ConfigLocal internal constructor(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("lumina_local", Context.MODE_PRIVATE))

    private companion object {
        const val SESION = "sesion"
        const val SESION_PERMANENTE = "v2:"
    }
    val url: String get() = prefs.getString("nodo_url", "").orEmpty()
    val nombreCuenta: String get() = prefs.getString("nombre_cuenta", "").orEmpty()
    val nombrePersiana: String get() = prefs.getString("nombre_persiana", "").orEmpty()
    val ubicacionPersiana: String get() = prefs.getString("ubicacion_persiana", "").orEmpty()
    val bienvenidaPendiente: Boolean get() = !prefs.getBoolean("bienvenida_vista", false)
    val apariencia: Apariencia get() = Apariencia.entries.firstOrNull {
        it.name == prefs.getString("apariencia", null)
    } ?: Apariencia.SISTEMA

    fun guardarApariencia(apariencia: Apariencia) {
        prefs.edit().putString("apariencia", apariencia.name).apply()
    }

    fun editarCuenta(nombre: String) { prefs.edit().putString("nombre_cuenta", nombre).apply() }
    fun personalizarPersiana(nombre: String, ubicacion: String) {
        prefs.edit().putString("nombre_persiana", nombre).putString("ubicacion_persiana", ubicacion).apply()
    }
    fun completarBienvenida() { prefs.edit().putBoolean("bienvenida_vista", true).apply() }

    fun guardar(url: String, hex: String?) {
        val edit = prefs.edit().putString("nodo_url", url)
        if (url != this.url) edit.remove("nombre_persiana").remove("ubicacion_persiana")
        if (hex != null) edit.putString("nodo_key", cifrar(hex))
        else if (url != this.url) edit.remove("nodo_key")
        check(edit.commit()) { "No se pudo guardar la configuración" }
    }

    fun clave(): ByteArray? = prefs.getString("nodo_key", null)?.let { Protocolo.claveHex(descifrar(it)) }

    fun guardarSesion(usuario: String): Boolean =
        prefs.edit().putString(SESION, cifrar(SESION_PERMANENTE + usuario)).commit()

    fun cerrarSesion(): Boolean = prefs.edit().remove(SESION).commit()

    fun restaurarSesion(usuario: String): Boolean = runCatching {
        val contenido = descifrar(prefs.getString(SESION, null) ?: return false)
        if (contenido.startsWith(SESION_PERMANENTE)) contenido == SESION_PERMANENTE + usuario
        else {
            // La versión anterior guardaba solo el vencimiento de la única cuenta local.
            val vencimiento = contenido.toLongOrNull() ?: return false
            vencimiento > System.currentTimeMillis() && guardarSesion(usuario)
        }
    }.getOrDefault(false)

    private fun descifrar(stored: String): String {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, llaveAndroid(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size)).decodeToString()
    }

    private fun cifrar(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, llaveAndroid())
        check(cipher.iv.size == 12)
        return Base64.encodeToString(cipher.iv + cipher.doFinal(value.encodeToByteArray()), Base64.NO_WRAP)
    }

    @Synchronized private fun llaveAndroid(): SecretKey {
        val alias = "lumina.config"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
}
