package com.calculosventas.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

/**
 * Prueba el esquema v5 y las migraciones v2 → v3 → v4 → v5 con SQLite real (sqlite-jdbc), sin emulador.
 * Como en VentasDb, las migraciones corren con las llaves foráneas apagadas y después se encienden.
 */
class EsquemaTest {

    private fun conexion(): Connection = DriverManager.getConnection("jdbc:sqlite::memory:")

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
    private fun Connection.llavesOn() {
        exec("PRAGMA foreign_keys = ON")
        assertTrue("Llaves foráneas rotas", filas("PRAGMA foreign_key_check").isEmpty())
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

    /** De la versión 2 a la 6, como lo hace VentasDb.onUpgrade. */
    private fun Connection.migrarTodo() {
        migrarHastaV4()
        Esquema.MIGRAR_V4_A_V5.forEach { exec(it) }
        Esquema.MIGRAR_V5_A_V6.forEach { exec(it) }
        llavesOn()
    }

    private fun Connection.migrarHastaV4() {
        Esquema.MIGRAR_V2_A_V3.forEach { exec(it) }
        Esquema.MIGRAR_V3_A_V4.forEach { exec(it) }
    }

    private fun Connection.reglasDe(tabla: String, columna: String, id: Int): List<String?> =
        filas("SELECT r.clave FROM $tabla t JOIN reglas r ON r.id = t.regla_id WHERE t.$columna = $id ORDER BY r.id").map { it[0] }

    @Test fun instalacionNuevaCreaCatalogoYReglas() {
        conexion().use { c ->
            Esquema.CREAR.forEach { c.exec(it) }
            c.llavesOn()
            assertEquals("11", c.uno("SELECT COUNT(*) FROM reglas"))
            assertEquals(listOf("Tiquisque", "Ayote", "Camote", "Ñame"), c.filas("SELECT nombre FROM cultivos ORDER BY id").map { it[0] })
            assertEquals(listOf("saco", "kilo", "quintal", "kilos_quintal", "millar"), c.reglasDe("reglas_cultivos", "cultivo_id", 1))
            assertEquals(listOf("caja", "no_aplica", "kilo", "kilo_entero"), c.reglasDe("reglas_cultivos", "cultivo_id", 2))
            assertEquals(listOf("caja", "muestras", "kilo", "kilo_entero"), c.reglasDe("reglas_cultivos", "cultivo_id", 3))
            assertEquals(listOf("saco", "muestras", "kilo", "kilo_entero"), c.reglasDe("reglas_cultivos", "cultivo_id", 4))
            assertTrue(c.uno("SELECT descripcion FROM cultivos WHERE nombre = 'Tiquisque'")!!.contains("castiga unos kilos por cada quintal"))
            assertTrue(c.filas("PRAGMA table_info(resultados_venta)").map { it[1] }.contains("total"))
            assertEquals(listOf("recurso:cultivo_name", "1"), c.filas("SELECT foto, activo FROM cultivos WHERE nombre = 'Ñame'")[0])
            assertTrue(c.uno("SELECT descripcion FROM cultivos WHERE nombre = 'Ayote'")!!.contains("no lleva castigo"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM seguridad"))
        }
    }

    @Test fun migracionConservaLasVentas() {
        conexion().use { c ->
            c.crearV2(); c.migrarTodo()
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
            // Las tablas temporales y viejas ya no existen.
            assertEquals("0", c.uno("""SELECT COUNT(*) FROM sqlite_master WHERE name IN
                ('sacos', 'ventas_v3', 'muestras_v3', 'castigos_v3', 'resultados_v3', 'cultivos_v4')"""))
        }
    }

    @Test fun migracionV4PasaLasReglasATablas() {
        conexion().use { c ->
            c.crearV2(); c.migrarTodo()
            // Los cultivos ya no tienen las reglas en columnas.
            val columnas = c.filas("PRAGMA table_info(cultivos)").map { it[1] }
            assertEquals(listOf("id", "nombre", "descripcion", "foto", "activo"), columnas)
            // Cada venta recibió la copia de las reglas de su cultivo (en la v5, «Ingreso exacto»; en la v6, las
            // ventas sin calcular de cultivos por kilo pasan a «Kilos totales al kilo entero»).
            assertEquals(listOf("saco", "muestras", "kilo", "exacto"), c.reglasDe("reglas_venta", "venta_id", 1))
            assertEquals(listOf("saco", "acordado", "kilo", "quintal", "exacto"), c.reglasDe("reglas_venta", "venta_id", 2))
            assertEquals(listOf("caja", "no_aplica", "kilo", "kilo_entero"), c.reglasDe("reglas_venta", "venta_id", 3))
            assertEquals("22", c.uno("SELECT COUNT(*) FROM reglas_venta")) // ñame 4 + tiquisque 5 + ayote 4 + tiquisque 5 + camote 4
            assertEquals("recurso:cultivo_tiquisque", c.uno("SELECT foto FROM cultivos WHERE id = 1"))
            // Las referencias de las tablas hijas apuntan a la tabla definitiva.
            assertFalse(c.uno("SELECT sql FROM sqlite_master WHERE name = 'ventas'")!!.contains("cultivos_v4"))
            assertFalse(c.uno("SELECT sql FROM sqlite_master WHERE name = 'bultos'")!!.contains("ventas_v3"))
        }
    }

    @Test fun vistaCalculaElRedondeo() {
        conexion().use { c ->
            c.crearV2(); c.migrarTodo()
            assertEquals(
                listOf(listOf("1", "62", "0.38"), listOf("2", "61", "-0.4"), listOf("1", "24", "0.5")),
                c.filas("SELECT numero, redondeo, diferencia FROM v_bultos WHERE venta_id IN (1, 3) ORDER BY venta_id, numero"),
            )
            assertEquals("30", c.uno("SELECT redondeo FROM v_bultos WHERE venta_id = 5")) // 30.49 baja
        }
    }

    @Test fun borrarUnaVentaBorraTodoLoSuyo() {
        conexion().use { c ->
            c.crearV2(); c.migrarTodo()
            c.exec("""INSERT INTO resultados_venta (venta_id, precio_kilo, kilos_netos, porcentaje_castigo, kilos_descontados,
                      kilos_totales, total, ingreso, fecha_calculo)
                      VALUES (1, '800', '146', '9.85', '14.38', '131.61', '105290.15', '105290.15', '2026-11-29T10:00')""")
            c.exec("DELETE FROM ventas WHERE id = 1")
            c.exec("DELETE FROM ventas WHERE id = 2")
            assertEquals("0", c.uno("SELECT COUNT(*) FROM bultos WHERE venta_id IN (1, 2)"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM muestras WHERE venta_id = 1"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM resultados_venta WHERE venta_id = 1"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM castigos_acordados WHERE venta_id = 2"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM reglas_venta WHERE venta_id IN (1, 2)"))
        }
    }

    @Test fun reglasDeLaBaseDeDatos() {
        conexion().use { c ->
            c.crearV2(); c.migrarTodo()
            c.falla("INSERT INTO bultos (venta_id, numero, peso_real) VALUES (3, 2, '0')")
            c.falla("INSERT INTO muestras (venta_id, numero, peso_real, kilos_castigados) VALUES (5, 2, '20', '21')")
            c.falla("INSERT INTO castigos_acordados (venta_id, porcentaje) VALUES (3, '101')")
            c.falla("INSERT INTO castigos_quintal (venta_id, kilos_por_quintal) VALUES (3, '46')")
            c.falla("INSERT INTO castigos_quintal (venta_id, kilos_por_quintal) VALUES (3, '-1')")
            c.exec("INSERT INTO castigos_quintal (venta_id, kilos_por_quintal) VALUES (3, '45.99')")
            c.falla("INSERT INTO ventas (cultivo_id, categoria, fecha) VALUES (1, 'Cuarta', '2026-11-29')")
            c.falla("INSERT INTO ventas (cultivo_id, fecha, unidad_precio) VALUES (1, '2026-11-29', 'arroba')")
            c.falla("INSERT INTO bultos (venta_id, numero, peso_real) VALUES (99, 1, '20')") // venta inexistente
            c.falla("INSERT INTO ventas (cultivo_id, fecha) VALUES (99, '2026-11-30')") // cultivo inexistente
            // Las ventas nuevas siguen la numeración de las migradas.
            c.exec("INSERT INTO ventas (cultivo_id, fecha) VALUES (4, '2026-11-30')")
            assertEquals("6", c.uno("SELECT MAX(id) FROM ventas"))
        }
    }

    @Test fun unaReglaPorGrupoExclusivo() {
        conexion().use { c ->
            Esquema.CREAR.forEach { c.exec(it) }
            c.llavesOn()
            c.falla("INSERT INTO reglas_cultivos VALUES (4, 2, 'bulto')")    // ñame ya tiene saco: no puede tener caja
            c.falla("INSERT INTO reglas_cultivos VALUES (4, 4, 'castigo')")  // ni dos castigos
            c.falla("INSERT INTO reglas_cultivos VALUES (4, 2, 'precio')")   // el grupo debe coincidir con el catálogo
            c.exec("INSERT INTO reglas_cultivos VALUES (4, 7, 'precio')")    // precio: puede tener kilo y quintal
            c.falla("INSERT INTO reglas_cultivos VALUES (4, 10, 'ingreso')")  // ni dos reglas de ingreso
            c.falla("INSERT INTO reglas (id, grupo, clave, nombre) VALUES (12, 'medida', 'arroba', 'Arroba')")
            c.falla("INSERT INTO seguridad VALUES (2, 'h', 's', '¿?', 'h', 's', 0, NULL)") // una sola fila
            c.falla("INSERT INTO cultivos (nombre) VALUES ('Ñame')")         // nombre único
            // Borrar un cultivo borra sus reglas asignadas.
            c.exec("INSERT INTO cultivos (nombre) VALUES ('Yuca')")
            c.exec("INSERT INTO reglas_cultivos SELECT id, 2, 'bulto' FROM cultivos WHERE nombre = 'Yuca'")
            c.exec("DELETE FROM cultivos WHERE nombre = 'Yuca'")
            assertEquals("18", c.uno("SELECT COUNT(*) FROM reglas_cultivos")) // 17 iniciales + el quintal del ñame
        }
    }

    @Test fun migracionV5PasaElTiquisqueAKilosPorQuintal() {
        conexion().use { c ->
            c.crearV2(); c.migrarHastaV4()
            // En la v4, una venta calculada de tiquisque con % acordado y su registro histórico.
            c.exec("""INSERT INTO resultados_venta VALUES (2, '2173.91', '92', '5', '4.6', '87.4', '190000', '2026-11-29T10:00')""")
            Esquema.MIGRAR_V4_A_V5.forEach { c.exec(it) }
            c.llavesOn()
            assertEquals("10", c.uno("SELECT COUNT(*) FROM reglas"))
            // El cultivo pasa a kilos por quintal e ingreso bajado al millar, con la descripción nueva.
            assertEquals(listOf("saco", "kilo", "quintal", "kilos_quintal", "millar"), c.reglasDe("reglas_cultivos", "cultivo_id", 1))
            assertTrue(c.uno("SELECT descripcion FROM cultivos WHERE id = 1")!!.contains("castiga unos kilos por cada quintal"))
            // Los demás cultivos reciben «Ingreso exacto».
            assertEquals(listOf("saco", "muestras", "kilo", "exacto"), c.reglasDe("reglas_cultivos", "cultivo_id", 4))
            // Sus ventas anteriores conservan el % acordado y su monto (RN-15).
            assertEquals(listOf("saco", "acordado", "kilo", "quintal", "exacto"), c.reglasDe("reglas_venta", "venta_id", 2))
            assertEquals(listOf(listOf("190000", "190000")), c.filas("SELECT total, ingreso FROM resultados_venta WHERE venta_id = 2"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM castigos_quintal"))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM sqlite_master WHERE name = 'reglas_v5'"))
            assertFalse(c.uno("SELECT sql FROM sqlite_master WHERE name = 'reglas_cultivos'")!!.contains("reglas_v5"))
            // Una venta nueva puede guardar su castigo por quintal.
            c.exec("INSERT INTO ventas (id, cultivo_id, fecha) VALUES (10, 1, '2026-12-06')")
            c.exec("INSERT INTO castigos_quintal VALUES (10, '5')")
        }
    }

    @Test fun migracionV5RespetaReglasCambiadasPorElProductor() {
        conexion().use { c ->
            c.crearV2(); c.migrarHastaV4()
            // El productor ya había cambiado el tiquisque a castigo por muestras y le había escrito su descripción.
            c.exec("UPDATE reglas_cultivos SET regla_id = 3 WHERE cultivo_id = 1 AND grupo = 'castigo'")
            c.exec("UPDATE cultivos SET descripcion = 'Mi tiquisque' WHERE id = 1")
            // Un cultivo propio con % acordado no se toca.
            c.exec("INSERT INTO cultivos (id, nombre, activo) VALUES (5, 'Yuca', 1)")
            c.exec("INSERT INTO reglas_cultivos VALUES (5, 1, 'bulto'), (5, 4, 'castigo'), (5, 6, 'precio')")
            Esquema.MIGRAR_V4_A_V5.forEach { c.exec(it) }
            c.llavesOn()
            assertEquals(listOf("saco", "muestras", "kilo", "quintal", "exacto"), c.reglasDe("reglas_cultivos", "cultivo_id", 1))
            assertEquals("Mi tiquisque", c.uno("SELECT descripcion FROM cultivos WHERE id = 1"))
            assertEquals(listOf("saco", "acordado", "kilo", "exacto"), c.reglasDe("reglas_cultivos", "cultivo_id", 5))
        }
    }

    /**
     * Versión 5 → 6 (RN-26): la venta 17 ya calculada (1 779.04 kg) conserva «Ingreso exacto»; la venta en curso
     * del mismo día y los cultivos por kilo pasan a kilos enteros; el tiquisque y un cultivo propio al millar no cambian.
     */
    @Test fun migracionV6KilosEnterosSoloParaLoNuevo() {
        conexion().use { c ->
            c.crearV2(); c.migrarHastaV4()
            Esquema.MIGRAR_V4_A_V5.forEach { c.exec(it) }
            c.exec("INSERT INTO cultivos (id, nombre, activo) VALUES (5, 'Yuca', 1)")
            c.exec("INSERT INTO reglas_cultivos VALUES (5, 2, 'bulto'), (5, 4, 'castigo'), (5, 6, 'precio'), (5, 10, 'ingreso')")
            c.exec("INSERT INTO ventas (id, cultivo_id, fecha, calculada) VALUES (17, 4, '2026-12-10', 1), (18, 4, '2026-12-10', 0)")
            c.exec("INSERT INTO reglas_venta SELECT v.id, rc.regla_id, rc.grupo FROM ventas v JOIN reglas_cultivos rc ON rc.cultivo_id = v.cultivo_id WHERE v.id IN (17, 18)")
            c.exec("""INSERT INTO resultados_venta (venta_id, precio_kilo, kilos_netos, porcentaje_castigo, kilos_descontados,
                      kilos_totales, total, ingreso, fecha_calculo)
                      VALUES (17, '800', '1866', '4.66', '86.9556', '1779.0444', '1423235.52', '1423235.52', '2026-12-10T10:00')""")
            Esquema.MIGRAR_V5_A_V6.forEach { c.exec(it) }
            c.llavesOn()
            assertEquals("kilo_entero", c.uno("SELECT clave FROM reglas WHERE id = 11"))
            assertEquals(listOf("saco", "muestras", "kilo", "kilo_entero"), c.reglasDe("reglas_cultivos", "cultivo_id", 4))
            assertEquals(listOf("caja", "muestras", "kilo", "kilo_entero"), c.reglasDe("reglas_cultivos", "cultivo_id", 3))
            assertEquals(listOf("caja", "no_aplica", "kilo", "kilo_entero"), c.reglasDe("reglas_cultivos", "cultivo_id", 2))
            assertEquals(listOf("saco", "kilo", "quintal", "kilos_quintal", "millar"), c.reglasDe("reglas_cultivos", "cultivo_id", 1))
            assertEquals(listOf("caja", "acordado", "kilo", "millar"), c.reglasDe("reglas_cultivos", "cultivo_id", 5))
            // La venta calculada conserva su regla y su monto; la que está en curso pasa a kilos enteros.
            assertEquals(listOf("saco", "muestras", "kilo", "exacto"), c.reglasDe("reglas_venta", "venta_id", 17))
            assertEquals("1423235.52", c.uno("SELECT ingreso FROM resultados_venta WHERE venta_id = 17"))
            assertEquals(listOf("saco", "muestras", "kilo", "kilo_entero"), c.reglasDe("reglas_venta", "venta_id", 18))
            // Las ventas de tiquisque (por quintal) siguen con su regla.
            assertEquals(listOf("saco", "acordado", "kilo", "quintal", "exacto"), c.reglasDe("reglas_venta", "venta_id", 2))
            // Una sola regla de ingreso por cultivo y por venta.
            assertEquals("0", c.uno("SELECT COUNT(*) FROM (SELECT venta_id FROM reglas_venta WHERE grupo = 'ingreso' GROUP BY venta_id HAVING COUNT(*) > 1)"))
        }
    }

    /** RF-58: una venta de ñame negociada al 6 % cambia su castigo sin tocar el cultivo. */
    @Test fun cambiarFormaDeCastigoDeUnaVenta() {
        conexion().use { c ->
            Esquema.CREAR.forEach { c.exec(it) }
            c.llavesOn()
            val name = c.uno("SELECT id FROM cultivos WHERE nombre = 'Ñame'")!!.toInt()
            c.exec("INSERT INTO ventas (id, cultivo_id, fecha, calculada) VALUES (1, $name, '2026-12-07', 1)")
            c.exec("INSERT INTO reglas_venta (venta_id, regla_id, grupo) SELECT 1, regla_id, grupo FROM reglas_cultivos WHERE cultivo_id = $name")
            c.exec("INSERT INTO bultos (venta_id, numero, peso_real) VALUES (1, 1, '52.30')")
            c.exec("INSERT INTO muestras (venta_id, numero, peso_real, kilos_castigados) VALUES (1, 1, '23.34', '2.3')")
            fun cambiar(clave: String) {
                c.prepareStatement(Esquema.CAMBIAR_CASTIGO_VENTA).use { it.setString(1, clave); it.setLong(2, 1); it.executeUpdate() }
                Esquema.BORRAR_DATOS_CASTIGO.forEach { sql -> c.prepareStatement(sql).use { it.setLong(1, 1); it.executeUpdate() } }
            }
            cambiar("acordado")
            c.exec("INSERT INTO castigos_acordados (venta_id, porcentaje) VALUES (1, '6')")
            assertEquals(listOf("saco", "acordado", "kilo", "kilo_entero"), c.reglasDe("reglas_venta", "venta_id", 1))
            assertEquals(listOf("saco", "muestras", "kilo", "kilo_entero"), c.reglasDe("reglas_cultivos", "cultivo_id", name))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM muestras WHERE venta_id = 1"))
            assertEquals("1", c.uno("SELECT COUNT(*) FROM bultos WHERE venta_id = 1"))
            assertEquals("0", c.uno("SELECT calculada FROM ventas WHERE id = 1"))
            cambiar("kilos_quintal")
            assertEquals(listOf("saco", "kilo", "kilos_quintal", "kilo_entero"), c.reglasDe("reglas_venta", "venta_id", 1))
            assertEquals("0", c.uno("SELECT COUNT(*) FROM castigos_acordados WHERE venta_id = 1"))
            // Una clave que no es de castigo no se puede poner (queda NULL y la llave lo rechaza).
            c.falla("UPDATE reglas_venta SET regla_id = (SELECT id FROM reglas WHERE grupo = 'castigo' AND clave = 'kilo') WHERE venta_id = 1 AND grupo = 'castigo'")
            c.llavesOn()
        }
    }
}
