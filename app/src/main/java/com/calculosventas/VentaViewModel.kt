package com.calculosventas

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.calculosventas.core.Acceso
import com.calculosventas.core.AdminCultivos
import com.calculosventas.core.CATEGORIAS
import com.calculosventas.core.Cultivo
import com.calculosventas.core.EstadoSeguridad
import com.calculosventas.core.ReglasVenta
import com.calculosventas.core.Seguridad
import com.calculosventas.core.TipoCastigo
import com.calculosventas.core.UnidadPrecio
import com.calculosventas.core.Venta
import com.calculosventas.data.Fotos
import com.calculosventas.data.VentaGuardada
import com.calculosventas.data.VentasDb
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

enum class Pantalla {
    INICIO, BULTOS, SUMAS, CASTIGO, RESUMEN, INFORME, COMPARTIR, HISTORIAL, MANUAL, JUSTIFICACION,
    ADMIN_PIN, ADMIN_CULTIVOS, ADMIN_CULTIVO, ADMIN_CAMBIAR_PIN,
}

/** Lo que el productor escribió en «Calcular» y aún no guardó; se conserva al ir y volver entre pasos. */
data class BorradorPrecio(val modo: String, val quintal: String, val precio: String, val castigo: String)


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

    // ---------- Inicio: lista desplegable de cultivos activos (RF-01) ----------

    var cultivosActivos by mutableStateOf<List<Cultivo>>(emptyList())
        private set
    var cultivoElegidoId by mutableStateOf<Long?>(null)
    var categoriaElegida by mutableStateOf(CATEGORIAS.first())

    /** El cultivo escogido en el inicio; si ya no está activo, el primero de la lista. */
    val cultivoElegido: Cultivo? get() = cultivosActivos.find { it.id == cultivoElegidoId } ?: cultivosActivos.firstOrNull()

    init {
        recargarCultivos()
        // Viene seleccionado el cultivo de la venta más reciente (o el primero si aún no hay ventas).
        cultivoElegidoId = db.ultimoCultivoId()?.takeIf { id -> cultivosActivos.any { it.id == id } } ?: cultivosActivos.firstOrNull()?.id
    }

    private fun recargarCultivos() {
        cultivosActivos = db.cultivos(soloActivos = true)
    }

    // ---------- Navegación ----------

    /** Pantallas de los pasos de la venta, en orden: el castigo solo existe con castigo por muestras. */
    private fun pantallasDePasos(v: Venta): List<Pantalla> =
        if (v.tipoCastigo == TipoCastigo.MUESTRAS) listOf(Pantalla.BULTOS, Pantalla.CASTIGO, Pantalla.RESUMEN)
        else listOf(Pantalla.BULTOS, Pantalla.RESUMEN)

    /**
     * Salta al paso [indice] (desde 0) al tocar la barra de pasos. La pila queda en el orden lógico
     * (Bultos → Castigo → Calcular), así la flecha de volver sigue funcionando como siempre.
     */
    fun irAPaso(indice: Int) {
        val v = venta ?: return
        val pasos = pantallasDePasos(v)
        val destino = pasos.getOrNull(indice) ?: return
        if (pantalla == destino) return
        val i = pila.indexOfFirst { it in pasos }
        val base = if (i >= 0) pila.subList(0, i) else pila
        pila = base + pasos.subList(0, indice + 1)
    }

    private val borradores = mutableMapOf<Long, BorradorPrecio>()
    fun borrador(ventaId: Long): BorradorPrecio? = borradores[ventaId]
    fun guardarBorrador(ventaId: Long, b: BorradorPrecio) { borradores[ventaId] = b }

    fun ir(p: Pantalla) {
        if (p == Pantalla.HISTORIAL) historial = db.listar()
        pila = pila + p
    }

    fun atras(): Boolean {
        if (pila.size <= 1) return false
        pila = pila.dropLast(1)
        when (pantalla) {
            Pantalla.HISTORIAL -> historial = db.listar()
            Pantalla.INICIO -> recargarCultivos()
            Pantalla.ADMIN_CULTIVOS -> todosCultivos = db.cultivos()
            else -> {}
        }
        return true
    }

    fun alInicio() {
        pila = listOf(Pantalla.INICIO)
        recargarCultivos()
    }

    // ---------- Ventas ----------

    fun nuevaVenta() {
        val c = cultivoElegido ?: return
        val id = db.crearVenta(c.id, categoriaElegida, LocalDate.now())
        cultivoElegidoId = c.id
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
     * [castigoAcordado] solo con «% acordado»; [castigoQuintal] solo con «Kilos por quintal».
     */
    fun calcular(precio: BigDecimal, unidad: UnidadPrecio, castigoAcordado: BigDecimal?, castigoQuintal: BigDecimal?) {
        conVenta { db.calcular(it, precio, unidad, castigoAcordado, castigoQuintal); borradores.remove(it) }
        irAlInforme()
    }

    /**
     * Cambia la forma de castigo de la venta (RF-58): solo esta venta, el cultivo no cambia (RN-23).
     * Lleva al paso donde se registra el castigo: con muestras, la pantalla Castigo; con % acordado
     * o kilos por quintal, la pantalla Calcular, donde se escribe el número.
     */
    fun cambiarCastigo(nuevo: TipoCastigo) {
        conVenta { id ->
            db.cambiarCastigo(id, nuevo)
            borradores[id]?.let { borradores[id] = it.copy(castigo = "") }
        }
        val v = venta ?: return
        irAPaso(if (nuevo == TipoCastigo.MUESTRAS) 1 else pantallasDePasos(v).lastIndex)
    }

    /** Castigo por quintal de la venta anterior del mismo cultivo, para llenar el campo (RF-53). */
    fun castigoQuintalAnterior(ventaId: Long): BigDecimal? = db.castigoQuintalAnterior(ventaId)

    /** Corrige el cultivo ([cultivoId] null = no cambia) y la categoría (RF-37). La venta queda sin calcular. */
    fun corregir(cultivoId: Long?, categoria: String) = conVenta { db.corregir(it, cultivoId, categoria) }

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

    // ---------- Administración: acceso con PIN (RF-43 a RF-45, RF-52) ----------

    var seguridad by mutableStateOf<EstadoSeguridad?>(null)
        private set

    fun entrarAdministracion() {
        seguridad = db.seguridad()
        ir(Pantalla.ADMIN_PIN)
    }

    private fun guardarSeguridad(e: EstadoSeguridad) {
        db.guardarSeguridad(e)
        seguridad = e
    }

    /** Ya dentro: la pantalla del PIN se reemplaza por la lista, así «volver» lleva al inicio. */
    private fun abrirListaCultivos() {
        todosCultivos = db.cultivos()
        pila = pila.dropLast(1) + Pantalla.ADMIN_CULTIVOS
    }

    /** Primera vez: crea el PIN y la pregunta de seguridad (RF-43, RF-44). */
    fun crearPin(pin: String, pregunta: String, respuesta: String) {
        guardarSeguridad(Seguridad.crear(pin, pregunta, respuesta))
        abrirListaCultivos()
    }

    fun probarPin(pin: String): Acceso {
        val e = seguridad ?: return Acceso.Incorrecto(Seguridad.MAX_FALLOS)
        val (r, nuevo) = Seguridad.verificarPin(e, pin, LocalDateTime.now())
        guardarSeguridad(nuevo)
        if (r == Acceso.Correcto) abrirListaCultivos()
        return r
    }

    /** «Olvidé mi PIN»: si la respuesta es correcta, la pantalla pide un PIN nuevo. */
    fun probarRespuesta(respuesta: String): Acceso {
        val e = seguridad ?: return Acceso.Incorrecto(Seguridad.MAX_FALLOS)
        val (r, nuevo) = Seguridad.verificarRespuesta(e, respuesta, LocalDateTime.now())
        guardarSeguridad(nuevo)
        return r
    }

    fun ponerPinNuevo(pin: String) {
        val e = seguridad ?: return
        guardarSeguridad(Seguridad.conPinNuevo(e, pin))
        abrirListaCultivos()
    }

    /** Cambia el PIN (y, si se da, la pregunta) pidiendo antes el PIN actual (RF-52). */
    fun cambiarPin(actual: String, nuevo: String, pregunta: String?, respuesta: String?): Acceso {
        val e = seguridad ?: db.seguridad() ?: return Acceso.Incorrecto(Seguridad.MAX_FALLOS)
        val (r, verificado) = Seguridad.verificarPin(e, actual, LocalDateTime.now())
        if (r != Acceso.Correcto) {
            guardarSeguridad(verificado)
            return r
        }
        guardarSeguridad(
            if (pregunta != null && respuesta != null) Seguridad.crear(nuevo, pregunta, respuesta)
            else Seguridad.conPinNuevo(verificado, nuevo)
        )
        atras()
        return r
    }

    // ---------- Administración: cultivos y reglas (RF-46 a RF-51) ----------

    var todosCultivos by mutableStateOf<List<Cultivo>>(emptyList())
        private set

    /** Cultivo que se edita; null = cultivo nuevo. */
    var cultivoEditando by mutableStateOf<Cultivo?>(null)
        private set

    fun editarCultivo(c: Cultivo?) {
        cultivoEditando = c
        ir(Pantalla.ADMIN_CULTIVO)
    }

    /** Guarda el cultivo nuevo o editado. Devuelve el mensaje de error, o null si se guardó. */
    fun guardarCultivo(nombre: String, descripcion: String, foto: String?, activo: Boolean, reglas: ReglasVenta): String? {
        val original = cultivoEditando
        AdminCultivos.errorNombre(nombre, todosCultivos, original?.id)?.let { return it }
        if (descripcion.trim().length > AdminCultivos.MAX_DESCRIPCION) return "La descripción admite máximo ${AdminCultivos.MAX_DESCRIPCION} caracteres."
        if (!activo) AdminCultivos.errorDesactivar(original?.id, todosCultivos)?.let { return it }
        db.guardarCultivo(original?.id, nombre, descripcion, foto, activo, reglas)
        if (original?.foto != null && original.foto != foto) Fotos.borrar(getApplication(), original.foto)
        todosCultivos = db.cultivos()
        atras()
        return null
    }

    /** Elimina un cultivo sin ventas. Devuelve el mensaje de error, o null si se eliminó. */
    fun eliminarCultivo(c: Cultivo): String? {
        AdminCultivos.errorEliminar(c, todosCultivos)?.let { return it }
        db.eliminarCultivo(c.id)
        Fotos.borrar(getApplication(), c.foto)
        todosCultivos = db.cultivos()
        atras()
        return null
    }
}
