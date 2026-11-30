package com.example.upad.auth

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upad.data.LocalDataManager
import com.example.upad.utils.PasswordValidator
import com.example.upad.utils.rememberDebouncedClick
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoginClick: (String, String) -> Unit,
    onForgotPasswordClick: () -> Unit,
    onBackClick: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val colorAzulTEA = MaterialTheme.colorScheme.primary
    val colorFondoBase = Color(0xFFF0F4F8)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorFondoBase)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 45.dp, bottomEnd = 45.dp))
                .background(Color.White)
                .padding(
                    top = 60.dp,
                    bottom = 40.dp,
                    start = 32.dp,
                    end = 32.dp
                )
        ) {
            Text(
                text = "HOLA DE NUEVO",
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = Color.LightGray
            )
            Text(
                text = "Inicia Sesión",
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                color = colorAzulTEA
            )
            Text(
                text = "Qué bueno verte por aquí",
                fontSize = 16.sp,
                color = Color.Gray
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center
        ) {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = colorAzulTEA) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                enabled = !isLoading,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colorAzulTEA,
                    unfocusedContainerColor = Color.White,
                    focusedContainerColor = Color.White
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Contraseña") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = colorAzulTEA) },
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(20.dp),
                enabled = !isLoading,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colorAzulTEA,
                    unfocusedContainerColor = Color.White,
                    focusedContainerColor = Color.White
                ),
                singleLine = true
            )

            TextButton(
                onClick = onForgotPasswordClick,
                modifier = Modifier.align(Alignment.End),
                enabled = !isLoading
            ) {
                Text(
                    "¿Olvidaste tu contraseña?",
                    color = Color.Gray,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(30.dp))

            val debouncedLogin = rememberDebouncedClick(debounceIntervalMs = 1200L) {
                keyboardController?.hide()
                focusManager.clearFocus()

                if (isLoading) return@rememberDebouncedClick

                if (email.isBlank() || password.isBlank()) {
                    Toast.makeText(context, "Completa todos los campos", Toast.LENGTH_SHORT).show()
                    return@rememberDebouncedClick
                }

                // Validación de contraseña para evitar secuencias triviales o débiles
                val validation = PasswordValidator.validate(password)
                if (!validation.isValid) {
                    Toast.makeText(context, validation.errorMessage, Toast.LENGTH_LONG).show()
                    return@rememberDebouncedClick
                }

                isLoading = true

                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val loginRes = LocalDataManager.login(email.trim(), password.trim())
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        isLoading = false
                        if (loginRes.isSuccess) {
                            val prefs = context.getSharedPreferences("UPAD_PREFS", android.content.Context.MODE_PRIVATE)
                            val loggedUser = loginRes.getOrNull()
                            val displayName = loggedUser?.name ?: email.substringBefore("@").uppercase()
                            prefs.edit().putString("PARENT_NAME", displayName).apply()
                            onLoginClick(email, password)
                        } else {
                            val errorMsg = loginRes.exceptionOrNull()?.message ?: "Error al iniciar sesión"
                            Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }

            Button(
                onClick = debouncedLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(65.dp),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLoading) Color.Gray else colorAzulTEA
                ),
                enabled = !isLoading,
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "ENTRAR",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            // Entrar con Google (solo si la app se compiló con GOOGLE_CLIENT_ID): con sesión iniciada va al panel
            BotonGoogle(onLoginExitoso = { onLoginClick("", "") }, habilitado = !isLoading)
        }

        TextButton(
            onClick = onBackClick,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 24.dp),
            enabled = !isLoading
        ) {
            Text(
                "REGRESAR AL INICIO",
                color = colorAzulTEA.copy(alpha = 0.6f),
                fontWeight = FontWeight.Black,
                fontSize = 13.sp
            )
        }
    }
}
