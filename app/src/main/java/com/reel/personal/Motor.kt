package com.reel.personal

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

enum class Formato { MP4, AUDIO }

/** Un archivo ya guardado en el celular. */
data class Guardado(val nombre: String, val uri: Uri, val mime: String)

sealed interface EstadoMotor {
    data object Preparando : EstadoMotor
    data object Listo : EstadoMotor
    data class Roto(val detalle: String) : EstadoMotor
}

sealed interface EstadoDescarga {
    data object Reposo : EstadoDescarga
    /** porcentaje < 0 significa "todavía no se sabe". */
    data class EnCurso(val porcentaje: Float, val etapa: String) : EstadoDescarga
    data class Terminada(val archivos: List<Guardado>, val formato: Formato, val aviso: String? = null) : EstadoDescarga
    data class Fallida(val mensaje: String, val detalle: String) : EstadoDescarga
}

sealed interface EstadoActualizacion {
    data object Reposo : EstadoActualizacion
    data object Trabajando : EstadoActualizacion
    data class Hecho(val mensaje: String) : EstadoActualizacion
    data class Error(val mensaje: String) : EstadoActualizacion
}

/**
 * Motor de descarga: ejecuta yt-dlp dentro del propio celular. Sin FFmpeg: video y audio
 * se unen o separan con MediaMuxer (ver Medios.kt).
 * El celular se conecta directamente a la plataforma; no hay servidores intermedios.
 */
object Motor {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var app: Context

    private val _estado = MutableStateFlow<EstadoMotor>(EstadoMotor.Preparando)
    val estado: StateFlow<EstadoMotor> = _estado

    private val _descarga = MutableStateFlow<EstadoDescarga>(EstadoDescarga.Reposo)
    val descarga: StateFlow<EstadoDescarga> = _descarga

    private val _version = MutableStateFlow<String?>(null)
    val version: StateFlow<String?> = _version

    private val _actualizacion = MutableStateFlow<EstadoActualizacion>(EstadoActualizacion.Reposo)
    val actualizacion: StateFlow<EstadoActualizacion> = _actualizacion

    @Volatile
    private var idProceso: String? = null

    fun iniciar(contexto: Context) {
        app = contexto.applicationContext
        ambito.launch {
            try {
                limpiarTemporales()
                limpiarRestosDelMotor()
                YoutubeDL.getInstance().init(app)
                // Python trae una biblioteca de QuickJS para compilar programas (6 MB) que nunca
                // se usa al ejecutar. Se borra tras descomprimir; no vuelve a aparecer salvo que
                // el motor se descomprima de nuevo (nueva versión de la librería).
                File(app.noBackupFilesDir, YoutubeDL.baseName + "/packages/python/usr/lib/quickjs/libquickjs.a").delete()
                _estado.value = EstadoMotor.Listo
                _version.value = leerVersion()
            } catch (e: Exception) {
                _estado.value = EstadoMotor.Roto(e.message ?: e.toString())
            }
        }
    }

    /** Pregunta a yt-dlp su versión. También sirve como prueba de que funciona. */
    fun leerVersion(): String? = try {
        val r = YoutubeDL.getInstance().execute(YoutubeDLRequest(emptyList()).addOption("--version"))
        r.out.trim().lines().lastOrNull()?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }

    fun descargar(enlace: String, formato: Formato) {
        if (_descarga.value is EstadoDescarga.EnCurso) return
        if (_estado.value != EstadoMotor.Listo) return
        _descarga.value = EstadoDescarga.EnCurso(-1f, "Obteniendo información…")
        Avisos.quitarResultado(app)
        // Servicio en primer plano: la descarga sigue aunque salgas de la app.
        try {
            app.startForegroundService(Intent(app, DescargaServicio::class.java))
        } catch (_: Exception) {
            // Si no se puede, la descarga continúa igual mientras la app esté abierta.
        }
        ambito.launch { ejecutarDescarga(enlace, formato) }
    }

    fun cancelar() {
        idProceso?.let { YoutubeDL.getInstance().destroyProcessById(it) }
    }

