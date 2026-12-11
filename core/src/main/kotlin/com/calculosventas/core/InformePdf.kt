package com.calculosventas.core

import java.math.BigDecimal
import java.text.Normalizer
import java.time.format.DateTimeFormatter

/**
 * Lista de 10 bultos del informe en PDF (RN-24): «Sacos 1 al 10», «Sacos 11 al 20»…
 * [acumulado] = suma de los kilos redondeados desde el primer bulto hasta el último de esta lista.
 */
data class BloqueBultos(
    val desde: Int,
    val hasta: Int,
    val bultos: List<Bulto>,
    val sumaReal: BigDecimal,
    val sumaRedondeo: BigDecimal,
    val acumulado: BigDecimal,
)

/** El bloque de 10 que se está llenando al registrar bultos (RF-62). [lleva] va de 0 a 9. */
data class BloqueEnCurso(val desde: Int, val hasta: Int, val lleva: Int, val suma: BigDecimal)

/** Bultos agrupados de 10 en 10 según su número (RN-24): pantalla de bultos, «Sumas de 10 en 10» y PDF. */
object Bloques {
    const val TAMANO = 10

    /** Bloques con suma de kilos redondeados y acumulado. El último puede tener menos de 10 (en curso). */
    fun de(bultos: List<Bulto>): List<BloqueBultos> {
        var acumulado = BigDecimal.ZERO
        return bultos.sortedBy { it.numero }.chunked(TAMANO).map { lista ->
            val real = lista.fold(BigDecimal.ZERO) { a, b -> a + b.pesoReal }
            val red = lista.fold(BigDecimal.ZERO) { a, b -> a + b.redondeo }
            acumulado += red
            BloqueBultos(lista.first().numero, lista.last().numero, lista, real, red, acumulado)
        }
    }

    /** Bloque en curso: con 279 bultos, 271 a 280 con 9; con 280, 281 a 290 con 0. */
    fun enCurso(bultos: List<Bulto>): BloqueEnCurso {
        val n = bultos.size
        val lleva = n % TAMANO
        val desde = n - lleva + 1
        val suma = bultos.sortedBy { it.numero }.drop(n - lleva).fold(BigDecimal.ZERO) { a, b -> a + b.redondeo }
        return BloqueEnCurso(desde, desde + TAMANO - 1, lleva, suma)
    }

    /** Si el bulto número [n] cierra un bloque, ese bloque (para avisar su suma); si no, null. */
    fun cerradoPor(bultos: List<Bulto>, n: Int): BloqueBultos? =
        if (n <= 0 || n % TAMANO != 0 || n > bultos.size) null else de(bultos)[n / TAMANO - 1]

    fun estaCompleto(b: BloqueBultos): Boolean = b.bultos.size == TAMANO
}

/** Fila del cuadro final del PDF: nombre, peso real (vacío si no aplica) y kilos redondeados. */
data class FilaCuadro(val nombre: String, val pesoReal: String, val redondeado: String)

/**
 * Contenido del informe en PDF de una venta (RF-60), ya con los textos formateados (RP-01 a RP-03).
 * Se arma en el momento con los datos guardados; no se guarda en ninguna parte (RF-61).
 * La app solo lo dibuja; así lo que dice el PDF se prueba aquí, sin Android.
 */
