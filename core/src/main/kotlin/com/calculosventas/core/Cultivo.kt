package com.calculosventas.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer

/** Cómo se castiga la venta. La [clave] es la de la regla en el catálogo (tabla reglas). */
enum class TipoCastigo(val clave: String) {
    /** Se pesan muestras y el % sale de lo castigado en ellas (con peso real). */
    MUESTRAS("muestras"),
    /** El comprador dice el % de una vez (ej. 5 %); no se pesan muestras. */
    ACORDADO("acordado"),
    /** Se selecciona a mano al pesar, así que no hay castigo. */
    NO_APLICA("no_aplica"),
    /** El comprador castiga unos kilos por cada quintal de 46 kg (tiquisque, RN-20); no se pesan muestras. */
    KILOS_QUINTAL("kilos_quintal");

    /** Nombre corto de la opción en «Forma de castigo» (RF-58). */
    val opcion: String
        get() = when (this) {
            MUESTRAS -> "Con muestras"
            ACORDADO -> "% acordado"
            NO_APLICA -> "Sin castigo"
            KILOS_QUINTAL -> "Kilos por quintal"
        }

    companion object {
        /**
         * Formas de castigo que el productor puede escoger en cada venta, según lo que negocie con
         * el comprador (RN-23). «Sin castigo» no está: un cultivo sin castigo (ayote) no tiene la opción.
         */
        val DE_VENTA: List<TipoCastigo> = listOf(MUESTRAS, ACORDADO, KILOS_QUINTAL)
    }
}

/** Cómo se redondea lo que se paga (grupo «ingreso» del catálogo, RN-21 y RN-26). */
enum class RedondeoIngreso(val clave: String) {
    /** El ingreso es el total con sus decimales. */
    EXACTO("exacto"),
    /**
     * Los kilos totales (después del castigo) se redondean al kilo entero antes de multiplicar por el precio,
     * con la misma regla de los bultos: 1 779.04 → 1 779 kg; 1 779.50 → 1 780 kg (RN-26). Nadie paga fracciones de kilo.
     */
    KILO_ENTERO("kilo_entero"),
    /** Se cortan los cientos y los decimales, nunca se sube: ₡218 950.85 → ₡218 000 (se paga de contado). */
    MILLAR("millar");

    /** Kilos totales que se pagan: con [KILO_ENTERO], redondeados al kilo entero; si no, con todos sus decimales. */
    fun kilos(kilosTotales: BigDecimal): BigDecimal = if (this == KILO_ENTERO) redondearKilos(kilosTotales) else kilosTotales

    fun aplicar(total: BigDecimal): BigDecimal = when (this) {
        EXACTO, KILO_ENTERO -> total
        MILLAR -> total.divide(MIL, 0, RoundingMode.DOWN).multiply(MIL)
    }

    companion object {
        private val MIL = BigDecimal(1000)
    }
}

/** Calidad del producto de la venta: cada categoría tiene su propio precio. */
val CATEGORIAS = listOf("Primera", "Segunda", "Tercera")

/** Cómo dio el precio el comprador. */
enum class UnidadPrecio(val clave: String) {
    KILO("kilo"),
    QUINTAL("quintal");

    companion object {
        fun de(clave: String): UnidadPrecio = entries.firstOrNull { it.clave == clave } ?: KILO
    }
}

/** Un bulto con más peso que este pide confirmación antes de registrarse (RF-38). */
val PESO_ALTO_KG: BigDecimal = BigDecimal(100)

/** Pide confirmación si el peso parece un error de digitación (ej. 4600 en lugar de 46.00). */
fun esPesoAlto(peso: BigDecimal): Boolean = peso > PESO_ALTO_KG

/** 1 quintal = 46 kg. */
val KILOS_POR_QUINTAL: BigDecimal = BigDecimal(46)

/** Precio por kilo a partir del precio del quintal, con todos los decimales (100 000 ÷ 46). */
fun precioKiloDesdeQuintal(precioQuintal: BigDecimal): BigDecimal = precioQuintal.divide(KILOS_POR_QUINTAL, MC)

/** Castigo por quintal válido: 0 o más y menos de 46 kg (RN-20). */
fun esCastigoQuintalValido(kilos: BigDecimal): Boolean = kilos.signum() >= 0 && kilos < KILOS_POR_QUINTAL

// ======================= Catálogo de reglas (ERS 1.5, RN-14 y RN-17) =======================

/** Grupo de una regla: bulto, castigo e ingreso admiten una sola por cultivo; precio, una o varias. */
enum class GrupoRegla(val clave: String, val titulo: String, val unica: Boolean) {
    BULTO("bulto", "Bulto", true),
    CASTIGO("castigo", "Castigo", true),
    PRECIO("precio", "Precio", false),
    INGRESO("ingreso", "Ingreso", true),
}

