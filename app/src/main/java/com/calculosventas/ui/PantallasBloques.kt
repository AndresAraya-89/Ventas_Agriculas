package com.calculosventas.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculosventas.VentaViewModel
import com.calculosventas.core.BloqueBultos
import com.calculosventas.core.Bloques
import com.calculosventas.core.Formato
import com.calculosventas.core.Venta

/**
 * Franja de una línea arriba del bulto nuevo (RF-62): el bloque de 10 que se está llenando, cuántos lleva,
 * su suma y el botón «Sumas de 10 en 10» (RF-63). Al completar un bloque muestra [aviso].
 */
@Composable
fun FranjaBloque(venta: Venta, aviso: String?, onSumas: () -> Unit) {
    val b = Bloques.enCurso(venta.bultos)
    val plural = venta.tipoBulto.plural
    Surface(color = AzulOscuro, contentColor = Blanco, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        Text("Bloque ${b.desde}–${b.hasta}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Blanco)
                        Text("${Formato.entero(b.suma)} kg", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Blanco)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(Bloques.TAMANO) { i ->
                            Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i < b.lleva) Blanco else Azul))
                        }
                    }
                    Text("${b.lleva} de ${Bloques.TAMANO} $plural", fontSize = 12.sp, color = AzulBorde)
                }
                Surface(
                    onClick = onSumas, color = Blanco, contentColor = AzulOscuro, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(96.dp).heightIn(min = 52.dp),
                ) {
                    Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Sumas de 10 en 10", fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 15.sp)
                    }
                }
            }
            if (aviso != null) {
                Surface(color = Azul, contentColor = Blanco, shape = RoundedCornerShape(8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(aviso, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Blanco)
                    }
                }
            }
        }
    }
}

/** Franja que separa y suma un bloque de 10 terminado en la lista de bultos (RF-09, RN-24). */
@Composable
fun SeparadorBloque(venta: Venta, bloque: BloqueBultos) {
    Surface(color = AzulOscuro, contentColor = Blanco, shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${venta.tipoBulto.tituloPlural} ${bloque.desde} al ${bloque.hasta}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Blanco)
            Text("Suma ${Formato.entero(bloque.sumaRedondeo)} kg", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Blanco)
        }
    }
}

/** Texto del aviso cuando un bulto cierra un bloque de 10. */
fun avisoBloqueCompleto(venta: Venta, bloque: BloqueBultos): String =
    "Completo: ${venta.tipoBulto.plural} ${bloque.desde} al ${bloque.hasta} suman ${Formato.entero(bloque.sumaRedondeo)} kg"

// ============ Sumas de 10 en 10 (RF-63) ============

@Composable
fun PantallaSumas(vm: VentaViewModel) {
    val venta = vm.venta ?: return
    val b = venta.tipoBulto
    val bloques = remember(venta.bultos) { Bloques.de(venta.bultos) }
    val completos = bloques.count { Bloques.estaCompleto(it) }
    val enCurso = bloques.lastOrNull()?.takeIf { !Bloques.estaCompleto(it) }
    // Abierto al entrar: el último bloque, que es el que se está revisando.
    var abierto by remember { mutableStateOf(bloques.lastIndex) }
    val total = venta.bultos.fold(java.math.BigDecimal.ZERO) { a, x -> a + x.redondeo }

    PantallaBase(
        titulo = "Sumas de 10 en 10", onAtras = { vm.atras() },
        subtitulo = "${venta.cultivo} · ${venta.categoria} · ${venta.bultos.size} ${if (venta.bultos.size == 1) b.singular else b.plural}",
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "resumen") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tarjeta {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Dato("Kilos de los ${b.plural}", "${Formato.entero(total)} kg", destacado = true)
                            Column(horizontalAlignment = Alignment.End) {
                                Text("$completos ${if (completos == 1) "bloque completo" else "bloques completos"}", fontSize = 13.sp, color = TintaSuave)
                                Text(enCurso?.let { "1 en curso (${it.bultos.size} de ${Bloques.TAMANO})" } ?: "ninguno en curso", fontSize = 13.sp, color = TintaSuave)
                            }
                        }
                    }
                    Text("Toque un bloque para ver sus ${b.plural}. Compare cada suma con la hoja de papel.", fontSize = 13.sp, color = TintaSuave)
                    if (bloques.isEmpty()) Text("Todavía no hay ${b.plural} registrados.", color = TintaSuave)
                }
            }
            itemsIndexed(bloques, key = { _, x -> x.desde }) { i, bloque ->
                FilaBloque(venta, bloque, abierto = abierto == i, onClick = { abierto = if (abierto == i) -1 else i })
            }
        }
    }
}

@Composable
private fun FilaBloque(venta: Venta, bloque: BloqueBultos, abierto: Boolean, onClick: () -> Unit) {
    val b = venta.tipoBulto
    val completo = Bloques.estaCompleto(bloque)
    val estado = if (completo) "Completo" else "En curso · ${bloque.bultos.size} de ${Bloques.TAMANO}"
    Surface(
        onClick = onClick, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, if (completo) AzulBorde else Azul),
        color = if (abierto) AzulClaro else Blanco,
        modifier = Modifier.semantics { stateDescription = if (abierto) "Abierto" else "Cerrado" },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${b.tituloPlural} ${bloque.desde} al ${bloque.desde + Bloques.TAMANO - 1}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(estado, fontSize = 12.sp, color = if (completo) TintaSuave else Azul, fontWeight = if (completo) FontWeight.Normal else FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${Formato.entero(bloque.sumaRedondeo)} kg", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Azul)
                    Text("Acum. ${Formato.entero(bloque.acumulado)}", fontSize = 12.sp, color = TintaSuave)
                }
            }
            if (abierto) {
                HorizontalDivider(color = AzulBorde)
                bloque.bultos.chunked(2).forEach { par ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        par.forEach { x ->
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${b.titulo} ${x.numero}", fontSize = 14.sp, color = TintaSuave)
                                Text(
                                    "${Formato.entero(x.redondeo)} kg" + if (x.conDecimales) " (${Formato.decimal(x.pesoReal)})" else "",
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (par.size == 1) Box(Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Suma del bloque", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AzulOscuro)
                    Text("${Formato.entero(bloque.sumaRedondeo)} kg", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AzulOscuro)
                }
            }
        }
    }
}
