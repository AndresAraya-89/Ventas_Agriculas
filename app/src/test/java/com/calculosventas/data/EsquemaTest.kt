package com.calculosventas.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

/** Prueba el esquema v3 y la migración v2 → v3 con SQLite real (sqlite-jdbc), sin emulador. */
class EsquemaTest {

    private fun conexion(): Connection = DriverManager.getConnection("jdbc:sqlite::memory:").apply {
        createStatement().execute("PRAGMA foreign_keys = ON")
    }

    private fun Connection.exec(sql: String) = createStatement().use { it.execute(sql) }
    private fun Connection.uno(sql: String): String? = createStatement().use { st ->
        st.executeQuery(sql).use { rs -> if (rs.next()) rs.getString(1) else null }
    }
    private fun Connection.filas(sql: String): List<List<String?>> = createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            val n = rs.metaData.columnCount
            buildList { while (rs.next()) add((1..n).map { rs.getString(it) }) }
        }
    }
    private fun Connection.falla(sql: String) {
        try { exec(sql); fail("Debió fallar: $sql") } catch (_: SQLException) { }
    }

    /** Esquema v2 tal como lo creaba la versión anterior de VentasDb. */
    private fun Connection.crearV2() {
        exec("""CREATE TABLE ventas (id INTEGER PRIMARY KEY AUTOINCREMENT, cultivo TEXT NOT NULL, fecha TEXT NOT NULL,
                precio TEXT NOT NULL DEFAULT '0', calculada INTEGER NOT NULL DEFAULT 0, precio_quintal TEXT,
                castigo_acordado TEXT, categoria TEXT NOT NULL DEFAULT 'Primera')""")
        exec("""CREATE TABLE sacos (id INTEGER PRIMARY KEY AUTOINCREMENT,
                venta_id INTEGER NOT NULL REFERENCES ventas(id) ON DELETE CASCADE, numero INTEGER NOT NULL, peso TEXT NOT NULL)""")
        exec("""CREATE TABLE muestras (id INTEGER PRIMARY KEY AUTOINCREMENT,
                venta_id INTEGER NOT NULL REFERENCES ventas(id) ON DELETE CASCADE, numero INTEGER NOT NULL,
                peso TEXT NOT NULL, castigados TEXT NOT NULL)""")
        exec("CREATE INDEX idx_sacos_venta ON sacos(venta_id)")
        exec("CREATE INDEX idx_muestras_venta ON muestras(venta_id)")
        // 1 ñame calculado · 2 tiquisque por quintal · 3 ayote en curso · 4 tiquisque por kilo · 5 camote de segunda
        exec("""INSERT INTO ventas (id, cultivo, fecha, precio, calculada, precio_quintal, castigo_acordado, categoria) VALUES
                (1, 'Ñame', '2026-11-28', '800', 1, NULL, NULL, 'Primera'),
                (2, 'Tiquisque', '2026-11-28', '0', 1, '100000', '5', 'Segunda'),
                (3, 'Ayote', '2026-11-29', '0', 0, NULL, NULL, 'Primera'),
                (4, 'Tiquisque', '2026-11-29', '2000', 1, NULL, '0', 'Primera'),
                (5, 'Camote', '2026-11-29', '700', 0, NULL, NULL, 'Segunda')""")
        exec("""INSERT INTO sacos (venta_id, numero, peso) VALUES
                (1, 1, '61.62'), (1, 2, '61.40'), (2, 1, '46.00'), (2, 2, '46.00'), (3, 1, '23.50'), (5, 1, '30.49')""")
        exec("INSERT INTO muestras (venta_id, numero, peso, castigados) VALUES (1, 1, '23.34', '2.3'), (5, 1, '20', '1')")
    }

    private fun Connection.migrar() = Esquema.MIGRAR_V2_A_V3.forEach { exec(it) }

    @Test fun instalacionNuevaCreaElCatalogo() {
        conexion().use { c ->
            Esquema.CREAR.forEach { c.exec(it) }
            assertEquals(
                listOf(listOf("Tiquisque", "saco", "acordado", "1"), listOf("Ayote", "caja", "no_aplica", "0"),
                       listOf("Camote", "caja", "muestras", "0"), listOf("Ñame", "saco", "muestras", "0")),
                c.filas("SELECT nombre, bulto, tipo_castigo, permite_quintal FROM cultivos ORDER BY id"),
            )
        }
    }

    @Test fun migracionConservaLasVentas() {
        conexion().use { c ->
            c.crearV2(); c.migrar()
            assertEquals("5", c.uno("SELECT COUNT(*) FROM ventas"))
            assertEquals("6", c.uno("SELECT COUNT(*) FROM bultos"))
            assertEquals("2", c.uno("SELECT COUNT(*) FROM muestras"))
            assertEquals(
                listOf(
                    listOf("1", "Ñame", "Primera", "kilo", "800", "1"),
                    listOf("2", "Tiquisque", "Segunda", "quintal", "100000", "1"),
                    listOf("3", "Ayote", "Primera", "kilo", "0", "0"),
                    listOf("4", "Tiquisque", "Primera", "kilo", "2000", "1"),
                    listOf("5", "Camote", "Segunda", "kilo", "700", "0"),
                ),
                c.filas("""SELECT v.id, c.nombre, v.categoria, v.unidad_precio, v.precio, v.calculada
                           FROM ventas v JOIN cultivos c ON c.id = v.cultivo_id ORDER BY v.id"""),
            )
            // El castigo acordado queda solo para el tiquisque (incluido el 0 %).
            assertEquals(listOf(listOf("2", "5"), listOf("4", "0")),
                c.filas("SELECT venta_id, porcentaje FROM castigos_acordados ORDER BY venta_id"))
            assertEquals(listOf("23.34", "2.3"), c.filas("SELECT peso_real, kilos_castigados FROM muestras WHERE venta_id = 1")[0])
            // Las tablas viejas ya no existen y no quedan referencias rotas.
            assertEquals("0", c.uno("SELECT COUNT(*) FROM sqlite_master WHERE name IN ('sacos', 'ventas_v3', 'muestras_v3', 'castigos_v3', 'resultados_v3')"))
            assertTrue(c.filas("PRAGMA foreign_key_check").isEmpty())
        }
    }

    @Test fun vistaCalculaElRedondeo() {
        conexion().use { c ->
            c.crearV2(); c.migrar()
            assertEquals(
                listOf(listOf("1", "62", "0.38"), listOf("2", "61", "-0.4"), listOf("1", "24", "0.5")),
                c.filas("SELECT numero, redondeo, diferencia FROM v_bultos WHERE venta_id IN (1, 3) ORDER BY venta_id, numero"),
            )
            assertEquals("30", c.uno("SELECT redondeo FROM v_bultos WHERE venta_id = 5")) // 30.49 baja
        }
    }

    @Test fun borrarUnaVentaBorraTodoLoSuyo() {
        conexion().use { c ->
            c.crearV2(); c.migrar()
            c.exec("INSERT INTO resultados_venta VALUES (1, '800', '146', '9.85', '14.38', '131.61', '105290.15', '2026-11-29T10:00')")
            c.exec("DELETE FROM ventas WHERE id = 1")
            c.exec("DELETE FROM ventas WHERE id = 2")
            assertEquals("0", c.uno("SELECT COUNT(*) FROM bultos WHERE venta_id IN (1, 2)"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM muestras WHERE venta_id = 1"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM resultados_venta WHERE venta_id = 1"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM castigos_acordados WHERE venta_id = 2"))
        }
    }

    @Test fun reglasDeLaBaseDeDatos() {
        conexion().use { c ->
            c.crearV2(); c.migrar()
            c.falla("INSERT INTO bultos (venta_id, numero, peso_real) VALUES (3, 2, '0')")
            c.falla("INSERT INTO muestras (venta_id, numero, peso_real, kilos_castigados) VALUES (5, 2, '20', '21')")
            c.falla("INSERT INTO castigos_acordados (venta_id, porcentaje) VALUES (3, '101')")
            c.falla("INSERT INTO ventas (cultivo_id, categoria, fecha) VALUES (1, 'Cuarta', '2026-11-29')")
            c.falla("INSERT INTO ventas (cultivo_id, fecha, unidad_precio) VALUES (1, '2026-11-29', 'arroba')")
            c.falla("INSERT INTO bultos (venta_id, numero, peso_real) VALUES (99, 1, '20')") // venta inexistente
            // Las ventas nuevas siguen la numeración de las migradas.
            c.exec("INSERT INTO ventas (cultivo_id, fecha) VALUES (4, '2026-11-30')")
            assertEquals("6", c.uno("SELECT MAX(id) FROM ventas"))
            assertFalse(c.uno("SELECT sql FROM sqlite_master WHERE name = 'bultos'")!!.contains("ventas_v3"))
        }
    }
}
