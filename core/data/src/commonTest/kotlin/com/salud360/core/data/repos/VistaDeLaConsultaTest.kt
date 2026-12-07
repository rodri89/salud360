package com.salud360.core.data.repos

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Qué muestra la pantalla de una consulta mientras arma su contenido (bug del 2026-12-05: «me muestra las secciones y luego el
 * loading»). La carga de pantalla completa va solo antes de la primera vez que se vieron las secciones; después, nunca más.
 */
class VistaDeLaConsultaTest {
    @Test
    fun al_abrir_primero_la_carga_y_despues_las_secciones() {
        assertEquals(VistaDeLaConsulta.CARGANDO, vistaDeLaConsulta(lista = false, yaSeMostro = false))
        assertEquals(VistaDeLaConsulta.SECCIONES, vistaDeLaConsulta(lista = true, yaSeMostro = false))
    }

    @Test
    fun con_las_secciones_ya_a_la_vista_no_vuelve_la_carga_de_pantalla_completa() {
        assertEquals(VistaDeLaConsulta.SECCIONES_ACTUALIZANDO, vistaDeLaConsulta(lista = false, yaSeMostro = true))
        assertEquals(VistaDeLaConsulta.SECCIONES, vistaDeLaConsulta(lista = true, yaSeMostro = true))
    }
}
