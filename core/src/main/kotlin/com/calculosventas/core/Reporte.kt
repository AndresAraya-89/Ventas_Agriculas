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
    val total: BigDecimal,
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
    /** Castigo «% acordado»: el % que indicó el comprador (tabla castigos_acordados). */
    val castigoAcordado: BigDecimal? = null,
    /** Castigo «Kilos por quintal» (tiquisque): kilos que castiga el comprador por quintal (tabla castigos_quintal). */
    val castigoQuintal: BigDecimal? = null,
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

    /** El ingreso se baja al millar (regla de ingreso de la venta, RN-21). */
    val alMillar: Boolean get() = reglas.ingreso == RedondeoIngreso.MILLAR

    /** Los kilos totales se redondean al kilo entero antes de multiplicar por el precio (RN-26). */
    val kilosEnteros: Boolean get() = reglas.ingreso == RedondeoIngreso.KILO_ENTERO

    /** Cálculo con los datos actuales de la venta. */
    val calculoActual: ResultadoVenta get() = when (tipoCastigo) {
        TipoCastigo.MUESTRAS -> CalculoVenta.calcular(precioKilo, bultos, muestras, reglas.ingreso)
        TipoCastigo.ACORDADO -> CalculoVenta.calcularConPorcentaje(precioKilo, bultos, castigoAcordado ?: BigDecimal.ZERO, reglas.ingreso)
        TipoCastigo.NO_APLICA -> CalculoVenta.calcularConPorcentaje(precioKilo, bultos, BigDecimal.ZERO, reglas.ingreso)
        TipoCastigo.KILOS_QUINTAL ->
            CalculoVenta.calcularPorQuintal(precioKilo, bultos, castigoQuintal ?: BigDecimal.ZERO, precioQuintal, reglas.ingreso)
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
            kilosDescontados = r.kilosDescontados, kilosTotales = r.kilosTotales, total = r.total, ingreso = r.ingreso,
            diferenciaRedondeo = r.kilosNetos - actual.pesoReal,
            kilosCastigados = if (tipoCastigo == TipoCastigo.KILOS_QUINTAL) r.kilosDescontados else actual.kilosCastigados,
        )
    }

    /**
     * Venta de un cultivo con precio por quintal (en la configuración inicial, el tiquisque) o con castigo en
     * kilos por quintal: los datos con los nombres de la hoja de Excel del tiquisque (RP-07), con cualquier
     * forma de castigo (RF-59). Si no, null.
     */
    val porQuintalExcel: VentaPorQuintal?
        get() = if (!reglas.permiteQuintal && tipoCastigo != TipoCastigo.KILOS_QUINTAL) null
        else VentaPorQuintal.de(resultado, tipoCastigo, castigoQuintal ?: BigDecimal.ZERO)

    /**
     * La venta con otra forma de castigo (RF-58, RN-23): se borran los datos de castigo de la forma
     * anterior (muestras, % acordado y kilos por quintal) y queda sin resultado guardado.
     */
    fun conCastigo(nuevo: TipoCastigo): Venta =
        if (nuevo == tipoCastigo) this
        else copy(reglas = reglas.conCastigo(nuevo), muestras = emptyList(), castigoAcordado = null, castigoQuintal = null, registro = null)

    /** Registro que se guarda al tocar «Calcular». */
    fun registrar(ahora: LocalDateTime): RegistroResultado = calculoActual.let {
        RegistroResultado(it.precioPorKilo, it.kilosNetos, it.porcentajeCastigo, it.kilosDescontados, it.kilosTotales, it.total, it.ingreso, ahora)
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
    private val CIEN = BigDecimal(100)
    private val fechaCorta = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val f = Formato

    /**
     * Filas del castigo de una venta por quintal, con los nombres del Excel (RP-07): las usan las
     * pantallas y el informe, así dicen lo mismo.
     */
    fun filasCastigoExcel(q: VentaPorQuintal): List<Pair<String, String>> = when (q.forma) {
        TipoCastigo.KILOS_QUINTAL -> listOf("Castigo por quintal" to "${f.decimal(q.castigoPorQuintal)} kg")
        TipoCastigo.ACORDADO -> listOf("Castigo acordado" to f.porcentaje(q.porcentajeCastigo))
        TipoCastigo.MUESTRAS -> listOf(
            "Kilos de muestra" to "${f.decimal(q.kilosMuestra)} kg",
            "Kilos castigados en muestras" to "${f.decimal(q.kilosCastigadosMuestras)} kg",
            "Porcentaje de castigo" to f.porcentaje(q.porcentajeCastigo),
        )
        TipoCastigo.NO_APLICA -> listOf("Castigo" to "No aplica")
    }

    /**
     * Filas del informe de la venta, con los campos de la tabla del Excel que aplican a sus reglas (RF-22, RF-56):
     * las usan la pantalla del informe y el informe en PDF, así dicen lo mismo. Valores sin unidades.
     */
    fun filasInforme(venta: Venta): List<Pair<String, String>> {
        val r = venta.resultado
        val q = venta.porQuintalExcel
        return if (q != null) buildList {
            // Nombres y orden de la hoja Ingresos del Excel del tiquisque (RP-07).
            add("ID venta" to venta.id.toString())
            add("Tipo" to venta.categoria)
            add("Kilos brutos" to f.decimal(q.kilosBrutos))
            add("Quintales brutos" to f.decimal(q.quintalesBrutos))
            addAll(filasCastigoExcel(q))
            add("Kilos castigados" to f.decimal(q.kilosCastigados))
            add("Kilos netos" to f.decimal(q.kilosNetos))
            add("Quintales netos" to f.decimal(q.quintalesNetos))
            if (venta.porQuintal) add("Precio por quintal" to f.colones(venta.precioQuintal!!))
            else add("Precio por kilo" to f.colones(r.precioPorKilo))
            add("Total" to f.colones(r.total))
            add("Ingreso" to f.colones(r.ingreso))
            add("Fecha" to venta.fecha.format(fechaCorta))
        } else buildList {
            add("ID venta" to venta.id.toString())
            add("Categoría" to venta.categoria)
            if (venta.porQuintal) add("Precio por quintal (46 kg)" to f.colones(venta.precioQuintal!!))
            add("Precio (por kilo)" to f.colones(r.precioPorKilo))
            add("Kilos netos" to f.decimal(r.kilosNetos))
            when (venta.tipoCastigo) {
                TipoCastigo.MUESTRAS -> {
                    add("Kilos de muestra" to f.decimal(r.kilosMuestra))
                    add("Kilos castigados en muestras" to f.decimal(r.kilosCastigados))
                    add("Porcentaje de castigo" to f.porcentaje(r.porcentajeCastigo))
                    add("Kilos descontados" to f.decimal(r.kilosDescontados))
                }
                TipoCastigo.ACORDADO -> {
                    add("Castigo acordado" to f.porcentaje(r.porcentajeCastigo))
                    add("Kilos descontados" to f.decimal(r.kilosDescontados))
                }
                TipoCastigo.NO_APLICA -> add("Castigo" to "No aplica")
                TipoCastigo.KILOS_QUINTAL -> {}
            }
            add("Kilos totales" to f.decimal(r.kilosTotales))
            if (venta.alMillar) add("Total" to f.colones(r.total))
            add("Ingreso" to f.colones(r.ingreso))
            add("Fecha" to venta.fecha.format(fechaCorta))
        }
    }

    /**
     * Algún bulto o muestra de la venta se digitó con decimales. Si no, peso real y redondeado son iguales y no se
     * muestra la diferencia de redondeo (RF-23, RN-25).
     */
    fun hayDecimales(venta: Venta): Boolean =
        venta.bultos.any { it.conDecimales } ||
            (venta.tipoCastigo == TipoCastigo.MUESTRAS && venta.muestras.any { it.pesoReal.compareTo(it.redondeo) != 0 })

    /**
     * Con la regla «Kilos totales al kilo entero» (RN-26): los kilos totales ANTES de redondearlos (ej. 1 779.04),
     * para mostrar de dónde sale el kilo entero. Null si la venta no usa la regla o si ya salen enteros.
     */
    fun kilosTotalesSinRedondear(venta: Venta): BigDecimal? {
        if (!venta.kilosEnteros) return null
        val r = venta.resultado
        val exactos = r.kilosNetos - r.kilosNetos.multiply(r.porcentajeCastigo).divide(CIEN, MC)
        return if (exactos.compareTo(r.kilosTotales) == 0) null else exactos
    }

    /** «1 779.04 kg → 1 779.00 kg» con la regla del kilo entero; si no, solo los kilos totales. */
    internal fun conRedondeoKilos(venta: Venta, kilosTotales: BigDecimal): String =
        kilosTotalesSinRedondear(venta)?.let { "${f.decimal(it)} kg → ${f.decimal(kilosTotales)} kg" } ?: "${f.decimal(kilosTotales)} kg"

    /** Castigo del resumen ejecutivo: el que se acordó o el que se calculó con las muestras. */
    private fun lineaCastigo(venta: Venta, porcentaje: BigDecimal, castigoPorQuintal: BigDecimal?): String = when (venta.tipoCastigo) {
        TipoCastigo.MUESTRAS -> {
            val n = venta.muestras.size
            "Castigo calculado (${if (n == 0) "sin muestras" else "$n ${if (n == 1) "muestra" else "muestras"}"}): ${f.porcentaje(porcentaje)}"
        }
        TipoCastigo.ACORDADO -> "Castigo acordado: ${f.porcentaje(porcentaje)}"
        TipoCastigo.KILOS_QUINTAL -> "Castigo por quintal: ${f.decimal(castigoPorQuintal ?: BigDecimal.ZERO)} kg"
        TipoCastigo.NO_APLICA -> "Castigo: no aplica (selección manual al pesar)"
    }

    /**
     * Resumen ejecutivo para WhatsApp (RF-64): solo los datos de la venta, sin la lista de bultos ni de muestras,
     * para que el mensaje nunca se corte. La lista completa va en el informe PDF (RF-60).
     */
    fun informeSimple(venta: Venta): String {
        val r = venta.resultado
        val b = venta.tipoBulto
        val q = venta.porQuintalExcel
        val n = venta.bultos.size
        val conMuestras = venta.tipoCastigo == TipoCastigo.MUESTRAS && venta.muestras.isNotEmpty()
        val cuantos = "$n ${if (n == 1) b.singular else b.plural}" +
            if (conMuestras) " + ${venta.muestras.size} ${if (venta.muestras.size == 1) "muestra" else "muestras"}" else ""
        return buildString {
            appendLine("*VENTA #${venta.id} · ${venta.cultivo.uppercase()} · ${venta.categoria.uppercase()} · ${venta.fecha.format(fechaCorta)}*")
            if (q != null) {
                // Nombres y orden de la hoja Ingresos del Excel del tiquisque (RP-07).
                if (venta.porQuintal) appendLine("Precio por quintal: ${f.colones(venta.precioQuintal!!)}")
                else appendLine("Precio por kilo: ${f.colones(r.precioPorKilo)}")
                appendLine("Kilos brutos: ${f.decimal(q.kilosBrutos)} kg ($cuantos)")
                appendLine("Quintales brutos: ${f.decimal(q.quintalesBrutos)} qq")
                appendLine(lineaCastigo(venta, q.porcentajeCastigo, q.castigoPorQuintal))
                appendLine("Kilos castigados: ${f.decimal(q.kilosCastigados)} kg")
                appendLine("Kilos netos: ${f.decimal(q.kilosNetos)} kg")
                appendLine("Quintales netos: ${f.decimal(q.quintalesNetos)} qq")
                appendLine("Total: ${f.colones(r.total)}")
            } else {
                appendLine("Precio por kilo: ${f.colones(r.precioPorKilo)}")
                appendLine("Kilos netos: ${f.decimal(r.kilosNetos)} kg ($cuantos)")
                appendLine(lineaCastigo(venta, r.porcentajeCastigo, null))
                if (venta.tipoCastigo != TipoCastigo.NO_APLICA) appendLine("Kilos descontados: ${f.decimal(r.kilosDescontados)} kg")
                appendLine("Kilos totales: ${f.decimal(r.kilosTotales)} kg")
                if (venta.alMillar) appendLine("Total: ${f.colones(r.total)}")
            }
            appendLine("*INGRESO: ${f.colones(r.ingreso)}*" + if (venta.alMillar) " (bajado al millar)" else "")
            appendLine()
            append("_La lista de los $cuantos va en el informe PDF._")
        }
    }

    /**
     * Pasos de la justificación de UNA venta, con sus propios números, para que cualquiera
     * pueda rehacer la cuenta con una calculadora.
     */
    fun pasosJustificacion(venta: Venta): List<PasoJustificacion> {
        venta.porQuintalExcel?.let { return pasosPorQuintal(venta, it) }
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

        // 2-4. Castigo. Con «kilo entero» (RN-26) primero se muestra la cuenta exacta y luego el redondeo.
        val sinRedondear = kilosTotalesSinRedondear(venta)
        val descontadosExactos = sinRedondear?.let { r.kilosNetos - it } ?: r.kilosDescontados
        val restaCastigo = "${f.entero(r.kilosNetos)} − ${f.decimal(descontadosExactos)} = ${conRedondeoKilos(venta, r.kilosTotales)}"
        val explicaTotales = "Kilos netos menos lo castigado: lo que realmente se compra." + (sinRedondear?.let {
            " Se redondea al kilo entero (desde 0.50 sube; menos de 0.50 baja), así no se pagan fracciones de kilo: " +
                "los kilos descontados quedan en ${f.entero(r.kilosNetos)} − ${f.entero(r.kilosTotales)} = ${f.decimal(r.kilosDescontados)} kg."
        } ?: "")
        when (venta.tipoCastigo) {
            TipoCastigo.MUESTRAS -> {
                pasos += pasoPorcentajeMuestras(venta, r)
                pasos += PasoJustificacion(
                    "Kilos que se descuentan",
                    "${f.entero(r.kilosNetos)} × ${f.porcentaje(r.porcentajeCastigo)} = ${f.decimal(descontadosExactos)} kg",
                    "El porcentaje se aplica a los kilos netos, que incluyen las muestras porque también se pagan.",
                )
                pasos += PasoJustificacion("Kilos totales a pagar", restaCastigo, explicaTotales)
            }
            TipoCastigo.ACORDADO -> {
                pasos += PasoJustificacion(
                    "Kilos que se descuentan",
                    "${f.entero(r.kilosNetos)} × ${f.porcentaje(r.porcentajeCastigo)} = ${f.decimal(descontadosExactos)} kg",
                    "El castigo de ${f.porcentaje(r.porcentajeCastigo)} lo indicó el comprador y se aceptó en la negociación; no se pesan muestras.",
                )
                pasos += PasoJustificacion("Kilos totales a pagar", restaCastigo, explicaTotales)
            }
            TipoCastigo.NO_APLICA -> pasos += PasoJustificacion(
                "Kilos totales a pagar",
                "${f.entero(r.kilosTotales)} kg (sin castigo)",
                "No aplica castigo: el producto se selecciona a mano al pesarlo, así que se pagan todos los kilos netos.",
            )
            TipoCastigo.KILOS_QUINTAL -> {} // Se justifica aparte, con los nombres del Excel (pasosPorQuintal).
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
            listOf("Comprobación: ${f.decimal(r.kilosTotales)} kg ÷ 46 = ${f.decimal(quintales)} quintales × ${f.colones(venta.precioQuintal!!)} = ${f.colones(r.total)}")
        } else emptyList()
        pasos += PasoJustificacion(
            if (venta.alMillar) "Total" else "Ingreso",
            "${f.decimal(r.kilosTotales)} kg × ${f.colones(r.precioPorKilo)} = ${f.colones(r.total)}",
            "Kilos totales por el precio acordado por kilo para la categoría ${venta.categoria.lowercase()}.",
            detalleQuintal,
        )
        pasoMillar(venta, r)?.let { pasos += it }
        return pasos
    }

    /** % de castigo de las muestras, con el detalle de cada una (dos pesadas, peso real). */
    private fun pasoPorcentajeMuestras(venta: Venta, r: ResultadoVenta): PasoJustificacion =
        if (venta.muestras.isEmpty()) PasoJustificacion(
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

    /** Venta por quintal: los pasos de la hoja Ingresos del Excel del tiquisque con cualquier forma de castigo (RN-20, RP-07, RF-59). */
    private fun pasosPorQuintal(venta: Venta, q: VentaPorQuintal): List<PasoJustificacion> {
        val r = venta.resultado
        val b = venta.tipoBulto
        val categoria = venta.categoria.lowercase()
        val sacos = venta.bultos.fold(BigDecimal.ZERO) { a, s -> a + s.redondeo }
        val muestras = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.redondeo }
        val redondeo = "Cada ${b.singular} se redondea: desde 0.50 kg sube al kilo siguiente; menos de 0.50 baja. " +
            "Peso real ${f.decimal(r.pesoReal)} kg; redondeo ${f.conSigno(r.diferenciaRedondeo)} kg."
        val conMuestras = q.forma == TipoCastigo.MUESTRAS
        val pasos = mutableListOf(
            if (conMuestras) PasoJustificacion(
                "Kilos brutos",
                "${f.entero(sacos)} + ${f.entero(muestras)} = ${f.decimal(q.kilosBrutos)} kg",
                "Suma de los ${b.plural} y de los ${b.plural} de muestra, que el comprador también se lleva y se pagan. $redondeo",
                listOf(
                    "${b.tituloPlural} (${venta.bultos.size}): ${f.entero(sacos)} kg",
                    "Muestras (${venta.muestras.size}): ${f.entero(muestras)} kg (peso real ${f.decimal(q.kilosMuestra)})",
                ),
            ) else PasoJustificacion(
                "Kilos brutos",
                "${b.tituloPlural} (${venta.bultos.size}) = ${f.decimal(q.kilosBrutos)} kg",
                "Suma de los ${b.plural}. $redondeo",
            ),
            PasoJustificacion(
                "Quintales brutos",
                "${f.decimal(q.kilosBrutos)} ÷ 46 = ${f.decimal(q.quintalesBrutos)} qq",
                "Un quintal (qq) son 46 kg.",
            ),
        )
        // Con «kilo entero» (RN-26) los castigados se muestran exactos y los kilos netos se redondean después.
        val sinRedondear = kilosTotalesSinRedondear(venta)
        val castigadosExactos = sinRedondear?.let { q.kilosBrutos - it } ?: q.kilosCastigados
        val porPorcentaje = "${f.decimal(q.kilosBrutos)} × ${f.porcentaje(q.porcentajeCastigo)} = ${f.decimal(castigadosExactos)} kg"
        when (q.forma) {
            TipoCastigo.KILOS_QUINTAL -> pasos += PasoJustificacion(
                "Kilos castigados",
                "${f.decimal(q.quintalesBrutos)} qq × ${f.decimal(q.castigoPorQuintal)} kg = ${f.decimal(castigadosExactos)} kg",
                "El comprador castiga ${f.decimal(q.castigoPorQuintal)} kg por cada quintal; se acordó en la negociación y no se pesan muestras.",
            )
            TipoCastigo.ACORDADO -> pasos += PasoJustificacion(
                "Kilos castigados", porPorcentaje,
                "El castigo de ${f.porcentaje(q.porcentajeCastigo)} lo indicó el comprador y se aceptó en la negociación; no se pesan muestras.",
            )
            TipoCastigo.MUESTRAS -> {
                pasos += pasoPorcentajeMuestras(venta, r)
                pasos += PasoJustificacion(
                    "Kilos castigados", porPorcentaje,
                    "El % de las muestras se aplica a los kilos brutos, que incluyen los ${b.plural} de muestra.",
                )
            }
            TipoCastigo.NO_APLICA -> pasos += PasoJustificacion(
                "Kilos castigados", "0.00 kg", "No aplica castigo: se pagan todos los kilos brutos.",
            )
        }
        pasos += listOf(
            PasoJustificacion(
                "Kilos netos",
                "${f.decimal(q.kilosBrutos)} − ${f.decimal(castigadosExactos)} = ${conRedondeoKilos(venta, q.kilosNetos)}",
                "Kilos brutos menos los castigados: lo que realmente se compra." + (sinRedondear?.let {
                    " Se redondea al kilo entero (desde 0.50 sube; menos de 0.50 baja): los kilos castigados quedan en ${f.decimal(q.kilosCastigados)} kg."
                } ?: ""),
            ),
            PasoJustificacion(
                "Quintales netos",
                "${f.decimal(q.kilosNetos)} ÷ 46 = ${f.decimal(q.quintalesNetos)} qq",
                "Los kilos netos pasados a quintales.",
            ),
        )
        val titulo = if (venta.alMillar) "Total" else "Ingreso"
        pasos += if (venta.porQuintal) PasoJustificacion(
            titulo,
            "${f.decimal(q.quintalesNetos)} qq × ${f.colones(venta.precioQuintal!!)} = ${f.colones(r.total)}",
            "Quintales netos por el precio del quintal de $categoria.",
        ) else PasoJustificacion(
            titulo,
            "${f.decimal(q.kilosNetos)} kg × ${f.colones(r.precioPorKilo)} = ${f.colones(r.total)}",
            "Kilos netos por el precio por kilo de $categoria.",
        )
        pasoMillar(venta, r)?.let { pasos += it }
        return pasos
    }

    /** Con la regla «Bajado al millar»: del total exacto al ingreso que se cobra (RN-21). */
    private fun pasoMillar(venta: Venta, r: ResultadoVenta): PasoJustificacion? =
        if (!venta.alMillar) null else PasoJustificacion(
            "Ingreso bajado al millar",
            "${f.colones(r.total)} → ${f.colones(r.ingreso)}",
            "Se cortan los cientos y los decimales, sin subir al millar siguiente, porque casi siempre se paga de contado.",
        )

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
        val q = venta.porQuintalExcel
        return buildString {
            appendLine("{")
            appendLine("""  "id_venta": ${venta.id},""")
            appendLine("""  "cultivo": ${texto(venta.cultivo)},""")
            appendLine("""  "fecha": "${venta.fecha}",""")
            appendLine("""  "categoria": ${texto(venta.categoria)},""")
            appendLine("""  "bulto": "${venta.tipoBulto.singular}",""")
            appendLine("""  "castigo": "${venta.tipoCastigo.clave}",""")
            appendLine("""  "redondeo_ingreso": "${venta.reglas.ingreso.clave}",""")
            if (q != null) {
                // Claves de la hoja Ingresos del Excel del tiquisque (RP-07).
                appendLine("""  "kilos_brutos": ${n(q.kilosBrutos)},""")
                appendLine("""  "peso_real": ${n(r.pesoReal)},""")
                appendLine("""  "diferencia_redondeo": ${n(r.diferenciaRedondeo)},""")
                appendLine("""  "quintales_brutos": ${n(q.quintalesBrutos)},""")
                // Con muestras o % acordado, el castigo por quintal equivalente (% × 46 ÷ 100) da en el Excel los mismos kilos castigados.
                appendLine("""  "castigo_por_quintal": ${n(q.castigoPorQuintal)},""")
                appendLine("""  "porcentaje_castigo": ${n(q.porcentajeCastigo)},""")
                if (q.forma == TipoCastigo.MUESTRAS) {
                    appendLine("""  "kilos_muestra": ${n(q.kilosMuestra)},""")
                    appendLine("""  "kilos_castigados_muestras": ${n(q.kilosCastigadosMuestras)},""")
                }
                appendLine("""  "kilos_castigados": ${n(q.kilosCastigados)},""")
                appendLine("""  "kilos_netos": ${n(q.kilosNetos)},""")
                appendLine("""  "quintales_netos": ${n(q.quintalesNetos)},""")
                appendLine("""  "precio_quintal": ${if (venta.porQuintal) n(venta.precioQuintal!!) else "null"},""")
                appendLine("""  "precio_por_kilo": ${n(r.precioPorKilo)},""")
                appendLine("""  "total": ${n(r.total)},""")
                appendLine("""  "ingreso": ${n(r.ingreso)},""")
                lista("bultos", bultos, ultima = false)
                lista("muestras", muestras, ultima = true)
                append("}")
                return@buildString
            }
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
            appendLine("""  "total": ${n(r.total)},""")
            appendLine("""  "ingreso": ${n(r.ingreso)},""")
            lista("bultos", bultos, ultima = false)
            lista("muestras", muestras, ultima = true)
            append("}")
        }
    }

    /** Lista del JSON: `[]` si está vacía; si no, un elemento por línea. */
    private fun StringBuilder.lista(nombre: String, elementos: String, ultima: Boolean) {
        val coma = if (ultima) "" else ","
        if (elementos.isEmpty()) appendLine("""  "$nombre": []$coma""")
        else { appendLine("""  "$nombre": ["""); appendLine(elementos); appendLine("""  ]$coma""") }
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