/** Una regla del catálogo fijo: la [clave] la une con el comportamiento que la calcula aquí, en core. */
data class Regla(val id: Int, val grupo: GrupoRegla, val clave: String, val nombre: String, val ayuda: String)

object CatalogoReglas {
    val TODAS: List<Regla> = listOf(
        Regla(1, GrupoRegla.BULTO, "saco", "Saco", "Se entrega en sacos"),
        Regla(2, GrupoRegla.BULTO, "caja", "Caja", "Se entrega en cajas"),
        Regla(3, GrupoRegla.CASTIGO, "muestras", "Castigo por muestras", "Se pesan muestras y el % sale de lo castigado"),
        Regla(4, GrupoRegla.CASTIGO, "acordado", "% de castigo acordado", "El comprador dice el % de una vez"),
        Regla(5, GrupoRegla.CASTIGO, "no_aplica", "Sin castigo", "Se pagan todos los kilos"),
        Regla(6, GrupoRegla.PRECIO, "kilo", "Precio por kilo", "El comprador da el precio del kilo"),
        Regla(7, GrupoRegla.PRECIO, "quintal", "Precio por quintal (46 kg)", "Precio por kilo = quintal ÷ 46"),
        Regla(8, GrupoRegla.CASTIGO, "kilos_quintal", "Castigo en kilos por quintal", "El comprador castiga unos kilos por cada quintal"),
        Regla(9, GrupoRegla.INGRESO, "exacto", "Ingreso exacto", "Se paga el total con sus decimales"),
        // Va después de «exacto» para que la lista de la administración quede de menos a más redondeo.
        Regla(11, GrupoRegla.INGRESO, "kilo_entero", "Kilos totales al kilo entero", "Los kilos a pagar se redondean: 1 779.04 → 1 779 kg"),
        Regla(10, GrupoRegla.INGRESO, "millar", "Ingreso bajado al millar", "Se cortan los cientos: ₡218 950 → ₡218 000"),
    )

    fun del(grupo: GrupoRegla): List<Regla> = TODAS.filter { it.grupo == grupo }
    fun porClave(clave: String): Regla = TODAS.first { it.clave == clave }
}

/**
 * Reglas de venta de un cultivo, o la copia que guarda cada venta (RF-42).
 * Siempre hay exactamente un bulto, un castigo, un ingreso y al menos una forma de precio (RN-14).
 */
data class ReglasVenta(
    val bulto: TipoBulto,
    val castigo: TipoCastigo,
    val precios: Set<UnidadPrecio>,
    val ingreso: RedondeoIngreso = RedondeoIngreso.EXACTO,
) {
    init {
        require(precios.isNotEmpty()) { "Marque al menos una forma de precio." }
    }

    val permiteKilo: Boolean get() = UnidadPrecio.KILO in precios
    val permiteQuintal: Boolean get() = UnidadPrecio.QUINTAL in precios

    /** Claves de las reglas, en el orden del catálogo (para guardarlas en la base de datos). */
    val claves: List<String>
        get() = listOf(bulto.clave, castigo.clave) + UnidadPrecio.entries.filter { it in precios }.map { it.clave } + ingreso.clave

    /** La venta puede cambiar su forma de castigo (RF-58): solo si lleva castigo. */
    val castigoElegible: Boolean get() = castigo in TipoCastigo.DE_VENTA

    /** Las mismas reglas con otra forma de castigo (RN-23); el bulto, el precio y el ingreso no cambian. */
    fun conCastigo(nuevo: TipoCastigo): ReglasVenta {
        require(castigoElegible && nuevo in TipoCastigo.DE_VENTA) { "Esta venta no puede usar el castigo «${nuevo.opcion}»." }
        return copy(castigo = nuevo)
    }

    /** Pasos de la venta: con castigo por muestras hay un paso de castigo. */
    val pasos: List<String>
        get() = if (castigo == TipoCastigo.MUESTRAS) listOf(bulto.tituloPlural, "Castigo", "Calcular")
        else listOf(bulto.tituloPlural, "Calcular")

    /** Texto corto para la lista de cultivos (ej. «Sacos · kilos por quintal · quintal · al millar»). */
    val resumen: String
        get() {
            val castigoTxt = when (castigo) {
                TipoCastigo.MUESTRAS -> "castigo por muestras"
                TipoCastigo.ACORDADO -> "% acordado"
                TipoCastigo.NO_APLICA -> "sin castigo"
                TipoCastigo.KILOS_QUINTAL -> "kilos por quintal"
            }
            val precioTxt = when {
                permiteQuintal && permiteKilo -> " · quintal"
                permiteQuintal -> " · solo quintal"
                else -> ""
            }
            val ingresoTxt = when (ingreso) {
                RedondeoIngreso.MILLAR -> " · al millar"
                RedondeoIngreso.KILO_ENTERO -> " · kilo entero"
                RedondeoIngreso.EXACTO -> ""
            }
            return "${bulto.tituloPlural} · $castigoTxt$precioTxt$ingresoTxt"
        }

    companion object {
        /** Construye las reglas a partir de sus claves; falla si no cumplen RN-14. */
        fun deClaves(claves: Collection<String>): ReglasVenta {
            val reglas = claves.map { CatalogoReglas.porClave(it) }
            fun unica(g: GrupoRegla): String {
                val del = reglas.filter { it.grupo == g }
                require(del.size == 1) { "Debe haber exactamente una regla de ${g.titulo.lowercase()}." }
                return del.single().clave
            }
            val bulto = TipoBulto.entries.first { it.clave == unica(GrupoRegla.BULTO) }
            val castigo = TipoCastigo.entries.first { it.clave == unica(GrupoRegla.CASTIGO) }
            val precios = reglas.filter { it.grupo == GrupoRegla.PRECIO }.map { UnidadPrecio.de(it.clave) }.toSet()
            val ingreso = RedondeoIngreso.entries.first { it.clave == unica(GrupoRegla.INGRESO) }
            return ReglasVenta(bulto, castigo, precios, ingreso)
        }

        /** Configuración inicial de los cuatro cultivos con que se instala la aplicación (ERS, sección 2.1.1). */
        val INICIALES: Map<String, ReglasVenta> = mapOf(
            "Tiquisque" to ReglasVenta(TipoBulto.SACO, TipoCastigo.KILOS_QUINTAL, setOf(UnidadPrecio.KILO, UnidadPrecio.QUINTAL), RedondeoIngreso.MILLAR),
            "Ayote" to ReglasVenta(TipoBulto.CAJA, TipoCastigo.NO_APLICA, setOf(UnidadPrecio.KILO), RedondeoIngreso.KILO_ENTERO),
            "Camote" to ReglasVenta(TipoBulto.CAJA, TipoCastigo.MUESTRAS, setOf(UnidadPrecio.KILO), RedondeoIngreso.KILO_ENTERO),
            "Ñame" to ReglasVenta(TipoBulto.SACO, TipoCastigo.MUESTRAS, setOf(UnidadPrecio.KILO), RedondeoIngreso.KILO_ENTERO),
        )
    }
}

