package com.calculosventas

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.calculosventas.core.CATEGORIAS
import com.calculosventas.core.UnidadPrecio
import com.calculosventas.core.Venta
import com.calculosventas.data.VentaGuardada
import com.calculosventas.data.VentasDb
import java.math.BigDecimal
import java.time.LocalDate

enum class Pantalla { INICIO, BULTOS, CASTIGO, RESUMEN, INFORME, COMPARTIR, HISTORIAL, MANUAL, JUSTIFICACION }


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
        pila = listOf(Pantalla.INICIO, Pantalla.BULTOS)
    }

    fun abrir(id: Long) {
        val v = db.cargar(id) ?: return
        actual = v
        pila = pila + if (v.calculada) Pantalla.INFORME else Pantalla.BULTOS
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

    fun agregarBulto(peso: BigDecimal) = conVenta { db.agregarBulto(it, peso) }
    fun editarBulto(numero: Int, peso: BigDecimal) = conVenta { db.editarBulto(it, numero, peso) }
    fun eliminarBulto(numero: Int) = conVenta { db.eliminarBulto(it, numero) }

    fun agregarMuestra(peso: BigDecimal, castigados: BigDecimal) = conVenta { db.agregarMuestra(it, peso, castigados) }
    fun editarMuestra(numero: Int, peso: BigDecimal, castigados: BigDecimal) =
        conVenta { db.editarMuestra(it, numero, peso, castigados) }
    fun eliminarMuestra(numero: Int) = conVenta { db.eliminarMuestra(it, numero) }

    /**
     * Guarda las condiciones, calcula y guarda el registro histórico del resultado (RF-40).
     * [castigoAcordado] solo para tiquisque.
     */
    fun calcular(precio: BigDecimal, unidad: UnidadPrecio, castigoAcordado: BigDecimal?) {
        conVenta { db.calcular(it, precio, unidad, castigoAcordado) }
        irAlInforme()
    }

    /** Corrige el cultivo y la categoría (RF-37). La venta queda sin calcular hasta volver a calcular. */
    fun corregir(cultivo: String, categoria: String) = conVenta { db.corregir(it, cultivo, categoria) }

    /** Si el informe ya está abierto más atrás (se vino a corregir), vuelve a él en lugar de apilar otro. */
    private fun irAlInforme() {
        val i = pila.indexOf(Pantalla.INFORME)
        pila = if (i >= 0) pila.subList(0, i + 1) else pila + Pantalla.INFORME
    }

    /** Desde el resumen: volver al castigo si se vino de ahí, o abrirlo. */
    fun irAlCastigo() {
        if (pila.size >= 2 && pila[pila.size - 2] == Pantalla.CASTIGO) atras() else ir(Pantalla.CASTIGO)
    }

    val calculada: Boolean get() = actual?.calculada == true
}
