package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun bd(s: String) = BigDecimal(s)

/** Venta de prueba con las reglas iniciales de su cultivo (en la app, las reglas salen de la base de datos). */
internal fun Venta(
    id: Long, cultivo: String, fecha: LocalDate, precio: BigDecimal, bultos: List<Bulto>, muestras: List<Muestra>,
    unidadPrecio: UnidadPrecio = UnidadPrecio.KILO, castigoAcordado: BigDecimal? = null,
    categoria: String = CATEGORIAS.first(), registro: RegistroResultado? = null,
    castigoQuintal: BigDecimal? = null,
) = Venta(id, cultivo, fecha, precio, bultos, muestras, unidadPrecio, castigoAcordado, castigoQuintal, categoria, registro,
    ReglasVenta.INICIALES.getValue(cultivo))
// Con otras reglas se usa el constructor de Venta (parámetro «reglas»).

/** Reglas de un cultivo con «% acordado» (era la del tiquisque hasta la versión 1.4). */
internal val SACOS_ACORDADO = ReglasVenta(TipoBulto.SACO, TipoCastigo.ACORDADO, setOf(UnidadPrecio.KILO, UnidadPrecio.QUINTAL))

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
        assertEquals("+0.33", Formato.conSigno(Bulto(1, bd("23.67")).diferencia))
        assertEquals("−0.42", Formato.conSigno(Bulto(2, bd("34.42")).diferencia))
        assertEquals("0.00", Formato.conSigno(Bulto(3, bd("45")).diferencia))
    }
}

class CastigoTest {
    @Test fun porcentajeUsaPesoRealDeLaMuestra() {
        val m = Muestra(1, bd("23.34"), bd("2.3"))
        assertEquals("9.85 %", Formato.porcentaje(m.porcentajeCastigo))
        assertEquals(bd("23"), m.redondeo) // a la lista general va redondeada
    }

    @Test fun sinMuestrasNoHayCastigo() {
        val r = CalculoVenta.calcular(bd("800"), listOf(Bulto(1, bd("50"))), emptyList())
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
    private val r = CalculoVenta.calcular(bd("800"), listOf(Bulto(1, bd("3631"))), muestras)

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
        id = 1, cultivo = "Ñame", fecha = LocalDate.of(2026, 11, 28), precio = bd("800"),
        bultos = listOf(Bulto(1, bd("61.62")), Bulto(2, bd("61.40"))),
        muestras = listOf(Muestra(1, bd("23.34"), bd("2.3"))),
    )

