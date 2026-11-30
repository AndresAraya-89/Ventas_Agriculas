package com.calculosventas.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.calculosventas.core.Bulto
import com.calculosventas.core.Muestra
import com.calculosventas.core.RegistroResultado
import com.calculosventas.core.UnidadPrecio
import com.calculosventas.core.Venta
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** Una venta tal como está guardada en el teléfono. */
data class VentaGuardada(val venta: Venta, val calculada: Boolean)

/**
 * Base de datos SQLite local (sin internet), modelo normalizado versión 3 (ver [Esquema]).
 * Los números se guardan como TEXTO para conservar exactamente lo que escribió el usuario (BigDecimal).
 * Cada cambio se guarda al momento, así no se pierde nada si se cierra la app.
 *
 * Si una venta ya calculada se modifica, vuelve a quedar «sin calcular» hasta que el productor
 * toque «Calcular» otra vez; ahí se reemplaza su registro histórico (RF-40).
 */
class VentasDb(context: Context) : SQLiteOpenHelper(context, "ventas.db", null, Esquema.VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        Esquema.CREAR.forEach(db::execSQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Nunca se borran ventas del usuario: cada paso copia o agrega datos.
        if (oldVersion < 2) Esquema.MIGRAR_V1_A_V2.forEach(db::execSQL)
        if (oldVersion < 3) {
            Esquema.MIGRAR_V2_A_V3.forEach(db::execSQL)
            registrarVentasCalculadas(db)
        }
    }

    /** Después de migrar: guarda el registro histórico de las ventas que ya estaban calculadas. */
    private fun registrarVentasCalculadas(db: SQLiteDatabase) {
        val ahora = LocalDateTime.now()
        val ids = mutableListOf<Long>()
        db.rawQuery("SELECT id FROM ventas WHERE calculada = 1", null).use { c -> while (c.moveToNext()) ids += c.getLong(0) }
        ids.forEach { id -> leer(db, id)?.let { guardarRegistro(db, id, it.venta.registrar(ahora)) } }
    }

    // ---------- Ventas ----------

    fun crearVenta(cultivo: String, categoria: String, fecha: LocalDate): Long =
        writableDatabase.insertOrThrow("ventas", null, ContentValues().apply {
            put("cultivo_id", idCultivo(readableDatabase, cultivo))
            put("categoria", categoria)
            put("fecha", fecha.toString())
        })

    /**
     * Guarda las condiciones de la venta y la marca como calculada, junto con su registro histórico.
     * [castigoAcordado] solo aplica al tiquisque; si es null se borra.
     */
    fun calcular(ventaId: Long, precio: BigDecimal, unidad: UnidadPrecio, castigoAcordado: BigDecimal?) {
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
            val venta = leer(db, ventaId, conRegistro = false)?.venta ?: return@transaccion
            guardarRegistro(db, ventaId, venta.registrar(LocalDateTime.now()))
        }
    }

    /**
     * Corrige el cultivo y la categoría (RF-37). El que llama verifica que el cultivo se pueda cambiar
     * (Reglas.puedeCambiarCultivo). Al cambiar de cultivo se reinicia el precio, porque cambia su forma.
     */
    fun corregir(ventaId: Long, cultivo: String, categoria: String) {
        val db = writableDatabase
        db.transaccion {
            val actual = leer(db, ventaId, conRegistro = false)?.venta ?: return@transaccion
            db.update("ventas", ContentValues().apply {
                put("categoria", categoria)
                if (cultivo != actual.cultivo) {
                    put("cultivo_id", idCultivo(db, cultivo))
                    put("unidad_precio", UnidadPrecio.KILO.clave)
                    put("precio", "0")
                }
                put("calculada", 0)
            }, "id = ?", arrayOf(ventaId.toString()))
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

    private fun leer(db: SQLiteDatabase, ventaId: Long, conRegistro: Boolean = true): VentaGuardada? {
        db.rawQuery(
            """SELECT c.nombre, v.fecha, v.precio, v.unidad_precio, v.categoria, v.calculada, ca.porcentaje
               FROM ventas v JOIN cultivos c ON c.id = v.cultivo_id
               LEFT JOIN castigos_acordados ca ON ca.venta_id = v.id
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
                categoria = c.getString(4),
                registro = if (calculada && conRegistro) registro(db, ventaId) else null,
            )
            return VentaGuardada(venta, calculada)
        }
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
            """SELECT precio_kilo, kilos_netos, porcentaje_castigo, kilos_descontados, kilos_totales, ingreso, fecha_calculo
               FROM resultados_venta WHERE venta_id = ?""",
            arrayOf(ventaId.toString()),
        ).use { c ->
            if (!c.moveToFirst()) null
            else RegistroResultado(
                BigDecimal(c.getString(0)), BigDecimal(c.getString(1)), BigDecimal(c.getString(2)),
                BigDecimal(c.getString(3)), BigDecimal(c.getString(4)), BigDecimal(c.getString(5)),
                LocalDateTime.parse(c.getString(6)),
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
            put("ingreso", r.ingreso.toPlainString())
            put("fecha_calculo", r.fechaCalculo.toString())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun idCultivo(db: SQLiteDatabase, nombre: String): Long =
        db.rawQuery("SELECT id FROM cultivos WHERE nombre = ?", arrayOf(nombre)).use { c ->
            require(c.moveToFirst()) { "Cultivo desconocido: $nombre" }
            c.getLong(0)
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
