package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun bd(s: String) = BigDecimal(s)

class RedondeoTest {
    @Test fun ejemplosDelUsuario() {
        assertEquals(bd("34"), redondearKilos(bd("34.42")))
        assertEquals(bd("45"), redondearKilos(bd("45")))
        assertEquals(bd("24"), redondearKilos(bd("23.67")))
    }

    @Test fun limiteDeMedioKilo() {
        assertEquals(bd("24"), redondearKilos(bd("23.50")))
        assertEquals(bd("23"), redondearKilos(bd("23.49")))
    }

    @Test fun diferenciaGanadaOPerdida() {
        assertEquals("+0.33", Formato.conSigno(Saco(1, bd("23.67")).diferencia))
        assertEquals("−0.42", Formato.conSigno(Saco(2, bd("34.42")).diferencia))
        assertEquals("0.00", Formato.conSigno(Saco(3, bd("45")).diferencia))
    }
}

class CastigoTest {
    @Test fun porcentajeUsaPesoRealDeLaMuestra() {
        val m = Muestra(1, bd("23.34"), bd("2.3"))
        assertEquals("9.85 %", Formato.porcentaje(m.porcentajeCastigo))
        assertEquals(bd("23"), m.redondeo) // a la lista general va redondeada
    }

    @Test fun sinMuestrasNoHayCastigo() {
        val r = CalculoVenta.calcular(bd("800"), listOf(Saco(1, bd("50"))), emptyList())
        assertEquals(BigDecimal.ZERO, r.porcentajeCastigo)
        assertEquals("₡40 000.00", Formato.colones(r.ingreso))
    }
}

class EjemploExcelTest {
    // Fila 3 del Excel: precio 800, netos 3684, muestra 52.95, castigados 2.9.
    // Sacos 3 631 kg redondeados + muestras 18 + 18 + 17 = 3 684 kg netos.
    private val muestras = listOf(
        Muestra(1, bd("17.80"), bd("1.10")),
        Muestra(2, bd("18.20"), bd("0.90")),
        Muestra(3, bd("16.95"), bd("0.90")),
    )
    private val r = CalculoVenta.calcular(bd("800"), listOf(Saco(1, bd("3631"))), muestras)

    @Test fun kilosNetosIncluyenMuestras() = assertEquals("3 684.00", Formato.decimal(r.kilosNetos))
    @Test fun kilosDeMuestraReales() = assertEquals("52.95", Formato.decimal(r.kilosMuestra))
    @Test fun porcentaje() = assertEquals("5.48 %", Formato.porcentaje(r.porcentajeCastigo))
    @Test fun kilosTotales() = assertEquals("3 482.23", Formato.decimal(r.kilosTotales))
    @Test fun ingresoIgualAlExcel() = assertEquals("₡2 785 785.84", Formato.colones(r.ingreso))
}

class FormatoTest {
    @Test fun milesConEspacios() {
        assertEquals("2 567 000", Formato.entero(bd("2567000")))
        assertEquals("45.34", Formato.decimal(bd("45.34")))
        assertEquals("999.00", Formato.decimal(bd("999")))
        assertEquals("1 000.00", Formato.decimal(bd("1000")))
    }

    @Test fun leerPeso() {
        assertEquals(bd("45.34"), Formato.leerPeso("45.34"))
        assertEquals(bd("45.34"), Formato.leerPeso("45,34"))
        assertNull(Formato.leerPeso("45.345")) // máximo 2 decimales
        assertNull(Formato.leerPeso("0"))
        assertNull(Formato.leerPeso("abc"))
        assertEquals(bd("0"), Formato.leerPesoOCero("0"))
    }
}

class ReporteTest {
    private val venta = Venta(
        id = 1, cultivo = "Ñame", fecha = LocalDate.of(2026, 11, 28), precioPorKilo = bd("800"),
        sacos = listOf(Saco(1, bd("61.62")), Saco(2, bd("61.40"))),
        muestras = listOf(Muestra(1, bd("23.34"), bd("2.3"))),
    )

    @Test fun jsonContieneCamposYSacos() {
        val j = Reporte.json(venta)
        assertTrue(j.contains(""""cultivo": "Ñame""""))
        assertTrue(j.contains(""""fecha": "2026-11-28""""))
        assertTrue(j.contains("""{"n": 1, "peso": 61.62, "redondeo": 62}"""))
        assertTrue(j.contains(""""kilos_netos": 146"""))
    }

    @Test fun informeSimpleListaSacos() {
        val t = Reporte.informeSimple(venta)
        assertTrue(t.contains("VENTA #1 · ÑAME · 28/11/2026"))
        assertTrue(t.contains("Saco 1: 61.62 → 62 kg"))
        assertTrue(t.contains("Muestra 1: 23.34 → 23 kg · castigo 2.30 kg"))
    }

    @Test fun justificacionUsaLosNumerosDeLaVenta() {
        val t = Reporte.justificacion(venta)
        assertTrue(t.contains("Venta #1 · Ñame · 28/11/2026"))
        assertTrue(t.contains("Sacos (2): 123 kg (peso real 123.02)"))
        assertTrue(t.contains("Kilos netos = 123 + 23 = 146 kg"))
        assertTrue(t.contains("Muestra 1: 2.30 de 23.34 kg = 9.85 %"))
        assertTrue(t.contains("146 × 9.85 % = 14.39 kg"))
    }

    @Test fun bultoSegunCultivo() {
        assertEquals(Bulto.SACO, Bulto.de("Ñame"))
        assertEquals(Bulto.SACO, Bulto.de("Tiquisque"))
        assertEquals(Bulto.CAJA, Bulto.de("Ayote"))
        assertEquals(Bulto.CAJA, Bulto.de("Camote"))
        val ayote = venta.copy(cultivo = "Ayote")
        val t = Reporte.informeSimple(ayote)
        assertTrue(t.contains("*Cajas (2)*"))
        assertTrue(t.contains("Caja 1: 61.62 → 62 kg"))
        assertTrue(Reporte.json(ayote).contains(""""bulto": "caja""""))
        assertTrue(Reporte.justificacion(ayote).contains("Cada caja se redondea"))
    }
}
