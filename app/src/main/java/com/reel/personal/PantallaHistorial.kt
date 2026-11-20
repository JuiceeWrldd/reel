package com.reel.personal

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.provider.MediaStore
import android.text.format.DateUtils
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PantallaHistorial(volver: () -> Unit) {
    val contexto = LocalContext.current
    val entradas by Historial.entradas.collectAsState()
    var porBorrar by remember { mutableStateOf<Entrada?>(null) }
    var confirmarTodo by remember { mutableStateOf(false) }
    var esperandoPermiso by remember { mutableStateOf<Entrada?>(null) }

    // Al abrir: quitar lo que se borró desde la galería.
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Historial.revisar(contexto) } }

    // Si Android pide confirmación para borrar (archivo creado por otra instalación de Reel).
    val confirmarBorrado = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        esperandoPermiso?.let { e ->
            if (r.resultCode == Activity.RESULT_OK) {
                Historial.quitar(contexto, e)
                Toast.makeText(contexto, "Archivo borrado.", Toast.LENGTH_SHORT).show()
            }
        }
        esperandoPermiso = null
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BotonSecundario("‹ Volver", alPulsar = volver)
        Spacer(Modifier.width(14.dp))
        Text("Historial", fontSize = 26.sp, fontWeight = FontWeight.Black)
    }

    if (entradas.isEmpty()) {
        Tarjeta {
            Text("Todavía no hay descargas.", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Aquí aparecerán tus últimas 100 descargas.", color = Paleta.Tenue, fontSize = 13.sp)
        }
    } else {
        entradas.forEach { e ->
            FilaHistorial(
                e,
                abrir = {
                    if (!abrirArchivo(contexto, e.uri, e.mime))
                        Toast.makeText(contexto, "No hay ninguna app para abrir este archivo.", Toast.LENGTH_SHORT).show()
                },
                compartir = { compartirArchivo(contexto, e.uri, e.mime) },
                borrar = { porBorrar = e },
            )
        }
        BotonSecundario("Borrar todo el historial", Modifier.fillMaxWidth(), color = Paleta.Rojo) { confirmarTodo = true }
        Text(
            "El historial se guarda solo en este celular. Borrarlo no borra los videos de la galería.",
            color = Paleta.Tenue, fontSize = 12.sp,
        )
    }

    porBorrar?.let { e ->
        AlertDialog(
            onDismissRequest = { porBorrar = null },
            containerColor = Paleta.Tarjeta,
            title = { Text("¿Qué quieres borrar?") },
            text = { Text("«${e.titulo}»", fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    porBorrar = null
                    try {
                        when (val r = borrarArchivo(contexto, e)) {
                            null -> {
                                Historial.quitar(contexto, e)
                                Toast.makeText(contexto, "Archivo borrado.", Toast.LENGTH_SHORT).show()
                            }
                            else -> {
                                esperandoPermiso = e
                                confirmarBorrado.launch(IntentSenderRequest.Builder(r).build())
                            }
                        }
                    } catch (ex: Exception) {
                        Toast.makeText(contexto, "No se pudo borrar el archivo.", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Borrar del celular", color = Paleta.Rojo) }
            },
            dismissButton = {
                TextButton(onClick = {
                    Historial.quitar(contexto, e)
                    porBorrar = null
                }) { Text("Solo quitar de la lista", color = Paleta.Tenue) }
            },
        )
    }

    if (confirmarTodo) {
        AlertDialog(
            onDismissRequest = { confirmarTodo = false },
            containerColor = Paleta.Tarjeta,
            title = { Text("¿Borrar todo el historial?") },
            text = { Text("Se vacía la lista. Los videos y audios siguen en tu galería y en Descargas.", fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    Historial.borrarTodo(contexto)
                    confirmarTodo = false
                }) { Text("Borrar historial", color = Paleta.Rojo) }
            },
            dismissButton = { TextButton(onClick = { confirmarTodo = false }) { Text("Cancelar", color = Paleta.Tenue) } },
        )
    }
}

/**
 * Borra el archivo del celular. Devuelve null si se borró; si Android exige que confirmes
 * (archivo de una instalación anterior), devuelve la solicitud para mostrar ese aviso.
 */
private fun borrarArchivo(c: Context, e: Entrada): android.content.IntentSender? = try {
    c.contentResolver.delete(e.uri, null, null)
    null
} catch (ex: RecoverableSecurityException) {
    ex.userAction.actionIntent.intentSender
} catch (ex: SecurityException) {
    if (android.os.Build.VERSION.SDK_INT >= 30) MediaStore.createDeleteRequest(c.contentResolver, listOf(e.uri)).intentSender
    else throw ex
}

@Composable
private fun FilaHistorial(e: Entrada, abrir: () -> Unit, compartir: () -> Unit, borrar: () -> Unit) {
    val contexto = LocalContext.current
    val miniatura by produceState<ImageBitmap?>(null, e.uri) {
        value = withContext(Dispatchers.IO) {
            try {
                contexto.contentResolver.loadThumbnail(e.uri, Size(240, 240), null).asImageBitmap()
            } catch (ex: Exception) {
                null
            }
        }
    }
    Tarjeta {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(Paleta.Borde),
                contentAlignment = Alignment.Center,
            ) {
                val m = miniatura
                if (m != null) Image(m, null, Modifier.size(72.dp), contentScale = ContentScale.Crop)
                else Text(if (e.mime.startsWith("audio/")) "♪" else "▶", color = Paleta.Tenue, fontSize = 24.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(e.titulo, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(
                    e.sitio + " · " + DateUtils.getRelativeTimeSpanString(e.fecha) +
                        (if (e.mime.startsWith("audio/")) " · audio" else ""),
                    color = Paleta.Tenue, fontSize = 13.sp,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonSecundario("Abrir", Modifier.weight(1f), compacto = true, alPulsar = abrir)
            BotonSecundario("Compartir", Modifier.weight(1.3f), compacto = true, alPulsar = compartir)
            BotonSecundario("Borrar", Modifier.weight(1f), color = Paleta.Rojo, compacto = true, alPulsar = borrar)
        }
    }
}
