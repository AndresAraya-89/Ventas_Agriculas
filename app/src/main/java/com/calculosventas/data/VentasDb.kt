package com.calculosventas.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.calculosventas.core.Bulto
import com.calculosventas.core.Cultivo
import com.calculosventas.core.EstadoSeguridad
import com.calculosventas.core.Muestra
import com.calculosventas.core.RegistroResultado
import com.calculosventas.core.ReglasVenta
import com.calculosventas.core.TipoCastigo
import com.calculosventas.core.UnidadPrecio
import com.calculosventas.core.Venta
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.text.Collator
import java.util.Locale

/** Una venta tal como está guardada en el teléfono. */
data class VentaGuardada(val venta: Venta, val calculada: Boolean)

/**
 * Base de datos SQLite local (sin internet), modelo normalizado versión 5 (ver [Esquema]).
 * Los números se guardan como TEXTO para conservar exactamente lo que escribió el usuario (BigDecimal).
 * Cada cambio se guarda al momento, así no se pierde nada si se cierra la app.
 *
 * Si una venta ya calculada se modifica, vuelve a quedar «sin calcular» hasta que el productor
 * toque «Calcular» otra vez; ahí se reemplaza su registro histórico (RF-40).
 */
class VentasDb(context: Context) : SQLiteOpenHelper(context, "ventas.db", null, Esquema.VERSION) {