    fun volverAReposo() {
        if (_descarga.value !is EstadoDescarga.EnCurso) _descarga.value = EstadoDescarga.Reposo
    }

    private fun ejecutarDescarga(enlace: String, formato: Formato) {
        val id = "reel-" + System.nanoTime()
        val carpeta = File(app.cacheDir, "descargas/$id").apply { mkdirs() }
        var cookiesTemporal: File? = null
        idProceso = id
        try {
            val p = YoutubeDLRequest(enlace)
                .addOption("--no-playlist")
                .addOption("--no-mtime")
                .addOption("--newline")
                .addOption("--windows-filenames")
                .addOption("-o", carpeta.absolutePath + "/%(title).50s [%(id)s].%(ext)s")

            when (formato) {
                // 1º un MP4 que ya trae video y audio juntos (TikTok, X, Facebook e Instagram lo dan).
                // 2º si solo hay pistas separadas, se bajan ambas y Reel las une con MediaMuxer.
                // Preferir H.264 + AAC: es lo que reproduce cualquier aparato.
                Formato.MP4 -> p.addOption("-f", "b[ext=mp4]/bv*[ext=mp4]+ba[ext=m4a]/b")
                    .addOption("-S", "vcodec:h264,res,acodec:aac")
                // Audio M4A original, sin convertir. Si el sitio no da el audio aparte,
                // se baja el MP4 más liviano y se le saca la pista de audio.
                Formato.AUDIO -> p.addOption("-f", "ba[ext=m4a]/b[ext=mp4]/ba/b")
                    .addOption("-S", "abr,res:480")
            }

            // Las cookies de Instagram solo se usan con enlaces de Instagram.
            // Se descifran a un archivo temporal privado que se destruye al terminar.
            if (esInstagram(enlace)) {
                Boveda.leer(app)?.let { texto ->
                    val temporal = File(app.cacheDir, "c-$id.txt").also { it.writeText(texto) }
                    cookiesTemporal = temporal
                    p.addOption("--cookies", temporal.absolutePath)
                }
            }

            YoutubeDL.getInstance().execute(p, id) { progreso, _, linea ->
                _descarga.value = EstadoDescarga.EnCurso(progreso, etapaDe(linea, progreso))
            }

            val archivos = carpeta.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                ?.sortedBy { it.name }
                .orEmpty()
            if (archivos.isEmpty()) {
                _descarga.value = EstadoDescarga.Fallida(
                    "No se encontró ningún video en ese enlace.", "yt-dlp terminó sin generar archivos."
                )
                return
            }
            val (finales, aviso) = when (formato) {
                Formato.MP4 -> prepararVideo(archivos, carpeta)
                Formato.AUDIO -> prepararAudio(archivos, carpeta)
            }
            _descarga.value = EstadoDescarga.EnCurso(-1f, "Guardando…")
            val guardados = finales.map { Galeria.guardar(app, it) }
            try {
                Historial.agregar(app, guardados, enlace)
            } catch (_: Exception) {
                // Un fallo del historial nunca debe arruinar una descarga ya guardada.
            }
            _descarga.value = EstadoDescarga.Terminada(guardados, formato, aviso)
        } catch (e: SinAudio) {
            _descarga.value = EstadoDescarga.Fallida("Ese video no tiene audio.", "El archivo descargado no contiene pista de audio.")
        } catch (e: YoutubeDL.CanceledException) {
            _descarga.value = EstadoDescarga.Reposo
        } catch (e: Exception) {
            val detalle = e.message ?: e.toString()
            _descarga.value = EstadoDescarga.Fallida(explicar(detalle, enlace), resumir(detalle))
        } finally {
            idProceso = null
            cookiesTemporal?.let { destruir(it) }
            carpeta.deleteRecursively()
        }
    }

    fun actualizar() {
        if (_actualizacion.value is EstadoActualizacion.Trabajando) return
        if (_descarga.value is EstadoDescarga.EnCurso) {
            _actualizacion.value = EstadoActualizacion.Error("Espera a que termine la descarga en curso.")
            return
        }
        if (_estado.value != EstadoMotor.Listo) return
        _actualizacion.value = EstadoActualizacion.Trabajando
        ambito.launch {
            _actualizacion.value = try {
                val r = Actualizador.actualizar(app)
                _version.value = leerVersion()
                EstadoActualizacion.Hecho(r)
            } catch (e: Exception) {
                EstadoActualizacion.Error(e.message ?: "No se pudo actualizar.")
            }
        }
    }

