package com.example.upad.child

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.example.upad.R
import com.example.upad.data.LocalDataManager

/**
 * Ubicación del niño (puntos 4 y de zona segura): mientras el teléfono esté vinculado, un servicio en primer plano
 * ([ServicioUbicacionNino]) envía la ubicación cada ~10 s al servidor, con la app abierta, en segundo plano o con la
 * pantalla bloqueada. Este composable solo pide los permisos y enciende o apaga el servicio:
 * 1) ubicación precisa (al vincular), 2) ubicación «todo el tiempo» (una sola vez, con una explicación antes; es
 * opcional, pero sin ella Android no deja reanudar el servicio si el sistema lo cierra).
 * No depende del plan premium. Cerrar la app NO detiene el servicio: se detiene al desvincular el teléfono.
 */
@Composable
fun EnvioUbicacionNino(activo: Boolean) {
    val context = LocalContext.current
    var tienePermiso by remember { mutableStateOf(ServicioUbicacionNino.tienePermiso(context)) }
    var permisoPedido by rememberSaveable { mutableStateOf(false) }
    var explicarSegundoPlano by remember { mutableStateOf(false) }
    var estabaActivo by remember { mutableStateOf(false) }

    val segundoPlanoConcedido = {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    val launcherSegundoPlano = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { /* opcional */ }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { aceptado ->
        tienePermiso = aceptado
    }

    LaunchedEffect(activo) {
        if (activo && !tienePermiso && !permisoPedido) {
            permisoPedido = true
            launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    // Encender el servicio al vincular; apagarlo solo cuando pasa de vinculado a no vinculado (no al abrir la app,
    // cuando el estado todavía se está cargando)
    LaunchedEffect(activo, tienePermiso) {
        if (activo && tienePermiso) {
            ServicioUbicacionNino.iniciar(context)
            if (!segundoPlanoConcedido() && !LocalDataManager.permisoSegundoPlanoPedido) {
                explicarSegundoPlano = true
            }
        } else if (!activo && estabaActivo) {
            ServicioUbicacionNino.detener(context)
        }
        estabaActivo = activo
    }

    if (explicarSegundoPlano) {
        AlertDialog(
            onDismissRequest = {
                LocalDataManager.permisoSegundoPlanoPedido = true
                explicarSegundoPlano = false
            },
            title = { Text(stringResource(R.string.ubicacion_segundo_plano_titulo)) },
            text = { Text(stringResource(R.string.ubicacion_segundo_plano_texto)) },
            confirmButton = {
                TextButton(onClick = {
                    LocalDataManager.permisoSegundoPlanoPedido = true
                    explicarSegundoPlano = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) launcherSegundoPlano.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }) { Text(stringResource(R.string.ubicacion_segundo_plano_permitir)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    LocalDataManager.permisoSegundoPlanoPedido = true
                    explicarSegundoPlano = false
                }) { Text(stringResource(R.string.ubicacion_segundo_plano_ahora_no)) }
            }
        )
    }
}
