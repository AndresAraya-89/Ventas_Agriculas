package com.calculosventas.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculosventas.Pantalla
import com.calculosventas.VentaViewModel
import com.calculosventas.core.Formato
import com.calculosventas.core.Reporte
import com.calculosventas.core.TipoCastigo
import com.calculosventas.data.VentaGuardada

// ============ Informe ============

@Composable
fun PantallaInforme(vm: VentaViewModel) {
    val venta = vm.venta ?: return
    val r = venta.resultado
    val calculada = vm.calculada
    var corregir by remember { mutableStateOf(false) }
    PantallaBase(
        titulo = "Informe de venta #${venta.id}", onAtras = { vm.atras() },
        subtitulo = "Ingreso total · ${venta.cultivo} · ${venta.categoria} · ${venta.fecha.format(FECHA)}",
        abajo = {
            if (calculada) {
                BotonPrincipal("Compartir por WhatsApp", onClick = { vm.ir(Pantalla.COMPARTIR) })
            } else {
                BotonPrincipal("Recalcular", onClick = { vm.ir(Pantalla.RESUMEN) })
            }
            BotonSecundario("Nueva venta", onClick = { vm.alInicio() })
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!calculada) {
                Tarjeta(color = AzulClaro, borde = true) {
                    Text("La venta cambió después de calcularla", fontWeight = FontWeight.SemiBold)
                    Text("Toque «Recalcular» para actualizar el resultado antes de compartirlo o justificarlo.", fontSize = 13.sp, color = TintaSuave)
                }
            }
            Tarjeta(color = Azul) {
                Text(if (calculada) "Ingreso" else "Ingreso (sin recalcular)", color = Blanco, fontSize = 14.sp)
                Text(Formato.colones(r.ingreso), color = Blanco, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                if (venta.alMillar) {
                    Text("Total ${Formato.colones(r.total)} · bajado al millar", color = Blanco, fontSize = 14.sp)
                }
            }
            if (calculada) BotonSecundario("Ver justificación del cálculo", onClick = { vm.ir(Pantalla.JUSTIFICACION) })
            Surface(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.5.dp, AzulBorde), color = Blanco) {
                Column {
                    val q = venta.porQuintalExcel
                    val filas = if (q != null) buildList {
                        // Nombres y orden de la hoja Ingresos del Excel del tiquisque (RP-07).
                        add("ID venta" to venta.id.toString())
                        add("Tipo" to venta.categoria)
                        add("Kilos brutos" to Formato.decimal(q.kilosBrutos))
                        add("Quintales brutos" to Formato.decimal(q.quintalesBrutos))
                        add("Castigo por quintal" to "${Formato.decimal(q.castigoPorQuintal)} kg")
                        add("Kilos castigados" to Formato.decimal(q.kilosCastigados))
                        add("Kilos netos" to Formato.decimal(q.kilosNetos))
                        add("Quintales netos" to Formato.decimal(q.quintalesNetos))
                        if (venta.porQuintal) add("Precio por quintal" to Formato.colones(venta.precioQuintal!!))
                        else add("Precio por kilo" to Formato.colones(r.precioPorKilo))
                        add("Total" to Formato.colones(r.total))
                        add("Ingreso" to Formato.colones(r.ingreso))
                        add("Fecha" to venta.fecha.format(FECHA))
                    } else buildList {
                        add("ID venta" to venta.id.toString())
                        add("Categoría" to venta.categoria)
                        if (venta.porQuintal) add("Precio por quintal (46 kg)" to Formato.colones(venta.precioQuintal!!))
                        add("Precio (por kilo)" to Formato.colones(r.precioPorKilo))
                        add("Kilos netos" to Formato.decimal(r.kilosNetos))
                        when (venta.tipoCastigo) {
                            TipoCastigo.MUESTRAS -> {
                                add("Kilos de muestra" to Formato.decimal(r.kilosMuestra))
                                add("Kilos castigados en muestras" to Formato.decimal(r.kilosCastigados))
                                add("Porcentaje de castigo" to Formato.porcentaje(r.porcentajeCastigo))
                                add("Kilos descontados" to Formato.decimal(r.kilosDescontados))
                            }
                            TipoCastigo.ACORDADO -> {
                                add("Castigo acordado" to Formato.porcentaje(r.porcentajeCastigo))
                                add("Kilos descontados" to Formato.decimal(r.kilosDescontados))
                            }
                            TipoCastigo.NO_APLICA -> add("Castigo" to "No aplica")
                            TipoCastigo.KILOS_QUINTAL -> {}
                        }
                        add("Kilos totales" to Formato.decimal(r.kilosTotales))
                        if (venta.alMillar) add("Total" to Formato.colones(r.total))
                        add("Ingreso" to Formato.colones(r.ingreso))
                        add("Fecha" to venta.fecha.format(FECHA))
                    }
                    filas.forEachIndexed { i, (k, v) ->
                        FilaDato(k, v, fuerte = k == "Ingreso")
                        if (i < filas.lastIndex) HorizontalDivider(color = AzulBorde)
                    }
                }
            }
            Tarjeta {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dato(if (venta.tipoCastigo == TipoCastigo.MUESTRAS) "Peso real (${venta.tipoBulto.plural} + muestras)" else "Peso real (${venta.tipoBulto.plural})", "${Formato.decimal(r.pesoReal)} kg")
                    Dato("Redondeo", "${Formato.conSigno(r.diferenciaRedondeo)} kg")
                }
            }
            TextButton(onClick = { vm.ir(Pantalla.BULTOS) }) {
                Text(
                    if (venta.tipoCastigo == TipoCastigo.MUESTRAS) "Corregir ${venta.tipoBulto.plural} o muestras" else "Corregir ${venta.tipoBulto.plural}",
                    color = Azul,
                )
            }
            TextButton(onClick = { vm.ir(Pantalla.RESUMEN) }) {
                val castigoEnCalcular = venta.tipoCastigo == TipoCastigo.ACORDADO || venta.tipoCastigo == TipoCastigo.KILOS_QUINTAL
                Text(if (castigoEnCalcular) "Cambiar precio o castigo" else "Cambiar precio", color = Azul)
            }
            TextButton(onClick = { corregir = true }) { Text("Cambiar cultivo o categoría", color = Azul) }
        }
    }
    if (corregir) {
        CorregirVentaDialogo(venta, vm.cultivosActivos, onGuardar = { cultivo, categoria -> vm.corregir(cultivo, categoria); corregir = false },
            onCancelar = { corregir = false })
    }
}

