package cl.inacap.lumina.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cuenta")
data class Cuenta(@PrimaryKey val id: Int = 1, val usuario: String, val sal: ByteArray, val verificador: ByteArray)

@Entity(tableName = "lectura")
data class LecturaGuardada(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nodo: String, val timestamp: Long, val adc: Int, val alto: Int, val bajo: Int,
    val modo: String, val porcentaje: Int, val angulo: Int, val simulada: Boolean,
)

@Entity(tableName = "alerta")
data class Alerta(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long, val tipo: String, val texto: String,
    val nodo: String? = null, val anterior: Int? = null, val apertura: Int? = null,
)

internal object TipoEvento {
    const val CONEXION = "Conexión"
    const val RECUPERACION = "ConexionRestablecida"
    const val SEGURIDAD = "Seguridad"
    const val CALIBRACION = "Calibración"
    const val AUTOMATICO = "Automatización"
    const val MANUAL = "Manual"
}

@Entity(tableName = "calibracion_pendiente")
data class CalibracionPendiente(
    @PrimaryKey val id: Int = 1, val nodo: String, val alto: Int, val bajo: Int,
    val anteriorAlto: Int, val anteriorBajo: Int, val vence: Long,
)

@Dao
interface LuminaDao {
    @Query("SELECT * FROM cuenta WHERE id = 1") suspend fun cuenta(): Cuenta?
    @Insert suspend fun crear(cuenta: Cuenta)
    @Insert suspend fun guardar(lectura: LecturaGuardada)
    @Insert suspend fun guardar(alerta: Alerta)
    @Query("SELECT * FROM lectura ORDER BY id DESC LIMIT 120") fun historial(): Flow<List<LecturaGuardada>>
    @Query("DELETE FROM lectura WHERE id <= (SELECT MAX(id) - 20000 FROM lectura)") suspend fun recortarLecturas()
    @Query("SELECT * FROM alerta ORDER BY id DESC LIMIT 200") fun alertas(): Flow<List<Alerta>>
    @Query("DELETE FROM alerta") suspend fun limpiarAlertas()
    @Query("SELECT * FROM calibracion_pendiente WHERE id = 1") suspend fun pendiente(): CalibracionPendiente?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun encolar(pendiente: CalibracionPendiente)
    @Query("DELETE FROM calibracion_pendiente") suspend fun limpiarPendiente()
}

@Database(entities = [Cuenta::class, LecturaGuardada::class, Alerta::class, CalibracionPendiente::class], version = 2)
abstract class LuminaDb : RoomDatabase() {
    abstract fun dao(): LuminaDao

    companion object {
        internal val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alerta ADD COLUMN nodo TEXT")
                db.execSQL("ALTER TABLE alerta ADD COLUMN anterior INTEGER")
                db.execSQL("ALTER TABLE alerta ADD COLUMN apertura INTEGER")
            }
        }
    }
}