    /**
     * Las llaves foráneas se encienden al abrir, después de crear o migrar: las migraciones
     * reconstruyen tablas y SQLite no permite cambiar esa opción dentro de su transacción.
     */
    override fun onOpen(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        Esquema.CREAR.forEach(db::execSQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Nunca se borran ventas del usuario: cada paso copia o agrega datos.
        if (oldVersion < 2) Esquema.MIGRAR_V1_A_V2.forEach(db::execSQL)
        if (oldVersion < 3) Esquema.MIGRAR_V2_A_V3.forEach(db::execSQL)
        if (oldVersion < 4) Esquema.MIGRAR_V3_A_V4.forEach(db::execSQL)
        if (oldVersion < 5) Esquema.MIGRAR_V4_A_V5.forEach(db::execSQL)
        if (oldVersion < 6) Esquema.MIGRAR_V5_A_V6.forEach(db::execSQL)
        db.rawQuery("PRAGMA foreign_key_check", null).use { c ->
            check(!c.moveToFirst()) { "La migración dejó referencias rotas en ${c.getString(0)}" }
        }
        registrarVentasCalculadas(db)
    }

    /** Después de migrar: guarda el registro histórico de las ventas calculadas que aún no lo tienen. */
    private fun registrarVentasCalculadas(db: SQLiteDatabase) {
        val ahora = LocalDateTime.now()
        val ids = mutableListOf<Long>()
        db.rawQuery("SELECT id FROM ventas WHERE calculada = 1 AND id NOT IN (SELECT venta_id FROM resultados_venta)", null)
            .use { c -> while (c.moveToNext()) ids += c.getLong(0) }
        ids.forEach { id -> leer(db, id)?.let { guardarRegistro(db, id, it.venta.registrar(ahora)) } }
    }

    // ---------- Ventas ----------

    /** Crea la venta y le guarda una copia de las reglas que su cultivo tiene en este momento (RF-42). */
    fun crearVenta(cultivoId: Long, categoria: String, fecha: LocalDate): Long {
        val db = writableDatabase
        var id = 0L
        db.transaccion {
            id = db.insertOrThrow("ventas", null, ContentValues().apply {
                put("cultivo_id", cultivoId)
                put("categoria", categoria)
                put("fecha", fecha.toString())
            })
            copiarReglas(db, id, cultivoId)
        }
        return id
    }

    private fun copiarReglas(db: SQLiteDatabase, ventaId: Long, cultivoId: Long) {
        db.delete("reglas_venta", "venta_id = ?", arrayOf(ventaId.toString()))
        db.execSQL(
            "INSERT INTO reglas_venta (venta_id, regla_id, grupo) SELECT ?, regla_id, grupo FROM reglas_cultivos WHERE cultivo_id = ?",
            arrayOf<Any>(ventaId, cultivoId),
        )
    }

    /**
     * Guarda las condiciones de la venta y la marca como calculada, junto con su registro histórico.
     * [castigoAcordado] solo con castigo «% acordado» y [castigoQuintal] solo con «Kilos por quintal»;
     * el que venga null se borra.
     */
    fun calcular(ventaId: Long, precio: BigDecimal, unidad: UnidadPrecio, castigoAcordado: BigDecimal?, castigoQuintal: BigDecimal?) {
        val db = writableDatabase
        db.transaccion {
            db.update("ventas", ContentValues().apply {
                put("precio", precio.toPlainString())
                put("unidad_precio", unidad.clave)
                put("calculada", 1)
            }, "id = ?", arrayOf(ventaId.toString()))
            db.delete("castigos_acordados", "venta_id = ?", arrayOf(ventaId.toString()))
            if (castigoAcordado != null) {
                db.insertOrThrow("castigos_acordados", null, ContentValues().apply {
                    put("venta_id", ventaId)
                    put("porcentaje", castigoAcordado.toPlainString())
                })
            }
            db.delete("castigos_quintal", "venta_id = ?", arrayOf(ventaId.toString()))
            if (castigoQuintal != null) {
                db.insertOrThrow("castigos_quintal", null, ContentValues().apply {
                    put("venta_id", ventaId)
                    put("kilos_por_quintal", castigoQuintal.toPlainString())
                })
            }
            val venta = leer(db, ventaId, conRegistro = false)?.venta ?: return@transaccion
            guardarRegistro(db, ventaId, venta.registrar(LocalDateTime.now()))
        }
    }

    /**
     * Corrige el cultivo y la categoría (RF-37). El que llama verifica que el cultivo se pueda cambiar
     * (Reglas.puedeCambiarCultivo). Al cambiar de cultivo, la venta toma las reglas del nuevo y se
     * reinicia el precio, porque cambia su forma.
     */
    fun corregir(ventaId: Long, cultivoId: Long?, categoria: String) {
        val db = writableDatabase
        db.transaccion {
            val actual = db.rawQuery("SELECT cultivo_id FROM ventas WHERE id = ?", arrayOf(ventaId.toString())).use { c ->
                if (c.moveToFirst()) c.getLong(0) else return@transaccion
            }
            db.update("ventas", ContentValues().apply {
                put("categoria", categoria)
                if (cultivoId != null && cultivoId != actual) {
                    put("cultivo_id", cultivoId)
                    put("unidad_precio", UnidadPrecio.KILO.clave)
                    put("precio", "0")
                }
                put("calculada", 0)
            }, "id = ?", arrayOf(ventaId.toString()))
            if (cultivoId != null && cultivoId != actual) copiarReglas(db, ventaId, cultivoId)
        }
    }

    /**
     * Cambia la forma de castigo de la venta (RF-58): muestras, % acordado o kilos por quintal, según
     * lo negociado. Solo cambia la copia de reglas de la venta (RN-23); el cultivo conserva su forma
     * habitual. Se borran los datos de castigo de la forma anterior y la venta queda sin calcular.
     */
    fun cambiarCastigo(ventaId: Long, nuevo: TipoCastigo) {
        val db = writableDatabase
        db.transaccion {
            val venta = leer(db, ventaId, conRegistro = false)?.venta ?: return@transaccion
            if (venta.tipoCastigo == nuevo) return@transaccion
            venta.reglas.conCastigo(nuevo) // falla si la venta no lleva castigo (ayote) o la forma no se ofrece
            db.execSQL(Esquema.CAMBIAR_CASTIGO_VENTA, arrayOf<Any>(nuevo.clave, ventaId))
            Esquema.BORRAR_DATOS_CASTIGO.forEach { db.execSQL(it, arrayOf<Any>(ventaId)) }
        }
    }

    fun eliminarVenta(ventaId: Long) {
        writableDatabase.delete("ventas", "id = ?", arrayOf(ventaId.toString()))
    }

    fun cargar(ventaId: Long): VentaGuardada? = leer(readableDatabase, ventaId)

    /** Historial: la venta más reciente primero. */
    fun listar(): List<VentaGuardada> {
        val ids = mutableListOf<Long>()
        readableDatabase.rawQuery("SELECT id FROM ventas ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) ids += c.getLong(0)
        }
        return ids.mapNotNull { cargar(it) }
    }

    /** Cultivo de la venta más reciente: el inicio lo trae seleccionado (RF-01). */
    fun ultimoCultivoId(): Long? =
        readableDatabase.rawQuery("SELECT cultivo_id FROM ventas ORDER BY id DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    /**
     * Castigo por quintal de la venta anterior del mismo cultivo (RF-53): el campo viene con ese valor
     * para no digitar el mismo número en cada venta. Null si no hay una venta anterior con ese castigo.
     */
    fun castigoQuintalAnterior(ventaId: Long): BigDecimal? =
        readableDatabase.rawQuery(
            """SELECT cq.kilos_por_quintal FROM castigos_quintal cq JOIN ventas v ON v.id = cq.venta_id
               WHERE v.cultivo_id = (SELECT cultivo_id FROM ventas WHERE id = ?) AND v.id <> ?
               ORDER BY v.id DESC LIMIT 1""",
            arrayOf(ventaId.toString(), ventaId.toString()),
        ).use { c -> if (c.moveToFirst()) BigDecimal(c.getString(0)) else null }

    private fun leer(db: SQLiteDatabase, ventaId: Long, conRegistro: Boolean = true): VentaGuardada? {
        db.rawQuery(
            """SELECT c.nombre, v.fecha, v.precio, v.unidad_precio, v.categoria, v.calculada, ca.porcentaje, cq.kilos_por_quintal
               FROM ventas v JOIN cultivos c ON c.id = v.cultivo_id
               LEFT JOIN castigos_acordados ca ON ca.venta_id = v.id
               LEFT JOIN castigos_quintal cq ON cq.venta_id = v.id
               WHERE v.id = ?""",
            arrayOf(ventaId.toString()),
        ).use { c ->
            if (!c.moveToFirst()) return null
            val calculada = c.getInt(5) == 1
            val venta = Venta(
                id = ventaId,
                cultivo = c.getString(0),
                fecha = LocalDate.parse(c.getString(1)),
                precio = BigDecimal(c.getString(2)),
                bultos = bultos(db, ventaId),
                muestras = muestras(db, ventaId),
                unidadPrecio = UnidadPrecio.de(c.getString(3)),
                castigoAcordado = c.getString(6)?.let { BigDecimal(it) },
                castigoQuintal = c.getString(7)?.let { BigDecimal(it) },
                categoria = c.getString(4),
                registro = if (calculada && conRegistro) registro(db, ventaId) else null,
                reglas = reglas(db, "reglas_venta", "venta_id", ventaId),
            )
            return VentaGuardada(venta, calculada)
        }
    }

    private fun reglas(db: SQLiteDatabase, tabla: String, columna: String, id: Long): ReglasVenta {
        val claves = mutableListOf<String>()
        db.rawQuery("SELECT r.clave FROM $tabla t JOIN reglas r ON r.id = t.regla_id WHERE t.$columna = ?", arrayOf(id.toString()))
            .use { c -> while (c.moveToNext()) claves += c.getString(0) }
        return ReglasVenta.deClaves(claves)
    }

    private fun bultos(db: SQLiteDatabase, ventaId: Long): List<Bulto> {
        val lista = mutableListOf<Bulto>()
        db.rawQuery("SELECT numero, peso_real FROM bultos WHERE venta_id = ? ORDER BY numero", arrayOf(ventaId.toString())).use { c ->
            while (c.moveToNext()) lista += Bulto(c.getInt(0), BigDecimal(c.getString(1)))
        }
        return lista
    }

    private fun muestras(db: SQLiteDatabase, ventaId: Long): List<Muestra> {
        val lista = mutableListOf<Muestra>()
        db.rawQuery("SELECT numero, peso_real, kilos_castigados FROM muestras WHERE venta_id = ? ORDER BY numero", arrayOf(ventaId.toString())).use { c ->
            while (c.moveToNext()) lista += Muestra(c.getInt(0), BigDecimal(c.getString(1)), BigDecimal(c.getString(2)))
        }
        return lista
    }

    private fun registro(db: SQLiteDatabase, ventaId: Long): RegistroResultado? =
        db.rawQuery(
            """SELECT precio_kilo, kilos_netos, porcentaje_castigo, kilos_descontados, kilos_totales, total, ingreso, fecha_calculo
               FROM resultados_venta WHERE venta_id = ?""",
            arrayOf(ventaId.toString()),
        ).use { c ->
            if (!c.moveToFirst()) null
            else RegistroResultado(
                BigDecimal(c.getString(0)), BigDecimal(c.getString(1)), BigDecimal(c.getString(2)),
                BigDecimal(c.getString(3)), BigDecimal(c.getString(4)), BigDecimal(c.getString(5)),
                BigDecimal(c.getString(6)), LocalDateTime.parse(c.getString(7)),
            )
        }

    private fun guardarRegistro(db: SQLiteDatabase, ventaId: Long, r: RegistroResultado) {
        db.insertWithOnConflict("resultados_venta", null, ContentValues().apply {
            put("venta_id", ventaId)
            put("precio_kilo", r.precioKilo.toPlainString())
            put("kilos_netos", r.kilosNetos.toPlainString())
            put("porcentaje_castigo", r.porcentajeCastigo.toPlainString())
            put("kilos_descontados", r.kilosDescontados.toPlainString())
            put("kilos_totales", r.kilosTotales.toPlainString())
            put("total", r.total.toPlainString())
            put("ingreso", r.ingreso.toPlainString())
            put("fecha_calculo", r.fechaCalculo.toString())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Un cambio en bultos o muestras deja la venta «sin calcular» hasta volver a calcular. */
    private fun modificada(db: SQLiteDatabase, ventaId: Long) {
        db.execSQL("UPDATE ventas SET calculada = 0 WHERE id = ?", arrayOf<Any>(ventaId))
    }

    // ---------- Bultos ----------

    fun agregarBulto(ventaId: Long, peso: BigDecimal) {
        val db = writableDatabase
        db.transaccion {
            db.insertOrThrow("bultos", null, ContentValues().apply {
                put("venta_id", ventaId)
                put("numero", siguienteNumero(db, "bultos", ventaId))
                put("peso_real", peso.toPlainString())
            })
            modificada(db, ventaId)
        }
    }

    fun editarBulto(ventaId: Long, numero: Int, peso: BigDecimal) {
        val db = writableDatabase
        db.transaccion {
            db.update("bultos", ContentValues().apply { put("peso_real", peso.toPlainString()) },
                "venta_id = ? AND numero = ?", arrayOf(ventaId.toString(), numero.toString()))
            modificada(db, ventaId)
        }
    }

    fun eliminarBulto(ventaId: Long, numero: Int) = eliminarYRenumerar("bultos", ventaId, numero)

    // ---------- Muestras ----------

    fun agregarMuestra(ventaId: Long, peso: BigDecimal, castigados: BigDecimal) {
        val db = writableDatabase
        db.transaccion {
            db.insertOrThrow("muestras", null, ContentValues().apply {
                put("venta_id", ventaId)
                put("numero", siguienteNumero(db, "muestras", ventaId))
                put("peso_real", peso.toPlainString())
                put("kilos_castigados", castigados.toPlainString())
            })
            modificada(db, ventaId)
        }
    }

    fun editarMuestra(ventaId: Long, numero: Int, peso: BigDecimal, castigados: BigDecimal) {
        val db = writableDatabase
        db.transaccion {
            db.update("muestras", ContentValues().apply {
                put("peso_real", peso.toPlainString())
                put("kilos_castigados", castigados.toPlainString())
            }, "venta_id = ? AND numero = ?", arrayOf(ventaId.toString(), numero.toString()))
            modificada(db, ventaId)
        }
    }

    fun eliminarMuestra(ventaId: Long, numero: Int) = eliminarYRenumerar("muestras", ventaId, numero)

    // ---------- Cultivos (administración, RF-46 a RF-51) ----------

    /** Orden alfabético en español: la Ñ va entre la N y la O (SQLite la pondría después de la Z). */
    private val alfabetico = Collator.getInstance(Locale.forLanguageTag("es")).apply { strength = Collator.PRIMARY }

    /** Todos los cultivos (o solo los activos), en orden alfabético, con sus reglas y cuántas ventas tienen. */
    fun cultivos(soloActivos: Boolean = false): List<Cultivo> {
        val db = readableDatabase
        val lista = mutableListOf<Cultivo>()
        db.rawQuery(
            """SELECT c.id, c.nombre, c.descripcion, c.foto, c.activo,
                      (SELECT COUNT(*) FROM ventas v WHERE v.cultivo_id = c.id)
               FROM cultivos c ${if (soloActivos) "WHERE c.activo = 1" else ""}""",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                lista += Cultivo(
                    id = id, nombre = c.getString(1), descripcion = c.getString(2) ?: "", foto = c.getString(3),
                    activo = c.getInt(4) == 1, reglas = reglas(db, "reglas_cultivos", "cultivo_id", id), ventas = c.getInt(5),
                )
            }
        }
        return lista.sortedWith(compareBy(alfabetico) { it.nombre })
    }

    /**
     * Crea (id = null) o actualiza un cultivo con sus reglas, en una transacción. Las validaciones de
     * nombre y estado las hace AdminCultivos antes; la base de datos además impide nombres repetidos
     * exactos y dos reglas del mismo grupo exclusivo. Devuelve el id.
     */
    fun guardarCultivo(id: Long?, nombre: String, descripcion: String, foto: String?, activo: Boolean, reglas: ReglasVenta): Long {
        val db = writableDatabase
        var cultivoId = id ?: 0L
        db.transaccion {
            val valores = ContentValues().apply {
                put("nombre", nombre.trim())
                put("descripcion", descripcion.trim().ifEmpty { null })
                put("foto", foto)
                put("activo", if (activo) 1 else 0)
            }
            if (id == null) cultivoId = db.insertOrThrow("cultivos", null, valores)
            else db.update("cultivos", valores, "id = ?", arrayOf(id.toString()))
            db.delete("reglas_cultivos", "cultivo_id = ?", arrayOf(cultivoId.toString()))
            reglas.claves.forEach { clave ->
                db.execSQL(
                    "INSERT INTO reglas_cultivos (cultivo_id, regla_id, grupo) SELECT ?, id, grupo FROM reglas WHERE clave = ?",
                    arrayOf<Any>(cultivoId, clave),
                )
            }
        }
        return cultivoId
    }

    /** Elimina un cultivo sin ventas (AdminCultivos.errorEliminar se revisa antes). */
    fun eliminarCultivo(id: Long) {
        writableDatabase.delete("cultivos", "id = ? AND NOT EXISTS (SELECT 1 FROM ventas WHERE cultivo_id = ?)",
            arrayOf(id.toString(), id.toString()))
    }

    // ---------- Seguridad (PIN de la administración, RF-43 a RF-45 y RF-52) ----------

    fun seguridad(): EstadoSeguridad? =
        readableDatabase.rawQuery(
            "SELECT pin_hash, pin_sal, pregunta, respuesta_hash, respuesta_sal, intentos_fallidos, bloqueado_hasta FROM seguridad WHERE id = 1",
            null,
        ).use { c ->
            if (!c.moveToFirst()) null
            else EstadoSeguridad(
                c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getInt(5),
                c.getString(6)?.let { LocalDateTime.parse(it) },
            )
        }

    fun guardarSeguridad(e: EstadoSeguridad) {
        writableDatabase.insertWithOnConflict("seguridad", null, ContentValues().apply {
            put("id", 1)
            put("pin_hash", e.pinHash)
            put("pin_sal", e.pinSal)
            put("pregunta", e.pregunta)
            put("respuesta_hash", e.respuestaHash)
            put("respuesta_sal", e.respuestaSal)
            put("intentos_fallidos", e.intentosFallidos)
            put("bloqueado_hasta", e.bloqueadoHasta?.toString())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ---------- Utilidades ----------

    private fun siguienteNumero(db: SQLiteDatabase, tabla: String, ventaId: Long): Int =
        db.rawQuery("SELECT COALESCE(MAX(numero), 0) + 1 FROM $tabla WHERE venta_id = ?", arrayOf(ventaId.toString())).use { c ->
            c.moveToFirst(); c.getInt(0)
        }

    /** Borra un registro y corre los números siguientes para que la lista quede 1, 2, 3… sin huecos. */
    private fun eliminarYRenumerar(tabla: String, ventaId: Long, numero: Int) {
        val db = writableDatabase
        db.transaccion {
            db.delete(tabla, "venta_id = ? AND numero = ?", arrayOf(ventaId.toString(), numero.toString()))
            db.execSQL("UPDATE $tabla SET numero = numero - 1 WHERE venta_id = ? AND numero > ?", arrayOf<Any>(ventaId, numero))
            modificada(db, ventaId)
        }
    }

    private inline fun SQLiteDatabase.transaccion(bloque: () -> Unit) {
        beginTransaction()
        try {
            bloque(); setTransactionSuccessful()
        } finally {
            endTransaction()
        }
    }
}
