package com.calculosventas.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.calculosventas.R
import java.io.File
import java.io.FileOutputStream

/**
 * Fotos de los cultivos (RF-49, RT-07). En la columna cultivos.foto se guarda:
 * - «recurso:nombre» para las cuatro fotos incluidas en la app;
 * - «archivo:nombre.jpg» para las tomadas con la cámara o escogidas de la galería, copiadas y
 *   reducidas a 512 px en los archivos internos de la app (no dependen de que sigan en la galería).
 */
object Fotos {
    private const val CARPETA = "fotos"
    private const val MAX_LADO = 512

    private val RECURSOS = mapOf(
        "recurso:cultivo_tiquisque" to R.drawable.cultivo_tiquisque,
        "recurso:cultivo_ayote" to R.drawable.cultivo_ayote,
        "recurso:cultivo_camote" to R.drawable.cultivo_camote,
        "recurso:cultivo_name" to R.drawable.cultivo_name,
    )

    fun recurso(foto: String?): Int? = foto?.let { RECURSOS[it] }

    fun archivo(context: Context, foto: String?): File? =
        foto?.takeIf { it.startsWith("archivo:") }?.let { File(File(context.filesDir, CARPETA), it.removePrefix("archivo:")) }

    /** Archivo temporal que se le presta a la app de cámara (por FileProvider). */
    fun uriParaCamara(context: Context): Uri {
        val carpeta = File(context.cacheDir, "camara").apply { mkdirs() }
        val f = File(carpeta, "foto.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fotos", f)
    }

    /** Copia la imagen reducida y derecha (según la orientación EXIF) a los archivos de la app. */
    fun guardar(context: Context, uri: Uri): String? {
        val cr = context.contentResolver
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // Con inJustDecodeBounds, decodeStream siempre devuelve null: solo llena las medidas en «limites».
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, limites) }
        if (limites.outWidth <= 0) return null
        var muestreo = 1
        while (maxOf(limites.outWidth, limites.outHeight) / (muestreo * 2) >= MAX_LADO) muestreo *= 2
        val bitmap = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestreo })
        } ?: return null
        val grados = cr.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val escala = minOf(1f, MAX_LADO.toFloat() / maxOf(bitmap.width, bitmap.height))
        val m = Matrix().apply { postScale(escala, escala); postRotate(grados) }
        val final = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
        val nombre = "cultivo_${System.currentTimeMillis()}.jpg"
        val carpeta = File(context.filesDir, CARPETA).apply { mkdirs() }
        FileOutputStream(File(carpeta, nombre)).use { final.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return "archivo:$nombre"
    }

    /** Borra el archivo de una foto que ya no se usa (las incluidas en la app no se tocan). */
    fun borrar(context: Context, foto: String?) {
        archivo(context, foto)?.delete()
    }
}