/** Un cultivo del catálogo administrable (tabla cultivos). [ventas] = cuántas ventas tiene. */
data class Cultivo(
    val id: Long,
    val nombre: String,
    val descripcion: String,
    /** «recurso:nombre» para las fotos incluidas en la app, «archivo:nombre» para las tomadas; null sin foto. */
    val foto: String?,
    val activo: Boolean,
    val reglas: ReglasVenta,
    val ventas: Int = 0,
)

/** Texto sin mayúsculas, tildes ni espacios sobrantes, para comparar nombres y respuestas (RN-18, RN-19). La ñ se conserva. */
fun normalizarTexto(s: String): String {
    val sinMarcas = s.trim().lowercase().map { ch ->
        if (ch == 'ñ') "ñ" else Normalizer.normalize(ch.toString(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    }.joinToString("")
    return sinMarcas.replace(Regex("\\s+"), " ")
}

/** Validaciones de la administración de cultivos (RF-47, RF-51). Devuelven el mensaje de error o null. */
object AdminCultivos {
    const val MAX_NOMBRE = 30
    const val MAX_DESCRIPCION = 200

    fun errorNombre(nombre: String, cultivos: List<Cultivo>, idActual: Long?): String? {
        val n = normalizarTexto(nombre)
        return when {
            n.isEmpty() -> "Escriba el nombre del cultivo."
            nombre.trim().length > MAX_NOMBRE -> "Máximo $MAX_NOMBRE caracteres."
            cultivos.any { it.id != idActual && normalizarTexto(it.nombre) == n } -> "Ya existe un cultivo con ese nombre."
            else -> null
        }
    }

    /** Siempre debe quedar al menos un cultivo activo (RN-16). */
    fun errorDesactivar(idActual: Long?, cultivos: List<Cultivo>): String? =
        if (cultivos.none { it.activo && it.id != idActual }) "Debe quedar al menos un cultivo activo." else null

    /** Un cultivo con ventas no se elimina: se desactiva (RN-16). */
    fun errorEliminar(c: Cultivo, cultivos: List<Cultivo>): String? = when {
        c.ventas > 0 -> "Este cultivo tiene ventas: puede desactivarlo, pero no eliminarlo."
        c.activo -> errorDesactivar(c.id, cultivos)
        else -> null
    }
}

object Reglas {
    /** Si el cultivo de una venta se puede cambiar: solo sin muestras ni castigo registrado (RN-12). */
    fun puedeCambiarCultivo(venta: Venta): Boolean =
        venta.muestras.isEmpty() && venta.castigoAcordado == null && venta.castigoQuintal == null
}
