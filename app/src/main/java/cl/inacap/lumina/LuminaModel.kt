package cl.inacap.lumina

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import cl.inacap.lumina.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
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
    val nombreCuenta: String = "",
    val nombrePersiana: String = "",
    val ubicacionPersiana: String = "",
    val bienvenidaPendiente: Boolean = false,
    val revisionConexion: Int = 0,
    val aperturaSolicitada: Int? = null,
    val aperturaAceptada: Boolean = false,
    val automaticoSolicitado: Boolean? = null,
    val aperturaEnEspera: Int? = null,
) {
    val controla: Boolean get() = conexion == Conexion.EN_LINEA && claveLista && (lectura?.siguiente ?: 0) > 0
    val admiteApertura: Boolean get() = controla &&
        (automaticoSolicitado == false || automaticoSolicitado == null && !ocupado && lectura?.modo == "MANUAL")
}

class LuminaModel(app: Application) : AndroidViewModel(app) {
    private var db = Room.databaseBuilder(app, LuminaDb::class.java, "lumina.db")
        .addMigrations(LuminaDb.MIGRACION_1_2).build()
    private val config = ConfigLocal(app)
    private val _apariencia = MutableStateFlow(config.apariencia)
    val apariencia = _apariencia.asStateFlow()

    fun cambiarApariencia(apariencia: Apariencia) {
        config.guardarApariencia(apariencia)
        _apariencia.value = apariencia
    }

    private val _ui = MutableStateFlow(LuminaUi())
    val ui = _ui.asStateFlow()
    private val _historial = MutableStateFlow<List<LecturaGuardada>>(emptyList())
    val historial = _historial.asStateFlow()
    private val _alertas = MutableStateFlow<List<Alerta>>(emptyList())
    val alertas = _alertas.asStateFlow()