    @Test fun jsonContieneCamposYSacos() {
        val j = Reporte.json(venta)
        assertTrue(j.contains(""""cultivo": "Ñame""""))
        assertTrue(j.contains(""""fecha": "2026-11-28""""))
        assertTrue(j.contains("""{"n": 1, "peso": 61.62, "redondeo": 62}"""))
        assertTrue(j.contains(""""kilos_netos": 146"""))
    }

    @Test fun informeSimpleEsUnResumenSinLista() {
        // RF-64: el texto de WhatsApp es un resumen ejecutivo; la lista va en el PDF.
        val t = Reporte.informeSimple(venta)
        assertTrue(t.contains("VENTA #1 · ÑAME · PRIMERA · 28/11/2026"))
        assertTrue(t.contains("Kilos netos: 146.00 kg (2 sacos + 1 muestra)"), t)
        assertTrue(t.contains("Castigo calculado (1 muestra): 9.85 %"), t)
        assertTrue(t.contains("La lista de los 2 sacos + 1 muestra va en el informe PDF"), t)
        assertTrue(!t.contains("Saco 1:") && !t.contains("Muestra 1:"), t)
    }

    @Test fun justificacionUsaLosNumerosDeLaVenta() {
        val t = Reporte.justificacion(venta)
        assertTrue(t.contains("Venta #1 · Ñame de primera · 28/11/2026"))
        assertTrue(t.contains("Sacos (2): 123 kg (peso real 123.02)"))
        assertTrue(t.contains("123 + 23 = 146 kg"))
        assertTrue(t.contains("Muestra 1: 23.34 − 21.04 = 2.30 kg castigados → 2.30 × 100 ÷ 23.34 = 9.85 %"))
        assertTrue(t.contains("146 × 9.85 % = 14.39 kg"))
    }

    @Test fun bultoSegunCultivo() {
        val ini = ReglasVenta.INICIALES
        assertEquals(TipoBulto.SACO, ini.getValue("Ñame").bulto)
        assertEquals(TipoBulto.SACO, ini.getValue("Tiquisque").bulto)
        assertEquals(TipoBulto.CAJA, ini.getValue("Ayote").bulto)
        assertEquals(TipoBulto.CAJA, ini.getValue("Camote").bulto)
        val ayote = venta.copy(cultivo = "Ayote", reglas = ini.getValue("Ayote"))
        val t = Reporte.informeSimple(ayote)
        assertTrue(t.contains("Kilos netos: 123.00 kg (2 cajas)"), t)
        assertTrue(Reporte.json(ayote).contains(""""bulto": "caja""""))
        assertTrue(Reporte.justificacion(ayote).contains("Cada caja se redondea"))
    }
}

class CultivosTest {
    private val fecha = LocalDate.of(2026, 11, 29)
    /** 10 bultos de 46.00 kg = 460 kg = 10 quintales. */
    private val diezQuintales = (1..10).map { Bulto(it, bd("46.00")) }

    @Test fun reglasPorCultivo() {
        val ini = ReglasVenta.INICIALES
        assertEquals(TipoCastigo.MUESTRAS, ini.getValue("Ñame").castigo)
        assertEquals(TipoCastigo.MUESTRAS, ini.getValue("Camote").castigo)
        assertEquals(TipoCastigo.NO_APLICA, ini.getValue("Ayote").castigo)
        assertEquals(TipoCastigo.KILOS_QUINTAL, ini.getValue("Tiquisque").castigo)
        assertEquals(RedondeoIngreso.MILLAR, ini.getValue("Tiquisque").ingreso)
        assertEquals(RedondeoIngreso.KILO_ENTERO, ini.getValue("Ñame").ingreso)
        assertEquals(RedondeoIngreso.KILO_ENTERO, ini.getValue("Camote").ingreso)
        assertTrue(ini.getValue("Tiquisque").permiteQuintal)
        assertTrue(!ini.getValue("Ñame").permiteQuintal)
    }

    @Test fun tiquisquePorQuintalConCastigoAcordado() {
        val v = Venta(5, "Tiquisque", fecha, bd("100000"), diezQuintales, emptyList(),
            unidadPrecio = UnidadPrecio.QUINTAL, castigoAcordado = bd("5"), categoria = "Segunda", reglas = SACOS_ACORDADO)
        val r = v.resultado
        assertEquals("₡2 173.91", Formato.colones(r.precioPorKilo)) // 100 000 ÷ 46
        assertEquals("460", Formato.entero(r.kilosNetos))
        assertEquals("23.00", Formato.decimal(r.kilosDescontados))
        assertEquals("437.00", Formato.decimal(r.kilosTotales))
        assertEquals("₡950 000.00", Formato.colones(r.ingreso)) // 9.5 quintales × ₡100 000
        // Con precio por quintal se justifica con los pasos del Excel del tiquisque (RF-59).
        val j = Reporte.justificacion(v)
        assertTrue(j.contains("460.00 × 5.00 % = 23.00 kg"))
        assertTrue(j.contains("437.00 ÷ 46 = 9.50 qq"))
        assertTrue(j.contains("9.50 qq × ₡100 000.00 = ₡950 000.00"))
        assertTrue(Reporte.informeSimple(v).contains("Castigo acordado: 5.00 %"))
        assertTrue(Reporte.json(v).contains(""""precio_quintal": 100000"""))
        assertTrue(Reporte.json(v).contains(""""categoria": "Segunda""""))
        assertTrue(Reporte.informeSimple(v).contains("TIQUISQUE · SEGUNDA"))
    }

    @Test fun tiquisquePorKilo() {
        val v = Venta(6, "Tiquisque", fecha, bd("2000"), diezQuintales, emptyList(), castigoAcordado = bd("5"), reglas = SACOS_ACORDADO)
        assertEquals("₡874 000.00", Formato.colones(v.resultado.ingreso)) // 437 × 2 000
        assertTrue(Reporte.json(v).contains(""""precio_quintal": null"""))
    }

    @Test fun ayoteSinCastigo() {
        // Aunque hubiera muestras guardadas, el ayote no lleva castigo.
        val v = Venta(7, "Ayote", fecha, bd("500"), listOf(Bulto(1, bd("20.60")), Bulto(2, bd("19.30"))),
            listOf(Muestra(1, bd("20"), bd("2"))))
        val r = v.resultado
        assertEquals("40", Formato.entero(r.kilosNetos)) // 21 + 19
        assertEquals("0.00 %", Formato.porcentaje(r.porcentajeCastigo))
        assertEquals("₡20 000.00", Formato.colones(r.ingreso))
        assertTrue(Reporte.informeSimple(v).contains("Castigo: no aplica"))
        assertTrue(!Reporte.informeSimple(v).contains("Muestra 1"))
    }

    @Test fun camoteIgualQueNameEnCajas() {
        val m = listOf(Muestra(1, bd("23.34"), bd("2.3")))
        val s = listOf(Bulto(1, bd("61.62")), Bulto(2, bd("61.40")))
        val name = Venta(1, "Ñame", fecha, bd("800"), s, m).resultado
        val camote = Venta(2, "Camote", fecha, bd("800"), s, m)
        assertEquals(name.ingreso, camote.resultado.ingreso)
        assertEquals(TipoBulto.CAJA, camote.tipoBulto)
    }

    @Test fun justificacionSeAdaptaAlCultivo() {
        val s = listOf(Bulto(1, bd("46.00")))
        val m = listOf(Muestra(1, bd("23.34"), bd("2.3")))
        fun titulos(v: Venta) = Reporte.pasosJustificacion(v).map { it.titulo }

        assertEquals(
            listOf("Kilos netos: sacos + muestras", "Porcentaje de castigo", "Kilos que se descuentan", "Kilos totales a pagar", "Ingreso"),
            titulos(Venta(1, "Ñame", fecha, bd("800"), s, m)),
        )
        assertEquals(
            listOf("Kilos netos: cajas + muestras", "Porcentaje de castigo", "Kilos que se descuentan", "Kilos totales a pagar", "Ingreso"),
            titulos(Venta(2, "Camote", fecha, bd("800"), s, m)),
        )
        assertEquals(
            listOf("Kilos netos: cajas", "Kilos totales a pagar", "Ingreso"),
            titulos(Venta(3, "Ayote", fecha, bd("125"), s, m)),
        )
        val pasosExcel = listOf("Kilos brutos", "Quintales brutos", "Kilos castigados", "Kilos netos", "Quintales netos", "Ingreso")
        assertEquals(pasosExcel,
            titulos(Venta(4, "Tiquisque", fecha, bd("100000"), s, emptyList(), UnidadPrecio.QUINTAL, bd("5"), reglas = SACOS_ACORDADO)))
        assertEquals(pasosExcel,
            titulos(Venta(5, "Tiquisque", fecha, bd("2000"), s, emptyList(), castigoAcordado = bd("5"), reglas = SACOS_ACORDADO)))
        assertTrue(Reporte.justificacion(Venta(3, "Ayote", fecha, bd("125"), s, m)).contains("No aplica castigo"))
        assertTrue(Reporte.justificacion(Venta(4, "Tiquisque", fecha, bd("100000"), s, emptyList(), UnidadPrecio.QUINTAL, bd("5"), reglas = SACOS_ACORDADO))
            .contains("lo indicó el comprador"))
    }
}

class RevisionV12Test {
    private val fecha = LocalDate.of(2026, 11, 29)
    private val s = listOf(Bulto(1, bd("61.62")), Bulto(2, bd("61.40")))
    private val m = listOf(Muestra(1, bd("23.34"), bd("2.3")))

    @Test fun nombresDeKilosRP06() {
        val t = Reporte.informeSimple(Venta(1, "Ñame", fecha, bd("800"), s, m))
        assertTrue(t.contains("Kilos descontados: 14.00 kg"), t) // 146 − 132 (kilo entero, RN-26)
        assertTrue(Reporte.filasInforme(Venta(1, "Ñame", fecha, bd("800"), s, m)).toMap()["Kilos castigados en muestras"] == "2.30")
        val q = Reporte.informeSimple(Venta(2, "Tiquisque", fecha, bd("2000"), s, emptyList(), castigoAcordado = bd("5"), reglas = SACOS_ACORDADO))
        // Con precio por quintal se usan los nombres del Excel del tiquisque (RP-07).
        assertTrue(q.contains("Kilos castigados: 6.15")) // 123 × 5 %
        assertTrue(!q.contains("Kilos descontados"))
    }

    @Test fun precioPorQuintalSoloEnTiquisque() {
        // Un ñame marcado por quintal se sigue calculando por kilo: la regla del cultivo manda.
        val v = Venta(1, "Ñame", fecha, bd("800"), s, m, unidadPrecio = UnidadPrecio.QUINTAL)
        assertTrue(!v.porQuintal)
        assertEquals(bd("800"), v.precioKilo)
        assertNull(v.precioQuintal)
    }

    @Test fun registroHistoricoMandaSobreElCalculo() {
        val v = Venta(1, "Ñame", fecha, bd("800"), s, m)
        val reg = v.registrar(LocalDateTime.of(2026, 11, 29, 10, 0))
        assertEquals(v.calculoActual.ingreso, reg.ingreso)
        // Si las reglas cambiaran, la venta guardada sigue mostrando el monto que se le envió al comprador.
        val viejo = reg.copy(ingreso = bd("100000"), kilosTotales = bd("125"))
        val guardada = v.copy(registro = viejo)
        assertEquals("₡100 000.00", Formato.colones(guardada.resultado.ingreso))
        assertEquals("125.00", Formato.decimal(guardada.resultado.kilosTotales))
        assertEquals(v.calculoActual.pesoReal, guardada.resultado.pesoReal) // los pesos salen de las listas
        assertTrue(Reporte.justificacion(guardada).contains("Le deben pagar: ₡100 000.00"))
    }

    @Test fun pesoAlto() {
        assertTrue(esPesoAlto(bd("100.01")))
        assertTrue(!esPesoAlto(bd("100")))
        assertTrue(!esPesoAlto(bd("46.00")))
    }

    @Test fun cambioDeCultivo() {
        assertTrue(Reglas.puedeCambiarCultivo(Venta(1, "Ñame", fecha, bd("800"), s, emptyList())))
        assertTrue(!Reglas.puedeCambiarCultivo(Venta(1, "Ñame", fecha, bd("800"), s, m)))
        assertTrue(!Reglas.puedeCambiarCultivo(Venta(1, "Tiquisque", fecha, bd("800"), s, emptyList(), castigoAcordado = bd("0"), reglas = SACOS_ACORDADO)))
        assertTrue(!Reglas.puedeCambiarCultivo(Venta(1, "Tiquisque", fecha, bd("800"), s, emptyList(), castigoQuintal = bd("5"))))
    }

    @Test fun unidadDesdeClave() {
        assertEquals(UnidadPrecio.QUINTAL, UnidadPrecio.de("quintal"))
        assertEquals(UnidadPrecio.KILO, UnidadPrecio.de("kilo"))
        assertEquals(UnidadPrecio.KILO, UnidadPrecio.de("otra"))
    }
}
