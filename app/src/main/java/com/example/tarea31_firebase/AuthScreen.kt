package com.example.tarea31_firebase

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

@Composable
internal fun AuthScreen(auth: FirebaseAuth) {
    var registering by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Directorio de empleados", style = MaterialTheme.typography.headlineLarge)
        Text(if (registering) "Crear cuenta" else "Iniciar sesión", style = MaterialTheme.typography.titleLarge)
        Text("Accede con tu correo y contraseña para consultar el directorio.")
        OutlinedTextField(
            email, { email = it; error = null }, Modifier.fillMaxWidth(),
            enabled = !loading, label = { Text("Correo electrónico") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        )
        OutlinedTextField(
            password, { password = it; error = null }, Modifier.fillMaxWidth(),
            enabled = !loading, label = { Text("Contraseña") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (registering) OutlinedTextField(
            confirmation, { confirmation = it; error = null }, Modifier.fillMaxWidth(),
            enabled = !loading, label = { Text("Confirmar contraseña") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                val address = email.trim()
                error = when {
                    !Patterns.EMAIL_ADDRESS.matcher(address).matches() -> "Escribe un correo válido."
                    password.length < 6 -> "La contraseña debe tener al menos 6 caracteres."
                    registering && password != confirmation -> "Las contraseñas no coinciden."
                    else -> null
                }
                if (error == null) {
                    loading = true
                    val task = if (registering) auth.createUserWithEmailAndPassword(address, password)
                    else auth.signInWithEmailAndPassword(address, password)
                    task.addOnCompleteListener { result ->
                        loading = false
                        if (result.isSuccessful) {
                            password = ""; confirmation = ""
                        } else {
                            error = when (result.exception) {
                                is FirebaseAuthUserCollisionException -> "Esta cuenta ya existe."
                                is FirebaseAuthWeakPasswordException -> "La contraseña no cumple los requisitos."
                                else -> "No se pudo acceder. Comprueba tus datos y conexión."
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(), enabled = !loading,
        ) { Text(if (loading) "Procesando…" else if (registering) "Registrarme" else "Iniciar sesión") }
        TextButton(
            onClick = { registering = !registering; password = ""; confirmation = ""; error = null },
            enabled = !loading,
        ) { Text(if (registering) "Ya tengo cuenta" else "Crear una cuenta") }
    }
}
