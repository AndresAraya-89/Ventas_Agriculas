package com.calculosventas.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculosventas.core.CATEGORIAS
import com.calculosventas.core.Cultivo
import com.calculosventas.core.Formato
import com.calculosventas.core.Reglas
import com.calculosventas.core.Venta
import java.math.BigDecimal

/** Pantalla base: encabezado azul, contenido y (opcional) barra inferior con botones. */
@Composable
fun PantallaBase(
    titulo: String,
    onAtras: (() -> Unit)?,
    paso: Int? = null,
    subtitulo: String? = null,
    /** Nombres de los pasos de la venta (dependen del cultivo, ver [pasosDe]). */
    pasos: List<String> = emptyList(),
    /** Al tocar un paso de la barra (índice desde 0). Si es null, la barra solo informa. */
    onPaso: ((Int) -> Unit)? = null,
    abajo: (@Composable ColumnScope.() -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Blanco)) {
        Encabezado(titulo, onAtras, paso, subtitulo, pasos, onPaso)
        Column(Modifier.weight(1f).fillMaxWidth()) { contenido() }
        if (abajo != null) {
            HorizontalDivider(color = AzulBorde)
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { abajo() }
        }
    }
}

@Composable
fun Encabezado(
    titulo: String, onAtras: (() -> Unit)?, paso: Int?, subtitulo: String?,
    pasos: List<String> = emptyList(), onPaso: ((Int) -> Unit)? = null,
) {
    Surface(color = Azul, contentColor = Blanco) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onAtras != null) {
                    IconButton(onClick = onAtras) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Blanco)
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
                Text(titulo, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            if (subtitulo != null) {
                Text(subtitulo, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp), color = Blanco.copy(alpha = 0.95f))
            }
            if (paso != null && pasos.isNotEmpty()) Pasos(paso, pasos, onPaso)
        }
    }
}

@Composable
private fun Pasos(paso: Int, pasos: List<String>, onPaso: ((Int) -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pasos.forEachIndexed { i, paso0 -> val nombre = "${i + 1} $paso0"
            val activo = i + 1 == paso
            // Cada paso se puede tocar para ir directo a esa pantalla (revisar los bultos o el castigo sin perder lo escrito).
            val toque = if (onPaso != null && !activo) {
                Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Tab, onClickLabel = "Ir a $paso0") { onPaso(i) }
            } else Modifier
            Column(
                Modifier.weight(1f).then(toque).heightIn(min = 44.dp)
                    .semantics { selected = activo }.padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth().height(4.dp)
                        .background(if (activo) Blanco else Blanco.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                )
                Text(nombre, fontSize = 12.sp, fontWeight = if (activo) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun BotonPrincipal(texto: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text(texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun BotonSecundario(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, Azul),
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) { Text(texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Azul) }
}

@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    color: Color = AzulClaro,
    borde: Boolean = false,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = color, shape = RoundedCornerShape(16.dp),
        border = if (borde) BorderStroke(1.5.dp, AzulBorde) else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { contenido() }
    }
}

@Composable
fun Dato(etiqueta: String, valor: String, destacado: Boolean = false, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(etiqueta, fontSize = 13.sp, color = TintaSuave)
        Text(valor, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (destacado) Azul else Tinta)
    }
}

@Composable
fun FilaDato(etiqueta: String, valor: String, fuerte: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(etiqueta, fontSize = 14.sp, color = TintaSuave, modifier = Modifier.weight(1f))
        Text(valor, fontSize = 15.sp, fontWeight = if (fuerte) FontWeight.Bold else FontWeight.SemiBold, color = if (fuerte) Azul else Tinta)
    }
}

