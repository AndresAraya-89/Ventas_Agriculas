package com.calculosventas.core

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Reglas por cultivo administrables (ERS 1.5, RF-42 y RF-48, RN-14 y RN-17). */
class ReglasVentaTest {
    @Test fun catalogoFijoDeOnceReglas() {
        assertEquals(11, CatalogoReglas.TODAS.size)
        assertEquals((1..11).toList(), CatalogoReglas.TODAS.map { it.id }.sorted())
        assertEquals(listOf("saco", "caja"), CatalogoReglas.del(GrupoRegla.BULTO).map { it.clave })
        assertEquals(listOf("muestras", "acordado", "no_aplica", "kilos_quintal"), CatalogoReglas.del(GrupoRegla.CASTIGO).map { it.clave })
        assertEquals(listOf("kilo", "quintal"), CatalogoReglas.del(GrupoRegla.PRECIO).map { it.clave })
        assertEquals(listOf("exacto", "kilo_entero", "millar"), CatalogoReglas.del(GrupoRegla.INGRESO).map { it.clave })
    }

    @Test fun deClavesYVuelta() {
        val t = ReglasVenta.deClaves(listOf("quintal", "millar", "saco", "kilo", "kilos_quintal"))
        assertEquals(ReglasVenta.INICIALES.getValue("Tiquisque"), t)
        assertEquals(listOf("saco", "kilos_quintal", "kilo", "quintal", "millar"), t.claves)
        assertEquals(listOf("saco", "muestras", "kilo", "kilo_entero"), ReglasVenta.INICIALES.getValue("Ñame").claves)
        assertEquals(RedondeoIngreso.KILO_ENTERO, ReglasVenta.deClaves(listOf("caja", "acordado", "kilo", "kilo_entero")).ingreso)
    }

    @Test fun unaReglaPorGrupoExclusivo() {
        assertFailsWith<IllegalArgumentException> { ReglasVenta.deClaves(listOf("saco", "caja", "muestras", "kilo", "exacto")) }
        assertFailsWith<IllegalArgumentException> { ReglasVenta.deClaves(listOf("saco", "muestras", "acordado", "kilo", "exacto")) }
        assertFailsWith<IllegalArgumentException> { ReglasVenta.deClaves(listOf("muestras", "kilo", "exacto")) }
        assertFailsWith<IllegalArgumentException> { ReglasVenta.deClaves(listOf("saco", "muestras", "exacto")) } // sin precio
        assertFailsWith<IllegalArgumentException> { ReglasVenta.deClaves(listOf("saco", "muestras", "kilo")) } // sin ingreso
        assertFailsWith<IllegalArgumentException> { ReglasVenta.deClaves(listOf("saco", "muestras", "kilo", "exacto", "millar")) }
    }

    @Test fun resumenYPasos() {
        val ini = ReglasVenta.INICIALES
        assertEquals("Sacos · castigo por muestras · kilo entero", ini.getValue("Ñame").resumen)
        assertEquals("Cajas · sin castigo · kilo entero", ini.getValue("Ayote").resumen)
        assertEquals("Sacos · kilos por quintal · quintal · al millar", ini.getValue("Tiquisque").resumen)
        assertEquals("Sacos · % acordado · quintal", SACOS_ACORDADO.resumen)
        assertEquals(listOf("Cajas", "Castigo", "Calcular"), ini.getValue("Camote").pasos)
        assertEquals(listOf("Sacos", "Calcular"), ini.getValue("Tiquisque").pasos)
        val soloQuintal = ReglasVenta(TipoBulto.SACO, TipoCastigo.NO_APLICA, setOf(UnidadPrecio.QUINTAL))
        assertEquals("Sacos · sin castigo · solo quintal", soloQuintal.resumen)
    }

