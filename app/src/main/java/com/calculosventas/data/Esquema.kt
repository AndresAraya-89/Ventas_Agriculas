package com.calculosventas.data

/**
 * Esquema de la base de datos local ventas.db.
 *
 * Versión 4 = modelo relacional normalizado de la ERS 1.4 (Apéndice C):
 * cultivos, reglas, reglas_cultivos, ventas, reglas_venta, castigos_acordados, bultos, muestras,
 * resultados_venta, seguridad y la vista v_bultos.
 * Los números se guardan como TEXT para conservar el valor exacto (BigDecimal).
 *
 * Las migraciones reconstruyen tablas (crear nueva, copiar, borrar vieja, renombrar), por eso se
 * ejecutan con las llaves foráneas apagadas; VentasDb las enciende en onOpen y revisa al final con
 * PRAGMA foreign_key_check. Las tablas hijas se crean apuntando al nombre final de la tabla padre.
 *
 * Las sentencias están separadas en listas para poder probar la migración fuera de Android.
 */
object Esquema {
    const val VERSION = 4

    // ---------- Catálogo de cultivos y reglas (ERS 1.4) ----------

    private fun tablaCultivos(nombre: String) = """
CREATE TABLE $nombre (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL UNIQUE,
    descripcion TEXT,
    foto TEXT,
    activo INTEGER NOT NULL DEFAULT 1 CHECK (activo IN (0, 1))
)"""

    private const val TABLA_REGLAS = """
CREATE TABLE reglas (
    id INTEGER PRIMARY KEY,
    grupo TEXT NOT NULL CHECK (grupo IN ('bulto', 'castigo', 'precio')),
    clave TEXT NOT NULL UNIQUE,
    nombre TEXT NOT NULL,
    UNIQUE (id, grupo)
)"""

    /** Catálogo fijo de 7 reglas (RN-17): la clave une cada regla con su cálculo en el módulo core. */
    private const val SEMBRAR_REGLAS = """
INSERT INTO reglas (id, grupo, clave, nombre) VALUES
    (1, 'bulto', 'saco', 'Saco'),
    (2, 'bulto', 'caja', 'Caja'),
    (3, 'castigo', 'muestras', 'Castigo por muestras'),
    (4, 'castigo', 'acordado', '% de castigo acordado'),
    (5, 'castigo', 'no_aplica', 'Sin castigo'),
    (6, 'precio', 'kilo', 'Precio por kilo'),
    (7, 'precio', 'quintal', 'Precio por quintal (46 kg)')"""

    /** Tabla puente con el grupo repetido: la llave compuesta impide que no coincida con el catálogo. */
    private fun tablaReglasDe(nombre: String, columna: String, padre: String) = """
CREATE TABLE $nombre (
    $columna INTEGER NOT NULL REFERENCES $padre(id) ON DELETE CASCADE,
    regla_id INTEGER NOT NULL,
    grupo TEXT NOT NULL,
    PRIMARY KEY ($columna, regla_id),
    FOREIGN KEY (regla_id, grupo) REFERENCES reglas(id, grupo)
)"""

    /** Una sola regla de bulto y una de castigo por cultivo y por venta (RN-14). */
    private val INDICES_REGLAS = listOf(
        "CREATE UNIQUE INDEX ux_reglas_cultivos_grupo ON reglas_cultivos(cultivo_id, grupo) WHERE grupo IN ('bulto', 'castigo')",
        "CREATE UNIQUE INDEX ux_reglas_venta_grupo ON reglas_venta(venta_id, grupo) WHERE grupo IN ('bulto', 'castigo')",
    )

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

    /** Descripción y foto de los cuatro cultivos iniciales (las fotos vienen incluidas en la app). */
    private val DATOS_INICIALES = listOf(
        Triple("Tiquisque", "Se entrega en sacos. El comprador da el precio del quintal (46 kg) y un % de castigo.", "recurso:cultivo_tiquisque"),
        Triple("Ayote", "Se entrega en cajas y se selecciona a mano al pesarlo, por eso no lleva castigo.", "recurso:cultivo_ayote"),
        Triple("Camote", "Se entrega en cajas. El comprador castiga por muestras, igual que el ñame.", "recurso:cultivo_camote"),
        Triple("Ñame", "Se entrega en sacos. El comprador revisa muestras y castiga según lo que encuentra.", "recurso:cultivo_name"),
    )

    private val COMPLETAR_INICIALES = DATOS_INICIALES.map { (nombre, desc, foto) ->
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

    private fun tablaResultados(nombre: String) = """
CREATE TABLE $nombre (
    venta_id INTEGER PRIMARY KEY REFERENCES ventas(id) ON DELETE CASCADE,
    precio_kilo TEXT NOT NULL,
    kilos_netos TEXT NOT NULL,
    porcentaje_castigo TEXT NOT NULL,
    kilos_descontados TEXT NOT NULL,
    kilos_totales TEXT NOT NULL,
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
        TABLA_REGLAS, SEMBRAR_REGLAS,
        "INSERT INTO cultivos (id, nombre) VALUES (1, 'Tiquisque'), (2, 'Ayote'), (3, 'Camote'), (4, 'Ñame')",
        tablaReglasDe("reglas_cultivos", "cultivo_id", "cultivos"),
        """
INSERT INTO reglas_cultivos (cultivo_id, regla_id, grupo) VALUES
    (1, 1, 'bulto'), (1, 4, 'castigo'), (1, 6, 'precio'), (1, 7, 'precio'),
    (2, 2, 'bulto'), (2, 5, 'castigo'), (2, 6, 'precio'),
    (3, 2, 'bulto'), (3, 3, 'castigo'), (3, 6, 'precio'),
    (4, 1, 'bulto'), (4, 3, 'castigo'), (4, 6, 'precio')""",
        tablaVentas("ventas"),
        tablaReglasDe("reglas_venta", "venta_id", "ventas"),
        tablaCastigos("castigos_acordados"),
        TABLA_BULTOS,
        tablaMuestras("muestras"),
        tablaResultados("resultados_venta"),
        TABLA_SEGURIDAD,
    ) + COMPLETAR_INICIALES + INDICES_REGLAS + INDICES_Y_VISTA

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
        TABLA_REGLAS, SEMBRAR_REGLAS,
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
    ) + COMPLETAR_INICIALES + INDICES_REGLAS
}
