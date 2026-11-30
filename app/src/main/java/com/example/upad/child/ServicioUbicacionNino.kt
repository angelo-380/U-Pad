package com.example.upad.child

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
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.upad.MainActivity
import com.example.upad.R
import com.example.upad.data.LocalDataManager
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.concurrent.Executors

/**
 * Envía la ubicación del niño al servidor cada ~10 s aunque la app no esté en pantalla (o el teléfono esté bloqueado),
 * para que el servidor pueda avisar al padre cuando salga de la zona segura. Es un servicio en primer plano, así que
 * Android muestra una notificación fija mientras funciona. Se detiene solo si el servidor responde que el dispositivo
 * ya no está vinculado (404), por ejemplo si el padre lo desvinculó desde la web con la app cerrada.
 */
class ServicioUbicacionNino : Service() {

    private val envios = Executors.newSingleThreadExecutor()
    private var callback: LocationCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        crearCanal(this)
        val notificacion = construirNotificacion()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(ID_NOTIFICACION, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(ID_NOTIFICACION, notificacion)
            }
        } catch (e: Exception) {
            // Android 12+ no deja arrancar un servicio en primer plano desde segundo plano en algunos reinicios
            Log.w(TAG, "No se pudo pasar a primer plano: ${e.message}")
            detener()
            return START_NOT_STICKY
        }

        val deviceId = LocalDataManager.idEsteDispositivo()
        if (!tienePermiso(this) || deviceId.isBlank()) {
            detener()
            return START_NOT_STICKY
        }
        LocalDataManager.ubicacionNinoActiva = true
        iniciarUbicacion(deviceId)
        return START_STICKY
    }

    private fun iniciarUbicacion(deviceId: String) {
        if (callback != null) return
        val client = LocationServices.getFusedLocationProviderClient(this)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVALO_MS)
            .setMinUpdateIntervalMillis(INTERVALO_MIN_MS)
            .build()
        val nuevo = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val ubicacion = result.lastLocation ?: return
                // Cada lectura reemplaza a la anterior: si falló el envío, la siguiente (10 s después) lo reintenta
                envios.execute {
                    val codigo = LocalDataManager.enviarUbicacionAlServidor(
                        deviceId, ubicacion.latitude, ubicacion.longitude,
                        if (ubicacion.hasAccuracy()) ubicacion.accuracy else null
                    )
                    if (codigo == 404) {
                        Log.i(TAG, "El servidor ya no tiene este dispositivo vinculado: se detiene el servicio")
                        detener()
                    }
                }
            }
        }
        try {
            client.requestLocationUpdates(request, nuevo, Looper.getMainLooper())
            callback = nuevo
        } catch (e: SecurityException) {
            Log.w(TAG, "Sin permiso de ubicación: ${e.message}")
            detener()
        }
    }

    private fun detener() {
        LocalDataManager.ubicacionNinoActiva = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        callback?.let { LocationServices.getFusedLocationProviderClient(this).removeLocationUpdates(it) }
        callback = null
        envios.shutdown()
        super.onDestroy()
    }

    private fun construirNotificacion(): Notification {
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(getString(R.string.ubicacion_servicio_titulo))
            .setContentText(getString(R.string.ubicacion_servicio_texto))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(abrir)
            .build()
    }

    companion object {
        private const val TAG = "UbicacionNino"
        private const val CANAL = "upad_ubicacion"
        private const val ID_NOTIFICACION = 7101
        private const val INTERVALO_MS = 10_000L
        private const val INTERVALO_MIN_MS = 5_000L

        fun tienePermiso(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        private fun crearCanal(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val canal = NotificationChannel(CANAL, context.getString(R.string.ubicacion_canal_nombre), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.ubicacion_canal_descripcion) }
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(canal)
        }

        /** Arranca el servicio (solo desde la app abierta: Android 12+ no lo permite desde segundo plano). */
        fun iniciar(context: Context) {
            if (!tienePermiso(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, ServicioUbicacionNino::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo iniciar el servicio: ${e.message}")
            }
        }

        fun detener(context: Context) {
            LocalDataManager.ubicacionNinoActiva = false
            context.stopService(Intent(context, ServicioUbicacionNino::class.java))
        }
    }
}
