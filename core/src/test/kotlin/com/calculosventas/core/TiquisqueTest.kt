package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun bd(s: String) = BigDecimal(s)

/**
 * Venta real del tiquisque (ERS 1.5, RF-53 a RF-56): castigo en kilos por quintal e ingreso bajado al millar.
 * Los números salen de la hoja Ingresos del Excel del productor (9 ventas del 27-11 al 03-12-2026).
 */
class TiquisqueExcelTest {
    private val fecha = LocalDate.of(2026, 11, 27)

    /** Venta de tiquisque por quintal con 5 kg de castigo por quintal y los kilos brutos en un solo saco. */
    private fun venta(id: Long, kilos: String, precioQuintal: String, categoria: String = "Primera") =
        Venta(id, "Tiquisque", fecha, bd(precioQuintal), listOf(Bulto(1, bd(kilos))), emptyList(),
            unidadPrecio = UnidadPrecio.QUINTAL, categoria = categoria, castigoQuintal = bd("5"))

    /** Las 9 ventas de la hoja: kilos brutos, precio del quintal, total (Excel) e ingreso (Excel). */
    private val hoja = listOf(
        listOf("310", "50000", "300330.81", "300000"),
        listOf("226", "50000", "218950.85", "218000"),
        listOf("201", "50000", "194730.62", "194000"),
        listOf("551", "20000", "213525.52", "213000"),
        listOf("289", "20000", "111994.33", "111000"),
        listOf("236", "20000", "91455.58", "91000"),
        listOf("11", "50000", "10656.90", "10000"),
        listOf("311", "23000", "138597.83", "138000"),
        listOf("207", "50000", "200543.48", "200000"),
    )

    @Test fun lasNueveVentasDanLoMismoQueElExcel() {
        hoja.forEachIndexed { i, (kilos, quintal, total, ingreso) ->
            val r = venta(i + 1L, kilos, quintal).resultado
            assertEquals(bd(total), r.total.setScale(2, java.math.RoundingMode.HALF_UP), "total de la venta ${i + 1}")
            assertEquals(0, bd(ingreso).compareTo(r.ingreso), "ingreso de la venta ${i + 1}")
        }
        // Ingresos totales de la hoja: ₡1 475 000.
        val suma = hoja.mapIndexed { i, (k, q) -> venta(i + 1L, k, q).resultado.ingreso }.fold(BigDecimal.ZERO, BigDecimal::add)
        assertEquals(0, bd("1475000").compareTo(suma))
    }

    @Test fun venta1PasoAPaso() {
        val v = Venta(1, "Tiquisque", fecha, bd("50000"),
            listOf("63", "56", "60", "64", "67").mapIndexed { i, p -> Bulto(i + 1, bd(p)) }, emptyList(),
            unidadPrecio = UnidadPrecio.QUINTAL, castigoQuintal = bd("5"))
        val q = v.porQuintalExcel!!
        assertEquals("310.00", Formato.decimal(q.kilosBrutos))
        assertEquals("6.74", Formato.decimal(q.quintalesBrutos))
        assertEquals("33.70", Formato.decimal(q.kilosCastigados))
        assertEquals("276.30", Formato.decimal(q.kilosNetos))
        assertEquals("6.01", Formato.decimal(q.quintalesNetos))
        assertEquals("₡300 330.81", Formato.colones(v.resultado.total))
        assertEquals("₡300 000.00", Formato.colones(v.resultado.ingreso))
        assertEquals("₡1 086.96", Formato.colones(v.resultado.precioPorKilo))
    }

    @Test fun precioPorKiloUsaKilosNetos() {
        // 276.30… kg netos × ₡1 000 = ₡276 304.35 → ₡276 000.
        val r = Venta(1, "Tiquisque", fecha, bd("1000"), listOf(Bulto(1, bd("310"))), emptyList(), castigoQuintal = bd("5")).resultado
        assertEquals("₡276 304.35", Formato.colones(r.total))
        assertEquals("₡276 000.00", Formato.colones(r.ingreso))
    }

    @Test fun castigoPorQuintalEntre0YMenosDe46() {
        assertTrue(esCastigoQuintalValido(bd("0")))
        assertTrue(esCastigoQuintalValido(bd("45.99")))
        assertTrue(!esCastigoQuintalValido(bd("46")))
        assertTrue(!esCastigoQuintalValido(bd("-1")))
        assertFailsWith<IllegalArgumentException> {
            CalculoVenta.calcularPorQuintal(bd("1000"), listOf(Bulto(1, bd("46"))), bd("46"))
        }
        // Sin castigo se pagan todos los kilos.
        val r = CalculoVenta.calcularPorQuintal(bd("1000"), listOf(Bulto(1, bd("46"))), BigDecimal.ZERO)
        assertEquals("₡46 000.00", Formato.colones(r.ingreso))
    }

