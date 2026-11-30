package com.calculosventas.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.calculosventas.core.Muestra
import com.calculosventas.core.Saco
import com.calculosventas.core.Venta
import java.math.BigDecimal
import java.time.LocalDate

/** Una venta tal como está guardada en el teléfono. */
data class VentaGuardada(val venta: Venta, val calculada: Boolean)

/**
 * Base de datos SQLite local (sin internet). Los números se guardan como TEXTO
 * para conservar exactamente lo que escribió el usuario (BigDecimal).
 * Cada cambio se guarda al momento, así no se pierde nada si se cierra la app.
 */
class VentasDb(context: Context) : SQLiteOpenHelper(context, "ventas.db", null, 2) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE ventas (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                cultivo TEXT NOT NULL,
                fecha TEXT NOT NULL,
                precio TEXT NOT NULL DEFAULT '0',
                calculada INTEGER NOT NULL DEFAULT 0,
                precio_quintal TEXT,
                castigo_acordado TEXT,
                categoria TEXT NOT NULL DEFAULT 'Primera'
            )"""
        )
        db.execSQL(
            """CREATE TABLE sacos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                venta_id INTEGER NOT NULL REFERENCES ventas(id) ON DELETE CASCADE,
                numero INTEGER NOT NULL,
                peso TEXT NOT NULL
            )"""
        )
        db.execSQL(
            """CREATE TABLE muestras (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                venta_id INTEGER NOT NULL REFERENCES ventas(id) ON DELETE CASCADE,
                numero INTEGER NOT NULL,
                peso TEXT NOT NULL,
                castigados TEXT NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX idx_sacos_venta ON sacos(venta_id)")
        db.execSQL("CREATE INDEX idx_muestras_venta ON muestras(venta_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Nunca borrar datos del usuario aquí: solo agregar columnas.
        if (oldVersion < 2) {
            // v2: tiquisque con precio por quintal y % de castigo acordado.
            db.execSQL("ALTER TABLE ventas ADD COLUMN precio_quintal TEXT")
            db.execSQL("ALTER TABLE ventas ADD COLUMN castigo_acordado TEXT")
            // v2: categoría del producto (Primera, Segunda, Tercera).
            db.execSQL("ALTER TABLE ventas ADD COLUMN categoria TEXT NOT NULL DEFAULT 'Primera'")
        }
    }

    // ---------- Ventas ----------

    fun crearVenta(cultivo: String, categoria: String, fecha: LocalDate): Long =
        writableDatabase.insertOrThrow("ventas", null, ContentValues().apply {
            put("cultivo", cultivo)
            put("categoria", categoria)
            put("fecha", fecha.toString())
        })

    /** Guarda las condiciones de la venta y la marca como calculada. */
    fun guardarCondiciones(
        ventaId: Long, precioKilo: BigDecimal?, precioQuintal: BigDecimal?, castigoAcordado: BigDecimal?, calculada: Boolean,
    ) {
        writableDatabase.update("ventas", ContentValues().apply {
            if (precioKilo != null) put("precio", precioKilo.toPlainString())
            if (precioQuintal != null) put("precio_quintal", precioQuintal.toPlainString()) else putNull("precio_quintal")
            if (castigoAcordado != null) put("castigo_acordado", castigoAcordado.toPlainString()) else putNull("castigo_acordado")
            put("calculada", if (calculada) 1 else 0)
        }, "id = ?", arrayOf(ventaId.toString()))
    }

    fun eliminarVenta(ventaId: Long) {
        writableDatabase.delete("ventas", "id = ?", arrayOf(ventaId.toString()))
    }

    fun cargar(ventaId: Long): VentaGuardada? {
        val db = readableDatabase
        db.rawQuery("SELECT cultivo, fecha, precio, calculada, precio_quintal, castigo_acordado, categoria FROM ventas WHERE id = ?", arrayOf(ventaId.toString())).use { c ->
            if (!c.moveToFirst()) return null
            val venta = Venta(
                id = ventaId,
                cultivo = c.getString(0),
                fecha = LocalDate.parse(c.getString(1)),
                precioPorKilo = BigDecimal(c.getString(2)),
                sacos = sacos(db, ventaId),
                muestras = muestras(db, ventaId),
                precioQuintal = c.getString(4)?.let { BigDecimal(it) },
                castigoAcordado = c.getString(5)?.let { BigDecimal(it) },
                categoria = c.getString(6),
            )
            return VentaGuardada(venta, c.getInt(3) == 1)
        }
    }

    /** Historial: la venta más reciente primero. */
    fun listar(): List<VentaGuardada> {
        val ids = mutableListOf<Long>()
        readableDatabase.rawQuery("SELECT id FROM ventas ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) ids += c.getLong(0)
        }
        return ids.mapNotNull { cargar(it) }
    }

    private fun sacos(db: SQLiteDatabase, ventaId: Long): List<Saco> {
        val lista = mutableListOf<Saco>()
        db.rawQuery("SELECT numero, peso FROM sacos WHERE venta_id = ? ORDER BY numero", arrayOf(ventaId.toString())).use { c ->
            while (c.moveToNext()) lista += Saco(c.getInt(0), BigDecimal(c.getString(1)))
        }
        return lista
    }

    private fun muestras(db: SQLiteDatabase, ventaId: Long): List<Muestra> {
        val lista = mutableListOf<Muestra>()
        db.rawQuery("SELECT numero, peso, castigados FROM muestras WHERE venta_id = ? ORDER BY numero", arrayOf(ventaId.toString())).use { c ->
            while (c.moveToNext()) lista += Muestra(c.getInt(0), BigDecimal(c.getString(1)), BigDecimal(c.getString(2)))
        }
        return lista
    }

    // ---------- Sacos ----------

    fun agregarSaco(ventaId: Long, peso: BigDecimal) {
        val db = writableDatabase
        db.insertOrThrow("sacos", null, ContentValues().apply {
            put("venta_id", ventaId)
            put("numero", siguienteNumero(db, "sacos", ventaId))
            put("peso", peso.toPlainString())
        })
    }

    fun editarSaco(ventaId: Long, numero: Int, peso: BigDecimal) {
        writableDatabase.update("sacos", ContentValues().apply { put("peso", peso.toPlainString()) },
            "venta_id = ? AND numero = ?", arrayOf(ventaId.toString(), numero.toString()))
    }

    fun eliminarSaco(ventaId: Long, numero: Int) = eliminarYRenumerar("sacos", ventaId, numero)

    // ---------- Muestras ----------

    fun agregarMuestra(ventaId: Long, peso: BigDecimal, castigados: BigDecimal) {
        val db = writableDatabase
        db.insertOrThrow("muestras", null, ContentValues().apply {
            put("venta_id", ventaId)
            put("numero", siguienteNumero(db, "muestras", ventaId))
            put("peso", peso.toPlainString())
            put("castigados", castigados.toPlainString())
        })
    }

    fun editarMuestra(ventaId: Long, numero: Int, peso: BigDecimal, castigados: BigDecimal) {
        writableDatabase.update("muestras", ContentValues().apply {
            put("peso", peso.toPlainString())
            put("castigados", castigados.toPlainString())
        }, "venta_id = ? AND numero = ?", arrayOf(ventaId.toString(), numero.toString()))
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
        db.beginTransaction()
        try {
            db.delete(tabla, "venta_id = ? AND numero = ?", arrayOf(ventaId.toString(), numero.toString()))
            db.execSQL("UPDATE $tabla SET numero = numero - 1 WHERE venta_id = ? AND numero > ?", arrayOf<Any>(ventaId, numero))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
