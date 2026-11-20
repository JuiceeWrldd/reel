package com.reel.personal

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano: mantiene viva la app mientras descarga, aunque salgas de ella,
 * y muestra la notificación de progreso. La descarga en sí la hace Motor; este servicio solo
 * la acompaña y se apaga solo al terminar.
 */
class DescargaServicio : Service() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var vigilancia: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACCION_CANCELAR) {
            Motor.cancelar()
            return START_NOT_STICKY
        }
        Avisos.crearCanales(this)
        try {
            startForeground(
                Avisos.ID_PROGRESO,
                Avisos.progreso(this, Motor.descarga.value),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } catch (e: Exception) {
            // Si Android no deja iniciarlo, la descarga sigue igual mientras la app esté abierta.
            stopSelf()
            return START_NOT_STICKY
        }
        if (vigilancia == null) vigilancia = ambito.launch { vigilar() }
        return START_NOT_STICKY
    }

    private suspend fun vigilar() {
        val nm = getSystemService(NotificationManager::class.java)
        var ultimaVez = 0L
        Motor.descarga.collect { estado ->
            if (estado is EstadoDescarga.EnCurso) {
                // No más de 2 actualizaciones por segundo: Android ignora las demás.
                val ahora = System.currentTimeMillis()
                if (ahora - ultimaVez >= 500 && Avisos.permitidas(this)) {
                    ultimaVez = ahora
                    nm.notify(Avisos.ID_PROGRESO, Avisos.progreso(this, estado))
                }
            } else {
                terminar(estado)
            }
        }
    }

    private fun terminar(estado: EstadoDescarga) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        Avisos.resultado(this, estado)
        vigilancia?.cancel()
        vigilancia = null
        stopSelf()
    }

    /** Android limita el tiempo de este tipo de servicio; si se agota, se cancela la descarga. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Motor.cancelar()
        stopSelf()
    }

    override fun onDestroy() {
        ambito.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACCION_CANCELAR = "com.reel.personal.CANCELAR"
    }
}
