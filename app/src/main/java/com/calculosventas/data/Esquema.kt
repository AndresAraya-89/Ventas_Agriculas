package com.calculosventas.data

/**
 * Esquema de la base de datos local ventas.db.
 *
 * Versión 6 = modelo relacional normalizado de la ERS 1.5 (Apéndice C) con la regla «Kilos totales al kilo entero» (ERS 2.0):
 * cultivos, reglas, reglas_cultivos, ventas, reglas_venta, castigos_acordados, castigos_quintal, bultos,
 * muestras, resultados_venta, seguridad y la vista v_bultos.
 * Los números se guardan como TEXT para conservar el valor exacto (BigDecimal).
 *
 * Las migraciones reconstruyen tablas (crear nueva, copiar, borrar vieja, renombrar), por eso se
 * ejecutan con las llaves foráneas apagadas; VentasDb las enciende en onOpen y revisa al final con
 * PRAGMA foreign_key_check. Las tablas hijas se crean apuntando al nombre final de la tabla padre.
 *
 * Las sentencias están separadas en listas para poder probar la migración fuera de Android.
 */
object Esquema {
    const val VERSION = 6

    /**
     * Cambia la forma de castigo de UNA venta (RF-58, RN-23): solo su copia de reglas, nunca las del
     * cultivo. Parámetros: clave de la regla de castigo nueva e id de la venta. La llave foránea
     * compuesta (regla_id, grupo) impide poner una regla que no sea del grupo castigo.
     */
    const val CAMBIAR_CASTIGO_VENTA = """
UPDATE reglas_venta SET regla_id = (SELECT id FROM reglas WHERE grupo = 'castigo' AND clave = ?)
WHERE venta_id = ? AND grupo = 'castigo'"""

    /** Al cambiar la forma de castigo se borran los datos de la anterior (parámetro: id de la venta). */
    val BORRAR_DATOS_CASTIGO = listOf(
        "DELETE FROM muestras WHERE venta_id = ?",
        "DELETE FROM castigos_acordados WHERE venta_id = ?",
        "DELETE FROM castigos_quintal WHERE venta_id = ?",
        "UPDATE ventas SET calculada = 0 WHERE id = ?",
    )

    // ---------- Catálogo de cultivos y reglas (ERS 1.5) ----------

    private fun tablaCultivos(nombre: String) = """
CREATE TABLE $nombre (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL UNIQUE,
    descripcion TEXT,
    foto TEXT,
    activo INTEGER NOT NULL DEFAULT 1 CHECK (activo IN (0, 1))
)"""

    private fun tablaReglas(nombre: String, grupos: String) = """
CREATE TABLE $nombre (
    id INTEGER PRIMARY KEY,
    grupo TEXT NOT NULL CHECK (grupo IN ($grupos)),
    clave TEXT NOT NULL UNIQUE,
    nombre TEXT NOT NULL,
    UNIQUE (id, grupo)
)"""

    private val TABLA_REGLAS = tablaReglas("reglas", "'bulto', 'castigo', 'precio', 'ingreso'")
    /** Tabla reglas de la versión 4 (sin el grupo ingreso), para migrar desde la versión 3. */
    private val TABLA_REGLAS_V4 = tablaReglas("reglas", "'bulto', 'castigo', 'precio'")

    /** Catálogo fijo de 7 reglas de la versión 4 (RN-17): la clave une cada regla con su cálculo en el módulo core. */
    private const val SEMBRAR_REGLAS_V4 = """
INSERT INTO reglas (id, grupo, clave, nombre) VALUES
    (1, 'bulto', 'saco', 'Saco'),
    (2, 'bulto', 'caja', 'Caja'),
    (3, 'castigo', 'muestras', 'Castigo por muestras'),
    (4, 'castigo', 'acordado', '% de castigo acordado'),
    (5, 'castigo', 'no_aplica', 'Sin castigo'),
    (6, 'precio', 'kilo', 'Precio por kilo'),
    (7, 'precio', 'quintal', 'Precio por quintal (46 kg)')"""

