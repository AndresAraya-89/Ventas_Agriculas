package com.calculosventas.core

import java.math.BigDecimal

/** Cómo se castiga cada cultivo. */
enum class TipoCastigo(val clave: String) {
    /** Ñame y camote: se pesan muestras y el % sale de lo castigado en ellas (con peso real). */
    MUESTRAS("muestras"),
    /** Tiquisque: el comprador dice el % de una vez (ej. 5 %); no se pesan muestras. */
    ACORDADO("acordado"),
    /** Ayote: se selecciona a mano al pesar, así que no hay castigo. */
    NO_APLICA("no_aplica"),
}

/** Calidad del producto de la venta: cada categoría tiene su propio precio. */
val CATEGORIAS = listOf("Primera", "Segunda", "Tercera")

/** 1 quintal = 46 kg. */
val KILOS_POR_QUINTAL: BigDecimal = BigDecimal(46)

/** Precio por kilo a partir del precio del quintal, con todos los decimales (100 000 ÷ 46). */
fun precioKiloDesdeQuintal(precioQuintal: BigDecimal): BigDecimal = precioQuintal.divide(KILOS_POR_QUINTAL, MC)

/**
 * Reglas de venta de cada cultivo:
 * - Ñame: sacos, castigo por muestras, precio por kilo.
 * - Camote: igual que el ñame, pero en cajas.
 * - Ayote: cajas, precio base por kilo, sin castigo.
 * - Tiquisque: sacos, % de castigo acordado, precio por quintal (46 kg) o por kilo.
 */
object Reglas {
    private fun clave(cultivo: String) = cultivo.trim().lowercase()

    fun castigoDe(cultivo: String): TipoCastigo = when (clave(cultivo)) {
        "tiquisque" -> TipoCastigo.ACORDADO
        "ayote" -> TipoCastigo.NO_APLICA
        else -> TipoCastigo.MUESTRAS
    }

    /** Solo el tiquisque se negocia también por quintal. */
    fun permiteQuintal(cultivo: String): Boolean = clave(cultivo) == "tiquisque"

    /** Texto corto para la pantalla de inicio. */
    fun resumen(cultivo: String): String {
        val b = Bulto.de(cultivo).tituloPlural
        return when (castigoDe(cultivo)) {
            TipoCastigo.MUESTRAS -> "$b · castigo por muestras"
            TipoCastigo.ACORDADO -> "$b · % acordado · quintal"
            TipoCastigo.NO_APLICA -> "$b · sin castigo"
        }
    }
}
