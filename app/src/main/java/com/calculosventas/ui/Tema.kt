package com.calculosventas.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paleta del proyecto: solo azul y blanco.
val Azul = Color(0xFF1456C8)
val AzulOscuro = Color(0xFF0A2E6E)
val AzulClaro = Color(0xFFEAF2FF)
val AzulBorde = Color(0xFFCFE0FA)
val Tinta = Color(0xFF0F2447)
val TintaSuave = Color(0xFF3D5A87)
val Blanco = Color(0xFFFFFFFF)

private val esquema = lightColorScheme(
    primary = Azul,
    onPrimary = Blanco,
    primaryContainer = AzulClaro,
    onPrimaryContainer = AzulOscuro,
    secondary = Azul,
    onSecondary = Blanco,
    background = Blanco,
    onBackground = Tinta,
    surface = Blanco,
    onSurface = Tinta,
    surfaceVariant = AzulClaro,
    onSurfaceVariant = TintaSuave,
    surfaceContainerHigh = Blanco,
    surfaceContainerHighest = AzulClaro,
    outline = AzulBorde,
    outlineVariant = AzulBorde,
    error = AzulOscuro,
)

@Composable
fun TemaVentas(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = esquema, content = content)
}
