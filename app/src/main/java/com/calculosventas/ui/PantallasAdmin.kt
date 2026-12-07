package com.calculosventas.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculosventas.Pantalla
import com.calculosventas.VentaViewModel
import com.calculosventas.core.Acceso
import com.calculosventas.core.AdminCultivos
import com.calculosventas.core.CatalogoReglas
import com.calculosventas.core.GrupoRegla
import com.calculosventas.core.Regla
import com.calculosventas.core.ReglasVenta
import com.calculosventas.core.RedondeoIngreso
import com.calculosventas.core.Seguridad
import com.calculosventas.core.TipoBulto
import com.calculosventas.core.TipoCastigo
import com.calculosventas.core.UnidadPrecio
import com.calculosventas.data.Fotos
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime

// ============ Acceso con PIN (RF-43 a RF-45) ============

private const val PREGUNTA_PROPIA = "Escribir mi propia pregunta"

/** Mensaje para un intento fallido o un bloqueo. */
private fun mensajeAcceso(r: Acceso, que: String): String? = when (r) {
    Acceso.Correcto -> null
    is Acceso.Incorrecto -> "$que incorrecto${if (que == "Respuesta") "a" else ""}. " +
        if (r.quedan == 1) "Le queda 1 intento." else "Le quedan ${r.quedan} intentos."
    is Acceso.Bloqueado -> null // lo muestra el aviso de bloqueo
}

