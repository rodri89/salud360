package com.salud360.core.data.admin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pedido del usuario (2026-12-30, «pone un label ahi que me recuerde»): el alta de usuario dice qué falta cuando «Crear
 * usuario» está deshabilitado, y recuerda el mínimo de la contraseña. No cambia qué se exige (lo mismo que turnos). Datos
 * inventados.
 */
class AltaDeUsuarioTest {
    private fun faltan(
        nombre: String = "Ana", apellido: String = "Inventada", email: String = "ana@ejemplo.test", password: String = "secreta",
        esMedico: Boolean = false, especialidadId: String? = null, consultorioId: String? = null,
    ) = faltantesDelAlta(nombre, apellido, email, password, esMedico, especialidadId, consultorioId)

    @Test
    fun completo_no_falta_nada() {
        assertEquals(emptyList(), faltan())
        assertEquals(emptyList(), faltan(esMedico = true, especialidadId = "tobb-e1", consultorioId = "tobb-c1"))
        assertNull(textoDeFaltantes(emptyList()))
    }

    @Test
    fun la_contrasena_corta_es_lo_que_falta() {
        // El caso del usuario: todo completo, contraseña de 5.
        assertEquals(listOf("contraseña de al menos 6 caracteres"), faltan(password = "12345"))
        assertEquals("Falta: contraseña de al menos 6 caracteres", textoDeFaltantes(faltan(password = "12345")))
        assertEquals(emptyList(), faltan(password = "123456"), "6 alcanza")
    }

    @Test
    fun todo_vacio_lista_cada_campo_en_orden() {
        assertEquals(
            "Falta: nombre, apellido, mail válido, contraseña de al menos 6 caracteres, especialidad, consultorio",
            textoDeFaltantes(faltan(nombre = " ", apellido = "", email = "", password = "", esMedico = true)),
        )
        assertEquals(listOf("mail válido"), faltan(email = "ana.ejemplo.test"), "sin @, como hasta ahora")
        assertEquals(emptyList(), faltan(especialidadId = null, consultorioId = null), "una secretaria no pide especialidad ni consultorio")
    }

    @Test
    fun la_ayuda_de_la_contrasena_se_marca_solo_con_algo_escrito_y_corto() {
        assertEquals("Mínimo 6 caracteres", AYUDA_CONTRASENA)
        assertFalse(contrasenaCorta(""), "vacía no se marca en rojo")
        assertTrue(contrasenaCorta("12345"))
        assertFalse(contrasenaCorta("123456"))
    }
}
