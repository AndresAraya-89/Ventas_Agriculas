package com.calculosventas.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculosventas.CULTIVOS
import com.calculosventas.Pantalla
import com.calculosventas.VentaViewModel
import com.calculosventas.core.Bulto
import com.calculosventas.core.Formato
import com.calculosventas.core.Muestra
import com.calculosventas.core.Saco
import com.calculosventas.core.redondearKilos
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

val FECHA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

// ============ Inicio ============

@Composable
fun PantallaInicio(vm: VentaViewModel) {
    PantallaBase(titulo = "Cálculos de Ventas", onAtras = null, subtitulo = "¿Qué cultivo vas a vender?") {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CULTIVOS.chunked(2).forEach { fila ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    fila.forEach { c ->
                        val sel = c == vm.cultivoElegido
                        Surface(
                            onClick = { vm.cultivoElegido = c },
                            color = if (sel) Azul else Blanco,
                            contentColor = if (sel) Blanco else Tinta,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(2.dp, if (sel) Azul else AzulBorde),
                            modifier = Modifier.weight(1f).heightIn(min = 110.dp),
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    Modifier.size(40.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Surface(color = if (sel) Blanco else AzulClaro, shape = CircleShape, modifier = Modifier.size(40.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(c.take(1), color = Azul, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        }
                                    }
                                }
                                Text(c, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                Text("en ${Bulto.de(c).plural}", fontSize = 13.sp, color = if (sel) Blanco else TintaSuave)
                            }
                        }
                    }
                }
            }
            Tarjeta {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dato("Cultivo", vm.cultivoElegido)
                    Dato("Fecha (automática)", LocalDate.now().format(FECHA))
                }
            }
            BotonPrincipal("Iniciar venta de ${vm.cultivoElegido}", onClick = { vm.nuevaVenta() })
            BotonSecundario("Historial de ventas", onClick = { vm.ir(Pantalla.HISTORIAL) })
            Text("AYUDA", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TintaSuave)
            BotonSecundario("Manual de usuario", onClick = { vm.ir(Pantalla.MANUAL) })
        }
    }
}

// ============ Sacos ============

@Composable
fun PantallaSacos(vm: VentaViewModel) {
    val venta = vm.venta ?: return
    var texto by remember { mutableStateOf("") }
    var editar by remember { mutableStateOf<Saco?>(null) }
    var borrar by remember { mutableStateOf<Saco?>(null) }
    val peso = Formato.leerPeso(texto)

    val b = venta.bulto
    val redondeados = venta.sacos.sumOf { it.redondeo }
    val reales = venta.sacos.sumOf { it.pesoReal }

    PantallaBase(
        titulo = "${b.tituloPlural} · ${venta.cultivo}", onAtras = { vm.atras() }, paso = 1, pasoUno = b.tituloPlural,
        abajo = { BotonPrincipal("Continuar al castigo", onClick = { vm.ir(Pantalla.CASTIGO) }, enabled = venta.sacos.isNotEmpty()) },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Tarjeta {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${b.nuevo} ${b.singular}", fontWeight = FontWeight.SemiBold)
                    Text("${b.titulo} N.º ${venta.sacos.size + 1}", color = TintaSuave)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CampoPeso(texto, { texto = it }, "Peso real (kg)", modifier = Modifier.weight(1f))
                    Button(
                        onClick = { peso?.let { vm.agregarSaco(it); texto = "" } },
                        enabled = peso != null, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) { Text("Agregar", fontWeight = FontWeight.SemiBold) }
                }
                if (peso != null) VistaRedondeo(peso)
            }
            Tarjeta(color = Blanco, borde = true) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dato("${b.tituloPlural} (redondeados)", "${Formato.entero(redondeados)} kg", destacado = true)
                    Dato(b.tituloPlural, venta.sacos.size.toString())
                }
                Text(
                    "Peso real ${Formato.decimal(reales)} kg · Redondeo ${Formato.conSigno(redondeados - reales)} kg",
                    fontSize = 13.sp, color = TintaSuave,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Registro de ${b.plural}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Último agregado arriba", fontSize = 12.sp, color = TintaSuave)
            }
        }
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(venta.sacos.reversed(), key = { it.numero }) { s ->
                FilaRegistro(
                    etiqueta = "${b.titulo} ${s.numero}",
                    principal = "${Formato.entero(s.redondeo)} kg",
                    secundario = "Real ${Formato.decimal(s.pesoReal)} · ${Formato.conSigno(s.diferencia)}",
                    onEditar = { editar = s }, onBorrar = { borrar = s },
                )
            }
        }
    }

    editar?.let { s ->
        EditarPesoDialogo("Editar ${b.singular} ${s.numero}", s.pesoReal, null,
            onGuardar = { p, _ -> vm.editarSaco(s.numero, p); editar = null }, onCancelar = { editar = null })
    }
    borrar?.let { s ->
        ConfirmarBorrar("${b.titulo} ${s.numero} (${Formato.decimal(s.pesoReal)} kg). ${b.los} ${b.plural} siguientes se renumeran.",
            onSi = { vm.eliminarSaco(s.numero); borrar = null }, onNo = { borrar = null })
    }
}

