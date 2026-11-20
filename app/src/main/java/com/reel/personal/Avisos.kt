package com.reel.personal

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/**
 * Notificaciones de Reel: progreso mientras descarga y aviso al terminar.
 * Solo muestran el nombre del archivo; nunca el enlace ni datos de la cuenta.
 */
object Avisos {
    const val ID_PROGRESO = 1
    private const val ID_RESULTADO = 2
    private const val CANAL_PROGRESO = "progreso"
    private const val CANAL_RESULTADO = "resultado"

    fun crearCanales(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL_PROGRESO, "Descarga en curso", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Muestra el progreso mientras Reel descarga."
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CANAL_RESULTADO, "Descargas terminadas", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Avisa cuando una descarga termina o falla."
            }
        )
    }

    /** En Android 13+ hace falta el permiso; si no se dio, simplemente no se muestran. */
    fun permitidas(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun abrirApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0,
        Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun progreso(c: Context, estado: EstadoDescarga): Notification {
        val en = estado as? EstadoDescarga.EnCurso
        val cancelar = PendingIntent.getService(
            c, 1,
            Intent(c, DescargaServicio::class.java).setAction(DescargaServicio.ACCION_CANCELAR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(c, CANAL_PROGRESO)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(en?.etapa ?: "Preparando…")
            .setContentText(if (en != null && en.porcentaje >= 0f) "${en.porcentaje.toInt()} %" else "Reel está descargando")
            .setProgress(100, en?.porcentaje?.toInt()?.coerceIn(0, 100) ?: 0, en == null || en.porcentaje < 0f)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(abrirApp(c))
            .addAction(Notification.Action.Builder(null, "Cancelar", cancelar).build())
            .build()
    }

    fun resultado(c: Context, estado: EstadoDescarga) {
        if (!permitidas(c)) return
        val b = Notification.Builder(c, CANAL_RESULTADO)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setAutoCancel(true)
        when (estado) {
            is EstadoDescarga.Terminada -> {
                val a = estado.archivos.firstOrNull() ?: return
                // Tocarla abre el archivo con el reproductor del celular.
                val ver = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(a.uri, a.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                b.setContentTitle("Listo")
                    .setContentText(a.nombre)
                    .setContentIntent(
                        PendingIntent.getActivity(
                            c, 2, ver, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        )
                    )
            }
            is EstadoDescarga.Fallida -> b.setContentTitle("No se pudo descargar")
                .setContentText(estado.mensaje)
                .setStyle(Notification.BigTextStyle().bigText(estado.mensaje))
                .setContentIntent(abrirApp(c))
            else -> return
        }
        c.getSystemService(NotificationManager::class.java).notify(ID_RESULTADO, b.build())
    }

    fun quitarResultado(c: Context) {
        c.getSystemService(NotificationManager::class.java).cancel(ID_RESULTADO)
    }
}
