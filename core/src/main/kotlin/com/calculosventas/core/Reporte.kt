package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class Venta(
    val id: Long,
    val cultivo: String,
    val fecha: LocalDate,
    val precioPorKilo: BigDecimal,
    val sacos: List<Saco>,
    val muestras: List<Muestra>,
) {
    val resultado: ResultadoVenta get() = CalculoVenta.calcular(precioPorKilo, sacos, muestras)
    /** En qué se entrega el producto de esta venta (saco o caja). */
    val bulto: Bulto get() = Bulto.de(cultivo)
}

/**
 * El bulto es el conjunto que contiene los kilos del producto; cada bulto tiene un peso en kilos.
 * Ñame y tiquisque se entregan en sacos; ayote y camote en cajas. El cálculo es el mismo.
 */
enum class Bulto(val singular: String, val plural: String, private val femenino: Boolean) {
    SACO("saco", "sacos", false),
    CAJA("caja", "cajas", true);

    val titulo: String get() = singular.replaceFirstChar { it.uppercase() }
    val tituloPlural: String get() = plural.replaceFirstChar { it.uppercase() }
    /** "Nuevo saco" / "Nueva caja". */
    val nuevo: String get() = if (femenino) "Nueva" else "Nuevo"
    /** "Los sacos" / "Las cajas". */
    val los: String get() = if (femenino) "Las" else "Los"

    companion object {
        fun de(cultivo: String): Bulto = when (cultivo.trim().lowercase()) {
            "ayote", "camote" -> CAJA
            else -> SACO
        }
    }
}

object Reporte {
    private val fechaCorta = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    /** Informe simple para WhatsApp: datos de la tabla del Excel + lista de sacos. */
    fun informeSimple(venta: Venta): String {
        val r = venta.resultado
        val b = venta.bulto
        return buildString {
            appendLine("*VENTA #${venta.id} · ${venta.cultivo.uppercase()} · ${venta.fecha.format(fechaCorta)}*")
            appendLine("Precio por kilo: ${Formato.colones(r.precioPorKilo)}")
            appendLine("Kilos netos: ${Formato.decimal(r.kilosNetos)}")
            appendLine("Kilos de muestra: ${Formato.decimal(r.kilosMuestra)}")
            appendLine("Kilos castigados: ${Formato.decimal(r.kilosCastigados)}")
            appendLine("Porcentaje de castigo: ${Formato.porcentaje(r.porcentajeCastigo)}")
            appendLine("Kilos totales: ${Formato.decimal(r.kilosTotales)}")
            appendLine("*INGRESO: ${Formato.colones(r.ingreso)}*")
            appendLine("Redondeo: ${Formato.conSigno(r.diferenciaRedondeo)} kg (real ${Formato.decimal(r.pesoReal)})")
            appendLine()
            appendLine("*${b.tituloPlural} (${venta.sacos.size})* peso real → redondeo")
            venta.sacos.forEach {
                appendLine("${b.titulo} ${it.numero}: ${Formato.decimal(it.pesoReal)} → ${Formato.entero(it.redondeo)} kg")
            }
            if (venta.muestras.isNotEmpty()) {
                appendLine()
                appendLine("*Muestras (${venta.muestras.size})* peso real → redondeo · castigo")
                venta.muestras.forEach {
                    appendLine(
                        "Muestra ${it.numero}: ${Formato.decimal(it.pesoReal)} → ${Formato.entero(it.redondeo)} kg" +
                            " · castigo ${Formato.decimal(it.kilosCastigados)} kg"
                    )
                }
            }
        }.trimEnd()
    }