@Composable
private fun VistaRedondeo(peso: BigDecimal) {
    val r = redondearKilos(peso)
    Surface(color = Blanco, shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Redondeo: ${Formato.entero(r)} kg", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Diferencia: ${Formato.conSigno(r - peso)} kg", fontSize = 14.sp, color = AzulOscuro)
        }
    }
}

@Composable
fun FilaRegistro(etiqueta: String, principal: String, secundario: String, onEditar: () -> Unit, onBorrar: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, AzulBorde), color = Blanco) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = AzulClaro, shape = RoundedCornerShape(8.dp)) {
                Text(etiqueta, color = Azul, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(principal, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(secundario, fontSize = 12.sp, color = TintaSuave)
            }
            IconButton(onClick = onEditar) { Icon(Icons.Filled.Edit, contentDescription = "Editar $etiqueta", tint = Azul) }
            IconButton(onClick = onBorrar) { Icon(Icons.Filled.Delete, contentDescription = "Eliminar $etiqueta", tint = TintaSuave) }
        }
    }
}

// ============ Castigo ============

@Composable
fun PantallaCastigo(vm: VentaViewModel) {
    val venta = vm.venta ?: return
    var pesoTxt by remember { mutableStateOf("") }
    var castigoTxt by remember { mutableStateOf("") }
    var editar by remember { mutableStateOf<Muestra?>(null) }
    var borrar by remember { mutableStateOf<Muestra?>(null) }
    val peso = Formato.leerPeso(pesoTxt)
    val castigo = Formato.leerPesoOCero(castigoTxt)
    val valido = peso != null && castigo != null && castigo <= peso
    val r = venta.resultado
    val muestrasRedondeadas = venta.muestras.sumOf { it.redondeo }

    PantallaBase(
        titulo = "Castigo · Muestras", onAtras = { vm.atras() }, paso = 2, pasoUno = venta.bulto.tituloPlural,
        abajo = { BotonPrincipal("Continuar al resumen", onClick = { vm.ir(Pantalla.RESUMEN) }) },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Tarjeta {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Nueva muestra", fontWeight = FontWeight.SemiBold)
                    Text("Muestra N.º ${venta.muestras.size + 1}", color = TintaSuave)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CampoPeso(pesoTxt, { pesoTxt = it }, "Peso real (kg)", modifier = Modifier.weight(1f))
                    CampoPeso(castigoTxt, { castigoTxt = it }, "Castigados", permitirCero = true, modifier = Modifier.weight(1f))
                }
                if (peso != null && castigo != null && castigo > peso) {
                    Text("Los kilos castigados no pueden ser más que el peso de la muestra.", fontSize = 13.sp, color = AzulOscuro)
                }
                if (valido) {
                    val m = Muestra(0, peso!!, castigo!!)
                    Surface(color = Blanco, shape = RoundedCornerShape(10.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("A la lista: ${Formato.entero(m.redondeo)} kg", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("% muestra: ${Formato.porcentaje(m.porcentajeCastigo)}", fontSize = 14.sp, color = AzulOscuro)
                        }
                    }
                }
                BotonPrincipal("Agregar muestra", enabled = valido, onClick = {
                    vm.agregarMuestra(peso!!, castigo!!); pesoTxt = ""; castigoTxt = ""
                })
            }
            Tarjeta(color = Blanco, borde = true) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dato("Muestra real", Formato.decimal(r.kilosMuestra))
                    Dato("Castigados", Formato.decimal(r.kilosCastigados))
                    Dato("% castigo", Formato.porcentaje(r.porcentajeCastigo), destacado = true)
                }
                Text(
                    "Las muestras también se pagan: ${Formato.entero(muestrasRedondeadas)} kg se suman a los kilos netos (${Formato.entero(r.kilosNetos)} kg).",
                    fontSize = 13.sp, color = AzulOscuro,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Registro de muestras", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Última agregada arriba", fontSize = 12.sp, color = TintaSuave)
            }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(venta.muestras.reversed(), key = { it.numero }) { m ->
                FilaRegistro(
                    etiqueta = "M${m.numero}",
                    principal = "${Formato.entero(m.redondeo)} kg en lista",
                    secundario = "Real ${Formato.decimal(m.pesoReal)} · Castigo ${Formato.decimal(m.kilosCastigados)} kg",
                    onEditar = { editar = m }, onBorrar = { borrar = m },
                )
            }
        }
    }

    editar?.let { m ->
        EditarPesoDialogo("Editar muestra ${m.numero}", m.pesoReal, m.kilosCastigados,
            onGuardar = { p, c -> vm.editarMuestra(m.numero, p, c!!); editar = null }, onCancelar = { editar = null })
    }
    borrar?.let { m ->
        ConfirmarBorrar("Muestra ${m.numero} (${Formato.decimal(m.pesoReal)} kg). Las siguientes se renumeran.",
            onSi = { vm.eliminarMuestra(m.numero); borrar = null }, onNo = { borrar = null })
    }
}

