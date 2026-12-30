package com.salud360.core.data.admin

import com.salud360.core.model.Id

// Pedido del usuario (2026-12-30, «pone un label ahi que me recuerde»): qué falta para «Crear usuario» y el recordatorio
// del mínimo de la contraseña. Lo que se exige no cambia: es lo mismo que pide turnos en el alta (mail con @, contraseña de
// al menos 6) más, para un médico, especialidad y consultorio.

const val MINIMO_CONTRASENA = 6
const val AYUDA_CONTRASENA = "Mínimo $MINIMO_CONTRASENA caracteres"

/** Hay algo escrito y no llega al mínimo (vacía no se marca: todavía no escribió nada). */
fun contrasenaCorta(password: String): Boolean = password.isNotEmpty() && password.length < MINIMO_CONTRASENA

/** Lo que falta, en el orden del formulario; vacío si no falta nada. */
fun faltantesDelAlta(
    nombre: String, apellido: String, email: String, password: String, esMedico: Boolean, especialidadId: Id?, consultorioId: Id?,
): List<String> = buildList {
    if (nombre.isBlank()) add("nombre")
    if (apellido.isBlank()) add("apellido")
    if (!email.contains('@')) add("mail válido")
    if (password.length < MINIMO_CONTRASENA) add("contraseña de al menos $MINIMO_CONTRASENA caracteres")
    if (esMedico && especialidadId == null) add("especialidad")
    if (esMedico && consultorioId == null) add("consultorio")
}

/** «Falta: …», o null si no falta nada. */
fun textoDeFaltantes(faltantes: List<String>): String? = faltantes.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "Falta: ")