    /** Reglas que agrega la versión 5 (ERS 1.5): castigo por quintal y el grupo ingreso. */
    private const val SEMBRAR_REGLAS_V5 = """
INSERT INTO reglas (id, grupo, clave, nombre) VALUES
    (8, 'castigo', 'kilos_quintal', 'Castigo en kilos por quintal'),
    (9, 'ingreso', 'exacto', 'Ingreso exacto'),
    (10, 'ingreso', 'millar', 'Ingreso bajado al millar')"""

    /** Regla que agrega la versión 6 (ERS 2.0, RN-26): los kilos totales se pagan en kilos enteros. */
    private const val SEMBRAR_REGLAS_V6 =
        "INSERT INTO reglas (id, grupo, clave, nombre) VALUES (11, 'ingreso', 'kilo_entero', 'Kilos totales al kilo entero')"

    /** Tabla puente con el grupo repetido: la llave compuesta impide que no coincida con el catálogo. */
    private fun tablaReglasDe(nombre: String, columna: String, padre: String) = """
CREATE TABLE $nombre (
    $columna INTEGER NOT NULL REFERENCES $padre(id) ON DELETE CASCADE,
    regla_id INTEGER NOT NULL,
    grupo TEXT NOT NULL,
    PRIMARY KEY ($columna, regla_id),
    FOREIGN KEY (regla_id, grupo) REFERENCES reglas(id, grupo)
)"""

    private fun indicesReglas(grupos: String) = listOf(
        "CREATE UNIQUE INDEX ux_reglas_cultivos_grupo ON reglas_cultivos(cultivo_id, grupo) WHERE grupo IN ($grupos)",
        "CREATE UNIQUE INDEX ux_reglas_venta_grupo ON reglas_venta(venta_id, grupo) WHERE grupo IN ($grupos)",
    )

    /** Una sola regla de bulto, una de castigo y una de ingreso por cultivo y por venta (RN-14). */
    private val INDICES_REGLAS = indicesReglas("'bulto', 'castigo', 'ingreso'")
    private val INDICES_REGLAS_V4 = indicesReglas("'bulto', 'castigo'")

    private const val TABLA_SEGURIDAD = """
CREATE TABLE seguridad (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    pin_hash TEXT NOT NULL,
    pin_sal TEXT NOT NULL,
    pregunta TEXT NOT NULL,
    respuesta_hash TEXT NOT NULL,
    respuesta_sal TEXT NOT NULL,
    intentos_fallidos INTEGER NOT NULL DEFAULT 0,
    bloqueado_hasta TEXT
)"""

    private const val DESC_TIQUISQUE_V4 = "Se entrega en sacos. El comprador da el precio del quintal (46 kg) y un % de castigo."
    private const val DESC_TIQUISQUE =
        "Se entrega en sacos. El comprador da el precio del quintal (46 kg) y castiga unos kilos por cada quintal; el ingreso se baja al millar."

    /** Descripción y foto de los cuatro cultivos iniciales (las fotos vienen incluidas en la app). */
    private fun datosIniciales(descTiquisque: String) = listOf(
        Triple("Tiquisque", descTiquisque, "recurso:cultivo_tiquisque"),
        Triple("Ayote", "Se entrega en cajas y se selecciona a mano al pesarlo, por eso no lleva castigo.", "recurso:cultivo_ayote"),
        Triple("Camote", "Se entrega en cajas. El comprador castiga por muestras, igual que el ñame.", "recurso:cultivo_camote"),
        Triple("Ñame", "Se entrega en sacos. El comprador revisa muestras y castiga según lo que encuentra.", "recurso:cultivo_name"),
    )

    private fun completarIniciales(descTiquisque: String) = datosIniciales(descTiquisque).map { (nombre, desc, foto) ->
        "UPDATE cultivos SET descripcion = COALESCE(descripcion, '$desc'), foto = COALESCE(foto, '$foto') WHERE nombre = '$nombre'"
    }

