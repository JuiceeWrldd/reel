package com.reel.personal

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Une o separa pistas de video y audio usando solo lo que trae Android
 * (MediaExtractor + MediaMuxer). No recodifica: copia los datos tal cual,
 * así que es rápido y no pierde calidad. Sustituye a FFmpeg.
 */
object Medios {
    /** Índice de la primera pista de video y de audio de un archivo (-1 si no hay). */
    data class Pistas(val video: Int, val audio: Int)

    fun pistas(f: File): Pistas {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(f.absolutePath)
            var v = -1
            var a = -1
            for (i in 0 until ex.trackCount) {
                val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (v < 0 && mime.startsWith("video/")) v = i
                if (a < 0 && mime.startsWith("audio/")) a = i
            }
            Pistas(v, a)
        } catch (e: Exception) {
            Pistas(-1, -1)
        } finally {
            ex.release()
        }
    }

    /** Une un archivo de solo video y otro de solo audio en un MP4. Devuelve true si salió bien. */
    fun unir(video: File, audio: File, salida: File): Boolean {
        val pv = pistas(video).video
        val pa = pistas(audio).audio
        if (pv < 0 || pa < 0) return false
        return copiar(listOf(video to pv, audio to pa), salida)
    }

    /** Saca la pista de audio (AAC) a un archivo .m4a estándar. Devuelve true si salió bien. */
    fun extraerAudio(entrada: File, salida: File): Boolean {
        val pa = pistas(entrada).audio
        if (pa < 0) return false
        return copiar(listOf(entrada to pa), salida)
    }

    /** Copia las pistas indicadas a un MP4 nuevo, intercalándolas por tiempo. */
    private fun copiar(fuentes: List<Pair<File, Int>>, salida: File): Boolean {
        val extractores = ArrayList<MediaExtractor>()
        var muxer: MediaMuxer? = null
        var ok = false
        try {
            for ((archivo, pista) in fuentes) {
                extractores += MediaExtractor().apply {
                    setDataSource(archivo.absolutePath)
                    selectTrack(pista)
                }
            }
            val m = MediaMuxer(salida.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            var tamBuffer = 4 shl 20
            val destinos = IntArray(fuentes.size)
            fuentes.forEachIndexed { i, (_, pista) ->
                val formato = extractores[i].getTrackFormat(pista)
                if (formato.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") &&
                    formato.containsKey(MediaFormat.KEY_ROTATION)
                ) {
                    m.setOrientationHint(formato.getInteger(MediaFormat.KEY_ROTATION))
                }
                if (formato.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    tamBuffer = maxOf(tamBuffer, formato.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                }
                destinos[i] = m.addTrack(formato)
            }
            val buffer = ByteBuffer.allocate(tamBuffer)
            val info = MediaCodec.BufferInfo()
            // Una pista se acaba cuando ya no tiene muestras (no cuando el tiempo es negativo:
            // el audio AAC suele empezar unos milisegundos antes de cero).
            val activos = BooleanArray(fuentes.size) { extractores[it].sampleTrackIndex >= 0 }
            // Si alguna pista empieza antes de cero, se corre todo hacia adelante: MP4 no admite tiempos negativos.
            val desfase = -minOf(0L, extractores.filterIndexed { i, _ -> activos[i] }.minOfOrNull { it.sampleTime } ?: 0L)
            var muestras = 0
            m.start()
            while (true) {
                // Escribir siempre la muestra más temprana: así video y audio quedan intercalados.
                var elegido = -1
                var menor = Long.MAX_VALUE
                for (i in extractores.indices) {
                    if (!activos[i]) continue
                    if (extractores[i].sampleTrackIndex < 0) {
                        activos[i] = false
                        continue
                    }
                    val t = extractores[i].sampleTime
                    if (t < menor) {
                        menor = t
                        elegido = i
                    }
                }
                if (elegido < 0) break
                val ex = extractores[elegido]
                val tam = ex.readSampleData(buffer, 0)
                if (tam < 0) {
                    activos[elegido] = false
                    continue
                }
                info.set(
                    0, tam, ex.sampleTime + desfase,
                    if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0,
                )
                m.writeSampleData(destinos[elegido], buffer, info)
                muestras++
                ex.advance()
            }
            if (muestras > 0) {
                m.stop()
                ok = true
            }
        } catch (e: Exception) {
            ok = false
        } finally {
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            extractores.forEach { it.release() }
            if (!ok) salida.delete()
        }
        return ok
    }
}
