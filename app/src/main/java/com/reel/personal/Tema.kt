package com.reel.personal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Paleta {
    val Fondo = Color(0xFF0D0D12)
    val Tarjeta = Color(0xFF17171F)
    val Borde = Color(0xFF2A2A36)
    val Texto = Color(0xFFF4F4F7)
    val Tenue = Color(0xFF9B9BAA)
    val Rosa = Color(0xFFFF3D71)
    val Naranja = Color(0xFFFF9A3D)
    val Verde = Color(0xFF3DDC97)
    val Rojo = Color(0xFFFF6B6B)
    val Degradado = Brush.linearGradient(listOf(Rosa, Naranja))
}

@Composable
fun TemaReel(contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Paleta.Rosa,
            onPrimary = Color.White,
            secondary = Paleta.Naranja,
            background = Paleta.Fondo,
            onBackground = Paleta.Texto,
            surface = Paleta.Tarjeta,
            onSurface = Paleta.Texto,
            surfaceVariant = Paleta.Tarjeta,
            onSurfaceVariant = Paleta.Tenue,
            outline = Paleta.Borde,
            error = Paleta.Rojo,
        ),
        // Color de texto por defecto: claro sobre el fondo oscuro.
        content = { CompositionLocalProvider(LocalContentColor provides Paleta.Texto, content = contenido) },
    )
}

@Composable
fun Tarjeta(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Paleta.Tarjeta)
            .border(1.dp, Paleta.Borde, RoundedCornerShape(22.dp))
            .padding(18.dp),
        content = contenido,
    )
}

@Composable
fun BotonPrincipal(texto: String, activo: Boolean = true, modifier: Modifier = Modifier, alPulsar: () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(if (activo) 1f else 0.4f)
            .clip(RoundedCornerShape(18.dp))
            .background(Paleta.Degradado)
            .clickable(enabled = activo, onClick = alPulsar)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
fun BotonSecundario(
    texto: String,
    modifier: Modifier = Modifier,
    color: Color = Paleta.Texto,
    activo: Boolean = true,
    compacto: Boolean = false,
    alPulsar: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .alpha(if (activo) 1f else 0.4f)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Paleta.Borde, RoundedCornerShape(16.dp))
            .clickable(enabled = activo, onClick = alPulsar)
            .padding(horizontal = if (compacto) 6.dp else 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = color, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, softWrap = false)
    }
}