// ============ Compartir ============

@Composable
fun PantallaCompartir(vm: VentaViewModel) {
    val venta = vm.venta ?: return
    val context = LocalContext.current
    val simple = remember(venta) { Reporte.informeSimple(venta) }
    val json = remember(venta) { Reporte.json(venta) }

    PantallaBase(titulo = "Compartir por WhatsApp", onAtras = { vm.atras() }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("A · Informe simple", fontWeight = FontWeight.Bold)
                Text("El que más se usa", fontSize = 12.sp, color = TintaSuave)
            }
            Surface(color = AzulClaro, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(simple.replace("*", ""), fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(14.dp))
            }
            BotonPrincipal("Enviar informe simple", onClick = { compartirTexto(context, simple) })

            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("B · Respaldo de datos (JSON)", fontWeight = FontWeight.Bold)
                Text("Para el Excel en casa", fontSize = 12.sp, color = TintaSuave)
            }
            Surface(color = AzulOscuro, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    json, color = AzulClaro, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 16.sp,
                    maxLines = 14, modifier = Modifier.padding(14.dp),
                )
            }
            BotonSecundario("Enviar JSON por WhatsApp", onClick = { compartirTexto(context, json) })
        }
    }
}

// ============ Historial ============

@Composable
fun PantallaHistorial(vm: VentaViewModel) {
    var borrar by remember { mutableStateOf<VentaGuardada?>(null) }
    PantallaBase(titulo = "Historial de ventas", onAtras = { vm.atras() }, subtitulo = "Guardado en este teléfono") {
        if (vm.historial.isEmpty()) {
            Text("Todavía no hay ventas guardadas.", color = TintaSuave, modifier = Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(vm.historial, key = { it.venta.id }) { g ->
                val v = g.venta
                Surface(
                    onClick = { vm.abrir(v.id) }, shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, AzulBorde), color = Blanco,
                ) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Venta #${v.id} · ${v.cultivo} · ${v.categoria}", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text("${v.fecha.format(FECHA)} · ${v.bultos.size} ${if (v.bultos.size == 1) v.tipoBulto.singular else v.tipoBulto.plural}",
                                fontSize = 13.sp, color = TintaSuave)
                            Text(
                                if (g.calculada) Formato.colones(v.resultado.ingreso) else "En curso (sin calcular)",
                                fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (g.calculada) Azul else TintaSuave,
                            )
                        }
                        IconButton(onClick = { borrar = g }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Eliminar venta ${v.id}", tint = TintaSuave)
                        }
                    }
                }
            }
        }
    }
    borrar?.let { g ->
        ConfirmarBorrar(
            "Venta #${g.venta.id} de ${g.venta.cultivo} con todos sus ${g.venta.tipoBulto.plural} y muestras. No se puede deshacer.",
            onSi = { vm.eliminarVenta(g.venta.id); borrar = null }, onNo = { borrar = null },
        )
    }
}
