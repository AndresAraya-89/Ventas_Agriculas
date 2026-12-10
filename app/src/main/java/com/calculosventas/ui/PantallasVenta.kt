package com.calculosventas.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculosventas.BorradorPrecio
import com.calculosventas.Pantalla
import com.calculosventas.VentaViewModel
import com.calculosventas.core.CATEGORIAS
import com.calculosventas.core.UnidadPrecio
import com.calculosventas.core.esPesoAlto
import com.calculosventas.core.esCastigoQuintalValido
import com.calculosventas.core.TipoCastigo
import com.calculosventas.core.precioKiloDesdeQuintal
import com.calculosventas.core.Formato
import com.calculosventas.core.Muestra
import com.calculosventas.core.Reporte
import com.calculosventas.core.Bulto
import com.calculosventas.core.Bloques
import com.calculosventas.core.redondearKilos
import com.calculosventas.core.Venta
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

val FECHA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

// ============ Inicio ============

/** Inicio: lista desplegable con los cultivos activos, en lugar de un botón por cultivo (RF-01). */
@Composable
fun PantallaInicio(vm: VentaViewModel) {
    val elegido = vm.cultivoElegido
    var abierta by remember { mutableStateOf(false) }
    PantallaBase(titulo = "Cálculos de Ventas", onAtras = null, subtitulo = "¿Qué cultivo vas a vender?") {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Cultivo", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Box {
                    Surface(
                        onClick = { abierta = true },
                        shape = RoundedCornerShape(12.dp), color = Blanco, border = BorderStroke(1.5.dp, AzulBorde),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                            .semantics { contentDescription = "Cultivo: ${elegido?.nombre ?: "ninguno"}. Toque para cambiar." },
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (elegido != null) FotoCultivo(elegido.foto, elegido.nombre, 44.dp)
                            Column(Modifier.weight(1f)) {
                                Text(elegido?.nombre ?: "No hay cultivos activos", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                if (elegido != null) Text(elegido.reglas.resumen, fontSize = 12.sp, color = TintaSuave)
                            }
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Azul)
                        }
                    }
                    DropdownMenu(expanded = abierta, onDismissRequest = { abierta = false }, containerColor = Blanco) {
                        vm.cultivosActivos.forEach { c ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(c.nombre, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                        Text(c.reglas.resumen, fontSize = 12.sp, color = TintaSuave)
                                    }
                                },
                                leadingIcon = { FotoCultivo(c.foto, c.nombre, 40.dp) },
                                onClick = { vm.cultivoElegidoId = c.id; abierta = false },
                                modifier = Modifier.heightIn(min = 56.dp),
                            )
                        }
                    }
                }
                Text("Viene seleccionado el cultivo de su última venta.", fontSize = 12.sp, color = TintaSuave)
            }
            if (elegido != null) {
                Surface(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.5.dp, AzulBorde), color = Blanco) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        FotoCultivo(elegido.foto, elegido.nombre, 96.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(elegido.nombre, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            if (elegido.descripcion.isNotBlank()) {
                                Text(elegido.descripcion, fontSize = 13.sp, lineHeight = 18.sp, color = TintaSuave)
                            }
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Categoría del producto", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Selector(CATEGORIAS, vm.categoriaElegida, { vm.categoriaElegida = it })
                Text("Cada categoría tiene su precio. Si la entrega trae primera y segunda, registre una venta por categoría.",
                    fontSize = 12.sp, color = TintaSuave)
            }
            if (elegido != null) {
                Tarjeta {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Dato("Nueva venta", "${elegido.nombre} · ${vm.categoriaElegida}")
                        Dato("Fecha (automática)", LocalDate.now().format(FECHA))
                    }
                }
                BotonPrincipal("Iniciar venta de ${elegido.nombre} de ${vm.categoriaElegida.lowercase()}", onClick = { vm.nuevaVenta() })
            }
            BotonSecundario("Historial de ventas", onClick = { vm.ir(Pantalla.HISTORIAL) })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonSecundario("Manual", onClick = { vm.ir(Pantalla.MANUAL) }, modifier = Modifier.weight(1f))
                BotonSecundario("Administración", onClick = { vm.entrarAdministracion() }, modifier = Modifier.weight(1f))
            }
        }
    }
}

// ============ Bultos ============