    // ---------- Ventas ----------

    private fun tablaVentas(nombre: String) = """
CREATE TABLE $nombre (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    cultivo_id INTEGER NOT NULL REFERENCES cultivos(id),
    categoria TEXT NOT NULL DEFAULT 'Primera' CHECK (categoria IN ('Primera', 'Segunda', 'Tercera')),
    fecha TEXT NOT NULL,
    unidad_precio TEXT NOT NULL DEFAULT 'kilo' CHECK (unidad_precio IN ('kilo', 'quintal')),
    precio TEXT NOT NULL DEFAULT '0',
    calculada INTEGER NOT NULL DEFAULT 0 CHECK (calculada IN (0, 1))
)"""

    /** Castigo «Kilos por quintal»: 0 o más y menos de 46 kg por quintal (RN-20). */
    private const val TABLA_CASTIGOS_QUINTAL = """
CREATE TABLE castigos_quintal (
    venta_id INTEGER PRIMARY KEY REFERENCES ventas(id) ON DELETE CASCADE,
    kilos_por_quintal TEXT NOT NULL CHECK (CAST(kilos_por_quintal AS REAL) >= 0 AND CAST(kilos_por_quintal AS REAL) < 46)
)"""

    private fun tablaCastigos(nombre: String) = """
CREATE TABLE $nombre (
    venta_id INTEGER PRIMARY KEY REFERENCES ventas(id) ON DELETE CASCADE,
    porcentaje TEXT NOT NULL CHECK (CAST(porcentaje AS REAL) >= 0 AND CAST(porcentaje AS REAL) <= 100)
)"""

    private const val TABLA_BULTOS = """
CREATE TABLE bultos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    venta_id INTEGER NOT NULL REFERENCES ventas(id) ON DELETE CASCADE,
    numero INTEGER NOT NULL,
    peso_real TEXT NOT NULL CHECK (CAST(peso_real AS REAL) > 0)
)"""

    private fun tablaMuestras(nombre: String) = """
CREATE TABLE $nombre (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    venta_id INTEGER NOT NULL REFERENCES ventas(id) ON DELETE CASCADE,
    numero INTEGER NOT NULL,
    peso_real TEXT NOT NULL CHECK (CAST(peso_real AS REAL) > 0),
    kilos_castigados TEXT NOT NULL
        CHECK (CAST(kilos_castigados AS REAL) >= 0 AND CAST(kilos_castigados AS REAL) <= CAST(peso_real AS REAL))
)"""

    /** Registro histórico (RF-40). [conTotal] = versión 5: total exacto e ingreso según la regla de ingreso. */
    private fun tablaResultados(nombre: String, conTotal: Boolean = false) = """
CREATE TABLE $nombre (
    venta_id INTEGER PRIMARY KEY REFERENCES ventas(id) ON DELETE CASCADE,
    precio_kilo TEXT NOT NULL,
    kilos_netos TEXT NOT NULL,
    porcentaje_castigo TEXT NOT NULL,
    kilos_descontados TEXT NOT NULL,
    kilos_totales TEXT NOT NULL,${if (conTotal) "\n    total TEXT NOT NULL," else ""}
    ingreso TEXT NOT NULL,
    fecha_calculo TEXT NOT NULL
)"""

    private val INDICES_Y_VISTA = listOf(
        "CREATE INDEX idx_bultos_venta ON bultos(venta_id)",
        "CREATE INDEX idx_muestras_venta ON muestras(venta_id)",
        // El redondeo no se guarda (3FN): la vista lo calcula. SQLite redondea la mitad hacia arriba en positivos.
        """
CREATE VIEW v_bultos AS
SELECT venta_id, numero, peso_real,
       CAST(ROUND(CAST(peso_real AS REAL)) AS INTEGER) AS redondeo,
       ROUND(ROUND(CAST(peso_real AS REAL)) - CAST(peso_real AS REAL), 2) AS diferencia
FROM bultos""",
    )

