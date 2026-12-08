package com.salud360.core.data.repos

import com.salud360.core.model.pacientes.Paciente
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Spec 009, RF-22, RF-23 y RF-23b: qué se busca con el texto que escribe el usuario y cómo se suman los resultados de
 * turnos con los del dispositivo. Todo puro. DNI ficticios.
 */
class BusquedaDePacientesTest {

    // ---- filtroDeBusqueda ----

    @Test
    fun rf23_con_puntos_busca_por_el_dni_sin_puntos_y_a_turnos_le_manda_solo_los_digitos() {
        val f = filtroDeBusqueda("12.345")

        assertEquals("12345", f.qDni)
        assertTrue(f.porDni)
        assertEquals("12345", f.paraTurnos)
        assertEquals("12.345", f.texto, "el nombre y el apellido se buscan como hoy")
        assertFalse(f.vacia)
    }

    @Test
    fun rf23_los_espacios_alrededor_y_en_el_medio_no_cuentan() {
        assertEquals("12345", filtroDeBusqueda(" 12345 ").qDni)
        assertEquals("12345", filtroDeBusqueda(" 12345 ").texto)
        assertEquals("12345", filtroDeBusqueda("12 345").qDni)
        assertEquals("12345", filtroDeBusqueda("12 345").paraTurnos)
    }

    @Test
    fun rf23_los_ceros_a_la_izquierda_no_cuentan_porque_el_dni_normalizado_no_los_tiene() {
        assertEquals("12345", filtroDeBusqueda("012.345").qDni)
    }

    @Test
    fun rf23_un_prefijo_corto_busca_por_prefijo() {
        assertEquals("12", filtroDeBusqueda("12.").qDni)
        assertEquals("7", filtroDeBusqueda("7").qDni)
    }

    @Test
    fun rf23b_solo_ceros_no_encuentra_a_nadie_por_dni() {
        listOf("0", "00", "0.0", " 0 ").forEach { t ->
            val f = filtroDeBusqueda(t)
            assertEquals("", f.qDni, "«$t»")
            assertFalse(f.porDni, "«$t»")
            assertFalse(f.vacia, "«$t» no es búsqueda vacía: no muestra la lista completa")
        }
    }

    @Test
    fun rf23b_solo_puntos_y_espacios_es_busqueda_vacia() {
        listOf(". .", ".", "   ", "", " . . ").forEach { t ->
            val f = filtroDeBusqueda(t)
            assertTrue(f.vacia, "«$t»")
            assertEquals("", f.texto, "«$t»")
            assertEquals("", f.qDni, "«$t»")
            assertEquals("", f.paraTurnos, "«$t»")
        }
    }

    @Test
    fun rf23_letras_y_numeros_mezclados_como_hoy_sin_busqueda_por_dni() {
        val f = filtroDeBusqueda("perez 123")

        assertEquals("perez 123", f.texto)
        assertEquals("", f.qDni)
        assertFalse(f.porDni)
        assertEquals("perez 123", f.paraTurnos)
    }

    @Test
    fun rf23_un_nombre_se_busca_como_hoy() {
        val f = filtroDeBusqueda("  Prueba ")

        assertEquals("Prueba", f.texto)
        assertEquals("", f.qDni)
        assertEquals("Prueba", f.paraTurnos)
    }

    // ---- unirResultados ----

    private fun p(id: String, dni: String = "99000101") = Paciente(id, dni, "ANA", "PRUEBA")

    @Test
    fun rf22_un_resultado_de_turnos_que_ya_esta_en_el_dispositivo_sale_una_vez() {
        val r = unirResultados(remotos = listOf(p("tobb-p7"), p("tobb-p8")), locales = listOf(p("tobb-p7"), p("uuid-1")))

        assertEquals(listOf("tobb-p7", "tobb-p8", "uuid-1"), r.map { it.id })
    }

    @Test
    fun rf22_se_compara_por_numero_de_turnos_aunque_el_registro_local_tenga_otro_id() {
        val numeros = mapOf("uuid-con-numero" to 8L)
        val r = unirResultados(
            remotos = listOf(p("tobb-p8")),
            locales = listOf(p("uuid-con-numero"), p("uuid-2")),
            numeroDeTurnos = { numeros[it.id] ?: numeroDeTurnosDelId(it.id) },
        )

        assertEquals(listOf("tobb-p8", "uuid-2"), r.map { it.id }, "queda el de turnos, dueño de la identidad")
    }

    @Test
    fun rf22_sin_repetidos_dentro_de_cada_lista() {
        val r = unirResultados(remotos = listOf(p("tobb-p7"), p("tobb-p7")), locales = listOf(p("uuid-1"), p("uuid-1")))

        assertEquals(listOf("tobb-p7", "uuid-1"), r.map { it.id })
    }

    @Test
    fun rf22_mismo_dni_sin_numero_de_turnos_no_se_junta_en_la_busqueda() {
        val r = unirResultados(remotos = listOf(p("tobb-p7")), locales = listOf(p("uuid-1"), p("hc-pediatria-p10")))

        assertEquals(listOf("tobb-p7", "uuid-1", "hc-pediatria-p10"), r.map { it.id }, "juntar por DNI es cosa del unificador, no de la búsqueda")
    }

    @Test
    fun rf22_sin_remotos_quedan_los_locales() {
        assertEquals(listOf("uuid-1"), unirResultados(emptyList(), listOf(p("uuid-1"))).map { it.id })
    }
}