@Composable
fun PantallaBultos(vm: VentaViewModel) {
    val venta = vm.venta ?: return
    var texto by remember { mutableStateOf("") }
    var editar by remember { mutableStateOf<Bulto?>(null) }
    var borrar by remember { mutableStateOf<Bulto?>(null) }
    var pesoAlto by remember { mutableStateOf<Pair<BigDecimal, () -> Unit>?>(null) }
    var corregir by remember { mutableStateOf(false) }
    val peso = Formato.leerPeso(texto)
    // RF-38: un peso mayor que 100 kg se confirma antes de guardarlo.
    fun conConfirmacion(p: BigDecimal, guardar: () -> Unit) = if (esPesoAlto(p)) pesoAlto = p to guardar else guardar()

    val b = venta.tipoBulto
    val redondeados = venta.bultos.sumOf { it.redondeo }
    val bloques = remember(venta.bultos) { Bloques.de(venta.bultos) }
    // Aviso del bloque de 10 que se acaba de completar (RF-62): sale al agregar el bulto 10, 20, 30…
    var aviso by remember { mutableStateOf<String?>(null) }
    var cantidadAnterior by remember { mutableIntStateOf(venta.bultos.size) }
    LaunchedEffect(venta.bultos.size) {
        val n = venta.bultos.size
        aviso = if (n == cantidadAnterior + 1) Bloques.cerradoPor(venta.bultos, n)?.let { avisoBloqueCompleto(venta, it) } else null
        cantidadAnterior = n
    }

    PantallaBase(
        titulo = "${b.tituloPlural} · ${venta.cultivo}", onAtras = { vm.atras() }, paso = 1, pasos = pasosDe(venta), onPaso = vm::irAPaso,
        subtitulo = "Categoría: ${venta.categoria}",
        abajo = {
            if (venta.tipoCastigo == TipoCastigo.MUESTRAS) {
                BotonPrincipal("Continuar al castigo", onClick = { vm.ir(Pantalla.CASTIGO) }, enabled = venta.bultos.isNotEmpty())
            } else {
                BotonPrincipal("Continuar a calcular", onClick = { vm.ir(Pantalla.RESUMEN) }, enabled = venta.bultos.isNotEmpty())
            }
        },
    ) {
        ListaDeslizable(Modifier.weight(1f), cabecera = {
            FranjaBloque(venta, aviso, onSumas = { vm.ir(Pantalla.SUMAS) })
            Tarjeta {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${b.nuevo} ${b.singular}", fontWeight = FontWeight.SemiBold)
                    Text("${b.titulo} N.º ${venta.bultos.size + 1}", color = TintaSuave)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CampoPeso(texto, { texto = it }, "Peso real (kg)", modifier = Modifier.weight(1f))
                    Button(
                        onClick = { peso?.let { p -> conConfirmacion(p) { vm.agregarBulto(p); texto = "" } } },
                        enabled = peso != null, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) { Text("Agregar", fontWeight = FontWeight.SemiBold) }
                }
                if (peso != null && peso.compareTo(redondearKilos(peso)) != 0) VistaRedondeo(peso)
                if (venta.tipoCastigo == TipoCastigo.MUESTRAS) {
                    Text("Los ${b.plural} de muestra no se registran aquí: se anotan en el paso Castigo.", fontSize = 12.sp, color = TintaSuave)
                }
            }
            // Solo los kilos: la pesa se lee y se dice en kilos enteros (RN-25). La cantidad está aquí, no en un título.
            Tarjeta(color = Blanco, borde = true) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dato("Kilos de los ${b.plural}", "${Formato.entero(redondeados)} kg", destacado = true)
                    Dato(b.tituloPlural, venta.bultos.size.toString())
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { corregir = true }) { Text("Cambiar cultivo o categoría", fontSize = 13.sp, color = Azul) }
            }
        }) {
            // El último arriba; encima de cada bloque de 10 terminado, una franja con su suma (RF-09, RN-24).
            venta.bultos.reversed().forEach { s ->
                if (s.numero % Bloques.TAMANO == 0) {
                    bloques.getOrNull(s.numero / Bloques.TAMANO - 1)?.let { bloque ->
                        item(key = "bloque-${bloque.desde}") { SeparadorBloque(venta, bloque) }
                    }
                }
                item(key = s.numero) {
                    FilaRegistro(
                        etiqueta = "${b.titulo} ${s.numero}",
                        principal = "${Formato.entero(s.redondeo)} kg",
                        secundario = if (s.conDecimales) "Digitado ${Formato.decimal(s.pesoReal)}" else null,
                        onEditar = { editar = s }, onBorrar = { borrar = s },
                    )
                }
            }
        }
    }

    editar?.let { s ->
        EditarPesoDialogo("Editar ${b.singular} ${s.numero}", s.pesoReal, null,
            onGuardar = { p, _ -> editar = null; conConfirmacion(p) { vm.editarBulto(s.numero, p) } }, onCancelar = { editar = null })
    }
    pesoAlto?.let { (p, guardar) ->
        ConfirmarPesoAlto(p, onSi = { guardar(); pesoAlto = null }, onCorregir = { pesoAlto = null })
    }
    if (corregir) {
        CorregirVentaDialogo(venta, vm.cultivosActivos, onGuardar = { cultivo, categoria -> vm.corregir(cultivo, categoria); corregir = false },
            onCancelar = { corregir = false })
    }
    borrar?.let { s ->
        ConfirmarBorrar("${b.titulo} ${s.numero} (${Formato.decimal(s.pesoReal)} kg). ${b.los} ${b.plural} siguientes se renumeran.",
            onSi = { vm.eliminarBulto(s.numero); borrar = null }, onNo = { borrar = null })
    }
}

