package com.calculosventas.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Precisión interna: se calcula con todos los decimales y se redondea solo al mostrar. */
internal val MC: MathContext = MathContext.DECIMAL128
private val CIEN = BigDecimal(100)

/**
 * Redondeo de un peso a kilo entero: parte decimal >= 0.50 sube, < 0.50 baja.
 * Ej.: 34.42 → 34, 45 → 45, 23.67 → 24, 23.50 → 24.
 */
fun redondearKilos(pesoReal: BigDecimal): BigDecimal = pesoReal.setScale(0, RoundingMode.HALF_UP)

data class Saco(val numero: Int, val pesoReal: BigDecimal) {
    init { require(pesoReal.signum() > 0) { "El peso del saco debe ser mayor que 0" } }
    val redondeo: BigDecimal get() = redondearKilos(pesoReal)
    /** Positivo = se ganó con el redondeo; negativo = se perdió. */
    val diferencia: BigDecimal get() = redondeo - pesoReal
}

data class Muestra(val numero: Int, val pesoReal: BigDecimal, val kilosCastigados: BigDecimal) {
    init {
        require(pesoReal.signum() > 0) { "El peso de la muestra debe ser mayor que 0" }
        require(kilosCastigados.signum() >= 0) { "Los kilos castigados no pueden ser negativos" }
        require(kilosCastigados <= pesoReal) { "Los kilos castigados no pueden superar el peso de la muestra" }
    }
    /** Peso que va a la lista general (se paga). */
    val redondeo: BigDecimal get() = redondearKilos(pesoReal)
    val diferencia: BigDecimal get() = redondeo - pesoReal
    /** % de castigo de esta muestra, con su peso real. */
    val porcentajeCastigo: BigDecimal get() = kilosCastigados.multiply(CIEN).divide(pesoReal, MC)
}

/** Equivalente a una fila de la tabla "Ingresos por venta de fruto" del Excel, más el redondeo. */
data class ResultadoVenta(
    val precioPorKilo: BigDecimal,
    /** Sacos redondeados + muestras redondeadas (las muestras también se pagan). */
    val kilosNetos: BigDecimal,
    /** Suma de los pesos reales de sacos y muestras. */
    val pesoReal: BigDecimal,
    /** kilosNetos − pesoReal: lo ganado (+) o perdido (−) por el redondeo. */
    val diferenciaRedondeo: BigDecimal,
    /** Suma de los pesos REALES de las muestras (base del % de castigo). */
    val kilosMuestra: BigDecimal,
    val kilosCastigados: BigDecimal,
    val porcentajeCastigo: BigDecimal,
    /** kilosNetos × % castigo: los kilos que se rebajan. */
    val kilosDescontados: BigDecimal,
    val kilosTotales: BigDecimal,
    val ingreso: BigDecimal,
)

object CalculoVenta {
    fun calcular(precioPorKilo: BigDecimal, sacos: List<Saco>, muestras: List<Muestra>): ResultadoVenta {
        require(precioPorKilo.signum() >= 0) { "El precio no puede ser negativo" }

        val netosSacos = sacos.sumOf { it.redondeo }
        val netosMuestras = muestras.sumOf { it.redondeo }
        val kilosNetos = netosSacos + netosMuestras
        val pesoReal = sacos.sumOf { it.pesoReal } + muestras.sumOf { it.pesoReal }

        val kilosMuestra = muestras.sumOf { it.pesoReal }
        val kilosCastigados = muestras.sumOf { it.kilosCastigados }
        // Excel: F = E * 100 / D
        val porcentaje = if (kilosMuestra.signum() == 0) BigDecimal.ZERO
        else kilosCastigados.multiply(CIEN).divide(kilosMuestra, MC)

        return armar(precioPorKilo, kilosNetos, pesoReal, kilosMuestra, kilosCastigados, porcentaje)
    }

    /**
     * Cálculo con un % de castigo ya conocido (tiquisque: acordado con el comprador;
     * ayote: 0 %). No hay muestras: los kilos netos son solo los bultos redondeados.
     */
    fun calcularConPorcentaje(precioPorKilo: BigDecimal, sacos: List<Saco>, porcentaje: BigDecimal): ResultadoVenta {
        require(precioPorKilo.signum() >= 0) { "El precio no puede ser negativo" }
        require(porcentaje.signum() >= 0 && porcentaje <= CIEN) { "El castigo debe estar entre 0 y 100 %" }
        val kilosNetos = sacos.sumOf { it.redondeo }
        val pesoReal = sacos.sumOf { it.pesoReal }
        return armar(precioPorKilo, kilosNetos, pesoReal, BigDecimal.ZERO, BigDecimal.ZERO, porcentaje)
    }

    private fun armar(
        precioPorKilo: BigDecimal, kilosNetos: BigDecimal, pesoReal: BigDecimal,
        kilosMuestra: BigDecimal, kilosCastigados: BigDecimal, porcentaje: BigDecimal,
    ): ResultadoVenta {
        // Excel: G = C - C * F%
        val descontados = kilosNetos.multiply(porcentaje).divide(CIEN, MC)
        val kilosTotales = kilosNetos - descontados
        // Excel: H = G * B
        val ingreso = kilosTotales.multiply(precioPorKilo, MC)
        return ResultadoVenta(
            precioPorKilo = precioPorKilo,
            kilosNetos = kilosNetos,
            pesoReal = pesoReal,
            diferenciaRedondeo = kilosNetos - pesoReal,
            kilosMuestra = kilosMuestra,
            kilosCastigados = kilosCastigados,
            porcentajeCastigo = porcentaje,
            kilosDescontados = descontados,
            kilosTotales = kilosTotales,
            ingreso = ingreso,
        )
    }
}
