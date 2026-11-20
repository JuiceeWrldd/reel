package com.reel.personal

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Una descarga del historial. No se guarda el enlace original, solo lo necesario para mostrarla. */
data class Entrada(
    val id: Long,
    val titulo: String,
    val sitio: String,
    val fecha: Long,
    val uri: Uri,
    val mime: String,
)

/**
 * Historial de descargas. Vive en un archivo JSON en la carpeta privada de la app
 * (excluida de copias de seguridad). No usa base de datos ni sale del celular.
 */
object Historial {
    private const val MAXIMO = 100
    private val _entradas = MutableStateFlow<List<Entrada>>(emptyList())
    val entradas: StateFlow<List<Entrada>> = _entradas
    private var cargado = false

    private fun archivo(c: Context) = File(c.filesDir, "historial.json")

    @Synchronized
    private fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        val f = archivo(c)
        if (!f.exists()) return
        _entradas.value = try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Entrada(
                    o.getLong("id"), o.getString("titulo"), o.getString("sitio"),
                    o.getLong("fecha"), Uri.parse(o.getString("uri")), o.getString("mime"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun guardar(c: Context, lista: List<Entrada>) {
        _entradas.value = lista
        val arr = JSONArray()
        lista.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("titulo", it.titulo).put("sitio", it.sitio)
                    .put("fecha", it.fecha).put("uri", it.uri.toString()).put("mime", it.mime)
            )
        }
        // Escritura segura: primero a un temporal y luego se reemplaza.
        val tmp = File(c.filesDir, "historial.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(archivo(c))
    }

    fun agregar(c: Context, guardados: List<Guardado>, enlace: String) {
        cargar(c)
        val ahora = System.currentTimeMillis()
        val nuevas = guardados.mapIndexed { i, g ->
            Entrada(ahora + i, tituloDe(g.nombre), sitioDe(enlace), ahora, g.uri, g.mime)
        }
        guardar(c, (nuevas.reversed() + _entradas.value).take(MAXIMO))
    }

    /** Recarga y quita las entradas cuyo archivo ya no existe (p. ej. se borró desde la galería). */
    fun revisar(c: Context) {
        cargar(c)
        val actual = _entradas.value
        val vigentes = actual.filter { existe(c, it.uri) }
        if (vigentes.size != actual.size) guardar(c, vigentes) else _entradas.value = actual
    }

    fun quitar(c: Context, e: Entrada) {
        cargar(c)
        guardar(c, _entradas.value.filter { it.id != e.id })
    }

    fun borrarTodo(c: Context) {
        cargar(c)
        guardar(c, emptyList())
    }

    private fun existe(c: Context, uri: Uri): Boolean = try {
        c.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)
            ?.use { it.moveToFirst() } ?: false
    } catch (e: Exception) {
        false
    }

    /** "Mi video [abc123].mp4" → "Mi video" */
    fun tituloDe(nombre: String): String =
        nombre.substringBeforeLast('.').replace(Regex("\\s*\\[[^\\]]+\\]$"), "").trim().ifBlank { nombre }

    fun sitioDe(enlace: String): String {
        val host = try { Uri.parse(enlace).host?.lowercase() } catch (e: Exception) { null } ?: return "Web"
        fun es(vararg d: String) = d.any { host == it || host.endsWith(".$it") }
        return when {
            es("tiktok.com") -> "TikTok"
            es("x.com", "twitter.com") -> "X"
            es("instagram.com", "instagr.am") -> "Instagram"
            es("facebook.com", "fb.watch", "fb.com") -> "Facebook"
            es("youtube.com", "youtu.be") -> "YouTube"
            else -> host.removePrefix("www.").removePrefix("m.")
        }
    }
}

/** Abre un archivo con la app que el usuario tenga para eso (galería, reproductor…). */
fun abrirArchivo(c: Context, uri: Uri, mime: String): Boolean = try {
    c.startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    )
    true
} catch (e: Exception) {
    false
}

/** Abre el menú Compartir de Android (WhatsApp, Telegram, correo…). */
fun compartirArchivo(c: Context, uri: Uri, mime: String): Boolean = try {
    val enviar = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // Adjuntar el archivo así deja que el menú (y la app elegida) lean su nombre y miniatura.
    enviar.clipData = android.content.ClipData.newUri(c.contentResolver, "Reel", uri)
    c.startActivity(Intent.createChooser(enviar, "Compartir con…"))
    true
} catch (e: Exception) {
    false
}
