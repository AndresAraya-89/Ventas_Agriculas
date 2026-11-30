package com.calculosventas.core

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Reglas de formato del proyecto:
 * - máximo 2 decimales, punto decimal (45.34)
 * - miles separados con espacio (2 567 000)
 */
object Formato {
    /** "3 684.00" */
    fun decimal(valor: BigDecimal, decimales: Int = 2): String {
        val v = valor.setScale(decimales, RoundingMode.HALF_UP)
        val negativo = v.signum() < 0
        val plano = v.abs().toPlainString()
        val entero = plano.substringBefore('.')
        val fraccion = plano.substringAfter('.', "")
        val agrupado = entero.reversed().chunked(3).joinToString(" ").reversed()
        val signo = if (negativo) "−" else ""
        return if (decimales > 0) "$signo$agrupado.$fraccion" else "$signo$agrupado"
    }

    /** "3 684" */
    fun entero(valor: BigDecimal): String = decimal(valor, 0)

    /** "₡2 785 785.84" */
    fun colones(valor: BigDecimal): String = "₡" + decimal(valor)

    /** "5.48 %" */
    fun porcentaje(valor: BigDecimal): String = decimal(valor) + " %"

    /** "+0.38" / "−0.40" / "0.00": para mostrar lo ganado o perdido. */
    fun conSigno(valor: BigDecimal): String {
        val texto = decimal(valor)
        return if (valor.setScale(2, RoundingMode.HALF_UP).signum() > 0) "+$texto" else texto
    }

    /** Número para JSON: punto decimal, sin separador de miles, 2 decimales máximo. */
    fun json(valor: BigDecimal): String =
        valor.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().let {
            if (it.scale() < 0) it.setScale(0) else it
        }.toPlainString()

    private val patronPeso = Regex("""^\d+([.,]\d{1,2})?$""")

    /**
     * Lee un peso escrito por el usuario. Acepta punto o coma y máximo 2 decimales.
     * Devuelve null si el texto no es válido o el peso no es mayor que 0.
     */
    fun leerPeso(texto: String): BigDecimal? {
        val limpio = texto.trim().replace(" ", "")
        if (!patronPeso.matches(limpio)) return null
        val valor = BigDecimal(limpio.replace(',', '.'))
        return valor.takeIf { it.signum() > 0 }
    }

    /** Igual que [leerPeso] pero permite 0 (ej. una muestra sin castigo). */
    fun leerPesoOCero(texto: String): BigDecimal? {
        val limpio = texto.trim().replace(" ", "")
        if (!patronPeso.matches(limpio)) return null
        return BigDecimal(limpio.replace(',', '.'))
    }
}
