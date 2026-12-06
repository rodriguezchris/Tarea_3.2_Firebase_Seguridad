package com.example.tarea31_firebase

import android.util.Patterns
import com.google.firebase.database.DataSnapshot
import java.text.Normalizer
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal enum class EmployeeField(val key: String, val label: String) {
    NAME("nombre", "Nombre"),
    LAST_NAME("apellido", "Apellido"),
    ROLE("puesto", "Puesto"),
    DEPARTMENT("departamento", "Departamento"),
    SALARY("salario", "Salario"),
    START_DATE("fechaIngreso", "Fecha de ingreso"),
    EMAIL("correo", "Correo electrónico"),
    PHONE("telefono", "Teléfono");

    fun error(value: String): String? {
        val text = value.trim()
        if (text.isEmpty()) return "Este campo es obligatorio."

        return when (this) {
            NAME -> if (text.length <= 60) null else "Máximo 60 caracteres."
            EMAIL -> if (Patterns.EMAIL_ADDRESS.matcher(text).matches() && emailFormat.matches(text)) null
                else "Escribe un correo válido."
            PHONE -> if (phoneFormat.matches(text) && text.count { it.isDigit() } in 7..15) null
                else "Escribe un teléfono de 7 a 15 dígitos."
            SALARY -> if (salaryFormat.matches(text) && (text.salaryAmount() ?: 0.0) > 0) null
                else "Escribe un monto mayor que cero con hasta dos decimales."
            START_DATE -> if (parseStartDate(text) != null) null
                else "Usa una fecha válida en formato DD/MM/AAAA."
            else -> null
        }
    }
}

private val emailFormat = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
private val phoneFormat = Regex("\\+?[0-9(). -]+")
private val salaryFormat = Regex("[0-9]+([.,][0-9]{1,2})?")
private val accentMarks = Regex("\\p{M}+")
private val spaces = Regex("\\s+")
private val isoDate = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val displayDate = Regex("[0-9]{2}/[0-9]{2}/[0-9]{4}")

internal data class Employee(
    val id: String = "",
    val fields: Map<EmployeeField, String> = emptyMap(),
    val uid: String = "",
) {
    operator fun get(field: EmployeeField): String = fields[field].orEmpty()

    val fullName: String
        get() = listOf(get(EmployeeField.NAME), get(EmployeeField.LAST_NAME))
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "Empleado sin nombre" }

    val initials: String
        get() = listOf(get(EmployeeField.NAME), get(EmployeeField.LAST_NAME))
            .mapNotNull { it.trim().firstOrNull() }
            .joinToString("")
            .uppercase(Locale.ROOT)

    fun toDatabaseValues(): Map<String, Any> = buildMap {
        put("id", id)
        put("uid", uid)
        for (field in EmployeeField.entries) {
            val text = this@Employee[field].trim()
            put(
                field.key,
                when (field) {
                    EmployeeField.SALARY -> requireNotNull(text.salaryAmount())
                    EmployeeField.START_DATE ->
                        dateFormat("yyyy-MM-dd").format(requireNotNull(parseStartDate(text)))
                    else -> text
                },
            )
        }
    }
}

internal fun DataSnapshot.toEmployee(): Employee? {
    val id = key ?: return null
    if (!hasChildren()) return null
    return Employee(
        id,
        EmployeeField.entries.associateWith { field ->
            val value = child(field.key).value
            val text = when (value) {
                is String -> value
                is Number -> value.toString()
                else -> ""
            }
            if (field == EmployeeField.START_DATE) {
                parseStartDate(text)?.let(::formatStartDate) ?: text
            } else {
                text
            }
        },
        child("uid").value as? String ?: "",
    )
}

internal fun String.searchable(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(accentMarks, "")
        .lowercase(Locale.ROOT)
        .trim()

internal fun List<Employee>.matching(query: String): List<Employee> {
    val terms = query.searchable().split(spaces).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return this
    return filter { employee ->
        val contents = "${employee.fullName} ${employee[EmployeeField.DEPARTMENT]}".searchable()
        terms.all { it in contents }
    }
}

private fun String.salaryAmount(): Double? =
    replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

private fun dateFormat(pattern: String) =
    SimpleDateFormat(pattern, Locale.ROOT).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }

internal fun parseStartDate(text: String): Date? {
    val pattern = when {
        displayDate.matches(text) -> "dd/MM/yyyy"
        isoDate.matches(text) -> "yyyy-MM-dd"
        else -> return null
    }
    val position = ParsePosition(0)
    return dateFormat(pattern).parse(text, position)?.takeIf { position.index == text.length }
}

internal fun formatStartDate(date: Date): String = dateFormat("dd/MM/yyyy").format(date)
