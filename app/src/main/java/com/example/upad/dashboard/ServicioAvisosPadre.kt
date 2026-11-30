package com.example.upad.dashboard

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.upad.MainActivity
import com.example.upad.R
import com.example.upad.data.AvisoPadre
import com.example.upad.data.LocalDataManager

/**
 * Consulta los avisos del padre (GET /api/v1/notificaciones) cada 15 s y los muestra como notificaciones del sistema,
 * también con la app cerrada o el teléfono bloqueado: así el aviso de que el hijo salió de la zona segura llega a
 * tiempo. Es un servicio en primer plano (Android muestra una notificación fija, que el padre puede silenciar en su
 * canal «Servicio de avisos»). Se detiene solo al cerrar sesión. Sin Firebase no hay notificaciones push: esto es una
 * consulta periódica, no un empuje del servidor.
 */
class ServicioAvisosPadre : Service() {

    @Volatile private var activo = false
    private var hilo: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        crearCanales(this)
        try {
            val notificacion = construirNotificacionFija()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(ID_NOTIFICACION_FIJA, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(ID_NOTIFICACION_FIJA, notificacion)
            }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo pasar a primer plano: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!LocalDataManager.isLoggedIn()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (hilo == null) {
            activo = true
            hilo = kotlin.concurrent.thread(isDaemon = true, name = "upad-avisos-padre") { bucle() }
        }
        return START_STICKY
    }

    private fun bucle() {
        val ldm = LocalDataManager
        while (activo) {
            if (!ldm.isLoggedIn()) {
                // Sesión cerrada (o vencida): el servicio ya no hace falta
                activo = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                break
            }
            consultarUnaVez(ldm)
            try {
                // Cada 15 s: el aviso de salida de la zona segura llega en unos 25 s como máximo
                Thread.sleep(INTERVALO_MS)
            } catch (e: InterruptedException) {
                break
            }
        }
    }

    private fun consultarUnaVez(ldm: LocalDataManager) {
        val userId = ldm.getCurrentUserId()
        if (userId == LocalDataManager.SIN_SESION) return
        // Marca guardada en el teléfono: avisos ya notificados (sobrevive a cerrar la app)
        val marca = ldm.getUltimoAvisoNotificado(userId)
        val avisos = ldm.obtenerAvisos(if (marca > 0L) ldm.fechaIso(marca) else null)
        if (avisos == null) {
            Log.w(TAG, "No se pudieron consultar los avisos")
            return
        }
        val maxima = avisos.maxOfOrNull { it.creadoEnMs } ?: 0L
        if (marca == 0L) {
            // Primera vez en este teléfono: no se notifica el historial, solo lo posterior
            ldm.setUltimoAvisoNotificado(userId, maxOf(maxima, 1L))
            return
        }
        val nuevos = avisos.filter { !it.leida && it.creadoEnMs > marca }.sortedBy { it.creadoEnMs }
        if (nuevos.isEmpty()) {
            if (maxima > marca) ldm.setUltimoAvisoNotificado(userId, maxima)
            return
        }
        // Sin permiso de notificaciones no se pierde nada: la marca no avanza y se notifican al concederlo
        if (!puedeNotificar(this)) {
            Log.w(TAG, "Hay ${nuevos.size} avisos nuevos pero falta el permiso de notificaciones")
            return
        }
        nuevos.forEach { mostrarAviso(this, it) }
        ldm.setUltimoAvisoNotificado(userId, maxOf(maxima, nuevos.last().creadoEnMs))
    }

    override fun onDestroy() {
        activo = false
        hilo?.interrupt()
        hilo = null
        super.onDestroy()
    }

    private fun construirNotificacionFija(): Notification {
        return NotificationCompat.Builder(this, CANAL_SERVICIO)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(getString(R.string.avisos_servicio_titulo))
            .setContentText(getString(R.string.avisos_servicio_texto))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(abrirApp(this, false))
            .build()
    }

    companion object {
        private const val TAG = "ServicioAvisosPadre"
        const val CANAL_SERVICIO = "upad_avisos_servicio"
        /** Canal de las alertas de seguridad (salida y regreso de la zona segura): importancia alta. */
        const val CANAL_SEGURIDAD = "upad_seguridad"
        private const val ID_NOTIFICACION_FIJA = 7102
        private const val INTERVALO_MS = 15_000L
        /** Extra del Intent que abre la lista de avisos al tocar una notificación. */
        const val EXTRA_ABRIR_AVISOS = "abrir_avisos"

        fun puedeNotificar(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        private fun crearCanales(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val gestor = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            gestor.createNotificationChannel(
                NotificationChannel(CANAL_SERVICIO, context.getString(R.string.avisos_canal_servicio_nombre), NotificationManager.IMPORTANCE_MIN)
                    .apply { description = context.getString(R.string.avisos_canal_servicio_descripcion) }
            )
            gestor.createNotificationChannel(
                NotificationChannel(CANAL_SEGURIDAD, context.getString(R.string.avisos_canal_seguridad_nombre), NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        description = context.getString(R.string.avisos_canal_seguridad_descripcion)
                        enableVibration(true)
                    }
            )
        }

        /** Al tocar la notificación se abre la app (sin reiniciarla) y, con `abrirAvisos`, la lista de avisos. */
        private fun abrirApp(context: Context, abrirAvisos: Boolean, codigo: Int = 0): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (abrirAvisos) putExtra(EXTRA_ABRIR_AVISOS, true)
            }
            return PendingIntent.getActivity(context, codigo, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** Muestra un aviso como notificación del sistema. Las alertas de zona segura usan el canal de seguridad. */
        fun mostrarAviso(context: Context, aviso: AvisoPadre) {
            crearCanales(context)
            val esZona = aviso.tipo == "zona_salida" || aviso.tipo == "zona_regreso"
            val id = aviso.id.hashCode()
            val texto = if (aviso.descripcion.isBlank()) aviso.titulo else aviso.descripcion
            val notificacion = NotificationCompat.Builder(context, if (esZona) CANAL_SEGURIDAD else CANAL_AVISOS_RUTINA)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle(aviso.titulo)
                .setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(if (esZona) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_MESSAGE)
                .setContentIntent(abrirApp(context, true, id))
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(id, notificacion)
            } catch (e: SecurityException) {
                Log.w(TAG, "No se pudo mostrar el aviso: ${e.message}")
            }
        }

        /** Canal de los avisos de actividad (tarea o rutina completada); lo crea MainActivity. */
        private const val CANAL_AVISOS_RUTINA = "upad_notifications_channel"

        /** Arranca el servicio (solo con la app abierta: Android 12+ no lo permite desde segundo plano). */
        fun iniciar(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, ServicioAvisosPadre::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo iniciar el servicio de avisos: ${e.message}")
            }
        }

        fun detener(context: Context) {
            context.stopService(Intent(context, ServicioAvisosPadre::class.java))
        }
    }
}
