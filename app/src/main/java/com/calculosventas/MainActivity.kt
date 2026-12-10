package com.calculosventas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.calculosventas.data.PdfVenta
import com.calculosventas.ui.PantallaCambiarPin
import com.calculosventas.ui.PantallaCastigo
import com.calculosventas.ui.PantallaCultivo
import com.calculosventas.ui.PantallaCultivos
import com.calculosventas.ui.PantallaCompartir
import com.calculosventas.ui.PantallaHistorial
import com.calculosventas.ui.PantallaInforme
import com.calculosventas.ui.PantallaInicio
import com.calculosventas.ui.PantallaJustificacion
import com.calculosventas.ui.PantallaManual
import com.calculosventas.ui.PantallaPin
import com.calculosventas.ui.PantallaResumen
import com.calculosventas.ui.PantallaBultos
import com.calculosventas.ui.PantallaSumas
import com.calculosventas.ui.TemaVentas

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Los informes en PDF no se guardan: se borran los que quedaron de la vez anterior (RF-61).
        if (savedInstanceState == null) PdfVenta.limpiar(this)
        setContent {
            TemaVentas {
                val vm: VentaViewModel = viewModel()
                BackHandler(enabled = vm.pila.size > 1) { vm.atras() }
                when (vm.pantalla) {
                    Pantalla.INICIO -> PantallaInicio(vm)
                    Pantalla.BULTOS -> PantallaBultos(vm)
                    Pantalla.SUMAS -> PantallaSumas(vm)
                    Pantalla.CASTIGO -> PantallaCastigo(vm)
                    Pantalla.RESUMEN -> PantallaResumen(vm)
                    Pantalla.INFORME -> PantallaInforme(vm)
                    Pantalla.COMPARTIR -> PantallaCompartir(vm)
                    Pantalla.HISTORIAL -> PantallaHistorial(vm)
                    Pantalla.MANUAL -> PantallaManual(vm)
                    Pantalla.JUSTIFICACION -> PantallaJustificacion(vm)
                    Pantalla.ADMIN_PIN -> PantallaPin(vm)
                    Pantalla.ADMIN_CULTIVOS -> PantallaCultivos(vm)
                    Pantalla.ADMIN_CULTIVO -> PantallaCultivo(vm)
                    Pantalla.ADMIN_CAMBIAR_PIN -> PantallaCambiarPin(vm)
                }
            }
        }
    }
}
