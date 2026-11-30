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

/** Cultivos que maneja la aplicación (catálogo de la tabla cultivos). */
val CULTIVOS = listOf("Tiquisque", "Ayote", "Camote", "Ñame")

/** Cómo dio el precio el comprador. Solo el tiquisque se negocia por quintal. */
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

/**
 * Reglas de venta de cada cultivo:
 * - Ñame: bultos, castigo por muestras, precio por kilo.
 * - Camote: igual que el ñame, pero en cajas.
 * - Ayote: cajas, precio base por kilo, sin castigo.
 * - Tiquisque: bultos, % de castigo acordado, precio por quintal (46 kg) o por kilo.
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

    /** Si el cultivo de una venta se puede cambiar: solo sin muestras ni castigo acordado (RN-12). */
    fun puedeCambiarCultivo(venta: Venta): Boolean = venta.muestras.isEmpty() && venta.castigoAcordado == null

    /** Texto corto para la pantalla de inicio. */
    fun resumen(cultivo: String): String {
        val b = TipoBulto.de(cultivo).tituloPlural
        return when (castigoDe(cultivo)) {
            TipoCastigo.MUESTRAS -> "$b · castigo por muestras"
            TipoCastigo.ACORDADO -> "$b · % acordado · quintal"
            TipoCastigo.NO_APLICA -> "$b · sin castigo"
        }
    }
}
