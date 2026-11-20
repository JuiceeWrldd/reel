package com.reel.personal

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * Guarda los archivos terminados usando el sistema de medios de Android (MediaStore).
 * Así no hace falta pedir permiso de almacenamiento:
 *  - Videos  -> Galería, álbum "Reel"  (carpeta Movies/Reel)
 *  - Audios  -> Descargas/Reel         (carpeta Download/Reel)
 */
object Galeria {
    fun guardar(contexto: Context, archivo: File): Guardado {
        val ext = archivo.extension.lowercase()
        val esAudio = ext in setOf("mp3", "m4a", "opus", "ogg", "aac", "wav", "flac")
        val mime = when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "opus", "ogg" -> "audio/ogg"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> if (esAudio) "audio/*" else "application/octet-stream"
        }
        val esVideo = mime.startsWith("video/")

        val coleccion = if (esVideo)
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val carpeta = (if (esVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_DOWNLOADS) + "/Reel"

        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, archivo.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, carpeta)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val cr = contexto.contentResolver
        val uri = cr.insert(coleccion, valores) ?: error("No se pudo crear el archivo en el almacenamiento.")
        try {
            cr.openOutputStream(uri)!!.use { salida ->
                archivo.inputStream().use { it.copyTo(salida, 1 shl 16) }
            }
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            cr.delete(uri, null, null)
            throw e
        }
        return Guardado(archivo.name, uri, mime)
    }
}