    // ─── Aviso de versión nueva del motor ───
    private const val SIETE_DIAS = 7L * 24 * 60 * 60 * 1000
    private val _nuevaVersion = MutableStateFlow<String?>(null)
    /** Versión nueva disponible (para preguntar si se actualiza), o null. */
    val nuevaVersion: StateFlow<String?> = _nuevaVersion

    /**
     * Se llama al abrir la app. Si pasaron más de 7 días desde la última revisión, pregunta al
     * GitHub oficial de yt-dlp si hay versión nueva. NUNCA instala: solo avisa, y tú decides.
     * Sin tareas en segundo plano: si no hay conexión, se intenta la próxima vez que abras Reel.
     */
    fun revisarSiToca() {
        if (!::app.isInitialized) return
        ambito.launch {
            if (estado.first { it != EstadoMotor.Preparando } != EstadoMotor.Listo) return@launch
            val prefs = app.getSharedPreferences("motor", Context.MODE_PRIVATE)
            val ahora = System.currentTimeMillis()
            if (ahora - prefs.getLong("ultima_revision", 0L) < SIETE_DIAS) return@launch
            try {
                val ultima = Actualizador.ultimaVersion()
                prefs.edit().putLong("ultima_revision", ahora).apply()
                val instalada = _version.value ?: leerVersion() ?: return@launch
                if (Actualizador.compararVersiones(ultima, instalada) > 0) _nuevaVersion.value = ultima
            } catch (_: Exception) {
                // Sin conexión o GitHub no respondió: se revisará la próxima vez.
            }
        }
    }

    fun descartarAviso() {
        _nuevaVersion.value = null
    }

    fun esInstagram(enlace: String): Boolean {
        val host = try { Uri.parse(enlace).host?.lowercase() } catch (e: Exception) { null } ?: return false
        return host == "instagram.com" || host.endsWith(".instagram.com") || host == "instagr.am"
    }

    private fun etapaDe(@Suppress("UNUSED_PARAMETER") linea: String, progreso: Float): String =
        if (progreso >= 0f) "Descargando…" else "Obteniendo información…"

    private class SinAudio : Exception()

    /** "Título [id].f123.mp4" → "Título [id]" */
    private fun nombreBase(f: File): String = f.nameWithoutExtension.replace(Regex("\\.f[^.\\s]+$"), "")

    /**
     * Video: si yt-dlp bajó video y audio por separado (pasa cuando el sitio no ofrece
     * un MP4 completo), se unen con MediaMuxer. Si no se pueden unir, se guardan ambos.
     */
    private fun prepararVideo(archivos: List<File>, carpeta: File): Pair<List<File>, String?> {
        if (archivos.size < 2) return archivos to null
        val conPistas = archivos.map { it to Medios.pistas(it) }
        val video = conPistas.firstOrNull { it.second.video >= 0 }?.first
        val audio = conPistas.firstOrNull { it.first != video && it.second.audio >= 0 }?.first
        if (video == null || audio == null) return archivos to null
        _descarga.value = EstadoDescarga.EnCurso(-1f, "Uniendo video y audio…")
        val salida = File(carpeta, "unido/" + nombreBase(video) + ".mp4").apply { parentFile?.mkdirs() }
        return if (Medios.unir(video, audio, salida)) {
            listOf(salida) to null
        } else {
            listOf(video, audio) to "No se pudieron unir: se guardaron el video y el audio por separado."
        }
    }

