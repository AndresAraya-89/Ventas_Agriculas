package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun bd(s: String) = BigDecimal(s)

/** Forma de castigo escogida en cada venta (ERS 1.6: RF-58, RN-23; ejemplo del Apéndice A.5). */
class FormaCastigoTest {
    private val fecha = LocalDate.of(2026, 12, 7)
    private val sacos = listOf(bd("52.30"), bd("48.75"), bd("50.10"), bd("49.60")).mapIndexed { i, p -> Bulto(i + 1, p) }

    /** Venta de ñame (castigo habitual por muestras) que el comprador negoció al 6 %. */
    private fun nameAl6(): Venta =
        Venta(1, "Ñame", fecha, bd("800"), sacos, emptyList()).conCastigo(TipoCastigo.ACORDADO).copy(castigoAcordado = bd("6"))

    @Test fun nameConPorcentajeAcordado() {
        val v = nameAl6()
        assertEquals(TipoCastigo.ACORDADO, v.tipoCastigo)
        val r = v.resultado
        assertEquals(0, bd("201").compareTo(r.kilosNetos))
        assertEquals(0, bd("6").compareTo(r.porcentajeCastigo))
        // El ñame paga kilos enteros (RN-26): 201 − 6 % = 188.94 → 189 kg; descontados 201 − 189 = 12 kg.
        assertEquals(0, bd("12").compareTo(r.kilosDescontados))
        assertEquals(0, bd("189").compareTo(r.kilosTotales))
        assertEquals("₡151 200.00", Formato.colones(r.ingreso))
        // Con «Ingreso exacto» (ventas anteriores a la 1.8) da lo del ejemplo A.5: 188.94 kg y ₡151 152.00.
        val exacta = v.copy(reglas = v.reglas.copy(ingreso = RedondeoIngreso.EXACTO)).resultado
        assertEquals(0, bd("188.94").compareTo(exacta.kilosTotales))
        assertEquals("₡151 152.00", Formato.colones(exacta.ingreso))
    }

    @Test fun elInformeYElJsonDicenLaFormaDeLaVenta() {
        val v = nameAl6()
        assertTrue("Castigo acordado: 6.00 %" in Reporte.informeSimple(v))
        assertTrue("\"castigo\": \"acordado\"" in Reporte.json(v))
        assertTrue(Reporte.justificacion(v).contains("lo indicó el comprador"))
        assertEquals(listOf("Sacos", "Calcular"), v.reglas.pasos)
    }

    @Test fun alCambiarSeBorranLosDatosDeLaFormaAnterior() {
        val conMuestras = Venta(2, "Ñame", fecha, bd("800"), sacos, listOf(Muestra(1, bd("23.34"), bd("2.3"))))
        val v = conMuestras.conCastigo(TipoCastigo.KILOS_QUINTAL)
        assertTrue(v.muestras.isEmpty())
        assertNull(v.castigoAcordado)
        assertNull(v.castigoQuintal)
        assertNull(v.registro)
        // Kilos por quintal en el ñame: se calcula y se nombra como el Excel del tiquisque (RP-07).
        val q = v.copy(castigoQuintal = bd("5")).porQuintalExcel!!
        assertEquals(0, bd("201").compareTo(q.kilosBrutos))
        // De vuelta a muestras: el paso de castigo regresa.
        assertEquals(listOf("Sacos", "Castigo", "Calcular"), v.conCastigo(TipoCastigo.MUESTRAS).reglas.pasos)
    }

    @Test fun laMismaFormaNoBorraNada() {
        val conMuestras = Venta(3, "Ñame", fecha, bd("800"), sacos, listOf(Muestra(1, bd("23.34"), bd("2.3"))))
        assertEquals(conMuestras, conMuestras.conCastigo(TipoCastigo.MUESTRAS))
    }

    @Test fun elCultivoConservaSuFormaHabitual() {
        val reglasName = ReglasVenta.INICIALES.getValue("Ñame")
        nameAl6()
        assertEquals(TipoCastigo.MUESTRAS, reglasName.castigo)
        val tiquisque = ReglasVenta.INICIALES.getValue("Tiquisque").conCastigo(TipoCastigo.ACORDADO)
        assertEquals(RedondeoIngreso.MILLAR, tiquisque.ingreso) // solo cambia el castigo
        assertEquals(ReglasVenta.INICIALES.getValue("Tiquisque").precios, tiquisque.precios)
    }

    @Test fun elAyoteNoTieneLaOpcion() {
        val ayote = ReglasVenta.INICIALES.getValue("Ayote")
        assertFalse(ayote.castigoElegible)
        assertFailsWith<IllegalArgumentException> { ayote.conCastigo(TipoCastigo.ACORDADO) }
        assertFailsWith<IllegalArgumentException> {
            ReglasVenta.INICIALES.getValue("Ñame").conCastigo(TipoCastigo.NO_APLICA)
        }
        listOf("Ñame", "Camote", "Tiquisque").forEach { assertTrue(ReglasVenta.INICIALES.getValue(it).castigoElegible, it) }
    }
}