/**
 * Lista que se desliza completa: la cabecera (agregar y totales) sube con los registros, así
 * al revisar una venta grande (ej. 143 sacos) se ven muchos a la vez. Al bajar aparece un
 * botón para volver arriba, donde se agrega el siguiente.
 */
@Composable
private fun ListaDeslizable(
    modifier: Modifier,
    cabecera: @Composable () -> Unit,
    registros: LazyListScope.() -> Unit,
) {
    val estado = rememberLazyListState()
    val alcance = rememberCoroutineScope()
    val lejosDeArriba by remember { derivedStateOf { estado.firstVisibleItemIndex > 0 } }
    Box(modifier.fillMaxWidth()) {
        LazyColumn(
            Modifier.fillMaxSize(), state = estado,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "cabecera") {
                Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { cabecera() }
            }
            registros()
        }
        if (lejosDeArriba) {
            SmallFloatingActionButton(
                onClick = { alcance.launch { estado.animateScrollToItem(0) } },
                containerColor = Azul, contentColor = Blanco,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp), // al centro: no tapa el lápiz ni el bote
            ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Volver arriba") }
        }
    }
}

@Composable
private fun VistaRedondeo(peso: BigDecimal) {
    val r = redondearKilos(peso)
    // Solo cuando se digitan decimales (RF-08): a qué kilo entero se redondea.
    Surface(color = Blanco, shape = RoundedCornerShape(10.dp)) {
        Text(
            "Se registra como ${Formato.entero(r)} kg (desde .50 sube al kilo siguiente)",
            fontSize = 14.sp, color = AzulOscuro, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun FilaRegistro(etiqueta: String, principal: String, secundario: String?, onEditar: () -> Unit, onBorrar: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, AzulBorde), color = Blanco) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = AzulClaro, shape = RoundedCornerShape(8.dp)) {
                Text(etiqueta, color = Azul, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(principal, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (secundario != null) Text(secundario, fontSize = 12.sp, color = TintaSuave)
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
    var limpioTxt by remember { mutableStateOf("") }
    var editar by remember { mutableStateOf<Muestra?>(null) }
    var borrar by remember { mutableStateOf<Muestra?>(null) }
    val peso = Formato.leerPeso(pesoTxt)
    val limpio = Formato.leerPesoOCero(limpioTxt)
    val valido = peso != null && limpio != null && limpio <= peso
    val r = venta.resultado
    val muestrasRedondeadas = venta.muestras.sumOf { it.redondeo }

    PantallaBase(
        titulo = "Castigo · Muestras", onAtras = { vm.atras() }, paso = 2, pasos = pasosDe(venta), onPaso = vm::irAPaso,
        abajo = { BotonPrincipal("Continuar al resumen", onClick = { vm.ir(Pantalla.RESUMEN) }) },
    ) {
        ListaDeslizable(Modifier.weight(1f), cabecera = {
            FormaCastigo(vm, venta)
            Tarjeta {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Nueva muestra", fontWeight = FontWeight.SemiBold)
                    Text("Muestra N.º ${venta.muestras.size + 1}", color = TintaSuave)
                }
                Text("1.ª pesada: el ${venta.tipoBulto.singular} de muestra completo. 2.ª pesada: sin lo castigado y limpio de tierra.",
                    fontSize = 12.sp, color = TintaSuave)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CampoPeso(pesoTxt, { pesoTxt = it }, "Peso real (kg)", modifier = Modifier.weight(1f))
                    CampoPeso(limpioTxt, { limpioTxt = it }, "Peso limpio (kg)", permitirCero = true, modifier = Modifier.weight(1f))
                }
                if (peso != null && limpio != null && limpio > peso) {
                    Text("El peso limpio no puede ser más que el peso real.", fontSize = 13.sp, color = AzulOscuro)
                }
                if (valido) {
                    val m = Muestra.conPesoLimpio(0, peso!!, limpio!!)
                    Surface(color = Blanco, shape = RoundedCornerShape(10.dp)) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Castigados: ${Formato.decimal(m.pesoReal)} − ${Formato.decimal(m.pesoLimpio)} = ${Formato.decimal(m.kilosCastigados)} kg",
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("% muestra: ${Formato.decimal(m.kilosCastigados)} × 100 ÷ ${Formato.decimal(m.pesoReal)} = ${Formato.porcentaje(m.porcentajeCastigo)}",
                                fontSize = 14.sp, color = AzulOscuro)
                            Text("A la lista: ${Formato.entero(m.redondeo)} kg", fontSize = 13.sp, color = TintaSuave)
                        }
                    }
                }
                BotonPrincipal("Agregar muestra", enabled = valido, onClick = {
                    vm.agregarMuestra(peso!!, peso - limpio!!); pesoTxt = ""; limpioTxt = ""
                })
            }
            Tarjeta(color = Blanco, borde = true) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dato("Muestra real", Formato.decimal(r.kilosMuestra))
                    Dato("Castigados", Formato.decimal(r.kilosCastigados))
                    Dato("% castigo", Formato.porcentaje(r.porcentajeCastigo), destacado = true)
                }
                // En el tiquisque (precio por quintal) las muestras van a los kilos brutos, como en su Excel (RF-59).
                val destino = if (venta.porQuintalExcel != null) "kilos brutos" else "kilos netos"
                Text(
                    "Las muestras también se pagan: ${Formato.entero(muestrasRedondeadas)} kg se suman a los $destino (${Formato.entero(r.kilosNetos)} kg).",
                    fontSize = 13.sp, color = AzulOscuro,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Registro de muestras (${venta.muestras.size})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Última agregada arriba", fontSize = 12.sp, color = TintaSuave)
            }
        }) {
            items(venta.muestras.reversed(), key = { it.numero }) { m ->
                FilaRegistro(
                    etiqueta = "M${m.numero}",
                    principal = "Castigo ${Formato.decimal(m.kilosCastigados)} kg · ${Formato.porcentaje(m.porcentajeCastigo)}",
                    secundario = "Real ${Formato.decimal(m.pesoReal)} − limpio ${Formato.decimal(m.pesoLimpio)} · ${Formato.entero(m.redondeo)} kg en lista",
                    onEditar = { editar = m }, onBorrar = { borrar = m },
                )
            }
        }
    }

    editar?.let { m ->
        EditarPesoDialogo("Editar muestra ${m.numero}", m.pesoReal, m.pesoLimpio,
            onGuardar = { p, l -> vm.editarMuestra(m.numero, p, p - l!!); editar = null }, onCancelar = { editar = null })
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
    // Si cambia la forma de castigo (RF-58), los campos se arman de nuevo para la forma nueva.
    key(venta.tipoCastigo) { Resumen(vm, venta) }
}

