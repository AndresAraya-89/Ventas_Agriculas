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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.calculosventas.core.InformePdf
import com.calculosventas.core.Reporte
import com.calculosventas.core.TipoCastigo
import com.calculosventas.data.PdfVenta
import com.calculosventas.data.VentaGuardada
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
                    val filas = Reporte.filasInforme(venta)
                    filas.forEachIndexed { i, (k, v) ->
                        FilaDato(k, v, fuerte = k == "Ingreso")
                        if (i < filas.lastIndex) HorizontalDivider(color = AzulBorde)
                    }
                }
            }
            if (Reporte.hayDecimales(venta)) Tarjeta {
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
    val alcance = rememberCoroutineScope()
    var armando by remember { mutableStateOf(false) }

    PantallaBase(titulo = "Compartir por WhatsApp", onAtras = { vm.atras() }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // RF-64: el PDF va primero; es el informe formal y no tiene el límite de caracteres de WhatsApp.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("A · Informe en PDF", fontWeight = FontWeight.Bold)
                Text("El informe formal", fontSize = 12.sp, color = TintaSuave)
            }
            Surface(color = AzulClaro, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Resumen, ingreso, muestras y los ${venta.bultos.size} ${venta.tipoBulto.plural} en listas de 10 con su suma. " +
                        "Es el que se envía a los socios y al comprador. " +
                        "El PDF se arma en el momento y no se guarda en el teléfono.",
                    fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(14.dp),
                )
            }
            BotonPrincipal(if (armando) "Armando el PDF…" else "Compartir PDF", onClick = {
                if (armando) return@BotonPrincipal
                armando = true
                alcance.launch {
                    val archivo = runCatching {
                        withContext(Dispatchers.IO) { PdfVenta.crear(context, InformePdf.de(venta)) }
                    }.getOrNull()
                    armando = false
                    if (archivo != null) PdfVenta.compartir(context, archivo)
                    else Toast.makeText(context, "No se pudo crear el PDF", Toast.LENGTH_LONG).show()
                }
            })

            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("B · Resumen por WhatsApp", fontWeight = FontWeight.Bold)
                Text("Sin la lista de ${venta.tipoBulto.plural}", fontSize = 12.sp, color = TintaSuave)
            }
            Surface(color = AzulClaro, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(simple.replace("*", "").replace("_", ""), fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(14.dp))
            }
            BotonSecundario("Enviar resumen", onClick = { compartirTexto(context, simple) })

            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("C · Respaldo de datos (JSON)", fontWeight = FontWeight.Bold)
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
