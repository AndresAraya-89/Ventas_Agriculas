package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun bd(s: String) = BigDecimal(s)

/** ERS 2.0, RN-26: los kilos totales se pagan en kilos enteros (regla «Kilos totales al kilo entero»). */
class KiloEnteroTest {
    private val fecha = LocalDate.of(2026, 12, 10)

    /** Venta 17 del 10/12/2026: 79 sacos = 1 866 kg, castigo acordado 4.66 %, ₡800 el kilo. */
    private val sacos = (1..79).map { Bulto(it, bd(if (it <= 49) "24" else "23")) }
    private val venta17 = Venta(17, "Ñame", fecha, bd("800"), sacos, emptyList())
        .conCastigo(TipoCastigo.ACORDADO).copy(castigoAcordado = bd("4.66"))

    @Test fun venta17() {
        val r = venta17.resultado
        assertEquals("1 866.00", Formato.decimal(r.kilosNetos))
        assertEquals(0, bd("1779").compareTo(r.kilosTotales)) // 1 779.0444 → 1 779
        assertEquals(0, bd("87").compareTo(r.kilosDescontados)) // 1 866 − 1 779
        assertEquals("₡1 423 200.00", Formato.colones(r.ingreso)) // antes ₡1 423 235.52
        assertEquals(r.total, r.ingreso)
    }

    @Test fun desdeMedioKiloSube() {
        // 100 kg al 4.5 % = 95.50 → 96 kg; al 4.51 % = 95.49 → 95 kg.
        val b = listOf(Bulto(1, bd("100")))
        assertEquals(0, bd("96").compareTo(CalculoVenta.calcularConPorcentaje(bd("1"), b, bd("4.5"), RedondeoIngreso.KILO_ENTERO).kilosTotales))
        assertEquals(0, bd("95").compareTo(CalculoVenta.calcularConPorcentaje(bd("1"), b, bd("4.51"), RedondeoIngreso.KILO_ENTERO).kilosTotales))
    }

    @Test fun conMuestrasElEjemploDelExcel() {
        // Fila 3 del Excel: 3 684 kg netos al 5.4769 % = 3 482.23 kg → 3 482 kg × ₡800 = ₡2 785 600.
        val muestras = listOf(Muestra(1, bd("17.80"), bd("1.10")), Muestra(2, bd("18.20"), bd("0.90")), Muestra(3, bd("16.95"), bd("0.90")))
        val r = CalculoVenta.calcular(bd("800"), listOf(Bulto(1, bd("3631"))), muestras, RedondeoIngreso.KILO_ENTERO)
        assertEquals("5.48 %", Formato.porcentaje(r.porcentajeCastigo)) // el % no cambia
        assertEquals(0, bd("3482").compareTo(r.kilosTotales))
        assertEquals(0, bd("202").compareTo(r.kilosDescontados))
        assertEquals("₡2 785 600.00", Formato.colones(r.ingreso))
        // Con «Ingreso exacto» sigue igual que el Excel.
        assertEquals("₡2 785 785.84", Formato.colones(CalculoVenta.calcular(bd("800"), listOf(Bulto(1, bd("3631"))), muestras).ingreso))
    }

    @Test fun porQuintalTambienRedondeaLosKilosNetos() {
        // 310 kg con 5 kg por quintal = 276.30 kg netos → 276 kg; castigados 34 kg.
        val r = CalculoVenta.calcularPorQuintal(bd("1086.9565"), listOf(Bulto(1, bd("310"))), bd("5"), bd("50000"), RedondeoIngreso.KILO_ENTERO)
        assertEquals(0, bd("276").compareTo(r.kilosTotales))
        assertEquals(0, bd("34").compareTo(r.kilosDescontados))
        assertEquals("₡300 000.00", Formato.colones(r.ingreso)) // 276 ÷ 46 = 6 qq × ₡50 000
    }

    @Test fun laJustificacionMuestraLaCuentaYElRedondeo() {
        val j = Reporte.justificacion(venta17)
        assertTrue(j.contains("1 866 × 4.66 % = 86.96 kg"), j)
        assertTrue(j.contains("1 866 − 86.96 = 1 779.04 kg → 1 779.00 kg"), j)
        assertTrue(j.contains("1 866 − 1 779 = 87.00 kg"), j)
        assertTrue(j.contains("1 779.00 kg × ₡800.00 = ₡1 423 200.00"), j)
    }

    @Test fun elPdfYElResumenDicenLoMismo() {
        val pdf = InformePdf.de(venta17)
        assertEquals("Cálculo: 1 866.00 kg − 4.66 % = 1 779.04 kg → 1 779.00 kg × ₡800.00 = ₡1 423 200.00", pdf.lineaCalculo)
        assertEquals("1 779.00 kg", pdf.resumen.toMap()["Kilos totales"])
        assertEquals("87.00 kg", pdf.resumen.toMap()["Kilos descontados"])
        val t = Reporte.informeSimple(venta17)
        assertTrue(t.contains("Kilos totales: 1 779.00 kg"), t)
        assertTrue(t.contains("*INGRESO: ₡1 423 200.00*"), t)
        assertTrue(Reporte.json(venta17).contains(""""redondeo_ingreso": "kilo_entero""""))
    }

    @Test fun sinFraccionNoSeMuestraFlecha() {
        // 1 866 kg sin castigo ya son kilos enteros: no hay nada que redondear.
        val v = venta17.copy(castigoAcordado = bd("0"))
        assertNull(Reporte.kilosTotalesSinRedondear(v))
        assertTrue(!InformePdf.de(v).lineaCalculo.contains("→"))
    }

    @Test fun lasVentasConIngresoExactoNoCambian() {
        val exacta = venta17.copy(reglas = venta17.reglas.copy(ingreso = RedondeoIngreso.EXACTO))
        assertEquals("₡1 423 235.52", Formato.colones(exacta.resultado.ingreso))
        assertNull(Reporte.kilosTotalesSinRedondear(exacta))
    }
}

/** RF-64: el texto de WhatsApp es un resumen ejecutivo, del mismo largo con 5 o con 500 bultos. */
class ResumenEjecutivoTest {
    @Test fun noCreceConLosBultos() {
        val fecha = LocalDate.of(2026, 12, 10)
        fun venta(n: Int) = Venta(1, "Ñame", fecha, bd("800"), (1..n).map { Bulto(it, bd("50")) }, emptyList())
        val corto = Reporte.informeSimple(venta(5))
        val largo = Reporte.informeSimple(venta(500))
        assertTrue(largo.lines().size == corto.lines().size, largo)
        assertTrue(largo.length < 400, "${largo.length}")
        val esperado = listOf(
            "*VENTA #1 · ÑAME · PRIMERA · 10/12/2026*", "Precio por kilo: ₡800.00", "Kilos netos: 25 000.00 kg (500 sacos)",
            "Castigo calculado (sin muestras): 0.00 %", "Kilos descontados: 0.00 kg", "Kilos totales: 25 000.00 kg",
            "*INGRESO: ₡20 000 000.00*", "", "_La lista de los 500 sacos va en el informe PDF._",
        )
        assertEquals(esperado, largo.lines())
    }
}