    @Test fun informeConLosNombresDelExcel() {
        val t = Reporte.informeSimple(venta(1, "310", "50000"))
        val esperado = listOf(
            "TIQUISQUE · PRIMERA", "Precio por quintal: ₡50 000.00", "Kilos brutos: 310.00 kg (1 saco)", "Quintales brutos: 6.74 qq",
            "Castigo por quintal: 5.00 kg", "Kilos castigados: 33.70 kg", "Kilos netos: 276.30 kg", "Quintales netos: 6.01 qq",
            "Total: ₡300 330.81", "*INGRESO: ₡300 000.00* (bajado al millar)",
        )
        var desde = 0
        esperado.forEach { linea ->
            val i = t.indexOf(linea, desde)
            assertTrue(i >= 0, "Falta o está fuera de orden: «$linea»\n$t")
            desde = i + linea.length
        }
        assertTrue(!t.contains("Kilos descontados"))
        assertTrue(!t.contains("Kilos totales"))
    }

    @Test fun jsonConLasClavesDelExcel() {
        val j = Reporte.json(venta(1, "310", "50000"))
        listOf(
            """"castigo": "kilos_quintal"""", """"redondeo_ingreso": "millar"""", """"kilos_brutos": 310""",
            """"quintales_brutos": 6.74""", """"castigo_por_quintal": 5""", """"kilos_castigados": 33.7""",
            """"kilos_netos": 276.3""", """"quintales_netos": 6.01""", """"precio_quintal": 50000""",
            """"precio_por_kilo": 1086.96""", """"total": 300330.81""", """"ingreso": 300000""", """"muestras": []""",
        ).forEach { assertTrue(j.contains(it), "Falta $it\n$j") }
        assertTrue(!j.contains("kilos_descontados"))
    }

    @Test fun justificacionPasoAPaso() {
        val v = venta(1, "310", "50000")
        assertEquals(
            listOf("Kilos brutos", "Quintales brutos", "Kilos castigados", "Kilos netos", "Quintales netos", "Total", "Ingreso bajado al millar"),
            Reporte.pasosJustificacion(v).map { it.titulo },
        )
        val t = Reporte.justificacion(v)
        assertTrue(t.contains("310.00 ÷ 46 = 6.74 qq"))
        assertTrue(t.contains("6.74 qq × 5.00 kg = 33.70 kg"))
        assertTrue(t.contains("310.00 − 33.70 = 276.30 kg"))
        assertTrue(t.contains("6.01 qq × ₡50 000.00 = ₡300 330.81"))
        assertTrue(t.contains("₡300 330.81 → ₡300 000.00"))
        assertTrue(t.contains("Le deben pagar: ₡300 000.00"))
    }

    @Test fun registroHistoricoGuardaTotalEIngreso() {
        val v = venta(1, "310", "50000")
        val reg = v.registrar(LocalDateTime.of(2026, 11, 27, 9, 0))
        assertEquals("₡300 330.81", Formato.colones(reg.total))
        assertEquals("₡300 000.00", Formato.colones(reg.ingreso))
        // La venta guardada se reconstruye desde el registro con los nombres del Excel.
        val guardada = v.copy(registro = reg)
        assertEquals("33.70", Formato.decimal(guardada.porQuintalExcel!!.kilosCastigados))
        assertEquals("₡300 330.81", Formato.colones(guardada.resultado.total))
    }
}

/** Regla de ingreso (RN-21): exacto o bajado al millar, para cualquier castigo. */
class IngresoTest {
    @Test fun bajarAlMillarCortaSinSubir() {
        assertEquals(0, bd("218000").compareTo(RedondeoIngreso.MILLAR.aplicar(bd("218950.85"))))
        assertEquals(0, bd("218000").compareTo(RedondeoIngreso.MILLAR.aplicar(bd("218999.99"))))
        assertEquals(0, bd("0").compareTo(RedondeoIngreso.MILLAR.aplicar(bd("999.99"))))
        assertEquals(bd("218950.85"), RedondeoIngreso.EXACTO.aplicar(bd("218950.85")))
    }

