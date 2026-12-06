package com.example.tarea31_firebase

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseException
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class ConnectionStatus { CONNECTING, ONLINE, OFFLINE, UNAVAILABLE }

internal data class EditorState(
    val employee: Employee,
    val errors: Map<EmployeeField, String> = emptyMap(),
)

internal class EmployeeDirectoryViewModel : ViewModel() {
    var employees by mutableStateOf(emptyList<Employee>())
        private set
    var connection by mutableStateOf(ConnectionStatus.CONNECTING)
        private set
    var hasLoaded by mutableStateOf(false)
        private set
    var readError by mutableStateOf<String?>(null)
        private set
    var editor by mutableStateOf<EditorState?>(null)
        private set
    var writing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private val database = try {
        employeeDatabase()
    } catch (_: DatabaseException) {
        null
    } catch (_: IllegalStateException) {
        null
    }
    private val employeeRef = database?.getReference("empleados")
    private val connectionRef = database?.getReference(".info/connected")
    private var sessionUid: String? = null
    private var generation = 0
    private var employeesListener: ValueEventListener? = null

    private fun attachEmployees() {
        val uid = sessionUid ?: return
        val ref = employeeRef ?: return
        val currentGeneration = generation
        employeesListener?.let { ref.removeEventListener(it) }
        val listener = object : ValueEventListener {
            private fun active() = generation == currentGeneration &&
                sessionUid == uid && FirebaseAuth.getInstance().currentUser?.uid == uid
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!active()) return
                employees = snapshot.children.mapNotNull { it.toEmployee() }
                    .sortedBy { it.fullName.searchable() }
                readError = null
                hasLoaded = true
            }
            override fun onCancelled(error: DatabaseError) {
                if (!active()) return
                if (error.code == DatabaseError.PERMISSION_DENIED) employees = emptyList()
                readError = error.messageForUser("No se pudo cargar el directorio.")
            }
        }
        employeesListener = listener
        ref.addValueEventListener(listener)
    }

    fun setSession(uid: String?) {
        if (sessionUid == uid) return
        generation++
        employeesListener?.let { employeeRef?.removeEventListener(it) }
        employeesListener = null
        sessionUid = uid
        employees = emptyList()
        hasLoaded = false
        readError = if (database == null) "Revisa la configuración de Realtime Database." else null
        editor = null
        writing = false
        message = null
        if (uid != null) attachEmployees()
    }

    private val connectionListener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            if (snapshot.value == true) {
                connection = ConnectionStatus.ONLINE
            } else if (connection != ConnectionStatus.CONNECTING) {
                connection = ConnectionStatus.OFFLINE
            }
        }
        override fun onCancelled(error: DatabaseError) {
            connection = ConnectionStatus.OFFLINE
        }
    }

    init {
        if (database == null) {
            connection = ConnectionStatus.UNAVAILABLE
            readError = "Revisa la configuración de Realtime Database en google-services.json."
        } else {
            connectionRef?.addValueEventListener(connectionListener)
            viewModelScope.launch {
                delay(4_000)
                if (connection == ConnectionStatus.CONNECTING) connection = ConnectionStatus.OFFLINE
            }
        }
    }

    fun retryRead() {
        if (sessionUid == null) return
        readError = null
        attachEmployees()
    }

    fun openEditor(employee: Employee = Employee()) {
        if (!writing && sessionUid != null) editor = EditorState(employee)
    }

    fun closeEditor() { editor = null }

    fun edit(field: EmployeeField, text: String) {
        val state = editor ?: return
        if (writing) return
        val errors = state.errors - field
        val error = if (field in state.errors) field.error(text) else null
        editor = state.copy(
            employee = state.employee.copy(fields = state.employee.fields + (field to text)),
            errors = if (error == null) errors else errors + (field to error),
        )
    }

    fun save() {
        val state = editor ?: return
        if (writing) return
        val uid = sessionUid ?: return
        val employee = state.employee
        val errors = EmployeeField.entries.mapNotNull { field ->
            field.error(employee[field])?.let { field to it }
        }.toMap()
        editor = state.copy(errors = errors)
        if (errors.isNotEmpty()) {
            message = "Revisa los campos marcados antes de guardar."
            return
        }
        val ref = writableReference() ?: return
        val creating = employee.id.isEmpty()
        if (!creating && hasLoaded && employees.none { it.id == employee.id }) {
            message = "Este empleado ya no está en el directorio."
            return
        }
        if (creating) {
            val child = ref.push()
            val values = employee.copy(id = requireNotNull(child.key), uid = uid).toDatabaseValues()
            child.setValue(values, writeResult("Empleado registrado.", "No se pudo registrar al empleado."))
        } else {
            // No se reasigna el uid al editar. Firebase verifica al dueño en el servidor.
            ref.child(employee.id).updateChildren(
                employee.toDatabaseValues(),
                writeResult("Cambios guardados.", "No se pudieron guardar los cambios."),
            )
        }
    }

    fun delete() {
        val id = editor?.employee?.id?.takeIf { it.isNotEmpty() } ?: return
        if (writing) return
        val ref = writableReference() ?: return
        ref.child(id).removeValue(writeResult("Empleado eliminado.", "No se pudo eliminar al empleado."))
    }

    fun clearMessage(shown: String) { if (message == shown) message = null }

    private fun writableReference(): DatabaseReference? {
        if (sessionUid == null || FirebaseAuth.getInstance().currentUser?.uid != sessionUid) {
            message = "Debes iniciar sesión."
            return null
        }
        if (connection == ConnectionStatus.ONLINE) return employeeRef
        message = when (connection) {
            ConnectionStatus.UNAVAILABLE -> "Configura Realtime Database para guardar cambios."
            ConnectionStatus.CONNECTING -> "Espera a que se establezca la conexión con Firebase."
            else -> "Sin conexión con Firebase. Comprueba tu conexión e inténtalo de nuevo."
        }
        return null
    }

    private fun writeResult(success: String, failure: String): DatabaseReference.CompletionListener {
        writing = true
        val currentGeneration = generation
        return DatabaseReference.CompletionListener { error, _ ->
            if (generation == currentGeneration) {
                writing = false
                if (error == null) closeEditor()
                else FirebaseCrashlytics.getInstance().log("Operación CRUD rechazada; código ${error.code}")
                message = error?.messageForUser(failure) ?: success
            }
        }
    }

    override fun onCleared() {
        employeesListener?.let { employeeRef?.removeEventListener(it) }
        connectionRef?.removeEventListener(connectionListener)
        super.onCleared()
    }
}

private fun DatabaseError.messageForUser(fallback: String): String = when (code) {
    DatabaseError.PERMISSION_DENIED -> "Firebase denegó el acceso. Solo el dueño puede modificar o eliminar el registro."
    DatabaseError.DISCONNECTED, DatabaseError.NETWORK_ERROR, DatabaseError.UNAVAILABLE ->
        "Sin conexión con Firebase. Comprueba tu conexión e inténtalo de nuevo."
    else -> fallback
}