    /**
     * Audio: se guarda el M4A original. Si lo que bajó es un MP4 completo, se le saca la
     * pista de audio. Los M4A de Instagram/Facebook vienen en formato DASH, que algunos
     * reproductores no abren, así que también se reescriben como M4A estándar (sin recodificar).
     */
    private fun prepararAudio(archivos: List<File>, carpeta: File): Pair<List<File>, String?> {
        val f = archivos.first()
        val ext = f.extension.lowercase()
        if (ext !in setOf("m4a", "mp4", "m4v", "mov")) return listOf(f) to null // mp3, opus…: tal cual
        _descarga.value = EstadoDescarga.EnCurso(-1f, "Extrayendo el audio…")
        val salida = File(carpeta, "audio/" + nombreBase(f) + ".m4a").apply { parentFile?.mkdirs() }
        return when {
            Medios.extraerAudio(f, salida) -> listOf(salida) to null
            ext == "m4a" -> listOf(f) to null
            else -> throw SinAudio()
        }
    }

    /**
     * Borra lo que ya no se usa: la copia descomprimida de FFmpeg (versiones anteriores de Reel
     * la tenían, ~100 MB) y restos de actualizaciones del motor interrumpidas.
     */
    private fun limpiarRestosDelMotor() {
        val base = File(app.noBackupFilesDir, YoutubeDL.baseName)
        File(base, "packages/ffmpeg").deleteRecursively()
        File(base, "packages/aria2c").deleteRecursively()
        val ytdlp = File(base, YoutubeDL.ytdlpDirName)
        File(ytdlp, "anterior.bak").delete()
        File(ytdlp, "nuevo.tmp").delete()
    }

    /** Traduce los errores técnicos de yt-dlp a algo entendible. */
    private fun explicar(detalle: String, enlace: String): String {
        val d = detalle.lowercase()
        return when {
            "unsupported url" in d -> "Ese enlace no es compatible."
            "is not a valid url" in d -> "Eso no parece un enlace válido."
            "login required" in d || "log in" in d || "rate-limit" in d || "cookies" in d ||
                "requested content is not available" in d || "empty media response" in d ->
                if (esInstagram(enlace) && !Boveda.existe(app))
                    "Instagram pide iniciar sesión para este contenido. Puedes hacerlo en Ajustes."
                else if (esInstagram(enlace))
                    "Instagram rechazó la petición. Puede que la sesión haya caducado: cierra sesión y vuelve a entrar en Ajustes."
                else "Este sitio pide iniciar sesión para ver ese contenido."
            "private" in d -> "Ese contenido es privado."
            "no video" in d || "there is no video" in d -> "Ese enlace no contiene ningún video."
            "name resolution" in d || "failed to resolve" in d || "getaddrinfo" in d ||
                "timed out" in d || "network is unreachable" in d ||
                "connection refused" in d || "connection reset" in d || "connection aborted" in d ->
                "No se pudo conectar. Revisa tu conexión a Internet."
            "http error 404" in d || "http error 410" in d || "not found" in d || "no longer available" in d ||
                "has been removed" in d || "does not exist" in d ->
                "Ese video ya no existe o no es público."
            "http error 403" in d || "http error 401" in d || "blocked" in d ->
                "El sitio rechazó la descarga. Prueba «Actualizar motor» en Ajustes o inténtalo más tarde."
            "http error 5" in d -> "El sitio respondió con un error. Inténtalo más tarde."
            "no space left" in d -> "No queda espacio en el celular."
            else -> "No se pudo descargar. Si el sitio cambió algo, prueba «Actualizar motor» en Ajustes."
        }
    }

    private fun resumir(detalle: String): String {
        val errores = detalle.lines().filter { it.startsWith("ERROR") }
        return (if (errores.isNotEmpty()) errores.joinToString("\n") else detalle.trim()).take(600)
    }

    /** Sobrescribe y borra un archivo sensible. */
    private fun destruir(f: File) {
        try {
            if (f.exists()) f.writeBytes(ByteArray(f.length().toInt().coerceAtMost(1 shl 20)))
        } catch (_: Exception) {
        }
        f.delete()
    }

    /** Por si la app se cerró a mitad de una descarga: no dejar restos. */
    private fun limpiarTemporales() {
        app.cacheDir.listFiles()?.filter { it.name.startsWith("c-") }?.forEach { destruir(it) }
        File(app.cacheDir, "descargas").deleteRecursively()
    }
}
