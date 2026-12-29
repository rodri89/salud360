package com.salud360.core.data.consultorio

import kotlin.test.Test
import kotlin.test.assertEquals

/** Spec 010 (RF-36, RF-38, RF-39, D4, D25): el parámetro `consultorio` del link de la web, con los valores raros de los casos límite. */
class LinkDelConsultorioTest {

    @Test
    fun sin_parametro_no_hace_nada() {
        assertEquals(AccionDelLink.Ninguno, leerParametroConsultorio(""))
        assertEquals(AccionDelLink.Ninguno, leerParametroConsultorio("?"))
        assertEquals(AccionDelLink.Ninguno, leerParametroConsultorio("?otro=5"))
        assertEquals(AccionDelLink.Ninguno, leerParametroConsultorio("?Consultorio=5"), "el nombre distingue mayúsculas")
        assertEquals(AccionDelLink.Ninguno, leerParametroConsultorio("?consultorios=5"))
    }

    @Test
    fun id_valido_se_recuerda() {
        assertEquals(AccionDelLink.Recordar("5"), leerParametroConsultorio("?consultorio=5"))
        assertEquals(AccionDelLink.Recordar("18"), leerParametroConsultorio("consultorio=18"), "sin el signo de pregunta")
        assertEquals(AccionDelLink.Recordar("18"), leerParametroConsultorio("?utm=x&consultorio=18&otro"))
        assertEquals(AccionDelLink.Recordar("2147483647"), leerParametroConsultorio("?consultorio=2147483647"))
        assertEquals(AccionDelLink.Recordar("5"), leerParametroConsultorio("?consultorio=%35"), "se decodifica %xx")
        assertEquals(AccionDelLink.Recordar("5"), leerParametroConsultorio("?consultori%6F=5"))
    }

    @Test
    fun cero_o_vacio_borra() {
        assertEquals(AccionDelLink.Borrar, leerParametroConsultorio("?consultorio=0"))
        assertEquals(AccionDelLink.Borrar, leerParametroConsultorio("?consultorio="))
        assertEquals(AccionDelLink.Borrar, leerParametroConsultorio("?consultorio"))
        assertEquals(AccionDelLink.Borrar, leerParametroConsultorio("?a=1&consultorio=&b=2"))
    }

    @Test
    fun valores_raros_se_ignoran() {
        val raros = listOf(
            "007", "+5", "%2B5", "5.0", " 5", "%205", "5%20", "abc", "99999999999", "2147483648", "00", "-5", "5a",
            "%", "%zz", "%E2%82", "５",
        )
        for (valor in raros) {
            assertEquals(AccionDelLink.Ignorar, leerParametroConsultorio("?consultorio=$valor"), "valor «$valor»")
        }
    }

    @Test
    fun parametro_repetido_se_ignora() {
        assertEquals(AccionDelLink.Ignorar, leerParametroConsultorio("?consultorio=3&consultorio=4"))
        assertEquals(AccionDelLink.Ignorar, leerParametroConsultorio("?consultorio=3&consultorio=3"), "aunque sea el mismo")
        assertEquals(AccionDelLink.Ignorar, leerParametroConsultorio("?consultorio=0&consultorio="))
    }
}
