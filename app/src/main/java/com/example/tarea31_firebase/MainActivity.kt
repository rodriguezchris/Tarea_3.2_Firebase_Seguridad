package com.example.tarea31_firebase

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.example.tarea31_firebase.ui.theme.HeaderCream
import com.example.tarea31_firebase.ui.theme.HeaderPine
import com.example.tarea31_firebase.ui.theme.Tarea31_FirebaseTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics

class MainActivity : ComponentActivity() {
    private val directory by viewModels<EmployeeDirectoryViewModel>()
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val crashlytics by lazy { FirebaseCrashlytics.getInstance() }
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private var permissionAsked = false
    private var signingOut by mutableStateOf(false)
    private val isDebug get() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        createEmployeeChannel(this)
        permissionAsked = savedInstanceState?.getBoolean("notificationAsked") ?: false
        setContent {
            Tarea31_FirebaseTheme {
                var uid by remember { mutableStateOf<String?>(null) }
                var initialized by remember { mutableStateOf(false) }
                DisposableEffect(auth) {
                    val listener = FirebaseAuth.AuthStateListener { instance ->
                        val next = instance.currentUser?.uid
                        directory.setSession(next)
                        crashlytics.setUserId(next.orEmpty())
                        crashlytics.log(if (next == null) "Sesión cerrada o no iniciada" else "Sesión autenticada")
                        if (next != null) syncFcmToken(next)
                        uid = next
                        initialized = true
                        signingOut = false
                    }
                    auth.addAuthStateListener(listener)
                    onDispose { auth.removeAuthStateListener(listener) }
                }
                val currentUid = uid
                val darkTheme = isSystemInDarkTheme()
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView)
                        .isAppearanceLightStatusBars = (currentUid == null || directory.editor != null) && !darkTheme
                }
                LaunchedEffect(currentUid) {
                    if (currentUid != null && !permissionAsked && Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionAsked = true
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    if (!initialized) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else if (currentUid == null) {
                        AuthScreen(auth)
                    } else key(currentUid) {
                        val editor = directory.editor
                        val message = directory.message
                        val snackbar = remember { SnackbarHostState() }
                        var query by rememberSaveable { mutableStateOf("") }
                        var showTests by remember { mutableStateOf(false) }
                        LaunchedEffect(message) {
                            if (message != null) {
                                snackbar.showSnackbar(message, withDismissAction = true)
                                directory.clearMessage(message)
                            }
                        }
                        Box(Modifier.fillMaxSize()) {
                            if (editor == null) {
                                Column(Modifier.fillMaxSize().background(HeaderPine).statusBarsPadding()) {
                                    Surface(color = HeaderPine, modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (isDebug) {
                                                TextButton(onClick = { showTests = true }, enabled = !signingOut) {
                                                    Text("Pruebas", color = HeaderCream)
                                                }
                                            } else Text("Sesión activa", Modifier.padding(12.dp), color = HeaderCream)
                                            TextButton(onClick = { logout(currentUid) }, enabled = !directory.writing && !signingOut) {
                                                Text(if (signingOut) "Saliendo…" else "Cerrar sesión", color = HeaderCream)
                                            }
                                        }
                                    }
                                    Box(Modifier.weight(1f)) {
                                        EmployeeDirectory(
                                            employees = directory.employees,
                                            connection = directory.connection,
                                            hasLoaded = directory.hasLoaded,
                                            readError = directory.readError,
                                            writing = directory.writing || signingOut,
                                            query = query,
                                            onQueryChange = { query = it },
                                            onNew = { directory.openEditor() },
                                            onOpen = directory::openEditor,
                                            onRetry = directory::retryRead,
                                        )
                                    }
                                }
                            } else {
                                EmployeeEditor(
                                    state = editor,
                                    connection = directory.connection,
                                    writing = directory.writing,
                                    onChange = directory::edit,
                                    onBack = directory::closeEditor,
                                    onSave = directory::save,
                                    onDelete = directory::delete,
                                )
                            }
                            SnackbarHost(
                                hostState = snackbar,
                                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                                    .imePadding().padding(horizontal = 12.dp).padding(bottom = 80.dp),
                            )
                        }
                        if (isDebug && showTests) {
                            AlertDialog(
                                onDismissRequest = { showTests = false },
                                title = { Text("Pruebas de Crashlytics") },
                                text = { Text("El error no fatal mantiene la app abierta. El fallo de prueba cierra la app; ábrela nuevamente para enviar el informe.") },
                                confirmButton = {
                                    TextButton(onClick = {
                                        crashlytics.setUserId(currentUid)
                                        crashlytics.log("Tarea 3.2: fallo fatal de prueba")
                                        throw RuntimeException("Fallo de prueba Tarea 3.2")
                                    }) { Text("Provocar fallo") }
                                },
                                dismissButton = {
                                    TextButton(onClick = {
                                        crashlytics.setUserId(currentUid)
                                        crashlytics.log("Tarea 3.2: error no fatal de prueba")
                                        crashlytics.recordException(IllegalStateException("Error no fatal Tarea 3.2"))
                                        showTests = false
                                        android.widget.Toast.makeText(this@MainActivity, "Error no fatal registrado", android.widget.Toast.LENGTH_SHORT).show()
                                    }) { Text("Error no fatal") }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun logout(uid: String) {
        if (signingOut) return
        signingOut = true
        val handler = Handler(Looper.getMainLooper())
        val finish = Runnable {
            if (auth.currentUser?.uid == uid && signingOut) {
                crashlytics.log("Cierre de sesión solicitado")
                auth.signOut()
            }
        }
        // Intentar retirar el token antes de cerrar sesión, sin bloquear la salida si no hay red.
        handler.postDelayed(finish, 2500)
        employeeDatabase().getReference("usuarios").child(uid).child("fcmToken").removeValue()
            .addOnCompleteListener { handler.removeCallbacks(finish); finish.run() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("notificationAsked", permissionAsked)
        super.onSaveInstanceState(outState)
    }
}