@Composable
private fun Resumen(vm: VentaViewModel, venta: Venta) {
    val tipo = venta.tipoCastigo
    val permiteQuintal = venta.reglas.permiteQuintal
    // Con solo precio por quintal no hay nada que escoger (RF-48).
    val ambos = permiteQuintal && venta.reglas.permiteKilo
    val opcionQuintal = "Por quintal (46 kg)"
    val opcionKilo = "Por kilo"

    val hayPrecio = venta.precio.signum() > 0
    // Tiquisque: por defecto por quintal, salvo que la venta ya se guardó por kilo.
    // Si el productor fue a revisar otro paso y volvió, se recupera lo que había escrito.
    val previo = remember { vm.borrador(venta.id) }
    var modoPrecio by remember {
        mutableStateOf(previo?.modo ?: if (permiteQuintal && (venta.porQuintal || !hayPrecio)) opcionQuintal else opcionKilo)
    }
    var quintalTxt by remember { mutableStateOf(previo?.quintal ?: if (venta.porQuintal && hayPrecio) venta.precio.toPlainString() else "") }
    var precioTxt by remember { mutableStateOf(previo?.precio ?: if (!venta.porQuintal && hayPrecio) venta.precio.toPlainString() else "") }
    // Castigo por quintal: si la venta aún no lo tiene, viene con el de la venta anterior del mismo cultivo (RF-53).
    val castigoAnterior = remember {
        if (tipo == TipoCastigo.KILOS_QUINTAL && venta.castigoQuintal == null) vm.castigoQuintalAnterior(venta.id) else null
    }
    var castigoTxt by remember {
        mutableStateOf(
            previo?.castigo?.takeIf { it.isNotEmpty() }
                ?: (venta.castigoAcordado ?: venta.castigoQuintal ?: castigoAnterior)?.toPlainString() ?: ""
        )
    }
    var avisoSinMuestras by remember { mutableStateOf(false) }
    SideEffect { vm.guardarBorrador(venta.id, BorradorPrecio(modoPrecio, quintalTxt, precioTxt, castigoTxt)) }

    val porQuintal = permiteQuintal && (modoPrecio == opcionQuintal || !venta.reglas.permiteKilo)
    val quintal = if (porQuintal) Formato.leerPeso(quintalTxt) else null
    val precioKilo = if (!porQuintal) Formato.leerPeso(precioTxt) else null
    val castigoLeido = Formato.leerPesoOCero(castigoTxt)
    val castigo = when (tipo) {
        TipoCastigo.ACORDADO -> castigoLeido?.takeIf { it <= BigDecimal(100) }
        TipoCastigo.KILOS_QUINTAL -> castigoLeido?.takeIf { esCastigoQuintalValido(it) }
        else -> null
    }
    val pideCastigo = tipo == TipoCastigo.ACORDADO || tipo == TipoCastigo.KILOS_QUINTAL

    val precioOk = if (porQuintal) quintal != null else precioKilo != null
    val castigoOk = !pideCastigo || castigo != null
    val listo = precioOk && castigoOk && venta.bultos.isNotEmpty()

    val unidad = if (porQuintal) UnidadPrecio.QUINTAL else UnidadPrecio.KILO
    val precio = (if (porQuintal) quintal else precioKilo) ?: BigDecimal.ZERO
    // Vista previa con lo que se está digitando (sin el registro guardado).
    val vista = venta.copy(
        precio = precio, unidadPrecio = unidad, registro = null,
        castigoAcordado = if (tipo == TipoCastigo.ACORDADO) castigo ?: BigDecimal.ZERO else null,
        castigoQuintal = if (tipo == TipoCastigo.KILOS_QUINTAL) castigo ?: BigDecimal.ZERO else null,
    )
    val r = vista.calculoActual
    val q = vista.porQuintalExcel
    val pasos = pasosDe(venta)
    val calcular = {
        vm.calcular(precio, unidad, castigo.takeIf { tipo == TipoCastigo.ACORDADO }, castigo.takeIf { tipo == TipoCastigo.KILOS_QUINTAL })
    }

    PantallaBase(
        titulo = "Resumen de la venta", onAtras = { vm.atras() }, paso = pasos.size, pasos = pasos, onPaso = vm::irAPaso,
        subtitulo = "${venta.cultivo} · ${venta.categoria}",
        abajo = {
            BotonPrincipal("Calcular", enabled = listo, onClick = {
                // RF-39: ñame o camote sin muestras se avisa antes de calcular con 0 %.
                if (tipo == TipoCastigo.MUESTRAS && venta.muestras.isEmpty()) avisoSinMuestras = true else calcular()
            })
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Tarjeta {
                Text("Precio de ${venta.categoria.lowercase()} (₡)", fontWeight = FontWeight.SemiBold)
                if (ambos) Selector(listOf(opcionQuintal, opcionKilo), modoPrecio, { modoPrecio = it })
                if (porQuintal) {
                    CampoPeso(quintalTxt, { quintalTxt = it }, "Precio del quintal")
                    if (quintal != null) {
                        Text(
                            "Precio por kilo: ${Formato.colones(quintal)} ÷ 46 = ${Formato.colones(precioKiloDesdeQuintal(quintal))}",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AzulOscuro,
                        )
                    }
                } else {
                    CampoPeso(precioTxt, { precioTxt = it }, if (tipo == TipoCastigo.NO_APLICA) "Precio base por kilo" else "Precio por kilo")
                }
                Text("El precio que acordó con el comprador para esta categoría.", fontSize = 13.sp, color = TintaSuave)
            }
            FormaCastigo(vm, venta)
            when (tipo) {
                TipoCastigo.ACORDADO -> Tarjeta {
                    Text("Castigo acordado (%)", fontWeight = FontWeight.SemiBold)
                    CampoPeso(castigoTxt, { castigoTxt = it }, "% de castigo", permitirCero = true,
                        mensajeError = "Número de 0 a 100, máximo 2 decimales")
                    if (castigoLeido != null && castigoLeido > BigDecimal(100)) {
                        Text("El castigo no puede ser mayor que 100 %.", fontSize = 13.sp, color = AzulOscuro)
                    }
                    Text("El % que indica el comprador (ej. 5). Si no castiga, ponga 0.", fontSize = 13.sp, color = TintaSuave)
                }
                TipoCastigo.KILOS_QUINTAL -> Tarjeta {
                    Text("Castigo por quintal", fontWeight = FontWeight.SemiBold)
                    CampoPeso(castigoTxt, { castigoTxt = it }, "Castigo por quintal (kg)", permitirCero = true,
                        mensajeError = "Número de 0 a menos de 46, máximo 2 decimales")
                    if (castigoLeido != null && !esCastigoQuintalValido(castigoLeido)) {
                        Text("El castigo debe ser menor que 46 kg por quintal.", fontSize = 13.sp, color = AzulOscuro)
                    }
                    Text("Kilos que castiga el comprador por cada quintal (ej. 5). Si no castiga, ponga 0.", fontSize = 13.sp, color = TintaSuave)
                    if (castigoAnterior != null && castigoTxt == castigoAnterior.toPlainString()) {
                        Text("Viene con el castigo de la venta anterior; cámbielo si el comprador indica otro.", fontSize = 13.sp, color = TintaSuave)
                    }
                    if (castigo != null && q != null && venta.bultos.isNotEmpty()) {
                        Text(
                            "${Formato.entero(q.kilosBrutos)} kg ÷ 46 = ${Formato.decimal(q.quintalesBrutos)} qq × " +
                                "${Formato.decimal(castigo)} kg = ${Formato.decimal(q.kilosCastigados)} kg castigados",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AzulOscuro,
                        )
                    }
                }
                TipoCastigo.NO_APLICA -> Tarjeta {
                    Text("Sin castigo", fontWeight = FontWeight.SemiBold)
                    Text("Este cultivo se selecciona a mano al pesarlo, por eso se pagan todos los kilos.",
                        fontSize = 13.sp, color = TintaSuave)
                }
                TipoCastigo.MUESTRAS -> {}
            }
            Surface(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.5.dp, AzulBorde), color = Blanco) {
                Column {
                    val filas = buildList {
                        add("Cultivo" to "${venta.cultivo} · ${venta.categoria}")
                        add("Fecha (automática)" to venta.fecha.format(FECHA))
                        if (q != null) {
                            // Nombres y orden de la hoja Ingresos del Excel del tiquisque (RP-07).
                            add("Kilos brutos" to "${Formato.decimal(q.kilosBrutos)} kg")
                            add("Quintales brutos" to "${Formato.decimal(q.quintalesBrutos)} qq")
                            addAll(Reporte.filasCastigoExcel(q))
                            add("Kilos castigados" to "${Formato.decimal(q.kilosCastigados)} kg")
                            add("Kilos netos" to "${Formato.decimal(q.kilosNetos)} kg")
                            add("Quintales netos" to "${Formato.decimal(q.quintalesNetos)} qq")
                        } else if (tipo == TipoCastigo.MUESTRAS) {
                            add("Kilos netos · ${venta.tipoBulto.plural} + muestras" to "${Formato.decimal(r.kilosNetos)} kg")
                            add("Kilos de muestra (real)" to "${Formato.decimal(r.kilosMuestra)} kg")
                            add("Kilos castigados en muestras" to "${Formato.decimal(r.kilosCastigados)} kg")
                            add("Porcentaje de castigo" to Formato.porcentaje(r.porcentajeCastigo))
                            add("Kilos descontados" to "${Formato.decimal(r.kilosDescontados)} kg")
                        } else {
                            add("Kilos netos · ${venta.tipoBulto.plural}" to "${Formato.decimal(r.kilosNetos)} kg")
                            if (tipo == TipoCastigo.ACORDADO) {
                                add("Castigo acordado" to Formato.porcentaje(r.porcentajeCastigo))
                                add("Kilos descontados" to "${Formato.decimal(r.kilosDescontados)} kg")
                            }
                        }
                        if (q == null) add("Kilos totales" to "${Formato.decimal(r.kilosTotales)} kg")
                        add("Redondeo (real ${Formato.decimal(r.pesoReal)})" to "${Formato.conSigno(r.diferenciaRedondeo)} kg")
                        if (listo && (q != null || venta.alMillar)) add("Total" to Formato.colones(r.total))
                        if (listo) add((if (venta.alMillar) "Ingreso (bajado al millar)" else "Ingreso") to Formato.colones(r.ingreso))
                    }
                    filas.forEachIndexed { i, (k, v) ->
                        FilaDato(k, v, fuerte = k.startsWith("Ingreso"))
                        if (i < filas.lastIndex) HorizontalDivider(color = AzulBorde)
                    }
                }
            }
            if (venta.bultos.isEmpty()) {
                Text("Agregue al menos un ${venta.tipoBulto.singular} para poder calcular.", color = AzulOscuro, fontSize = 14.sp)
            }
        }
    }
    if (avisoSinMuestras) {
        AlertDialog(
            onDismissRequest = { avisoSinMuestras = false },
            title = { Text("Sin muestras") },
            text = { Text("No se registraron muestras: el castigo será 0 %. Si acordaron un % con el comprador, cámbielo en «Forma de castigo».") },
            confirmButton = { TextButton(onClick = { avisoSinMuestras = false; calcular() }) { Text("Calcular igual", color = Azul, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { avisoSinMuestras = false; vm.irAlCastigo() }) { Text("Registrar muestras", color = TintaSuave) } },
            containerColor = Blanco,
        )
    }
}

