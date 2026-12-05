package com.salud360.core.data.turnos

import com.salud360.core.model.turnos.EstadoTurno
import com.salud360.core.model.turnos.Turno
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.number

// Confirmación del turno por WhatsApp (sin spec, 2026-12-05): se arma el mensaje y se abre `wa.me` con el texto ya escrito; el
// usuario lo envía desde WhatsApp. Nada sale por la red de la app ni se guarda. Puro: lo usan la agenda y el alta de turnos.

const val MOTIVO_SIN_TELEFONO_VALIDO = "El paciente no tiene un teléfono válido"
const val TEXTO_ENVIAR_CONFIRMACION = "Enviar confirmación por WhatsApp"

/** Lo que va en el mensaje. [paciente] es el nombre como lo tiene el turno («APELLIDO, Nombre») o solo el nombre. */
data class DatosConfirmacionTurno(
    val paciente: String,
    val medicoNombre: String,
    val medicoApellido: String,
    /** «M» o «F» como lo informa turnos; otro valor o vacío → sin «Dr.»/«Dra.». */
    val medicoSexo: String,
    val especialidad: String,
    val consultorio: String,
    val direccion: String,
    val fecha: LocalDate,
    val hora: LocalTime,
    val telefono: String,
)

sealed interface ConfirmacionWhatsApp {
    data class Lista(val url: String) : ConfirmacionWhatsApp

    /** El botón se ve deshabilitado con [motivo]. */
    data class SinTelefono(val motivo: String) : ConfirmacionWhatsApp
}

private val SEPARADORES = Regex("""[\s\-().+/]""")

/**
 * El número para `wa.me` (internacional, sin «+»), con Argentina por defecto: sin espacios, guiones, paréntesis ni «+»; sin
 * el 0 de la característica ni el 15 del celular; con 54 9 si no tiene código de país. `null` si está vacío, tiene letras o
 * no queda un número argentino de 10 dígitos (característica + número).
 */
fun numeroParaWhatsApp(telefono: String): String? {
    val limpio = telefono.trim().replace(SEPARADORES, "")
    if (limpio.isEmpty() || !limpio.all { it.isDigit() }) return null
    var d = limpio.removePrefix("00")
    if (d.startsWith("54") && d.length >= 12) {
        d = d.substring(2)
        if (d.length == 11 && d.startsWith("9")) d = d.substring(1)
    }
    d = d.removePrefix("0")
    if (d.length == 12) {
        // El 15 va después de la característica (2, 3 o 4 dígitos): «291 15 5123456» → «291 5123456».
        val donde = (2..4).firstOrNull { d.substring(it, it + 2) == "15" } ?: return null
        d = d.substring(0, donde) + d.substring(donde + 2)
    }
    return if (d.length == 10) "549$d" else null
}

private fun Int.dos() = toString().padStart(2, '0')

/** El nombre de pila: lo que sigue a la coma de «APELLIDO, Nombre»; sin coma, todo. */
private fun nombreDePila(paciente: String): String = paciente.substringAfter(",", paciente).trim()

/** El mensaje, un dato por línea; lo que falta (especialidad, consultorio, dirección, sexo) se omite sin dejar huecos. */
fun textoConfirmacionTurno(d: DatosConfirmacionTurno): String {
    val titulo = when (d.medicoSexo.trim().uppercase()) {
        "F" -> "Dra. "
        "M" -> "Dr. "
        else -> ""
    }
    val medico = titulo + listOf(d.medicoNombre, d.medicoApellido).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
    val especialidad = d.especialidad.trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
    val saludo = nombreDePila(d.paciente).takeIf { it.isNotEmpty() }?.let { "Hola $it," } ?: "Hola,"
    return listOfNotNull(
        "$saludo te confirmamos tu turno con $medico$especialidad.",
        "Día: ${d.fecha.day.dos()}/${d.fecha.month.number.dos()}/${d.fecha.year}",
        "Hora: ${d.hora.hour.dos()}:${d.hora.minute.dos()}",
        d.consultorio.trim().takeIf { it.isNotEmpty() }?.let { "Consultorio: $it" },
        d.direccion.trim().takeIf { it.isNotEmpty() }?.let { "Dirección: $it" },
        "Por favor avisanos si no podés asistir.",
    ).joinToString("\n")
}

private const val SIN_CODIFICAR = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
private const val HEX = "0123456789ABCDEF"

/** Codifica para la URL (UTF-8, `%XX`; el espacio como `%20`). */
private fun codificar(texto: String): String = buildString {
    for (b in texto.encodeToByteArray()) {
        val c = b.toInt() and 0xFF
        if (c < 0x80 && c.toChar() in SIN_CODIFICAR) append(c.toChar())
        else append('%').append(HEX[c shr 4]).append(HEX[c and 0x0F])
    }
}

/** `https://wa.me/<número>?text=<texto>`: en la web abre WhatsApp Web; en el teléfono, la app. */
fun urlWhatsApp(numero: String, texto: String): String = "https://wa.me/$numero?text=${codificar(texto)}"

fun confirmacionWhatsApp(d: DatosConfirmacionTurno): ConfirmacionWhatsApp =
    numeroParaWhatsApp(d.telefono)?.let { ConfirmacionWhatsApp.Lista(urlWhatsApp(it, textoConfirmacionTurno(d))) }
        ?: ConfirmacionWhatsApp.SinTelefono(MOTIVO_SIN_TELEFONO_VALIDO)

/** Se ofrece en los turnos activos con paciente, de [hoy] en adelante. */
fun ofreceConfirmacionWhatsApp(t: Turno, hoy: LocalDate): Boolean =
    t.estado == EstadoTurno.ACTIVO && t.pacienteId != null && t.fecha >= hoy
