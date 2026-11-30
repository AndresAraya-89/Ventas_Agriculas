package com.calculosventas.data

/**
 * Esquema de la base de datos local ventas.db.
 *
 * Versión 3 = modelo relacional normalizado (ERS v1.2, Apéndice C):
 * cultivos, ventas, castigos_acordados, bultos, muestras, resultados_venta y la vista v_bultos.
 * Los números se guardan como TEXT para conservar el valor exacto (BigDecimal).
 *
 * Las sentencias están separadas en listas para poder probar la migración fuera de Android.
 */
object Esquema {
    const val VERSION = 3

    private const val TABLA_CULTIVOS = """
CREATE TABLE cultivos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL UNIQUE,
    bulto TEXT NOT NULL CHECK (bulto IN ('saco', 'caja')),
    tipo_castigo TEXT NOT NULL CHECK (tipo_castigo IN ('muestras', 'acordado', 'no_aplica')),
    permite_quintal INTEGER NOT NULL DEFAULT 0 CHECK (permite_quintal IN (0, 1))
)"""

    /** Catálogo inicial: las reglas de cada cultivo (RN-03 a RN-08). */
    val SEMBRAR_CULTIVOS = listOf(
        "INSERT INTO cultivos (nombre, bulto, tipo_castigo, permite_quintal) VALUES ('Tiquisque', 'saco', 'acordado', 1)",
        "INSERT INTO cultivos (nombre, bulto, tipo_castigo, permite_quintal) VALUES ('Ayote', 'caja', 'no_aplica', 0)",
        "INSERT INTO cultivos (nombre, bulto, tipo_castigo, permite_quintal) VALUES ('Camote', 'caja', 'muestras', 0)",
        "INSERT INTO cultivos (nombre, bulto, tipo_castigo, permite_quintal) VALUES ('Ñame', 'saco', 'muestras', 0)",
    )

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

    private fun tablaCastigos(nombre: String, ventas: String) = """
CREATE TABLE $nombre (
    venta_id INTEGER PRIMARY KEY REFERENCES $ventas(id) ON DELETE CASCADE,
    porcentaje TEXT NOT NULL CHECK (CAST(porcentaje AS REAL) >= 0 AND CAST(porcentaje AS REAL) <= 100)
)"""

    private fun tablaBultos(ventas: String) = """
CREATE TABLE bultos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    venta_id INTEGER NOT NULL REFERENCES $ventas(id) ON DELETE CASCADE,
    numero INTEGER NOT NULL,
    peso_real TEXT NOT NULL CHECK (CAST(peso_real AS REAL) > 0)
)"""

    private fun tablaMuestras(nombre: String, ventas: String) = """
CREATE TABLE $nombre (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    venta_id INTEGER NOT NULL REFERENCES $ventas(id) ON DELETE CASCADE,
    numero INTEGER NOT NULL,
    peso_real TEXT NOT NULL CHECK (CAST(peso_real AS REAL) > 0),
    kilos_castigados TEXT NOT NULL
        CHECK (CAST(kilos_castigados AS REAL) >= 0 AND CAST(kilos_castigados AS REAL) <= CAST(peso_real AS REAL))
)"""

    private fun tablaResultados(nombre: String, ventas: String) = """
CREATE TABLE $nombre (
    venta_id INTEGER PRIMARY KEY REFERENCES $ventas(id) ON DELETE CASCADE,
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

    /** Instalación nueva. */
    val CREAR: List<String> = listOf(
        TABLA_CULTIVOS,
        tablaVentas("ventas"),
        tablaCastigos("castigos_acordados", "ventas"),
        tablaBultos("ventas"),
        tablaMuestras("muestras", "ventas"),
        tablaResultados("resultados_venta", "ventas"),
    ) + SEMBRAR_CULTIVOS + INDICES_Y_VISTA

    /** Versión 1 → 2: tiquisque por quintal, castigo acordado y categoría. */
    val MIGRAR_V1_A_V2 = listOf(
        "ALTER TABLE ventas ADD COLUMN precio_quintal TEXT",
        "ALTER TABLE ventas ADD COLUMN castigo_acordado TEXT",
        "ALTER TABLE ventas ADD COLUMN categoria TEXT NOT NULL DEFAULT 'Primera'",
    )

    /**
     * Versión 2 → 3: copia las ventas al modelo normalizado sin perder datos.
     * Las tablas nuevas se crean con nombre temporal, se copian los datos, se borran las viejas
     * y se renombran. Los registros históricos de las ventas ya calculadas los llena VentasDb
     * después, con el cálculo del módulo core.
     */
    val MIGRAR_V2_A_V3: List<String> = listOf(TABLA_CULTIVOS) + SEMBRAR_CULTIVOS + listOf(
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
        tablaCastigos("castigos_v3", "ventas_v3"),
        """
INSERT INTO castigos_v3 (venta_id, porcentaje)
SELECT v.id, v.castigo_acordado FROM ventas v JOIN cultivos c ON c.nombre = v.cultivo
WHERE v.castigo_acordado IS NOT NULL AND c.tipo_castigo = 'acordado'""",
        tablaBultos("ventas_v3"),
        "INSERT INTO bultos (venta_id, numero, peso_real) SELECT venta_id, numero, peso FROM sacos ORDER BY venta_id, numero",
        tablaMuestras("muestras_v3", "ventas_v3"),
        "INSERT INTO muestras_v3 (venta_id, numero, peso_real, kilos_castigados) SELECT venta_id, numero, peso, castigados FROM muestras ORDER BY venta_id, numero",
        tablaResultados("resultados_v3", "ventas_v3"),
        "DROP TABLE sacos",
        "DROP TABLE muestras",
        "DROP TABLE ventas",
        "ALTER TABLE ventas_v3 RENAME TO ventas",
        "ALTER TABLE castigos_v3 RENAME TO castigos_acordados",
        "ALTER TABLE muestras_v3 RENAME TO muestras",
        "ALTER TABLE resultados_v3 RENAME TO resultados_venta",
    ) + INDICES_Y_VISTA
}
