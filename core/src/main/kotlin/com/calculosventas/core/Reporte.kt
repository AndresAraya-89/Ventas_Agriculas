package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class Venta(
    val id: Long,
    val cultivo: String,
    val fecha: LocalDate,
    /** Precio por kilo digitado (se usa cuando no hay precio por quintal). */
    val precioPorKilo: BigDecimal,
    val sacos: List<Saco>,
    val muestras: List<Muestra>,
    /** Tiquisque: precio del quintal (46 kg). Si existe, el precio por kilo sale de él. */
    val precioQuintal: BigDecimal? = null,
    /** Tiquisque: % de castigo que indicó el comprador. */
    val castigoAcordado: BigDecimal? = null,
    /** Primera, Segunda o Tercera: justifica el precio de la venta. */
    val categoria: String = CATEGORIAS.first(),
) {
    /** En qué se entrega el producto de esta venta (saco o caja). */
    val bulto: Bulto get() = Bulto.de(cultivo)
    val tipoCastigo: TipoCastigo get() = Reglas.castigoDe(cultivo)
    val porQuintal: Boolean get() = precioQuintal != null && Reglas.permiteQuintal(cultivo)

    /** Precio por kilo que se usa en el cálculo (con todos los decimales). */
    val precioKilo: BigDecimal get() = if (porQuintal) precioKiloDesdeQuintal(precioQuintal!!) else precioPorKilo

    val resultado: ResultadoVenta get() = when (tipoCastigo) {
        TipoCastigo.MUESTRAS -> CalculoVenta.calcular(precioKilo, sacos, muestras)
        TipoCastigo.ACORDADO -> CalculoVenta.calcularConPorcentaje(precioKilo, sacos, castigoAcordado ?: BigDecimal.ZERO)
        TipoCastigo.NO_APLICA -> CalculoVenta.calcularConPorcentaje(precioKilo, sacos, BigDecimal.ZERO)
    }
}

/**
 * El bulto es el conjunto que contiene los kilos del producto; cada bulto tiene un peso en kilos.
 * Ñame y tiquisque se entregan en sacos; ayote y camote en cajas.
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

/** Un paso de la justificación: lo usa la pantalla y el texto de WhatsApp. */
data class PasoJustificacion(
    val titulo: String,
    val formula: String,
    val explicacion: String,
    val detalle: List<String> = emptyList(),
)

object Reporte {
    private val fechaCorta = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val f = Formato

    /** Informe simple para WhatsApp: datos de la tabla del Excel + lista de bultos. */
    fun informeSimple(venta: Venta): String {
        val r = venta.resultado
        val b = venta.bulto
        return buildString {
            appendLine("*VENTA #${venta.id} · ${venta.cultivo.uppercase()} · ${venta.categoria.uppercase()} · ${venta.fecha.format(fechaCorta)}*")
            if (venta.porQuintal) {
                appendLine("Precio por quintal (46 kg): ${f.colones(venta.precioQuintal!!)}")
                appendLine("Precio por kilo: ${f.colones(r.precioPorKilo)} (quintal ÷ 46)")
            } else {
                appendLine("Precio por kilo: ${f.colones(r.precioPorKilo)}")
            }
            appendLine("Kilos netos: ${f.decimal(r.kilosNetos)}")
            when (venta.tipoCastigo) {
                TipoCastigo.MUESTRAS -> {
                    appendLine("Kilos de muestra: ${f.decimal(r.kilosMuestra)}")
                    appendLine("Kilos castigados: ${f.decimal(r.kilosCastigados)}")
                    appendLine("Porcentaje de castigo: ${f.porcentaje(r.porcentajeCastigo)}")
                }
                TipoCastigo.ACORDADO -> {
                    appendLine("Castigo acordado: ${f.porcentaje(r.porcentajeCastigo)}")
                    appendLine("Kilos castigados: ${f.decimal(r.kilosDescontados)}")
                }
                TipoCastigo.NO_APLICA -> appendLine("Castigo: no aplica (selección manual al pesar)")
            }
            appendLine("Kilos totales: ${f.decimal(r.kilosTotales)}")
            appendLine("*INGRESO: ${f.colones(r.ingreso)}*")
            appendLine("Redondeo: ${f.conSigno(r.diferenciaRedondeo)} kg (real ${f.decimal(r.pesoReal)})")
            appendLine()
            appendLine("*${b.tituloPlural} (${venta.sacos.size})* peso real → redondeo")
            venta.sacos.forEach {
                appendLine("${b.titulo} ${it.numero}: ${f.decimal(it.pesoReal)} → ${f.entero(it.redondeo)} kg")
            }
            if (venta.tipoCastigo == TipoCastigo.MUESTRAS && venta.muestras.isNotEmpty()) {
                appendLine()
                appendLine("*Muestras (${venta.muestras.size})* peso real → redondeo · castigo")
                venta.muestras.forEach {
                    appendLine(
                        "Muestra ${it.numero}: ${f.decimal(it.pesoReal)} → ${f.entero(it.redondeo)} kg" +
                            " · castigo ${f.decimal(it.kilosCastigados)} kg"
                    )
                }
            }
        }.trimEnd()
    }

