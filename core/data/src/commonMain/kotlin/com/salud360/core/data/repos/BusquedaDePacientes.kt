package com.salud360.core.data.repos

import com.salud360.core.model.pacientes.Paciente

/**
 * Spec 009, RF-22, RF-23 y RF-23b: qué se busca con el texto que escribe el usuario y cómo se suman los resultados de
 * turnos con los del dispositivo. Todo puro: ni red, ni base (constitución, principio 4).
 */

/**
 * El texto de búsqueda listo para usar.
 *
 * @property texto para el nombre y el apellido, como hoy (sin espacios alrededor); vacío = lista completa.
 * @property qDni prefijo del DNI normalizado (sin puntos, espacios ni ceros a la izquierda) o vacío si no se busca por
 *   DNI: el texto tiene otra cosa que dígitos, puntos y espacios, o son solo ceros (ningún DNI válido empieza con 0).
 * @property paraTurnos lo que se le manda a turnos (`pacientes/buscar`): sin puntos ni espacios si el texto es de dígitos.
 */
data class FiltroDeBusqueda(val texto: String, val qDni: String, val paraTurnos: String) {
    /** Búsqueda vacía: se muestra la lista completa. */
    val vacia: Boolean get() = texto.isEmpty()

    val porDni: Boolean get() = qDni.isNotEmpty()
}

/** Arma el [FiltroDeBusqueda] de lo que escribió el usuario. «. .» es búsqueda vacía; «0» no encuentra a nadie por DNI. */
fun filtroDeBusqueda(escrito: String): FiltroDeBusqueda {
    val t = escrito.trim()
    if (t.isNotEmpty() && t.all { it.isDigit() || it == '.' || it.isWhitespace() }) {
        val digitos = t.filter { it.isDigit() }
        if (digitos.isEmpty()) return FiltroDeBusqueda("", "", "")
        return FiltroDeBusqueda(t, digitos.trimStart('0'), digitos)
    }
    return FiltroDeBusqueda(t, "", t)
}

/**
 * Los resultados de turnos ([remotos]) sumados a los del dispositivo ([locales]), cada paciente una sola vez (RF-22): un
 * local con el mismo número de turnos que un remoto no se repite y queda el de turnos (dueño de la identidad). Sin
 * repetidos por id. Juntar por DNI no es cosa de la búsqueda: lo hace el unificador.
 */
fun unirResultados(
    remotos: List<Paciente>,
    locales: List<Paciente>,
    numeroDeTurnos: (Paciente) -> Long? = { numeroDeTurnosDelId(it.id) },
): List<Paciente> {
    val ids = mutableSetOf<String>()
    val numeros = mutableSetOf<Long>()
    return (remotos + locales).filter { p ->
        val n = numeroDeTurnos(p)
        val nuevo = p.id !in ids && (n == null || n !in numeros)
        ids += p.id
        n?.let { numeros += it }
        nuevo
    }
}