    /**
     * Justificación paso a paso de UNA venta, con sus propios números, para enviarla al comprador
     * y que cualquiera pueda rehacer la cuenta con una calculadora.
     */
    fun justificacion(venta: Venta): String {
        val r = venta.resultado
        val f = Formato
        val b = venta.bulto
        val sacosRed = venta.sacos.fold(BigDecimal.ZERO) { a, s -> a + s.redondeo }
        val sacosReal = venta.sacos.fold(BigDecimal.ZERO) { a, s -> a + s.pesoReal }
        val muestrasRed = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.redondeo }
        val descontados = r.kilosNetos - r.kilosTotales
        return buildString {
            appendLine("*JUSTIFICACIÓN DEL CÁLCULO*")
            appendLine("*Venta #${venta.id} · ${venta.cultivo} · ${venta.fecha.format(fechaCorta)}*")
            appendLine()
            appendLine("*1. Kilos netos (${b.plural} + muestras)*")
            appendLine("Cada ${b.singular} se redondea: desde 0.50 kg sube al kilo siguiente; menos de 0.50 baja.")
            appendLine("${b.tituloPlural} (${venta.sacos.size}): ${f.entero(sacosRed)} kg (peso real ${f.decimal(sacosReal)})")
            if (venta.muestras.isNotEmpty()) {
                appendLine("Muestras (${venta.muestras.size}): ${f.entero(muestrasRed)} kg (peso real ${f.decimal(r.kilosMuestra)})")
            }
            appendLine("Kilos netos = ${f.entero(sacosRed)} + ${f.entero(muestrasRed)} = ${f.entero(r.kilosNetos)} kg")
            appendLine()
            appendLine("*2. Porcentaje de castigo (peso REAL de las muestras)*")
            if (venta.muestras.isEmpty()) {
                appendLine("No se tomaron muestras: castigo 0 %.")
            } else {
                venta.muestras.forEach {
                    appendLine(
                        "Muestra ${it.numero}: ${f.decimal(it.kilosCastigados)} de ${f.decimal(it.pesoReal)} kg" +
                            " = ${f.porcentaje(it.porcentajeCastigo)}"
                    )
                }
                appendLine(
                    "Castigo = ${f.decimal(r.kilosCastigados)} ÷ ${f.decimal(r.kilosMuestra)} × 100" +
                        " = ${f.porcentaje(r.porcentajeCastigo)}"
                )
            }
            appendLine()
            appendLine("*3. Kilos que se descuentan*")
            appendLine("${f.entero(r.kilosNetos)} × ${f.porcentaje(r.porcentajeCastigo)} = ${f.decimal(descontados)} kg")
            appendLine()
            appendLine("*4. Kilos totales a pagar*")
            appendLine("${f.entero(r.kilosNetos)} − ${f.decimal(descontados)} = ${f.decimal(r.kilosTotales)} kg")
            appendLine()
            appendLine("*5. Ingreso*")
            appendLine("${f.decimal(r.kilosTotales)} kg × ${f.colones(r.precioPorKilo)} = *${f.colones(r.ingreso)}*")
            appendLine()
            append("Las muestras se pagan porque son parte del producto entregado. ")
            append("Se muestran 2 decimales; el cálculo usa todos los decimales.")
        }
    }

    /** Respaldo en JSON (texto) para pasarlo al Excel en casa. Claves según las columnas del Excel. */
    fun json(venta: Venta): String {
        val r = venta.resultado
        val n = Formato::json
        val sacos = venta.sacos.joinToString(",\n") {
            """    {"n": ${it.numero}, "peso": ${n(it.pesoReal)}, "redondeo": ${n(it.redondeo)}}"""
        }
        val muestras = venta.muestras.joinToString(",\n") {
            """    {"n": ${it.numero}, "peso": ${n(it.pesoReal)}, "redondeo": ${n(it.redondeo)}, "kilos_castigados": ${n(it.kilosCastigados)}}"""
        }
        return buildString {
            appendLine("{")
            appendLine("""  "id_venta": ${venta.id},""")
            appendLine("""  "cultivo": ${texto(venta.cultivo)},""")
            appendLine("""  "fecha": "${venta.fecha}",""")
            appendLine("""  "bulto": "${venta.bulto.singular}",""")
            appendLine("""  "precio_por_kilo": ${n(r.precioPorKilo)},""")
            appendLine("""  "kilos_netos": ${n(r.kilosNetos)},""")
            appendLine("""  "peso_real": ${n(r.pesoReal)},""")
            appendLine("""  "diferencia_redondeo": ${n(r.diferenciaRedondeo)},""")
            appendLine("""  "kilos_muestra": ${n(r.kilosMuestra)},""")
            appendLine("""  "kilos_castigados": ${n(r.kilosCastigados)},""")
            appendLine("""  "porcentaje_castigo": ${n(r.porcentajeCastigo)},""")
            appendLine("""  "kilos_totales": ${n(r.kilosTotales)},""")
            appendLine("""  "ingreso": ${n(r.ingreso)},""")
            appendLine("""  "bultos": [""")
            if (sacos.isNotEmpty()) appendLine(sacos)
            appendLine("""  ],""")
            appendLine("""  "muestras": [""")
            if (muestras.isNotEmpty()) appendLine(muestras)
            appendLine("""  ]""")
            append("}")
        }
    }

    private fun texto(s: String): String = buildString {
        append('"')
        s.forEach { c ->
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                else -> append(c)
            }
        }
        append('"')
    }
}
