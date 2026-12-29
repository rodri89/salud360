package com.salud360.core.data.consultorio

import com.salud360.core.model.Id

// Spec 010: el parámetro `consultorio` del link de la web (`?consultorio=<id>`, el id numérico de turnos). Regla pura
// (RF-36, RF-38, RF-39, D4, D25): un id válido se recuerda, `0` o vacío borran y cualquier otra cosa se ignora sin aviso.

/** Qué hacer con el consultorio recordado al abrir la web. */
sealed interface AccionDelLink {
    /** El link no trae el parámetro. */
    data object Ninguno : AccionDelLink

    /** Id válido: reemplaza al recordado (RF-36). */
    data class Recordar(val id: Id) : AccionDelLink

    /** `0` o vacío: borra el recordado y lo guardado de él (RF-39). */
    data object Borrar : AccionDelLink

    /** Inválido o repetido: se conserva lo que hubiera, sin aviso (RF-38). */
    data object Ignorar : AccionDelLink
}

private const val PARAMETRO = "consultorio"
private const val ID_MAXIMO = 2_147_483_647L
private val ID_VALIDO = Regex("^[1-9][0-9]{0,9}$")

/**
 * Lee [query] (`window.location.search`, con o sin `?`). Nombres y valores se decodifican como un formulario (`%xx` en
 * UTF-8 y `+` como espacio); un `%` mal formado hace inválido el valor. El parámetro tiene que aparecer una sola vez.
 */
fun leerParametroConsultorio(query: String): AccionDelLink {
    val valores = query.removePrefix("?").split('&')
        .filter { it.isNotEmpty() }
        .mapNotNull { par ->
            val nombre = decodificar(par.substringBefore('='))
            if (nombre != PARAMETRO) return@mapNotNull null
            // `?consultorio` sin `=` cuenta como vacío; un valor mal codificado cuenta como inválido.
            if ('=' in par) decodificar(par.substringAfter('=')) ?: VALOR_MAL_CODIFICADO else ""
        }
    if (valores.isEmpty()) return AccionDelLink.Ninguno
    if (valores.size > 1) return AccionDelLink.Ignorar
    val valor = valores.single()
    return when {
        valor == "" || valor == "0" -> AccionDelLink.Borrar
        ID_VALIDO.matches(valor) && valor.toLong() <= ID_MAXIMO -> AccionDelLink.Recordar(valor)
        else -> AccionDelLink.Ignorar
    }
}

/** Marca de un valor con `%` mal formado: nunca coincide con un id ni con «vacío». */
private const val VALOR_MAL_CODIFICADO = "%"

/** Decodificación de formulario: `+` → espacio y `%xx` → bytes UTF-8. null si un `%` no va seguido de dos hexadecimales o el UTF-8 está roto. */
private fun decodificar(texto: String): String? {
    if ('%' !in texto && '+' !in texto) return texto
    val bytes = ArrayList<Byte>(texto.length)
    var i = 0
    while (i < texto.length) {
        val c = texto[i]
        when {
            c == '+' -> { bytes.add(' '.code.toByte()); i++ }
            c == '%' -> {
                if (i + 2 >= texto.length) return null
                val alto = hexadecimal(texto[i + 1]) ?: return null
                val bajo = hexadecimal(texto[i + 2]) ?: return null
                bytes.add(((alto shl 4) or bajo).toByte())
                i += 3
            }
            else -> {
                val fin = if (c.isHighSurrogate() && i + 1 < texto.length) i + 2 else i + 1
                texto.substring(i, fin).encodeToByteArray().forEach { bytes.add(it) }
                i = fin
            }
        }
    }
    return try {
        bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        null
    }
}

/** Solo `0-9`, `a-f` y `A-F` (`digitToIntOrNull` acepta también dígitos de otros alfabetos). */
private fun hexadecimal(c: Char): Int? = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> null
}
