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
            Paso(1, "Elija el cultivo", "Toque Tiquisque, Ayote, Camote o Ñame e inicie la venta. La fecha se pone sola.")
            Paso(2, "Registre los bultos", "Ñame y tiquisque se entregan en sacos; ayote y camote en cajas. Escriba solo el peso real de cada uno (máximo 2 decimales) y toque Agregar. El número se asigna solo. Cada bulto se redondea: desde 0.50 sube al kilo siguiente; menos de 0.50 baja.")
            Paso(3, "Corrija si hace falta", "Con el lápiz edita un saco o caja y con el bote lo elimina (pide confirmación). El último siempre aparece arriba.")
            Paso(4, "Registre las muestras", "Anote el peso real de cada muestra y los kilos castigados. El % de castigo usa el peso real; la muestra se suma redondeada a los kilos netos porque también se paga.")
            Paso(5, "Ponga el precio y calcule", "Escriba el precio por kilo y toque Calcular para ver el informe.")
            Paso(6, "Comparta el informe", "Envíe el informe simple por WhatsApp y el JSON como respaldo para el Excel en casa. Si el comprador discute las cuentas, abra la Justificación de esa venta y envíesela: muestra cada paso con los números de la venta.")
            Paso(7, "Consulte el historial", "Todo se guarda en el teléfono al momento. Desde Inicio › Historial puede abrir, volver a compartir o eliminar ventas.")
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
    val descontados = r.kilosNetos - r.kilosTotales
    val sacosRed = v.sacos.fold(BigDecimal.ZERO) { a, s -> a + s.redondeo }
    val muestrasRed = v.muestras.fold(BigDecimal.ZERO) { a, m -> a + m.redondeo }
    val f = Formato
    val b = v.bulto
    val context = LocalContext.current

    PantallaBase(
        titulo = "Justificación venta #${v.id}", onAtras = { vm.atras() },
        subtitulo = "${v.cultivo} · ${v.fecha.format(FECHA)} · para mostrar al comprador",
        abajo = {
            BotonPrincipal("Enviar justificación por WhatsApp", onClick = { compartirTexto(context, Reporte.justificacion(v)) })
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Paso(1, "Kilos netos: ${b.plural} + muestras",
                "Cada ${b.singular} se redondea: desde 0.50 kg sube al kilo siguiente; menos de 0.50 baja. " +
                    "${v.sacos.size} ${b.plural} = ${f.entero(sacosRed)} kg y ${v.muestras.size} muestras = ${f.entero(muestrasRed)} kg. " +
                    "Peso real ${f.decimal(r.pesoReal)} kg; redondeo ${f.conSigno(r.diferenciaRedondeo)} kg.",
                "${f.entero(sacosRed)} + ${f.entero(muestrasRed)} = ${f.entero(r.kilosNetos)} kg")
            Paso(2, "Porcentaje de castigo",
                if (v.muestras.isEmpty()) "No se tomaron muestras, por eso no hay castigo."
                else "Se usa el peso REAL de las muestras. Detalle por muestra:\n" +
                    v.muestras.joinToString("\n") {
                        "Muestra ${it.numero}: ${f.decimal(it.kilosCastigados)} de ${f.decimal(it.pesoReal)} kg = ${f.porcentaje(it.porcentajeCastigo)}"
                    },
                "${f.decimal(r.kilosCastigados)} ÷ ${f.decimal(r.kilosMuestra)} × 100 = ${f.porcentaje(r.porcentajeCastigo)}")
            Paso(3, "Kilos que se descuentan",
                "El porcentaje se aplica a los kilos netos, que incluyen las muestras porque también se pagan.",
                "${f.entero(r.kilosNetos)} × ${f.porcentaje(r.porcentajeCastigo)} = ${f.decimal(descontados)} kg")
            Paso(4, "Kilos totales a pagar", "Kilos netos menos lo castigado: lo que realmente se compra.",
                "${f.entero(r.kilosNetos)} − ${f.decimal(descontados)} = ${f.decimal(r.kilosTotales)} kg")
            Paso(5, "Ingreso", "Kilos totales por el precio acordado por kilo.",
                "${f.decimal(r.kilosTotales)} × ${f.colones(r.precioPorKilo)} = ${f.colones(r.ingreso)}")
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