@Composable
fun PantallaPin(vm: VentaViewModel) {
    val e = vm.seguridad
    if (e == null) {
        // Primera vez: se crea el PIN y la pregunta de seguridad.
        PantallaBase(titulo = "Crear PIN de administración", onAtras = { vm.atras() }, subtitulo = "Solo se hace la primera vez") {
            FormularioPin(
                pedirPregunta = true, textoBoton = "Guardar PIN",
                onGuardar = { pin, pregunta, respuesta -> vm.crearPin(pin, pregunta!!, respuesta!!); null },
            )
        }
        return
    }

    var modo by remember { mutableStateOf("pin") }
    var pin by remember { mutableStateOf("") }
    var respuesta by remember { mutableStateOf("") }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var ahora by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); ahora = LocalDateTime.now() } }
    val bloqueadoHasta = e.bloqueadoHasta?.takeIf { it.isAfter(ahora) }

    fun resultado(r: Acceso, que: String) {
        mensaje = mensajeAcceso(r, que)
        if (r is Acceso.Bloqueado) { pin = ""; respuesta = "" }
    }

    PantallaBase(titulo = "Administración", onAtras = { vm.atras() }, subtitulo = "Cultivos y reglas de venta") {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (bloqueadoHasta != null) {
                val falta = Duration.between(ahora, bloqueadoHasta).let { "%d:%02d".format(it.toMinutes(), it.seconds % 60) }
                Tarjeta(borde = true) {
                    Text("Demasiados intentos. Intente de nuevo en $falta minutos.", fontWeight = FontWeight.SemiBold,
                        color = AzulOscuro, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text("Mientras tanto puede seguir registrando ventas.", fontSize = 13.sp, color = TintaSuave,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
            when (modo) {
                "pin" -> {
                    Text("Digite su PIN", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Puntos(pin.length)
                    mensaje?.let { Text(it, color = AzulOscuro, fontSize = 14.sp, textAlign = TextAlign.Center) }
                    Teclado(habilitado = bloqueadoHasta == null, onDigito = { d ->
                        if (pin.length < Seguridad.DIGITOS) {
                            pin += d
                            if (pin.length == Seguridad.DIGITOS) {
                                val r = vm.probarPin(pin)
                                pin = ""
                                resultado(r, "PIN")
                            }
                        }
                    }, onBorrar = { pin = pin.dropLast(1) }, onLimpiar = { pin = "" })
                    TextButton(onClick = { modo = "recuperar"; mensaje = null }) {
                        Text("Olvidé mi PIN", color = Azul, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
                "recuperar" -> {
                    Text("Recuperar el PIN", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                    Text("Responda la pregunta de seguridad que escogió al crear el PIN.", color = TintaSuave, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth())
                    Tarjeta {
                        Text("Pregunta de seguridad", fontSize = 13.sp, color = TintaSuave)
                        Text(e.pregunta, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        OutlinedTextField(respuesta, { respuesta = it }, label = { Text("Respuesta") }, singleLine = true,
                            enabled = bloqueadoHasta == null, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                        Text("No importan las mayúsculas, las tildes ni los espacios.", fontSize = 12.sp, color = TintaSuave)
                    }
                    mensaje?.let { Text(it, color = AzulOscuro, fontSize = 14.sp) }
                    BotonPrincipal("Verificar y crear PIN nuevo", enabled = bloqueadoHasta == null && respuesta.isNotBlank(), onClick = {
                        val r = vm.probarRespuesta(respuesta)
                        if (r == Acceso.Correcto) { modo = "nuevo"; mensaje = null } else { respuesta = ""; resultado(r, "Respuesta") }
                    })
                    TextButton(onClick = { modo = "pin"; mensaje = null }) { Text("Volver a digitar el PIN", color = Azul) }
                }
                else -> {
                    Text("Respuesta correcta. Cree un PIN nuevo.", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                    FormularioPin(pedirPregunta = false, textoBoton = "Guardar PIN nuevo", conMargen = false,
                        onGuardar = { pin, _, _ -> vm.ponerPinNuevo(pin); null })
                }
            }
        }
    }
}

@Composable
private fun Puntos(llenos: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.semantics {
        contentDescription = "$llenos de ${Seguridad.DIGITOS} dígitos digitados"
    }) {
        repeat(Seguridad.DIGITOS) { i ->
            Surface(shape = CircleShape, color = if (i < llenos) Azul else Blanco, border = BorderStroke(2.dp, Azul),
                modifier = Modifier.size(18.dp)) {}
        }
    }
}

/** Teclado numérico grande para el PIN. */
@Composable
private fun Teclado(habilitado: Boolean, onDigito: (Char) -> Unit, onBorrar: () -> Unit, onLimpiar: () -> Unit) {
    val filas = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("Borrar", "0", "Limpiar"))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        filas.forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                fila.forEach { t ->
                    Surface(
                        onClick = { when (t) { "Borrar" -> onBorrar(); "Limpiar" -> onLimpiar(); else -> onDigito(t[0]) } },
                        enabled = habilitado,
                        shape = RoundedCornerShape(14.dp), color = if (habilitado) Blanco else AzulClaro,
                        border = BorderStroke(1.5.dp, AzulBorde),
                        modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(t, fontSize = if (t.length == 1) 24.sp else 15.sp, fontWeight = FontWeight.SemiBold,
                                color = if (habilitado) Tinta else TintaSuave)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Formulario de PIN (dos veces) y, si [pedirPregunta], pregunta de seguridad del banco o propia con su respuesta.
 * [onGuardar] recibe el PIN, la pregunta y la respuesta, y devuelve un mensaje de error o null.
 */
@Composable
private fun FormularioPin(
    pedirPregunta: Boolean,
    textoBoton: String,
    conMargen: Boolean = true,
    onGuardar: (String, String?, String?) -> String?,
) {
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var pregunta by remember { mutableStateOf(Seguridad.PREGUNTAS.first()) }
    var propia by remember { mutableStateOf("") }
    var respuesta by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val textoPregunta = if (pregunta == PREGUNTA_PROPIA) propia.trim() else pregunta
    val listo = Seguridad.pinValido(pin1) && pin1 == pin2 &&
        (!pedirPregunta || (textoPregunta.isNotEmpty() && respuesta.isNotBlank()))

    Column(
        Modifier.then(if (conMargen) Modifier.verticalScroll(rememberScrollState()).padding(20.dp) else Modifier),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Tarjeta {
            Text("PIN de 4 dígitos", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CampoPin(pin1, { pin1 = it }, "PIN", Modifier.weight(1f))
                CampoPin(pin2, { pin2 = it }, "Repita el PIN", Modifier.weight(1f))
            }
            if (pin2.length == Seguridad.DIGITOS && pin1 != pin2) Text("Los PIN no coinciden.", color = AzulOscuro, fontSize = 13.sp)
        }
        if (pedirPregunta) {
            Tarjeta {
                Text("Pregunta de seguridad", fontWeight = FontWeight.SemiBold)
                Text("Sirve para crear un PIN nuevo si olvida este. Escoja una cuya respuesta no sepa nadie en la zona.",
                    fontSize = 12.sp, color = TintaSuave)
                Desplegable(
                    opciones = Seguridad.PREGUNTAS + PREGUNTA_PROPIA, elegida = pregunta, etiqueta = "Pregunta de seguridad",
                    texto = { it }, onElegir = { pregunta = it },
                )
                if (pregunta == PREGUNTA_PROPIA) {
                    OutlinedTextField(propia, { propia = it.take(120) }, label = { Text("Escriba su pregunta") },
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(respuesta, { respuesta = it.take(80) }, label = { Text("Respuesta") }, singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                Text("No importan las mayúsculas, las tildes ni los espacios.", fontSize = 12.sp, color = TintaSuave)
            }
        }
        Text("El PIN y la respuesta se guardan cifrados en el teléfono: nadie los puede leer.", fontSize = 12.sp, color = TintaSuave)
        error?.let { Text(it, color = AzulOscuro, fontSize = 14.sp) }
        BotonPrincipal(textoBoton, enabled = listo, onClick = {
            error = onGuardar(pin1, if (pedirPregunta) textoPregunta else null, if (pedirPregunta) respuesta else null)
        })
    }
}

@Composable
private fun CampoPin(valor: String, onCambio: (String) -> Unit, etiqueta: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = valor, onValueChange = { onCambio(it.filter(Char::isDigit).take(Seguridad.DIGITOS)) },
        label = { Text(etiqueta) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = RoundedCornerShape(12.dp), modifier = modifier,
    )
}

/** Cambio del PIN y, si se quiere, de la pregunta de seguridad, pidiendo antes el PIN actual (RF-52). */
@Composable
fun PantallaCambiarPin(vm: VentaViewModel) {
    val context = LocalContext.current
    var actual by remember { mutableStateOf("") }
    var cambiarPregunta by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    PantallaBase(titulo = "Cambiar PIN", onAtras = { vm.atras() }, subtitulo = "PIN o pregunta de seguridad") {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Tarjeta {
                Text("PIN actual", fontWeight = FontWeight.SemiBold)
                CampoPin(actual, { actual = it }, "PIN actual", Modifier.fillMaxWidth())
            }
            FilaInterruptor("Cambiar también la pregunta de seguridad", cambiarPregunta) { cambiarPregunta = it }
            mensaje?.let { Text(it, color = AzulOscuro, fontSize = 14.sp) }
            FormularioPin(pedirPregunta = cambiarPregunta, textoBoton = "Guardar", conMargen = false, onGuardar = { nuevo, pregunta, respuesta ->
                if (!Seguridad.pinValido(actual)) return@FormularioPin "Escriba el PIN actual."
                when (val r = vm.cambiarPin(actual, nuevo, pregunta, respuesta)) {
                    Acceso.Correcto -> { Toast.makeText(context, "PIN actualizado", Toast.LENGTH_SHORT).show(); null }
                    is Acceso.Incorrecto -> { actual = ""; mensajeAcceso(r, "PIN") + " (PIN actual)" }
                    is Acceso.Bloqueado -> "Demasiados intentos. Intente de nuevo en 5 minutos."
                }
            })
        }
    }
}

// ============ Lista de cultivos (RF-46) ============

@Composable
fun PantallaCultivos(vm: VentaViewModel) {
    val cultivos = vm.todosCultivos
    PantallaBase(
        titulo = "Cultivos", onAtras = { vm.atras() }, subtitulo = "Administración",
        abajo = { BotonSecundario("Cambiar PIN o pregunta de seguridad", onClick = { vm.ir(Pantalla.ADMIN_CAMBIAR_PIN) }) },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BotonPrincipal("Nuevo cultivo", onClick = { vm.editarCultivo(null) })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${cultivos.size} cultivos · ${cultivos.count { it.activo }} activos", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Toque uno para editarlo", fontSize = 12.sp, color = TintaSuave)
            }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cultivos, key = { it.id }) { c ->
                Surface(
                    onClick = { vm.editarCultivo(c) }, shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, AzulBorde), color = Blanco,
                ) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FotoCultivo(c.foto, c.nombre, 60.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(c.nombre, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                Surface(color = if (c.activo) AzulClaro else Blanco, shape = RoundedCornerShape(6.dp),
                                    border = if (c.activo) null else BorderStroke(1.dp, AzulBorde)) {
                                    Text(if (c.activo) "Activo" else "Inactivo", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                        color = if (c.activo) AzulOscuro else TintaSuave, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                }
                            }
                            Text(c.reglas.resumen, fontSize = 12.sp, color = TintaSuave)
                            Text(if (c.ventas == 1) "1 venta" else "${c.ventas} ventas", fontSize = 12.sp, color = TintaSuave)
                        }
                    }
                }
            }
        }
    }
}

// ============ Crear o editar un cultivo (RF-47 a RF-51) ============

@Composable
fun PantallaCultivo(vm: VentaViewModel) {
    val context = LocalContext.current
    val original = vm.cultivoEditando
    var nombre by remember { mutableStateOf(original?.nombre ?: "") }
    var descripcion by remember { mutableStateOf(original?.descripcion ?: "") }
    var foto by remember { mutableStateOf(original?.foto) }
    var activo by remember { mutableStateOf(original?.activo ?: true) }
    var bulto by remember { mutableStateOf(original?.reglas?.bulto ?: TipoBulto.SACO) }
    var castigo by remember { mutableStateOf(original?.reglas?.castigo ?: TipoCastigo.MUESTRAS) }
    var ingreso by remember { mutableStateOf(original?.reglas?.ingreso ?: RedondeoIngreso.EXACTO) }
    var kilo by remember { mutableStateOf(original?.reglas?.permiteKilo ?: true) }
    var quintal by remember { mutableStateOf(original?.reglas?.permiteQuintal ?: false) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var confirmarReglas by remember { mutableStateOf(false) }
    var confirmarEliminar by remember { mutableStateOf(false) }
    var guardado by remember { mutableStateOf(false) }

    // Una foto nueva que no se llegó a guardar se borra al salir, para no dejar archivos sueltos.
    // Se leen los estados directamente: al guardar, la pantalla se cierra sin volver a componerse.
    DisposableEffect(Unit) {
        onDispose { if (!guardado && foto != original?.foto) Fotos.borrar(context, foto) }
    }
    fun cambiarFoto(nueva: String?) {
        if (foto != original?.foto) Fotos.borrar(context, foto)
        foto = nueva
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let { Fotos.guardar(context, it) }?.let { cambiarFoto(it) }
    }
    var uriCamara by remember { mutableStateOf<Uri?>(null) }
    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) uriCamara?.let { Fotos.guardar(context, it) }?.let { cambiarFoto(it) }
    }

    val precios = buildSet { if (kilo) add(UnidadPrecio.KILO); if (quintal) add(UnidadPrecio.QUINTAL) }
    val reglas = if (precios.isEmpty()) null else ReglasVenta(bulto, castigo, precios, ingreso)
    val errorNombre = if (nombre.isBlank()) null else AdminCultivos.errorNombre(nombre, vm.todosCultivos, original?.id)
    val cambiaReglasConVentas = original != null && original.ventas > 0 && reglas != null && reglas != original.reglas
    val listo = nombre.isNotBlank() && errorNombre == null && reglas != null

    fun guardar() {
        guardado = true
        mensaje = vm.guardarCultivo(nombre, descripcion, foto, activo, reglas!!)
        if (mensaje != null) guardado = false
    }

    PantallaBase(
        titulo = if (original == null) "Nuevo cultivo" else "Editar cultivo", onAtras = { vm.atras() },
        subtitulo = original?.let { "${it.nombre} · ${if (it.ventas == 1) "1 venta registrada" else "${it.ventas} ventas registradas"}" },
        abajo = {
            mensaje?.let { Text(it, color = AzulOscuro, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp)) }
            BotonPrincipal("Guardar", enabled = listo, onClick = { if (cambiaReglasConVentas) confirmarReglas = true else guardar() })
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Foto: cámara, galería o quitar (sin foto se muestra el nombre).
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                FotoCultivo(foto, nombre.ifBlank { "Sin foto" }, 112.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BotonSecundario("Tomar foto", onClick = {
                        try {
                            val u = Fotos.uriParaCamara(context); uriCamara = u; camara.launch(u)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "No hay una app de cámara en el teléfono.", Toast.LENGTH_SHORT).show()
                        }
                    })
                    BotonSecundario("Escoger de la galería", onClick = {
                        galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                    if (foto != null) TextButton(onClick = { cambiarFoto(null) }) { Text("Quitar foto", color = Azul) }
                }
            }
            OutlinedTextField(
                nombre, { nombre = it.take(AdminCultivos.MAX_NOMBRE) }, label = { Text("Nombre") }, singleLine = true,
                isError = errorNombre != null,
                supportingText = { Text(errorNombre ?: "${nombre.trim().length} / ${AdminCultivos.MAX_NOMBRE}") },
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                descripcion, { descripcion = it.take(AdminCultivos.MAX_DESCRIPCION) }, label = { Text("Descripción (opcional)") },
                minLines = 2, supportingText = { Text("${descripcion.length} / ${AdminCultivos.MAX_DESCRIPCION}") },
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
            )

            Tarjeta {
                Text("Reglas de venta", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Se combinan las reglas que la app ya sabe calcular.", fontSize = 12.sp, color = TintaSuave)
                Text("Bulto · escoja uno", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Desplegable(CatalogoReglas.del(GrupoRegla.BULTO), CatalogoReglas.porClave(bulto.clave), "Bulto",
                    texto = Regla::nombre, ayuda = Regla::ayuda) { r -> bulto = TipoBulto.entries.first { it.clave == r.clave } }
                Text("Castigo · escoja uno", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Desplegable(CatalogoReglas.del(GrupoRegla.CASTIGO), CatalogoReglas.porClave(castigo.clave), "Castigo",
                    texto = Regla::nombre, ayuda = Regla::ayuda) { r -> castigo = TipoCastigo.entries.first { it.clave == r.clave } }
                Text("Precio · marque una o varias", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Casilla("Por kilo", kilo) { kilo = it }
                Casilla("Por quintal (46 kg)", quintal) { quintal = it }
                Text("Ingreso · escoja uno", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Desplegable(CatalogoReglas.del(GrupoRegla.INGRESO), CatalogoReglas.porClave(ingreso.clave), "Ingreso",
                    texto = Regla::nombre, ayuda = Regla::ayuda) { r -> ingreso = RedondeoIngreso.entries.first { it.clave == r.clave } }
                if (reglas == null) Text("Marque al menos una forma de precio.", color = AzulOscuro, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (reglas != null) {
                    Surface(color = Blanco, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("VISTA PREVIA", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TintaSuave)
                            Text("Pasos de la venta: ${reglas.pasos.joinToString(" → ")}", fontSize = 14.sp)
                            Text("En el inicio: ${reglas.resumen}", fontSize = 14.sp)
                        }
                    }
                }
            }
            if (cambiaReglasConVentas) {
                Tarjeta(color = Blanco, borde = true) {
                    Text("Las ventas ya registradas de ${original!!.nombre} conservan sus reglas. El cambio se aplica a las ventas nuevas.",
                        fontSize = 13.sp, color = AzulOscuro)
                }
            }
            FilaInterruptor("Activo", activo, if (activo) "Aparece en la lista del inicio" else "Oculto en el inicio; sus ventas se conservan") {
                activo = it
            }
            if (original != null) {
                BotonSecundario("Eliminar cultivo", onClick = {
                    mensaje = AdminCultivos.errorEliminar(original, vm.todosCultivos)
                    if (mensaje == null) confirmarEliminar = true
                })
            }
        }
    }

    if (confirmarReglas) {
        AlertDialog(
            onDismissRequest = { confirmarReglas = false },
            title = { Text("¿Cambiar las reglas?") },
            text = { Text("Las ventas ya registradas de ${original?.nombre} conservan sus reglas. El cambio se aplica a las ventas nuevas.") },
            confirmButton = { TextButton(onClick = { confirmarReglas = false; guardar() }) { Text("Guardar", color = Azul, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirmarReglas = false }) { Text("Cancelar", color = TintaSuave) } },
            containerColor = Blanco,
        )
    }
    if (confirmarEliminar && original != null) {
        ConfirmarBorrar("El cultivo ${original.nombre}. No tiene ventas registradas.", onSi = {
            confirmarEliminar = false; guardado = true
            mensaje = vm.eliminarCultivo(original)
            if (mensaje != null) guardado = false
        }, onNo = { confirmarEliminar = false })
    }
}

/** Lista desplegable con una sola opción elegida (bulto, castigo, pregunta de seguridad). */
@Composable
private fun <T> Desplegable(
    opciones: List<T>,
    elegida: T,
    etiqueta: String,
    texto: (T) -> String,
    ayuda: ((T) -> String)? = null,
    onElegir: (T) -> Unit,
) {
    var abierta by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { abierta = true }, shape = RoundedCornerShape(12.dp), color = Blanco,
            border = BorderStroke(1.5.dp, AzulBorde),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics { contentDescription = "$etiqueta: ${texto(elegida)}. Toque para cambiar." },
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(texto(elegida), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Azul)
            }
        }
        DropdownMenu(expanded = abierta, onDismissRequest = { abierta = false }, containerColor = Blanco) {
            opciones.forEach { o ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(texto(o), fontSize = 15.sp, fontWeight = if (o == elegida) FontWeight.Bold else FontWeight.Normal)
                            ayuda?.let { Text(it(o), fontSize = 12.sp, color = TintaSuave) }
                        }
                    },
                    onClick = { onElegir(o); abierta = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

@Composable
private fun Casilla(texto: String, marcada: Boolean, onCambio: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = marcada, role = Role.Checkbox, onValueChange = onCambio),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = marcada, onCheckedChange = null)
        Text(texto, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun FilaInterruptor(texto: String, activo: Boolean, ayuda: String? = null, onCambio: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, AzulBorde), color = Blanco) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value = activo, role = Role.Switch, onValueChange = onCambio)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                ayuda?.let { Text(it, fontSize = 12.sp, color = TintaSuave) }
            }
            Switch(checked = activo, onCheckedChange = null)
        }
    }
}