    /** Instalación nueva: los cuatro cultivos iniciales con sus reglas (ERS, sección 2.1.1). */
    val CREAR: List<String> = listOf(
        tablaCultivos("cultivos"),
        TABLA_REGLAS, SEMBRAR_REGLAS_V4, SEMBRAR_REGLAS_V5, SEMBRAR_REGLAS_V6,
        "INSERT INTO cultivos (id, nombre) VALUES (1, 'Tiquisque'), (2, 'Ayote'), (3, 'Camote'), (4, 'Ñame')",
        tablaReglasDe("reglas_cultivos", "cultivo_id", "cultivos"),
        """
INSERT INTO reglas_cultivos (cultivo_id, regla_id, grupo) VALUES
    (1, 1, 'bulto'), (1, 8, 'castigo'), (1, 6, 'precio'), (1, 7, 'precio'), (1, 10, 'ingreso'),
    (2, 2, 'bulto'), (2, 5, 'castigo'), (2, 6, 'precio'), (2, 11, 'ingreso'),
    (3, 2, 'bulto'), (3, 3, 'castigo'), (3, 6, 'precio'), (3, 11, 'ingreso'),
    (4, 1, 'bulto'), (4, 3, 'castigo'), (4, 6, 'precio'), (4, 11, 'ingreso')""",
        tablaVentas("ventas"),
        tablaReglasDe("reglas_venta", "venta_id", "ventas"),
        tablaCastigos("castigos_acordados"),
        TABLA_CASTIGOS_QUINTAL,
        TABLA_BULTOS,
        tablaMuestras("muestras"),
        tablaResultados("resultados_venta", conTotal = true),
        TABLA_SEGURIDAD,
    ) + completarIniciales(DESC_TIQUISQUE) + INDICES_REGLAS + INDICES_Y_VISTA

    /** Versión 1 → 2: tiquisque por quintal, castigo acordado y categoría. */
    val MIGRAR_V1_A_V2 = listOf(
        "ALTER TABLE ventas ADD COLUMN precio_quintal TEXT",
        "ALTER TABLE ventas ADD COLUMN castigo_acordado TEXT",
        "ALTER TABLE ventas ADD COLUMN categoria TEXT NOT NULL DEFAULT 'Primera'",
    )

    /** Tabla cultivos tal como era en la versión 3 (con las reglas en columnas). */
    private const val CULTIVOS_V3 = """
CREATE TABLE cultivos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL UNIQUE,
    bulto TEXT NOT NULL CHECK (bulto IN ('saco', 'caja')),
    tipo_castigo TEXT NOT NULL CHECK (tipo_castigo IN ('muestras', 'acordado', 'no_aplica')),
    permite_quintal INTEGER NOT NULL DEFAULT 0 CHECK (permite_quintal IN (0, 1))
)"""

