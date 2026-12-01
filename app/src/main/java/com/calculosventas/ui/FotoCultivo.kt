package com.calculosventas.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculosventas.data.Fotos

/** Foto del cultivo; si no tiene foto (o no se puede leer), se muestra su nombre en su lugar (RF-49). */
@Composable
fun FotoCultivo(foto: String?, nombre: String, tamano: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val recurso = Fotos.recurso(foto)
    val bitmap = remember(foto) {
        Fotos.archivo(context, foto)?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
    }
    val forma = RoundedCornerShape(if (tamano > 60.dp) 14.dp else 10.dp)
    Surface(shape = forma, color = Blanco, border = BorderStroke(1.dp, AzulBorde), modifier = modifier.size(tamano)) {
        when {
            recurso != null -> Image(painterResource(recurso), contentDescription = "Foto de $nombre", contentScale = ContentScale.Crop)
            bitmap != null -> Image(bitmap, contentDescription = "Foto de $nombre", contentScale = ContentScale.Crop)
            else -> Surface(color = AzulClaro) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        nombre, color = Azul, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        fontSize = if (tamano > 60.dp) 16.sp else 11.sp, maxLines = 2,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
        }
    }
}
