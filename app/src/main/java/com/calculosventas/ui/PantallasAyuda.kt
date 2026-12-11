package com.calculosventas.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculosventas.VentaViewModel
import com.calculosventas.core.Formato
import com.calculosventas.core.Reporte
import java.math.BigDecimal

@Composable
private fun Paso(n: Int, titulo: String, texto: String, formula: String? = null) {
    Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, AzulBorde), color = Blanco) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(color = Azul, shape = CircleShape, modifier = Modifier.size(32.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("$n", color = Blanco, fontWeight = FontWeight.Bold) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(titulo, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                if (formula != null) {
                    Surface(color = AzulClaro, shape = RoundedCornerShape(10.dp)) {
                        Text(formula, color = AzulOscuro, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                Text(texto, fontSize = 13.sp, lineHeight = 18.sp, color = TintaSuave)
            }
        }
    }
}

// ============ Manual ============

@Composable
fun PantallaManual(vm: VentaViewModel) {
    PantallaBase(titulo = "Manual de usuario", onAtras = { vm.atras() }, subtitulo = "Cómo registrar una venta, sin internet.") {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Paso(1, "Elija el cultivo y la categoría", "Toque la lista «Cultivo» y escoja el que va a vender (viene seleccionado el de su última venta). Luego elija Primera, Segunda o Tercera: cada categoría tiene su precio. Si la entrega trae varias categorías, haga una venta por cada una. La fecha se pone sola.")
            Paso(2, "Registre los bultos", "Cada cultivo se entrega en sacos o en cajas, según sus reglas (al instalar: ñame y tiquisque en sacos; ayote y camote en cajas). Escriba el peso de cada uno como se dice al pesar, en kilos enteros (ej. 49), y toque Agregar; el número se asigna solo. Si escribe decimales, la app redondea: desde .50 sube al kilo siguiente; menos de .50 baja. Arriba, la franja azul muestra el bloque de 10 que se está llenando y su suma, para confirmar las cuentas con quienes apuntan; el botón «Sumas de 10 en 10» trae todos los bloques. En la lista, una franja suma cada bloque de 10 terminado. Si un peso pasa de 100 kg, la app le pide confirmarlo. Los sacos o cajas de muestra no se registran aquí: se anotan en el castigo.")
            Paso(3, "Corrija si hace falta", "Con el lápiz edita un saco o caja y con el bote lo elimina (pide confirmación). El último siempre aparece arriba. Arriba, en la barra de pasos, puede tocar «Sacos», «Castigo» o «Calcular» para ir directo a ese paso y revisarlo sin perder lo que escribió. Si se equivocó de cultivo o de categoría, toque «Cambiar cultivo o categoría»: la categoría se cambia siempre y el cultivo solo si aún no hay muestras ni castigo.")
            Paso(4, "El castigo según el cultivo", "Depende de las reglas del cultivo. Castigo por muestras (al instalar: ñame y camote): pese el bulto de muestra completo (peso real), aparte lo castigado, limpie de tierra y vuelva a pesarlo (peso limpio); la app resta las dos pesadas para sacar los kilos castigados y calcula el % como castigados × 100 ÷ peso real y la muestra se suma a los kilos netos porque también se paga. Kilos por quintal (al instalar: tiquisque): en Calcular escriba cuántos kilos castiga el comprador por cada quintal de 46 kg (ej. 5); el campo trae el castigo de la venta anterior. La app calcula como su hoja de Excel: kilos brutos, quintales brutos, kilos castigados, kilos netos y quintales netos. % acordado: escriba el % que le indicó el comprador. Sin castigo (ayote): se pagan todos los kilos porque se selecciona a mano al pesar. Si en una venta el comprador negocia otra forma (ej. un 6 % en lugar de muestras), toque la forma acordada en «Forma de castigo», en el paso Castigo o en Calcular: solo cambia esa venta y el cultivo sigue con su forma de siempre. Si la venta ya tenía muestras, la app le pide confirmar antes de borrarlas.")
            Paso(5, "Ponga el precio y calcule", "Escriba el precio por kilo de la categoría. Si el cultivo acepta precio por quintal (al instalar: tiquisque), puede escribir el precio del quintal (46 kg) y la app saca el precio por kilo (ej. ₡100 000 ÷ 46). Toque Calcular para ver el informe. Si el cultivo paga kilos enteros (al instalar: ñame, camote y ayote), los kilos totales después del castigo se redondean: 1 779.04 kg se pagan como 1 779 kg (desde .50 sube; menos de .50 baja). Si el cultivo tiene el ingreso bajado al millar (al instalar: tiquisque), la app muestra el total exacto y el ingreso sin los cientos (₡300 330.81 → ₡300 000), porque casi siempre se paga de contado. Si cambia algo después, toque «Recalcular»: el resultado queda guardado tal como se lo mostró al comprador.")
            Paso(6, "Comparta el informe", "Toque «Compartir PDF»: es el informe formal para los socios y el comprador, con la venta completa y los bultos en listas de 10 con su suma; se arma en el momento y no se guarda en el teléfono. Si solo quiere avisar el resultado, envíe el resumen por WhatsApp: trae los datos de la venta y el ingreso, sin la lista de bultos, para que el mensaje nunca se corte. Mande también el JSON como respaldo para el Excel en casa. Si el comprador discute las cuentas, abra la Justificación de esa venta y envíesela: muestra cada paso con los números de la venta.")
            Paso(7, "Consulte el historial", "Todo se guarda en el teléfono al momento. Desde Inicio › Historial puede abrir, volver a compartir o eliminar ventas.")
            Paso(8, "Administre los cultivos", "En Inicio › Administración, con su PIN de 4 dígitos, puede agregar un cultivo nuevo, cambiarle la foto o la descripción y escoger sus reglas: el bulto (saco o caja), el castigo (por muestras, % acordado, kilos por quintal o sin castigo), el precio (por kilo, por quintal o los dos) y el ingreso (exacto, kilos totales al kilo entero o bajado al millar). Si cambia las reglas de un cultivo, sus ventas anteriores no cambian. Un cultivo con ventas no se elimina: se desactiva y deja de salir en la lista. Si olvida el PIN, toque «Olvidé mi PIN» y responda su pregunta de seguridad.")
        }
    }
}

// ============ Justificación ============

/** Justificación de UNA venta ya calculada, con sus propios números. Se puede enviar al comprador. */
@Composable
fun PantallaJustificacion(vm: VentaViewModel) {
    val g = vm.actual
    if (g == null || !g.calculada) {
        PantallaBase(titulo = "Justificación del cálculo", onAtras = { vm.atras() }) {
            Text(
                "La justificación se genera para cada venta después de tocar Calcular. " +
                    "Ábrala desde el informe de la venta o desde Historial.",
                color = TintaSuave, modifier = Modifier.padding(20.dp),
            )
        }
        return
    }
    val v = g.venta
    val r = v.resultado
    val pasos = Reporte.pasosJustificacion(v)
    val f = Formato
    val context = LocalContext.current

    PantallaBase(
        titulo = "Justificación venta #${v.id}", onAtras = { vm.atras() },
        subtitulo = "${v.cultivo} · ${v.categoria} · ${v.fecha.format(FECHA)} · para mostrar al comprador",
        abajo = {
            BotonPrincipal("Enviar justificación por WhatsApp", onClick = { compartirTexto(context, Reporte.justificacion(v)) })
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            pasos.forEachIndexed { i, p ->
                Paso(i + 1, p.titulo, (listOf(p.explicacion) + p.detalle).joinToString("\n"), p.formula)
            }
            Tarjeta(color = Azul) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Le deben pagar", color = Blanco)
                    Text(f.colones(r.ingreso), color = Blanco, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                "Cualquiera puede rehacer estas cuentas con una calculadora. Se muestran 2 decimales; " +
                    "el cálculo interno conserva todos, por eso un paso puede diferir en centésimas.",
                fontSize = 12.sp, color = TintaSuave,
            )
        }
    }
}