/** Campo para pesos: teclado numérico, máximo 2 decimales. */
@Composable
fun CampoPeso(
    valor: String,
    onCambio: (String) -> Unit,
    etiqueta: String,
    permitirCero: Boolean = false,
    modifier: Modifier = Modifier,
    mensajeError: String = if (permitirCero) "Número de 0 en adelante, máximo 2 decimales" else "Número mayor que 0, máximo 2 decimales",
) {
    val valido = valor.isBlank() ||
        (if (permitirCero) Formato.leerPesoOCero(valor) else Formato.leerPeso(valor)) != null
    OutlinedTextField(
        value = valor,
        onValueChange = { nuevo -> onCambio(nuevo.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(etiqueta) },
        singleLine = true,
        isError = !valido,
        supportingText = if (!valido) ({ Text(mensajeError) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Confirmación de un peso mayor que 100 kg (RF-38): evita errores como 4600 en lugar de 46.00. */
@Composable
fun ConfirmarPesoAlto(peso: BigDecimal, onSi: () -> Unit, onCorregir: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCorregir,
        title = { Text("¿El peso es correcto?") },
        text = { Text("El peso de ${Formato.decimal(peso)} kg supera 100 kg. ¿Es correcto?") },
        confirmButton = { TextButton(onClick = onSi) { Text("Sí, agregar", color = Azul, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onCorregir) { Text("Corregir", color = TintaSuave) } },
        containerColor = Blanco,
    )
}

/**
 * Corrección del cultivo y la categoría (RF-37). El cultivo solo se cambia sin muestras ni castigo,
 * y solo por otro cultivo activo; la venta toma entonces las reglas del nuevo cultivo.
 */
@Composable
fun CorregirVentaDialogo(venta: Venta, cultivos: List<Cultivo>, onGuardar: (Long?, String) -> Unit, onCancelar: () -> Unit) {
    var cultivo by remember { mutableStateOf(venta.cultivo) }
    var categoria by remember { mutableStateOf(venta.categoria) }
    val puedeCultivo = Reglas.puedeCambiarCultivo(venta)
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Cambiar cultivo o categoría") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Categoría", fontWeight = FontWeight.SemiBold)
                Selector(CATEGORIAS, categoria, { categoria = it })
                Text("Cultivo", fontWeight = FontWeight.SemiBold)
                if (puedeCultivo) {
                    cultivos.map { it.nombre }.chunked(2).forEach { fila -> Selector(fila, cultivo, { cultivo = it }) }
                } else {
                    Text("${venta.cultivo}. Elimine las muestras o el castigo para cambiar el cultivo.", color = TintaSuave, fontSize = 13.sp)
                }
                if (venta.registro != null || cultivo != venta.cultivo) {
                    Text("Después revise el precio y vuelva a calcular: cada categoría y cada cultivo tienen su precio.",
                        color = AzulOscuro, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            // null = el cultivo no cambia (aunque esté inactivo y no salga en la lista).
            val nuevoCultivo = if (cultivo == venta.cultivo) null else cultivos.find { it.nombre == cultivo }?.id
            TextButton(
                onClick = { onGuardar(nuevoCultivo, categoria) },
                enabled = nuevoCultivo != null || categoria != venta.categoria,
            ) {
                Text("Guardar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar", color = TintaSuave) } },
        containerColor = Blanco,
    )
}

/** Diálogo de confirmación para borrar (evita perder datos por un toque accidental). */
@Composable
fun ConfirmarBorrar(texto: String, onSi: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text("¿Eliminar?") },
        text = { Text(texto) },
        confirmButton = { TextButton(onClick = onSi) { Text("Eliminar", color = Azul, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onNo) { Text("Cancelar", color = TintaSuave) } },
        containerColor = Blanco,
    )
}

/** Diálogo para editar un peso (y, en una muestra, también su peso limpio). */
@Composable
fun EditarPesoDialogo(
    titulo: String,
    pesoInicial: BigDecimal,
    limpioInicial: BigDecimal? = null,
    onGuardar: (BigDecimal, BigDecimal?) -> Unit,
    onCancelar: () -> Unit,
) {
    // Un bulto digitado con kilo entero se edita como entero («49»); lo demás, con 2 decimales.
    var peso by remember {
        mutableStateOf(
            if (limpioInicial == null && pesoInicial.compareTo(com.calculosventas.core.redondearKilos(pesoInicial)) == 0) pesoInicial.toBigInteger().toString()
            else textoDosDecimales(pesoInicial)
        )
    }
    var limpio by remember { mutableStateOf(limpioInicial?.let(::textoDosDecimales) ?: "") }
    val p = Formato.leerPeso(peso)
    val l = if (limpioInicial != null) Formato.leerPesoOCero(limpio) else null
    val ok = p != null && (limpioInicial == null || (l != null && l <= p))
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoPeso(peso, { peso = it }, "Peso real (kg)")
                if (limpioInicial != null) CampoPeso(limpio, { limpio = it }, "Peso limpio (kg)", permitirCero = true)
                if (p != null && (limpioInicial != null || p.compareTo(com.calculosventas.core.redondearKilos(p)) != 0)) {
                    Text("Se registra como ${Formato.entero(com.calculosventas.core.redondearKilos(p))} kg", color = TintaSuave)
                }
                if (p != null && l != null) {
                    if (l <= p) Text("Castigados: ${Formato.decimal(p)} − ${Formato.decimal(l)} = ${Formato.decimal(p - l)} kg", color = AzulOscuro)
                    else Text("El peso limpio no puede ser más que el peso real.", color = AzulOscuro)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (ok) onGuardar(p!!, l) }, enabled = ok) {
                Text("Guardar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar", color = TintaSuave) } },
        containerColor = Blanco,
    )
}

/** Botones para elegir una opción (categoría, tipo de precio). La elegida queda en azul. */
@Composable
fun Selector(opciones: List<String>, elegida: String, onElegir: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { o ->
            val sel = o == elegida
            Surface(
                onClick = { onElegir(o) },
                color = if (sel) Azul else Blanco,
                contentColor = if (sel) Blanco else Tinta,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, if (sel) Azul else AzulBorde),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
                    Text(o, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Pasos de la venta según sus reglas: con castigo por muestras hay paso de castigo; si no, se pasa directo a calcular. */
fun pasosDe(v: Venta): List<String> = v.reglas.pasos

/** Comparte texto por WhatsApp; si no está instalado, abre el menú normal de compartir. */
fun compartirTexto(context: Context, texto: String) {
    val base = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, texto)
    }
    try {
        context.startActivity(Intent(base).setPackage("com.whatsapp"))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent.createChooser(base, "Compartir con…"))
    }
}

/** Peso para un campo de texto, siempre con 2 decimales (25.8 → «25.80»), sin recortar si trae más. */
private fun textoDosDecimales(v: BigDecimal): String = (if (v.scale() < 2) v.setScale(2) else v).toPlainString()
