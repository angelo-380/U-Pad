package com.example.upad.auth

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.upad.BuildConfig
import com.example.upad.R
import com.example.upad.data.LocalDataManager
import com.example.upad.data.ResultadoGoogle
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** true si la app se compiló con GOOGLE_CLIENT_ID (ID de cliente WEB, en local.properties). Si no, no hay botón. */
fun googleDisponible(): Boolean = BuildConfig.GOOGLE_CLIENT_ID.isNotBlank()

/**
 * Botón «Continuar con Google» (Bienvenida, Iniciar sesión y Crear cuenta). Pide la cuenta con Credential Manager
 * y envía su token a nuestro backend (POST /api/auth/google). Si la cuenta de Google es nueva en U-Pad, pregunta el
 * código de institución (opcional) y la crea como tutor. No se muestra si la app se compiló sin GOOGLE_CLIENT_ID.
 */
@Composable
fun BotonGoogle(onLoginExitoso: () -> Unit, modifier: Modifier = Modifier, habilitado: Boolean = true) {
    if (!googleDisponible()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cargando by remember { mutableStateOf(false) }
    // Token de una cuenta nueva a la espera del código de institución
    var tokenPendiente by remember { mutableStateOf<String?>(null) }
    var codigo by remember { mutableStateOf("") }
    var errorCodigo by remember { mutableStateOf<String?>(null) }

    fun aviso(texto: String) = Toast.makeText(context, texto, Toast.LENGTH_LONG).show()

    fun textoDeError(r: ResultadoGoogle.Error): String = when (r.codigo) {
        "ORGANIZACION_CODIGO_INVALIDO" -> context.getString(R.string.google_codigo_invalido)
        "GOOGLE_TOKEN_INVALIDO" -> context.getString(R.string.google_token_invalido)
        "GOOGLE_NO_CONFIGURADO" -> context.getString(R.string.google_servidor_sin_config)
        "GOOGLE_CUENTA_DISTINTA" -> context.getString(R.string.google_cuenta_distinta)
        else -> r.mensaje
    }

    fun resolver(resultado: ResultadoGoogle, idToken: String) {
        when (resultado) {
            is ResultadoGoogle.Entro -> {
                tokenPendiente = null
                onLoginExitoso()
            }
            is ResultadoGoogle.NuevaCuenta -> {
                codigo = ""
                errorCodigo = null
                tokenPendiente = idToken
            }
            is ResultadoGoogle.Error -> {
                // Con el diálogo abierto el error se muestra dentro de él; si no, como aviso
                if (tokenPendiente != null) errorCodigo = textoDeError(resultado) else aviso(textoDeError(resultado))
            }
        }
    }

    fun iniciar() {
        val gestor = CredentialManager.create(context)
        val opcion = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(BuildConfig.GOOGLE_CLIENT_ID)
            // El usuario elige la cuenta: sin entrada automática con la última usada
            .setAutoSelectEnabled(false)
            .build()
        val peticion = GetCredentialRequest.Builder().addCredentialOption(opcion).build()
        cargando = true
        scope.launch {
            try {
                val credencial = gestor.getCredential(context = context, request = peticion).credential
                if (credencial !is CustomCredential || credencial.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    aviso(context.getString(R.string.google_cuenta_invalida))
                    return@launch
                }
                val idToken = GoogleIdTokenCredential.createFrom(credencial.data).idToken
                resolver(withContext(Dispatchers.IO) { LocalDataManager.loginGoogle(idToken) }, idToken)
            } catch (e: GetCredentialCancellationException) {
                // El usuario cerró la ventana de Google: no es un error
            } catch (e: NoCredentialException) {
                aviso(context.getString(R.string.google_sin_cuenta))
            } catch (e: GetCredentialException) {
                Log.w("GoogleAuth", "Credential Manager: tipo=${e.type} mensaje=${e.message}")
                aviso(context.getString(R.string.google_error_configuracion, e.type.substringAfterLast('.')))
            } catch (e: Exception) {
                Log.w("GoogleAuth", "Fallo al iniciar sesión con Google: ${e.message}")
                aviso(context.getString(R.string.google_error_generico))
            } finally {
                cargando = false
            }
        }
    }

    OutlinedButton(
        onClick = ::iniciar,
        enabled = habilitado && !cargando,
        modifier = modifier.fillMaxWidth().height(65.dp),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (cargando) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                androidx.compose.material3.Icon(
                    painter = painterResource(id = R.drawable.ic_google),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.google_continuar),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    val pendiente = tokenPendiente
    if (pendiente != null) {
        AlertDialog(
            onDismissRequest = { if (!cargando) tokenPendiente = null },
            title = { Text(stringResource(R.string.google_codigo_titulo)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text(stringResource(R.string.google_codigo_texto))
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = codigo,
                        onValueChange = { codigo = it.uppercase().take(12); errorCodigo = null },
                        label = { Text(stringResource(R.string.google_codigo_hint)) },
                        singleLine = true,
                        isError = errorCodigo != null,
                        supportingText = errorCodigo?.let { { Text(it) } },
                        enabled = !cargando
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !cargando,
                    onClick = {
                        cargando = true
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { LocalDataManager.registrarConGoogle(pendiente, codigo) }
                            cargando = false
                            resolver(r, pendiente)
                        }
                    }
                ) { Text(stringResource(R.string.google_crear_cuenta)) }
            },
            dismissButton = {
                TextButton(enabled = !cargando, onClick = { tokenPendiente = null }) { Text(stringResource(R.string.google_cancelar)) }
            }
        )
    }
}
