package com.reel.personal

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * Actualiza yt-dlp ÚNICAMENTE desde su repositorio oficial en GitHub
 * (github.com/yt-dlp/yt-dlp) y comprueba la huella SHA-256 que publica el propio proyecto.
 * Si algo no cuadra, se conserva la versión anterior.
 */
object Actualizador {
    private const val API = "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"
    private const val PREFIJO_DESCARGA = "https://github.com/yt-dlp/yt-dlp/releases/download/"
    private const val BINARIO = "yt-dlp"
    private const val SUMAS = "SHA2-256SUMS"
    private const val MAX_BYTES = 40L * 1024 * 1024

    /**
     * Solo pregunta al GitHub oficial cuál es la última versión publicada. No descarga ni instala nada.
     * Lanza excepción si no hay conexión.
     */
    fun ultimaVersion(): String = JSONObject(String(bajar(API, 2L * 1024 * 1024))).getString("tag_name")

    /** Las versiones de yt-dlp son fechas: "2026.10.26" o "2026.10.26.1". >0 si a es más nueva que b. */
    fun compararVersiones(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d
        }
        return 0
    }

    /** Devuelve un mensaje para mostrar. Lanza excepción con mensaje legible si falla. */
    fun actualizar(contexto: Context): String {
        val prefs = contexto.getSharedPreferences("motor", Context.MODE_PRIVATE)

        val json = try {
            JSONObject(String(bajar(API, 2L * 1024 * 1024)))
        } catch (e: SecurityException) {
            throw e
        } catch (e: Exception) {
            throw Exception("No se pudo consultar GitHub. Revisa tu conexión.")
        }
        val etiqueta = json.getString("tag_name")
        val instalada = Motor.leerVersion() ?: prefs.getString("etiqueta", null)
        if (instalada != null && compararVersiones(etiqueta, instalada) <= 0)
            return "Ya tienes la última versión ($instalada)."

        var urlBinario: String? = null
        var urlSumas: String? = null
        val adjuntos = json.getJSONArray("assets")
        for (i in 0 until adjuntos.length()) {
            val a = adjuntos.getJSONObject(i)
            when (a.getString("name")) {
                BINARIO -> urlBinario = a.getString("browser_download_url")
                SUMAS -> urlSumas = a.getString("browser_download_url")
            }
        }
        if (urlBinario == null || urlSumas == null) throw Exception("La publicación de yt-dlp no tiene los archivos esperados.")
        // Los enlaces deben apuntar al repositorio oficial, no a otro sitio.
        if (!urlBinario.startsWith(PREFIJO_DESCARGA) || !urlSumas.startsWith(PREFIJO_DESCARGA))
            throw SecurityException("GitHub devolvió un enlace que no es del repositorio oficial. Actualización cancelada.")

        val sumas = String(bajar(urlSumas, 1024 * 1024))
        val esperado = sumas.lines()
            .map { it.trim().split(Regex("\\s+")) }
            .firstOrNull { it.size == 2 && it[1].removePrefix("*") == BINARIO }
            ?.get(0)?.lowercase()
            ?: throw SecurityException("No se encontró la huella SHA-256 de yt-dlp. Actualización cancelada.")

        val nuevo = bajar(urlBinario, MAX_BYTES)
        val obtenido = MessageDigest.getInstance("SHA-256").digest(nuevo).joinToString("") { "%02x".format(it) }
        if (obtenido != esperado)
            throw SecurityException("La huella SHA-256 no coincide: el archivo descargado no es el original. Actualización cancelada.")

        // Instalar, conservando la versión anterior por si la nueva no arranca.
        val carpeta = File(File(contexto.noBackupFilesDir, YoutubeDL.baseName), YoutubeDL.ytdlpDirName)
        carpeta.mkdirs()
        val actual = File(carpeta, YoutubeDL.ytdlpBin)
        val respaldo = File(carpeta, "anterior.bak")
        val temporal = File(carpeta, "nuevo.tmp")
        temporal.writeBytes(nuevo)
        respaldo.delete()
        if (actual.exists() && !actual.renameTo(respaldo)) throw Exception("No se pudo reemplazar el motor.")
        if (!temporal.renameTo(actual)) {
            respaldo.renameTo(actual)
            throw Exception("No se pudo instalar el motor nuevo.")
        }
        if (Motor.leerVersion() == null) {
            actual.delete()
            respaldo.renameTo(actual)
            throw Exception("La versión nueva no arrancó; se restauró la anterior.")
        }
        respaldo.delete()
        prefs.edit().putString("etiqueta", etiqueta).apply()
        return "Motor actualizado a $etiqueta (huella verificada)."
    }

    /** Solo se permite hablar con GitHub, siempre por HTTPS, incluso al seguir redirecciones. */
    private fun hostPermitido(host: String): Boolean =
        host == "api.github.com" || host == "github.com" || host.endsWith(".githubusercontent.com")

    private fun bajar(direccion: String, maximo: Long): ByteArray {
        var url = URL(direccion)
        repeat(6) {
            if (url.protocol != "https" || !hostPermitido(url.host.lowercase()))
                throw SecurityException("Se intentó conectar a un sitio que no es GitHub (${url.host}). Actualización cancelada.")
            val c = url.openConnection() as HttpsURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
            c.setRequestProperty("User-Agent", "Reel")
            try {
                when (val codigo = c.responseCode) {
                    200 -> return c.inputStream.use { leerLimitado(it, maximo) }
                    301, 302, 303, 307, 308 -> {
                        val destino = c.getHeaderField("Location") ?: throw Exception("Redirección sin destino.")
                        url = URL(url, destino)
                    }
                    403, 429 -> throw Exception("GitHub limitó las consultas por ahora. Inténtalo en unos minutos.")
                    else -> throw Exception("GitHub respondió con el código $codigo.")
                }
            } finally {
                c.disconnect()
            }
        }
        throw Exception("Demasiadas redirecciones.")
    }

    private fun leerLimitado(entrada: InputStream, maximo: Long): ByteArray {
        val salida = java.io.ByteArrayOutputStream()
        val bloque = ByteArray(1 shl 16)
        var total = 0L
        while (true) {
            val n = entrada.read(bloque)
            if (n < 0) break
            total += n
            if (total > maximo) throw SecurityException("El archivo es más grande de lo esperado. Actualización cancelada.")
            salida.write(bloque, 0, n)
        }
        return salida.toByteArray()
    }
}