    /**
     * Versión 2 → 3: copia las ventas al modelo normalizado sin perder datos.
     * Los registros históricos de las ventas ya calculadas los llena VentasDb al final, con el módulo core.
     */
    val MIGRAR_V2_A_V3: List<String> = listOf(
        CULTIVOS_V3,
        "INSERT INTO cultivos (nombre, bulto, tipo_castigo, permite_quintal) VALUES ('Tiquisque', 'saco', 'acordado', 1)",
        "INSERT INTO cultivos (nombre, bulto, tipo_castigo, permite_quintal) VALUES ('Ayote', 'caja', 'no_aplica', 0)",
        "INSERT INTO cultivos (nombre, bulto, tipo_castigo, permite_quintal) VALUES ('Camote', 'caja', 'muestras', 0)",
        "INSERT INTO cultivos (nombre, bulto, tipo_castigo, permite_quintal) VALUES ('Ñame', 'saco', 'muestras', 0)",
        tablaVentas("ventas_v3"),
        """
INSERT INTO ventas_v3 (id, cultivo_id, categoria, fecha, unidad_precio, precio, calculada)
SELECT v.id, c.id,
       CASE WHEN v.categoria IN ('Primera', 'Segunda', 'Tercera') THEN v.categoria ELSE 'Primera' END,
       v.fecha,
       CASE WHEN v.precio_quintal IS NOT NULL AND c.permite_quintal = 1 THEN 'quintal' ELSE 'kilo' END,
       CASE WHEN v.precio_quintal IS NOT NULL AND c.permite_quintal = 1 THEN v.precio_quintal ELSE v.precio END,
       v.calculada
FROM ventas v JOIN cultivos c ON c.nombre = v.cultivo""",
        tablaCastigos("castigos_v3"),
        """
INSERT INTO castigos_v3 (venta_id, porcentaje)
SELECT v.id, v.castigo_acordado FROM ventas v JOIN cultivos c ON c.nombre = v.cultivo
WHERE v.castigo_acordado IS NOT NULL AND c.tipo_castigo = 'acordado'""",
        TABLA_BULTOS,
        "INSERT INTO bultos (venta_id, numero, peso_real) SELECT venta_id, numero, peso FROM sacos ORDER BY venta_id, numero",
        tablaMuestras("muestras_v3"),
        "INSERT INTO muestras_v3 (venta_id, numero, peso_real, kilos_castigados) SELECT venta_id, numero, peso, castigados FROM muestras ORDER BY venta_id, numero",
        tablaResultados("resultados_v3"),
        "DROP TABLE sacos",
        "DROP TABLE muestras",
        "DROP TABLE ventas",
        "ALTER TABLE ventas_v3 RENAME TO ventas",
        "ALTER TABLE castigos_v3 RENAME TO castigos_acordados",
        "ALTER TABLE muestras_v3 RENAME TO muestras",
        "ALTER TABLE resultados_v3 RENAME TO resultados_venta",
    ) + INDICES_Y_VISTA

    /**
     * Versión 3 → 4: las reglas pasan de columnas de cultivos a la tabla reglas_cultivos, cada venta
     * recibe la copia de las reglas de su cultivo y se agrega la tabla seguridad (PIN). Ningún monto cambia.
     */
    val MIGRAR_V3_A_V4: List<String> = listOf(
        TABLA_REGLAS_V4, SEMBRAR_REGLAS_V4,
        tablaReglasDe("reglas_cultivos", "cultivo_id", "cultivos"),
        """
INSERT INTO reglas_cultivos (cultivo_id, regla_id, grupo)
SELECT c.id, r.id, r.grupo FROM cultivos c JOIN reglas r ON r.grupo = 'bulto' AND r.clave = c.bulto
UNION ALL
SELECT c.id, r.id, r.grupo FROM cultivos c JOIN reglas r ON r.grupo = 'castigo' AND r.clave = c.tipo_castigo
UNION ALL
SELECT c.id, r.id, r.grupo FROM cultivos c JOIN reglas r ON r.clave = 'kilo'
UNION ALL
SELECT c.id, r.id, r.grupo FROM cultivos c JOIN reglas r ON r.clave = 'quintal' WHERE c.permite_quintal = 1""",
        tablaReglasDe("reglas_venta", "venta_id", "ventas"),
        """
INSERT INTO reglas_venta (venta_id, regla_id, grupo)
SELECT v.id, rc.regla_id, rc.grupo FROM ventas v JOIN reglas_cultivos rc ON rc.cultivo_id = v.cultivo_id""",
        tablaCultivos("cultivos_v4"),
        "INSERT INTO cultivos_v4 (id, nombre, activo) SELECT id, nombre, 1 FROM cultivos",
        "DROP TABLE cultivos",
        "ALTER TABLE cultivos_v4 RENAME TO cultivos",
        TABLA_SEGURIDAD,
    ) + completarIniciales(DESC_TIQUISQUE_V4) + INDICES_REGLAS_V4

