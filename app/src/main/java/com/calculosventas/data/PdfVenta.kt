package com.calculosventas.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.calculosventas.core.BloqueBultos
import com.calculosventas.core.Formato
import com.calculosventas.core.InformePdf
import java.io.File

/**
 * Informe de la venta en PDF (RF-60, RF-61): se dibuja con PdfDocument de Android, sin bibliotecas (RT-08),
 * en la carpeta temporal «informes» de la caché. No se guarda en la base de datos: los PDF anteriores se
 * borran al armar uno nuevo y al abrir la aplicación.
 */
object PdfVenta {
    private const val CARPETA = "informes"

    // Tamaño carta en puntos (1/72 de pulgada) y márgenes de 15 mm.
    private const val ANCHO = 612f
    private const val ALTO = 792f
    private const val MARGEN = 42.5f
    private const val ARRIBA = 78f
    private const val ABAJO = ALTO - 50f
    private const val UTIL = ANCHO - 2 * MARGEN

    // Paleta de la app: solo azules y blanco (RP-04).
    private const val AZUL = 0xFF1456C8.toInt()
    private const val AZUL_OSCURO = 0xFF0A2E6E.toInt()
    private const val AZUL_CLARO = 0xFFEAF2FF.toInt()
    private const val AZUL_BORDE = 0xFFCFE0FA.toInt()
    private const val TINTA = 0xFF0F2447.toInt()
    private const val TINTA_SUAVE = 0xFF3D5A87.toInt()
    private const val BLANCO = 0xFFFFFFFF.toInt()

    /** Borra los PDF que hayan quedado de veces anteriores. */
    fun limpiar(context: Context) {
        File(context.cacheDir, CARPETA).deleteRecursively()
    }

    /** Arma el PDF de la venta en la carpeta temporal (borrando los anteriores) y devuelve el archivo. */
    fun crear(context: Context, informe: InformePdf): File {
        limpiar(context)
        val carpeta = File(context.cacheDir, CARPETA).apply { mkdirs() }
        val archivo = File(carpeta, informe.nombreArchivo)
        val paginas = Maqueta(informe).armar()
        val doc = PdfDocument()
        try {
            paginas.forEachIndexed { i, ops ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(ANCHO.toInt(), ALTO.toInt(), i + 1).create())
                val c = page.canvas
                marco(c, informe, i + 1, paginas.size)
                ops.forEach { it(c) }
                doc.finishPage(page)
            }
            archivo.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        return archivo
    }

    /** Comparte el PDF por WhatsApp; si no está instalado, abre el menú de compartir (RF-28). */
    fun compartir(context: Context, archivo: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fotos", archivo)
        val base = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(archivo.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent(base).setPackage("com.whatsapp"))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent.createChooser(base, "Compartir con…").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }

    // ---------- Dibujo ----------

