package com.calculosventas

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.calculosventas.core.CATEGORIAS
import com.calculosventas.core.Venta
import com.calculosventas.data.VentaGuardada
import com.calculosventas.data.VentasDb
import java.math.BigDecimal
import java.time.LocalDate

enum class Pantalla { INICIO, SACOS, CASTIGO, RESUMEN, INFORME, COMPARTIR, HISTORIAL, MANUAL, JUSTIFICACION }

val CULTIVOS = listOf("Tiquisque", "Ayote", "Camote", "Ñame")

class VentaViewModel(app: Application) : AndroidViewModel(app) {
    private val db = VentasDb(app)

    var pila by mutableStateOf(listOf(Pantalla.INICIO))
        private set
    val pantalla: Pantalla get() = pila.last()

    var actual by mutableStateOf<VentaGuardada?>(null)
        private set
    val venta: Venta? get() = actual?.venta

    var historial by mutableStateOf<List<VentaGuardada>>(emptyList())
        private set

    var cultivoElegido by mutableStateOf("Ñame")
    var categoriaElegida by mutableStateOf(CATEGORIAS.first())

    // ---------- Navegación ----------

    fun ir(p: Pantalla) {
        if (p == Pantalla.HISTORIAL) historial = db.listar()
        pila = pila + p
    }

    fun atras(): Boolean {
        if (pila.size <= 1) return false
        pila = pila.dropLast(1)
        if (pantalla == Pantalla.HISTORIAL) historial = db.listar()
        return true
    }

    fun alInicio() {
        pila = listOf(Pantalla.INICIO)
    }

    // ---------- Ventas ----------

    fun nuevaVenta() {
        val id = db.crearVenta(cultivoElegido, categoriaElegida, LocalDate.now())
        actual = db.cargar(id)
        pila = listOf(Pantalla.INICIO, Pantalla.SACOS)
    }

    fun abrir(id: Long) {
        val v = db.cargar(id) ?: return
        actual = v
        pila = pila + if (v.calculada) Pantalla.INFORME else Pantalla.SACOS
    }

    fun eliminarVenta(id: Long) {
        db.eliminarVenta(id)
        if (actual?.venta?.id == id) actual = null
        historial = db.listar()
    }

    private inline fun conVenta(accion: (Long) -> Unit) {
        val id = venta?.id ?: return
        accion(id)
        actual = db.cargar(id)
    }

    fun agregarSaco(peso: BigDecimal) = conVenta { db.agregarSaco(it, peso) }
    fun editarSaco(numero: Int, peso: BigDecimal) = conVenta { db.editarSaco(it, numero, peso) }
    fun eliminarSaco(numero: Int) = conVenta { db.eliminarSaco(it, numero) }

    fun agregarMuestra(peso: BigDecimal, castigados: BigDecimal) = conVenta { db.agregarMuestra(it, peso, castigados) }
    fun editarMuestra(numero: Int, peso: BigDecimal, castigados: BigDecimal) =
        conVenta { db.editarMuestra(it, numero, peso, castigados) }
    fun eliminarMuestra(numero: Int) = conVenta { db.eliminarMuestra(it, numero) }

    /**
     * Guarda las condiciones y calcula. [precioQuintal] solo para tiquisque por quintal;
     * [castigoAcordado] solo para tiquisque.
     */
    fun calcular(precioKilo: BigDecimal?, precioQuintal: BigDecimal?, castigoAcordado: BigDecimal?) {
        conVenta { db.guardarCondiciones(it, precioKilo, precioQuintal, castigoAcordado, calculada = true) }
        ir(Pantalla.INFORME)
    }
}
