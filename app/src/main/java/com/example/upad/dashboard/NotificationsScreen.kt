package com.example.upad.dashboard

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeviceUnknown
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.request.ImageRequest
import com.example.upad.components.UPADBackgroundWrapper
import com.example.upad.dashboard.components.UpadTopAppBar
import com.example.upad.viewmodel.RoutineViewModel

data class NotificationItem(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val time: String = "",
    val type: NotificationType = NotificationType.INFO
)

enum class NotificationType {
    SUCCESS, WARNING, INFO
}

fun formatRelativeTime(timestampMs: Long?): String {
    if (timestampMs == null || timestampMs <= 0L) return "Hace un momento"
    val diff = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val seconds = diff / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24

    return when {
        seconds < 60 -> "Hace un momento"
        minutes < 60 -> "Hace $minutes min"
        hours < 24 -> "Hace $hours h"
        else -> "Hace $days d"
    }
}

@Composable
fun NotificationsScreen(
    routineViewModel: RoutineViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToHelp: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {}
) {
    val isPremiumUser by routineViewModel.isUserPremium.collectAsState(initial = false)
    val isDarkMode by routineViewModel.isDarkMode.collectAsState()

    // --- NUEVOS ESTADOS Y CONFIGURACIÓN REQUERIDA ---
    val context = LocalContext.current
    val sharedPreferences = remember { context.getSharedPreferences("UPAD_PREFS", Context.MODE_PRIVATE) }
    var imageUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        val saved = sharedPreferences.getString("PROFILE_IMAGE_URI", null)
        imageUri = when {
            saved != null -> Uri.parse(saved)
            else -> null
        }
    }

    val fuentePremium = FontFamily.SansSerif
    val colorFondoSolido = if (isPremiumUser) {
        if (isDarkMode) Color(0xFF0F0C29) else Color(0xFFFBE9E7)
    } else {
        if (isDarkMode) Color(0xFF121212) else Color.White
    }

    val colorTextoPrincipal = if (isDarkMode) Color.White else Color(0xFF111111)
    val colorTextoSecundario = if (isDarkMode) Color(0xFFB0B0B0) else Color(0xFF555555)

    val colorSuperficieTarjetas = if (isPremiumUser) {
        if (isDarkMode) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.7f)
    } else {
        if (isDarkMode) Color(0xFF1E1E1E) else Color.White
    }

    val padreId = remember { com.example.upad.data.LocalDataManager.getCurrentUserId() }
    val notificationsList = remember { mutableStateListOf<NotificationItem>() }
    var loadingNotifications by remember { mutableStateOf(true) }

    // Avisos que envía el teléfono del niño (servidor), consultados al abrir y cada 15 s; al verlos se marcan como leídos
    // Solo mientras la pantalla está a la vista (RESUMED): con la app en segundo plano NO se consulta ni se marca nada
    // como leído, para que el servicio de avisos pueda notificar los nuevos.
    val ciclo = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(padreId, ciclo) {
        ciclo.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
        while (true) {
            val avisos = withContext(Dispatchers.IO) { com.example.upad.data.LocalDataManager.obtenerAvisos() }
            loadingNotifications = false
            if (avisos != null) {
                notificationsList.clear()
                avisos.forEach { aviso ->
                    notificationsList.add(
                        NotificationItem(
                            id = aviso.id,
                            title = aviso.titulo,
                            description = listOfNotNull(aviso.nombreHijo, aviso.descripcion.takeIf { it.isNotBlank() }).joinToString(" · "),
                            time = formatRelativeTime(aviso.creadoEnMs),
                            type = when (aviso.tipo) {
                                com.example.upad.data.LocalDataManager.AVISO_ZONA_SALIDA -> NotificationType.WARNING
                                com.example.upad.data.LocalDataManager.AVISO_RUTINA_COMPLETADA,
                                com.example.upad.data.LocalDataManager.AVISO_ZONA_REGRESO -> NotificationType.SUCCESS
                                else -> NotificationType.INFO
                            }
                        )
                    )
                }
                if (avisos.any { !it.leida }) com.example.upad.data.LocalDataManager.marcarAvisosLeidos()
            }
            delay(15_000L)
        }
        }
    }

    UPADBackgroundWrapper(isPremium = isPremiumUser, isDarkMode = isDarkMode) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                UpadTopAppBar(
                    title = "Centro de Alertas 🔔",
                    imageUri = imageUri,
                    colorFondo = colorFondoSolido,
                    colorIconos = colorTextoPrincipal,
                    fuentePremium = fuentePremium,
                    showBackButton = true,
                    onBackPressed = onNavigateBack,
                    onNavigateToProfile = onNavigateToProfile,
                    onNavigateToHelp = onNavigateToHelp
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 24.dp)
                    .padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Mantente al tanto en tiempo real de los avances, estados y reportes del dispositivo de tu hijo.",
                    fontSize = 14.sp,
                    color = colorTextoSecundario,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                if (loadingNotifications) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (notificationsList.isEmpty()) {
                    // Estado vacío si no hay alertas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = colorTextoSecundario.copy(alpha = 0.4f),
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No tienes notificaciones por ahora",
                                color = colorTextoSecundario,
                                fontSize = 15.sp
                            )
                        }
                    }
                } else {
                    // Listado optimizado y fluido con LazyColumn
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(notificationsList) { notification ->
                            NotificationCard(
                                notification = notification,
                                backgroundColor = colorSuperficieTarjetas,
                                textColor = colorTextoPrincipal,
                                subTextColor = colorTextoSecundario
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationCard(
    notification: NotificationItem,
    backgroundColor: Color,
    textColor: Color,
    subTextColor: Color
) {
    val (icon, iconColor) = when (notification.type) {
        NotificationType.SUCCESS -> Icons.Default.CheckCircle to Color(0xFF4CAF50)
        NotificationType.WARNING -> Icons.Default.Warning to Color(0xFFFF9800)
        NotificationType.INFO -> Icons.Default.DeviceUnknown to Color(0xFF2196F3)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, subTextColor.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Círculo contenedor para el ícono de estado
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(iconColor.copy(alpha = 0.15f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Textos descriptivos de la notificación
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notification.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = textColor,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = notification.time,
                        fontSize = 11.sp,
                        color = subTextColor.copy(alpha = 0.8f),
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Text(
                    text = notification.description,
                    fontSize = 13.sp,
                    color = subTextColor,
                    lineHeight = 18.sp
                )
            }
        }
    }
}