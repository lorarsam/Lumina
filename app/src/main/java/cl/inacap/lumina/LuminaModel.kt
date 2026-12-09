package cl.inacap.lumina

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import cl.inacap.lumina.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

enum class Conexion { CONFIGURAR, PERMISO, CONECTANDO, EN_LINEA, RECONECTANDO }

data class LuminaUi(
    val iniciando: Boolean = true,
    val usuario: String? = null,
    val nuevaCuenta: Boolean = false,
    val url: String = "",
    val claveLista: Boolean = false,
    val conexion: Conexion = Conexion.CONFIGURAR,
    val lectura: Lectura? = null,
    val recibida: Long? = null,
    val mensaje: String? = null,
    val ocupado: Boolean = false,
    val pendiente: Boolean = false,
) {
    val controla: Boolean get() = conexion == Conexion.EN_LINEA && claveLista && (lectura?.siguiente ?: 0) > 0
}

class LuminaModel(app: Application) : AndroidViewModel(app) {
    private var db = Room.databaseBuilder(app, LuminaDb::class.java, "lumina.db").build()
    private val config = ConfigLocal(app)
    private val _ui = MutableStateFlow(LuminaUi())
    val ui = _ui.asStateFlow()
    private val _historial = MutableStateFlow<List<LecturaGuardada>>(emptyList())
    val historial = _historial.asStateFlow()
    private val _alertas = MutableStateFlow<List<Alerta>>(emptyList())
    val alertas = _alertas.asStateFlow()

    private val commands = Mutex()
    private var link: EnlaceHttp? = null
    private var poll: Job? = null
    private var heartbeat: Job? = null
    private var operation: Job? = null
    private var stores: Job? = null
    private var harness: Job? = null
    private var foreground = false
    private var allowed = false
    private var sesionManual = false
    private var revisionManual = 0
    private var version = 0
    private var initialized = false
    private var testRequest: HertzbenchRequest? = null

    internal fun iniciar(request: HertzbenchRequest?) {
        if (initialized) return
        initialized = true
        testRequest = request
        viewModelScope.launch {
            if (request != null) {
                var marca = SystemClock.elapsedRealtime()
                fun medir(etapa: String) {
                    val ahora = SystemClock.elapsedRealtime()
                    Log.i("HZB", "inicio EVA2 $etapa: ${ahora - marca} ms")
                    marca = ahora
                }
                Log.i("HZB", "inicio EVA2 preparando cuenta temporal")
                db.close()
                db = Room.inMemoryDatabaseBuilder(getApplication(), LuminaDb::class.java).build()
                db.dao().cuenta() // Abre Room antes de medir el alta y la validación.
                medir("Room listo")
                val credentials = java.util.UUID.randomUUID().toString()
                val auth = AccesoLocal(db.dao())
                auth.iniciar(credentials, credentials, crear = true)
                medir("alta")
                val usuario = checkNotNull(auth.iniciar(credentials, credentials, crear = false))
                medir("credenciales validadas")
                val base = Protocolo.base(request.url)
                link = EnlaceHttp(getApplication(), base, request.clave)
                _ui.value = LuminaUi(iniciando = false, usuario = usuario, url = base, claveLista = true)
            } else {
                val cuenta = db.dao().cuenta()
                val (saved, remembered) = withContext(Dispatchers.IO) {
                    runCatching { config.clave() }.getOrNull() to config.sesionVigente()
                }
                link = config.url.takeIf { it.isNotBlank() }?.let { EnlaceHttp(getApplication(), it, saved) }
                _ui.value = LuminaUi(iniciando = false, usuario = cuenta?.usuario?.takeIf { remembered },
                    nuevaCuenta = cuenta == null, url = config.url, claveLista = saved != null)
            }
            stores = launch {
                launch { db.dao().historial().collect { _historial.value = it } }
                launch { db.dao().alertas().collect { _alertas.value = it } }
            }
            activar()
        }
    }

    fun acceso(usuario: String, password: String, recordar: Boolean) = operar {
        val actor = AccesoLocal(db.dao()).iniciar(usuario, password, ui.value.nuevaCuenta)
        if (actor == null) mensaje(if (ui.value.nuevaCuenta)
            "Ingresa un usuario y una contraseña de al menos 8 caracteres" else "Usuario o contraseña incorrectos")
        else {
            withContext(Dispatchers.IO) { config.recordar(recordar) }
            _ui.update { it.copy(usuario = actor, nuevaCuenta = false, mensaje = null) }
            activar()
        }
    }

    fun salir() {
        if (testRequest != null) return
        detener()
        operation?.cancel()
        operation = null
        config.recordar(false)
        _ui.update { it.copy(usuario = null, lectura = null, recibida = null, mensaje = null, ocupado = false) }
    }

