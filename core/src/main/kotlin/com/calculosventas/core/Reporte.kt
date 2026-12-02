package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Copia del resultado que se guarda al tocar «Calcular» (tabla resultados_venta, RF-40).
 * Es la referencia ante el comprador: si las reglas cambian después, la venta sigue mostrando estos montos.
 */
data class RegistroResultado(
    val precioKilo: BigDecimal,
    val kilosNetos: BigDecimal,
    val porcentajeCastigo: BigDecimal,
    val kilosDescontados: BigDecimal,
    val kilosTotales: BigDecimal,
    val ingreso: BigDecimal,
    val fechaCalculo: LocalDateTime,
)

data class Venta(
    val id: Long,
    val cultivo: String,
    val fecha: LocalDate,
    /** Precio tal como lo dio el comprador: por kilo o por quintal, según [unidadPrecio]. */
    val precio: BigDecimal,
    val bultos: List<Bulto>,
    val muestras: List<Muestra>,
    val unidadPrecio: UnidadPrecio = UnidadPrecio.KILO,
    /** Tiquisque: % de castigo que indicó el comprador (tabla castigos_acordados). */
    val castigoAcordado: BigDecimal? = null,
    /** Primera, Segunda o Tercera: justifica el precio de la venta. */
    val categoria: String = CATEGORIAS.first(),
    /** Resultado guardado al calcular; si existe, manda sobre el cálculo en vivo. */
    val registro: RegistroResultado? = null,
    /** Copia de las reglas del cultivo al crear la venta (RF-42): el cálculo nunca decide por el nombre. */
    val reglas: ReglasVenta,
) {
    /** En qué se entrega el producto de esta venta (saco o caja). */
    val tipoBulto: TipoBulto get() = reglas.bulto
    val tipoCastigo: TipoCastigo get() = reglas.castigo
    val porQuintal: Boolean get() = unidadPrecio == UnidadPrecio.QUINTAL && reglas.permiteQuintal

    /** Precio del quintal (46 kg) cuando la venta es por quintal. */
    val precioQuintal: BigDecimal? get() = if (porQuintal) precio else null

    /** Precio por kilo que se usa en el cálculo (con todos los decimales). */
    val precioKilo: BigDecimal get() = if (porQuintal) precioKiloDesdeQuintal(precio) else precio

    /** Cálculo con los datos actuales de la venta. */
    val calculoActual: ResultadoVenta get() = when (tipoCastigo) {
        TipoCastigo.MUESTRAS -> CalculoVenta.calcular(precioKilo, bultos, muestras)
        TipoCastigo.ACORDADO -> CalculoVenta.calcularConPorcentaje(precioKilo, bultos, castigoAcordado ?: BigDecimal.ZERO)
        TipoCastigo.NO_APLICA -> CalculoVenta.calcularConPorcentaje(precioKilo, bultos, BigDecimal.ZERO)
    }

    /**
     * Resultado de la venta: el registro guardado si existe (RN-13); si no, el cálculo actual.
     * Los pesos reales y las muestras siempre salen de las listas, porque no dependen de las reglas.
     */
    val resultado: ResultadoVenta get() {
        val actual = calculoActual
        val r = registro ?: return actual
        return actual.copy(
            precioPorKilo = r.precioKilo, kilosNetos = r.kilosNetos, porcentajeCastigo = r.porcentajeCastigo,
            kilosDescontados = r.kilosDescontados, kilosTotales = r.kilosTotales, ingreso = r.ingreso,
            diferenciaRedondeo = r.kilosNetos - actual.pesoReal,
        )
    }

    /** Registro que se guarda al tocar «Calcular». */
    fun registrar(ahora: LocalDateTime): RegistroResultado = calculoActual.let {
        RegistroResultado(it.precioPorKilo, it.kilosNetos, it.porcentajeCastigo, it.kilosDescontados, it.kilosTotales, it.ingreso, ahora)
    }
}

/**
 * El bulto es el conjunto que contiene los kilos del producto; cada bulto tiene un peso en kilos.
 * Cada cultivo tiene su regla de bulto (en la configuración inicial: ñame y tiquisque en sacos, ayote y camote en cajas).
 */
enum class TipoBulto(val singular: String, val plural: String, private val femenino: Boolean) {
    SACO("saco", "sacos", false),
    CAJA("caja", "cajas", true);

