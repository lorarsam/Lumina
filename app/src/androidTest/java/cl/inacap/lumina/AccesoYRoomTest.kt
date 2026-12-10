package cl.inacap.lumina

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cl.inacap.lumina.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AccesoYRoomTest {
    // La instrumentación corre con el UID de Lumina; usar su caché, no la carpeta de lumina.db.
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun migracionMantieneLosEventosAnterioresYAdmiteAperturas() = runBlocking {
        val archivo = File(context.cacheDir, "migracion-${UUID.randomUUID()}.db")
        try {
            SQLiteDatabase.openOrCreateDatabase(archivo, null).use { db ->
                db.execSQL("CREATE TABLE cuenta (id INTEGER NOT NULL PRIMARY KEY, usuario TEXT NOT NULL, sal BLOB NOT NULL, verificador BLOB NOT NULL)")
                db.execSQL("""CREATE TABLE lectura (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nodo TEXT NOT NULL,
                    timestamp INTEGER NOT NULL, adc INTEGER NOT NULL, alto INTEGER NOT NULL, bajo INTEGER NOT NULL,
                    modo TEXT NOT NULL, porcentaje INTEGER NOT NULL, angulo INTEGER NOT NULL, simulada INTEGER NOT NULL)""")
                db.execSQL("CREATE TABLE alerta (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestamp INTEGER NOT NULL, tipo TEXT NOT NULL, texto TEXT NOT NULL)")
                db.execSQL("""CREATE TABLE calibracion_pendiente (id INTEGER NOT NULL PRIMARY KEY, nodo TEXT NOT NULL,
                    alto INTEGER NOT NULL, bajo INTEGER NOT NULL, anteriorAlto INTEGER NOT NULL, anteriorBajo INTEGER NOT NULL, vence INTEGER NOT NULL)""")
                db.execSQL("INSERT INTO alerta(timestamp, tipo, texto) VALUES (?, ?, ?)", arrayOf<Any>(123L, TipoEvento.CONEXION, "Evento previo"))
                db.execSQL("INSERT INTO cuenta(id, usuario, sal, verificador) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(1, "cuenta-prueba", byteArrayOf(1, 2), byteArrayOf(3, 4)))
                db.version = 1
            }
            val db = Room.databaseBuilder(context, LuminaDb::class.java, archivo.absolutePath)
                .addMigrations(LuminaDb.MIGRACION_1_2).build()
            try {
                val cuentaAnterior = checkNotNull(db.dao().cuenta())
                assertEquals("cuenta-prueba", cuentaAnterior.usuario)
                assertArrayEquals(byteArrayOf(1, 2), cuentaAnterior.sal)
                assertArrayEquals(byteArrayOf(3, 4), cuentaAnterior.verificador)
                val antiguo = db.dao().alertas().first().single()
                assertEquals("Evento previo", antiguo.texto)
                assertNull(antiguo.apertura)
                db.dao().guardar(Alerta(timestamp = 234, tipo = TipoEvento.MANUAL, texto = "Nueva apertura",
                    nodo = "nodo-prueba", anterior = 20, apertura = 73))
                val eventos = db.dao().alertas().first()
                assertEquals(2, eventos.size)
                assertEquals(73, eventos.first().apertura)
            } finally { db.close() }
        } finally { SQLiteDatabase.deleteDatabase(archivo) }
        Unit
    }

    @Test fun accesoYDatosPersistenAlReabrirSinRed() = runBlocking {
        val archivo = File(context.cacheDir, "prueba-${UUID.randomUUID()}.db")
        val usuario = UUID.randomUUID().toString()
        val password = UUID.randomUUID().toString()
        try {
            val primera = Room.databaseBuilder(context, LuminaDb::class.java, archivo.absolutePath).build()
            try {
                assertEquals(usuario, AccesoLocal(primera.dao()).iniciar(usuario, password, crear = true))
                primera.dao().guardar(LecturaGuardada(nodo = "nodo-prueba", timestamp = 123, adc = 25, alto = 40, bajo = 10,
                    modo = "AUTO", porcentaje = 50, angulo = 45, simulada = true))
                primera.dao().guardar(Alerta(timestamp = 124, tipo = "Conexión", texto = "Lectura de prueba"))
            } finally { primera.close() }
            val reabierta = Room.databaseBuilder(context, LuminaDb::class.java, archivo.absolutePath).build()
            try {
                val auth = AccesoLocal(reabierta.dao())
                assertNull(auth.iniciar(usuario, UUID.randomUUID().toString(), crear = false))
                assertEquals(usuario, auth.iniciar(usuario, password, crear = false))
                assertFalse(reabierta.dao().cuenta()!!.verificador.contentEquals(password.encodeToByteArray()))
                assertEquals(25, reabierta.dao().historial().first().single().adc)
                assertEquals("Conexión", reabierta.dao().alertas().first().single().tipo)
            } finally { reabierta.close() }
        } finally { SQLiteDatabase.deleteDatabase(archivo) }
        Unit
    }
}
