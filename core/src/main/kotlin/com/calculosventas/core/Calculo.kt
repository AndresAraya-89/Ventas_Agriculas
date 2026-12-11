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
    /**
     * Se digitó con decimales (ej. 48.75). Lo normal es digitar el kilo entero que se dice en voz alta (RN-25);
     * solo en ese caso se muestra lo digitado junto al bulto.
     */
    val conDecimales: Boolean get() = pesoReal.compareTo(redondeo) != 0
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
    /** Monto exacto: kilos totales × precio por kilo (o quintales netos × precio del quintal). */
    val total: BigDecimal,
    /** Lo que se cobra: el total después de la regla de ingreso (exacto o bajado al millar). */
    val ingreso: BigDecimal,
)

/**
 * Venta por quintal con los nombres de la hoja Ingresos del Excel del tiquisque (RP-07), con cualquier
 * forma de castigo (RF-59). En [ResultadoVenta] van en las columnas genéricas: kilosNetos = brutos,
 * kilosDescontados = castigados, kilosTotales = netos y porcentajeCastigo = el % de la venta.
 */
data class VentaPorQuintal(
    /** Forma de castigo de la venta: kilos por quintal, muestras, % acordado o sin castigo. */
    val forma: TipoCastigo,
    /** Σ sacos redondeados; con muestras, también los sacos de muestra (el comprador se los lleva, RN-05). */
    val kilosBrutos: BigDecimal,
    val quintalesBrutos: BigDecimal,
    /** Con kilos por quintal, el que indicó el comprador; con las otras formas, el equivalente: % × 46 ÷ 100. */
    val castigoPorQuintal: BigDecimal,
    /** % de castigo: el de las muestras, el acordado o, con kilos por quintal, castigo × 100 ÷ 46. */
    val porcentajeCastigo: BigDecimal,
    /** Kilos que se rebajan: quintales brutos × castigo por quintal = kilos brutos × % ÷ 100. */
    val kilosCastigados: BigDecimal,
    val kilosNetos: BigDecimal,
    val quintalesNetos: BigDecimal,
    /** Con muestras: Σ peso real de las muestras y Σ kilos castigados en ellas (base del %). */
    val kilosMuestra: BigDecimal = BigDecimal.ZERO,
    val kilosCastigadosMuestras: BigDecimal = BigDecimal.ZERO,
) {
    companion object {
        private val CIEN = BigDecimal(100)

        /** Toma los valores de un resultado (en vivo o guardado), la forma de castigo y el castigo por quintal de la venta. */
        fun de(r: ResultadoVenta, forma: TipoCastigo, castigoPorQuintal: BigDecimal) = VentaPorQuintal(
            forma = forma,
            kilosBrutos = r.kilosNetos,
            quintalesBrutos = r.kilosNetos.divide(KILOS_POR_QUINTAL, MC),
            castigoPorQuintal = if (forma == TipoCastigo.KILOS_QUINTAL) castigoPorQuintal
            else r.porcentajeCastigo.multiply(KILOS_POR_QUINTAL).divide(CIEN, MC),
            porcentajeCastigo = r.porcentajeCastigo,
            kilosCastigados = r.kilosDescontados,
            kilosNetos = r.kilosTotales,
            quintalesNetos = r.kilosTotales.divide(KILOS_POR_QUINTAL, MC),
            kilosMuestra = if (forma == TipoCastigo.MUESTRAS) r.kilosMuestra else BigDecimal.ZERO,
            kilosCastigadosMuestras = if (forma == TipoCastigo.MUESTRAS) r.kilosCastigados else BigDecimal.ZERO,
        )
    }
}

object CalculoVenta {
    fun calcular(
        precioPorKilo: BigDecimal, bultos: List<Bulto>, muestras: List<Muestra>,
        ingreso: RedondeoIngreso = RedondeoIngreso.EXACTO,
    ): ResultadoVenta {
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

        return armar(precioPorKilo, kilosNetos, pesoReal, kilosMuestra, kilosCastigados, porcentaje, ingreso)
    }