    @Test fun cultivoNuevoConReglasCombinadasSinTocarElCodigo() {
        // Un cultivo que no existe en el código: en cajas, % acordado y precio por quintal.
        val reglas = ReglasVenta(TipoBulto.CAJA, TipoCastigo.ACORDADO, setOf(UnidadPrecio.QUINTAL))
        val v = Venta(9, "Yuca", LocalDate.of(2026, 11, 30), BigDecimal("100000"), (1..10).map { Bulto(it, BigDecimal("46")) },
            emptyList(), UnidadPrecio.QUINTAL, BigDecimal("5"), reglas = reglas)
        assertEquals("₡950 000.00", Formato.colones(v.resultado.ingreso))
        assertTrue(Reporte.informeSimple(v).contains("(10 cajas)"))
        assertTrue(Reporte.json(v).contains(""""bulto": "caja""""))
        assertTrue(Reporte.json(v).contains(""""castigo": "acordado""""))
    }

    @Test fun laVentaUsaSuCopiaDeReglasNoElNombre() {
        // Una venta de «Ñame» creada cuando el ñame era sin castigo sigue siendo sin castigo (RN-15).
        val sinCastigo = ReglasVenta(TipoBulto.SACO, TipoCastigo.NO_APLICA, setOf(UnidadPrecio.KILO))
        val v = Venta(1, "Ñame", LocalDate.of(2026, 11, 30), BigDecimal("800"), listOf(Bulto(1, BigDecimal("50"))),
            listOf(Muestra(1, BigDecimal("20"), BigDecimal("2"))), reglas = sinCastigo)
        assertEquals("0.00 %", Formato.porcentaje(v.resultado.porcentajeCastigo))
        assertEquals("₡40 000.00", Formato.colones(v.resultado.ingreso))
    }
}

/** Validaciones de la administración de cultivos (RF-47, RF-51, RN-16, RN-18). */
class AdminCultivosTest {
    private val ini = ReglasVenta.INICIALES
    private val cultivos = listOf(
        Cultivo(1, "Tiquisque", "", null, true, ini.getValue("Tiquisque"), ventas = 3),
        Cultivo(2, "Ayote", "", null, true, ini.getValue("Ayote")),
        Cultivo(4, "Ñame", "", null, false, ini.getValue("Ñame")),
    )

    @Test fun normalizarConservaLaEnie() {
        assertEquals("ñame", normalizarTexto("  Ñame "))
        assertEquals("canelo", normalizarTexto("CANÉLO"))
        assertEquals("san jose", normalizarTexto("San   José"))
        assertNotEquals(normalizarTexto("Ñame"), normalizarTexto("Name"))
    }

    @Test fun nombreUnicoSinImportarMayusculasNiTildes() {
        assertEquals("Ya existe un cultivo con ese nombre.", AdminCultivos.errorNombre("áyote", cultivos, null))
        assertNull(AdminCultivos.errorNombre("Ayote", cultivos, 2)) // el mismo cultivo
        assertNull(AdminCultivos.errorNombre("Yuca", cultivos, null))
        assertEquals("Escriba el nombre del cultivo.", AdminCultivos.errorNombre("   ", cultivos, null))
        assertEquals("Máximo 30 caracteres.", AdminCultivos.errorNombre("x".repeat(31), cultivos, null))
    }

    @Test fun conVentasNoSeElimina() {
        assertEquals("Este cultivo tiene ventas: puede desactivarlo, pero no eliminarlo.",
            AdminCultivos.errorEliminar(cultivos[0], cultivos))
        assertNull(AdminCultivos.errorEliminar(cultivos[1], cultivos))
        assertNull(AdminCultivos.errorEliminar(cultivos[2], cultivos)) // inactivo y sin ventas
    }

    @Test fun quedaAlMenosUnCultivoActivo() {
        assertNull(AdminCultivos.errorDesactivar(1, cultivos))
        val unoSolo = listOf(cultivos[0], cultivos[2])
        assertEquals("Debe quedar al menos un cultivo activo.", AdminCultivos.errorDesactivar(1, unoSolo))
        assertEquals("Debe quedar al menos un cultivo activo.", AdminCultivos.errorEliminar(cultivos[1], listOf(cultivos[1])))
    }
}

/** PIN, pregunta de seguridad y bloqueo (RF-43 a RF-45, RN-19, RNF-09). */
class SeguridadTest {
    private val ahora = LocalDateTime.of(2026, 11, 30, 10, 0)
    private val e = Seguridad.crear("2580", Seguridad.PREGUNTAS[0], "Canelo")

    @Test fun noGuardaTextoLegible() {
        assertTrue("2580" !in e.pinHash && "anelo" !in e.respuestaHash)
        assertNotEquals(e.pinSal, e.respuestaSal)
        // La misma clave con otra sal da otra huella.
        assertNotEquals(e.pinHash, Seguridad.crear("2580", Seguridad.PREGUNTAS[0], "Canelo").pinHash)
    }

    @Test fun pinCorrectoEIncorrecto() {
        assertIs<Acceso.Correcto>(Seguridad.verificarPin(e, "2580", ahora).first)
        val (r, e2) = Seguridad.verificarPin(e, "1111", ahora)
        assertEquals(Acceso.Incorrecto(4), r)
        assertEquals(1, e2.intentosFallidos)
        assertEquals(0, Seguridad.verificarPin(e2, "2580", ahora).second.intentosFallidos)
    }

    @Test fun respuestaSinMayusculasTildesNiEspacios() {
        assertIs<Acceso.Correcto>(Seguridad.verificarRespuesta(e, "  canélo ", ahora).first)
        assertIs<Acceso.Incorrecto>(Seguridad.verificarRespuesta(e, "Firulais", ahora).first)
    }

    @Test fun cincoFallosBloqueanCincoMinutos() {
        var s = e
        repeat(4) { s = Seguridad.verificarPin(s, "0000", ahora).second }
        // El quinto fallo (aquí con la respuesta) bloquea: los fallos se suman.
        val (r, bloqueado) = Seguridad.verificarRespuesta(s, "otra", ahora)
        assertEquals(Acceso.Bloqueado(ahora.plusMinutes(5)), r)
        // Bloqueado: ni el PIN correcto entra.
        assertIs<Acceso.Bloqueado>(Seguridad.verificarPin(bloqueado, "2580", ahora.plusMinutes(4)).first)
        // A los 5 minutos se puede volver a intentar.
        assertIs<Acceso.Correcto>(Seguridad.verificarPin(bloqueado, "2580", ahora.plusMinutes(5)).first)
    }

    @Test fun recuperarConPinNuevoConservaLaPregunta() {
        val n = Seguridad.conPinNuevo(e, "1357")
        assertEquals(e.pregunta, n.pregunta)
        assertIs<Acceso.Correcto>(Seguridad.verificarPin(n, "1357", ahora).first)
        assertIs<Acceso.Incorrecto>(Seguridad.verificarPin(n, "2580", ahora).first)
        assertIs<Acceso.Correcto>(Seguridad.verificarRespuesta(n, "canelo", ahora).first)
    }

    @Test fun pinDeCuatroDigitos() {
        assertTrue(Seguridad.pinValido("0123"))
        assertTrue(!Seguridad.pinValido("123"))
        assertTrue(!Seguridad.pinValido("12a4"))
        assertFailsWith<IllegalArgumentException> { Seguridad.crear("12", "¿?", "x") }
    }
}

/** Muestra con dos pesadas: el sistema resta y calcula el % (castigados × 100 ÷ peso real). */
class MuestraPesoLimpioTest {
    private fun bd(s: String) = BigDecimal(s)

    @Test fun restaLasDosPesadasConDosDecimales() {
        val m = Muestra.conPesoLimpio(1, bd("25.80"), bd("24.45"))
        assertEquals(0, bd("1.35").compareTo(m.kilosCastigados))
        assertEquals(0, bd("24.45").compareTo(m.pesoLimpio))
        assertEquals("1.35", Formato.decimal(m.kilosCastigados))
        assertEquals("5.23 %", Formato.porcentaje(m.porcentajeCastigo)) // 1.35 × 100 ÷ 25.80 = 5.2325…
    }

    @Test fun limpioIgualAlRealEsSinCastigo() {
        val m = Muestra.conPesoLimpio(1, bd("30.10"), bd("30.10"))
        assertEquals(0, m.kilosCastigados.signum())
    }

    @Test fun limpioMayorQueElRealNoSeAcepta() {
        assertFailsWith<IllegalArgumentException> { Muestra.conPesoLimpio(1, bd("25.80"), bd("25.81")) }
        assertFailsWith<IllegalArgumentException> { Muestra.conPesoLimpio(1, bd("25.80"), bd("-1")) }
    }

    @Test fun variasMuestrasSumanCastigadosSobrePesoReal() {
        val muestras = listOf(
            Muestra.conPesoLimpio(1, bd("25.80"), bd("24.45")), // 1.35
            Muestra.conPesoLimpio(2, bd("24.20"), bd("23.55")), // 0.65
        )
        val r = CalculoVenta.calcular(bd("500"), emptyList(), muestras)
        assertEquals(0, bd("2.00").compareTo(r.kilosCastigados))
        assertEquals("4.00 %", Formato.porcentaje(r.porcentajeCastigo)) // 2.00 × 100 ÷ 50.00
    }
}