// ============ Resumen ============

@Composable
fun PantallaResumen(vm: VentaViewModel) {
    val venta = vm.venta ?: return
    var precioTxt by remember {
        mutableStateOf(venta.precioPorKilo.takeIf { it.signum() > 0 }?.toPlainString() ?: "")
    }
    val precio = Formato.leerPeso(precioTxt)
    val r = venta.resultado

    PantallaBase(
        titulo = "Resumen de la venta", onAtras = { vm.atras() }, paso = 3, pasoUno = venta.bulto.tituloPlural,
        abajo = {
            BotonPrincipal("Calcular", enabled = precio != null && venta.sacos.isNotEmpty(), onClick = { vm.calcular(precio!!) })
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Tarjeta {
                Text("Precio por kilo (₡)", fontWeight = FontWeight.SemiBold)
                CampoPeso(precioTxt, { precioTxt = it }, "Precio por kilo")
                Text("Es el único dato que falta: lo demás viene de las listas.", fontSize = 13.sp, color = TintaSuave)
            }
            Surface(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.5.dp, AzulBorde), color = Blanco) {
                Column {
                    FilaDato("Cultivo", venta.cultivo); HorizontalDivider(color = AzulBorde)
                    FilaDato("Fecha (automática)", venta.fecha.format(FECHA)); HorizontalDivider(color = AzulBorde)
                    FilaDato("Kilos netos · ${venta.bulto.plural} + muestras", "${Formato.decimal(r.kilosNetos)} kg"); HorizontalDivider(color = AzulBorde)
                    FilaDato("Kilos de muestra (real)", "${Formato.decimal(r.kilosMuestra)} kg"); HorizontalDivider(color = AzulBorde)
                    FilaDato("Kilos castigados", "${Formato.decimal(r.kilosCastigados)} kg"); HorizontalDivider(color = AzulBorde)
                    FilaDato("Porcentaje de castigo", Formato.porcentaje(r.porcentajeCastigo), fuerte = true); HorizontalDivider(color = AzulBorde)
                    FilaDato("Redondeo (real ${Formato.decimal(r.pesoReal)})", "${Formato.conSigno(r.diferenciaRedondeo)} kg")
                }
            }
            if (venta.sacos.isEmpty()) Text("Agregue al menos un saco para poder calcular.", color = AzulOscuro, fontSize = 14.sp)
        }
    }
}