    private fun pincel(tam: Float, color: Int, negrita: Boolean = false, derecha: Boolean = false) = Paint().apply {
        isAntiAlias = true
        textSize = tam
        this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (negrita) Typeface.BOLD else Typeface.NORMAL)
        if (derecha) textAlign = Paint.Align.RIGHT
    }

    private fun relleno(color: Int) = Paint().apply { this.color = color; style = Paint.Style.FILL }
    private fun linea(color: Int, ancho: Float) = Paint().apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = ancho }

    /** Encabezado azul y pie con el número de página, en todas las páginas. */
    private fun marco(c: Canvas, inf: InformePdf, n: Int, total: Int) {
        c.drawRect(0f, 0f, ANCHO, 62f, relleno(AZUL))
        c.drawText(inf.titulo, MARGEN, 31f, pincel(15f, BLANCO, negrita = true))
        c.drawText(inf.subtitulo, MARGEN, 48f, pincel(9.5f, BLANCO))
        c.drawText("Fecha: ${inf.fecha}", ANCHO - MARGEN, 31f, pincel(9.5f, BLANCO, derecha = true))
        c.drawText("Cálculos de Ventas", ANCHO - MARGEN, 48f, pincel(9.5f, BLANCO, derecha = true))
        c.drawLine(MARGEN, ALTO - 37f, ANCHO - MARGEN, ALTO - 37f, linea(AZUL_BORDE, 0.6f))
        val pie = pincel(7.5f, TINTA_SUAVE)
        c.drawText("Kilos con 2 decimales; cada bulto se redondea al entero (0.50 o más sube). " +
            "El PDF no se guarda en el teléfono.", MARGEN, ALTO - 25f, pie)
        c.drawText("Página $n de $total", ANCHO - MARGEN, ALTO - 25f, pincel(7.5f, TINTA_SUAVE, derecha = true))
    }

    /**
     * Acomoda el contenido en páginas. Primero se anotan las operaciones de dibujo de cada página;
     * así se sabe cuántas páginas hay antes de dibujar el «Página 1 de N».
     */
    private class Maqueta(private val inf: InformePdf) {
        private val paginas = mutableListOf<MutableList<(Canvas) -> Unit>>(mutableListOf())
        private var y = ARRIBA

        private fun nuevaPagina() { paginas.add(mutableListOf()); y = ARRIBA }
        private fun asegurar(alto: Float) { if (y + alto > ABAJO && y > ARRIBA) nuevaPagina() }
        private fun op(f: (Canvas) -> Unit) { paginas.last().add(f) }

        fun armar(): List<List<(Canvas) -> Unit>> {
            resumen()
            ingreso()
            if (inf.muestras.isNotEmpty()) muestras()
            bloques()
            cuadroFinal()
            return paginas
        }

        private fun titulo(texto: String) {
            asegurar(40f)
            y += 16f
            val yy = y
            op { it.drawText(texto, MARGEN, yy, pincel(12f, AZUL_OSCURO, negrita = true)) }
            y += 9f
        }

        /** Párrafo con salto de línea por palabras. */
        private fun parrafo(texto: String, tam: Float, color: Int) {
            val p = pincel(tam, color)
            val lineas = mutableListOf<String>()
            var actual = ""
            texto.split(" ").forEach { w ->
                val prueba = if (actual.isEmpty()) w else "$actual $w"
                if (p.measureText(prueba) > UTIL && actual.isNotEmpty()) { lineas += actual; actual = w } else actual = prueba
            }
            if (actual.isNotEmpty()) lineas += actual
            val alto = tam * 1.35f
            lineas.forEach { l ->
                asegurar(alto)
                y += alto
                val yy = y
                op { it.drawText(l, MARGEN, yy - 3f, p) }
            }
        }

        private fun resumen() {
            titulo("Resumen de la venta")
            val pares = inf.resumen.chunked(2)
            val alto = 20f
            asegurar(alto * pares.size)
            val mitad = UTIL / 2
            pares.forEach { fila ->
                val yy = y
                op { c ->
                    c.drawRect(MARGEN, yy, MARGEN + UTIL, yy + alto, relleno(AZUL_CLARO))
                    c.drawLine(MARGEN, yy + alto, MARGEN + UTIL, yy + alto, linea(BLANCO, 1f))
                    fila.forEachIndexed { i, (k, v) ->
                        val x = MARGEN + i * mitad
                        c.drawText(k, x + 6f, yy + 13.5f, pincel(9.5f, TINTA))
                        c.drawText(v, x + mitad - 8f, yy + 13.5f, pincel(9.5f, TINTA, negrita = true, derecha = true))
                    }
                }
                y += alto
            }
        }

        private fun ingreso() {
            y += 6f
            val alto = if (inf.notaIngreso != null) 46f else 40f
            asegurar(alto + 30f)
            val yy = y
            op { c ->
                c.drawRect(MARGEN, yy, MARGEN + UTIL, yy + alto, relleno(AZUL))
                c.drawText("INGRESO", MARGEN + 10f, yy + 24f, pincel(11f, BLANCO, negrita = true))
                inf.notaIngreso?.let { c.drawText(it, MARGEN + 10f, yy + 37f, pincel(8f, BLANCO)) }
                c.drawText(inf.ingreso, MARGEN + UTIL - 10f, yy + alto / 2 + 6f, pincel(17f, BLANCO, negrita = true, derecha = true))
            }
            y += alto + 2f
            parrafo(inf.lineaCalculo, 8f, TINTA_SUAVE)
        }

        private fun muestras() {
            titulo("Muestras y castigo")
            val pesos = floatArrayOf(.12f, .17f, .17f, .16f, .19f, .19f)
            val anchos = pesos.map { it * UTIL }
            val alto = 16f
            fun fila(celdas: List<String>, fondo: Int?, color: Int, negrita: Boolean) {
                asegurar(alto)
                val yy = y
                op { c ->
                    if (fondo != null) c.drawRect(MARGEN, yy, MARGEN + UTIL, yy + alto, relleno(fondo))
                    c.drawLine(MARGEN, yy + alto, MARGEN + UTIL, yy + alto, linea(AZUL_BORDE, 0.4f))
                    var x = MARGEN
                    celdas.forEachIndexed { i, t ->
                        if (i == 0) c.drawText(t, x + 4f, yy + 11.5f, pincel(8.5f, color, negrita))
                        else c.drawText(t, x + anchos[i] - 4f, yy + 11.5f, pincel(8.5f, color, negrita, derecha = true))
                        x += anchos[i]
                    }
                }
                y += alto
            }
            fila(inf.encabezadoMuestras, AZUL, BLANCO, true)
            inf.muestras.forEachIndexed { i, m ->
                val total = i == inf.muestras.lastIndex
                fila(m, if (total) AZUL_BORDE else if (i % 2 == 1) AZUL_CLARO else null, if (total) AZUL_OSCURO else TINTA, total)
            }
            parrafo("El porcentaje de castigo se calcula con el peso real de las muestras: kilos castigados × 100 ÷ kilos de muestra.",
                8f, TINTA_SUAVE)
        }

        private fun bloques() {
            titulo("${inf.tituloBultos} por bloques de 10")
            parrafo("Cada lista tiene 10 ${inf.tituloBultos.lowercase()} con su número y sus kilos, y al final la suma, igual que en " +
                "la hoja de papel. Compare lista por lista: si una suma no coincide, el error está en esos 10.", 9f, TINTA)
            y += 5f
            val porFila = 4
            val anchoCelda = UTIL / porFila
            val altoTarjeta = 14f + 12f + 12f * InformePdf.POR_BLOQUE + 12f + 12f
            inf.bloques.chunked(porFila).forEach { fila ->
                asegurar(altoTarjeta + 8f)
                val yy = y
                fila.forEachIndexed { i, b ->
                    val x = MARGEN + i * anchoCelda + 3f
                    op { c -> tarjeta(c, b, x, yy, anchoCelda - 6f) }
                }
                y += altoTarjeta + 8f
            }
        }

        private fun tarjeta(c: Canvas, b: BloqueBultos, x: Float, y0: Float, ancho: Float) {
            val col1 = x + 4f
            val col2 = x + ancho * 0.68f - 4f
            val col3 = x + ancho - 4f
            var y = y0
            c.drawRect(x, y, x + ancho, y + 14f, relleno(AZUL))
            c.drawText("${inf.tituloBultos} ${b.desde} al ${b.hasta}", col1, y + 10.5f, pincel(8.5f, BLANCO, negrita = true))
            y += 14f
            val enc = pincel(7.5f, AZUL_OSCURO, negrita = true)
            c.drawText(inf.tituloBultos.dropLast(1), col1, y + 9f, enc)
            // Lo digitado solo aparece si algún bulto trae decimales (RN-25); si no, basta con los kilos.
            if (inf.bultosConDecimales) c.drawText("Digitado", col2, y + 9f, pincel(7.5f, AZUL_OSCURO, negrita = true, derecha = true))
            c.drawText("Kilos", col3, y + 9f, pincel(7.5f, AZUL_OSCURO, negrita = true, derecha = true))
            y += 12f
            c.drawLine(x, y, x + ancho, y, linea(AZUL, 0.5f))
            for (k in 0 until InformePdf.POR_BLOQUE) {
                if (k % 2 == 1) c.drawRect(x, y, x + ancho, y + 12f, relleno(AZUL_CLARO))
                b.bultos.getOrNull(k)?.let { bulto ->
                    c.drawText(bulto.numero.toString(), col1, y + 9f, pincel(8f, TINTA))
                    if (bulto.conDecimales) c.drawText(Formato.decimal(bulto.pesoReal), col2, y + 9f, pincel(8f, TINTA_SUAVE, derecha = true))
                    c.drawText(Formato.entero(bulto.redondeo), col3, y + 9f, pincel(8f, TINTA, derecha = true))
                }
                y += 12f
            }
            c.drawRect(x, y, x + ancho, y + 12f, relleno(AZUL_BORDE))
            c.drawLine(x, y, x + ancho, y, linea(AZUL, 0.8f))
            c.drawText("Suma", col1, y + 9f, pincel(8.5f, AZUL_OSCURO, negrita = true))
            if (inf.bultosConDecimales) c.drawText(Formato.decimal(b.sumaReal), col2, y + 9f, pincel(8.5f, AZUL_OSCURO, negrita = true, derecha = true))
            c.drawText(Formato.entero(b.sumaRedondeo), col3, y + 9f, pincel(8.5f, AZUL_OSCURO, negrita = true, derecha = true))
            y += 12f
            c.drawText("Acumulado", col1, y + 9f, pincel(7.5f, TINTA_SUAVE))
            c.drawText(Formato.entero(b.acumulado), col3, y + 9f, pincel(7.5f, TINTA_SUAVE, derecha = true))
            y += 12f
            c.drawRect(RectF(x, y0, x + ancho, y), linea(AZUL, 0.6f))
        }

        private fun cuadroFinal() {
            val alto = 20f
            asegurar(alto * (inf.cuadroFinal.size + 1) + 30f)
            y += 6f
            inf.cuadroFinal.forEach { f ->
                val yy = y
                op { c ->
                    c.drawRect(MARGEN, yy, MARGEN + UTIL, yy + alto, relleno(AZUL_CLARO))
                    c.drawLine(MARGEN, yy + alto, MARGEN + UTIL, yy + alto, linea(BLANCO, 1f))
                    c.drawText(f.nombre, MARGEN + 6f, yy + 13.5f, pincel(9.5f, TINTA))
                    c.drawText(f.pesoReal, MARGEN + UTIL * 0.67f - 8f, yy + 13.5f, pincel(9.5f, TINTA, derecha = true))
                    c.drawText(f.redondeado, MARGEN + UTIL - 8f, yy + 13.5f, pincel(9.5f, TINTA, derecha = true))
                }
                y += alto
            }
            val yy = y
            op { c ->
                c.drawRect(MARGEN, yy, MARGEN + UTIL, yy + alto + 2f, relleno(AZUL))
                c.drawText(inf.totalFinal.first, MARGEN + 6f, yy + 14.5f, pincel(10.5f, BLANCO, negrita = true))
                c.drawText(inf.totalFinal.second, MARGEN + UTIL - 8f, yy + 14.5f, pincel(10.5f, BLANCO, negrita = true, derecha = true))
            }
            y += alto + 4f
            parrafo(inf.notaFinal, 8f, TINTA_SUAVE)
        }
    }
}