    /**
     * Cálculo con un % de castigo ya conocido (acordado con el comprador; ayote: 0 %). No hay muestras: los kilos netos son solo los bultos redondeados.
     */
    fun calcularConPorcentaje(
        precioPorKilo: BigDecimal, bultos: List<Bulto>, porcentaje: BigDecimal,
        ingreso: RedondeoIngreso = RedondeoIngreso.EXACTO,
    ): ResultadoVenta {
        require(precioPorKilo.signum() >= 0) { "El precio no puede ser negativo" }
        require(porcentaje.signum() >= 0 && porcentaje <= CIEN) { "El castigo debe estar entre 0 y 100 %" }
        val kilosNetos = bultos.sumOf { it.redondeo }
        val pesoReal = bultos.sumOf { it.pesoReal }
        return armar(precioPorKilo, kilosNetos, pesoReal, BigDecimal.ZERO, BigDecimal.ZERO, porcentaje, ingreso)
    }

    /**
     * Castigo en kilos por quintal, igual que la hoja Ingresos del Excel del tiquisque (RN-20):
     * quintales brutos = brutos ÷ 46; castigados = quintales brutos × castigo; netos = brutos − castigados;
     * total = netos ÷ 46 × precio del quintal (o netos × precio por kilo si [precioQuintal] es null).
     */
    fun calcularPorQuintal(
        precioPorKilo: BigDecimal, bultos: List<Bulto>, castigoPorQuintal: BigDecimal,
        precioQuintal: BigDecimal? = null, ingreso: RedondeoIngreso = RedondeoIngreso.EXACTO,
    ): ResultadoVenta {
        require(precioPorKilo.signum() >= 0) { "El precio no puede ser negativo" }
        require(esCastigoQuintalValido(castigoPorQuintal)) { "El castigo debe ser menor que 46 kg por quintal" }
        val brutos = bultos.sumOf { it.redondeo }
        // Con «kilo entero» los kilos netos se redondean y los castigados son la diferencia (RN-26).
        val netos = ingreso.kilos(brutos - brutos.divide(KILOS_POR_QUINTAL, MC).multiply(castigoPorQuintal, MC))
        val castigados = brutos - netos
        val total = if (precioQuintal != null) netos.divide(KILOS_POR_QUINTAL, MC).multiply(precioQuintal, MC)
        else netos.multiply(precioPorKilo, MC)
        val pesoReal = bultos.sumOf { it.pesoReal }
        return ResultadoVenta(
            precioPorKilo = precioPorKilo,
            kilosNetos = brutos,
            pesoReal = pesoReal,
            diferenciaRedondeo = brutos - pesoReal,
            kilosMuestra = BigDecimal.ZERO,
            kilosCastigados = castigados,
            porcentajeCastigo = castigoPorQuintal.multiply(CIEN).divide(KILOS_POR_QUINTAL, MC),
            kilosDescontados = castigados,
            kilosTotales = netos,
            total = total,
            ingreso = ingreso.aplicar(total),
        )
    }

    private fun armar(
        precioPorKilo: BigDecimal, kilosNetos: BigDecimal, pesoReal: BigDecimal,
        kilosMuestra: BigDecimal, kilosCastigados: BigDecimal, porcentaje: BigDecimal,
        redondeoIngreso: RedondeoIngreso,
    ): ResultadoVenta {
        // Excel: G = C - C * F%; con «kilo entero» se redondea G y los descontados son la diferencia (RN-26).
        val kilosTotales = redondeoIngreso.kilos(kilosNetos - kilosNetos.multiply(porcentaje).divide(CIEN, MC))
        val descontados = kilosNetos - kilosTotales
        // Excel: H = G * B
        val total = kilosTotales.multiply(precioPorKilo, MC)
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
            total = total,
            ingreso = redondeoIngreso.aplicar(total),
        )
    }
}
