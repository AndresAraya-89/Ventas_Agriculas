package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun bd(s: String) = BigDecimal(s)

/** Informe de la venta en PDF (ERS 1.8, RF-60, RF-61, RN-24): el contenido que la app dibuja. */
class InformePdfTest {
    private val fecha = LocalDate.of(2026, 12, 10)
    private val ñame = ReglasVenta(TipoBulto.SACO, TipoCastigo.MUESTRAS, setOf(UnidadPrecio.KILO))

    /** 205 sacos de 45.50 kg (cada uno se redondea a 46) y 4 muestras. */
    private fun ventaGrande(): Venta {
        val sacos = (1..205).map { Bulto(it, bd("45.50")) }
        val muestras = listOf(
            Muestra.conPesoLimpio(1, bd("52.30"), bd("49.40")), Muestra.conPesoLimpio(2, bd("49.85"), bd("46.75")),
            Muestra.conPesoLimpio(3, bd("51.20"), bd("48.80")), Muestra.conPesoLimpio(4, bd("50.60"), bd("47.25")),
        )
        return Venta(12, "Ñame", fecha, bd("800"), sacos, muestras, reglas = ñame)
    }

    @Test fun bloquesDeDiezConSumaYAcumulado() {
        val b = InformePdf.bloques(ventaGrande().bultos)
        assertEquals(21, b.size)
        assertEquals(1, b[0].desde); assertEquals(10, b[0].hasta)
        assertEquals(0, bd("460").compareTo(b[0].sumaRedondeo))
        assertEquals(0, bd("455").compareTo(b[0].sumaReal))
        assertEquals(0, bd("920").compareTo(b[1].acumulado))
        // La última lista trae solo los que quedan: sacos 201 al 205.
        assertEquals(201, b.last().desde); assertEquals(205, b.last().hasta); assertEquals(5, b.last().bultos.size)
        assertEquals(0, bd("9430").compareTo(b.last().acumulado)) // 205 × 46
    }

    @Test fun losBloquesSiguenElNumeroDelBulto() {
        val desordenados = listOf(Bulto(3, bd("10")), Bulto(1, bd("20")), Bulto(2, bd("30")))
        assertEquals(listOf(1, 2, 3), InformePdf.bloques(desordenados).single().bultos.map { it.numero })
        assertTrue(InformePdf.bloques(emptyList()).isEmpty())
    }

    @Test fun contenidoDeUnaVentaConMuestras() {
        val v = ventaGrande()
        val p = InformePdf.de(v)
        assertEquals("Informe de venta · Ñame", p.titulo)
        assertTrue(p.subtitulo.contains("205 sacos + 4 muestras"), p.subtitulo)
        assertEquals("10/12/2026", p.fecha)
        assertEquals(Formato.colones(v.resultado.ingreso), p.ingreso)
        val claves = p.resumen.map { it.first }
        assertTrue("Kilos netos" in claves && "Porcentaje de castigo" in claves && "Kilos descontados" in claves, claves.toString())
        assertTrue("ID venta" !in claves && "Fecha" !in claves && "Ingreso" !in claves)
        assertEquals("9 634.00 kg", p.resumen.toMap()["Kilos netos"]) // 205 × 46 + 52 + 50 + 51 + 51
        // Muestras: 4 filas + total, con peso limpio y % de cada una.
        assertEquals(5, p.muestras.size)
        assertEquals(listOf("1", "52.30", "49.40", "52", "2.90", "5.54 %"), p.muestras[0])
        assertEquals("Total", p.muestras.last()[0])
        assertEquals("5.76 %", p.muestras.last()[5]) // 11.75 × 100 ÷ 203.95
        // Cuadro final: coincide con el resumen.
        assertEquals("Kilos netos" to "9 634.00 kg", p.totalFinal)
        assertTrue(p.notaFinal.contains("9 430 + 204 = 9 634 kg"), p.notaFinal)
        assertEquals("Venta-12-Name.pdf", p.nombreArchivo)
        assertTrue(p.lineaCalculo.startsWith("Cálculo: 9 634.00 kg − 5.76 % = "), p.lineaCalculo)
    }

    @Test fun tiquisquePorQuintalConLosNombresDelExcel() {
        val tiq = ReglasVenta(TipoBulto.SACO, TipoCastigo.KILOS_QUINTAL, setOf(UnidadPrecio.QUINTAL, UnidadPrecio.KILO), RedondeoIngreso.MILLAR)
        val v = Venta(1, "Tiquisque", fecha, bd("50000"),
            listOf("63", "56", "60", "64", "67").mapIndexed { i, x -> Bulto(i + 1, bd(x)) }, emptyList(),
            unidadPrecio = UnidadPrecio.QUINTAL, castigoQuintal = bd("5"), reglas = tiq)
        val p = InformePdf.de(v)
        val r = p.resumen.toMap()
        assertEquals("310.00 kg", r["Kilos brutos"])
        assertEquals("6.74 qq", r["Quintales brutos"])
        assertEquals("5.00 kg", r["Castigo por quintal"])
        assertEquals("33.70 kg", r["Kilos castigados"])
        assertEquals("₡300 330.81", r["Total"])
        assertEquals("₡300 000.00", p.ingreso)
        assertTrue(p.notaIngreso!!.contains("bajado al millar"))
        assertTrue(p.muestras.isEmpty())
        assertEquals("Kilos brutos" to "310.00 kg", p.totalFinal)
        assertEquals(1, p.bloques.size)
        assertTrue(p.lineaCalculo.contains("6.01 qq × ₡50 000.00 = ₡300 330.81"), p.lineaCalculo)
    }