data class InformePdf(
    val titulo: String,
    val subtitulo: String,
    val fecha: String,
    /** Resumen de la venta: los datos de la tabla del Excel, con unidades. */
    val resumen: List<Pair<String, String>>,
    val ingreso: String,
    /** «bajado al millar» o null. */
    val notaIngreso: String?,
    val lineaCalculo: String,
    /** Encabezado y filas de la tabla de muestras (la última es el total); vacía si la venta no tiene muestras. */
    val encabezadoMuestras: List<String>,
    val muestras: List<List<String>>,
    /** «Sacos» o «Cajas». */
    val tituloBultos: String,
    val bloques: List<BloqueBultos>,
    /** Algún bulto se digitó con decimales: solo entonces se muestra lo digitado y el peso real (RN-25). */
    val bultosConDecimales: Boolean,
    val cuadroFinal: List<FilaCuadro>,
    /** Última fila del cuadro: «Kilos netos» o «Kilos brutos» con su valor. */
    val totalFinal: Pair<String, String>,
    val notaFinal: String,
    val nombreArchivo: String,
) {
    companion object {
        const val POR_BLOQUE = Bloques.TAMANO
        private val fechaCorta = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        private val f = Formato

        /** Bultos en listas de 10 según su número, con suma y acumulado (RN-24). La última puede tener menos. */
        fun bloques(bultos: List<Bulto>): List<BloqueBultos> = Bloques.de(bultos)

        /** «Venta-12-Name.pdf»: sin tildes ni espacios, para que cualquier aplicación lo abra. */
        fun nombreArchivo(venta: Venta): String {
            val limpio = Normalizer.normalize(venta.cultivo, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}"), "").replace(Regex("[^A-Za-z0-9]+"), "-").trim('-')
            return "Venta-${venta.id}-${limpio.ifEmpty { "venta" }}.pdf"
        }

        fun de(venta: Venta): InformePdf {
            val r = venta.resultado
            val b = venta.tipoBulto
            val q = venta.porQuintalExcel
            val conMuestras = venta.tipoCastigo == TipoCastigo.MUESTRAS && venta.muestras.isNotEmpty()
            val bultosTxt = "${venta.bultos.size} ${if (venta.bultos.size == 1) b.singular else b.plural}" +
                if (conMuestras) " + ${venta.muestras.size} ${if (venta.muestras.size == 1) "muestra" else "muestras"}" else ""

            val resumen = Reporte.filasInforme(venta)
                .filter { (k, _) -> k !in setOf("ID venta", "Tipo", "Categoría", "Fecha", "Ingreso") }
                .map { (k, v) -> k to conUnidad(k, v) }

            // Línea del cálculo: de dónde sale el ingreso.
            val calculo = buildString {
                append("Cálculo: ")
                val sinRedondear = Reporte.kilosTotalesSinRedondear(venta)
                if (q != null) {
                    val castigados = sinRedondear?.let { q.kilosBrutos - it } ?: q.kilosCastigados
                    append("${f.decimal(q.kilosBrutos)} kg − ${f.decimal(castigados)} kg castigados = ${Reporte.conRedondeoKilos(venta, q.kilosNetos)}; ")
                    if (venta.porQuintal) append("${f.decimal(q.quintalesNetos)} qq × ${f.colones(venta.precioQuintal!!)}")
                    else append("${f.decimal(q.kilosNetos)} kg × ${f.colones(r.precioPorKilo)}")
                } else {
                    if (venta.tipoCastigo == TipoCastigo.NO_APLICA) append("${f.decimal(r.kilosNetos)} kg")
                    else append("${f.decimal(r.kilosNetos)} kg − ${f.porcentaje(r.porcentajeCastigo)} = ${Reporte.conRedondeoKilos(venta, r.kilosTotales)}")
                    append(" × ${f.colones(r.precioPorKilo)}")
                }
                append(" = ${f.colones(r.total)}")
                if (venta.alMillar) append("; bajado al millar: ${f.colones(r.ingreso)}")
            }

            val encabezado = if (conMuestras)
                listOf("Muestra", "Peso real (kg)", "Peso limpio (kg)", "Redondeo (kg)", "Kilos castigados", "% de la muestra")
            else emptyList()
            val muestras = if (!conMuestras) emptyList() else buildList {
                venta.muestras.forEach {
                    add(listOf(it.numero.toString(), f.decimal(it.pesoReal), f.decimal(it.pesoLimpio), f.entero(it.redondeo),
                        f.decimal(it.kilosCastigados), f.porcentaje(it.porcentajeCastigo)))
                }
                val real = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.pesoReal }
                val limpio = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.pesoLimpio }
                val red = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.redondeo }
                val cast = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.kilosCastigados }
                add(listOf("Total", f.decimal(real), f.decimal(limpio), f.entero(red), f.decimal(cast),
                    f.porcentaje(cast.multiply(BigDecimal(100)).divide(real, MC))))
            }

            val bloques = bloques(venta.bultos)
            val bultosRed = venta.bultos.fold(BigDecimal.ZERO) { a, x -> a + x.redondeo }
            val bultosReal = venta.bultos.fold(BigDecimal.ZERO) { a, x -> a + x.pesoReal }
            val conDecimales = venta.bultos.any { it.conDecimales }
            val cuadro = buildList {
                add(FilaCuadro("Total de ${b.plural} (${venta.bultos.size})",
                    if (conDecimales) "Peso digitado ${f.decimal(bultosReal)} kg" else "", "${f.entero(bultosRed)} kg"))
                if (conMuestras) {
                    val real = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.pesoReal }
                    val red = venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.redondeo }
                    add(FilaCuadro("Muestras (${venta.muestras.size})", "Peso real ${f.decimal(real)} kg", "${f.entero(red)} kg"))
                }
            }
            // En las ventas por quintal la columna genérica kilosNetos guarda los kilos brutos (RP-07).
            val nombreKilos = if (q != null) "Kilos brutos" else "Kilos netos"
            val kilosVenta = if (q != null) q.kilosBrutos else r.kilosNetos
            val muestrasRed = if (conMuestras) venta.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.redondeo } else BigDecimal.ZERO
            val nota = if (conMuestras)
                "$nombreKilos = ${b.plural} redondeados + muestras redondeadas: ${f.entero(bultosRed)} + ${f.entero(muestrasRed)} = " +
                    "${f.entero(bultosRed + muestrasRed)} kg. Coincide con el resumen de la página 1."
            else "$nombreKilos = suma de los ${b.plural} redondeados: ${f.entero(bultosRed)} kg. Coincide con el resumen de la página 1."

            return InformePdf(
                titulo = "Informe de venta · ${venta.cultivo}",
                subtitulo = "Venta N.º ${venta.id}  ·  Categoría: ${venta.categoria}  ·  $bultosTxt",
                fecha = venta.fecha.format(fechaCorta),
                resumen = resumen,
                ingreso = f.colones(r.ingreso),
                notaIngreso = if (venta.alMillar) "bajado al millar (total ${f.colones(r.total)})" else null,
                lineaCalculo = calculo,
                encabezadoMuestras = encabezado,
                muestras = muestras,
                tituloBultos = b.tituloPlural,
                bloques = bloques,
                bultosConDecimales = conDecimales,
                cuadroFinal = cuadro,
                totalFinal = nombreKilos to "${f.decimal(kilosVenta)} kg",
                notaFinal = nota,
                nombreArchivo = nombreArchivo(venta),
            )
        }

        private fun conUnidad(nombre: String, valor: String): String = when {
            nombre.startsWith("Kilos") -> "$valor kg"
            nombre.startsWith("Quintales") -> "$valor qq"
            else -> valor
        }
    }
}
