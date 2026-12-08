package com.salud360.core.data.repos

import kotlinx.datetime.LocalDate

/**
 * La sesión dura hasta que cambia el día: vencida si no tiene fecha de ingreso (guardada antes de que existiera) o si esa fecha
 * no es [hoy]. Un reloj atrasado (hoy antes del ingreso) también cuenta como vencida.
 */
fun sesionVencida(fechaIngreso: LocalDate?, hoy: LocalDate): Boolean = fechaIngreso == null || fechaIngreso != hoy