    /**
     * Pasos de la justificación de UNA venta, con sus propios números, para que cualquiera
     * pueda rehacer la cuenta con una calculadora.
     */
    fun pasosJustificacion(venta: Venta): List<PasoJustificacion> {
        val r = venta.resultado
        val b = venta.bulto
        val sacosRed = venta.sacos.fold(BigDecimal.ZERO) { a, s -> a + s.redondeo }
        val sacosReal = venta.sacos.fold(BigDecimal.ZERO) { a, s -> a + s.pesoReal }
        val muestrasRed = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.redondeo }
        val regla = "Cada ${b.singular} se redondea: desde 0.50 kg sube al kilo siguiente; menos de 0.50 baja."
        val redondeo = "Peso real ${f.decimal(r.pesoReal)} kg; redondeo ${f.conSigno(r.diferenciaRedondeo)} kg."
        val pasos = mutableListOf<PasoJustificacion>()

        // 1. Kilos netos
        if (venta.tipoCastigo == TipoCastigo.MUESTRAS) {
            pasos += PasoJustificacion(
                "Kilos netos: ${b.plural} + muestras",
                "${f.entero(sacosRed)} + ${f.entero(muestrasRed)} = ${f.entero(r.kilosNetos)} kg",
                "$regla Las muestras también se pagan. $redondeo",
                listOf(
                    "${b.tituloPlural} (${venta.sacos.size}): ${f.entero(sacosRed)} kg (peso real ${f.decimal(sacosReal)})",
                    "Muestras (${venta.muestras.size}): ${f.entero(muestrasRed)} kg (peso real ${f.decimal(r.kilosMuestra)})",
                ),
            )
        } else {
            pasos += PasoJustificacion(
                "Kilos netos: ${b.plural}",
                "${b.tituloPlural} (${venta.sacos.size}) = ${f.entero(r.kilosNetos)} kg",
                "$regla $redondeo",
            )
        }

        // 2-4. Castigo
        val restaCastigo = "${f.entero(r.kilosNetos)} − ${f.decimal(r.kilosDescontados)} = ${f.decimal(r.kilosTotales)} kg"
        when (venta.tipoCastigo) {
            TipoCastigo.MUESTRAS -> {
                pasos += if (venta.muestras.isEmpty()) PasoJustificacion(
                    "Porcentaje de castigo", "0.00 %", "No se tomaron muestras, por eso no hay castigo.",
                ) else PasoJustificacion(
                    "Porcentaje de castigo",
                    "${f.decimal(r.kilosCastigados)} ÷ ${f.decimal(r.kilosMuestra)} × 100 = ${f.porcentaje(r.porcentajeCastigo)}",
                    "Se usa el peso REAL de las muestras. La muestra representa el lote: lo castigado en ella se aplica en la misma proporción al total.",
                    venta.muestras.map {
                        "Muestra ${it.numero}: ${f.decimal(it.kilosCastigados)} de ${f.decimal(it.pesoReal)} kg = ${f.porcentaje(it.porcentajeCastigo)}"
                    },
                )
                pasos += PasoJustificacion(
                    "Kilos que se descuentan",
                    "${f.entero(r.kilosNetos)} × ${f.porcentaje(r.porcentajeCastigo)} = ${f.decimal(r.kilosDescontados)} kg",
                    "El porcentaje se aplica a los kilos netos, que incluyen las muestras porque también se pagan.",
                )
                pasos += PasoJustificacion("Kilos totales a pagar", restaCastigo, "Kilos netos menos lo castigado: lo que realmente se compra.")
            }
            TipoCastigo.ACORDADO -> {
                pasos += PasoJustificacion(
                    "Kilos que se descuentan",
                    "${f.entero(r.kilosNetos)} × ${f.porcentaje(r.porcentajeCastigo)} = ${f.decimal(r.kilosDescontados)} kg",
                    "El castigo de ${f.porcentaje(r.porcentajeCastigo)} lo indicó el comprador y se aceptó en la negociación; no se pesan muestras.",
                )
                pasos += PasoJustificacion("Kilos totales a pagar", restaCastigo, "Kilos netos menos lo castigado: lo que realmente se compra.")
            }
            TipoCastigo.NO_APLICA -> pasos += PasoJustificacion(
                "Kilos totales a pagar",
                "${f.entero(r.kilosTotales)} kg (sin castigo)",
                "No aplica castigo: el producto se selecciona a mano al pesarlo, así que se pagan todos los kilos netos.",
            )
        }