    @Test fun nameExactoTotalIgualAlIngreso() {
        val exacto = ReglasVenta(TipoBulto.SACO, TipoCastigo.MUESTRAS, setOf(UnidadPrecio.KILO))
        val v = Venta(1, "Ñame", LocalDate.of(2026, 12, 1), bd("800"), listOf(Bulto(1, bd("61.62")), Bulto(2, bd("61.40"))),
            listOf(Muestra(1, bd("23.34"), bd("2.3"))), reglas = exacto)
        assertEquals(v.resultado.total, v.resultado.ingreso)
        assertTrue(!Reporte.informeSimple(v).contains("Total:"))
        assertTrue(Reporte.json(v).contains(""""redondeo_ingreso": "exacto""""))
        assertTrue(Reporte.json(v).contains(""""total": 105290.15"""))
        assertNull(v.porQuintalExcel)
    }

    @Test fun cultivoConMuestrasYMillar() {
        // Un cultivo nuevo: sacos, castigo por muestras e ingreso bajado al millar.
        val reglas = ReglasVenta(TipoBulto.SACO, TipoCastigo.MUESTRAS, setOf(UnidadPrecio.KILO), RedondeoIngreso.MILLAR)
        val v = Venta(2, "Yuca", LocalDate.of(2026, 12, 1), bd("800"), listOf(Bulto(1, bd("61.62")), Bulto(2, bd("61.40"))),
            listOf(Muestra(1, bd("23.34"), bd("2.3"))), reglas = reglas)
        assertEquals("₡105 290.15", Formato.colones(v.resultado.total))
        assertEquals("₡105 000.00", Formato.colones(v.resultado.ingreso))
        assertTrue(Reporte.informeSimple(v).contains("Total: ₡105 290.15"))
        assertTrue(Reporte.informeSimple(v).contains("*INGRESO: ₡105 000.00* (bajado al millar)"))
        val titulos = Reporte.pasosJustificacion(v).map { it.titulo }
        assertEquals(listOf("Total", "Ingreso bajado al millar"), titulos.takeLast(2))
        assertEquals("Sacos · castigo por muestras · al millar", reglas.resumen)
    }
}

/**
 * Tiquisque con muestras o con % acordado y los pasos del Excel (ERS 1.7, RF-59, ejemplo A.6):
 * 310 kg en sacos, precio ₡50 000 el quintal, ingreso bajado al millar.
 */
class TiquisqueFormasDeCastigoTest {
    private val fecha = LocalDate.of(2026, 12, 10)
    private val base = Venta(1, "Tiquisque", fecha, bd("50000"), listOf(Bulto(1, bd("310"))), emptyList(),
        unidadPrecio = UnidadPrecio.QUINTAL, castigoQuintal = bd("5"))

    @Test fun conPorcentajeAcordado() {
        val v = base.conCastigo(TipoCastigo.ACORDADO).copy(castigoAcordado = bd("6"))
        val q = v.porQuintalExcel!!
        assertEquals(TipoCastigo.ACORDADO, q.forma)
        assertEquals("310.00", Formato.decimal(q.kilosBrutos))
        assertEquals("6.74", Formato.decimal(q.quintalesBrutos))
        assertEquals("18.60", Formato.decimal(q.kilosCastigados))
        assertEquals("291.40", Formato.decimal(q.kilosNetos))
        assertEquals("6.33", Formato.decimal(q.quintalesNetos))
        assertEquals("₡316 739.13", Formato.colones(v.resultado.total))
        assertEquals("₡316 000.00", Formato.colones(v.resultado.ingreso))

        val informe = Reporte.informeSimple(v)
        assertTrue(informe.contains("Kilos brutos"), informe)
        assertTrue(informe.contains("Castigo acordado"), informe)
        assertTrue(informe.contains("Quintales netos"), informe)
        val pasos = Reporte.justificacion(v)
        assertTrue(pasos.contains("310.00 × 6.00 % = 18.60 kg"), pasos)
        val json = Reporte.json(v)
        assertTrue(json.contains(""""porcentaje_castigo": 6"""), json)
        assertTrue(json.contains(""""kilos_castigados": 18.6"""), json)
        assertTrue(json.contains(""""ingreso": 316000"""), json)
    }

    @Test fun conMuestrasLaMuestraSeSumaALosKilosBrutos() {
        val v = base.conCastigo(TipoCastigo.MUESTRAS)
            .copy(muestras = listOf(Muestra.conPesoLimpio(1, bd("25.80"), bd("24.45"))))
        val q = v.porQuintalExcel!!
        assertEquals(TipoCastigo.MUESTRAS, q.forma)
        assertEquals("336.00", Formato.decimal(q.kilosBrutos)) // 310 + 26 de la muestra redondeada
        assertEquals("7.30", Formato.decimal(q.quintalesBrutos))
        assertEquals("5.23", Formato.decimal(q.porcentajeCastigo))
        assertEquals("17.58", Formato.decimal(q.kilosCastigados))
        assertEquals("318.42", Formato.decimal(q.kilosNetos))
        assertEquals("6.92", Formato.decimal(q.quintalesNetos))
        assertEquals("₡346 107.18", Formato.colones(v.resultado.total))
        assertEquals("₡346 000.00", Formato.colones(v.resultado.ingreso))

        val informe = Reporte.informeSimple(v)
        assertTrue(informe.contains("Kilos brutos: 336.00 kg (1 saco + 1 muestra)"), informe)
        assertTrue(informe.contains("Castigo calculado (1 muestra): 5.23 %"), informe)
        val json = Reporte.json(v)
        assertTrue(json.contains(""""kilos_muestra": 25.8"""), json)
        assertTrue(json.contains(""""kilos_castigados_muestras": 1.35"""), json)
        assertTrue(!json.contains(""""muestras": []"""), json)
    }
}