    private val commands = Mutex()
    private var link: EnlaceHttp? = null
    private var poll: Job? = null
    private var refrescarLectura: Channel<Unit>? = null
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
                val marca = SystemClock.elapsedRealtime()
                Log.i("HZB", "inicio EVA2 preparando sesión de prueba")
                db.close()
                db = Room.inMemoryDatabaseBuilder(getApplication(), LuminaDb::class.java).build()
                db.dao().cuenta()
                // El escenario de radio comienza con una sesión de prueba, solo en Debug.
                // AccesoYRoomTest verifica el registro y el login con PBKDF2 por separado.
                val usuario = java.util.UUID.randomUUID().toString()
                Log.i("HZB", "inicio EVA2 Room y sesión de prueba listos: ${SystemClock.elapsedRealtime() - marca} ms")
                val base = Protocolo.base(request.url)
                link = EnlaceHttp(getApplication(), base, request.clave)
                _ui.value = LuminaUi(iniciando = false, usuario = usuario, url = base, claveLista = true)
            } else {
                val cuenta = db.dao().cuenta()
                val (saved, remembered) = withContext(Dispatchers.IO) {
                    runCatching { config.clave() }.getOrNull() to (cuenta != null && config.restaurarSesion(cuenta.usuario))
                }
                link = config.url.takeIf { it.isNotBlank() }?.let { EnlaceHttp(getApplication(), it, saved) }
                _ui.value = LuminaUi(iniciando = false, usuario = cuenta?.usuario?.takeIf { remembered },
                    nuevaCuenta = cuenta == null, url = config.url, claveLista = saved != null,
                    nombreCuenta = config.nombreCuenta, nombrePersiana = config.nombrePersiana,
                    ubicacionPersiana = config.ubicacionPersiana, bienvenidaPendiente = config.bienvenidaPendiente)
            }
            stores = launch {
                launch { db.dao().historial().collect { _historial.value = it } }
                launch { db.dao().alertas().collect { _alertas.value = it } }
            }
            activar()
        }
    }

    fun acceso(usuario: String, password: String, nombre: String?) = operar {
        val creando = nombre != null && ui.value.nuevaCuenta
        val actor = AccesoLocal(db.dao()).iniciar(usuario, password, creando)
        if (actor == null) mensaje(if (ui.value.nuevaCuenta)
            texto(R.string.model_error_values) else texto(R.string.auth_wrong_credentials))
        else {
            if (creando) {
                config.editarCuenta(nombre.trim())
                _ui.update { it.copy(nuevaCuenta = false) }
            }
            check(withContext(Dispatchers.IO) { config.guardarSesion(actor) }) { texto(R.string.auth_session_save_error) }
            _ui.update { it.copy(usuario = actor, nuevaCuenta = false, mensaje = null, nombreCuenta = config.nombreCuenta) }
            activar()
        }
    }

    fun salir() = operar {
        if (testRequest != null) return@operar
        check(withContext(Dispatchers.IO) { config.cerrarSesion() }) { texto(R.string.auth_session_close_error) }
        detener()
        _ui.update { it.copy(usuario = null, lectura = null, recibida = null, mensaje = null) }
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
        _ui.update { it.copy(url = base, claveLista = key != null, lectura = null, recibida = null, pendiente = false,
            nombrePersiana = config.nombrePersiana, ubicacionPersiana = config.ubicacionPersiana,
            revisionConexion = it.revisionConexion + 1) }
        activar()
    }

    fun completarBienvenida() {
        config.completarBienvenida()
        _ui.update { it.copy(bienvenidaPendiente = false) }
    }

    fun editarCuenta(nombre: String) {
        if (ui.value.usuario == null || nombre.isBlank()) return
        val limpio = nombre.trim().take(AccesoLocal.LIMITE_USUARIO)
        config.editarCuenta(limpio)
        _ui.update { it.copy(nombreCuenta = limpio) }
    }

    fun personalizar(nombre: String, ubicacion: String) {
        if (ui.value.url.isBlank() || nombre.isBlank()) return
        val alias = nombre.trim().take(AccesoLocal.LIMITE_USUARIO)
        val lugar = ubicacion.trim().take(AccesoLocal.LIMITE_USUARIO)
        config.personalizarPersiana(alias, lugar)
        _ui.update { it.copy(nombrePersiana = alias, ubicacionPersiana = lugar) }
    }

    fun limpiarMensaje() { _ui.update { it.copy(mensaje = null) } }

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
        val solicitudes = Channel<Unit>(Channel.CONFLATED)
        refrescarLectura = solicitudes
        poll = viewModelScope.launch { sondear(current, generation, solicitudes) }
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
        limpiarAperturaSolicitada()
        limpiarCambioModo()
        poll?.cancel(); poll = null
        refrescarLectura?.close(); refrescarLectura = null
        heartbeat?.cancel(); heartbeat = null
    }

    private suspend fun sondear(current: EnlaceHttp, generation: Int, solicitudes: Channel<Unit>) {
        var periodo = 2000L
        var cortes = false
        var contador = 0
        val inicio = SystemClock.elapsedRealtime()
        var intentos = 0
        while (currentCoroutineContext().isActive && version == generation) {
            solicitudes.tryReceive()
            val revisionAntesDeLeer = revisionManual
            try {
                intentos++
                val lectura = current.leer()
                if (generation != version) return
                if (revisionAntesDeLeer != revisionManual) continue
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
                if (cortes && contador > 1) {
                    Log.i("HZB", "enlace recuperado")
                    alerta(TipoEvento.RECUPERACION, texto(R.string.history_reconnected), current.base)
                }
                if (lectura.modo == "AUTO" && previa != null && lectura.porcentaje != previa.porcentaje)
                    alerta(TipoEvento.AUTOMATICO, texto(R.string.history_automatic_opening, porcentaje(lectura.porcentaje)),
                        current.base, previa.porcentaje, lectura.porcentaje)
                else if (previa != null && lectura.modo != previa.modo && lectura.modo == "AUTO")
                    alerta(TipoEvento.AUTOMATICO, texto(R.string.history_mode_observed, texto(R.string.history_automatic)), current.base)
                // Room suspende: una orden puede haber sido aceptada mientras se guardaba esta muestra.
                if (generation != version) return
                if (revisionAntesDeLeer != revisionManual) continue
                if (lectura.modo == "AUTO" && ui.value.automaticoSolicitado == null) sesionManual = false
                _ui.update {
                    val muestraPosterior = it.aperturaAceptada && revisionAntesDeLeer == revisionManual
                    it.copy(lectura = lectura, recibida = timestamp - lectura.edadMs, conexion = Conexion.EN_LINEA,
                        aperturaSolicitada = it.aperturaSolicitada.takeUnless { muestraPosterior },
                        aperturaAceptada = it.aperturaAceptada && !muestraPosterior)
                }
                periodo = 2000L
                cortes = false
                if (ui.value.claveLista && lectura.siguiente > 0) sincronizar(current)
            } catch (e: CancellationException) { throw e }
            catch (e: IOException) {
                if (generation != version) return
                if (revisionAntesDeLeer != revisionManual) continue
                sesionManual = false
                _ui.update { it.copy(conexion = Conexion.RECONECTANDO, aperturaSolicitada = null, aperturaAceptada = false,
                    automaticoSolicitado = null, aperturaEnEspera = null) }
                if (!cortes) {
                    alerta(if (e is LecturaInvalida) TipoEvento.SEGURIDAD else TipoEvento.CONEXION,
                        texto(if (e is LecturaInvalida) R.string.history_bad_reading else R.string.panel_disconnected), current.base)
                    Log.i("HZB", "reconectando")
                } else periodo = (periodo * 2).coerceAtMost(30_000)
                if (testRequest != null && contador == 0) {
                    Log.i("HZB", "inicio EVA2 intento $intentos: ${e.javaClass.simpleName}; espera=$periodo ms")
                }
                cortes = true
            } catch (_: SecurityException) {
                sesionManual = false
                _ui.update { it.copy(conexion = Conexion.PERMISO, aperturaSolicitada = null, aperturaAceptada = false,
                    automaticoSolicitado = null, aperturaEnEspera = null) }
                return
            }
            withTimeoutOrNull(periodo) { solicitudes.receiveCatching() }
        }
    }

    fun ordenar(accion: String) {
        val valor = destinoDe(accion) ?: return
        val estado = ui.value
        if (!estado.admiteApertura || !foreground || !allowed) return
        if (estado.automaticoSolicitado == false) {
            _ui.update { it.copy(aperturaEnEspera = valor) }
        } else enviarOrden(accion, renovarManual = true)
    }

    fun cambiarModo(automatico: Boolean) = operar {
        val current = link ?: error("Configura la conexión con el Nodo A")
        check(ui.value.controla && foreground && allowed) { "El Nodo A no está listo para recibir comandos" }
        val generation = version
        val modo = if (automatico) "AUTO" else "MANUAL"
        if (ui.value.lectura?.modo == modo) return@operar
        _ui.update { it.copy(automaticoSolicitado = automatico, aperturaEnEspera = null,
            aperturaSolicitada = null, aperturaAceptada = false) }
        var aceptado = false
        fun vigente() = generation == version && ui.value.controla && ui.value.automaticoSolicitado == automatico
        try {
            val apertura = commands.withLock {
                val previa = current.leer()
                if (!vigente()) return@withLock null
                val accion = if (automatico) "ACT:AUTO" else "POS:${previa.porcentaje}"
                val respuesta = mandar(current, accion, previa)
                if (!vigente()) return@withLock null
                if (!respuesta.confirma(accion)) {
                    reportarRechazo(respuesta.codigo)
                    return@withLock null
                }
                aceptado = true
                revisionManual++
                sesionManual = !automatico

                val lectura = current.leer()
                if (!vigente()) return@withLock null
                revisionManual++ // Invalida cualquier sondeo concurrente que observó un estado previo.
                sesionManual = lectura.modo == "MANUAL" && !automatico
                val ajuste = ui.value.aperturaEnEspera?.takeIf {
                    !automatico && lectura.modo == modo && lectura.siguiente > 0 && it != lectura.porcentaje
                }
                val momento = System.currentTimeMillis() - lectura.edadMs
                _ui.update { it.copy(lectura = lectura, recibida = momento,
                    automaticoSolicitado = null, aperturaEnEspera = null, aperturaSolicitada = ajuste,
                    mensaje = if (lectura.modo == modo) texto(R.string.history_order_accepted) else texto(R.string.model_mode_unconfirmed)) }
                ajuste
            }
            if (apertura != null && generation == version && ui.value.controla) {
                ejecutarOrden("POS:$apertura", renovarManual = true, exigeManual = true)
            }
        } catch (_: IOException) {
            if (generation == version) {
                if (!aceptado) sesionManual = false
                mensaje(texto(R.string.model_mode_unconfirmed))
            }
        } finally {
            if (generation == version) {
                limpiarCambioModo()
                refrescarLectura?.trySend(Unit)
            }
        }
    }

    fun probarMovimiento(accion: String) = enviarOrden(accion, renovarManual = false)

    private fun limpiarAperturaSolicitada() {
        _ui.update { it.copy(aperturaSolicitada = null, aperturaAceptada = false) }
    }

    private fun limpiarCambioModo() {
        _ui.update { it.copy(automaticoSolicitado = null, aperturaEnEspera = null) }
    }

    private fun destinoDe(accion: String) = when {
        accion == "ACT:ON" -> 100
        accion == "ACT:OFF" -> 0
        accion.startsWith("POS:") -> accion.removePrefix("POS:").toIntOrNull()?.takeIf { it in 0..100 }
        else -> null
    }

    private fun enviarOrden(accion: String, renovarManual: Boolean) = operar {
        ejecutarOrden(accion, renovarManual)
    }

    private suspend fun ejecutarOrden(accion: String, renovarManual: Boolean, exigeManual: Boolean = false) {
        val current = link ?: return
        if (!ui.value.controla || !foreground || !allowed) return
        val generation = version
        val destino = destinoDe(accion)
        if (exigeManual && ui.value.aperturaSolicitada != destino) return
        _ui.update { it.copy(aperturaSolicitada = destino, aperturaAceptada = false) }
        var aceptada = false
        try {
            commands.withLock {
                val lectura = current.leer()
                if (generation != version || !ui.value.controla || ui.value.aperturaSolicitada != destino) return@withLock
                if (exigeManual && lectura.modo != "MANUAL") {
                    mensaje(texto(R.string.model_mode_unconfirmed))
                    refrescarLectura?.trySend(Unit)
                    return@withLock
                }
                val respuesta = mandar(current, accion, lectura)
                if (generation != version) return@withLock
                if (respuesta.confirma(accion)) {
                    revisionManual++
                    aceptada = true
                    sesionManual = renovarManual && generation == version && destino != null
                    _ui.update { it.copy(aperturaAceptada = it.aperturaSolicitada != null) }
                    mensaje(texto(R.string.history_order_accepted))
                    refrescarLectura?.trySend(Unit)
                    if (destino != null) alerta(TipoEvento.MANUAL,
                        texto(R.string.history_opening_changed, porcentaje(destino)), current.base, lectura.porcentaje, destino)
                } else reportarRechazo(respuesta.codigo)
            }
        } catch (e: IOException) {
            sesionManual = false
            mensaje(texto(R.string.model_order_unconfirmed))
            alerta(TipoEvento.CONEXION, texto(R.string.history_motion_unconfirmed), current.base)
        } finally {
            if (!aceptada) limpiarAperturaSolicitada()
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
            mensaje(texto(R.string.model_calibration_pending))
        }
    }

    private suspend fun sincronizar(current: EnlaceHttp) = commands.withLock {
        val pendiente = db.dao().pendiente() ?: return@withLock
        _ui.update { it.copy(pendiente = true) }
        val estado = current.leer()
        val result = when {
            pendiente.nodo != current.base || pendiente.vence < System.currentTimeMillis() ->
                R.string.history_threshold_expired
            pendiente.alto == estado.alto && pendiente.bajo == estado.bajo -> R.string.history_threshold_confirmed
            pendiente.anteriorAlto != estado.alto || pendiente.anteriorBajo != estado.bajo ->
                R.string.history_threshold_conflict
            else -> {
                val accion = "UMBRAL:${pendiente.alto},${pendiente.bajo}"
                val respuesta = mandar(current, accion, estado)
                if (!respuesta.confirma(accion)) {
                    if (respuesta.codigo >= 500) throw IOException("Orden no confirmada")
                    reportarRechazo(respuesta.codigo)
                    null
                } else R.string.history_threshold_saved
            }
        }
        db.dao().limpiarPendiente()
        _ui.update { it.copy(pendiente = false) }
        if (result != null) {
            val detalle = texto(result)
            mensaje(detalle)
            alerta(TipoEvento.CALIBRACION, detalle, pendiente.nodo)
        }
    }

    private suspend fun reportarRechazo(code: Int) {
        val detalle = texto(R.string.history_rejected, code)
        mensaje(detalle)
        alerta(if (code == 401 || code == 409) TipoEvento.SEGURIDAD else TipoEvento.CONEXION, detalle)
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

    private suspend fun alerta(tipo: String, texto: String, nodo: String = ui.value.url,
                               anterior: Int? = null, apertura: Int? = null) {
        db.dao().guardar(Alerta(timestamp = System.currentTimeMillis(), tipo = tipo, texto = texto,
            nodo = nodo.takeIf(String::isNotBlank), anterior = anterior, apertura = apertura))
    }

    private fun texto(id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)
    private fun porcentaje(valor: Int) = texto(R.string.panel_percent, valor)

    private fun mensaje(texto: String) { _ui.update { it.copy(mensaje = texto) } }

    private fun operar(block: suspend () -> Unit) {
        if (operation?.isActive == true) return
        _ui.update { it.copy(ocupado = true, mensaje = null) }
        operation = viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: IllegalArgumentException) { mensaje(e.message ?: texto(R.string.model_error_values)) }
            catch (e: IllegalStateException) { mensaje(e.message ?: texto(R.string.model_error_unavailable)) }
            catch (_: Exception) { mensaje(texto(R.string.model_error_generic)) }
            finally { _ui.update { it.copy(ocupado = false) } }
        }
    }

    override fun onCleared() {
        detener()
        operation?.cancel(); stores?.cancel(); harness?.cancel()
        db.close()
    }
}