    /**
     * Versión 4 → 5 (ERS 1.5, RF-57): castigo en kilos por quintal y regla de ingreso.
     * Todos los cultivos y ventas reciben «Ingreso exacto», así ningún monto guardado cambia. Si el
     * Tiquisque conserva el «% acordado» de la configuración inicial, pasa a kilos por quintal e ingreso
     * bajado al millar; sus ventas anteriores conservan su copia de reglas (RN-15).
     */
    val MIGRAR_V4_A_V5: List<String> = listOf(
        // El CHECK del grupo no se puede cambiar con ALTER: se reconstruye la tabla reglas.
        tablaReglas("reglas_v5", "'bulto', 'castigo', 'precio', 'ingreso'"),
        "INSERT INTO reglas_v5 (id, grupo, clave, nombre) SELECT id, grupo, clave, nombre FROM reglas",
        "DROP TABLE reglas",
        "ALTER TABLE reglas_v5 RENAME TO reglas",
        SEMBRAR_REGLAS_V5,
        "DROP INDEX ux_reglas_cultivos_grupo",
        "DROP INDEX ux_reglas_venta_grupo",
    ) + INDICES_REGLAS + listOf(
        TABLA_CASTIGOS_QUINTAL,
        "ALTER TABLE resultados_venta ADD COLUMN total TEXT NOT NULL DEFAULT '0'",
        "UPDATE resultados_venta SET total = ingreso",
        "INSERT INTO reglas_cultivos (cultivo_id, regla_id, grupo) SELECT id, 9, 'ingreso' FROM cultivos",
        "INSERT INTO reglas_venta (venta_id, regla_id, grupo) SELECT id, 9, 'ingreso' FROM ventas",
        // Tiquisque con su configuración inicial de castigo (% acordado): pasa a kilos por quintal y al millar.
        """
UPDATE reglas_cultivos SET regla_id = 10
WHERE grupo = 'ingreso' AND cultivo_id IN (
    SELECT rc.cultivo_id FROM reglas_cultivos rc JOIN cultivos c ON c.id = rc.cultivo_id
    WHERE c.nombre = 'Tiquisque' AND rc.regla_id = 4)""",
        """
UPDATE cultivos SET descripcion = '$DESC_TIQUISQUE'
WHERE nombre = 'Tiquisque' AND descripcion = '$DESC_TIQUISQUE_V4'
  AND id IN (SELECT cultivo_id FROM reglas_cultivos WHERE regla_id = 4)""",
        """
UPDATE reglas_cultivos SET regla_id = 8
WHERE regla_id = 4 AND cultivo_id IN (SELECT id FROM cultivos WHERE nombre = 'Tiquisque')""",
    )

    /**
     * Versión 5 → 6 (ERS 2.0, RN-26): regla «Kilos totales al kilo entero» en el grupo ingreso.
     * La reciben los cultivos con «Ingreso exacto» que no se venden por quintal (en la configuración inicial:
     * ñame, camote y ayote) y sus ventas SIN CALCULAR. Las ventas calculadas conservan «Ingreso exacto» y su
     * monto (RN-13, RN-15); el tiquisque sigue como su Excel.
     */
    val MIGRAR_V5_A_V6: List<String> = listOf(
        SEMBRAR_REGLAS_V6,
        """
UPDATE reglas_cultivos SET regla_id = 11
WHERE grupo = 'ingreso' AND regla_id = 9
  AND cultivo_id NOT IN (SELECT cultivo_id FROM reglas_cultivos WHERE regla_id IN (7, 8))""",
        """
UPDATE reglas_venta SET regla_id = 11
WHERE grupo = 'ingreso' AND regla_id = 9
  AND venta_id IN (
      SELECT v.id FROM ventas v JOIN reglas_cultivos rc ON rc.cultivo_id = v.cultivo_id
      WHERE v.calculada = 0 AND rc.grupo = 'ingreso' AND rc.regla_id = 11)
  AND venta_id NOT IN (SELECT venta_id FROM reglas_venta WHERE regla_id IN (7, 8))""",
    )
}