    fun configurar(url: String, clave: String) = operar {
        val base = Protocolo.base(url)
        val hex = clave.trim().takeIf { it.isNotEmpty() }
        if (hex != null) Protocolo.claveHex(hex)
        val key = withContext(Dispatchers.IO) {
            config.guardar(base, hex)
            config.clave()
        }
        detener()
        link = EnlaceHttp(getApplication(), base, key)
        _ui.update { it.copy(url = base, claveLista = key != null, lectura = null, recibida = null, pendiente = false) }
        activar()
    }

    fun disponibilidad(enPrimerPlano: Boolean, permiso: Boolean) {
        if (foreground == enPrimerPlano && allowed == permiso) return
        foreground = enPrimerPlano
        allowed = permiso
        if (!foreground || !allowed) detener()
        activar()
    }

    private fun activar() {
        if (!foreground || ui.value.usuario == null) return
        val current = link
        if (current == null || !allowed) {
            _ui.update { it.copy(conexion = if (current == null) Conexion.CONFIGURAR else Conexion.PERMISO) }
            return
        }
        if (poll?.isActive == true) return
        val generation = ++version
        _ui.update { it.copy(conexion = Conexion.CONECTANDO) }
        poll = viewModelScope.launch { sondear(current, generation) }
        heartbeat = viewModelScope.launch {
            while (isActive) {
                delay(2000)
                if (sesionManual && ui.value.controla) {
                    try {
                        commands.withLock {
                            if (sesionManual && version == generation && !mandar(current, "PING").confirma("PING")) sesionManual = false
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (_: IOException) { sesionManual = false }
                    catch (_: SecurityException) { sesionManual = false }
                }
            }
        }
        if (harness == null) testRequest?.let { harness = viewModelScope.launch { it.ejecutar(this@LuminaModel, current) } }
    }

    private fun detener() {
        version++
        sesionManual = false
        poll?.cancel(); poll = null
        heartbeat?.cancel(); heartbeat = null
    }

    private suspend fun sondear(current: EnlaceHttp, generation: Int) {
        var periodo = 2000L
        var cortes = false
        var contador = 0
        val inicio = SystemClock.elapsedRealtime()
        var intentos = 0
        while (currentCoroutineContext().isActive && version == generation) {
            try {
                intentos++
                val revisionAntesDeLeer = revisionManual
                val lectura = current.leer()
                val previa = ui.value.lectura
                val timestamp = System.currentTimeMillis()
                db.dao().guardar(LecturaGuardada(nodo = current.base, timestamp = timestamp, adc = lectura.adc, alto = lectura.alto,
                    bajo = lectura.bajo, modo = lectura.modo, porcentaje = lectura.porcentaje, angulo = lectura.angulo,
                    simulada = lectura.simulada))
                if (contador++ % 100 == 0) db.dao().recortarLecturas()
                if (contador == 1) {
                    Log.i("HZB", "lectura guardada")
                    if (testRequest != null) Log.i("HZB", "inicio EVA2 primera lectura: ${SystemClock.elapsedRealtime() - inicio} ms; intentos=$intentos")
                }
                if (cortes) {
                    Log.i("HZB", "enlace recuperado")
                    alerta("Conexión", "Conexión con el Nodo A recuperada")
                }
                if (previa?.modo != null && lectura.modo != previa.modo)
                    alerta("Automatización", "Modo observado: ${lectura.modo}")
                else if (lectura.modo == "AUTO" && previa != null && lectura.porcentaje != previa.porcentaje)
                    alerta("Automatización", "Apertura ordenada en automático: ${lectura.porcentaje} %")
                if (lectura.modo == "AUTO" && revisionAntesDeLeer == revisionManual) sesionManual = false
                _ui.update { it.copy(lectura = lectura, recibida = timestamp - lectura.edadMs, conexion = Conexion.EN_LINEA) }
                periodo = 2000L
                cortes = false
                if (ui.value.claveLista && lectura.siguiente > 0) sincronizar(current)
            } catch (e: CancellationException) { throw e }
            catch (e: IOException) {
                sesionManual = false
                _ui.update { it.copy(conexion = Conexion.RECONECTANDO) }
                if (!cortes) {
                    alerta(if (e is LecturaInvalida) "Seguridad" else "Conexión",
                        if (e is LecturaInvalida) "Se descartó una lectura inválida" else "No hay respuesta del Nodo A")
                    Log.i("HZB", "reconectando")
                } else periodo = (periodo * 2).coerceAtMost(30_000)
                if (testRequest != null && contador == 0) {
                    Log.i("HZB", "inicio EVA2 intento $intentos: ${e.javaClass.simpleName}; espera=$periodo ms")
                }
                cortes = true
            } catch (_: SecurityException) {
                sesionManual = false
                _ui.update { it.copy(conexion = Conexion.PERMISO) }
                return
            }
            delay(periodo)
        }
    }

    fun ordenar(accion: String) = operar {
        val current = link ?: error("Configura la conexión con el Nodo A")
        check(ui.value.controla && foreground && allowed) { "El Nodo A no está listo para recibir comandos" }
        val generation = version
        try {
            commands.withLock {
                val lectura = current.leer()
                if (generation != version) return@withLock
                val respuesta = mandar(current, accion, lectura)
                if (respuesta.confirma(accion)) {
                    revisionManual++
                    sesionManual = generation == version && (accion.startsWith("POS:") || accion == "ACT:ON" || accion == "ACT:OFF")
                    mensaje("Orden aceptada por el Nodo A")
                } else reportarRechazo(respuesta.codigo)
            }
        } catch (e: IOException) {
            sesionManual = false
            mensaje("No se confirmó la orden. Revisa el estado antes de volver a enviarla.")
            alerta("Conexión", "Orden de movimiento sin confirmación")
        }
    }

    fun calibrar(alto: Int, bajo: Int) = operar {
        val state = ui.value
        val current = link ?: error("Configura la conexión con el Nodo A")
        val previa = state.lectura ?: error("Necesitas una lectura para comparar los umbrales")
        check(state.claveLista) { "Configura la clave del Nodo A" }
        require(bajo >= 1 && bajo < alto && alto <= 4000) { "Usa 1 ≤ bajo < alto ≤ 4000" }
        commands.withLock {
            val cambio = CalibracionPendiente(nodo = current.base, alto = alto, bajo = bajo,
                anteriorAlto = previa.alto, anteriorBajo = previa.bajo, vence = System.currentTimeMillis() + 10 * 60_000L)
            db.dao().encolar(cambio)
            _ui.update { it.copy(pendiente = true) }
            mensaje("Ajuste pendiente de confirmación")
        }
    }

    private suspend fun sincronizar(current: EnlaceHttp) = commands.withLock {
        val pendiente = db.dao().pendiente() ?: return@withLock
        _ui.update { it.copy(pendiente = true) }
        val estado = current.leer()
        val result = when {
            pendiente.nodo != current.base || pendiente.vence < System.currentTimeMillis() ->
                "Se descartó el ajuste pendiente: venció o cambió el nodo"
            pendiente.alto == estado.alto && pendiente.bajo == estado.bajo -> "Umbrales confirmados"
            pendiente.anteriorAlto != estado.alto || pendiente.anteriorBajo != estado.bajo ->
                "El nodo tiene otros umbrales. Revisa los valores y vuelve a guardar."
            else -> {
                val accion = "UMBRAL:${pendiente.alto},${pendiente.bajo}"
                val respuesta = mandar(current, accion, estado)
                if (!respuesta.confirma(accion)) {
                    if (respuesta.codigo >= 500) throw IOException("Orden no confirmada")
                    reportarRechazo(respuesta.codigo)
                    null
                } else "Umbrales guardados en el Nodo A"
            }
        }
        db.dao().limpiarPendiente()
        _ui.update { it.copy(pendiente = false) }
        if (result != null) { mensaje(result); alerta("Calibración", result) }
    }

    private suspend fun reportarRechazo(code: Int) {
        mensaje("Orden rechazada (HTTP $code)")
        alerta(if (code == 401 || code == 409) "Seguridad" else "Conexión", "Orden rechazada (HTTP $code)")
    }

    private suspend fun mandar(current: EnlaceHttp, accion: String, lectura: Lectura? = null): Respuesta {
        val n = (lectura ?: current.leer()).siguiente
        if (n <= 0) throw IOException("Control remoto no disponible")
        val respuesta = current.enviar(accion, n)
        if (accion != "PING") Log.i("HZB", "cmd $accion -> ${respuesta.codigo} ${if (respuesta.confirma(accion)) respuesta.cuerpo.trimEnd() else "rechazado"}")
        return respuesta
    }

    internal suspend fun pruebaOrden(current: EnlaceHttp, accion: String) = commands.withLock {
        val estado = current.leer()
        check(mandar(current, accion, estado).confirma(accion))
        if (accion.startsWith("ACT:") || accion.startsWith("POS:")) {
            revisionManual++
            sesionManual = accion != "ACT:AUTO"
        }
        estado.siguiente
    }

    internal suspend fun pruebaExclusiva(block: suspend () -> Unit) { commands.withLock { block() } }

    fun limpiarAlertas() { viewModelScope.launch { db.dao().limpiarAlertas() } }

    private suspend fun alerta(tipo: String, texto: String) {
        db.dao().guardar(Alerta(timestamp = System.currentTimeMillis(), tipo = tipo, texto = texto))
    }

    private fun mensaje(texto: String) { _ui.update { it.copy(mensaje = texto) } }

    private fun operar(block: suspend () -> Unit) {
        if (operation?.isActive == true) return
        _ui.update { it.copy(ocupado = true, mensaje = null) }
        operation = viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: IllegalArgumentException) { mensaje(e.message ?: "Revisa los valores") }
            catch (e: IllegalStateException) { mensaje(e.message ?: "Operación no disponible") }
            catch (_: Exception) { mensaje("No se pudo completar la operación") }
            finally { _ui.update { it.copy(ocupado = false) } }
        }
    }

    override fun onCleared() {
        detener()
        operation?.cancel(); stores?.cancel(); harness?.cancel()
        db.close()
    }
}