        // Precio por kilo desde el quintal
        if (venta.porQuintal) {
            pasos += PasoJustificacion(
                "Precio por kilo",
                "${f.colones(venta.precioQuintal!!)} ÷ 46 = ${f.colones(r.precioPorKilo)}",
                "El comprador dio el precio del quintal (46 kg) de ${venta.categoria.lowercase()}. Para el cálculo se usan todos los decimales del precio por kilo.",
            )
        }

        // Ingreso
        val detalleQuintal = if (venta.porQuintal) {
            val quintales = r.kilosTotales.divide(KILOS_POR_QUINTAL, MC)
            listOf("Comprobación: ${f.decimal(r.kilosTotales)} kg ÷ 46 = ${f.decimal(quintales)} quintales × ${f.colones(venta.precioQuintal!!)} = ${f.colones(r.ingreso)}")
        } else emptyList()
        pasos += PasoJustificacion(
            "Ingreso",
            "${f.decimal(r.kilosTotales)} kg × ${f.colones(r.precioPorKilo)} = ${f.colones(r.ingreso)}",
            "Kilos totales por el precio acordado por kilo para la categoría ${venta.categoria.lowercase()}.",
            detalleQuintal,
        )
        return pasos
    }

    /** Justificación como texto para enviarla al comprador por WhatsApp. */
    fun justificacion(venta: Venta): String {
        val r = venta.resultado
        return buildString {
            appendLine("*JUSTIFICACIÓN DEL CÁLCULO*")
            appendLine("*Venta #${venta.id} · ${venta.cultivo} de ${venta.categoria.lowercase()} · ${venta.fecha.format(fechaCorta)}*")
            pasosJustificacion(venta).forEachIndexed { i, p ->
                appendLine()
                appendLine("*${i + 1}. ${p.titulo}*")
                appendLine(p.explicacion)
                p.detalle.forEach { appendLine(it) }
                appendLine(p.formula)
            }
            appendLine()
            appendLine("*Le deben pagar: ${f.colones(r.ingreso)}*")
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
        val muestras = if (venta.tipoCastigo != TipoCastigo.MUESTRAS) "" else venta.muestras.joinToString(",\n") {
            """    {"n": ${it.numero}, "peso": ${n(it.pesoReal)}, "redondeo": ${n(it.redondeo)}, "kilos_castigados": ${n(it.kilosCastigados)}}"""
        }
        return buildString {
            appendLine("{")
            appendLine("""  "id_venta": ${venta.id},""")
            appendLine("""  "cultivo": ${texto(venta.cultivo)},""")
            appendLine("""  "fecha": "${venta.fecha}",""")
            appendLine("""  "categoria": ${texto(venta.categoria)},""")
            appendLine("""  "bulto": "${venta.bulto.singular}",""")
            appendLine("""  "castigo": "${venta.tipoCastigo.clave}",""")
            appendLine("""  "precio_quintal": ${if (venta.porQuintal) n(venta.precioQuintal!!) else "null"},""")
            appendLine("""  "precio_por_kilo": ${n(r.precioPorKilo)},""")
            appendLine("""  "kilos_netos": ${n(r.kilosNetos)},""")
            appendLine("""  "peso_real": ${n(r.pesoReal)},""")
            appendLine("""  "diferencia_redondeo": ${n(r.diferenciaRedondeo)},""")
            appendLine("""  "kilos_muestra": ${n(r.kilosMuestra)},""")
            appendLine("""  "kilos_castigados": ${n(r.kilosCastigados)},""")
            appendLine("""  "porcentaje_castigo": ${n(r.porcentajeCastigo)},""")
            appendLine("""  "kilos_descontados": ${n(r.kilosDescontados)},""")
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