/**
 * «Forma de castigo» de la venta (RF-58): por muestras, % acordado o kilos por quintal, según lo que se
 * negoció con el comprador. Solo cambia esta venta; el cultivo conserva su forma habitual (RN-23).
 * No aparece en las ventas sin castigo (ayote).
 */
@Composable
private fun FormaCastigo(vm: VentaViewModel, venta: Venta) {
    if (!venta.reglas.castigoElegible) return
    var confirmar by remember { mutableStateOf<TipoCastigo?>(null) }
    Tarjeta {
        Text("Forma de castigo", fontWeight = FontWeight.SemiBold)
        Selector(TipoCastigo.DE_VENTA.map { it.opcion }, venta.tipoCastigo.opcion, { o ->
            val nuevo = TipoCastigo.DE_VENTA.first { it.opcion == o }
            if (nuevo != venta.tipoCastigo) {
                if (venta.muestras.isNotEmpty()) confirmar = nuevo else vm.cambiarCastigo(nuevo)
            }
        })
        Text("La que negoció con el comprador. Solo cambia esta venta: el cultivo sigue con su forma de siempre.",
            fontSize = 13.sp, color = TintaSuave)
    }
    confirmar?.let { nuevo ->
        val n = venta.muestras.size
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("Cambiar la forma de castigo") },
            text = {
                Text("Esta venta tiene $n ${if (n == 1) "muestra" else "muestras"}. Si cambia a ${nuevo.opcion}, " +
                    "${if (n == 1) "se eliminará" else "se eliminarán"}. ¿Continuar?")
            },
            confirmButton = { TextButton(onClick = { confirmar = null; vm.cambiarCastigo(nuevo) }) { Text("Cambiar", color = Azul, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar", color = TintaSuave) } },
            containerColor = Blanco,
        )
    }
}
