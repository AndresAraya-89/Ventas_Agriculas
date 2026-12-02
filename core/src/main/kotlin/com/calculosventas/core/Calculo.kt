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

data class Bulto(val numero: Int, val pesoReal: BigDecimal) {
    init { require(pesoReal.signum() > 0) { "El peso del bulto debe ser mayor que 0" } }
    val redondeo: BigDecimal get() = redondearKilos(pesoReal)
    /** Positivo = se ganó con el redondeo; negativo = se perdió. */
    val diferencia: BigDecimal get() = redondeo - pesoReal
}

/**
 * Una muestra del castigo: se pesa el bulto de muestra (peso real), se apartan los productos
 * castigados, se limpian todos de tierra y se vuelve a pesar (peso limpio).
 * Kilos castigados = peso real − peso limpio. Los pesos llevan 2 decimales, así la resta es exacta.
 */
data class Muestra(val numero: Int, val pesoReal: BigDecimal, val kilosCastigados: BigDecimal) {
    init {
        require(pesoReal.signum() > 0) { "El peso de la muestra debe ser mayor que 0" }
        require(kilosCastigados.signum() >= 0) { "Los kilos castigados no pueden ser negativos" }
        require(kilosCastigados <= pesoReal) { "Los kilos castigados no pueden superar el peso de la muestra" }
    }
    /** Peso de la muestra ya sin lo castigado y sin tierra (segunda pesada). */
    val pesoLimpio: BigDecimal get() = pesoReal - kilosCastigados
    /** Peso que va a la lista general (se paga). */
    val redondeo: BigDecimal get() = redondearKilos(pesoReal)
    val diferencia: BigDecimal get() = redondeo - pesoReal
    /** % de castigo de esta muestra: kilos castigados × 100 ÷ peso real. */
    val porcentajeCastigo: BigDecimal get() = kilosCastigados.multiply(CIEN).divide(pesoReal, MC)

    companion object {
        /** Muestra a partir de las dos pesadas: el sistema hace la resta (peso real − peso limpio). */
        fun conPesoLimpio(numero: Int, pesoReal: BigDecimal, pesoLimpio: BigDecimal): Muestra {
            require(pesoLimpio.signum() >= 0) { "El peso limpio no puede ser negativo" }
            require(pesoLimpio <= pesoReal) { "El peso limpio no puede ser mayor que el peso real" }
            return Muestra(numero, pesoReal, pesoReal - pesoLimpio)
        }
    }
}

/** Equivalente a una fila de la tabla "Ingresos por venta de fruto" del Excel, más el redondeo. */
data class ResultadoVenta(
    val precioPorKilo: BigDecimal,
    /** Sacos redondeados + muestras redondeadas (las muestras también se pagan). */
    val kilosNetos: BigDecimal,
    /** Suma de los pesos reales de bultos y muestras. */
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
    fun calcular(precioPorKilo: BigDecimal, bultos: List<Bulto>, muestras: List<Muestra>): ResultadoVenta {
        require(precioPorKilo.signum() >= 0) { "El precio no puede ser negativo" }

        val netosSacos = bultos.sumOf { it.redondeo }
        val netosMuestras = muestras.sumOf { it.redondeo }
        val kilosNetos = netosSacos + netosMuestras
        val pesoReal = bultos.sumOf { it.pesoReal } + muestras.sumOf { it.pesoReal }

        val kilosMuestra = muestras.sumOf { it.pesoReal }
        val kilosCastigados = muestras.sumOf { it.kilosCastigados }
        // % castigo = kilos castigados × 100 ÷ peso real de las muestras (Excel: F = E * 100 / D)
        val porcentaje = if (kilosMuestra.signum() == 0) BigDecimal.ZERO
        else kilosCastigados.multiply(CIEN).divide(kilosMuestra, MC)

        return armar(precioPorKilo, kilosNetos, pesoReal, kilosMuestra, kilosCastigados, porcentaje)
    }

    /**
     * Cálculo con un % de castigo ya conocido (tiquisque: acordado con el comprador;
     * ayote: 0 %). No hay muestras: los kilos netos son solo los bultos redondeados.
     */
    fun calcularConPorcentaje(precioPorKilo: BigDecimal, bultos: List<Bulto>, porcentaje: BigDecimal): ResultadoVenta {
        require(precioPorKilo.signum() >= 0) { "El precio no puede ser negativo" }
        require(porcentaje.signum() >= 0 && porcentaje <= CIEN) { "El castigo debe estar entre 0 y 100 %" }
        val kilosNetos = bultos.sumOf { it.redondeo }
        val pesoReal = bultos.sumOf { it.pesoReal }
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