    /** Clave de la regla en el catálogo (tabla reglas). */
    val clave: String get() = singular
    val titulo: String get() = singular.replaceFirstChar { it.uppercase() }
    val tituloPlural: String get() = plural.replaceFirstChar { it.uppercase() }
    /** "Nuevo saco" / "Nueva caja". */
    val nuevo: String get() = if (femenino) "Nueva" else "Nuevo"
    /** "Los sacos" / "Las cajas". */
    val los: String get() = if (femenino) "Las" else "Los"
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
        val b = venta.tipoBulto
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
                    appendLine("Kilos castigados en muestras: ${f.decimal(r.kilosCastigados)}")
                    appendLine("Porcentaje de castigo: ${f.porcentaje(r.porcentajeCastigo)}")
                    appendLine("Kilos descontados: ${f.decimal(r.kilosDescontados)}")
                }
                TipoCastigo.ACORDADO -> {
                    appendLine("Castigo acordado: ${f.porcentaje(r.porcentajeCastigo)}")
                    appendLine("Kilos descontados: ${f.decimal(r.kilosDescontados)}")
                }
                TipoCastigo.NO_APLICA -> appendLine("Castigo: no aplica (selección manual al pesar)")
            }
            appendLine("Kilos totales: ${f.decimal(r.kilosTotales)}")
            appendLine("*INGRESO: ${f.colones(r.ingreso)}*")
            appendLine("Redondeo: ${f.conSigno(r.diferenciaRedondeo)} kg (real ${f.decimal(r.pesoReal)})")
            appendLine()
            appendLine("*${b.tituloPlural} (${venta.bultos.size})* peso real → redondeo")
            venta.bultos.forEach {
                appendLine("${b.titulo} ${it.numero}: ${f.decimal(it.pesoReal)} → ${f.entero(it.redondeo)} kg")
            }
            if (venta.tipoCastigo == TipoCastigo.MUESTRAS && venta.muestras.isNotEmpty()) {
                appendLine()
                appendLine("*Muestras (${venta.muestras.size})* peso real → redondeo · castigo (real − limpio)")
                venta.muestras.forEach {
                    appendLine(
                        "Muestra ${it.numero}: ${f.decimal(it.pesoReal)} → ${f.entero(it.redondeo)} kg" +
                            " · castigo ${f.decimal(it.pesoReal)} − ${f.decimal(it.pesoLimpio)} = ${f.decimal(it.kilosCastigados)} kg"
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
        val b = venta.tipoBulto
        val sacosRed = venta.bultos.fold(BigDecimal.ZERO) { a, s -> a + s.redondeo }
        val sacosReal = venta.bultos.fold(BigDecimal.ZERO) { a, s -> a + s.pesoReal }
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
                    "${b.tituloPlural} (${venta.bultos.size}): ${f.entero(sacosRed)} kg (peso real ${f.decimal(sacosReal)})",
                    "Muestras (${venta.muestras.size}): ${f.entero(muestrasRed)} kg (peso real ${f.decimal(r.kilosMuestra)})",
                ),
            )
        } else {
            pasos += PasoJustificacion(
                "Kilos netos: ${b.plural}",
                "${b.tituloPlural} (${venta.bultos.size}) = ${f.entero(r.kilosNetos)} kg",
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
                    "${f.decimal(r.kilosCastigados)} × 100 ÷ ${f.decimal(r.kilosMuestra)} = ${f.porcentaje(r.porcentajeCastigo)}",
                    "Kilos castigados × 100 ÷ peso REAL de las muestras. Cada muestra se pesa, se apartan los castigados, " +
                        "se limpia de tierra y se vuelve a pesar: lo castigado es la diferencia entre las dos pesadas. " +
                        "La muestra representa el lote: lo castigado en ella se aplica en la misma proporción al total.",
                    venta.muestras.map {
                        "Muestra ${it.numero}: ${f.decimal(it.pesoReal)} − ${f.decimal(it.pesoLimpio)} = ${f.decimal(it.kilosCastigados)} kg castigados" +
                            " → ${f.decimal(it.kilosCastigados)} × 100 ÷ ${f.decimal(it.pesoReal)} = ${f.porcentaje(it.porcentajeCastigo)}"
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
        val bultos = venta.bultos.joinToString(",\n") {
            """    {"n": ${it.numero}, "peso": ${n(it.pesoReal)}, "redondeo": ${n(it.redondeo)}}"""
        }
        val muestras = if (venta.tipoCastigo != TipoCastigo.MUESTRAS) "" else venta.muestras.joinToString(",\n") {
            """    {"n": ${it.numero}, "peso": ${n(it.pesoReal)}, "redondeo": ${n(it.redondeo)}, "peso_limpio": ${n(it.pesoLimpio)}, "kilos_castigados": ${n(it.kilosCastigados)}}"""
        }
        return buildString {
            appendLine("{")
            appendLine("""  "id_venta": ${venta.id},""")
            appendLine("""  "cultivo": ${texto(venta.cultivo)},""")
            appendLine("""  "fecha": "${venta.fecha}",""")
            appendLine("""  "categoria": ${texto(venta.categoria)},""")
            appendLine("""  "bulto": "${venta.tipoBulto.singular}",""")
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
            if (bultos.isNotEmpty()) appendLine(bultos)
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