    @Test fun ayoteSinCastigoNiMuestras() {
        val ayote = ReglasVenta(TipoBulto.CAJA, TipoCastigo.NO_APLICA, setOf(UnidadPrecio.KILO))
        val v = Venta(3, "Ayote", fecha, bd("125"), listOf(Bulto(1, bd("20.40")), Bulto(2, bd("19.60"))), emptyList(), reglas = ayote)
        val p = InformePdf.de(v)
        assertEquals("Cajas", p.tituloBultos)
        assertTrue(p.subtitulo.endsWith("2 cajas"), p.subtitulo)
        assertEquals(1, p.cuadroFinal.size)
        assertEquals("Cálculo: 40.00 kg × ₡125.00 = ₡5 000.00", p.lineaCalculo)
    }
}

/** Control de los bultos de 10 en 10 mientras se registran (ERS 1.9, RF-62, RF-63, RN-24, RN-25). */
class BloquesTest {
    private fun bultos(n: Int, peso: String = "48") = (1..n).map { Bulto(it, BigDecimal(peso)) }

    @Test fun bloqueEnCurso() {
        val b279 = Bloques.enCurso(bultos(279))
        assertEquals(271, b279.desde); assertEquals(280, b279.hasta); assertEquals(9, b279.lleva)
        assertEquals(0, BigDecimal("432").compareTo(b279.suma)) // 9 × 48
        // Con 280 el bloque 271–280 queda completo y empieza el 281–290, vacío.
        val b280 = Bloques.enCurso(bultos(280))
        assertEquals(281, b280.desde); assertEquals(290, b280.hasta); assertEquals(0, b280.lleva)
        assertEquals(0, BigDecimal.ZERO.compareTo(b280.suma))
        val vacio = Bloques.enCurso(emptyList())
        assertEquals(1, vacio.desde); assertEquals(10, vacio.hasta); assertEquals(0, vacio.lleva)
    }

    @Test fun bloqueCerradoAlAgregarElBultoDiez() {
        val b = bultos(280)
        val cerrado = Bloques.cerradoPor(b, 280)!!
        assertEquals(271, cerrado.desde); assertEquals(280, cerrado.hasta)
        assertEquals(0, BigDecimal("480").compareTo(cerrado.sumaRedondeo))
        assertEquals(0, BigDecimal("13440").compareTo(cerrado.acumulado))
        assertEquals(null, Bloques.cerradoPor(b, 279))
        assertEquals(null, Bloques.cerradoPor(bultos(279), 279))
    }

    @Test fun laSumaUsaElKiloRedondeado() {
        // 48.75 se dice «49»; 51.40 se dice «51».
        val b = listOf(Bulto(1, BigDecimal("48.75")), Bulto(2, BigDecimal("51.40")), Bulto(3, BigDecimal("50")))
        assertEquals(0, BigDecimal("150").compareTo(Bloques.enCurso(b).suma))
        assertTrue(b[0].conDecimales && b[1].conDecimales)
        assertTrue(!b[2].conDecimales && !Bulto(4, BigDecimal("50.00")).conDecimales)
    }

    @Test fun informeSinDecimalesNoMuestraElRedondeo() {
        val sacos = ReglasVenta(TipoBulto.SACO, TipoCastigo.ACORDADO, setOf(UnidadPrecio.KILO))
        val enteros = Venta(1, "Ñame", LocalDate.of(2026, 12, 10), BigDecimal("800"), bultos(3, "49"), emptyList(),
            castigoAcordado = BigDecimal("6"), reglas = sacos)
        val t = Reporte.informeSimple(enteros)
        assertTrue(!t.contains("Saco 1:") && !t.contains("Redondeo:") && !t.contains("digitado"), t)
        assertTrue(!InformePdf.de(enteros).bultosConDecimales)
        assertEquals("", InformePdf.de(enteros).cuadroFinal.first().pesoReal)

        val conDecimal = enteros.copy(bultos = enteros.bultos + Bulto(4, BigDecimal("48.75")))
        // El resumen de WhatsApp no lleva la lista ni el redondeo (RF-64): eso queda en el PDF.
        val t2 = Reporte.informeSimple(conDecimal)
        assertTrue(!t2.contains("Saco 4:") && !t2.contains("Redondeo:"), t2)
        assertTrue(InformePdf.de(conDecimal).bultosConDecimales)
    }
}
